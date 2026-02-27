package br.com.wms.receiving.domain.port

import br.com.wms.receiving.domain.model.OrdemRecebimento
import br.com.wms.receiving.domain.model.SugestaoPutaway
import br.com.wms.receiving.domain.vo.*

interface OrdemRecebimentoRepository {
    fun salvar(ordem: OrdemRecebimento): OrdemRecebimento
    fun buscarPorId(id: Long): OrdemRecebimento?
    fun listarPorArmazem(armazemId: ArmazemId): List<OrdemRecebimento>
    fun listarPorStatus(armazemId: ArmazemId, status: StatusOrdemRecebimento): List<OrdemRecebimento>
    fun listarPendentesAprovacao(armazemId: ArmazemId): List<OrdemRecebimento>
    fun buscarPorDocumento(armazemId: ArmazemId, documentoRef: String): OrdemRecebimento?
}

interface ConfiguracaoRecebimentoRepository {
    fun buscarPorArmazem(armazemId: ArmazemId): ConfiguracaoRecebimento?
    fun salvar(configuracao: ConfiguracaoRecebimento): ConfiguracaoRecebimento
}

interface EventPublisher {
    fun publicar(evento: Any)
    fun publicarTodos(eventos: List<Any>) = eventos.forEach { publicar(it) }
}

/**
 * Porta para busca de endereços disponíveis para putaway — consulta Warehouse Structure.
 */
interface EnderecoDisponivelPort {
    fun listarEnderecosPutaway(armazemId: ArmazemId): List<EnderecoDisponivel>
    fun listarEnderecosPorTipo(armazemId: ArmazemId, tipo: String): List<EnderecoDisponivel>
}

data class EnderecoDisponivel(
    val enderecoId     : EnderecoId,
    val codigoEndereco : String,
    val tipo           : String,
    val capacidade     : Int,
    val unidade        : String,
    val familiasPermitidas: Set<String>,
    val temperaturaControlada: Boolean
)

/**
 * Porta para importação de NF-e — usada na modalidade NFE.
 * A implementação concreta consulta a SEFAZ ou um serializador de XML.
 */
interface NfeImportPort {
    fun importar(chaveAcesso: String): NfeImportada?
}

data class NfeImportada(
    val chaveAcesso    : String,
    val numeroNota     : String,
    val fornecedorCnpj : String,
    val fornecedorNome : String,
    val itens          : List<ItemNfeImportado>
)

data class ItemNfeImportado(
    val codigoFornecedor: String,
    val descricao       : String,
    val quantidade      : Int,
    val unidade         : String
)
