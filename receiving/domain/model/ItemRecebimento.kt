package br.com.wms.receiving.domain.model

import br.com.wms.receiving.domain.exception.ConferenciaInvalidaException
import br.com.wms.receiving.domain.vo.*
import java.time.Instant
import java.time.LocalDate

/**
 * Item de uma OrdemRecebimento — representa um SKU a ser conferido.
 *
 * Um item nasce PENDENTE e avança conforme o operador confere fisicamente.
 * A comparação entre [quantidadeEsperada] e [quantidadeRecebida] determina
 * se há divergência. Para recebimento CEGO, [quantidadeEsperada] é null —
 * não há base de comparação, apenas o que chegou fisicamente.
 *
 * Pertence ao agregado [OrdemRecebimento].
 */
class ItemRecebimento(
    val id                  : Long? = null,
    val ordemId             : Long,
    val skuId               : SkuId,
    val descricaoSku        : String,           // desnormalizado para exibição no coletor
    val quantidadeEsperada  : Int?,             // null no recebimento cego
    status                  : StatusItemRecebimento = StatusItemRecebimento.PENDENTE,
    val quantidadeRecebida  : Int? = null,
    val loteNumero          : String? = null,
    val loteValidade        : LocalDate? = null,
    val enderecoDestino     : EnderecoId? = null,  // definido no putaway
    val sugestaoPutaway     : SugestaoPutaway? = null,
    val motivoRejeicao      : String? = null,
    val conferidoEm         : Instant? = null
) {
    var status: StatusItemRecebimento = status
        private set

    // -------------------------------------------------------------------------
    // Comportamentos
    // -------------------------------------------------------------------------

    /**
     * Registra o resultado da conferência física do item.
     *
     * Para produtos com controle de lote/validade, lote e validade são obrigatórios.
     * A divergência é detectada automaticamente comparando esperado x recebido.
     *
     * @param quantidadeRecebida quantidade contada fisicamente
     * @param loteNumero número do lote (obrigatório se SKU controla lote)
     * @param loteValidade data de validade (obrigatória se SKU controla validade)
     * @param diasToleranciaVencimento rejeita automaticamente lotes que vencem em menos de X dias
     */
    fun conferir(
        quantidadeRecebida      : Int,
        loteNumero              : String?,
        loteValidade            : LocalDate?,
        diasToleranciaVencimento: Int = 30
    ): ItemRecebimento {
        if (status != StatusItemRecebimento.PENDENTE) throw ConferenciaInvalidaException(
            "Item do SKU $skuId já foi conferido (status: ${status.descricao})"
        )
        require(quantidadeRecebida >= 0) { "Quantidade recebida não pode ser negativa" }

        // Valida tolerância de vencimento
        if (loteValidade != null) {
            val diasAteVencer = java.time.temporal.ChronoUnit.DAYS
                .between(LocalDate.now(), loteValidade)
            if (diasAteVencer < diasToleranciaVencimento) {
                return copy(
                    status           = StatusItemRecebimento.REJEITADO,
                    quantidadeRecebida = quantidadeRecebida,
                    loteNumero       = loteNumero,
                    loteValidade     = loteValidade,
                    motivoRejeicao   = "Lote vence em $diasAteVencer dias (tolerância: $diasToleranciaVencimento dias)",
                    conferidoEm      = Instant.now()
                )
            }
        }

        // Determina status: divergente se quantidade diferente do esperado
        val novoStatus = when {
            quantidadeEsperada == null -> StatusItemRecebimento.CONFERIDO   // cego: sem comparação
            quantidadeRecebida == quantidadeEsperada -> StatusItemRecebimento.CONFERIDO
            else -> StatusItemRecebimento.DIVERGENTE
        }

        return copy(
            status             = novoStatus,
            quantidadeRecebida = quantidadeRecebida,
            loteNumero         = loteNumero,
            loteValidade       = loteValidade,
            conferidoEm        = Instant.now()
        )
    }

    /**
     * Rejeita o item — avaria, produto errado, validade inaceitável etc.
     */
    fun rejeitar(motivo: String): ItemRecebimento {
        if (status == StatusItemRecebimento.REJEITADO) throw ConferenciaInvalidaException(
            "Item já está rejeitado"
        )
        return copy(status = StatusItemRecebimento.REJEITADO, motivoRejeicao = motivo)
    }

    /**
     * Define o endereço de destino no putaway.
     */
    fun definirEnderecoDestino(enderecoId: EnderecoId): ItemRecebimento {
        if (status == StatusItemRecebimento.PENDENTE) throw ConferenciaInvalidaException(
            "Item precisa ser conferido antes do putaway"
        )
        if (status == StatusItemRecebimento.REJEITADO) throw ConferenciaInvalidaException(
            "Item rejeitado não pode receber endereço de putaway"
        )
        return copy(enderecoDestino = enderecoId)
    }

    fun atribuirSugestaoPutaway(sugestao: SugestaoPutaway): ItemRecebimento =
        copy(sugestaoPutaway = sugestao)

    // -------------------------------------------------------------------------
    // Consultas
    // -------------------------------------------------------------------------

    fun temDivergencia(): Boolean = status == StatusItemRecebimento.DIVERGENTE
    fun foiRejeitado(): Boolean = status == StatusItemRecebimento.REJEITADO
    fun estaConferido(): Boolean = status in listOf(
        StatusItemRecebimento.CONFERIDO,
        StatusItemRecebimento.DIVERGENTE,
        StatusItemRecebimento.REJEITADO
    )
    fun aguardaPutaway(): Boolean =
        status == StatusItemRecebimento.CONFERIDO && enderecoDestino == null

    fun quantidadeDivergencia(): Int? {
        if (quantidadeEsperada == null || quantidadeRecebida == null) return null
        return quantidadeRecebida - quantidadeEsperada
    }

    // -------------------------------------------------------------------------
    // Copy interno
    // -------------------------------------------------------------------------

    private fun copy(
        status             : StatusItemRecebimento = this.status,
        quantidadeRecebida : Int?                  = this.quantidadeRecebida,
        loteNumero         : String?               = this.loteNumero,
        loteValidade       : LocalDate?            = this.loteValidade,
        enderecoDestino    : EnderecoId?           = this.enderecoDestino,
        sugestaoPutaway    : SugestaoPutaway?      = this.sugestaoPutaway,
        motivoRejeicao     : String?               = this.motivoRejeicao,
        conferidoEm        : Instant?              = this.conferidoEm
    ) = ItemRecebimento(
        id                  = id,
        ordemId             = ordemId,
        skuId               = skuId,
        descricaoSku        = descricaoSku,
        quantidadeEsperada  = quantidadeEsperada,
        status              = status,
        quantidadeRecebida  = quantidadeRecebida,
        loteNumero          = loteNumero,
        loteValidade        = loteValidade,
        enderecoDestino     = enderecoDestino,
        sugestaoPutaway     = sugestaoPutaway,
        motivoRejeicao      = motivoRejeicao,
        conferidoEm         = conferidoEm
    )

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is ItemRecebimento) return false
        return id != null && id == other.id
    }

    override fun hashCode() = id?.hashCode() ?: 0
}

/**
 * Sugestão de endereço de putaway gerada pelo [PutawayStrategyService].
 * Carregada junto com o item — exibida no coletor para o operador confirmar ou trocar.
 */
data class SugestaoPutaway(
    val enderecoId     : EnderecoId,
    val codigoEndereco : String,
    val origem         : OrigemSugestaoPutaway,
    val justificativa  : String
)
