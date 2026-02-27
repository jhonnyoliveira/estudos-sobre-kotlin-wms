package br.com.wms.picking.application.usecase

import br.com.wms.picking.application.command.*
import br.com.wms.picking.application.query.*
import br.com.wms.picking.domain.exception.OndaNaoEncontradaException
import br.com.wms.picking.domain.model.*
import br.com.wms.picking.domain.port.*
import br.com.wms.picking.domain.service.WaveAssemblyService
import br.com.wms.picking.domain.vo.*
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional

// =============================================================================
// CRIAR ONDA
// =============================================================================

/**
 * Orquestra a criação completa de uma onda:
 * 1. Reserva estoque no Inventory via [InventoryPort]
 * 2. Busca localizações físicas no Warehouse Structure via [LocalizacaoEnderecoPort]
 * 3. Monta e otimiza as tarefas via [WaveAssemblyService]
 * 4. Persiste e confirma a onda
 */
@Service
class CriarOndaUseCase(
    private val repository    : OndaSeparacaoRepository,
    private val inventoryPort : InventoryPort,
    private val localizacaoPort: LocalizacaoEnderecoPort,
    private val waveAssembly  : WaveAssemblyService,
    private val eventPublisher: EventPublisher
) {
    @Transactional
    fun executar(command: CriarOndaCommand): OndaDetalheQuery {

        // 1. Reserva o estoque para todos os itens dos pedidos
        val itensParaReserva = command.pedidos.map {
            ItemParaReserva(
                skuId      = it.skuId,
                quantidade = it.quantidade,
                pedidoRef  = it.pedidoRef,
                estrategia = it.estrategia
            )
        }
        val itensReservados = inventoryPort.reservarEstoque(itensParaReserva)

        // 2. Busca localizações físicas dos endereços envolvidos
        val enderecoIds = itensReservados.map { EnderecoId(it.enderecoId) }.distinct()
        val localizacoes = localizacaoPort.buscarLocalizacoes(enderecoIds)

        // 3. Cria a onda em RASCUNHO
        val onda = OndaSeparacao(
            armazemId  = ArmazemId(command.armazemId),
            operadorId = command.operadorId?.let { OperadorId(it) },
            modo       = command.modo,
            pedidosRef = command.pedidos.map { PedidoRef(it.pedidoRef) }.distinct()
        )
        val ondaSalva = repository.salvar(onda)

        // 4. Monta as tarefas otimizadas pelo serviço de domínio
        val tarefas = waveAssembly.montarTarefas(
            ondaId          = ondaSalva.id!!,
            modo            = command.modo,
            itensReservados = itensReservados,
            localizacoes    = localizacoes
        )

        // 5. Define o roteiro e confirma a onda
        ondaSalva.definirRoteiro(tarefas)
        ondaSalva.confirmar()

        val ondaConfirmada = repository.salvar(ondaSalva)
        eventPublisher.publicarTodos(ondaSalva.eventos)
        ondaSalva.limparEventos()

        return ondaConfirmada.toDetalheQuery()
    }
}

// =============================================================================
// INICIAR ONDA
// =============================================================================

@Service
class IniciarOndaUseCase(
    private val repository    : OndaSeparacaoRepository,
    private val eventPublisher: EventPublisher
) {
    @Transactional
    fun executar(command: IniciarOndaCommand): OndaDetalheQuery {
        val onda = buscar(command.ondaId)
        val ondaIniciada = onda.iniciar(OperadorId(command.operadorId))
        val salva = repository.salvar(ondaIniciada)
        eventPublisher.publicarTodos(ondaIniciada.eventos)
        ondaIniciada.limparEventos()
        return salva.toDetalheQuery()
    }
}

// =============================================================================
// EXECUÇÃO DAS TAREFAS (coletor do operador)
// =============================================================================

@Service
class IniciarTarefaUseCase(
    private val repository: OndaSeparacaoRepository
) {
    @Transactional
    fun executar(command: IniciarTarefaCommand): ProximaTarefaQuery {
        val onda = buscar(command.ondaId)
        val ondaAtualizada = onda.iniciarTarefa(command.tarefaId)
        val salva = repository.salvar(ondaAtualizada)

        val tarefa = salva.tarefas.first { it.id == command.tarefaId }
        return tarefa.toProximaTarefaQuery(salva)
    }
}

/**
 * Confirma coleta com quantidade exata.
 * Dispara o consumo de estoque no Inventory via evento [TarefaColetada].
 */
