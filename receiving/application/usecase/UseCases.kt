package br.com.wms.receiving.application.usecase

import br.com.wms.receiving.application.command.*
import br.com.wms.receiving.application.query.*
import br.com.wms.receiving.domain.exception.OrdemRecebimentoNaoEncontradaException
import br.com.wms.receiving.domain.model.*
import br.com.wms.receiving.domain.port.*
import br.com.wms.receiving.domain.service.*
import br.com.wms.receiving.domain.vo.*
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import java.time.LocalDate

// =============================================================================
// CRIAÇÃO DE ORDENS — três modalidades
// =============================================================================

@Service
class CriarOrdemPOUseCase(
    private val repository    : OrdemRecebimentoRepository,
    private val configRepo    : ConfiguracaoRecebimentoRepository
) {
    @Transactional
    fun executar(command: CriarOrdemRecebimentoPOCommand): OrdemRecebimentoDetalheQuery {
        val config = configRepo.buscarPorArmazem(ArmazemId(command.armazemId))
            ?: ConfiguracaoRecebimento(ArmazemId(command.armazemId))  // usa defaults

        val ordem = OrdemRecebimento(
            armazemId    = ArmazemId(command.armazemId),
            modalidade   = ModalidadeRecebimento.PEDIDO_COMPRA,
            configuracao = config,
            documentoRef = command.documentoRef,
            fornecedorId = FornecedorId(command.fornecedorId),
            fornecedorNome = command.fornecedorNome
        )

        command.itens.forEach { itemCmd ->
            ordem.adicionarItemEsperado(
                ItemRecebimento(
                    ordemId            = 0L,   // será atualizado após salvar a ordem
                    skuId              = SkuId(itemCmd.skuId),
                    descricaoSku       = itemCmd.descricaoSku,
                    quantidadeEsperada = itemCmd.quantidadeEsperada
                )
            )
        }

        return repository.salvar(ordem).toDetalheQuery()
    }
}

@Service
class CriarOrdemNFeUseCase(
    private val repository    : OrdemRecebimentoRepository,
    private val configRepo    : ConfiguracaoRecebimentoRepository,
    private val nfePort       : NfeImportPort
) {
    @Transactional
    fun executar(command: CriarOrdemRecebimentoNFeCommand): OrdemRecebimentoDetalheQuery {
        val config = configRepo.buscarPorArmazem(ArmazemId(command.armazemId))
            ?: ConfiguracaoRecebimento(ArmazemId(command.armazemId))

        val nfe = nfePort.importar(command.chaveNfe)
            ?: throw IllegalArgumentException("NF-e com chave '${command.chaveNfe}' não encontrada ou inválida")

        val ordem = OrdemRecebimento(
            armazemId      = ArmazemId(command.armazemId),
            modalidade     = ModalidadeRecebimento.NFE,
            configuracao   = config,
            documentoRef   = command.chaveNfe,
            fornecedorId   = null,   // NF-e traz CNPJ — vínculo com fornecedor resolvido na integração
            fornecedorNome = nfe.fornecedorNome
        )

        nfe.itens.forEachIndexed { _, itemNfe ->
            ordem.adicionarItemEsperado(
                ItemRecebimento(
                    ordemId            = 0L,
                    skuId              = SkuId(0L),   // SKU resolvido por mapeamento de código de fornecedor (Integration)
                    descricaoSku       = itemNfe.descricao,
                    quantidadeEsperada = itemNfe.quantidade
                )
            )
        }

        return repository.salvar(ordem).toDetalheQuery()
    }
}

@Service
class CriarOrdemCegaUseCase(
    private val repository : OrdemRecebimentoRepository,
    private val configRepo : ConfiguracaoRecebimentoRepository
) {
    @Transactional
    fun executar(command: CriarOrdemRecebimentoCegoCommand): OrdemRecebimentoDetalheQuery {
        val config = configRepo.buscarPorArmazem(ArmazemId(command.armazemId))
            ?: ConfiguracaoRecebimento(ArmazemId(command.armazemId))

        val ordem = OrdemRecebimento(
            armazemId      = ArmazemId(command.armazemId),
            modalidade     = ModalidadeRecebimento.CEGO,
            configuracao   = config,
            documentoRef   = null,
            fornecedorId   = null,
            fornecedorNome = command.fornecedorNome,
            observacoes    = command.observacoes
        )

        return repository.salvar(ordem).toDetalheQuery()
    }
}

