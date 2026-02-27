package br.com.wms.picking.domain.port

import br.com.wms.picking.domain.model.OndaSeparacao
import br.com.wms.picking.domain.vo.*

interface OndaSeparacaoRepository {
    fun salvar(onda: OndaSeparacao): OndaSeparacao
    fun buscarPorId(id: Long): OndaSeparacao?
    fun listarPorArmazem(armazemId: ArmazemId): List<OndaSeparacao>
    fun listarPorOperador(operadorId: OperadorId): List<OndaSeparacao>
    fun listarPorStatus(armazemId: ArmazemId, status: StatusOnda): List<OndaSeparacao>
    fun listarEmAndamentoPorOperador(operadorId: OperadorId): List<OndaSeparacao>
}

interface EventPublisher {
    fun publicar(evento: Any)
    fun publicarTodos(eventos: List<Any>) = eventos.forEach { publicar(it) }
}

/**
 * Porta de saída para consulta de localizações do Warehouse Structure.
 *
 * O Picking precisa saber onde cada endereço está fisicamente para
 * calcular o roteiro. Não importa o modelo completo do outro contexto —
 * apenas a [LocalizacaoEndereco].
 *
 * A implementação faz uma query direta na tabela enderecos_armazenagem
 * (mesmo banco, contextos distintos) ou uma chamada HTTP se forem serviços separados.
 */
interface LocalizacaoEnderecoPort {
    fun buscarLocalizacoes(enderecoIds: List<EnderecoId>): Map<EnderecoId, LocalizacaoEndereco>
}

/**
 * Porta de saída para comunicação com o contexto Inventory.
 *
 * O Picking delega ao Inventory toda operação de estoque.
 * Essa porta isola o Picking das mudanças no Inventory.
 */
interface InventoryPort {
    /**
     * Solicita a reserva de estoque para uma lista de itens do pedido.
     * Retorna os itens com a posição de estoque alocada para cada um.
     */
    fun reservarEstoque(itens: List<ItemParaReserva>): List<ItemReservado>

    /** Cancela todas as reservas associadas a uma onda. */
    fun cancelarReservasOnda(ondaId: Long)

    /** Confirma o consumo efetivo após coleta — baixa definitiva. */
    fun consumirEstoque(posicaoEstoqueId: Long, quantidade: Int, ondaRef: String)

    /** Cancela parcialmente (divergência — produto não encontrado). */
    fun cancelarReservaParcial(posicaoEstoqueId: Long, quantidadeCancelada: Int, ondaRef: String)
}

data class ItemParaReserva(
    val skuId      : Long,
    val quantidade : Int,
    val pedidoRef  : String,
    val estrategia : String   // "FEFO" ou "FIFO"
)

data class ItemReservado(
    val skuId            : Long,
    val pedidoRef        : String,
    val posicaoEstoqueId : Long,
    val enderecoId       : Long,
    val loteNumero       : String,
    val loteValidade     : String?,
    val quantidade       : Int
)
