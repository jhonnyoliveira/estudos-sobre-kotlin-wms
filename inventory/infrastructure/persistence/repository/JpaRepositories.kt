package br.com.wms.inventory.infrastructure.persistence.repository

import br.com.wms.inventory.infrastructure.persistence.entity.PosicaoEstoqueEntity
import br.com.wms.inventory.infrastructure.persistence.entity.StatusEstoqueEntity
import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.data.jpa.repository.Query

interface PosicaoEstoqueJpaRepository : JpaRepository<PosicaoEstoqueEntity, Long> {

    fun findBySkuIdAndEnderecoIdAndLoteNumero(
        skuId: Long,
        enderecoId: Long,
        loteNumero: String
    ): PosicaoEstoqueEntity?

    fun findAllByArmazemIdAndSkuId(armazemId: Long, skuId: Long): List<PosicaoEstoqueEntity>

    fun findAllByEnderecoId(enderecoId: Long): List<PosicaoEstoqueEntity>

    fun findAllByArmazemIdAndLoteNumero(
        armazemId: Long,
        loteNumero: String
    ): List<PosicaoEstoqueEntity>

    /**
     * FEFO — posições disponíveis ordenadas por validade mais próxima primeiro.
     * NULLS LAST: produtos sem validade ficam no final (nunca vencem, saem por último).
     */
    @Query("""
        SELECT p FROM PosicaoEstoqueEntity p
        WHERE p.armazemId  = :armazemId
          AND p.skuId      = :skuId
          AND p.status     = 'DISPONIVEL'
          AND (p.quantidadeTotal - p.quantidadeReservada) > 0
        ORDER BY p.loteValidade ASC NULLS LAST, p.entradaEm ASC
    """)
    fun findDisponiveisOrdemFEFO(armazemId: Long, skuId: Long): List<PosicaoEstoqueEntity>

    /**
     * FIFO — posições disponíveis ordenadas pela entrada mais antiga primeiro.
     */
    @Query("""
        SELECT p FROM PosicaoEstoqueEntity p
        WHERE p.armazemId  = :armazemId
          AND p.skuId      = :skuId
          AND p.status     = 'DISPONIVEL'
          AND (p.quantidadeTotal - p.quantidadeReservada) > 0
        ORDER BY p.entradaEm ASC
    """)
    fun findDisponiveisOrdemFIFO(armazemId: Long, skuId: Long): List<PosicaoEstoqueEntity>

    /**
     * Posições com validade nos próximos N dias — para alertas de vencimento.
     * Usa CURRENT_DATE do banco para consistência com o fuso horário configurado.
     */
    @Query("""
        SELECT p FROM PosicaoEstoqueEntity p
        WHERE p.armazemId    = :armazemId
          AND p.loteValidade IS NOT NULL
          AND p.loteValidade <= CURRENT_DATE + :dias
          AND p.loteValidade >= CURRENT_DATE
          AND p.status NOT IN ('CONSUMIDO', 'AVARIADO')
        ORDER BY p.loteValidade ASC
    """)
    fun findComVencimentoProximo(armazemId: Long, dias: Int): List<PosicaoEstoqueEntity>

    /**
     * Saldo disponível consolidado — soma direto no banco para eficiência.
     */
    @Query("""
        SELECT COALESCE(SUM(p.quantidadeTotal - p.quantidadeReservada), 0)
        FROM PosicaoEstoqueEntity p
        WHERE p.armazemId = :armazemId
          AND p.skuId     = :skuId
          AND p.status    = 'DISPONIVEL'
    """)
    fun calcularSaldoDisponivel(armazemId: Long, skuId: Long): Int
}
