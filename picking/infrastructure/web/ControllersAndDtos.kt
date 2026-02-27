package br.com.wms.picking.infrastructure.web

import br.com.wms.picking.application.command.*
import br.com.wms.picking.application.query.*
import br.com.wms.picking.application.usecase.*
import br.com.wms.picking.domain.vo.ModoOnda
import br.com.wms.picking.domain.vo.MotivoDivergencia
import br.com.wms.picking.domain.vo.StatusOnda
import jakarta.validation.Valid
import jakarta.validation.constraints.*
import org.springframework.http.HttpStatus
import org.springframework.http.ResponseEntity
import org.springframework.web.bind.annotation.*

// =============================================================================
// REQUEST DTOs
// =============================================================================

data class CriarOndaRequest(
    @field:NotNull val armazemId  : Long,
    @field:NotNull val modo       : ModoOnda,
    @field:NotEmpty val pedidos   : List<ItemPedidoRequest>,
    val operadorId : Long? = null
)

data class ItemPedidoRequest(
    @field:NotBlank val pedidoRef  : String,
    @field:NotNull  val skuId      : Long,
    @field:Min(1)   val quantidade : Int,
    val estrategia : String = "FEFO"
)

data class IniciarOndaRequest(
    @field:NotNull val operadorId: Long
)

data class ConfirmarTarefaRequest(
    // sem campos — apenas confirma a coleta com quantidade exata
    val confirmado: Boolean = true
)

data class RegistrarDivergenciaRequest(
    @field:Min(0)  val quantidadeEncontrada : Int,
    @field:NotNull val motivo               : MotivoDivergencia,
    val observacao : String? = null
)

data class CancelarOndaRequest(
    @field:NotBlank val motivo: String
)

// =============================================================================
// CONTROLLERS
// =============================================================================

/**
 * Gerenciamento de ondas — criação, listagem, cancelamento.
 */
@RestController
@RequestMapping("/api/v1/ondas")
class OndaController(
    private val criarOnda     : CriarOndaUseCase,
    private val iniciarOnda   : IniciarOndaUseCase,
    private val cancelarOnda  : CancelarOndaUseCase,
    private val consultarOnda : ConsultarOndaUseCase
) {

    @PostMapping
    fun criar(@Valid @RequestBody request: CriarOndaRequest): ResponseEntity<OndaDetalheQuery> {
        val result = criarOnda.executar(
            CriarOndaCommand(
                armazemId  = request.armazemId,
                modo       = request.modo,
                pedidos    = request.pedidos.map {
                    ItemPedidoCommand(it.pedidoRef, it.skuId, it.quantidade, it.estrategia)
                },
                operadorId = request.operadorId
            )
        )
        return ResponseEntity.status(HttpStatus.CREATED).body(result)
    }

    @GetMapping("/{id}")
    fun buscarPorId(@PathVariable id: Long): ResponseEntity<OndaDetalheQuery> =
        ResponseEntity.ok(consultarOnda.buscarPorId(id))

    @GetMapping
    fun listar(
        @RequestParam armazemId: Long,
        @RequestParam(required = false) status: StatusOnda?
    ): ResponseEntity<List<OndaResumoQuery>> =
        ResponseEntity.ok(consultarOnda.listarPorArmazem(armazemId, status))

    @PostMapping("/{id}/inicio")
    fun iniciar(
        @PathVariable id: Long,
        @Valid @RequestBody request: IniciarOndaRequest
    ): ResponseEntity<OndaDetalheQuery> =
        ResponseEntity.ok(iniciarOnda.executar(IniciarOndaCommand(id, request.operadorId)))

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    fun cancelar(
        @PathVariable id: Long,
        @Valid @RequestBody request: CancelarOndaRequest
    ) = cancelarOnda.executar(CancelarOndaCommand(id, request.motivo))
}

/**
 * Endpoints do coletor — interface usada pelos operadores no chão do armazém.
 * Respostas minimalistas, otimizadas para telas pequenas e conexão instável.
 */
@RestController
@RequestMapping("/api/v1/ondas/{ondaId}/tarefas")
class TarefaPickingController(
    private val iniciarTarefa        : IniciarTarefaUseCase,
    private val confirmarTarefa      : ConfirmarTarefaUseCase,
    private val registrarDivergencia : RegistrarDivergenciaUseCase,
    private val consultarOnda        : ConsultarOndaUseCase
) {

    /** Próxima tarefa pendente — o coletor chama isso para saber para onde ir. */
    @GetMapping("/proxima")
    fun proxima(@PathVariable ondaId: Long): ResponseEntity<ProximaTarefaQuery> {
        val tarefa = consultarOnda.proximaTarefa(ondaId)
        return if (tarefa != null) ResponseEntity.ok(tarefa)
        else ResponseEntity.noContent().build()
    }

    /** Operador chegou ao endereço — inicia a tarefa. */
    @PostMapping("/{tarefaId}/inicio")
    fun iniciar(
        @PathVariable ondaId  : Long,
        @PathVariable tarefaId: Long
    ): ResponseEntity<ProximaTarefaQuery> =
        ResponseEntity.ok(iniciarTarefa.executar(IniciarTarefaCommand(ondaId, tarefaId)))

    /** Operador coletou a quantidade exata — confirma. */
    @PostMapping("/{tarefaId}/confirmacao")
    fun confirmar(
        @PathVariable ondaId  : Long,
        @PathVariable tarefaId: Long
    ): ResponseEntity<OndaResumoQuery> =
        ResponseEntity.ok(confirmarTarefa.executar(ConfirmarTarefaCommand(ondaId, tarefaId)))

    /** Operador encontrou quantidade diferente ou produto ausente — registra divergência. */
    @PostMapping("/{tarefaId}/divergencia")
    fun divergencia(
        @PathVariable ondaId  : Long,
        @PathVariable tarefaId: Long,
        @Valid @RequestBody request: RegistrarDivergenciaRequest
    ): ResponseEntity<OndaResumoQuery> =
        ResponseEntity.ok(
            registrarDivergencia.executar(
                RegistrarDivergenciaCommand(
                    ondaId               = ondaId,
                    tarefaId             = tarefaId,
                    quantidadeEncontrada = request.quantidadeEncontrada,
                    motivo               = request.motivo,
                    observacao           = request.observacao
                )
            )
        )
}

/**
 * Endpoint de consulta por operador — painel do supervisor.
 */
@RestController
@RequestMapping("/api/v1/operadores")
class OperadorPickingController(
    private val consultarOnda: ConsultarOndaUseCase
) {
    @GetMapping("/{operadorId}/onda-ativa")
    fun ondaAtiva(@PathVariable operadorId: Long): ResponseEntity<OndaDetalheQuery> {
        val onda = consultarOnda.ondaAtivaPorOperador(operadorId)
        return if (onda != null) ResponseEntity.ok(onda)
        else ResponseEntity.noContent().build()
    }
}
