package br.com.wms.picking.domain.exception

open class PickingDomainException(message: String) : RuntimeException(message)

class OndaNaoEncontradaException(id: Long) :
    PickingDomainException("Onda de separação com id '$id' não encontrada")

class OperacaoPickingInvalidaException(motivo: String) :
    PickingDomainException(motivo)

class RoteirioVazioException :
    PickingDomainException("Não foi possível gerar roteiro: nenhum item disponível para picking")
