package br.com.wms.picking.infrastructure.persistence

import br.com.wms.picking.domain.model.*
import br.com.wms.picking.domain.port.*
import br.com.wms.picking.domain.vo.*
import br.com.wms.picking.infrastructure.persistence.entity.*
import com.fasterxml.jackson.module.kotlin.jacksonObjectMapper
import com.fasterxml.jackson.module.kotlin.readValue
import org.springframework.context.ApplicationEventPublisher
import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.data.jpa.repository.Query
import org.springframework.stereotype.Component

// =============================================================================
// JPA REPOSITORIES
// =============================================================================

interface OndaSeparacaoJpaRepository : JpaRepository<OndaSeparacaoEntity, Long> {

    fun findAllByArmazemId(armazemId: Long): List<OndaSeparacaoEntity>

    fun findAllByOperadorId(operadorId: Long): List<OndaSeparacaoEntity>

    fun findAllByArmazemIdAndStatus(
        armazemId: Long,
        status: StatusOndaEntity
    ): List<OndaSeparacaoEntity>

    @Query("""
        SELECT o FROM OndaSeparacaoEntity o
        WHERE o.operadorId = :operadorId
          AND o.status     = 'EM_ANDAMENTO'
    """)
    fun findEmAndamentoPorOperador(operadorId: Long): List<OndaSeparacaoEntity>
}

// =============================================================================
// MAPPER
// =============================================================================

@Component
class OndaSeparacaoMapper {

    private val mapper = jacksonObjectMapper()

    fun toDomain(entity: OndaSeparacaoEntity): OndaSeparacao {
        val pedidosRef = mapper.readValue<List<String>>(entity.pedidosRef)
            .map { PedidoRef(it) }

        val onda = OndaSeparacao(
            id          = entity.id,
            armazemId   = ArmazemId(entity.armazemId),
            operadorId  = entity.operadorId?.let { OperadorId(it) },
            modo        = ModoOnda.valueOf(entity.modo.name),
            pedidosRef  = pedidosRef,
            status      = StatusOnda.valueOf(entity.status.name),
            criadaEm    = entity.criadaEm,
            iniciadaEm  = entity.iniciadaEm,
            concluidaEm = entity.concluidaEm
        )

        val tarefas = entity.tarefas.map { tarefaEntity ->
            val instrucoes = mapper.readValue<List<InstrucaoColetaJson>>(tarefaEntity.instrucoes)
                .map { InstrucaoColeta(PedidoRef(it.pedidoRef), it.quantidade, it.slotLabel) }

            TarefaPicking(
                id                   = tarefaEntity.id,
                ondaId               = entity.id!!,
                sequencia            = tarefaEntity.sequencia,
                enderecoId           = EnderecoId(tarefaEntity.enderecoId),
                codigoEndereco       = tarefaEntity.codigoEndereco,
                skuId                = SkuId(tarefaEntity.skuId),
                loteNumero           = tarefaEntity.loteNumero,
                loteValidade         = tarefaEntity.loteValidade,
                posicaoEstoqueId     = PosicaoEstoqueId(tarefaEntity.posicaoEstoqueId),
                quantidadeSolicitada = tarefaEntity.quantidadeSolicitada,
                instrucoes           = instrucoes,
                status               = StatusTarefa.valueOf(tarefaEntity.status.name),
                quantidadeColetada   = tarefaEntity.quantidadeColetada,
                iniciadaEm           = tarefaEntity.iniciadaEm,
                concluidaEm          = tarefaEntity.concluidaEm,
                divergencia          = tarefaEntity.divergenciaMotivo?.let { motivo ->
                    RegistroDivergencia(
                        quantidadeSolicitada = tarefaEntity.quantidadeSolicitada,
                        quantidadeEncontrada = tarefaEntity.divergenciaQuantidadeEncontrada ?: 0,
                        motivo               = MotivoDivergencia.valueOf(motivo),
                        observacao           = tarefaEntity.divergenciaObservacao,
                        registradaEm         = tarefaEntity.divergenciaRegistradaEm!!
                    )
                }
            )
        }

        onda.definirRoteiro(tarefas)
        return onda
    }

