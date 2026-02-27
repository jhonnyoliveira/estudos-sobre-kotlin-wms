package br.com.wms.picking.application.command

import br.com.wms.picking.domain.vo.ModoOnda
import br.com.wms.picking.domain.vo.MotivoDivergencia

// =============================================================================
// COMMANDS
// =============================================================================

/**
 * Cria uma nova onda de separação a partir de pedidos selecionados.
 * O use case reserva o estoque, monta e otimiza o roteiro.
 */
data class CriarOndaCommand(
    val armazemId  : Long,
    val modo       : ModoOnda,
    val pedidos    : List<ItemPedidoCommand>,
    val operadorId : Long? = null   // pode ser atribuído na criação ou depois
)

data class ItemPedidoCommand(
    val pedidoRef  : String,
    val skuId      : Long,
    val quantidade : Int,
    val estrategia : String = "FEFO"   // estratégia padrão — pode ser sobrescrito por produto
)

data class AtribuirOperadorCommand(
    val ondaId     : Long,
    val operadorId : Long
)

data class IniciarOndaCommand(
    val ondaId     : Long,
    val operadorId : Long
)

data class IniciarTarefaCommand(
    val ondaId   : Long,
    val tarefaId : Long
)

data class ConfirmarTarefaCommand(
    val ondaId   : Long,
    val tarefaId : Long
)

data class RegistrarDivergenciaCommand(
    val ondaId               : Long,
    val tarefaId             : Long,
    val quantidadeEncontrada : Int,
    val motivo               : MotivoDivergencia,
    val observacao           : String? = null
)

data class CancelarOndaCommand(
    val ondaId : Long,
    val motivo : String
)
