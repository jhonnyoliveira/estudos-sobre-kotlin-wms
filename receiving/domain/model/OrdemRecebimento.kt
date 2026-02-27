package br.com.wms.receiving.domain.model

import br.com.wms.receiving.domain.event.*
import br.com.wms.receiving.domain.exception.*
import br.com.wms.receiving.domain.vo.*
import java.time.Instant

/**
 * Agregado raiz do contexto Receiving — a Ordem de Recebimento.
 *
 * Representa o processo completo de entrada de mercadoria no armazém,
 * desde a chegada do veículo até o estoque disponível no Inventory.
 *
 * O ciclo de vida depende da [ConfiguracaoRecebimento] do armazém:
 *
 * COM divergência bloqueante:
 *   AGUARDANDO_CHEGADA → EM_CONFERENCIA → PENDENTE_APROVACAO → PUTAWAY_PENDENTE → CONCLUIDO
 *
 * SEM divergência bloqueante:
 *   AGUARDANDO_CHEGADA → EM_CONFERENCIA → CONFERIDO → PUTAWAY_PENDENTE → CONCLUIDO
 *
 * SEM divergência e SEM putaway automático:
 *   (igual, mas o operador define os endereços manualmente no step de putaway)
 *
 * Responsabilidades:
 * - Gerenciar o estado da conferência item a item
 * - Decidir se divergências bloqueiam ou não (via configuração)
 * - Controlar o putaway (com ou sem sugestão automática)
 * - Emitir [RecebimentoConcluido] para o Inventory registrar a entrada de estoque
 *
 * O que este agregado NÃO faz:
 * - Calcular sugestões de putaway (isso é [PutawayStrategyService])
 * - Reservar ou manipular estoque (isso é Inventory, via evento)
 * - Validar CNPJ do fornecedor ou dados fiscais da NF-e (isso é Integration)
 */
