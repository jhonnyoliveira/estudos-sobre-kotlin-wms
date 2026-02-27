package br.com.wms.receiving.application.command

import br.com.wms.receiving.domain.vo.ModalidadeRecebimento

// =============================================================================
// COMMANDS
// =============================================================================

data class CriarOrdemRecebimentoPOCommand(
    val armazemId     : Long,
    val documentoRef  : String,     // número do PO
    val fornecedorId  : Long,
    val fornecedorNome: String,
    val itens         : List<ItemEsperadoCommand>
)

data class CriarOrdemRecebimentoNFeCommand(
    val armazemId   : Long,
    val chaveNfe    : String        // 44 dígitos — importação automática
)

data class CriarOrdemRecebimentoCegoCommand(
    val armazemId      : Long,
    val fornecedorNome : String?,
    val observacoes    : String? = null
)

data class ItemEsperadoCommand(
    val skuId             : Long,
    val descricaoSku      : String,
    val quantidadeEsperada: Int
)

data class IniciarConferenciaCommand(
    val ordemId: Long
)

data class ConferirItemCommand(
    val ordemId            : Long,
    val itemId             : Long,
    val quantidadeRecebida : Int,
    val loteNumero         : String?,
    val loteValidade       : String?   // ISO-8601 "2026-12-31"
)

data class AdicionarItemCegoCommand(
    val ordemId        : Long,
    val skuId          : Long,
    val descricaoSku   : String,
    val quantidadeRecebida: Int,
    val loteNumero     : String?,
    val loteValidade   : String?
)

data class RejeitarItemCommand(
    val ordemId : Long,
    val itemId  : Long,
    val motivo  : String
)

data class FinalizarConferenciaCommand(
    val ordemId: Long
)

data class AprovarDivergenciaCommand(
    val ordemId     : Long,
    val aprovadoPor : String
)

data class RejeitarRecebimentoCommand(
    val ordemId     : Long,
    val aprovadoPor : String,
    val motivo      : String
)

data class DefinirEnderecoPutawayCommand(
    val ordemId    : Long,
    val itemId     : Long,
    val enderecoId : Long
)

data class ConcluirRecebimentoCommand(
    val ordemId: Long
)

data class CancelarOrdemCommand(
    val ordemId: Long,
    val motivo : String
)
