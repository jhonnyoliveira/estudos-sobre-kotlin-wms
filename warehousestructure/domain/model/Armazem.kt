package br.com.wms.warehousestructure.domain.model

import br.com.wms.warehousestructure.domain.event.EnderecoAdicionado
import br.com.wms.warehousestructure.domain.event.EnderecoDesativado
import br.com.wms.warehousestructure.domain.event.ArmazemCriado
import br.com.wms.warehousestructure.domain.exception.EnderecoJaExisteException
import br.com.wms.warehousestructure.domain.exception.EnderecoNaoEncontradoException
import br.com.wms.warehousestructure.domain.exception.OperacaoNaoPermitidaException
import br.com.wms.warehousestructure.domain.vo.CodigoEndereco
import br.com.wms.warehousestructure.domain.vo.TipoEndereco
import java.time.Instant

/**
 * Agregado raiz do contexto Warehouse Structure.
 *
 * O [Armazem] representa o espaço físico completo de armazenagem e é o
 * ponto de entrada para todas as operações de estrutura. Nenhuma modificação
 * em [EnderecoArmazenagem] deve acontecer sem passar pelo agregado.
 *
 * Responsabilidades:
 * - Garantir unicidade de códigos de endereço dentro do armazém
 * - Controlar o ciclo de vida dos endereços (criação, ativação, desativação)
 * - Emitir eventos de domínio a cada mudança relevante de estado
 *
 * O que NÃO é responsabilidade deste agregado:
 * - Saber o nível de ocupação de cada endereço (isso é Inventory)
 * - Roteirizar picking (isso é Picking)
 * - Validar compatibilidade de produto com endereço (isso é Inventory, via restrições)
 */
class Armazem(
    val id: Long? = null,
    val codigo: String,
    val nome: String,
    val cnpj: String,
    val cidade: String,
    val uf: String,
    ativo: Boolean = true,
    val criadoEm: Instant = Instant.now()
) {
    var ativo: Boolean = ativo
        private set

    private val _enderecos: MutableList<EnderecoArmazenagem> = mutableListOf()
    val enderecos: List<EnderecoArmazenagem> get() = _enderecos.toList()

    // Eventos de domínio gerados por esta sessão — coletados pela camada de aplicação
    private val _eventos: MutableList<Any> = mutableListOf()
    val eventos: List<Any> get() = _eventos.toList()

    init {
        require(codigo.isNotBlank()) { "Código do armazém não pode ser vazio" }
        require(nome.isNotBlank())   { "Nome do armazém não pode ser vazio" }
        require(cnpj.length == 14)   { "CNPJ deve ter 14 dígitos numéricos (sem formatação)" }
        require(uf.length == 2)      { "UF deve ter 2 caracteres" }
    }

    // -------------------------------------------------------------------------
    // Comportamentos
    // -------------------------------------------------------------------------

    /**
     * Adiciona um novo endereço ao armazém.
     * Garante unicidade do código — nenhum endereço duplicado pode existir.
     */
    fun adicionarEndereco(endereco: EnderecoArmazenagem): EnderecoArmazenagem {
        exigirAtivo()
        exigirCodigoUnico(endereco.codigo)

        _enderecos.add(endereco)
        _eventos.add(
            EnderecoAdicionado(
                armazemId = id!!,
                codigoEndereco = endereco.codigo.valor,
                tipo = endereco.tipo.name
            )
        )
        return endereco
    }

    /**
     * Desativa um endereço existente. Endereços desativados ficam no histórico
     * mas não aceitam novas operações de estoque.
     */
    fun desativarEndereco(codigoEndereco: CodigoEndereco) {
        val endereco = buscarEnderecoPorCodigo(codigoEndereco)
        endereco.desativar()
        _eventos.add(
            EnderecoDesativado(
                armazemId = id!!,
                codigoEndereco = codigoEndereco.valor
            )
        )
    }

    fun reativarEndereco(codigoEndereco: CodigoEndereco) {
        buscarEnderecoPorCodigo(codigoEndereco).reativar()
    }

    // -------------------------------------------------------------------------
    // Consultas
    // -------------------------------------------------------------------------

    fun buscarEnderecoPorCodigo(codigo: CodigoEndereco): EnderecoArmazenagem =
        _enderecos.find { it.codigo == codigo }
            ?: throw EnderecoNaoEncontradoException(codigo)

    fun listarEnderecosPorTipo(tipo: TipoEndereco): List<EnderecoArmazenagem> =
        _enderecos.filter { it.tipo == tipo && it.estaAtivo() }

    fun listarEnderecosAtivos(): List<EnderecoArmazenagem> =
        _enderecos.filter { it.estaAtivo() }

    fun listarEnderecosDePicking(): List<EnderecoArmazenagem> =
        _enderecos.filter { it.eVisívelParaPicking() }

    fun totalDeEnderecos(): Int = _enderecos.size
    fun totalDeEnderecosPorTipo(tipo: TipoEndereco): Int =
        _enderecos.count { it.tipo == tipo }

    fun estaAtivo(): Boolean = ativo

    // -------------------------------------------------------------------------
    // Privados
    // -------------------------------------------------------------------------

    private fun exigirAtivo() {
        if (!ativo) throw OperacaoNaoPermitidaException(
            "Armazém '$nome' está desativado e não aceita alterações"
        )
    }

    private fun exigirCodigoUnico(codigo: CodigoEndereco) {
        if (_enderecos.any { it.codigo == codigo }) {
            throw EnderecoJaExisteException(codigo)
        }
    }

    /**
     * Popula a lista interna de endereços durante a reconstituição do agregado
     * a partir do banco de dados — sem disparar validações de negócio.
     *
     * Este método existe exclusivamente para o [ArmazemMapper.toDomainComEnderecos].
     * Não deve ser chamado em nenhum outro contexto. O nome deliberadamente
     * diferente de [adicionarEndereco] torna essa intenção clara.
     */
    fun carregarEndereco(endereco: EnderecoArmazenagem) {
        _enderecos.add(endereco)
    }

    fun limparEventos() = _eventos.clear()

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is Armazem) return false
        return id != null && id == other.id
    }

    override fun hashCode(): Int = id?.hashCode() ?: 0

    override fun toString(): String =
        "Armazem(id=$id, codigo=$codigo, nome=$nome, uf=$uf, ativo=$ativo)"
}