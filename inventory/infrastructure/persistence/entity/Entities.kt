package br.com.wms.inventory.infrastructure.persistence.entity

import jakarta.persistence.*
import java.time.Instant
import java.time.LocalDate

/**
 * Entidade JPA para PosicaoEstoque.
 *
 * Decisões de schema:
 * - lote_numero + lote_validade são colunas simples — o Value Object Lote
 *   é reconstituído pelo mapper
 * - quantidade_disponivel é coluna gerada no banco para evitar computed column
 *   em cada query — alternativa seria usar @Formula do Hibernate
 * - entrada_em é imutável (updatable = false); atualizado_em muda a cada operação
 * - status como STRING para legibilidade do banco e portabilidade
 */
@Entity
@Table(
    name = "posicoes_estoque",
    uniqueConstraints = [
        UniqueConstraint(
            name = "uk_posicao_sku_endereco_lote",
            columnNames = ["sku_id", "endereco_id", "lote_numero"]
        )
    ],
    indexes = [
        Index(name = "idx_posicao_armazem_sku",     columnList = "armazem_id, sku_id"),
        Index(name = "idx_posicao_endereco",        columnList = "endereco_id"),
        Index(name = "idx_posicao_lote",            columnList = "armazem_id, lote_numero"),
        Index(name = "idx_posicao_validade",        columnList = "armazem_id, lote_validade"),
        Index(name = "idx_posicao_status_disponivel", columnList = "armazem_id, sku_id, status")
    ]
)
class PosicaoEstoqueEntity(

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    val id: Long? = null,

    @Column(name = "armazem_id", nullable = false)
    val armazemId: Long,

    /**
     * Referência ao endereço do contexto Warehouse Structure.
     * Não usamos @ManyToOne cruzando contextos — apenas armazenamos o ID.
     * Joins entre contextos são feitos em queries de leitura dedicadas.
     */
    @Column(name = "endereco_id", nullable = false)
    val enderecoId: Long,

    /**
     * Referência ao SKU do catálogo de produtos (contexto futuro).
     */
    @Column(name = "sku_id", nullable = false)
    val skuId: Long,

    @Column(name = "lote_numero", nullable = false, length = 50)
    val loteNumero: String,

    @Column(name = "lote_validade")
    val loteValidade: LocalDate? = null,

    @Column(name = "quantidade_total", nullable = false)
    val quantidadeTotal: Int,

    @Column(name = "quantidade_reservada", nullable = false)
    val quantidadeReservada: Int = 0,

    @Column(name = "status", nullable = false, length = 20)
    @Enumerated(EnumType.STRING)
    val status: StatusEstoqueEntity,

    @Column(name = "entrada_em", nullable = false, updatable = false)
    val entradaEm: Instant = Instant.now(),

    @Column(name = "atualizado_em", nullable = false)
    val atualizadoEm: Instant = Instant.now()
)

enum class StatusEstoqueEntity {
    DISPONIVEL, RESERVADO, BLOQUEADO, AVARIADO, CONSUMIDO
}
