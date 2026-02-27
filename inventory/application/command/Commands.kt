package br.com.wms.inventory.application.command

import br.com.wms.inventory.domain.model.MotivoAjuste
import br.com.wms.inventory.domain.vo.EstrategiaAlocacao

// =============================================================================
// COMMANDS — intenções de alterar estado
// =============================================================================

/**
 * Entrada de estoque — chamado pelo contexto Receiving após conferência.
 * Pode criar uma nova PosicaoEstoque ou incrementar uma existente (mesmo SKU+endereço+lote).
 */
data class EntrarEstoqueCommand(
    val armazemId          : Long,
    val enderecoId         : Long,
    val skuId              : Long,
    val loteNumero         : String,
    val loteValidade       : String?,   // ISO-8601: "2026-03-15" — nullable para produtos sem validade
    val quantidade         : Int
)

/**
 * Reservar estoque para um pedido.
 * Chamado por Picking/Orders quando um pedido de venda é confirmado.
 */
data class ReservarEstoqueCommand(
    val armazemId          : Long,
    val skuId              : Long,
    val quantidade         : Int,
    val pedidoRef          : String,
    val estrategiaAlocacao : EstrategiaAlocacao
)

/**
 * Cancelar reserva — pedido cancelado ou item não encontrado no picking.
 */
data class CancelarReservaCommand(
    val armazemId  : Long,
    val skuId      : Long,
    val pedidoRef  : String,
    val quantidade : Int
)

/**
 * Consumir estoque reservado — confirmar saída física no picking.
 */
data class ConsumirEstoqueCommand(
    val posicaoId  : Long,
    val quantidade : Int,
    val pedidoRef  : String
)

/**
 * Mover estoque entre endereços — putaway, reabastecimento de picking, reorganização.
 */
data class MoverEstoqueCommand(
    val posicaoOrigemId    : Long,
    val enderecoDestinoId  : Long,
    val quantidade         : Int
)

/**
 * Ajuste manual de estoque — inventário, avaria, correção.
 */
data class AjustarEstoqueCommand(
    val posicaoId  : Long,
    val delta      : Int,           // positivo = entrada, negativo = saída
    val motivo     : MotivoAjuste,
    val observacao : String? = null
)

data class BloquearEstoqueCommand(
    val posicaoId : Long,
    val motivo    : String
)

data class DesbloquearEstoqueCommand(
    val posicaoId : Long
)
