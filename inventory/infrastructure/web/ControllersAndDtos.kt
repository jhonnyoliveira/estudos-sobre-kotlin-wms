package br.com.wms.inventory.infrastructure.web

import br.com.wms.inventory.application.command.*
import br.com.wms.inventory.application.query.*
import br.com.wms.inventory.application.usecase.*
import br.com.wms.inventory.domain.model.MotivoAjuste
import br.com.wms.inventory.domain.vo.EstrategiaAlocacao
import jakarta.validation.Valid
import jakarta.validation.constraints.*
import org.springframework.http.HttpStatus
import org.springframework.http.ResponseEntity
import org.springframework.web.bind.annotation.*

// =============================================================================
// REQUEST DTOs
// =============================================================================

data class EntrarEstoqueRequest(
    @field:NotNull val enderecoId: Long,
    @field:NotNull val skuId: Long,
    @field:NotBlank val loteNumero: String,
    val loteValidade: String? = null,
    @field:Min(1) val quantidade: Int
)

data class ReservarEstoqueRequest(
    @field:NotNull val skuId: Long,
    @field:Min(1) val quantidade: Int,
    @field:NotBlank val pedidoRef: String,
    @field:NotNull val estrategiaAlocacao: EstrategiaAlocacao
)

data class CancelarReservaRequest(
    @field:NotNull val skuId: Long,
    @field:NotBlank val pedidoRef: String,
    @field:Min(1) val quantidade: Int
)

data class ConsumirEstoqueRequest(
    @field:Min(1) val quantidade: Int,
    @field:NotBlank val pedidoRef: String
)

data class MoverEstoqueRequest(
    @field:NotNull val enderecoDestinoId: Long,
    @field:Min(1) val quantidade: Int
)

data class AjustarEstoqueRequest(
    @field:NotNull val delta: Int,
    @field:NotNull val motivo: MotivoAjuste,
    val observacao: String? = null
)

data class BloquearEstoqueRequest(
    @field:NotBlank val motivo: String
)

// =============================================================================
// CONTROLLERS
// =============================================================================

/**
 * Endpoints de movimentação — entrada, reserva, consumo, ajuste, bloqueio.
 * Organizados por armazém: /api/v1/armazens/{armazemId}/estoque
 */
@RestController
@RequestMapping("/api/v1/armazens/{armazemId}/estoque")
class EstoqueController(
    private val entrarEstoque: EntrarEstoqueUseCase,
    private val reservarEstoque: ReservarEstoqueUseCase,
    private val cancelarReserva: CancelarReservaUseCase,
    private val consultarEstoque: ConsultarEstoqueUseCase
) {
    /** Registra entrada de estoque — chamado pelo Receiving após conferência. */
    @PostMapping("/entrada")
    fun entrada(
        @PathVariable armazemId: Long,
        @Valid @RequestBody request: EntrarEstoqueRequest
    ): ResponseEntity<PosicaoEstoqueQuery> {
        val result = entrarEstoque.executar(request.toCommand(armazemId))
        return ResponseEntity.status(HttpStatus.CREATED).body(result)
    }

    /** Reserva estoque para um pedido — chamado pelo Picking/Orders. */
    @PostMapping("/reservas")
    fun reservar(
        @PathVariable armazemId: Long,
        @Valid @RequestBody request: ReservarEstoqueRequest
    ): ResponseEntity<ResultadoReservaQuery> {
        val result = reservarEstoque.executar(request.toCommand(armazemId))
        return ResponseEntity.status(HttpStatus.CREATED).body(result)
    }

    /** Cancela reserva de um pedido. */
    @DeleteMapping("/reservas/{pedidoRef}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    fun cancelarReserva(
        @PathVariable armazemId: Long,
        @PathVariable pedidoRef: String,
        @Valid @RequestBody request: CancelarReservaRequest
    ) {
        cancelarReserva.executar(CancelarReservaCommand(
            armazemId  = armazemId,
            skuId      = request.skuId,
            pedidoRef  = pedidoRef,
            quantidade = request.quantidade
        ))
    }

    /** Saldo consolidado de um SKU no armazém. */
    @GetMapping("/sku/{skuId}/saldo")
    fun saldo(
        @PathVariable armazemId: Long,
        @PathVariable skuId: Long
    ): ResponseEntity<SaldoSkuQuery> =
        ResponseEntity.ok(consultarEstoque.saldoPorSku(armazemId, skuId))

    /** Alertas de vencimento próximo. Parâmetro dias padrão = 30. */
    @GetMapping("/alertas/vencimento")
    fun alertasVencimento(
        @PathVariable armazemId: Long,
        @RequestParam(defaultValue = "30") dias: Int
    ): ResponseEntity<List<AlertaVencimentoQuery>> =
        ResponseEntity.ok(consultarEstoque.alertasVencimento(armazemId, dias))

    /** Rastreabilidade completa de um lote. */
    @GetMapping("/rastreabilidade/lote/{numeroLote}")
    fun rastreabilidadeLote(
        @PathVariable armazemId: Long,
        @PathVariable numeroLote: String
    ): ResponseEntity<List<PosicaoEstoqueQuery>> =
        ResponseEntity.ok(consultarEstoque.rastreabilidadePorLote(armazemId, numeroLote))
}

