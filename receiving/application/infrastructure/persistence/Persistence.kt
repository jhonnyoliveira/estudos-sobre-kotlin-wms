package br.com.wms.receiving.infrastructure.persistence

import br.com.wms.receiving.domain.exception.OrdemRecebimentoNaoEncontradaException
import br.com.wms.receiving.domain.model.*
import br.com.wms.receiving.domain.port.*
import br.com.wms.receiving.domain.vo.*
import jakarta.persistence.*
import org.springframework.context.ApplicationEventPublisher
import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.data.jpa.repository.Query
import org.springframework.stereotype.Component
import java.time.Instant
import java.time.LocalDate

// =============================================================================
// ENTIDADES JPA
// =============================================================================

@Entity
@Table(
    name = "ordens_recebimento",
    indexes = [
        Index(name = "idx_ordem_armazem_status",  columnList = "armazem_id, status"),
        Index(name = "idx_ordem_documento",       columnList = "armazem_id, documento_ref"),
        Index(name = "idx_ordem_aprovacao",       columnList = "armazem_id, status")
    ]
)
class OrdemRecebimentoEntity(

    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    val id: Long? = null,

    @Column(name = "armazem_id",    nullable = false) val armazemId: Long,
    @Column(name = "modalidade",    nullable = false, length = 20)
    @Enumerated(EnumType.STRING)
    val modalidade: ModalidadeEntity,

    @Column(name = "status",        nullable = false, length = 30)
    @Enumerated(EnumType.STRING)
    val status: StatusOrdemEntity,

    @Column(name = "documento_ref", length = 60)  val documentoRef: String?,
    @Column(name = "fornecedor_id")                val fornecedorId: Long?,
    @Column(name = "fornecedor_nome", length = 150) val fornecedorNome: String?,
    @Column(name = "divergencia_bloqueia", nullable = false) val divergenciaBloqueia: Boolean,
    @Column(name = "putaway_automatico",   nullable = false) val putawayAutomatico: Boolean,
    @Column(name = "dias_tolerancia_venc", nullable = false) val diasToleranciaVencimento: Int,
    @Column(name = "aprovada_por",  length = 80)  val aprovadaPor: String?,
    @Column(name = "aprovada_em")                  val aprovadaEm: Instant?,
    @Column(name = "observacoes",   length = 500)  val observacoes: String?,
    @Column(name = "criada_em",   nullable = false, updatable = false) val criadaEm: Instant = Instant.now(),
    @Column(name = "iniciada_em")  val iniciadaEm: Instant?,
    @Column(name = "concluida_em") val concluidaEm: Instant?,

    @OneToMany(mappedBy = "ordem", cascade = [CascadeType.ALL], fetch = FetchType.LAZY, orphanRemoval = true)
    val itens: MutableList<ItemRecebimentoEntity> = mutableListOf()
)

@Entity
@Table(
    name = "itens_recebimento",
    indexes = [
        Index(name = "idx_item_ordem",        columnList = "ordem_id"),
        Index(name = "idx_item_ordem_status", columnList = "ordem_id, status"),
        Index(name = "idx_item_sku",          columnList = "sku_id")
    ]
)
class ItemRecebimentoEntity(

    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    val id: Long? = null,

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "ordem_id", nullable = false)
    val ordem: OrdemRecebimentoEntity,

    @Column(name = "sku_id",               nullable = false) val skuId: Long,
    @Column(name = "descricao_sku",        nullable = false, length = 200) val descricaoSku: String,
    @Column(name = "quantidade_esperada")  val quantidadeEsperada: Int?,
    @Column(name = "quantidade_recebida")  val quantidadeRecebida: Int?,
    @Column(name = "lote_numero",          length = 50) val loteNumero: String?,
    @Column(name = "lote_validade")        val loteValidade: LocalDate?,
    @Column(name = "endereco_destino_id")  val enderecoDestinoId: Long?,
    @Column(name = "status",               nullable = false, length = 20)
    @Enumerated(EnumType.STRING)
    val status: StatusItemEntity,
    @Column(name = "motivo_rejeicao",      length = 300) val motivoRejeicao: String?,
    @Column(name = "sugestao_endereco_id") val sugestaoEnderecoId: Long?,
    @Column(name = "sugestao_codigo",      length = 20)  val sugestaoCodigo: String?,
    @Column(name = "sugestao_origem",      length = 30)  val sugestaoOrigem: String?,
    @Column(name = "sugestao_justificativa", length = 200) val sugestaoJustificativa: String?,
    @Column(name = "conferido_em")         val conferidoEm: Instant?
)

