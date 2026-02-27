package br.com.wms.receiving.domain.exception

open class ReceivingDomainException(message: String) : RuntimeException(message)

class OrdemRecebimentoNaoEncontradaException(id: Long) :
    ReceivingDomainException("Ordem de recebimento com id '$id' não encontrada")

class ItemRecebimentoNaoEncontradoException(id: Long) :
    ReceivingDomainException("Item de recebimento com id '$id' não encontrado")

class ConferenciaInvalidaException(motivo: String) :
    ReceivingDomainException(motivo)

class OperacaoRecebimentoInvalidaException(motivo: String) :
    ReceivingDomainException(motivo)
