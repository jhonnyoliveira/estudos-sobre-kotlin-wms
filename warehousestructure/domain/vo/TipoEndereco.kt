package br.com.wms.warehousestructure.domain.vo

/**
 * Tipo funcional de um endereço no armazém.
 *
 * Cada tipo carrega regras de negócio próprias que governam
 * quais operações são permitidas naquele endereço.
 *
 * Essa é uma decisão de design importante: as regras ficam no
 * tipo — não espalhadas em if/else pela aplicação.
 */
enum class TipoEndereco(
    val descricao: String,
    val aceitaEntradaDeEstoque: Boolean,
    val aceitaSaidaDeEstoque: Boolean,
    val aceitaTransferenciaInterna: Boolean,
    val visivelParaPicking: Boolean
) {
    /**
     * Área de chegada de mercadorias. Endereços temporários — os produtos
     * ficam aqui somente durante o processo de conferência de recebimento,
     * antes do putaway definitivo.
     */
    RECEBIMENTO(
        descricao = "Recebimento",
        aceitaEntradaDeEstoque = true,
        aceitaSaidaDeEstoque = false,
        aceitaTransferenciaInterna = false,
        visivelParaPicking = false
    ),

    /**
     * Armazenagem de longo prazo — pulmão ou bulk storage.
     * Produtos ficam aqui até serem reabastecidos para o picking.
     */
    PULMAO(
        descricao = "Pulmão",
        aceitaEntradaDeEstoque = true,
        aceitaSaidaDeEstoque = false,
        aceitaTransferenciaInterna = true,
        visivelParaPicking = false
    ),

    /**
     * Endereços de frente de picking — alta rotatividade.
     * É daqui que os operadores retiram os itens ao separar pedidos.
     */
    PICKING(
        descricao = "Picking",
        aceitaEntradaDeEstoque = true,
        aceitaSaidaDeEstoque = true,
        aceitaTransferenciaInterna = true,
        visivelParaPicking = true
    ),

    /**
     * Área de saída — onde os pedidos conferidos aguardam a coleta
     * pela transportadora. Endereços temporários, como o de recebimento.
     */
    EXPEDICAO(
        descricao = "Expedição",
        aceitaEntradaDeEstoque = false,
        aceitaSaidaDeEstoque = true,
        aceitaTransferenciaInterna = false,
        visivelParaPicking = false
    ),

    /**
     * Endereços de quarentena — produtos com problema físico, lote
     * bloqueado ou aguardando inspeção de qualidade.
     * Estoque aqui nunca entra no saldo disponível.
     */
    AVARIA(
        descricao = "Avaria / Quarentena",
        aceitaEntradaDeEstoque = true,
        aceitaSaidaDeEstoque = false,
        aceitaTransferenciaInterna = true,
        visivelParaPicking = false
    );

    fun permiteEntrada(): Boolean = aceitaEntradaDeEstoque
    fun permiteSaida(): Boolean = aceitaSaidaDeEstoque
    fun permiteTransferencia(): Boolean = aceitaTransferenciaInterna
}
