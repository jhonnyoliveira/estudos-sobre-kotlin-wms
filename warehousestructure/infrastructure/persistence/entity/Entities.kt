package br.com.wms.warehousestructure.infrastructure.persistence.entity

import jakarta.persistence.*
import java.time.Instant

/**
 * Entidade JPA do Armazém — modelo de persistência, separado do modelo de domínio.
 *
 * Essa separação é deliberada na arquitetura hexagonal: o domínio não conhece
 * JPA, annotations de banco ou qualquer detalhe de infraestrutura.
 * O mapper é responsável por converter entre os dois mundos.
 */
@Entity
@Table(name = "armazens")
class ArmazemEntity(

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    val id: Long? = null,

    @Column(name = "codigo", nullable = false, unique = true, length = 20)
    val codigo: String,

    @Column(name = "nome", nullable = false, length = 100)
    val nome: String,

    @Column(name = "cnpj", nullable = false, unique = true, length = 14)
    val cnpj: String,

    @Column(name = "cidade", nullable = false, length = 80)
    val cidade: String,

    @Column(name = "uf", nullable = false, length = 2)
    val uf: String,

    @Column(name = "ativo", nullable = false)
    val ativo: Boolean = true,

    @Column(name = "criado_em", nullable = false, updatable = false)
    val criadoEm: Instant = Instant.now(),

    @OneToMany(
        mappedBy = "armazem",
        cascade = [CascadeType.ALL],
        fetch = FetchType.LAZY,
        orphanRemoval = true
    )
    val enderecos: MutableList<EnderecoArmazenagemEntity> = mutableListOf()
)

/**
 * Entidade JPA do Endereço de Armazenagem.
 *
 * Restrições são desnormalizadas em colunas simples para facilitar queries.
 * O domínio encapsula a complexidade dessas regras — o banco só armazena os dados.
 */
@Entity
@Table(
    name = "enderecos_armazenagem",
    uniqueConstraints = [
        UniqueConstraint(
            name = "uk_endereco_codigo_armazem",
            columnNames = ["armazem_id", "codigo"]
        )
    ],
    indexes = [
        Index(name = "idx_endereco_armazem_tipo", columnList = "armazem_id, tipo"),
        Index(name = "idx_endereco_armazem_ativo", columnList = "armazem_id, ativo"),
        Index(name = "idx_endereco_corredor", columnList = "armazem_id, corredor")
    ]
)
class EnderecoArmazenagemEntity(

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    val id: Long? = null,

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "armazem_id", nullable = false)
    val armazem: ArmazemEntity,

    @Column(name = "codigo", nullable = false, length = 20)
    val codigo: String,

    @Column(name = "corredor", nullable = false, length = 10)
    val corredor: String,

    @Column(name = "modulo", nullable = false)
    val modulo: Int,

    @Column(name = "nivel", nullable = false)
    val nivel: Int,

    @Column(name = "posicao", nullable = false)
    val posicao: Int,

    @Column(name = "tipo", nullable = false, length = 20)
    @Enumerated(EnumType.STRING)
    val tipo: TipoEnderecoEntity,

    @Column(name = "capacidade_quantidade", nullable = false)
    val capacidadeQuantidade: Int,

    @Column(name = "capacidade_unidade", nullable = false, length = 20)
    @Enumerated(EnumType.STRING)
    val capacidadeUnidade: UnidadeCapacidadeEntity,

    @Column(name = "descricao", length = 200)
    val descricao: String? = null,

    @Column(name = "ativo", nullable = false)
    val ativo: Boolean = true,

    // Restrições — nullable pois nem todo endereço tem restrições
    @Column(name = "peso_maximo_kg")
    val pesoMaximoKg: Double? = null,

    @Column(name = "temperatura_min_graus")
    val temperaturaMinGraus: Int? = null,

    @Column(name = "temperatura_max_graus")
    val temperaturaMaxGraus: Int? = null,

    @Column(name = "familias_permitidas", length = 500)
    val familiasPermitidas: String? = null, // CSV: "BEBIDAS,ALIMENTOS_SECOS"

    @Column(name = "criado_em", nullable = false, updatable = false)
    val criadoEm: Instant = Instant.now()
)

enum class TipoEnderecoEntity {
    RECEBIMENTO, PULMAO, PICKING, EXPEDICAO, AVARIA
}

enum class UnidadeCapacidadeEntity {
    PALETE, CAIXA, UNIDADE
}
