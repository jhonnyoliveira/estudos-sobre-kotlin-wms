package br.com.wms.picking.domain.model

import br.com.wms.picking.domain.event.*
import br.com.wms.picking.domain.exception.OperacaoPickingInvalidaException
import br.com.wms.picking.domain.vo.*
import java.time.Instant

/**
 * Agregado raiz do contexto Picking — a Onda de Separação.
 *
 * Uma onda agrupa um ou mais pedidos de venda e os materializa como uma
 * sequência ordenada de [TarefaPicking]. Cada tarefa é uma parada do
 * operador em um endereço específico do armazém.
 *
 * No modo WAVE (cluster por endereço), tarefas de pedidos diferentes
 * que apontam para o mesmo endereço são consolidadas — o operador visita
 * o endereço uma única vez e coleta para todos os pedidos.
 *
 * No modo PEDIDO_UNICO, uma onda = um pedido, sem consolidação.
 *
 * Responsabilidades deste agregado:
 * - Manter a integridade do roteiro (sequência das tarefas)
 * - Controlar o progresso da onda (quantas tarefas concluídas)
 * - Decidir quando a onda está completa (incluindo divergências)
 * - Emitir eventos de domínio em cada transição relevante
 *
 * O que este agregado NÃO faz:
 * - Calcular o roteiro ótimo (isso é RouteOptimizationService)
 * - Reservar estoque (isso é o use case, via Inventory)
 * - Conhecer detalhes dos pedidos de venda (apenas carrega PedidoRef)
 */
