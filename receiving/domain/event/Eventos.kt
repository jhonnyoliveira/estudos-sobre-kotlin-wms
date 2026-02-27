package br.com.wms.receiving.domain.event

import java.time.Instant

data class ConferenciaIniciada(
    val ordemId    : Long,
    val armazemId  : Long,
    val ocorridoEm : Instant = Instant.now()
)

data class ConferenciaFinalizada(
    val ordemId         : Long,
    val comDivergencias : Boolean,
    val bloqueada       : Boolean,   // true = foi para PENDENTE_APROVACAO
    val ocorridoEm      : Instant = Instant.now()
)

data class DivergenciaAprovada(
    val ordemId    : Long,
    val aprovadoPor: String,
    val ocorridoEm : Instant = Instant.now()
)

data class RecebimentoRejeitado(
    val ordemId     : Long,
    val rejeitadoPor: String,
    val motivo      : String,
    val ocorridoEm  : Instant = Instant.now()
)

/**
 * Evento principal do contexto Receiving.
 *
 * Publicado quando o recebimento é concluído com todos os itens endereçados.
 * O contexto Inventory escuta esse evento e cria as PosicaoEstoque correspondentes,
 * tornando o estoque disponível para picking.
 *
 * Esse é o principal ponto de integração entre Receiving e Inventory.
 */
data class RecebimentoConcluido(
    val ordemId    : Long,
    val armazemId  : Long,
    val modalidade : String,
    val itens      : List<ItemRecebidoEvent>,
    val ocorridoEm : Instant = Instant.now()
)

data class ItemRecebidoEvent(
    val skuId        : Long,
    val enderecoId   : Long,
    val loteNumero   : String,
    val loteValidade : String?,
    val quantidade   : Int
)

data class RecebimentoCancelado(
    val ordemId    : Long,
    val motivo     : String,
    val ocorridoEm : Instant = Instant.now()
)
