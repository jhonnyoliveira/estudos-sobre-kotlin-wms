package br.com.wms.inventory.infrastructure.persistence

import br.com.wms.inventory.domain.model.PosicaoEstoque
import br.com.wms.inventory.domain.port.EventPublisher
import br.com.wms.inventory.domain.port.PosicaoEstoqueRepository
import br.com.wms.inventory.domain.vo.*
import br.com.wms.inventory.infrastructure.persistence.entity.PosicaoEstoqueEntity
import br.com.wms.inventory.infrastructure.persistence.entity.StatusEstoqueEntity
import br.com.wms.inventory.infrastructure.persistence.repository.PosicaoEstoqueJpaRepository
import org.springframework.context.ApplicationEventPublisher
import org.springframework.stereotype.Component

// =============================================================================
// MAPPER
// =============================================================================

@Component
class PosicaoEstoqueMapper {

    fun toDomain(entity: PosicaoEstoqueEntity): PosicaoEstoque =
        PosicaoEstoque(
            id                  = entity.id,
            armazemId           = ArmazemId(entity.armazemId),
            enderecoId          = EnderecoId(entity.enderecoId),
            skuId               = SkuId(entity.skuId),
            lote                = Lote(
                numero   = entity.loteNumero,
                validade = entity.loteValidade
            ),
            quantidadeTotal     = Quantidade(entity.quantidadeTotal),
            quantidadeReservada = Quantidade(entity.quantidadeReservada),
            status              = StatusEstoque.valueOf(entity.status.name),
            entradaEm           = entity.entradaEm,
            atualizadoEm        = entity.atualizadoEm
        )

    fun toEntity(domain: PosicaoEstoque): PosicaoEstoqueEntity =
        PosicaoEstoqueEntity(
            id                  = domain.id,
            armazemId           = domain.armazemId.valor,
            enderecoId          = domain.enderecoId.valor,
            skuId               = domain.skuId.valor,
            loteNumero          = domain.lote.numero,
            loteValidade        = domain.lote.validade,
            quantidadeTotal     = domain.quantidadeTotal.valor,
            quantidadeReservada = domain.quantidadeReservada.valor,
            status              = StatusEstoqueEntity.valueOf(domain.status.name),
            entradaEm           = domain.entradaEm,
            atualizadoEm        = domain.atualizadoEm
        )
}

// =============================================================================
// REPOSITORY ADAPTER
// =============================================================================

@Component
class PosicaoEstoqueRepositoryAdapter(
    private val jpa: PosicaoEstoqueJpaRepository,
    private val mapper: PosicaoEstoqueMapper
) : PosicaoEstoqueRepository {

    override fun salvar(posicao: PosicaoEstoque): PosicaoEstoque =
        mapper.toDomain(jpa.save(mapper.toEntity(posicao)))

    override fun salvarTodas(posicoes: List<PosicaoEstoque>): List<PosicaoEstoque> =
        jpa.saveAll(posicoes.map { mapper.toEntity(it) }).map { mapper.toDomain(it) }

    override fun buscarPorId(id: Long): PosicaoEstoque? =
        jpa.findById(id).orElse(null)?.let { mapper.toDomain(it) }

    override fun buscarPorChave(skuId: SkuId, enderecoId: EnderecoId, lote: Lote): PosicaoEstoque? =
        jpa.findBySkuIdAndEnderecoIdAndLoteNumero(skuId.valor, enderecoId.valor, lote.numero)
            ?.let { mapper.toDomain(it) }

    override fun listarPorSku(armazemId: ArmazemId, skuId: SkuId): List<PosicaoEstoque> =
        jpa.findAllByArmazemIdAndSkuId(armazemId.valor, skuId.valor).map { mapper.toDomain(it) }

    override fun listarPorEndereco(enderecoId: EnderecoId): List<PosicaoEstoque> =
        jpa.findAllByEnderecoId(enderecoId.valor).map { mapper.toDomain(it) }

    override fun listarPorLote(armazemId: ArmazemId, numeroLote: String): List<PosicaoEstoque> =
        jpa.findAllByArmazemIdAndLoteNumero(armazemId.valor, numeroLote).map { mapper.toDomain(it) }

    override fun listarDisponiveisParaAlocacao(
        armazemId: ArmazemId,
        skuId: SkuId,
        estrategia: EstrategiaAlocacao
    ): List<PosicaoEstoque> {
        val entities = when (estrategia) {
            EstrategiaAlocacao.FEFO -> jpa.findDisponiveisOrdemFEFO(armazemId.valor, skuId.valor)
            EstrategiaAlocacao.FIFO -> jpa.findDisponiveisOrdemFIFO(armazemId.valor, skuId.valor)
        }
        return entities.map { mapper.toDomain(it) }
    }

    override fun listarComVencimentoProximo(armazemId: ArmazemId, dias: Int): List<PosicaoEstoque> =
        jpa.findComVencimentoProximo(armazemId.valor, dias).map { mapper.toDomain(it) }

    override fun calcularSaldoDisponivel(armazemId: ArmazemId, skuId: SkuId): Int =
        jpa.calcularSaldoDisponivel(armazemId.valor, skuId.valor)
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
