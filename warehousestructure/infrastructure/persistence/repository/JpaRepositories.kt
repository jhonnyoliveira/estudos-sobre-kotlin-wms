package br.com.wms.warehousestructure.infrastructure.persistence.repository

import br.com.wms.warehousestructure.infrastructure.persistence.entity.EnderecoArmazenagemEntity
import br.com.wms.warehousestructure.infrastructure.persistence.entity.ArmazemEntity
import br.com.wms.warehousestructure.infrastructure.persistence.entity.TipoEnderecoEntity
import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.data.jpa.repository.Query

/**
 * Repositório Spring Data JPA — implementação concreta da porta de saída.
 *
 * Não é exposto diretamente para a aplicação. Os adapters (implementações
 * das portas do domínio) usam esses repositórios internamente.
 */
interface ArmazemJpaRepository : JpaRepository<ArmazemEntity, Long> {
    fun findByCodigo(codigo: String): ArmazemEntity?
    fun existsByCodigo(codigo: String): Boolean
    fun findAllByAtivoTrue(): List<ArmazemEntity>
}

interface EnderecoJpaRepository : JpaRepository<EnderecoArmazenagemEntity, Long> {

    fun findByArmazemIdAndCodigo(armazemId: Long, codigo: String): EnderecoArmazenagemEntity?

    fun findAllByArmazemId(armazemId: Long): List<EnderecoArmazenagemEntity>

    fun findAllByArmazemIdAndTipo(
        armazemId: Long,
        tipo: TipoEnderecoEntity
    ): List<EnderecoArmazenagemEntity>

    @Query("""
        SELECT e FROM EnderecoArmazenagemEntity e
        WHERE e.armazem.id = :armazemId
          AND e.ativo = true
          AND e.tipo = 'PICKING'
        ORDER BY e.corredor, e.modulo, e.nivel, e.posicao
    """)
    fun findAtivosParaPicking(armazemId: Long): List<EnderecoArmazenagemEntity>

    fun existsByArmazemIdAndCodigo(armazemId: Long, codigo: String): Boolean

    @Query("""
        SELECT e FROM EnderecoArmazenagemEntity e
        WHERE e.armazem.id = :armazemId
          AND e.corredor = :corredor
          AND e.ativo = true
        ORDER BY e.modulo, e.nivel, e.posicao
    """)
    fun findAtivosByCorredor(armazemId: Long, corredor: String): List<EnderecoArmazenagemEntity>
}