@Entity
@Table(name = "configuracoes_recebimento")
class ConfiguracaoRecebimentoEntity(
    @Id val armazemId: Long,
    @Column(nullable = false) val divergenciaBloqueia: Boolean = false,
    @Column(nullable = false) val putawayAutomatico: Boolean = true,
    @Column(nullable = false) val diasToleranciaVencimento: Int = 30
)

enum class ModalidadeEntity  { PEDIDO_COMPRA, NFE, CEGO }
enum class StatusOrdemEntity { AGUARDANDO_CHEGADA, EM_CONFERENCIA, PENDENTE_APROVACAO, CONFERIDO, PUTAWAY_PENDENTE, CONCLUIDO, REJEITADO, CANCELADO }
enum class StatusItemEntity  { PENDENTE, CONFERIDO, DIVERGENTE, REJEITADO }

// =============================================================================
// JPA REPOSITORIES
// =============================================================================

interface OrdemJpaRepository : JpaRepository<OrdemRecebimentoEntity, Long> {
    fun findAllByArmazemId(armazemId: Long): List<OrdemRecebimentoEntity>
    fun findAllByArmazemIdAndStatus(armazemId: Long, status: StatusOrdemEntity): List<OrdemRecebimentoEntity>
    fun findByArmazemIdAndDocumentoRef(armazemId: Long, doc: String): OrdemRecebimentoEntity?

    @Query("SELECT o FROM OrdemRecebimentoEntity o WHERE o.armazemId = :armazemId AND o.status = 'PENDENTE_APROVACAO'")
    fun findPendentesAprovacao(armazemId: Long): List<OrdemRecebimentoEntity>
}

interface ConfiguracaoJpaRepository : JpaRepository<ConfiguracaoRecebimentoEntity, Long>

// =============================================================================
// MAPPER
// =============================================================================

@Component
class OrdemRecebimentoMapper {

    fun toDomain(entity: OrdemRecebimentoEntity): OrdemRecebimento {
        val config = ConfiguracaoRecebimento(
            armazemId                     = ArmazemId(entity.armazemId),
            divergenciaBloqueiaRecebimento = entity.divergenciaBloqueia,
            putawayAutomatico             = entity.putawayAutomatico,
            diasToleranciaVencimento      = entity.diasToleranciaVencimento
        )
        val ordem = OrdemRecebimento(
            id             = entity.id,
            armazemId      = ArmazemId(entity.armazemId),
            modalidade     = ModalidadeRecebimento.valueOf(entity.modalidade.name),
            configuracao   = config,
            documentoRef   = entity.documentoRef,
            fornecedorId   = entity.fornecedorId?.let { FornecedorId(it) },
            fornecedorNome = entity.fornecedorNome,
            status         = StatusOrdemRecebimento.valueOf(entity.status.name),
            criadaEm       = entity.criadaEm,
            iniciadaEm     = entity.iniciadaEm,
            concluidaEm    = entity.concluidaEm,
            aprovadaEm     = entity.aprovadaEm,
            aprovadaPor    = entity.aprovadaPor,
            observacoes    = entity.observacoes
        )
        entity.itens.forEach { itemEntity ->
            ordem.adicionarItemEsperado(
                ItemRecebimento(
                    id                 = itemEntity.id,
                    ordemId            = entity.id!!,
                    skuId              = SkuId(itemEntity.skuId),
                    descricaoSku       = itemEntity.descricaoSku,
                    quantidadeEsperada = itemEntity.quantidadeEsperada,
                    status             = StatusItemRecebimento.valueOf(itemEntity.status.name),
                    quantidadeRecebida = itemEntity.quantidadeRecebida,
                    loteNumero         = itemEntity.loteNumero,
                    loteValidade       = itemEntity.loteValidade,
                    enderecoDestino    = itemEntity.enderecoDestinoId?.let { EnderecoId(it) },
                    sugestaoPutaway    = if (itemEntity.sugestaoEnderecoId != null) SugestaoPutaway(
                        enderecoId     = EnderecoId(itemEntity.sugestaoEnderecoId),
                        codigoEndereco = itemEntity.sugestaoCodigo ?: "",
                        origem         = OrigemSugestaoPutaway.valueOf(itemEntity.sugestaoOrigem ?: "MANUAL"),
                        justificativa  = itemEntity.sugestaoJustificativa ?: ""
                    ) else null,
                    motivoRejeicao     = itemEntity.motivoRejeicao,
                    conferidoEm        = itemEntity.conferidoEm
                )
            )
        }
        return ordem
    }

