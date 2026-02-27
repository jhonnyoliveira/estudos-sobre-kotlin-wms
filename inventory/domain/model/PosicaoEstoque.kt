package br.com.wms.inventory.domain.model

import br.com.wms.inventory.domain.event.*
import br.com.wms.inventory.domain.exception.*
import br.com.wms.inventory.domain.vo.*
import java.time.Instant

/**
 * Agregado raiz do contexto Inventory.
 *
 * Representa a presença de um SKU específico, em um endereço específico,
 * com um lote específico. Essa tripla (skuId + enderecoId + lote) é a
 * granularidade mínima de rastreabilidade do sistema.
 *
 * Por que não apenas "produto X tem Y unidades no endereço Z"?
 * Porque distribuidoras precisam saber *qual* lote está em cada endereço
 * para aplicar FEFO corretamente e para rastrear recalls por lote.
 *
 * Invariantes protegidas por este agregado:
 * - Quantidade total nunca é negativa
 * - Quantidade reservada nunca excede a disponível
 * - Transições de status seguem as regras de negócio
 * - Estoque vencido não pode ser reservado
 *
 * O que este agregado NÃO sabe:
 * - Qual pedido originou uma reserva (isso é responsabilidade do contexto Picking/Orders)
 * - As regras de endereçamento do armazém (isso é Warehouse Structure)
 * - Como roteirizar picking (isso é Picking)
 */
