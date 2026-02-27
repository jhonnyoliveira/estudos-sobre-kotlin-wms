package br.com.wms.inventory.domain.exception

import br.com.wms.inventory.domain.vo.EnderecoId
import br.com.wms.inventory.domain.vo.Lote
import br.com.wms.inventory.domain.vo.Quantidade
import br.com.wms.inventory.domain.vo.SkuId

open class InventoryDomainException(message: String) : RuntimeException(message)

class EstoqueInsuficienteException(
    skuId: SkuId,
    enderecoId: EnderecoId,
    solicitado: Quantidade,
    disponivel: Quantidade
) : InventoryDomainException(
    "Estoque insuficiente para SKU $skuId no endereço $enderecoId: " +
    "solicitado=$solicitado, disponível=$disponivel"
)

class EstoqueVencidoException(lote: Lote) :
    InventoryDomainException(
        "Lote '${lote.numero}' vencido em ${lote.validade} não pode ser reservado"
    )

class OperacaoDeEstoqueInvalidaException(motivo: String) :
    InventoryDomainException(motivo)

class PosicaoEstoqueNaoEncontradaException(id: Long) :
    InventoryDomainException("Posição de estoque com id '$id' não encontrada")

class AlocacaoInsuficienteException(skuId: SkuId, solicitado: Quantidade, disponivel: Quantidade) :
    InventoryDomainException(
        "Não há estoque disponível suficiente para alocar SKU $skuId: " +
        "solicitado=$solicitado, disponível total=$disponivel"
    )