@Service
class ConfirmarTarefaUseCase(
    private val repository    : OndaSeparacaoRepository,
    private val inventoryPort : InventoryPort,
    private val eventPublisher: EventPublisher
) {
    @Transactional
    fun executar(command: ConfirmarTarefaCommand): OndaResumoQuery {
        val onda   = buscar(command.ondaId)
        val tarefa = onda.tarefas.first { it.id == command.tarefaId }

        // Baixa definitiva do estoque no Inventory
        inventoryPort.consumirEstoque(
            posicaoEstoqueId = tarefa.posicaoEstoqueId.valor,
            quantidade       = tarefa.quantidadeSolicitada,
            ondaRef          = "ONDA-${onda.id}"
        )

        val ondaAtualizada = onda.confirmarTarefa(command.tarefaId)
        val salva = repository.salvar(ondaAtualizada)
        eventPublisher.publicarTodos(ondaAtualizada.eventos)
        ondaAtualizada.limparEventos()

        return salva.toResumoQuery()
    }
}

/**
 * Registra divergência — quantidade menor ou produto ausente.
 * Cancela parcialmente a reserva no Inventory para a quantidade não encontrada.
 */
@Service
class RegistrarDivergenciaUseCase(
    private val repository    : OndaSeparacaoRepository,
    private val inventoryPort : InventoryPort,
    private val eventPublisher: EventPublisher
) {
    @Transactional
    fun executar(command: RegistrarDivergenciaCommand): OndaResumoQuery {
        val onda   = buscar(command.ondaId)
        val tarefa = onda.tarefas.first { it.id == command.tarefaId }

        val quantidadeNaoEncontrada = tarefa.quantidadeSolicitada - command.quantidadeEncontrada

        // Consome o que foi encontrado (se houver)
        if (command.quantidadeEncontrada > 0) {
            inventoryPort.consumirEstoque(
                posicaoEstoqueId = tarefa.posicaoEstoqueId.valor,
                quantidade       = command.quantidadeEncontrada,
                ondaRef          = "ONDA-${onda.id}"
            )
        }

        // Cancela a reserva da quantidade não encontrada
        if (quantidadeNaoEncontrada > 0) {
            inventoryPort.cancelarReservaParcial(
                posicaoEstoqueId    = tarefa.posicaoEstoqueId.valor,
                quantidadeCancelada = quantidadeNaoEncontrada,
                ondaRef             = "ONDA-${onda.id}"
            )
        }

        val ondaAtualizada = onda.registrarDivergenciaTarefa(
            tarefaId             = command.tarefaId,
            quantidadeEncontrada = command.quantidadeEncontrada,
            motivo               = command.motivo,
            observacao           = command.observacao
        )

        val salva = repository.salvar(ondaAtualizada)
        eventPublisher.publicarTodos(ondaAtualizada.eventos)
        ondaAtualizada.limparEventos()

        return salva.toResumoQuery()
    }
}

// =============================================================================
// CANCELAR ONDA
// =============================================================================

@Service
class CancelarOndaUseCase(
    private val repository    : OndaSeparacaoRepository,
    private val inventoryPort : InventoryPort,
    private val eventPublisher: EventPublisher
) {
    @Transactional
    fun executar(command: CancelarOndaCommand) {
        val onda = buscar(command.ondaId)

        inventoryPort.cancelarReservasOnda(onda.id!!)

        val ondaCancelada = onda.cancelar(command.motivo)
        repository.salvar(ondaCancelada)
        eventPublisher.publicarTodos(ondaCancelada.eventos)
        ondaCancelada.limparEventos()
    }
}

// =============================================================================
// CONSULTAS
// =============================================================================

@Service
class ConsultarOndaUseCase(
    private val repository: OndaSeparacaoRepository
) {
    @Transactional(readOnly = true)
    fun buscarPorId(id: Long): OndaDetalheQuery =
        buscar(id).toDetalheQuery()

    @Transactional(readOnly = true)
    fun listarPorArmazem(armazemId: Long, status: StatusOnda?): List<OndaResumoQuery> {
        val ondas = if (status != null)
            repository.listarPorStatus(ArmazemId(armazemId), status)
        else
            repository.listarPorArmazem(ArmazemId(armazemId))
        return ondas.map { it.toResumoQuery() }
    }

    @Transactional(readOnly = true)
    fun ondaAtivaPorOperador(operadorId: Long): OndaDetalheQuery? =
        repository.listarEmAndamentoPorOperador(OperadorId(operadorId))
            .firstOrNull()
            ?.toDetalheQuery()

    @Transactional(readOnly = true)
    fun proximaTarefa(ondaId: Long): ProximaTarefaQuery? {
        val onda = buscar(ondaId)
        return onda.proximaTarefaPendente()?.toProximaTarefaQuery(onda)
    }
}

// =============================================================================
// Funções de apoio e mapeamentos
// =============================================================================

private fun buscar(id: Long, repository: OndaSeparacaoRepository? = null): OndaSeparacao {
    throw UnsupportedOperationException("Use a função de extensão local")
}

