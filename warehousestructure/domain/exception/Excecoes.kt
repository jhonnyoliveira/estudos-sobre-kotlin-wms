package br.com.wms.warehousestructure.domain.exception

import br.com.wms.warehousestructure.domain.vo.CodigoEndereco

/**
 * Exceções de domínio do contexto Warehouse Structure.
 *
 * São exceções de negócio — não erros técnicos. A camada de infraestrutura
 * (controller) as mapeia para os HTTP status codes adequados.
 */

class EnderecoNaoEncontradoException(codigo: CodigoEndereco) :
    DomainException("Endereço '${codigo.valor}' não encontrado no armazém")

class EnderecoJaExisteException(codigo: CodigoEndereco) :
    DomainException("Já existe um endereço com o código '${codigo.valor}' neste armazém")

class ArmazemNaoEncontradoException(id: Long) :
    DomainException("Armazém com id '$id' não encontrado")

class ArmazemNaoEncontradoPorCodigoException(codigo: String) :
    DomainException("Armazém com código '$codigo' não encontrado")

class OperacaoNaoPermitidaException(motivo: String) :
    DomainException(motivo)

/**
 * Superclasse de todas as exceções de negócio deste contexto.
 * Facilita o tratamento genérico na camada de infraestrutura.
 */
open class DomainException(message: String) : RuntimeException(message)
