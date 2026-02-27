package br.com.wms.inventory.application.usecase

import br.com.wms.inventory.application.command.*
import br.com.wms.inventory.application.query.*
import br.com.wms.inventory.domain.exception.PosicaoEstoqueNaoEncontradaException
import br.com.wms.inventory.domain.model.PosicaoEstoque
import br.com.wms.inventory.domain.port.EventPublisher
import br.com.wms.inventory.domain.port.PosicaoEstoqueRepository
import br.com.wms.inventory.domain.service.StockAllocationService
import br.com.wms.inventory.domain.vo.*
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import java.time.LocalDate

// =============================================================================
// ENTRADA DE ESTOQUE
// =============================================================================

/**
 * Registra a entrada de estoque após conferência de recebimento.
 *
 * Se já existe uma posição com o mesmo SKU + endereço + lote,
 * incrementa a quantidade (cenário de recebimento parcial ou reposição).
 * Caso contrário, cria uma nova posição.
 */
@Service
class EntrarEstoqueUseCase(
    private val repository: PosicaoEstoqueRepository,
    private val eventPublisher: EventPublisher
) {
    @Transactional
    fun executar(command: EntrarEstoqueCommand): PosicaoEstoqueQuery {
        val lote = Lote(
            numero   = command.loteNumero,
            validade = command.loteValidade?.let { LocalDate.parse(it) }
        )
        val skuId      = SkuId(command.skuId)
        val enderecoId = EnderecoId(command.enderecoId)
        val quantidade = Quantidade(command.quantidade)

        val posicaoExistente = repository.buscarPorChave(skuId, enderecoId, lote)

        val posicao = if (posicaoExistente != null) {
            // Incrementa posição existente via ajuste de entrada
            posicaoExistente.ajustar(
                delta      = command.quantidade,
                motivo     = br.com.wms.inventory.domain.model.MotivoAjuste.AJUSTE_SISTEMA,
                observacao = "Entrada de recebimento adicional"
            )
        } else {
            PosicaoEstoque(
                armazemId  = ArmazemId(command.armazemId),
                enderecoId = enderecoId,
                skuId      = skuId,
                lote       = lote,
                quantidadeTotal = quantidade
            )
        }

        val salva = repository.salvar(posicao)
        eventPublisher.publicarTodos(posicao.eventos)
        posicao.limparEventos()

        return salva.toQuery()
    }
}

// =============================================================================
// RESERVA DE ESTOQUE
// =============================================================================

/**
 * Reserva estoque para um pedido aplicando FEFO ou FIFO.
 *
 * O serviço de domínio [StockAllocationService] calcula o plano (quais posições
 * e quanto de cada). Este use case efetiva o plano chamando reservar() em cada
 * posição — garantindo que o domínio valide cada reserva individualmente.
 */
@Service
class ReservarEstoqueUseCase(
    private val repository: PosicaoEstoqueRepository,
    private val allocationService: StockAllocationService,
    private val eventPublisher: EventPublisher
) {
    @Transactional
    fun executar(command: ReservarEstoqueCommand): ResultadoReservaQuery {
        val armazemId  = ArmazemId(command.armazemId)
        val skuId      = SkuId(command.skuId)
        val quantidade = Quantidade(command.quantidade)

        // 1. Calcula o plano — sem efeito colateral ainda
        val plano = allocationService.calcularAlocacao(
            armazemId            = armazemId,
            skuId                = skuId,
            quantidadeNecessaria = quantidade,
            estrategia           = command.estrategiaAlocacao
        )

        // 2. Efetiva a reserva em cada posição do plano
        val itensReservados = plano.itens.map { item ->
            val posicao = repository.buscarPorId(item.posicaoId)
                ?: throw PosicaoEstoqueNaoEncontradaException(item.posicaoId)

            val reservada = posicao.reservar(item.quantidade, command.pedidoRef)
            val salva     = repository.salvar(reservada)
            eventPublisher.publicarTodos(reservada.eventos)
            reservada.limparEventos()

            ItemReservadoQuery(
                posicaoId    = salva.id!!,
                enderecoId   = salva.enderecoId.valor,
                loteNumero   = salva.lote.numero,
                loteValidade = salva.lote.validade?.toString(),
                quantidade   = item.quantidade.valor
            )
        }

        return ResultadoReservaQuery(
            pedidoRef       = command.pedidoRef,
            skuId           = command.skuId,
            quantidadeTotal = command.quantidade,
            itensReservados = itensReservados
        )
    }
}

// =============================================================================
// CANCELAR RESERVA
// =============================================================================

