package br.com.wms.warehousestructure.domain.event

import java.time.Instant

/**
 * Eventos de domínio do contexto Warehouse Structure.
 *
 * Eventos são fatos imutáveis — representam algo que já aconteceu.
 * São publicados pelo agregado e coletados pela camada de aplicação
 * para disparo via Spring ApplicationEventPublisher.
 *
 * Outros contextos (ex: Inventory) podem reagir a esses eventos
 * sem acoplamento direto com Warehouse Structure.
 */

data class ArmazemCriado(
    val armazemId: Long,
    val codigo: String,
    val nome: String,
    val ocorridoEm: Instant = Instant.now()
)

data class EnderecoAdicionado(
    val armazemId: Long,
    val codigoEndereco: String,
    val tipo: String,
    val ocorridoEm: Instant = Instant.now()
)

data class EnderecoDesativado(
    val armazemId: Long,
    val codigoEndereco: String,
    val ocorridoEm: Instant = Instant.now()
)

data class CapacidadeAtualizada(
    val armazemId: Long,
    val codigoEndereco: String,
    val novaCapacidadeQuantidade: Int,
    val novaCapacidadeUnidade: String,
    val ocorridoEm: Instant = Instant.now()
)