class OrdemRecebimento(
    val id              : Long? = null,
    val armazemId       : ArmazemId,
    val modalidade      : ModalidadeRecebimento,
    val configuracao    : ConfiguracaoRecebimento,
    val documentoRef    : String?,       // número do PO, chave NF-e ou null (cego)
    val fornecedorId    : FornecedorId?,
    val fornecedorNome  : String?,
    status              : StatusOrdemRecebimento = StatusOrdemRecebimento.AGUARDANDO_CHEGADA,
    val criadaEm        : Instant = Instant.now(),
    val iniciadaEm      : Instant? = null,
    val concluidaEm     : Instant? = null,
    val aprovadaEm      : Instant? = null,
    val aprovadaPor     : String? = null,
    val observacoes     : String? = null
) {
    var status: StatusOrdemRecebimento = status
        private set

    private val _itens: MutableList<ItemRecebimento> = mutableListOf()
    val itens: List<ItemRecebimento> get() = _itens.toList()

    private val _eventos: MutableList<Any> = mutableListOf()
    val eventos: List<Any> get() = _eventos.toList()

    // -------------------------------------------------------------------------
    // Construção
    // -------------------------------------------------------------------------

    /**
     * Adiciona itens esperados — usado em PO e NF-e onde os itens são conhecidos.
     * Para recebimento cego, itens são adicionados durante a conferência.
     */
    fun adicionarItemEsperado(item: ItemRecebimento) {
        exigirStatus(StatusOrdemRecebimento.AGUARDANDO_CHEGADA, "adicionar item")
        require(item.quantidadeEsperada != null || modalidade == ModalidadeRecebimento.CEGO) {
            "Itens com quantidade esperada são obrigatórios para modalidade ${modalidade.descricao}"
        }
        _itens.add(item)
    }

    // -------------------------------------------------------------------------
    // Início da conferência
    // -------------------------------------------------------------------------

    fun iniciarConferencia(): OrdemRecebimento {
        exigirStatus(StatusOrdemRecebimento.AGUARDANDO_CHEGADA, "iniciar conferência")
        if (modalidade != ModalidadeRecebimento.CEGO) {
            require(_itens.isNotEmpty()) {
                "Ordem sem itens não pode iniciar conferência (modalidade: ${modalidade.descricao})"
            }
        }
        _eventos.add(ConferenciaIniciada(ordemId = id!!, armazemId = armazemId.valor))
        return copy(status = StatusOrdemRecebimento.EM_CONFERENCIA, iniciadaEm = Instant.now())
    }

    // -------------------------------------------------------------------------
    // Conferência item a item
    // -------------------------------------------------------------------------

    /**
     * Confere um item existente da ordem (PO ou NF-e).
     */
    fun conferirItem(
        itemId                  : Long,
        quantidadeRecebida      : Int,
        loteNumero              : String?,
        loteValidade            : java.time.LocalDate?,
    ): OrdemRecebimento {
        exigirStatus(StatusOrdemRecebimento.EM_CONFERENCIA, "conferir item")

        val item = buscarItem(itemId)
        val itemConferido = item.conferir(
            quantidadeRecebida       = quantidadeRecebida,
            loteNumero               = loteNumero,
            loteValidade             = loteValidade,
            diasToleranciaVencimento = configuracao.diasToleranciaVencimento
        )

        return comItemAtualizado(itemConferido)
    }

    /**
     * Adiciona um item não previsto — usado no recebimento cego ou quando
     * chegou algo além do que estava no PO/NF-e.
     */
    fun adicionarItemNaConferencia(item: ItemRecebimento): OrdemRecebimento {
        exigirStatus(StatusOrdemRecebimento.EM_CONFERENCIA, "adicionar item na conferência")
        val novaOrdem = copy()
        novaOrdem._itens.addAll(_itens)
        novaOrdem._itens.add(item)
        return novaOrdem
    }

    /**
     * Rejeita um item — avaria, produto errado, lote inaceitável.
     */
    fun rejeitarItem(itemId: Long, motivo: String): OrdemRecebimento {
        exigirStatus(StatusOrdemRecebimento.EM_CONFERENCIA, "rejeitar item")
        val item = buscarItem(itemId)
        return comItemAtualizado(item.rejeitar(motivo))
    }

    // -------------------------------------------------------------------------
    // Finalização da conferência
    // -------------------------------------------------------------------------

    /**
     * Finaliza a conferência após todos os itens serem registrados.
     *
     * Comportamento configurável:
     * - SE tem divergências E [ConfiguracaoRecebimento.divergenciaBloqueiaRecebimento] = true
     *   → vai para PENDENTE_APROVACAO (bloqueia até supervisor aprovar)
     * - CASO CONTRÁRIO → vai direto para CONFERIDO (ou PUTAWAY_PENDENTE se não há pendências)
     */
    fun finalizarConferencia(): OrdemRecebimento {
        exigirStatus(StatusOrdemRecebimento.EM_CONFERENCIA, "finalizar conferência")

        val itensPendentes = _itens.filter { !it.estaConferido() }
        if (itensPendentes.isNotEmpty()) throw ConferenciaInvalidaException(
            "${itensPendentes.size} item(ns) ainda não foram conferidos"
        )

        val temDivergencias = _itens.any { it.temDivergencia() }
        val novoStatus = when {
            temDivergencias && configuracao.divergenciaBloqueiaRecebimento ->
                StatusOrdemRecebimento.PENDENTE_APROVACAO
            else ->
                StatusOrdemRecebimento.CONFERIDO
        }

        val novaOrdem = copy(status = novoStatus)
        novaOrdem._eventos.add(
            ConferenciaFinalizada(
                ordemId        = id!!,
                comDivergencias = temDivergencias,
                bloqueada       = novoStatus == StatusOrdemRecebimento.PENDENTE_APROVACAO
            )
        )
        return novaOrdem
    }

    // -------------------------------------------------------------------------
    // Aprovação de divergências (fluxo bloqueante)
    // -------------------------------------------------------------------------

    fun aprovarDivergencias(aprovadoPor: String): OrdemRecebimento {
        exigirStatus(StatusOrdemRecebimento.PENDENTE_APROVACAO, "aprovar divergências")
        val novaOrdem = copy(
            status     = StatusOrdemRecebimento.CONFERIDO,
            aprovadaEm = Instant.now(),
            aprovadaPor = aprovadoPor
        )
        novaOrdem._eventos.add(DivergenciaAprovada(ordemId = id!!, aprovadoPor = aprovadoPor))
        return novaOrdem
    }

    fun rejeitarRecebimento(aprovadoPor: String, motivo: String): OrdemRecebimento {
        exigirStatus(StatusOrdemRecebimento.PENDENTE_APROVACAO, "rejeitar recebimento")
        val novaOrdem = copy(status = StatusOrdemRecebimento.REJEITADO)
        novaOrdem._eventos.add(
            RecebimentoRejeitado(ordemId = id!!, rejeitadoPor = aprovadoPor, motivo = motivo)
        )
        return novaOrdem
    }

    // -------------------------------------------------------------------------
    // Putaway
    // -------------------------------------------------------------------------

    /**
     * Define o endereço de destino de um item após a conferência.
     * Chamado pelo operador no coletor — pode aceitar a sugestão ou trocar.
     */
    fun definirEnderecoPutaway(itemId: Long, enderecoId: EnderecoId): OrdemRecebimento {
        if (status !in listOf(StatusOrdemRecebimento.CONFERIDO, StatusOrdemRecebimento.PUTAWAY_PENDENTE))
            throw OperacaoRecebimentoInvalidaException(
                "Putaway só pode ser definido após conferência concluída"
            )
        val item = buscarItem(itemId)
        val itemAtualizado = item.definirEnderecoDestino(enderecoId)
        val novaOrdem = comItemAtualizado(itemAtualizado)

        // Se todos os itens têm destino, avança para PUTAWAY_PENDENTE
        if (novaOrdem.status == StatusOrdemRecebimento.CONFERIDO &&
            novaOrdem._itens.none { !it.foiRejeitado() && it.aguardaPutaway() }) {
            novaOrdem.status = StatusOrdemRecebimento.PUTAWAY_PENDENTE
        }

        return novaOrdem
    }

    /**
     * Atribui sugestões de putaway calculadas pelo [PutawayStrategyService].
     * Chamado pelo use case antes de exibir os itens ao operador.
     */
    fun atribuirSugestoesPutaway(sugestoes: Map<Long, SugestaoPutaway>): OrdemRecebimento {
        val novaOrdem = copy()
        novaOrdem._itens.addAll(
            _itens.map { item ->
                sugestoes[item.id]?.let { item.atribuirSugestaoPutaway(it) } ?: item
            }
        )
        return novaOrdem
    }

    /**
     * Conclui o recebimento — todos os itens foram endereçados e guardados.
     * Emite [RecebimentoConcluido] para o Inventory registrar a entrada de estoque.
     */
    fun concluir(): OrdemRecebimento {
        if (status != StatusOrdemRecebimento.PUTAWAY_PENDENTE &&
            status != StatusOrdemRecebimento.CONFERIDO)
            throw OperacaoRecebimentoInvalidaException(
                "Recebimento não pode ser concluído no status '${status.descricao}'"
            )

        val itensParaEntrada = _itens.filter { !it.foiRejeitado() }
        require(itensParaEntrada.all { it.enderecoDestino != null }) {
            "Todos os itens precisam ter endereço de destino antes de concluir"
        }

        val novaOrdem = copy(status = StatusOrdemRecebimento.CONCLUIDO, concluidaEm = Instant.now())
        novaOrdem._eventos.add(
            RecebimentoConcluido(
                ordemId    = id!!,
                armazemId  = armazemId.valor,
                modalidade = modalidade.name,
                itens      = itensParaEntrada.map { item ->
                    ItemRecebidoEvent(
                        skuId          = item.skuId.valor,
                        enderecoId     = item.enderecoDestino!!.valor,
                        loteNumero     = item.loteNumero ?: "S/L",
                        loteValidade   = item.loteValidade?.toString(),
                        quantidade     = item.quantidadeRecebida!!
                    )
                }
            )
        )
        return novaOrdem
    }

    fun cancelar(motivo: String): OrdemRecebimento {
        if (status == StatusOrdemRecebimento.CONCLUIDO) throw OperacaoRecebimentoInvalidaException(
            "Recebimento concluído não pode ser cancelado"
        )
        val novaOrdem = copy(status = StatusOrdemRecebimento.CANCELADO)
        novaOrdem._eventos.add(RecebimentoCancelado(ordemId = id!!, motivo = motivo))
        return novaOrdem
    }

    // -------------------------------------------------------------------------
    // Consultas
    // -------------------------------------------------------------------------

    fun totalItensConferidos(): Int  = _itens.count { it.estaConferido() }
    fun totalItensPendentes(): Int   = _itens.count { !it.estaConferido() }
    fun totalItensDivergentes(): Int = _itens.count { it.temDivergencia() }
    fun totalItensRejeitados(): Int  = _itens.count { it.foiRejeitado() }
    fun progressoPercent(): Int      = if (_itens.isEmpty()) 0
        else (totalItensConferidos() * 100) / _itens.size
    fun temDivergencias(): Boolean   = _itens.any { it.temDivergencia() }

    fun limparEventos() = _eventos.clear()

    // -------------------------------------------------------------------------
    // Privados
    // -------------------------------------------------------------------------

    private fun buscarItem(id: Long) =
        _itens.find { it.id == id }
            ?: throw ItemRecebimentoNaoEncontradoException(id)

    private fun exigirStatus(esperado: StatusOrdemRecebimento, operacao: String) {
        if (status != esperado) throw OperacaoRecebimentoInvalidaException(
            "Não é possível '$operacao' — ordem em status '${status.descricao}'"
        )
    }

    private fun comItemAtualizado(itemAtualizado: ItemRecebimento): OrdemRecebimento {
        val novaOrdem = copy()
        novaOrdem._itens.addAll(
            _itens.map { if (it.id == itemAtualizado.id) itemAtualizado else it }
        )
        novaOrdem._eventos.addAll(_eventos)
        return novaOrdem
    }

    private fun copy(
        status      : StatusOrdemRecebimento = this.status,
        iniciadaEm  : Instant?               = this.iniciadaEm,
        concluidaEm : Instant?               = this.concluidaEm,
        aprovadaEm  : Instant?               = this.aprovadaEm,
        aprovadaPor : String?                = this.aprovadaPor
    ) = OrdemRecebimento(
        id           = id,
        armazemId    = armazemId,
        modalidade   = modalidade,
        configuracao = configuracao,
        documentoRef = documentoRef,
        fornecedorId = fornecedorId,
        fornecedorNome = fornecedorNome,
        status       = status,
        criadaEm     = criadaEm,
        iniciadaEm   = iniciadaEm,
        concluidaEm  = concluidaEm,
        aprovadaEm   = aprovadaEm,
        aprovadaPor  = aprovadaPor,
        observacoes  = observacoes
    )

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is OrdemRecebimento) return false
        return id != null && id == other.id
    }

    override fun hashCode() = id?.hashCode() ?: 0

    override fun toString() =
        "OrdemRecebimento(id=$id, modalidade=$modalidade, status=$status, itens=${_itens.size})"
}
