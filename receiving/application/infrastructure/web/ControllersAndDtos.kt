package br.com.wms.receiving.infrastructure.web

import br.com.wms.receiving.application.command.*
import br.com.wms.receiving.application.query.*
import br.com.wms.receiving.application.usecase.*
import br.com.wms.receiving.domain.vo.StatusOrdemRecebimento
import jakarta.validation.Valid
import jakarta.validation.constraints.*
import org.springframework.http.HttpStatus
import org.springframework.http.ResponseEntity
import org.springframework.web.bind.annotation.*

// =============================================================================
// REQUEST DTOs
// =============================================================================

data class CriarOrdemPORequest(
    @field:NotNull  val armazemId     : Long,
    @field:NotBlank val documentoRef  : String,
    @field:NotNull  val fornecedorId  : Long,
    @field:NotBlank val fornecedorNome: String,
    @field:NotEmpty val itens         : List<ItemEsperadoRequest>
)

data class ItemEsperadoRequest(
    @field:NotNull val skuId             : Long,
    @field:NotBlank val descricaoSku     : String,
    @field:Min(1)   val quantidadeEsperada: Int
)

data class CriarOrdemNFeRequest(
    @field:NotNull  val armazemId : Long,
    @field:NotBlank @field:Size(min = 44, max = 44) val chaveNfe: String
)

data class CriarOrdemCegaRequest(
    @field:NotNull val armazemId     : Long,
    val fornecedorNome: String? = null,
    val observacoes   : String? = null
)

data class ConferirItemRequest(
    @field:Min(0)   val quantidadeRecebida: Int,
    val loteNumero  : String? = null,
    val loteValidade: String? = null
)

data class AdicionarItemCegoRequest(
    @field:NotNull  val skuId            : Long,
    @field:NotBlank val descricaoSku     : String,
    @field:Min(1)   val quantidadeRecebida: Int,
    val loteNumero  : String? = null,
    val loteValidade: String? = null
)

data class RejeitarItemRequest(
    @field:NotBlank val motivo: String
)

data class AprovarDivergenciaRequest(
    @field:NotBlank val aprovadoPor: String
)

data class RejeitarRecebimentoRequest(
    @field:NotBlank val aprovadoPor: String,
    @field:NotBlank val motivo     : String
)

data class DefinirEnderecoPutawayRequest(
    @field:NotNull val enderecoId: Long
)

data class CancelarOrdemRequest(
    @field:NotBlank val motivo: String
)

// =============================================================================
// CONTROLLERS
// =============================================================================

/**
 * Criação de ordens de recebimento — três endpoints, uma modalidade cada.
 */
