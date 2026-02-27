package br.com.wms.picking.domain.service

import br.com.wms.picking.domain.model.*
import br.com.wms.picking.domain.port.*
import br.com.wms.picking.domain.vo.*
import org.springframework.stereotype.Service

// =============================================================================
// ROTEIRIZAÇÃO
// =============================================================================

/**
 * Serviço de domínio — Otimização de Roteiro.
 *
 * Dado um conjunto de endereços a visitar, retorna a sequência ótima
 * de percurso usando a estratégia S-shape (serpentina por corredor).
 *
 * Por que S-shape e não TSP (Traveling Salesman)?
 * - TSP é NP-difícil — inviável para ondas grandes em tempo real
 * - S-shape entrega 80% da otimização com complexidade O(n log n)
 * - É o padrão usado por WMS industriais (Manhattan, SAP EWM)
 * - Operadores aprendem rápido — percurso previsível = menos erro
 *
 * A ordenação usa [LocalizacaoEndereco.compareTo], que implementa
 * a serpentina levando em conta corredores ímpares/pares.
 */
@Service
class RouteOptimizationService {

    /**
     * Ordena os endereços pelo roteiro S-shape e atribui sequência numérica.
     *
     * @param localizacoes mapa enderecoId → localização física
     * @param enderecoIds endereços a incluir no roteiro
     * @return lista ordenada de EnderecoId com sequência de visita
     */
    fun otimizar(
        localizacoes : Map<EnderecoId, LocalizacaoEndereco>,
        enderecoIds  : List<EnderecoId>
    ): List<ParadaRoteiro> {
        return enderecoIds
            .mapNotNull { id -> localizacoes[id]?.let { loc -> id to loc } }
            .sortedBy { (_, loc) -> loc }
            .mapIndexed { index, (id, loc) ->
                ParadaRoteiro(sequencia = index + 1, enderecoId = id, localizacao = loc)
            }
    }
}

data class ParadaRoteiro(
    val sequencia  : Int,
    val enderecoId : EnderecoId,
    val localizacao: LocalizacaoEndereco
)

// =============================================================================
// MONTAGEM DA ONDA (WAVE ASSEMBLY)
// =============================================================================

/**
 * Serviço de domínio — Montagem da Onda.
 *
 * Responsável por transformar um conjunto de pedidos + itens reservados
 * no Inventory em uma lista de [TarefaPicking] otimizada para o operador.
 *
 * Lógica de consolidação (modo WAVE / cluster por endereço):
 * - Agrupa todos os itens reservados pelo enderecoId
 * - Por endereço: cria UMA tarefa com múltiplas [InstrucaoColeta] (uma por pedido)
 * - Aplica o roteiro ótimo calculado pelo [RouteOptimizationService]
 *
 * Modo PEDIDO_UNICO:
 * - Não consolida — cada item vira uma tarefa individual, sem agrupamento
 */
@Service
class WaveAssemblyService(
    private val routeOptimizationService: RouteOptimizationService
) {

    fun montarTarefas(
        ondaId         : Long,
        modo           : ModoOnda,
        itensReservados: List<ItemReservado>,
        localizacoes   : Map<EnderecoId, LocalizacaoEndereco>
    ): List<TarefaPicking> {

        return when (modo) {
            ModoOnda.WAVE         -> montarCluster(ondaId, itensReservados, localizacoes)
            ModoOnda.PEDIDO_UNICO -> montarIndividual(ondaId, itensReservados, localizacoes)
        }
    }

    /**
     * Modo WAVE — consolida itens pelo endereço.
     * Uma visita ao endereço atende todos os pedidos que têm item ali.
     */
    private fun montarCluster(
        ondaId         : Long,
        itens          : List<ItemReservado>,
        localizacoes   : Map<EnderecoId, LocalizacaoEndereco>
    ): List<TarefaPicking> {

        // Agrupa por (enderecoId + lote) — mesma posição física
        val grupos = itens.groupBy { EnderecoId(it.enderecoId) to it.loteNumero }

        val enderecoIds = grupos.keys.map { it.first }.distinct()
        val roteiro = routeOptimizationService.otimizar(localizacoes, enderecoIds)
            .associateBy { it.enderecoId }

        return grupos.entries.mapIndexed { idx, (chave, itensDoPonto) ->
            val (enderecoId, loteNumero) = chave
            val primeiro = itensDoPonto.first()
            val parada   = roteiro[enderecoId]
            val loc      = localizacoes[enderecoId]

            TarefaPicking(
                ondaId               = ondaId,
                sequencia            = parada?.sequencia ?: (idx + 1),
                enderecoId           = enderecoId,
                codigoEndereco       = loc?.codigo ?: enderecoId.valor.toString(),
                skuId                = SkuId(primeiro.skuId),
                loteNumero           = loteNumero,
                loteValidade         = primeiro.loteValidade,
                posicaoEstoqueId     = PosicaoEstoqueId(primeiro.posicaoEstoqueId),
                quantidadeSolicitada = itensDoPonto.sumOf { it.quantidade },
                instrucoes           = itensDoPonto.map { item ->
                    InstrucaoColeta(
                        pedidoRef  = PedidoRef(item.pedidoRef),
                        quantidade = item.quantidade,
                        slotLabel  = null   // atribuído ao montar o carrinho (Fase 2)
                    )
                }
            )
        }.sortedBy { it.sequencia }
    }

    /**
     * Modo PEDIDO_UNICO — uma tarefa por item reservado, sem consolidação.
     */
    private fun montarIndividual(
        ondaId         : Long,
        itens          : List<ItemReservado>,
        localizacoes   : Map<EnderecoId, LocalizacaoEndereco>
    ): List<TarefaPicking> {

        val enderecoIds = itens.map { EnderecoId(it.enderecoId) }.distinct()
        val roteiro = routeOptimizationService.otimizar(localizacoes, enderecoIds)
            .associateBy { it.enderecoId }

        return itens.mapIndexed { idx, item ->
            val enderecoId = EnderecoId(item.enderecoId)
            val parada     = roteiro[enderecoId]
            val loc        = localizacoes[enderecoId]

            TarefaPicking(
                ondaId               = ondaId,
                sequencia            = parada?.sequencia ?: (idx + 1),
                enderecoId           = enderecoId,
                codigoEndereco       = loc?.codigo ?: enderecoId.valor.toString(),
                skuId                = SkuId(item.skuId),
                loteNumero           = item.loteNumero,
                loteValidade         = item.loteValidade,
                posicaoEstoqueId     = PosicaoEstoqueId(item.posicaoEstoqueId),
                quantidadeSolicitada = item.quantidade,
                instrucoes           = listOf(
                    InstrucaoColeta(
                        pedidoRef  = PedidoRef(item.pedidoRef),
                        quantidade = item.quantidade,
                        slotLabel  = null
                    )
                )
            )
        }.sortedBy { it.sequencia }
    }
}