class PosicaoEstoque(
    val id: Long? = null,
    val armazemId: ArmazemId,
    val enderecoId: EnderecoId,
    val skuId: SkuId,
    val lote: Lote,
    quantidadeTotal: Quantidade,
    quantidadeReservada: Quantidade = Quantidade.ZERO,
    val status: StatusEstoque = StatusEstoque.DISPONIVEL,
    val entradaEm: Instant = Instant.now(),
    val atualizadoEm: Instant = Instant.now()
) {
    var quantidadeTotal: Quantidade = quantidadeTotal
        private set

    var quantidadeReservada: Quantidade = quantidadeReservada
        private set

    private val _eventos: MutableList<Any> = mutableListOf()
    val eventos: List<Any> get() = _eventos.toList()

    init {
        require(quantidadeTotal > Quantidade.ZERO) {
            "Posição de estoque deve ter quantidade maior que zero ao ser criada"
        }
        require(quantidadeReservada <= quantidadeTotal) {
            "Quantidade reservada ($quantidadeReservada) não pode exceder a total ($quantidadeTotal)"
        }
    }

    // -------------------------------------------------------------------------
    // Consultas derivadas
    // -------------------------------------------------------------------------

    val quantidadeDisponivel: Quantidade
        get() = quantidadeTotal - quantidadeReservada

    fun estaDisponivel(): Boolean =
        status == StatusEstoque.DISPONIVEL && quantidadeDisponivel > Quantidade.ZERO

    fun computaNoSaldoDisponivel(): Boolean = status.computaDisponivel

    fun temEstoqueDisponivel(quantidade: Quantidade): Boolean =
        estaDisponivel() && quantidadeDisponivel >= quantidade

    fun estaVencido(): Boolean = lote.estaVencido()

    fun venceEmDias(dias: Int): Boolean = lote.venceEm(dias)

    // -------------------------------------------------------------------------
    // Comportamentos de escrita
    // -------------------------------------------------------------------------

    /**
     * Reserva uma quantidade para um pedido.
     *
     * A reserva "trava" o estoque — ele continua no endereço fisicamente,
     * mas não aparece mais como disponível para outros pedidos.
     * A baixa definitiva acontece somente na confirmação do picking.
     *
     * @param quantidade quantidade a reservar
     * @param pedidoRef referência ao pedido que originou a reserva (para rastreabilidade)
     */
    fun reservar(quantidade: Quantidade, pedidoRef: String): PosicaoEstoque {
        if (!status.podeReservar()) throw OperacaoDeEstoqueInvalidaException(
            "Posição com status '${status.descricao}' não pode ser reservada"
        )
        if (lote.estaVencido()) throw EstoqueVencidoException(lote)
        if (quantidadeDisponivel < quantidade) throw EstoqueInsuficienteException(
            skuId, enderecoId, quantidade, quantidadeDisponivel
        )

        val atualizado = copy(
            quantidadeReservada = quantidadeReservada + quantidade,
            atualizadoEm = Instant.now()
        )
        atualizado._eventos.add(
            EstoqueReservado(
                posicaoId   = id!!,
                skuId       = skuId.valor,
                enderecoId  = enderecoId.valor,
                lote        = lote.numero,
                quantidade  = quantidade.valor,
                pedidoRef   = pedidoRef
            )
        )
        return atualizado
    }

    /**
     * Cancela uma reserva existente, devolvendo a quantidade ao saldo disponível.
     * Chamado quando um pedido é cancelado ou quando o picking não encontra o item.
     */
    fun cancelarReserva(quantidade: Quantidade, pedidoRef: String): PosicaoEstoque {
        if (!status.podeCancelarReserva()) throw OperacaoDeEstoqueInvalidaException(
            "Posição com status '${status.descricao}' não tem reserva para cancelar"
        )
        if (quantidadeReservada < quantidade) throw OperacaoDeEstoqueInvalidaException(
            "Quantidade reservada ($quantidadeReservada) é menor que o cancelamento solicitado ($quantidade)"
        )

        val atualizado = copy(
            quantidadeReservada = quantidadeReservada - quantidade,
            atualizadoEm = Instant.now()
        )
        atualizado._eventos.add(
            ReservaEstoqueCancelada(
                posicaoId  = id!!,
                skuId      = skuId.valor,
                enderecoId = enderecoId.valor,
                lote       = lote.numero,
                quantidade = quantidade.valor,
                pedidoRef  = pedidoRef
            )
        )
        return atualizado
    }

    /**
     * Confirma a saída física do estoque — chamado na confirmação do picking.
     * Reduz tanto a quantidade total quanto a reservada.
     * Se a posição zerar, emite evento para possível limpeza.
     */
    fun consumir(quantidade: Quantidade, pedidoRef: String): PosicaoEstoque {
        if (!status.podeConsumirse()) throw OperacaoDeEstoqueInvalidaException(
            "Posição com status '${status.descricao}' não pode ser consumida. " +
            "Estoque deve estar reservado antes de ser consumido."
        )
        if (quantidadeReservada < quantidade) throw OperacaoDeEstoqueInvalidaException(
            "Quantidade reservada ($quantidadeReservada) insuficiente para consumo de $quantidade"
        )

        val novaTotal     = quantidadeTotal - quantidade
        val novaReservada = quantidadeReservada - quantidade
        val novoStatus    = if (novaTotal.eZero()) StatusEstoque.CONSUMIDO else status

        val atualizado = copy(
            quantidadeTotal     = novaTotal,
            quantidadeReservada = novaReservada,
            status              = novoStatus,
            atualizadoEm        = Instant.now()
        )
        atualizado._eventos.add(
            EstoqueConsumido(
                posicaoId  = id!!,
                skuId      = skuId.valor,
                enderecoId = enderecoId.valor,
                lote       = lote.numero,
                quantidade = quantidade.valor,
                pedidoRef  = pedidoRef
            )
        )
        return atualizado
    }

    /**
     * Ajuste de estoque — para correções de inventário ou recebimento adicional.
     * Pode ser positivo (entrada) ou negativo (saída/quebra).
     * Exige motivo para rastreabilidade de auditoria.
     */
    fun ajustar(delta: Int, motivo: MotivoAjuste, observacao: String? = null): PosicaoEstoque {
        val novaQuantidade = Quantidade(quantidadeTotal.valor + delta)
        // Quantidade() já protege contra negativo

        // Não pode ajustar para menos do que está reservado
        if (novaQuantidade < quantidadeReservada) throw OperacaoDeEstoqueInvalidaException(
            "Ajuste resultaria em quantidade total ($novaQuantidade) menor que a reservada ($quantidadeReservada)"
        )

        val atualizado = copy(
            quantidadeTotal = novaQuantidade,
            atualizadoEm    = Instant.now()
        )
        atualizado._eventos.add(
            EstoqueAjustado(
                posicaoId       = id!!,
                skuId           = skuId.valor,
                enderecoId      = enderecoId.valor,
                lote            = lote.numero,
                deltaQuantidade = delta,
                motivo          = motivo.name,
                observacao      = observacao
            )
        )
        return atualizado
    }

    /**
     * Bloqueia o estoque por motivo de qualidade ou auditoria.
     * Estoque bloqueado não entra no saldo disponível.
     */
    fun bloquear(motivo: String): PosicaoEstoque {
        if (!status.podeBloquearse()) throw OperacaoDeEstoqueInvalidaException(
            "Posição com status '${status.descricao}' não pode ser bloqueada"
        )
        if (quantidadeReservada > Quantidade.ZERO) throw OperacaoDeEstoqueInvalidaException(
            "Posição com estoque reservado não pode ser bloqueada. Cancele as reservas primeiro."
        )

        val atualizado = copy(status = StatusEstoque.BLOQUEADO, atualizadoEm = Instant.now())
        atualizado._eventos.add(
            EstoqueBloqueado(posicaoId = id!!, skuId = skuId.valor, motivo = motivo)
        )
        return atualizado
    }

    fun desbloquear(): PosicaoEstoque {
        if (!status.podeDesbloquear()) throw OperacaoDeEstoqueInvalidaException(
            "Posição com status '${status.descricao}' não pode ser desbloqueada"
        )
        return copy(status = StatusEstoque.DISPONIVEL, atualizadoEm = Instant.now())
    }

    // -------------------------------------------------------------------------
    // Utilitários
    // -------------------------------------------------------------------------

    fun limparEventos() = _eventos.clear()

    /**
     * Cria uma cópia com campos alterados — mantém imutabilidade nos comportamentos.
     * O uso de copy() interno é intencional: a classe não é data class para
     * proteger as invariantes via comportamentos com validação.
     */
    private fun copy(
        quantidadeTotal: Quantidade = this.quantidadeTotal,
        quantidadeReservada: Quantidade = this.quantidadeReservada,
        status: StatusEstoque = this.status,
        atualizadoEm: Instant = this.atualizadoEm
    ) = PosicaoEstoque(
        id                  = this.id,
        armazemId           = this.armazemId,
        enderecoId          = this.enderecoId,
        skuId               = this.skuId,
        lote                = this.lote,
        quantidadeTotal     = quantidadeTotal,
        quantidadeReservada = quantidadeReservada,
        status              = status,
        entradaEm           = this.entradaEm,
        atualizadoEm        = atualizadoEm
    ).also { it._eventos.addAll(this._eventos) }

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is PosicaoEstoque) return false
        return id != null && id == other.id
    }

    override fun hashCode(): Int = id?.hashCode() ?: 0

    override fun toString(): String =
        "PosicaoEstoque(id=$id, sku=$skuId, endereco=$enderecoId, lote=${lote.numero}, " +
        "total=$quantidadeTotal, reservado=$quantidadeReservada, status=$status)"
}

/**
 * Motivos válidos para ajuste de estoque.
 * Rastreabilidade de auditoria — todo ajuste precisa de motivo.
 */
enum class MotivoAjuste(val descricao: String) {
    INVENTARIO          ("Acerto de inventário"),
    AVARIA              ("Avaria / quebra física"),
    DEVOLUCAO_CLIENTE   ("Devolução de cliente"),
    ERRO_RECEBIMENTO    ("Correção de erro no recebimento"),
    VENCIMENTO          ("Descarte por vencimento"),
    TRANSFERENCIA       ("Transferência entre endereços"),
    AJUSTE_SISTEMA      ("Ajuste administrativo de sistema")
}
