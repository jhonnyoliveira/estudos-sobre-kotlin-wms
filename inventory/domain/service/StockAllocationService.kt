package br.com.wms.inventory.domain.service

import br.com.wms.inventory.domain.exception.AlocacaoInsuficienteException
import br.com.wms.inventory.domain.model.PosicaoEstoque
import br.com.wms.inventory.domain.port.PosicaoEstoqueRepository
import br.com.wms.inventory.domain.vo.*
import org.springframework.stereotype.Service

/**
 * Serviço de domínio — Alocação de Estoque.
 *
 * Responsável por responder: "dado que preciso de X unidades do SKU Y,
 * de quais posições devo retirar, em qual ordem?"
 *
 * Essa lógica não pertence a nenhum agregado isolado porque atravessa
 * múltiplas instâncias de PosicaoEstoque. É o caso clássico de serviço
 * de domínio no DDD.
 *
 * O serviço aplica a estratégia configurada (FEFO ou FIFO) e devolve
 * um plano de alocação — uma lista de quanto retirar de cada posição.
 * A efetivação da reserva acontece nos use cases, não aqui.
 */
@Service
class StockAllocationService(
    private val repository: PosicaoEstoqueRepository
) {

    /**
     * Calcula o plano de alocação para atender uma demanda.
     *
     * @param armazemId armazém onde buscar o estoque
     * @param skuId produto a alocar
     * @param quantidadeNecessaria total de unidades necessárias
     * @param estrategia FEFO ou FIFO
     * @return lista de [ItemAlocacao] descrevendo de onde e quanto retirar
     * @throws AlocacaoInsuficienteException se não há estoque suficiente disponível
     */
    fun calcularAlocacao(
        armazemId: ArmazemId,
        skuId: SkuId,
        quantidadeNecessaria: Quantidade,
        estrategia: EstrategiaAlocacao
    ): PlanoAlocacao {

        val posicoes = repository.listarDisponiveisParaAlocacao(armazemId, skuId, estrategia)
            .filter { !it.estaVencido() }  // nunca aloca vencido, independente da estratégia

        val totalDisponivel = posicoes
            .sumOf { it.quantidadeDisponivel.valor }
            .let { Quantidade(it) }

        if (totalDisponivel < quantidadeNecessaria) {
            throw AlocacaoInsuficienteException(skuId, quantidadeNecessaria, totalDisponivel)
        }

        // Percorre as posições na ordem já definida pelo repositório (FEFO ou FIFO)
        // e distribui a demanda entre elas
        val itens = mutableListOf<ItemAlocacao>()
        var restante = quantidadeNecessaria.valor

        for (posicao in posicoes) {
            if (restante == 0) break

            val aRetirar = minOf(restante, posicao.quantidadeDisponivel.valor)
            itens.add(
                ItemAlocacao(
                    posicaoId  = posicao.id!!,
                    enderecoId = posicao.enderecoId,
                    lote       = posicao.lote,
                    quantidade = Quantidade(aRetirar)
                )
            )
            restante -= aRetirar
        }

        return PlanoAlocacao(
            skuId      = skuId,
            estrategia = estrategia,
            itens      = itens,
            totalAlocado = quantidadeNecessaria
        )
    }

    /**
     * Verifica se há estoque suficiente sem gerar um plano completo.
     * Útil para validação rápida antes de confirmar um pedido.
     */
    fun temEstoqueSuficiente(
        armazemId: ArmazemId,
        skuId: SkuId,
        quantidade: Quantidade,
        estrategia: EstrategiaAlocacao
    ): Boolean {
        val disponivel = repository.calcularSaldoDisponivel(armazemId, skuId)
        return disponivel >= quantidade.valor
    }
}

// =============================================================================
// Objetos do plano de alocação
// =============================================================================

/**
 * Plano de alocação calculado pelo serviço.
 * Imutável — representa uma intenção, não uma efetivação.
 */
data class PlanoAlocacao(
    val skuId        : SkuId,
    val estrategia   : EstrategiaAlocacao,
    val itens        : List<ItemAlocacao>,
    val totalAlocado : Quantidade
) {
    val quantidadeDePosicoes: Int get() = itens.size

    /**
     * Retorna os IDs das posições envolvidas na alocação —
     * usados pelo use case para buscar e reservar as posições.
     */
    fun posicaoIds(): List<Long> = itens.map { it.posicaoId }
}

/**
 * Um item do plano: de qual posição retirar e quanto.
 */
data class ItemAlocacao(
    val posicaoId  : Long,
    val enderecoId : EnderecoId,
    val lote       : Lote,
    val quantidade : Quantidade
)
