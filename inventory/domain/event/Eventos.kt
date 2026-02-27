package br.com.wms.inventory.domain.event

import java.time.Instant

/**
 * Eventos de domínio do contexto Inventory.
 *
 * Cada evento representa um fato imutável que já ocorreu.
 * São a principal forma de comunicação com outros contextos:
 *
 * - Receiving publica → Inventory escuta [EstoqueRecebido]
 * - Picking publica confirmação → Inventory escuta e executa [EstoqueConsumido]
 * - Inventory publica → Painel escuta [EstoqueAbaixoDoMinimo], [AlertaVencimentoProximo]
 */

data class EstoqueRecebido(
    val posicaoId  : Long,
    val skuId      : Long,
    val enderecoId : Long,
    val lote       : String,
    val validade   : String?,
    val quantidade : Int,
    val ocorridoEm : Instant = Instant.now()
)

data class EstoqueReservado(
    val posicaoId  : Long,
    val skuId      : Long,
    val enderecoId : Long,
    val lote       : String,
    val quantidade : Int,
    val pedidoRef  : String,
    val ocorridoEm : Instant = Instant.now()
)

data class ReservaEstoqueCancelada(
    val posicaoId  : Long,
    val skuId      : Long,
    val enderecoId : Long,
    val lote       : String,
    val quantidade : Int,
    val pedidoRef  : String,
    val ocorridoEm : Instant = Instant.now()
)

data class EstoqueConsumido(
    val posicaoId  : Long,
    val skuId      : Long,
    val enderecoId : Long,
    val lote       : String,
    val quantidade : Int,
    val pedidoRef  : String,
    val ocorridoEm : Instant = Instant.now()
)

data class EstoqueAjustado(
    val posicaoId       : Long,
    val skuId           : Long,
    val enderecoId      : Long,
    val lote            : String,
    val deltaQuantidade : Int,
    val motivo          : String,
    val observacao      : String?,
    val ocorridoEm      : Instant = Instant.now()
)

data class EstoqueBloqueado(
    val posicaoId  : Long,
    val skuId      : Long,
    val motivo     : String,
    val ocorridoEm : Instant = Instant.now()
)

data class EstoqueMovido(
    val skuId           : Long,
    val lote            : String,
    val enderecoOrigemId: Long,
    val enderecoDestinoId: Long,
    val quantidade      : Int,
    val ocorridoEm      : Instant = Instant.now()
)

/**
 * Alerta publicado pelo domínio quando um lote se aproxima do vencimento.
 * O painel de gestão escuta esse evento para exibir alertas ao gestor.
 */
data class AlertaVencimentoProximo(
    val skuId       : Long,
    val lote        : String,
    val validade    : String,
    val diasRestantes: Long,
    val quantidade  : Int,
    val enderecoId  : Long,
    val ocorridoEm  : Instant = Instant.now()
)
