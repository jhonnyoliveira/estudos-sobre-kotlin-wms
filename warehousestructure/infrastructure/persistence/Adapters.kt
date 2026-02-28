package br.com.wms.warehousestructure.infrastructure.persistence

import br.com.wms.warehousestructure.domain.model.Armazem
import br.com.wms.warehousestructure.domain.model.EnderecoArmazenagem
import br.com.wms.warehousestructure.domain.port.ArmazemRepository
import br.com.wms.warehousestructure.domain.port.EnderecoRepository
import br.com.wms.warehousestructure.domain.port.EventPublisher
import br.com.wms.warehousestructure.domain.vo.CodigoEndereco
import br.com.wms.warehousestructure.domain.vo.TipoEndereco
import br.com.wms.warehousestructure.infrastructure.persistence.entity.TipoEnderecoEntity
import br.com.wms.warehousestructure.infrastructure.persistence.mapper.ArmazemMapper
import br.com.wms.warehousestructure.infrastructure.persistence.mapper.EnderecoMapper
import br.com.wms.warehousestructure.infrastructure.persistence.repository.ArmazemJpaRepository
import br.com.wms.warehousestructure.infrastructure.persistence.repository.EnderecoJpaRepository
import org.springframework.context.ApplicationEventPublisher
import org.springframework.stereotype.Component

/**
 * Adapter de persistência para Armazem.
 *
 * Implementa a porta [ArmazemRepository] do domínio usando Spring Data JPA.
 * O domínio nunca chama essa classe diretamente — só conhece a interface.
 *
 * ## Estratégia de carregamento de endereços
 *
 * Operações de leitura pura ([buscarPorCodigo] em listagens, [listarTodos],
 * [listarAtivos]) usam [ArmazemMapper.toDomain] — sem endereços — porque
 * o chamador não vai modificar o agregado.
 *
 * [buscarPorId] — único método que pode preceder uma operação de escrita
 * no agregado — usa [ArmazemMapper.toDomainComEnderecos], carregando os
 * endereços em uma segunda query (não N+1: é uma query por coleção, não
 * uma query por elemento). Isso garante que [Armazem.adicionarEndereco]
 * e [Armazem.desativarEndereco] operem com a lista completa.
 */
@Component
class ArmazemRepositoryAdapter(
    private val jpa        : ArmazemJpaRepository,
    private val enderecoJpa: EnderecoJpaRepository,
    private val mapper     : ArmazemMapper
) : ArmazemRepository {

    override fun salvar(armazem: Armazem): Armazem {
        val entity = mapper.toEntity(armazem)
        val salvo = jpa.save(entity)
        // Após salvar, reconstitui com endereços para retornar o estado completo
        val enderecos = enderecoJpa.findAllByArmazemId(salvo.id!!)
        return mapper.toDomainComEnderecos(salvo, enderecos)
    }

    /**
     * Busca com endereços populados — adequado para operações de escrita
     * subsequentes que precisam das invariantes do agregado.
     */
    override fun buscarPorId(id: Long): Armazem? {
        val entity = jpa.findById(id).orElse(null) ?: return null
        val enderecos = enderecoJpa.findAllByArmazemId(id)
        return mapper.toDomainComEnderecos(entity, enderecos)
    }

    /**
     * Busca leve por código — sem endereços. Adequado para verificações
     * de existência e consultas de dados cadastrais.
     */
    override fun buscarPorCodigo(codigo: String): Armazem? =
        jpa.findByCodigo(codigo)?.let { mapper.toDomain(it) }

    override fun listarTodos(): List<Armazem> =
        jpa.findAll().map { mapper.toDomain(it) }

    override fun listarAtivos(): List<Armazem> =
        jpa.findAllByAtivoTrue().map { mapper.toDomain(it) }

    override fun existePorCodigo(codigo: String): Boolean =
        jpa.existsByCodigo(codigo)
}

/**
 * Adapter de persistência para EnderecoArmazenagem.
 */
@Component
class EnderecoRepositoryAdapter(
    private val enderecoJpa: EnderecoJpaRepository,
    private val armazemJpa: ArmazemJpaRepository,
    private val mapper: EnderecoMapper
) : EnderecoRepository {

    override fun salvar(endereco: EnderecoArmazenagem): EnderecoArmazenagem {
        val armazemEntity = armazemJpa.getReferenceById(endereco.armazemId)
        val entity = mapper.toEntity(endereco, armazemEntity)
        return mapper.toDomain(enderecoJpa.save(entity))
    }

    override fun salvarTodos(enderecos: List<EnderecoArmazenagem>): List<EnderecoArmazenagem> {
        if (enderecos.isEmpty()) return emptyList()
        val armazemId = enderecos.first().armazemId
        val armazemEntity = armazemJpa.getReferenceById(armazemId)
        val entities = enderecos.map { mapper.toEntity(it, armazemEntity) }
        return enderecoJpa.saveAll(entities).map { mapper.toDomain(it) }
    }

    override fun buscarPorId(id: Long): EnderecoArmazenagem? =
        enderecoJpa.findById(id).orElse(null)?.let { mapper.toDomain(it) }

    override fun buscarPorCodigo(armazemId: Long, codigo: CodigoEndereco): EnderecoArmazenagem? =
        enderecoJpa.findByArmazemIdAndCodigo(armazemId, codigo.valor)?.let { mapper.toDomain(it) }

    override fun listarPorArmazem(armazemId: Long): List<EnderecoArmazenagem> =
        enderecoJpa.findAllByArmazemId(armazemId).map { mapper.toDomain(it) }

    override fun listarPorArmazemETipo(armazemId: Long, tipo: TipoEndereco): List<EnderecoArmazenagem> =
        enderecoJpa.findAllByArmazemIdAndTipo(armazemId, TipoEnderecoEntity.valueOf(tipo.name))
            .map { mapper.toDomain(it) }

    override fun listarAtivosParaPicking(armazemId: Long): List<EnderecoArmazenagem> =
        enderecoJpa.findAtivosParaPicking(armazemId).map { mapper.toDomain(it) }

    override fun existePorCodigo(armazemId: Long, codigo: CodigoEndereco): Boolean =
        enderecoJpa.existsByArmazemIdAndCodigo(armazemId, codigo.valor)
}

/**
 * Adapter para publicação de eventos — usa o mecanismo nativo do Spring.
 *
 * No MVP, eventos ficam no mesmo processo via ApplicationEventPublisher.
 * Na Fase 2, esse adapter pode ser trocado por Kafka/RabbitMQ sem alterar
 * uma linha do domínio ou dos use cases.
 */
@Component
class SpringEventPublisherAdapter(
    private val publisher: ApplicationEventPublisher
) : EventPublisher {
    override fun publicar(evento: Any) = publisher.publishEvent(evento)
}