@Service
class CancelarReservaUseCase(
    private val repository: PosicaoEstoqueRepository,
    private val eventPublisher: EventPublisher
) {
    @Transactional
    fun executar(command: CancelarReservaCommand) {
        // Busca todas as posições com reservas para esse pedido
        val posicoes = repository.listarPorSku(
            ArmazemId(command.armazemId),
            SkuId(command.skuId)
        ).filter { it.quantidadeReservada > Quantidade.ZERO }

        var restante = command.quantidade

        for (posicao in posicoes) {
            if (restante == 0) break

            val aCancelar = minOf(restante, posicao.quantidadeReservada.valor)
            val atualizada = posicao.cancelarReserva(Quantidade(aCancelar), command.pedidoRef)
            repository.salvar(atualizada)
            eventPublisher.publicarTodos(atualizada.eventos)
            atualizada.limparEventos()
            restante -= aCancelar
        }
    }
}

// =============================================================================
// CONSUMIR ESTOQUE (baixa na expedição)
// =============================================================================

@Service
class ConsumirEstoqueUseCase(
    private val repository: PosicaoEstoqueRepository,
    private val eventPublisher: EventPublisher
) {
    @Transactional
    fun executar(command: ConsumirEstoqueCommand) {
        val posicao = repository.buscarPorId(command.posicaoId)
            ?: throw PosicaoEstoqueNaoEncontradaException(command.posicaoId)

        val consumida = posicao.consumir(Quantidade(command.quantidade), command.pedidoRef)
        repository.salvar(consumida)
        eventPublisher.publicarTodos(consumida.eventos)
        consumida.limparEventos()
    }
}

// =============================================================================
// MOVER ESTOQUE
// =============================================================================

/**
 * Move estoque de um endereço para outro — putaway, reabastecimento de picking, reorganização.
 *
 * Implementado como: consumir parcialmente a origem + criar/incrementar destino.
 * Gera evento [EstoqueMovido] para rastreabilidade.
 */
@Service
class MoverEstoqueUseCase(
    private val repository: PosicaoEstoqueRepository,
    private val eventPublisher: EventPublisher
) {
    @Transactional
    fun executar(command: MoverEstoqueCommand) {
        val origem = repository.buscarPorId(command.posicaoOrigemId)
            ?: throw PosicaoEstoqueNaoEncontradaException(command.posicaoOrigemId)

        val quantidade = Quantidade(command.quantidade)
        val enderecoDestino = EnderecoId(command.enderecoDestinoId)

        // Subtrai da origem via ajuste negativo
        val origemAtualizada = origem.ajustar(
            delta      = -command.quantidade,
            motivo     = br.com.wms.inventory.domain.model.MotivoAjuste.TRANSFERENCIA,
            observacao = "Movimentação para endereço ${command.enderecoDestinoId}"
        )

        // Cria ou incrementa no destino
        val posicaoDestino = repository.buscarPorChave(origem.skuId, enderecoDestino, origem.lote)
        val destinoAtualizado = if (posicaoDestino != null) {
            posicaoDestino.ajustar(
                delta      = command.quantidade,
                motivo     = br.com.wms.inventory.domain.model.MotivoAjuste.TRANSFERENCIA,
                observacao = "Recebimento de movimentação do endereço ${origem.enderecoId.valor}"
            )
        } else {
            PosicaoEstoque(
                armazemId  = origem.armazemId,
                enderecoId = enderecoDestino,
                skuId      = origem.skuId,
                lote       = origem.lote,
                quantidadeTotal = quantidade
            )
        }

        repository.salvar(origemAtualizada)
        repository.salvar(destinoAtualizado)

        eventPublisher.publicar(
            br.com.wms.inventory.domain.event.EstoqueMovido(
                skuId             = origem.skuId.valor,
                lote              = origem.lote.numero,
                enderecoOrigemId  = origem.enderecoId.valor,
                enderecoDestinoId = command.enderecoDestinoId,
                quantidade        = command.quantidade
            )
        )
    }
}

// =============================================================================
// AJUSTE, BLOQUEIO E DESBLOQUEIO
// =============================================================================

@Service
class AjustarEstoqueUseCase(
    private val repository: PosicaoEstoqueRepository,
    private val eventPublisher: EventPublisher
) {
    @Transactional
    fun executar(command: AjustarEstoqueCommand) {
        val posicao = repository.buscarPorId(command.posicaoId)
            ?: throw PosicaoEstoqueNaoEncontradaException(command.posicaoId)

        val ajustada = posicao.ajustar(command.delta, command.motivo, command.observacao)
        repository.salvar(ajustada)
        eventPublisher.publicarTodos(ajustada.eventos)
        ajustada.limparEventos()
    }
}

@Service
class BloquearEstoqueUseCase(
    private val repository: PosicaoEstoqueRepository,
    private val eventPublisher: EventPublisher
) {
    @Transactional
    fun executar(command: BloquearEstoqueCommand) {
        val posicao = repository.buscarPorId(command.posicaoId)
            ?: throw PosicaoEstoqueNaoEncontradaException(command.posicaoId)

        val bloqueada = posicao.bloquear(command.motivo)
        repository.salvar(bloqueada)
        eventPublisher.publicarTodos(bloqueada.eventos)
        bloqueada.limparEventos()
    }
}

