package br.com.wms.warehousestructure.infrastructure.web.controller

import br.com.wms.warehousestructure.application.command.*
import br.com.wms.warehousestructure.application.query.*
import br.com.wms.warehousestructure.application.usecase.*
import br.com.wms.warehousestructure.domain.vo.TipoEndereco
import br.com.wms.warehousestructure.infrastructure.web.dto.*
import jakarta.validation.Valid
import org.springframework.http.HttpStatus
import org.springframework.http.ResponseEntity
import org.springframework.web.bind.annotation.*

/**
 * Controller REST para Armazéns.
 *
 * Responsabilidades exclusivas desse layer:
 * - Deserialização/serialização HTTP
 * - Validação sintática (Bean Validation via @Valid)
 * - Mapeamento de DTOs de request → Commands
 * - Mapeamento de Queries → DTOs de response
 * - HTTP status codes adequados
 *
 * Nenhuma lógica de negócio aqui.
 */
@RestController
@RequestMapping("/api/v1/armazens")
class ArmazemController(
    private val criarArmazem: CriarArmazemUseCase,
    private val consultarArmazem: ConsultarArmazemUseCase
) {

    @PostMapping
    fun criar(@Valid @RequestBody request: CriarArmazemRequest): ResponseEntity<ArmazemResponse> {
        val result = criarArmazem.executar(request.toCommand())
        return ResponseEntity.status(HttpStatus.CREATED).body(result.toResponse())
    }

    @GetMapping("/{id}")
    fun buscarPorId(@PathVariable id: Long): ResponseEntity<ArmazemResponse> {
        val result = consultarArmazem.buscarPorId(id)
        return ResponseEntity.ok(result.toResponse())
    }

    @GetMapping
    fun listarTodos(): ResponseEntity<List<ArmazemResponse>> {
        val result = consultarArmazem.listarTodos()
        return ResponseEntity.ok(result.map { it.toResponse() })
    }
}

/**
 * Controller REST para Endereços de Armazenagem.
 * Rotas aninhadas sob /armazens/{armazemId}/enderecos seguem REST resource hierarchy.
 */
@RestController
@RequestMapping("/api/v1/armazens/{armazemId}/enderecos")
class EnderecoController(
    private val adicionarEndereco: AdicionarEnderecoUseCase,
    private val adicionarEmLote: AdicionarEnderecoEmLoteUseCase,
    private val desativarEndereco: DesativarEnderecoUseCase,
    private val reativarEndereco: ReativarEnderecoUseCase,
    private val consultarEndereco: ConsultarEnderecoUseCase
) {

    @PostMapping
    fun adicionar(
        @PathVariable armazemId: Long,
        @Valid @RequestBody request: AdicionarEnderecoRequest
    ): ResponseEntity<EnderecoDetalheResponse> {
        val result = adicionarEndereco.executar(request.toCommand(armazemId))
        return ResponseEntity.status(HttpStatus.CREATED).body(result.toDetalheResponse())
    }

    @PostMapping("/lote")
    fun adicionarEmLote(
        @PathVariable armazemId: Long,
        @Valid @RequestBody request: AdicionarEnderecosEmLoteRequest
    ): ResponseEntity<LoteResponse<EnderecoResponse>> {
        val command = AdicionarEnderecoEmLoteCommand(
            armazemId = armazemId,
            enderecos = request.enderecos.map { it.toCommand(armazemId) }
        )
        val result = adicionarEmLote.executar(command)
        return ResponseEntity.status(HttpStatus.CREATED).body(
            LoteResponse(total = result.size, itens = result.map { it.toResponse() })
        )
    }

    @GetMapping
    fun listar(
        @PathVariable armazemId: Long,
        @RequestParam(required = false) tipo: TipoEndereco?
    ): ResponseEntity<List<EnderecoResponse>> {
        val result = if (tipo != null)
            consultarEndereco.listarPorTipo(armazemId, tipo)
        else
            consultarEndereco.listarPorArmazem(armazemId)
        return ResponseEntity.ok(result.map { it.toResponse() })
    }

    @GetMapping("/picking")
    fun listarPicking(@PathVariable armazemId: Long): ResponseEntity<List<EnderecoResponse>> {
        val result = consultarEndereco.listarEnderecosDePicking(armazemId)
        return ResponseEntity.ok(result.map { it.toResponse() })
    }

    @GetMapping("/{codigo}")
    fun buscarPorCodigo(
        @PathVariable armazemId: Long,
        @PathVariable codigo: String
    ): ResponseEntity<EnderecoDetalheResponse> {
        val result = consultarEndereco.buscarPorCodigo(armazemId, codigo)
        return ResponseEntity.ok(result.toDetalheResponse())
    }

    @DeleteMapping("/{codigo}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    fun desativar(
        @PathVariable armazemId: Long,
        @PathVariable codigo: String
    ) {
        desativarEndereco.executar(DesativarEnderecoCommand(armazemId, codigo))
    }

    @PatchMapping("/{codigo}/reativar")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    fun reativar(
        @PathVariable armazemId: Long,
        @PathVariable codigo: String
    ) {
        reativarEndereco.executar(ReativarEnderecoCommand(armazemId, codigo))
    }
}