    fun toEntity(domain: OndaSeparacao): OndaSeparacaoEntity {
        val entity = OndaSeparacaoEntity(
            id          = domain.id,
            armazemId   = domain.armazemId.valor,
            operadorId  = domain.operadorId?.valor,
            modo        = ModoOndaEntity.valueOf(domain.modo.name),
            status      = StatusOndaEntity.valueOf(domain.status.name),
            pedidosRef  = mapper.writeValueAsString(domain.pedidosRef.map { it.valor }),
            criadaEm    = domain.criadaEm,
            iniciadaEm  = domain.iniciadaEm,
            concluidaEm = domain.concluidaEm
        )

        domain.tarefas.map { tarefa ->
            val instrucoesJson = mapper.writeValueAsString(
                tarefa.instrucoes.map { InstrucaoColetaJson(it.pedidoRef.valor, it.quantidade, it.slotLabel) }
            )
            entity.tarefas.add(
                TarefaPickingEntity(
                    id                                = tarefa.id,
                    onda                              = entity,
                    sequencia                         = tarefa.sequencia,
                    enderecoId                        = tarefa.enderecoId.valor,
                    codigoEndereco                    = tarefa.codigoEndereco,
                    skuId                             = tarefa.skuId.valor,
                    loteNumero                        = tarefa.loteNumero,
                    loteValidade                      = tarefa.loteValidade,
                    posicaoEstoqueId                  = tarefa.posicaoEstoqueId.valor,
                    quantidadeSolicitada              = tarefa.quantidadeSolicitada,
                    quantidade_coletada               = tarefa.quantidadeColetada,
                    instrucoes                        = instrucoesJson,
                    status                            = StatusTarefaEntity.valueOf(tarefa.status.name),
                    divergenciaMotivo                 = tarefa.divergencia?.motivo?.name,
                    divergenciaQuantidadeEncontrada   = tarefa.divergencia?.quantidadeEncontrada,
                    divergenciaObservacao             = tarefa.divergencia?.observacao,
                    divergenciaRegistradaEm           = tarefa.divergencia?.registradaEm,
                    iniciadaEm                        = tarefa.iniciadaEm,
                    concluidaEm                       = tarefa.concluidaEm
                )
            )
        }

        return entity
    }

    private data class InstrucaoColetaJson(
        val pedidoRef : String,
        val quantidade: Int,
        val slotLabel : String?
    )
}

// Extensão temporária para acessar campo privado no mapper
private val TarefaPickingEntity.quantidade_coletada: Int?
    get() = quantidadeColetada

// =============================================================================
// REPOSITORY ADAPTER
// =============================================================================

@Component
class OndaSeparacaoRepositoryAdapter(
    private val jpa   : OndaSeparacaoJpaRepository,
    private val mapper: OndaSeparacaoMapper
) : OndaSeparacaoRepository {

    override fun salvar(onda: OndaSeparacao): OndaSeparacao =
        mapper.toDomain(jpa.save(mapper.toEntity(onda)))

    override fun buscarPorId(id: Long): OndaSeparacao? =
        jpa.findById(id).orElse(null)?.let { mapper.toDomain(it) }

    override fun listarPorArmazem(armazemId: ArmazemId): List<OndaSeparacao> =
        jpa.findAllByArmazemId(armazemId.valor).map { mapper.toDomain(it) }

    override fun listarPorOperador(operadorId: OperadorId): List<OndaSeparacao> =
        jpa.findAllByOperadorId(operadorId.valor).map { mapper.toDomain(it) }

    override fun listarPorStatus(armazemId: ArmazemId, status: StatusOnda): List<OndaSeparacao> =
        jpa.findAllByArmazemIdAndStatus(armazemId.valor, StatusOndaEntity.valueOf(status.name))
            .map { mapper.toDomain(it) }

    override fun listarEmAndamentoPorOperador(operadorId: OperadorId): List<OndaSeparacao> =
        jpa.findEmAndamentoPorOperador(operadorId.valor).map { mapper.toDomain(it) }
}

// =============================================================================
// EVENT PUBLISHER ADAPTER
// =============================================================================

@Component
class SpringEventPublisherAdapter(
    private val publisher: ApplicationEventPublisher
) : EventPublisher {
    override fun publicar(evento: Any) = publisher.publishEvent(evento)
}
