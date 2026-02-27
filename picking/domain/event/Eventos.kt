package br.com.wms.picking.domain.event

import java.time.Instant

/**
 * Eventos de domínio do contexto Picking.
 *
 * Fluxos de integração relevantes:
 *
 * [OndaConfirmada] → Inventory reserva o estoque
 * [TarefaColetada] → Inventory consome o estoque reservado (baixa definitiva)
 * [DivergenciaRegistrada] → Inventory cancela a reserva da quantidade não encontrada
 * [OndaConcluida] → Shipping é notificado que os pedidos estão prontos para expedição
 * [OndaCancelada] → Inventory cancela todas as reservas da onda
 */

data class OndaConfirmada(
    val ondaId     : Long,
    val pedidosRef : List<String>,
    val ocorridoEm : Instant = Instant.now()
)

data class OndaIniciada(
    val ondaId     : Long,
    val operadorId : Long,
    val ocorridoEm : Instant = Instant.now()
)

data class TarefaColetada(
    val ondaId             : Long,
    val tarefaId           : Long,
    val enderecoId         : Long,
    val codigoEndereco     : String,
    val posicaoEstoqueId   : Long,
    val quantidadeColetada : Int,
    val ocorridoEm         : Instant = Instant.now()
)

data class DivergenciaRegistrada(
    val ondaId               : Long,
    val tarefaId             : Long,
    val enderecoId           : Long,
    val codigoEndereco       : String,
    val quantidadeSolicitada : Int,
    val quantidadeEncontrada : Int,
    val motivo               : String,
    val ocorridoEm           : Instant = Instant.now()
)

data class OndaConcluida(
    val ondaId         : Long,
    val comDivergencias: Boolean,
    val ocorridoEm     : Instant = Instant.now()
)

data class OndaCancelada(
    val ondaId     : Long,
    val motivo     : String,
    val ocorridoEm : Instant = Instant.now()
)
