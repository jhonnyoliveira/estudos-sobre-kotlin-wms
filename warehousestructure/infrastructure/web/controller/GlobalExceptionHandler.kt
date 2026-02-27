package br.com.wms.warehousestructure.infrastructure.web.controller

import br.com.wms.warehousestructure.domain.exception.*
import org.springframework.http.HttpStatus
import org.springframework.http.ResponseEntity
import org.springframework.web.bind.MethodArgumentNotValidException
import org.springframework.web.bind.annotation.ExceptionHandler
import org.springframework.web.bind.annotation.RestControllerAdvice
import java.time.Instant

/**
 * Tratamento global de exceções — mapeia exceções de domínio para HTTP.
 *
 * Princípio: o domínio lança exceções de negócio sem conhecer HTTP.
 * Esse handler faz a tradução na borda da aplicação.
 */
@RestControllerAdvice
class GlobalExceptionHandler {

    @ExceptionHandler(EnderecoNaoEncontradoException::class, ArmazemNaoEncontradoException::class)
    fun handleNotFound(ex: DomainException): ResponseEntity<ErroResponse> =
        ResponseEntity.status(HttpStatus.NOT_FOUND)
            .body(ErroResponse.de(HttpStatus.NOT_FOUND, ex.message!!))

    @ExceptionHandler(EnderecoJaExisteException::class)
    fun handleConflict(ex: DomainException): ResponseEntity<ErroResponse> =
        ResponseEntity.status(HttpStatus.CONFLICT)
            .body(ErroResponse.de(HttpStatus.CONFLICT, ex.message!!))

    @ExceptionHandler(OperacaoNaoPermitidaException::class)
    fun handleUnprocessable(ex: DomainException): ResponseEntity<ErroResponse> =
        ResponseEntity.status(HttpStatus.UNPROCESSABLE_ENTITY)
            .body(ErroResponse.de(HttpStatus.UNPROCESSABLE_ENTITY, ex.message!!))

    @ExceptionHandler(IllegalArgumentException::class)
    fun handleIllegalArgument(ex: IllegalArgumentException): ResponseEntity<ErroResponse> =
        ResponseEntity.status(HttpStatus.BAD_REQUEST)
            .body(ErroResponse.de(HttpStatus.BAD_REQUEST, ex.message ?: "Requisição inválida"))

    @ExceptionHandler(MethodArgumentNotValidException::class)
    fun handleValidation(ex: MethodArgumentNotValidException): ResponseEntity<ErroResponse> {
        val erros = ex.bindingResult.fieldErrors.map {
            CampoInvalidoResponse(campo = it.field, mensagem = it.defaultMessage ?: "Inválido")
        }
        return ResponseEntity.status(HttpStatus.BAD_REQUEST).body(
            ErroResponse(
                status   = HttpStatus.BAD_REQUEST.value(),
                erro     = "Dados inválidos",
                mensagem = "Um ou mais campos não passaram na validação",
                ocorridoEm = Instant.now(),
                campos   = erros
            )
        )
    }
}

data class ErroResponse(
    val status: Int,
    val erro: String,
    val mensagem: String,
    val ocorridoEm: Instant,
    val campos: List<CampoInvalidoResponse> = emptyList()
) {
    companion object {
        fun de(httpStatus: HttpStatus, mensagem: String) = ErroResponse(
            status     = httpStatus.value(),
            erro       = httpStatus.reasonPhrase,
            mensagem   = mensagem,
            ocorridoEm = Instant.now()
        )
    }
}

data class CampoInvalidoResponse(
    val campo: String,
    val mensagem: String
)
