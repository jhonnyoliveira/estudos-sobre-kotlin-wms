package br.com.wms.picking.domain.model

import br.com.wms.picking.domain.exception.OperacaoPickingInvalidaException
import br.com.wms.picking.domain.vo.*
import java.time.Instant

/**
 * Entidade TarefaPicking — representa uma parada do operador em um endereço.
 *
 * No modo cluster (por endereço), uma única tarefa pode atender itens de
 * vários pedidos diferentes. O operador chega ao endereço, coleta o total
 * indicado e distribui entre os pedidos conforme as [instrucoes].
 *
 * Pertence ao agregado [OndaSeparacao].
 *
 * Invariantes:
 * - Quantidade coletada nunca excede a solicitada
 * - Só pode ser confirmada se estiver PENDENTE ou EM_COLETA
 * - Divergência exige motivo obrigatório
 */
class TarefaPicking(
    val id                : Long? = null,
    val ondaId            : Long,
    val sequencia         : Int,              // posição no roteiro otimizado
    val enderecoId        : EnderecoId,
    val codigoEndereco    : String,
    val skuId             : SkuId,
    val loteNumero        : String,
    val loteValidade      : String?,
    val posicaoEstoqueId  : PosicaoEstoqueId, // referência ao Inventory
    val quantidadeSolicitada: Int,
    val instrucoes        : List<InstrucaoColeta>, // distribuição por pedido
    status                : StatusTarefa = StatusTarefa.PENDENTE,
    val iniciadaEm        : Instant? = null,
    val concluidaEm       : Instant? = null,
    val quantidadeColetada: Int? = null,
    val divergencia       : RegistroDivergencia? = null
) {
    var status: StatusTarefa = status
        private set

    // -------------------------------------------------------------------------
    // Comportamentos
    // -------------------------------------------------------------------------

    fun iniciarColeta(): TarefaPicking {
        if (status != StatusTarefa.PENDENTE) throw OperacaoPickingInvalidaException(
            "Tarefa no endereço '$codigoEndereco' não pode ser iniciada — status: ${status.descricao}"
        )
        return copy(status = StatusTarefa.EM_COLETA, iniciadaEm = Instant.now())
    }

    /**
     * Confirma a coleta com a quantidade exata solicitada.
     */
    fun confirmar(): TarefaPicking {
        exigirEmColeta()
        return copy(
            status             = StatusTarefa.COLETADA,
            quantidadeColetada = quantidadeSolicitada,
            concluidaEm        = Instant.now()
        )
    }

    /**
     * Registra divergência — quantidade diferente ou produto ausente.
     * A onda continua; a divergência é tratada pelo supervisor.
     */
    fun registrarDivergencia(
        quantidadeEncontrada: Int,
        motivo: MotivoDivergencia,
        observacao: String? = null
    ): TarefaPicking {
        exigirEmColeta()
        require(quantidadeEncontrada < quantidadeSolicitada) {
            "Use confirmar() quando a quantidade encontrada é igual à solicitada"
        }
        require(quantidadeEncontrada >= 0) {
            "Quantidade encontrada não pode ser negativa"
        }

        val novoStatus = if (quantidadeEncontrada == 0)
            StatusTarefa.NAO_ENCONTRADO
        else
            StatusTarefa.DIVERGENTE

        return copy(
            status             = novoStatus,
            quantidadeColetada = quantidadeEncontrada,
            concluidaEm        = Instant.now(),
            divergencia        = RegistroDivergencia(
                quantidadeSolicitada  = quantidadeSolicitada,
                quantidadeEncontrada  = quantidadeEncontrada,
                motivo                = motivo,
                observacao            = observacao,
                registradaEm          = Instant.now()
            )
        )
    }

    // -------------------------------------------------------------------------
    // Consultas
    // -------------------------------------------------------------------------

    fun estaConcluida(): Boolean =
        status in listOf(StatusTarefa.COLETADA, StatusTarefa.DIVERGENTE, StatusTarefa.NAO_ENCONTRADO)

    fun temDivergencia(): Boolean = divergencia != null

    fun quantidadeEfetiva(): Int = quantidadeColetada ?: 0

    // -------------------------------------------------------------------------
    // Privados
    // -------------------------------------------------------------------------

    private fun exigirEmColeta() {
        if (status != StatusTarefa.EM_COLETA && status != StatusTarefa.PENDENTE)
            throw OperacaoPickingInvalidaException(
                "Tarefa no endereço '$codigoEndereco' não pode ser finalizada — status: ${status.descricao}"
            )
    }

    private fun copy(
        status             : StatusTarefa    = this.status,
        iniciadaEm         : Instant?        = this.iniciadaEm,
        concluidaEm        : Instant?        = this.concluidaEm,
        quantidadeColetada : Int?            = this.quantidadeColetada,
        divergencia        : RegistroDivergencia? = this.divergencia
    ) = TarefaPicking(
        id                   = id,
        ondaId               = ondaId,
        sequencia            = sequencia,
        enderecoId           = enderecoId,
        codigoEndereco       = codigoEndereco,
        skuId                = skuId,
        loteNumero           = loteNumero,
        loteValidade         = loteValidade,
        posicaoEstoqueId     = posicaoEstoqueId,
        quantidadeSolicitada = quantidadeSolicitada,
        instrucoes           = instrucoes,
        status               = status,
        iniciadaEm           = iniciadaEm,
        concluidaEm          = concluidaEm,
        quantidadeColetada   = quantidadeColetada,
        divergencia          = divergencia
    )

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is TarefaPicking) return false
        return id != null && id == other.id
    }

    override fun hashCode() = id?.hashCode() ?: 0
}

/**
 * Instrução de distribuição para um pedido específico dentro de uma tarefa.
 *
 * No modo cluster, o operador coleta do endereço e distribui entre slots/pedidos.
 * Exemplo: "desta posição, 6 unidades vão para o Pedido-1042, 4 para o Pedido-1055".
 */
data class InstrucaoColeta(
    val pedidoRef       : PedidoRef,
    val quantidade      : Int,
    val slotLabel       : String?   // identificação visual no carrinho (ex: "Slot A")
)

/** Registro imutável de divergência — auditoria. */
data class RegistroDivergencia(
    val quantidadeSolicitada : Int,
    val quantidadeEncontrada : Int,
    val motivo               : MotivoDivergencia,
    val observacao           : String?,
    val registradaEm         : Instant
)