// =============================================================================
// CONFERÊNCIA
// =============================================================================

@Service
class IniciarConferenciaUseCase(
    private val repository    : OrdemRecebimentoRepository,
    private val eventPublisher: EventPublisher
) {
    @Transactional
    fun executar(command: IniciarConferenciaCommand): OrdemRecebimentoDetalheQuery {
        val ordem = buscar(command.ordemId)
        val iniciada = ordem.iniciarConferencia()
        val salva = repository.salvar(iniciada)
        eventPublisher.publicarTodos(iniciada.eventos)
        iniciada.limparEventos()
        return salva.toDetalheQuery()
    }
}

@Service
class ConferirItemUseCase(
    private val repository: OrdemRecebimentoRepository
) {
    @Transactional
    fun executar(command: ConferirItemCommand): ItemRecebimentoQuery {
        val ordem = buscar(command.ordemId)
        val atualizada = ordem.conferirItem(
            itemId             = command.itemId,
            quantidadeRecebida = command.quantidadeRecebida,
            loteNumero         = command.loteNumero,
            loteValidade       = command.loteValidade?.let { LocalDate.parse(it) }
        )
        val salva = repository.salvar(atualizada)
        return salva.itens.first { it.id == command.itemId }.toQuery()
    }
}

@Service
class AdicionarItemCegoUseCase(
    private val repository: OrdemRecebimentoRepository
) {
    @Transactional
    fun executar(command: AdicionarItemCegoCommand): ItemRecebimentoQuery {
        val ordem = buscar(command.ordemId)

        val novoItem = ItemRecebimento(
            ordemId            = command.ordemId,
            skuId              = SkuId(command.skuId),
            descricaoSku       = command.descricaoSku,
            quantidadeEsperada = null   // cego: sem quantidade esperada
        )

        // Confere o item já na criação
        val itemConferido = novoItem.conferir(
            quantidadeRecebida       = command.quantidadeRecebida,
            loteNumero               = command.loteNumero,
            loteValidade             = command.loteValidade?.let { LocalDate.parse(it) },
            diasToleranciaVencimento = ordem.configuracao.diasToleranciaVencimento
        )

        val ordemAtualizada = ordem.adicionarItemNaConferencia(itemConferido)
        val salva = repository.salvar(ordemAtualizada)
        return salva.itens.last().toQuery()
    }
}

@Service
class RejeitarItemUseCase(
    private val repository: OrdemRecebimentoRepository
) {
    @Transactional
    fun executar(command: RejeitarItemCommand): ItemRecebimentoQuery {
        val ordem = buscar(command.ordemId)
        val atualizada = ordem.rejeitarItem(command.itemId, command.motivo)
        val salva = repository.salvar(atualizada)
        return salva.itens.first { it.id == command.itemId }.toQuery()
    }
}

// =============================================================================
// FINALIZAÇÃO E APROVAÇÃO
// =============================================================================

@Service
class FinalizarConferenciaUseCase(
    private val repository    : OrdemRecebimentoRepository,
    private val eventPublisher: EventPublisher,
    private val putawayService: PutawayStrategyService
) {
    @Transactional
    fun executar(command: FinalizarConferenciaCommand): OrdemRecebimentoDetalheQuery {
        val ordem = buscar(command.ordemId)
        var finalizada = ordem.finalizarConferencia()

        // Se putaway automático, calcula sugestões antes de salvar
        if (ordem.configuracao.putawayAutomatico) {
            val itensParaSugestao = finalizada.itens
                .filter { !it.foiRejeitado() }
                .map { ItemParaSugestao(itemId = it.id!!, skuId = it.skuId, familia = null, enderecoHistoricoId = null) }

            val sugestoes = putawayService.sugerirEnderecos(ordem.armazemId, itensParaSugestao)
            val sugestoesPorItemId = sugestoes.filterValues { it != null }
                .mapValues { it.value!! }

            finalizada = finalizada.atribuirSugestoesPutaway(sugestoesPorItemId)
        }

        val salva = repository.salvar(finalizada)
        eventPublisher.publicarTodos(finalizada.eventos)
        finalizada.limparEventos()
        return salva.toDetalheQuery()
    }
}