@RestController
@RequestMapping("/api/v1/recebimentos")
class OrdemRecebimentoController(
    private val criarPO         : CriarOrdemPOUseCase,
    private val criarNFe        : CriarOrdemNFeUseCase,
    private val criarCego       : CriarOrdemCegaUseCase,
    private val iniciarConf     : IniciarConferenciaUseCase,
    private val finalizarConf   : FinalizarConferenciaUseCase,
    private val aprovarDiv      : AprovarDivergenciaUseCase,
    private val rejeitarRec     : RejeitarRecebimentoUseCase,
    private val concluir        : ConcluirRecebimentoUseCase,
    private val cancelar        : CancelarOrdemUseCase,
    private val consultar       : ConsultarOrdemUseCase
) {
    @PostMapping("/pedido-compra")
    fun criarPO(@Valid @RequestBody req: CriarOrdemPORequest): ResponseEntity<OrdemRecebimentoDetalheQuery> =
        ResponseEntity.status(HttpStatus.CREATED).body(
            criarPO.executar(CriarOrdemRecebimentoPOCommand(
                armazemId      = req.armazemId,
                documentoRef   = req.documentoRef,
                fornecedorId   = req.fornecedorId,
                fornecedorNome = req.fornecedorNome,
                itens          = req.itens.map { ItemEsperadoCommand(it.skuId, it.descricaoSku, it.quantidadeEsperada) }
            ))
        )

    @PostMapping("/nfe")
    fun criarNFe(@Valid @RequestBody req: CriarOrdemNFeRequest): ResponseEntity<OrdemRecebimentoDetalheQuery> =
        ResponseEntity.status(HttpStatus.CREATED).body(
            criarNFe.executar(CriarOrdemRecebimentoNFeCommand(req.armazemId, req.chaveNfe))
        )

    @PostMapping("/cego")
    fun criarCego(@Valid @RequestBody req: CriarOrdemCegaRequest): ResponseEntity<OrdemRecebimentoDetalheQuery> =
        ResponseEntity.status(HttpStatus.CREATED).body(
            criarCego.executar(CriarOrdemRecebimentoCegoCommand(req.armazemId, req.fornecedorNome, req.observacoes))
        )

    @GetMapping("/{id}")
    fun buscar(@PathVariable id: Long): ResponseEntity<OrdemRecebimentoDetalheQuery> =
        ResponseEntity.ok(consultar.buscarPorId(id))

    @GetMapping
    fun listar(
        @RequestParam armazemId: Long,
        @RequestParam(required = false) status: StatusOrdemRecebimento?
    ): ResponseEntity<List<OrdemRecebimentoResumoQuery>> =
        ResponseEntity.ok(consultar.listarPorArmazem(armazemId, status))

    @GetMapping("/pendentes-aprovacao")
    fun pendentesAprovacao(@RequestParam armazemId: Long): ResponseEntity<List<OrdemRecebimentoResumoQuery>> =
        ResponseEntity.ok(consultar.listarPendentesAprovacao(armazemId))

    @PostMapping("/{id}/conferencia/inicio")
    fun iniciarConferencia(@PathVariable id: Long): ResponseEntity<OrdemRecebimentoDetalheQuery> =
        ResponseEntity.ok(iniciarConf.executar(IniciarConferenciaCommand(id)))

    @PostMapping("/{id}/conferencia/finalizacao")
    fun finalizarConferencia(@PathVariable id: Long): ResponseEntity<OrdemRecebimentoDetalheQuery> =
        ResponseEntity.ok(finalizarConf.executar(FinalizarConferenciaCommand(id)))

    @PostMapping("/{id}/aprovacao")
    fun aprovar(
        @PathVariable id: Long,
        @Valid @RequestBody req: AprovarDivergenciaRequest
    ): ResponseEntity<OrdemRecebimentoDetalheQuery> =
        ResponseEntity.ok(aprovarDiv.executar(AprovarDivergenciaCommand(id, req.aprovadoPor)))

    @DeleteMapping("/{id}/aprovacao")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    fun rejeitar(
        @PathVariable id: Long,
        @Valid @RequestBody req: RejeitarRecebimentoRequest
    ) = rejeitarRec.executar(RejeitarRecebimentoCommand(id, req.aprovadoPor, req.motivo))

    @PostMapping("/{id}/conclusao")
    fun concluir(@PathVariable id: Long): ResponseEntity<OrdemRecebimentoDetalheQuery> =
        ResponseEntity.ok(concluir.executar(ConcluirRecebimentoCommand(id)))

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    fun cancelar(
        @PathVariable id: Long,
        @Valid @RequestBody req: CancelarOrdemRequest
    ) = cancelar.executar(CancelarOrdemCommand(id, req.motivo))
}

/**
 * Endpoints de conferência item a item — usados pelo coletor do operador.
 */
@RestController
@RequestMapping("/api/v1/recebimentos/{ordemId}/itens")
class ItemConferenciaController(
    private val conferirItem    : ConferirItemUseCase,
    private val adicionarCego   : AdicionarItemCegoUseCase,
    private val rejeitarItem    : RejeitarItemUseCase,
    private val definirPutaway  : DefinirEnderecoPutawayUseCase
) {
    @PostMapping("/{itemId}/conferencia")
    fun conferir(
        @PathVariable ordemId : Long,
        @PathVariable itemId  : Long,
        @Valid @RequestBody req: ConferirItemRequest
    ): ResponseEntity<ItemRecebimentoQuery> =
        ResponseEntity.ok(
            conferirItem.executar(ConferirItemCommand(
                ordemId            = ordemId,
                itemId             = itemId,
                quantidadeRecebida = req.quantidadeRecebida,
                loteNumero         = req.loteNumero,
                loteValidade       = req.loteValidade
            ))
        )

    @PostMapping
    fun adicionarCego(
        @PathVariable ordemId : Long,
        @Valid @RequestBody req: AdicionarItemCegoRequest
    ): ResponseEntity<ItemRecebimentoQuery> =
        ResponseEntity.status(HttpStatus.CREATED).body(
            adicionarCego.executar(AdicionarItemCegoCommand(
                ordemId             = ordemId,
                skuId               = req.skuId,
                descricaoSku        = req.descricaoSku,
                quantidadeRecebida  = req.quantidadeRecebida,
                loteNumero          = req.loteNumero,
                loteValidade        = req.loteValidade
            ))
        )

    @PostMapping("/{itemId}/rejeicao")
    fun rejeitar(
        @PathVariable ordemId : Long,
        @PathVariable itemId  : Long,
        @Valid @RequestBody req: RejeitarItemRequest
    ): ResponseEntity<ItemRecebimentoQuery> =
        ResponseEntity.ok(rejeitarItem.executar(RejeitarItemCommand(ordemId, itemId, req.motivo)))

    @PostMapping("/{itemId}/putaway")
    fun putaway(
        @PathVariable ordemId : Long,
        @PathVariable itemId  : Long,
        @Valid @RequestBody req: DefinirEnderecoPutawayRequest
    ): ResponseEntity<ItemRecebimentoQuery> =
        ResponseEntity.ok(definirPutaway.executar(DefinirEnderecoPutawayCommand(ordemId, itemId, req.enderecoId)))
}
