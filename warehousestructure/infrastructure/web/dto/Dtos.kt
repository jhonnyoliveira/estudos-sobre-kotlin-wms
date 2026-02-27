package br.com.wms.warehousestructure.infrastructure.web.dto

import br.com.wms.warehousestructure.domain.vo.TipoEndereco
import br.com.wms.warehousestructure.domain.vo.UnidadeCapacidade
import jakarta.validation.Valid
import jakarta.validation.constraints.*
import java.time.Instant

// =============================================================================
// REQUEST DTOs
// =============================================================================

data class CriarArmazemRequest(
    @field:NotBlank(message = "Código é obrigatório")
    @field:Size(max = 20, message = "Código deve ter no máximo 20 caracteres")
    val codigo: String,

    @field:NotBlank(message = "Nome é obrigatório")
    @field:Size(max = 100, message = "Nome deve ter no máximo 100 caracteres")
    val nome: String,

    @field:NotBlank(message = "CNPJ é obrigatório")
    @field:Pattern(regexp = "\\d{14}", message = "CNPJ deve ter 14 dígitos numéricos, sem formatação")
    val cnpj: String,

    @field:NotBlank(message = "Cidade é obrigatória")
    @field:Size(max = 80, message = "Cidade deve ter no máximo 80 caracteres")
    val cidade: String,

    @field:NotBlank(message = "UF é obrigatória")
    @field:Size(min = 2, max = 2, message = "UF deve ter exatamente 2 caracteres")
    val uf: String
)

data class AdicionarEnderecoRequest(
    @field:NotBlank(message = "Corredor é obrigatório")
    @field:Pattern(regexp = "[A-Za-z]+", message = "Corredor deve conter apenas letras")
    val corredor: String,

    @field:Min(1, message = "Módulo deve ser maior que zero")
    @field:Max(99, message = "Módulo deve ser no máximo 99")
    val modulo: Int,

    @field:Min(1, message = "Nível deve ser maior que zero")
    @field:Max(99, message = "Nível deve ser no máximo 99")
    val nivel: Int,

    @field:Min(1, message = "Posição deve ser maior que zero")
    @field:Max(99, message = "Posição deve ser no máximo 99")
    val posicao: Int,

    @field:NotNull(message = "Tipo de endereço é obrigatório")
    val tipo: TipoEndereco,

    @field:Min(1, message = "Capacidade deve ser maior que zero")
    val capacidadeQuantidade: Int,

    @field:NotNull(message = "Unidade de capacidade é obrigatória")
    val capacidadeUnidade: UnidadeCapacidade,

    @field:Size(max = 200, message = "Descrição deve ter no máximo 200 caracteres")
    val descricao: String? = null,

    @field:Positive(message = "Peso máximo deve ser positivo")
    val pesoMaximoKg: Double? = null,

    val temperaturaMinGraus: Int? = null,
    val temperaturaMaxGraus: Int? = null,

    val familiasPermitidas: Set<String> = emptySet()
)

data class AdicionarEnderecosEmLoteRequest(
    @field:NotEmpty(message = "Lista de endereços não pode ser vazia")
    @field:Size(max = 1000, message = "Máximo de 1000 endereços por lote")
    @field:Valid
    val enderecos: List<AdicionarEnderecoRequest>
)

// =============================================================================
// RESPONSE DTOs
// =============================================================================

data class ArmazemResponse(
    val id: Long,
    val codigo: String,
    val nome: String,
    val cnpj: String,
    val cidade: String,
    val uf: String,
    val ativo: Boolean,
    val criadoEm: Instant,
    val totalEnderecos: Int,
    val enderecosPorTipo: Map<String, Int>
)

data class EnderecoResponse(
    val id: Long,
    val armazemId: Long,
    val codigo: String,
    val tipo: String,
    val tipoDescricao: String,
    val capacidade: CapacidadeResponse,
    val descricao: String?,
    val ativo: Boolean,
    val temRestricoes: Boolean,
    val visivelParaPicking: Boolean,
    val criadoEm: Instant
)

data class EnderecoDetalheResponse(
    val id: Long,
    val armazemId: Long,
    val codigo: String,
    val localizacao: LocalizacaoResponse,
    val tipo: String,
    val tipoDescricao: String,
    val capacidade: CapacidadeResponse,
    val descricao: String?,
    val ativo: Boolean,
    val restricoes: RestricaoResponse,
    val permissoes: PermissoesResponse,
    val criadoEm: Instant
)

data class LocalizacaoResponse(
    val corredor: String,
    val modulo: Int,
    val nivel: Int,
    val posicao: Int
)

data class CapacidadeResponse(
    val quantidade: Int,
    val unidade: String
)

data class RestricaoResponse(
    val pesoMaximoKg: Double?,
    val temperaturaMinGraus: Int?,
    val temperaturaMaxGraus: Int?,
    val familiasPermitidas: Set<String>
)

data class PermissoesResponse(
    val visivelParaPicking: Boolean,
    val permiteEntrada: Boolean,
    val permiteSaida: Boolean,
    val permiteTransferencia: Boolean
)

data class LoteResponse<T>(
    val total: Int,
    val itens: List<T>
)
