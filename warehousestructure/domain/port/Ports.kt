package br.com.wms.warehousestructure.domain.port

import br.com.wms.warehousestructure.domain.model.Armazem
import br.com.wms.warehousestructure.domain.model.EnderecoArmazenagem
import br.com.wms.warehousestructure.domain.vo.CodigoEndereco
import br.com.wms.warehousestructure.domain.vo.TipoEndereco

/**
 * Porta de saída — contrato que o domínio exige para persistência de Armazem.
 *
 * O domínio define a interface; a infraestrutura (PostgreSQL via Spring Data)
 * provê a implementação. Isso é o centro da arquitetura hexagonal.
 */
interface ArmazemRepository {
    fun salvar(armazem: Armazem): Armazem
    fun buscarPorId(id: Long): Armazem?
    fun buscarPorCodigo(codigo: String): Armazem?
    fun listarTodos(): List<Armazem>
    fun listarAtivos(): List<Armazem>
    fun existePorCodigo(codigo: String): Boolean
}

/**
 * Porta de saída — contrato para persistência de EnderecoArmazenagem.
 *
 * Endereços podem ser persistidos individualmente (alta frequência de escrita
 * quando o armazém tem centenas de endereços sendo criados em batch).
 */
interface EnderecoRepository {
    fun salvar(endereco: EnderecoArmazenagem): EnderecoArmazenagem
    fun salvarTodos(enderecos: List<EnderecoArmazenagem>): List<EnderecoArmazenagem>
    fun buscarPorId(id: Long): EnderecoArmazenagem?
    fun buscarPorCodigo(armazemId: Long, codigo: CodigoEndereco): EnderecoArmazenagem?
    fun listarPorArmazem(armazemId: Long): List<EnderecoArmazenagem>
    fun listarPorArmazemETipo(armazemId: Long, tipo: TipoEndereco): List<EnderecoArmazenagem>
    fun listarAtivosParaPicking(armazemId: Long): List<EnderecoArmazenagem>
    fun existePorCodigo(armazemId: Long, codigo: CodigoEndereco): Boolean
}

/**
 * Porta de saída — publicação de eventos de domínio.
 *
 * A implementação usará Spring ApplicationEventPublisher,
 * mantendo o domínio agnóstico ao mecanismo de eventos.
 */
interface EventPublisher {
    fun publicar(evento: Any)
    fun publicarTodos(eventos: List<Any>) = eventos.forEach { publicar(it) }
}