@Service
class DesbloquearEstoqueUseCase(
    private val repository: PosicaoEstoqueRepository,
    private val eventPublisher: EventPublisher
) {
    @Transactional
    fun executar(command: DesbloquearEstoqueCommand) {
        val posicao = repository.buscarPorId(command.posicaoId)
            ?: throw PosicaoEstoqueNaoEncontradaException(command.posicaoId)

        val desbloqueada = posicao.desbloquear()
        repository.salvar(desbloqueada)
    }
}

// =============================================================================
// CONSULTAS
// =============================================================================

@Service
class ConsultarEstoqueUseCase(
    private val repository: PosicaoEstoqueRepository
) {
    @Transactional(readOnly = true)
    fun saldoPorSku(armazemId: Long, skuId: Long): SaldoSkuQuery {
        val posicoes = repository.listarPorSku(ArmazemId(armazemId), SkuId(skuId))
        return posicoes.toSaldoQuery(armazemId, skuId)
    }

    @Transactional(readOnly = true)
    fun ocupacaoPorEndereco(enderecoId: Long): OcupacaoEnderecoQuery {
        val posicoes = repository.listarPorEndereco(EnderecoId(enderecoId))
        return OcupacaoEnderecoQuery(
            enderecoId     = enderecoId,
            codigoEndereco = null,   // enriquecido na infra se necessário
            itens          = posicoes.map { it.toQuery() },
            totalItens     = posicoes.size,
            estaVazio      = posicoes.isEmpty()
        )
    }

    @Transactional(readOnly = true)
    fun rastreabilidadePorLote(armazemId: Long, numeroLote: String): List<PosicaoEstoqueQuery> =
        repository.listarPorLote(ArmazemId(armazemId), numeroLote).map { it.toQuery() }

    @Transactional(readOnly = true)
    fun alertasVencimento(armazemId: Long, dias: Int = 30): List<AlertaVencimentoQuery> =
        repository.listarComVencimentoProximo(ArmazemId(armazemId), dias)
            .mapNotNull { it.toAlertaQuery() }
            .sortedBy { it.diasRestantes }
}

// =============================================================================
// Mapeamentos domain → query
// =============================================================================

internal fun PosicaoEstoque.toQuery() = PosicaoEstoqueQuery(
    id                   = id!!,
    armazemId            = armazemId.valor,
    enderecoId           = enderecoId.valor,
    codigoEndereco       = null,
    skuId                = skuId.valor,
    loteNumero           = lote.numero,
    loteValidade         = lote.validade?.toString(),
    quantidadeTotal      = quantidadeTotal.valor,
    quantidadeReservada  = quantidadeReservada.valor,
    quantidadeDisponivel = quantidadeDisponivel.valor,
    status               = status,
    statusDescricao      = status.descricao,
    estaVencido          = lote.estaVencido(),
    diasAteVencimento    = lote.diasAteVencimento(),
    entradaEm            = entradaEm,
    atualizadoEm         = atualizadoEm
)

internal fun List<PosicaoEstoque>.toSaldoQuery(armazemId: Long, skuId: Long): SaldoSkuQuery {
    val disponiveis = filter { it.status == StatusEstoque.DISPONIVEL }
    val reservadas  = filter { it.status == StatusEstoque.RESERVADO }
    val bloqueadas  = filter { it.status == StatusEstoque.BLOQUEADO }

    return SaldoSkuQuery(
        armazemId           = armazemId,
        skuId               = skuId,
        totalDisponivel     = disponiveis.sumOf { it.quantidadeDisponivel.valor },
        totalReservado      = sumOf { it.quantidadeReservada.valor },
        totalBloqueado      = bloqueadas.sumOf { it.quantidadeTotal.valor },
        totalGeral          = sumOf { it.quantidadeTotal.valor },
        quantidadePosicoes  = size,
        lotesMaisProximosVencimento = sortedBy { it.lote.validade }
            .take(5)
            .map { p ->
                LoteResumoQuery(
                    numero            = p.lote.numero,
                    validade          = p.lote.validade?.toString(),
                    quantidade        = p.quantidadeDisponivel.valor,
                    enderecoId        = p.enderecoId.valor,
                    codigoEndereco    = null,
                    diasAteVencimento = p.lote.diasAteVencimento()
                )
            }
    )
}

internal fun PosicaoEstoque.toAlertaQuery(): AlertaVencimentoQuery? {
    val dias = lote.diasAteVencimento() ?: return null
    val criticidade = when {
        dias <= 7  -> CriticidadeVencimento.CRITICO
        dias <= 30 -> CriticidadeVencimento.ALERTA
        dias <= 60 -> CriticidadeVencimento.ATENCAO
        else       -> return null
    }
    return AlertaVencimentoQuery(
        skuId          = skuId.valor,
        loteNumero     = lote.numero,
        validade       = lote.validade!!.toString(),
        diasRestantes  = dias,
        quantidade     = quantidadeTotal.valor,
        enderecoId     = enderecoId.valor,
        codigoEndereco = null,
        criticidade    = criticidade
    )
}