// =============================================================================
// Mapeamentos request → command e query → response
// Responsabilidade do controller — não vaza para outros layers
// =============================================================================

private fun CriarArmazemRequest.toCommand() = CriarArmazemCommand(
    codigo = codigo,
    nome   = nome,
    cnpj   = cnpj,
    cidade = cidade,
    uf     = uf.uppercase()
)

private fun AdicionarEnderecoRequest.toCommand(armazemId: Long) = AdicionarEnderecoCommand(
    armazemId            = armazemId,
    corredor             = corredor.uppercase(),
    modulo               = modulo,
    nivel                = nivel,
    posicao              = posicao,
    tipo                 = tipo,
    capacidadeQuantidade = capacidadeQuantidade,
    capacidadeUnidade    = capacidadeUnidade,
    descricao            = descricao,
    pesoMaximoKg         = pesoMaximoKg,
    temperaturaMinGraus  = temperaturaMinGraus,
    temperaturaMaxGraus  = temperaturaMaxGraus,
    familiasPermitidas   = familiasPermitidas
)

private fun ArmazemQuery.toResponse() = ArmazemResponse(
    id               = id,
    codigo           = codigo,
    nome             = nome,
    cnpj             = cnpj,
    cidade           = cidade,
    uf               = uf,
    ativo            = ativo,
    criadoEm         = criadoEm,
    totalEnderecos   = totalEnderecos,
    enderecosPorTipo = enderecosPorTipo
)

private fun EnderecoQuery.toResponse() = EnderecoResponse(
    id                 = id,
    armazemId          = armazemId,
    codigo             = codigo,
    tipo               = tipo.name,
    tipoDescricao      = tipDescricao,
    capacidade         = CapacidadeResponse(capacidadeQuantidade, capacidadeUnidade.name),
    descricao          = descricao,
    ativo              = ativo,
    temRestricoes      = temRestricoes,
    visivelParaPicking = visivelParaPicking,
    criadoEm          = criadoEm
)

private fun EnderecoDetalheQuery.toDetalheResponse() = EnderecoDetalheResponse(
    id        = id,
    armazemId = armazemId,
    codigo    = codigo,
    localizacao = LocalizacaoResponse(corredor, modulo, nivel, posicao),
    tipo           = tipo.name,
    tipoDescricao  = tipoDescricao,
    capacidade     = CapacidadeResponse(capacidadeQuantidade, capacidadeUnidade.name),
    descricao      = descricao,
    ativo          = ativo,
    restricoes = RestricaoResponse(
        pesoMaximoKg        = restricoes.pesoMaximoKg,
        temperaturaMinGraus = restricoes.temperaturaMinGraus,
        temperaturaMaxGraus = restricoes.temperaturaMaxGraus,
        familiasPermitidas  = restricoes.familiasPermitidas
    ),
    permissoes = PermissoesResponse(
        visivelParaPicking   = visivelParaPicking,
        permiteEntrada       = permiteEntrada,
        permiteSaida         = permiteSaida,
        permiteTransferencia = permiteTransferencia
    ),
    criadoEm = criadoEm
)
