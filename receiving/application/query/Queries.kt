package br.com.wms.receiving.application.query

import br.com.wms.receiving.domain.vo.*
import java.time.Instant

data class OrdemRecebimentoResumoQuery(
    val id                  : Long,
    val armazemId           : Long,
    val modalidade          : ModalidadeRecebimento,
    val modalidadeDescricao : String,
    val documentoRef        : String?,
    val fornecedorNome      : String?,
    val status              : StatusOrdemRecebimento,
    val statusDescricao     : String,
    val totalItens          : Int,
    val itensConferidos     : Int,
    val itensDivergentes    : Int,
    val itensRejeitados     : Int,
    val progressoPercent    : Int,
    val temDivergencias     : Boolean,
    val criadaEm            : Instant,
    val iniciadaEm          : Instant?
)

data class OrdemRecebimentoDetalheQuery(
    val id                  : Long,
    val armazemId           : Long,
    val modalidade          : ModalidadeRecebimento,
    val modalidadeDescricao : String,
    val documentoRef        : String?,
    val fornecedorNome      : String?,
    val status              : StatusOrdemRecebimento,
    val statusDescricao     : String,
    val itens               : List<ItemRecebimentoQuery>,
    val progressoPercent    : Int,
    val totalItens          : Int,
    val itensConferidos     : Int,
    val itensDivergentes    : Int,
    val itensRejeitados     : Int,
    val temDivergencias     : Boolean,
    val configuracao        : ConfiguracaoQuery,
    val aprovadaPor         : String?,
    val aprovadaEm          : Instant?,
    val criadaEm            : Instant,
    val iniciadaEm          : Instant?,
    val concluidaEm         : Instant?
)

data class ItemRecebimentoQuery(
    val id                  : Long,
    val skuId               : Long,
    val descricaoSku        : String,
    val quantidadeEsperada  : Int?,
    val quantidadeRecebida  : Int?,
    val quantidadeDivergencia: Int?,
    val loteNumero          : String?,
    val loteValidade        : String?,
    val status              : StatusItemRecebimento,
    val statusDescricao     : String,
    val temDivergencia      : Boolean,
    val motivoRejeicao      : String?,
    val sugestaoPutaway     : SugestaoPutawayQuery?,
    val enderecoDestino     : Long?,
    val conferidoEm         : Instant?
)

data class SugestaoPutawayQuery(
    val enderecoId     : Long,
    val codigoEndereco : String,
    val origem         : OrigemSugestaoPutaway,
    val origemDescricao: String,
    val justificativa  : String
)

data class ConfiguracaoQuery(
    val divergenciaBloqueiaRecebimento : Boolean,
    val putawayAutomatico              : Boolean,
    val diasToleranciaVencimento       : Int
)
