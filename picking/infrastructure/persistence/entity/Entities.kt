package br.com.wms.picking.infrastructure.persistence.entity

import jakarta.persistence.*
import java.time.Instant

@Entity
@Table(
    name = "ondas_separacao",
    indexes = [
        Index(name = "idx_onda_armazem_status",   columnList = "armazem_id, status"),
        Index(name = "idx_onda_operador_status",  columnList = "operador_id, status")
    ]
)
class OndaSeparacaoEntity(

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    val id: Long? = null,

    @Column(name = "armazem_id", nullable = false)
    val armazemId: Long,

    @Column(name = "operador_id")
    val operadorId: Long? = null,

    @Column(name = "modo", nullable = false, length = 20)
    @Enumerated(EnumType.STRING)
    val modo: ModoOndaEntity,

    @Column(name = "status", nullable = false, length = 20)
    @Enumerated(EnumType.STRING)
    val status: StatusOndaEntity,

    /** Pedidos como JSON array serializado: '["PED-001","PED-002"]' */
    @Column(name = "pedidos_ref", nullable = false, columnDefinition = "TEXT")
    val pedidosRef: String,

    @Column(name = "criada_em", nullable = false, updatable = false)
    val criadaEm: Instant = Instant.now(),

    @Column(name = "iniciada_em")
    val iniciadaEm: Instant? = null,

    @Column(name = "concluida_em")
    val concluidaEm: Instant? = null,

    @OneToMany(
        mappedBy  = "onda",
        cascade   = [CascadeType.ALL],
        fetch     = FetchType.LAZY,
        orphanRemoval = true
    )
    @OrderBy("sequencia ASC")
    val tarefas: MutableList<TarefaPickingEntity> = mutableListOf()
)

@Entity
@Table(
    name = "tarefas_picking",
    indexes = [
        Index(name = "idx_tarefa_onda_seq",    columnList = "onda_id, sequencia"),
        Index(name = "idx_tarefa_onda_status", columnList = "onda_id, status"),
        Index(name = "idx_tarefa_endereco",    columnList = "endereco_id")
    ]
)
class TarefaPickingEntity(

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    val id: Long? = null,

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "onda_id", nullable = false)
    val onda: OndaSeparacaoEntity,

    @Column(name = "sequencia", nullable = false)
    val sequencia: Int,

    @Column(name = "endereco_id", nullable = false)
    val enderecoId: Long,

    @Column(name = "codigo_endereco", nullable = false, length = 20)
    val codigoEndereco: String,

    @Column(name = "sku_id", nullable = false)
    val skuId: Long,

    @Column(name = "lote_numero", nullable = false, length = 50)
    val loteNumero: String,

    @Column(name = "lote_validade", length = 10)
    val loteValidade: String? = null,

    @Column(name = "posicao_estoque_id", nullable = false)
    val posicaoEstoqueId: Long,

    @Column(name = "quantidade_solicitada", nullable = false)
    val quantidadeSolicitada: Int,

    @Column(name = "quantidade_coletada")
    val quantidadeColetada: Int? = null,

    /** InstrucoesColeta serializadas como JSON */
    @Column(name = "instrucoes", nullable = false, columnDefinition = "TEXT")
    val instrucoes: String,

    @Column(name = "status", nullable = false, length = 25)
    @Enumerated(EnumType.STRING)
    val status: StatusTarefaEntity,

    @Column(name = "divergencia_motivo", length = 30)
    val divergenciaMotivo: String? = null,

    @Column(name = "divergencia_quantidade_encontrada")
    val divergenciaQuantidadeEncontrada: Int? = null,

    @Column(name = "divergencia_observacao", length = 500)
    val divergenciaObservacao: String? = null,

    @Column(name = "divergencia_registrada_em")
    val divergenciaRegistradaEm: Instant? = null,

    @Column(name = "iniciada_em")
    val iniciadaEm: Instant? = null,

    @Column(name = "concluida_em")
    val concluidaEm: Instant? = null
)

enum class ModoOndaEntity     { PEDIDO_UNICO, WAVE }
enum class StatusOndaEntity   { RASCUNHO, CONFIRMADA, EM_ANDAMENTO, CONCLUIDA, CANCELADA }
enum class StatusTarefaEntity { PENDENTE, EM_COLETA, COLETADA, DIVERGENTE, NAO_ENCONTRADO }