    fun toEntity(domain: OrdemRecebimento): OrdemRecebimentoEntity {
        val entity = OrdemRecebimentoEntity(
            id                      = domain.id,
            armazemId               = domain.armazemId.valor,
            modalidade              = ModalidadeEntity.valueOf(domain.modalidade.name),
            status                  = StatusOrdemEntity.valueOf(domain.status.name),
            documentoRef            = domain.documentoRef,
            fornecedorId            = domain.fornecedorId?.valor,
            fornecedorNome          = domain.fornecedorNome,
            divergenciaBloqueia     = domain.configuracao.divergenciaBloqueiaRecebimento,
            putawayAutomatico       = domain.configuracao.putawayAutomatico,
            diasToleranciaVencimento = domain.configuracao.diasToleranciaVencimento,
            aprovadaPor             = domain.aprovadaPor,
            aprovadaEm              = domain.aprovadaEm,
            observacoes             = domain.observacoes,
            criadaEm                = domain.criadaEm,
            iniciadaEm              = domain.iniciadaEm,
            concluidaEm             = domain.concluidaEm
        )
        domain.itens.forEach { item ->
            entity.itens.add(ItemRecebimentoEntity(
                id                    = item.id,
                ordem                 = entity,
                skuId                 = item.skuId.valor,
                descricaoSku          = item.descricaoSku,
                quantidadeEsperada    = item.quantidadeEsperada,
                quantidadeRecebida    = item.quantidadeRecebida,
                loteNumero            = item.loteNumero,
                loteValidade          = item.loteValidade,
                enderecoDestinoId     = item.enderecoDestino?.valor,
                status                = StatusItemEntity.valueOf(item.status.name),
                motivoRejeicao        = item.motivoRejeicao,
                sugestaoEnderecoId    = item.sugestaoPutaway?.enderecoId?.valor,
                sugestaoCodigo        = item.sugestaoPutaway?.codigoEndereco,
                sugestaoOrigem        = item.sugestaoPutaway?.origem?.name,
                sugestaoJustificativa = item.sugestaoPutaway?.justificativa,
                conferidoEm           = item.conferidoEm
            ))
        }
        return entity
    }
}

// =============================================================================
// ADAPTERS
// =============================================================================

@Component
class OrdemRecebimentoRepositoryAdapter(
    private val jpa   : OrdemJpaRepository,
    private val mapper: OrdemRecebimentoMapper
) : OrdemRecebimentoRepository {

    override fun salvar(ordem: OrdemRecebimento): OrdemRecebimento =
        mapper.toDomain(jpa.save(mapper.toEntity(ordem)))

    override fun buscarPorId(id: Long): OrdemRecebimento? =
        jpa.findById(id).orElse(null)?.let { mapper.toDomain(it) }

    override fun listarPorArmazem(armazemId: ArmazemId): List<OrdemRecebimento> =
        jpa.findAllByArmazemId(armazemId.valor).map { mapper.toDomain(it) }

    override fun listarPorStatus(armazemId: ArmazemId, status: StatusOrdemRecebimento): List<OrdemRecebimento> =
        jpa.findAllByArmazemIdAndStatus(armazemId.valor, StatusOrdemEntity.valueOf(status.name))
            .map { mapper.toDomain(it) }

    override fun listarPendentesAprovacao(armazemId: ArmazemId): List<OrdemRecebimento> =
        jpa.findPendentesAprovacao(armazemId.valor).map { mapper.toDomain(it) }

    override fun buscarPorDocumento(armazemId: ArmazemId, documentoRef: String): OrdemRecebimento? =
        jpa.findByArmazemIdAndDocumentoRef(armazemId.valor, documentoRef)?.let { mapper.toDomain(it) }
}

@Component
class ConfiguracaoRecebimentoRepositoryAdapter(
    private val jpa: ConfiguracaoJpaRepository
) : ConfiguracaoRecebimentoRepository {

    override fun buscarPorArmazem(armazemId: ArmazemId): ConfiguracaoRecebimento? =
        jpa.findById(armazemId.valor).orElse(null)?.let {
            ConfiguracaoRecebimento(
                armazemId                     = armazemId,
                divergenciaBloqueiaRecebimento = it.divergenciaBloqueia,
                putawayAutomatico             = it.putawayAutomatico,
                diasToleranciaVencimento      = it.diasToleranciaVencimento
            )
        }

    override fun salvar(configuracao: ConfiguracaoRecebimento): ConfiguracaoRecebimento {
        jpa.save(ConfiguracaoRecebimentoEntity(
            armazemId                = configuracao.armazemId.valor,
            divergenciaBloqueia      = configuracao.divergenciaBloqueiaRecebimento,
            putawayAutomatico        = configuracao.putawayAutomatico,
            diasToleranciaVencimento = configuracao.diasToleranciaVencimento
        ))
        return configuracao
    }
}

@Component
class SpringEventPublisherAdapter(
    private val publisher: ApplicationEventPublisher
) : EventPublisher {
    override fun publicar(evento: Any) = publisher.publishEvent(evento)
}