@Service
class AprovarDivergenciaUseCase(
    private val repository    : OrdemRecebimentoRepository,
    private val eventPublisher: EventPublisher
) {
    @Transactional
    fun executar(command: AprovarDivergenciaCommand): OrdemRecebimentoDetalheQuery {
        val ordem = buscar(command.ordemId)
        val aprovada = ordem.aprovarDivergencias(command.aprovadoPor)
        val salva = repository.salvar(aprovada)
        eventPublisher.publicarTodos(aprovada.eventos)
        aprovada.limparEventos()
        return salva.toDetalheQuery()
    }
}

@Service
class RejeitarRecebimentoUseCase(
    private val repository    : OrdemRecebimentoRepository,
    private val eventPublisher: EventPublisher
) {
    @Transactional
    fun executar(command: RejeitarRecebimentoCommand) {
        val ordem = buscar(command.ordemId)
        val rejeitada = ordem.rejeitarRecebimento(command.aprovadoPor, command.motivo)
        repository.salvar(rejeitada)
        eventPublisher.publicarTodos(rejeitada.eventos)
        rejeitada.limparEventos()
    }
}

// =============================================================================
// PUTAWAY E CONCLUSÃO
// =============================================================================

@Service
class DefinirEnderecoPutawayUseCase(
    private val repository: OrdemRecebimentoRepository
) {
    @Transactional
    fun executar(command: DefinirEnderecoPutawayCommand): ItemRecebimentoQuery {
        val ordem = buscar(command.ordemId)
        val atualizada = ordem.definirEnderecoPutaway(
            command.itemId,
            EnderecoId(command.enderecoId)
        )
        val salva = repository.salvar(atualizada)
        return salva.itens.first { it.id == command.itemId }.toQuery()
    }
}

@Service
class ConcluirRecebimentoUseCase(
    private val repository    : OrdemRecebimentoRepository,
    private val eventPublisher: EventPublisher
) {
    @Transactional
    fun executar(command: ConcluirRecebimentoCommand): OrdemRecebimentoDetalheQuery {
        val ordem = buscar(command.ordemId)
        val concluida = ordem.concluir()
        val salva = repository.salvar(concluida)

        // RecebimentoConcluido → Inventory cria as PosicaoEstoque
        eventPublisher.publicarTodos(concluida.eventos)
        concluida.limparEventos()

        return salva.toDetalheQuery()
    }
}

@Service
class CancelarOrdemUseCase(
    private val repository    : OrdemRecebimentoRepository,
    private val eventPublisher: EventPublisher
) {
    @Transactional
    fun executar(command: CancelarOrdemCommand) {
        val ordem = buscar(command.ordemId)
        val cancelada = ordem.cancelar(command.motivo)
        repository.salvar(cancelada)
        eventPublisher.publicarTodos(cancelada.eventos)
        cancelada.limparEventos()
    }
}

// =============================================================================
// CONSULTAS
// =============================================================================

@Service
class ConsultarOrdemUseCase(
    private val repository: OrdemRecebimentoRepository
) {
    @Transactional(readOnly = true)
    fun buscarPorId(id: Long): OrdemRecebimentoDetalheQuery =
        buscar(id).toDetalheQuery()

    @Transactional(readOnly = true)
    fun listarPorArmazem(
        armazemId: Long,
        status: StatusOrdemRecebimento?
    ): List<OrdemRecebimentoResumoQuery> {
        val ordens = if (status != null)
            repository.listarPorStatus(ArmazemId(armazemId), status)
        else
            repository.listarPorArmazem(ArmazemId(armazemId))
        return ordens.map { it.toResumoQuery() }
    }

    @Transactional(readOnly = true)
    fun listarPendentesAprovacao(armazemId: Long): List<OrdemRecebimentoResumoQuery> =
        repository.listarPendentesAprovacao(ArmazemId(armazemId)).map { it.toResumoQuery() }
}

// =============================================================================
// Helpers e mapeamentos
// =============================================================================

private fun OrdemRecebimentoRepository.buscarOuLancar(id: Long) =
    buscarPorId(id) ?: throw OrdemRecebimentoNaoEncontradaException(id)

