package br.com.wms.inventory.application.query

import br.com.wms.inventory.domain.vo.EstrategiaAlocacao
import br.com.wms.inventory.domain.vo.StatusEstoque
import java.time.Instant

// =============================================================================
// QUERIES — projeções de leitura, sem efeito colateral
// =============================================================================

/** Posição individual de estoque com rastreabilidade completa. */
data class PosicaoEstoqueQuery(
    val id                  : Long,
    val armazemId           : Long,
    val enderecoId          : Long,
    val codigoEndereco      : String?,   // vem do Warehouse Structure via join
    val skuId               : Long,
    val loteNumero          : String,
    val loteValidade        : String?,
    val quantidadeTotal     : Int,
    val quantidadeReservada : Int,
    val quantidadeDisponivel: Int,
    val status              : StatusEstoque,
    val statusDescricao     : String,
    val estaVencido         : Boolean,
    val diasAteVencimento   : Long?,
    val entradaEm           : Instant,
    val atualizadoEm        : Instant
)

/** Saldo consolidado de um SKU — soma de todas as posições no armazém. */
data class SaldoSkuQuery(
    val armazemId           : Long,
    val skuId               : Long,
    val totalDisponivel     : Int,
    val totalReservado      : Int,
    val totalBloqueado      : Int,
    val totalGeral          : Int,
    val quantidadePosicoes  : Int,
    val lotesMaisProximosVencimento: List<LoteResumoQuery>
)

data class LoteResumoQuery(
    val numero          : String,
    val validade        : String?,
    val quantidade      : Int,
    val enderecoId      : Long,
    val codigoEndereco  : String?,
    val diasAteVencimento: Long?
)

/** Ocupação de um endereço — o que está guardado ali. */
data class OcupacaoEnderecoQuery(
    val enderecoId      : Long,
    val codigoEndereco  : String?,
    val itens           : List<PosicaoEstoqueQuery>,
    val totalItens      : Int,
    val estaVazio       : Boolean
)

/** Alerta de vencimento próximo para o painel do gestor. */
data class AlertaVencimentoQuery(
    val skuId           : Long,
    val loteNumero      : String,
    val validade        : String,
    val diasRestantes   : Long,
    val quantidade      : Int,
    val enderecoId      : Long,
    val codigoEndereco  : String?,
    val criticidade     : CriticidadeVencimento
)

enum class CriticidadeVencimento {
    CRITICO,  // ≤ 7 dias
    ALERTA,   // 8-30 dias
    ATENCAO   // 31-60 dias
}

/** Resultado de uma reserva — devolvido para o contexto Picking. */
data class ResultadoReservaQuery(
    val pedidoRef       : String,
    val skuId           : Long,
    val quantidadeTotal : Int,
    val itensReservados : List<ItemReservadoQuery>
)

data class ItemReservadoQuery(
    val posicaoId   : Long,
    val enderecoId  : Long,
    val loteNumero  : String,
    val loteValidade: String?,
    val quantidade  : Int
)