class OndaSeparacao(
    val id          : Long? = null,
    val armazemId   : ArmazemId,
    val operadorId  : OperadorId?,
    val modo        : ModoOnda,
    val pedidosRef  : List<PedidoRef>,
    status          : StatusOnda = StatusOnda.RASCUNHO,
    val criadaEm    : Instant = Instant.now(),
    val iniciadaEm  : Instant? = null,
    val concluidaEm : Instant? = null
) {
    var status: StatusOnda = status
        private set

    private val _tarefas: MutableList<TarefaPicking> = mutableListOf()
    val tarefas: List<TarefaPicking> get() = _tarefas.toList()

    private val _eventos: MutableList<Any> = mutableListOf()
    val eventos: List<Any> get() = _eventos.toList()

    // -------------------------------------------------------------------------
    // Construção do roteiro
    // -------------------------------------------------------------------------

    /**
     * Define o roteiro da onda com as tarefas já ordenadas pelo serviço de otimização.
     * Só pode ser chamado em estado RASCUNHO.
     */
    fun definirRoteiro(tarefas: List<TarefaPicking>) {
        exigirStatus(StatusOnda.RASCUNHO, "definir roteiro")
        require(tarefas.isNotEmpty()) { "Uma onda precisa ter ao menos uma tarefa" }
        _tarefas.clear()
        _tarefas.addAll(tarefas)
    }

    /**
     * Confirma a onda — o estoque já foi reservado no Inventory pelo use case.
     * A partir daqui a onda aguarda o operador iniciar o percurso.
     */
    fun confirmar() {
        exigirStatus(StatusOnda.RASCUNHO, "confirmar")
        require(_tarefas.isNotEmpty()) { "Não é possível confirmar onda sem tarefas definidas" }
        status = StatusOnda.CONFIRMADA
        _eventos.add(OndaConfirmada(ondaId = id!!, pedidosRef = pedidosRef.map { it.valor }))
    }

    /**
     * Operador inicia o percurso no armazém.
     */
    fun iniciar(operadorId: OperadorId): OndaSeparacao {
        exigirStatus(StatusOnda.CONFIRMADA, "iniciar")
        return copy(
            status     = StatusOnda.EM_ANDAMENTO,
            operadorId = operadorId,
            iniciadaEm = Instant.now()
        ).also {
            it._tarefas.addAll(_tarefas)
            it._eventos.add(OndaIniciada(ondaId = id!!, operadorId = operadorId.valor))
        }
    }

    // -------------------------------------------------------------------------
    // Execução das tarefas
    // -------------------------------------------------------------------------

    fun iniciarTarefa(tarefaId: Long): OndaSeparacao {
        exigirStatus(StatusOnda.EM_ANDAMENTO, "iniciar tarefa")
        val tarefa = buscarTarefa(tarefaId)
        val tarefaAtualizada = tarefa.iniciarColeta()
        return comTarefaAtualizada(tarefaAtualizada)
    }

    fun confirmarTarefa(tarefaId: Long): OndaSeparacao {
        exigirStatus(StatusOnda.EM_ANDAMENTO, "confirmar tarefa")
        val tarefa = buscarTarefa(tarefaId)
        val tarefaAtualizada = tarefa.confirmar()

        val ondaAtualizada = comTarefaAtualizada(tarefaAtualizada)
        ondaAtualizada._eventos.add(
            TarefaColetada(
                ondaId               = id!!,
                tarefaId             = tarefaId,
                enderecoId           = tarefa.enderecoId.valor,
                codigoEndereco       = tarefa.codigoEndereco,
                posicaoEstoqueId     = tarefa.posicaoEstoqueId.valor,
                quantidadeColetada   = tarefa.quantidadeSolicitada
            )
        )

        // Verifica se a onda está completa após essa tarefa
        if (ondaAtualizada.todasTarefasConcluidas()) {
            ondaAtualizada.status = StatusOnda.CONCLUIDA
            ondaAtualizada._eventos.add(
                OndaConcluida(ondaId = id!!, comDivergencias = ondaAtualizada.temDivergencias())
            )
        }

        return ondaAtualizada
    }

    fun registrarDivergenciaTarefa(
        tarefaId            : Long,
        quantidadeEncontrada: Int,
        motivo              : MotivoDivergencia,
        observacao          : String? = null
    ): OndaSeparacao {
        exigirStatus(StatusOnda.EM_ANDAMENTO, "registrar divergência")
        val tarefa = buscarTarefa(tarefaId)
        val tarefaAtualizada = tarefa.registrarDivergencia(quantidadeEncontrada, motivo, observacao)

        val ondaAtualizada = comTarefaAtualizada(tarefaAtualizada)
        ondaAtualizada._eventos.add(
            DivergenciaRegistrada(
                ondaId               = id!!,
                tarefaId             = tarefaId,
                enderecoId           = tarefa.enderecoId.valor,
                codigoEndereco       = tarefa.codigoEndereco,
                quantidadeSolicitada = tarefa.quantidadeSolicitada,
                quantidadeEncontrada = quantidadeEncontrada,
                motivo               = motivo.name
            )
        )

        if (ondaAtualizada.todasTarefasConcluidas()) {
            ondaAtualizada.status = StatusOnda.CONCLUIDA
            ondaAtualizada._eventos.add(
                OndaConcluida(ondaId = id!!, comDivergencias = true)
            )
        }

        return ondaAtualizada
    }

    fun cancelar(motivo: String): OndaSeparacao {
        if (status == StatusOnda.CONCLUIDA) throw OperacaoPickingInvalidaException(
            "Onda concluída não pode ser cancelada"
        )
        return copy(status = StatusOnda.CANCELADA).also {
            it._tarefas.addAll(_tarefas)
            it._eventos.add(OndaCancelada(ondaId = id!!, motivo = motivo))
        }
    }

    // -------------------------------------------------------------------------
    // Consultas
    // -------------------------------------------------------------------------

    fun proximaTarefaPendente(): TarefaPicking? =
        _tarefas.filter { it.status == StatusTarefa.PENDENTE }
            .minByOrNull { it.sequencia }

    fun tarefasConcluidas(): List<TarefaPicking> =
        _tarefas.filter { it.estaConcluida() }

    fun tarefasPendentes(): List<TarefaPicking> =
        _tarefas.filter { !it.estaConcluida() }

    fun todasTarefasConcluidas(): Boolean =
        _tarefas.isNotEmpty() && _tarefas.all { it.estaConcluida() }

    fun temDivergencias(): Boolean = _tarefas.any { it.temDivergencia() }

    fun progressoPercent(): Int {
        if (_tarefas.isEmpty()) return 0
        return (tarefasConcluidas().size * 100) / _tarefas.size
    }

    fun totalItensColetados(): Int = _tarefas.sumOf { it.quantidadeEfetiva() }
    fun totalItensSolicitados(): Int = _tarefas.sumOf { it.quantidadeSolicitada }

    fun limparEventos() = _eventos.clear()

    // -------------------------------------------------------------------------
    // Privados
    // -------------------------------------------------------------------------

    private fun buscarTarefa(id: Long): TarefaPicking =
        _tarefas.find { it.id == id }
            ?: throw OperacaoPickingInvalidaException("Tarefa $id não encontrada nesta onda")

    private fun exigirStatus(esperado: StatusOnda, operacao: String) {
        if (status != esperado) throw OperacaoPickingInvalidaException(
            "Não é possível '$operacao' — onda em status '${status.descricao}'"
        )
    }

    private fun comTarefaAtualizada(tarefaAtualizada: TarefaPicking): OndaSeparacao {
        val novaOnda = copy()
        novaOnda._tarefas.addAll(
            _tarefas.map { if (it.id == tarefaAtualizada.id) tarefaAtualizada else it }
        )
        return novaOnda
    }

    private fun copy(
        status     : StatusOnda  = this.status,
        operadorId : OperadorId? = this.operadorId,
        iniciadaEm : Instant?    = this.iniciadaEm,
        concluidaEm: Instant?    = this.concluidaEm
    ) = OndaSeparacao(
        id          = id,
        armazemId   = armazemId,
        operadorId  = operadorId,
        modo        = modo,
        pedidosRef  = pedidosRef,
        status      = status,
        criadaEm    = criadaEm,
        iniciadaEm  = iniciadaEm,
        concluidaEm = concluidaEm
    ).also { it._eventos.addAll(_eventos) }

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is OndaSeparacao) return false
        return id != null && id == other.id
    }

    override fun hashCode() = id?.hashCode() ?: 0

    override fun toString() =
        "OndaSeparacao(id=$id, modo=$modo, status=$status, pedidos=${pedidosRef.size}, tarefas=${_tarefas.size})"
}