private fun CriarOrdemPOUseCase.buscar(id: Long)           = repository.buscarOuLancar(id)
private fun IniciarConferenciaUseCase.buscar(id: Long)     = repository.buscarOuLancar(id)
private fun ConferirItemUseCase.buscar(id: Long)           = repository.buscarOuLancar(id)
private fun AdicionarItemCegoUseCase.buscar(id: Long)      = repository.buscarOuLancar(id)
private fun RejeitarItemUseCase.buscar(id: Long)           = repository.buscarOuLancar(id)
private fun FinalizarConferenciaUseCase.buscar(id: Long)   = repository.buscarOuLancar(id)
private fun AprovarDivergenciaUseCase.buscar(id: Long)     = repository.buscarOuLancar(id)
private fun RejeitarRecebimentoUseCase.buscar(id: Long)    = repository.buscarOuLancar(id)
private fun DefinirEnderecoPutawayUseCase.buscar(id: Long) = repository.buscarOuLancar(id)
private fun ConcluirRecebimentoUseCase.buscar(id: Long)    = repository.buscarOuLancar(id)
private fun CancelarOrdemUseCase.buscar(id: Long)          = repository.buscarOuLancar(id)
private fun ConsultarOrdemUseCase.buscar(id: Long)         = repository.buscarOuLancar(id)

internal fun OrdemRecebimento.toResumoQuery() = OrdemRecebimentoResumoQuery(
    id                  = id!!,
    armazemId           = armazemId.valor,
    modalidade          = modalidade,
    modalidadeDescricao = modalidade.descricao,
    documentoRef        = documentoRef,
    fornecedorNome      = fornecedorNome,
    status              = status,
    statusDescricao     = status.descricao,
    totalItens          = itens.size,
    itensConferidos     = totalItensConferidos(),
    itensDivergentes    = totalItensDivergentes(),
    itensRejeitados     = totalItensRejeitados(),
    progressoPercent    = progressoPercent(),
    temDivergencias     = temDivergencias(),
    criadaEm            = criadaEm,
    iniciadaEm          = iniciadaEm
)

internal fun OrdemRecebimento.toDetalheQuery() = OrdemRecebimentoDetalheQuery(
    id                  = id!!,
    armazemId           = armazemId.valor,
    modalidade          = modalidade,
    modalidadeDescricao = modalidade.descricao,
    documentoRef        = documentoRef,
    fornecedorNome      = fornecedorNome,
    status              = status,
    statusDescricao     = status.descricao,
    itens               = itens.map { it.toQuery() },
    progressoPercent    = progressoPercent(),
    totalItens          = itens.size,
    itensConferidos     = totalItensConferidos(),
    itensDivergentes    = totalItensDivergentes(),
    itensRejeitados     = totalItensRejeitados(),
    temDivergencias     = temDivergencias(),
    configuracao        = ConfiguracaoQuery(
        divergenciaBloqueiaRecebimento = configuracao.divergenciaBloqueiaRecebimento,
        putawayAutomatico              = configuracao.putawayAutomatico,
        diasToleranciaVencimento       = configuracao.diasToleranciaVencimento
    ),
    aprovadaPor         = aprovadaPor,
    aprovadaEm          = aprovadaEm,
    criadaEm            = criadaEm,
    iniciadaEm          = iniciadaEm,
    concluidaEm         = concluidaEm
)

internal fun ItemRecebimento.toQuery() = ItemRecebimentoQuery(
    id                   = id!!,
    skuId                = skuId.valor,
    descricaoSku         = descricaoSku,
    quantidadeEsperada   = quantidadeEsperada,
    quantidadeRecebida   = quantidadeRecebida,
    quantidadeDivergencia = quantidadeDivergencia(),
    loteNumero           = loteNumero,
    loteValidade         = loteValidade?.toString(),
    status               = status,
    statusDescricao      = status.descricao,
    temDivergencia       = temDivergencia(),
    motivoRejeicao       = motivoRejeicao,
    sugestaoPutaway      = sugestaoPutaway?.let {
        SugestaoPutawayQuery(
            enderecoId      = it.enderecoId.valor,
            codigoEndereco  = it.codigoEndereco,
            origem          = it.origem,
            origemDescricao = it.origem.descricao,
            justificativa   = it.justificativa
        )
    },
    enderecoDestino      = enderecoDestino?.valor,
    conferidoEm          = conferidoEm
)