/**
 * Endpoints por posição individual — consumo, ajuste, bloqueio, movimentação.
 */
@RestController
@RequestMapping("/api/v1/estoque/posicoes")
class PosicaoEstoqueController(
    private val consumirEstoque: ConsumirEstoqueUseCase,
    private val moverEstoque: MoverEstoqueUseCase,
    private val ajustarEstoque: AjustarEstoqueUseCase,
    private val bloquearEstoque: BloquearEstoqueUseCase,
    private val desbloquearEstoque: DesbloquearEstoqueUseCase,
    private val consultarEstoque: ConsultarEstoqueUseCase
) {
    @GetMapping("/endereco/{enderecoId}")
    fun porEndereco(@PathVariable enderecoId: Long): ResponseEntity<OcupacaoEnderecoQuery> =
        ResponseEntity.ok(consultarEstoque.ocupacaoPorEndereco(enderecoId))

    @PostMapping("/{posicaoId}/consumo")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    fun consumir(
        @PathVariable posicaoId: Long,
        @Valid @RequestBody request: ConsumirEstoqueRequest
    ) {
        consumirEstoque.executar(ConsumirEstoqueCommand(posicaoId, request.quantidade, request.pedidoRef))
    }

    @PostMapping("/{posicaoId}/movimentacao")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    fun mover(
        @PathVariable posicaoId: Long,
        @Valid @RequestBody request: MoverEstoqueRequest
    ) {
        moverEstoque.executar(MoverEstoqueCommand(posicaoId, request.enderecoDestinoId, request.quantidade))
    }

    @PostMapping("/{posicaoId}/ajuste")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    fun ajustar(
        @PathVariable posicaoId: Long,
        @Valid @RequestBody request: AjustarEstoqueRequest
    ) {
        ajustarEstoque.executar(AjustarEstoqueCommand(posicaoId, request.delta, request.motivo, request.observacao))
    }

    @PostMapping("/{posicaoId}/bloqueio")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    fun bloquear(
        @PathVariable posicaoId: Long,
        @Valid @RequestBody request: BloquearEstoqueRequest
    ) {
        bloquearEstoque.executar(BloquearEstoqueCommand(posicaoId, request.motivo))
    }

    @DeleteMapping("/{posicaoId}/bloqueio")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    fun desbloquear(@PathVariable posicaoId: Long) {
        desbloquearEstoque.executar(DesbloquearEstoqueCommand(posicaoId))
    }
}

// =============================================================================
// Mapeamentos request → command
// =============================================================================

private fun EntrarEstoqueRequest.toCommand(armazemId: Long) = EntrarEstoqueCommand(
    armazemId    = armazemId,
    enderecoId   = enderecoId,
    skuId        = skuId,
    loteNumero   = loteNumero,
    loteValidade = loteValidade,
    quantidade   = quantidade
)

private fun ReservarEstoqueRequest.toCommand(armazemId: Long) = ReservarEstoqueCommand(
    armazemId          = armazemId,
    skuId              = skuId,
    quantidade         = quantidade,
    pedidoRef          = pedidoRef,
    estrategiaAlocacao = estrategiaAlocacao
)