// Função de extensão interna para todos os use cases — evita duplicação
private fun OndaSeparacaoRepository.buscarOuLancar(id: Long): OndaSeparacao =
    buscarPorId(id) ?: throw OndaNaoEncontradaException(id)

// Redefine a função local para cada use case via companion pattern
private fun Any.buscar(id: Long): OndaSeparacao {
    throw NotImplementedError("Use repository.buscarOuLancar()")
}

// Extensão real usada nos use cases acima — injetada via contexto
fun OndaSeparacaoRepository.buscarPorIdOuLancar(id: Long) =
    buscarPorId(id) ?: throw OndaNaoEncontradaException(id)

// Override para usar nos use cases sem parâmetro de repository
private fun CriarOndaUseCase.buscar(id: Long) = repository.buscarPorIdOuLancar(id)
private fun IniciarOndaUseCase.buscar(id: Long) = repository.buscarPorIdOuLancar(id)
private fun IniciarTarefaUseCase.buscar(id: Long) = repository.buscarPorIdOuLancar(id)
private fun ConfirmarTarefaUseCase.buscar(id: Long) = repository.buscarPorIdOuLancar(id)
private fun RegistrarDivergenciaUseCase.buscar(id: Long) = repository.buscarPorIdOuLancar(id)
private fun CancelarOndaUseCase.buscar(id: Long) = repository.buscarPorIdOuLancar(id)
private fun ConsultarOndaUseCase.buscar(id: Long) = repository.buscarPorIdOuLancar(id)

// =============================================================================
// Mapeamentos domain → query
// =============================================================================

internal fun OndaSeparacao.toResumoQuery() = OndaResumoQuery(
    id               = id!!,
    armazemId        = armazemId.valor,
    operadorId       = operadorId?.valor,
    modo             = modo,
    modoDescricao    = modo.descricao,
    status           = status,
    statusDescricao  = status.descricao,
    totalPedidos     = pedidosRef.size,
    totalTarefas     = tarefas.size,
    tarefasConcluidas = tarefasConcluidas().size,
    progressoPercent = progressoPercent(),
    temDivergencias  = temDivergencias(),
    criadaEm         = criadaEm,
    iniciadaEm       = iniciadaEm
)

internal fun OndaSeparacao.toDetalheQuery() = OndaDetalheQuery(
    id               = id!!,
    armazemId        = armazemId.valor,
    operadorId       = operadorId?.valor,
    modo             = modo,
    status           = status,
    statusDescricao  = status.descricao,
    pedidosRef       = pedidosRef.map { it.valor },
    tarefas          = tarefas.sortedBy { it.sequencia }.map { it.toQuery() },
    progressoPercent = progressoPercent(),
    totalItensColetados   = totalItensColetados(),
    totalItensSolicitados = totalItensSolicitados(),
    temDivergencias  = temDivergencias(),
    criadaEm         = criadaEm,
    iniciadaEm       = iniciadaEm,
    concluidaEm      = concluidaEm
)

internal fun TarefaPicking.toQuery() = TarefaQuery(
    id                   = id!!,
    sequencia            = sequencia,
    enderecoId           = enderecoId.valor,
    codigoEndereco       = codigoEndereco,
    skuId                = skuId.valor,
    loteNumero           = loteNumero,
    loteValidade         = loteValidade,
    quantidadeSolicitada = quantidadeSolicitada,
    quantidadeColetada   = quantidadeColetada,
    status               = status,
    statusDescricao      = status.descricao,
    instrucoes           = instrucoes.map { InstrucaoColetaQuery(it.pedidoRef.valor, it.quantidade, it.slotLabel) },
    divergencia          = divergencia?.let {
        DivergenciaQuery(
            quantidadeSolicitada = it.quantidadeSolicitada,
            quantidadeEncontrada = it.quantidadeEncontrada,
            motivo               = it.motivo,
            motivoDescricao      = it.motivo.descricao,
            observacao           = it.observacao,
            registradaEm         = it.registradaEm
        )
    },
    iniciadaEm           = iniciadaEm,
    concluidaEm          = concluidaEm
)

internal fun TarefaPicking.toProximaTarefaQuery(onda: OndaSeparacao) = ProximaTarefaQuery(
    ondaId               = onda.id!!,
    tarefaId             = id!!,
    sequencia            = sequencia,
    totalTarefas         = onda.tarefas.size,
    progressoPercent     = onda.progressoPercent(),
    codigoEndereco       = codigoEndereco,
    skuId                = skuId.valor,
    loteNumero           = loteNumero,
    loteValidade         = loteValidade,
    quantidadeSolicitada = quantidadeSolicitada,
    instrucoes           = instrucoes.map { InstrucaoColetaQuery(it.pedidoRef.valor, it.quantidade, it.slotLabel) }
)
