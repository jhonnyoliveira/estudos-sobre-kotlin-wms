package br.com.wms.inventory.domain.port

import br.com.wms.inventory.domain.model.PosicaoEstoque
import br.com.wms.inventory.domain.vo.*

/**
 * Porta de saída — persistência de posições de estoque.
 *
 * As queries refletem os padrões de acesso reais da operação:
 * - Por SKU: consulta de saldo total de um produto
 * - Por endereço: o que está em um endereço específico
 * - Por lote: rastreabilidade e recall
 * - Vencimento próximo: alertas proativos para o gestor
 * - Para alocação (FEFO/FIFO): retorna já ordenado pela estratégia
 */
interface PosicaoEstoqueRepository {

    fun salvar(posicao: PosicaoEstoque): PosicaoEstoque
    fun salvarTodas(posicoes: List<PosicaoEstoque>): List<PosicaoEstoque>
    fun buscarPorId(id: Long): PosicaoEstoque?

    /** Busca a posição exata: SKU + endereço + lote. Chave natural do agregado. */
    fun buscarPorChave(skuId: SkuId, enderecoId: EnderecoId, lote: Lote): PosicaoEstoque?

    /** Todas as posições de um SKU no armazém — para calcular saldo total. */
    fun listarPorSku(armazemId: ArmazemId, skuId: SkuId): List<PosicaoEstoque>

    /** O que está em um endereço — para exibir ocupação e conferência. */
    fun listarPorEndereco(enderecoId: EnderecoId): List<PosicaoEstoque>

    /** Rastreabilidade completa de um lote — de onde veio, onde está. */
    fun listarPorLote(armazemId: ArmazemId, numeroLote: String): List<PosicaoEstoque>

    /**
     * Posições disponíveis para alocação, já ordenadas pela estratégia.
     *
     * FEFO → ORDER BY lote.validade ASC NULLS LAST, entrada_em ASC
     * FIFO → ORDER BY entrada_em ASC
     *
     * Retorna apenas posições com status DISPONIVEL e quantidade_disponivel > 0.
     */
    fun listarDisponiveisParaAlocacao(
        armazemId: ArmazemId,
        skuId: SkuId,
        estrategia: EstrategiaAlocacao
    ): List<PosicaoEstoque>

    /** Posições com validade nos próximos [dias] dias — para alertas. */
    fun listarComVencimentoProximo(armazemId: ArmazemId, dias: Int): List<PosicaoEstoque>

    /** Saldo disponível consolidado de um SKU no armazém. */
    fun calcularSaldoDisponivel(armazemId: ArmazemId, skuId: SkuId): Int
}

interface EventPublisher {
    fun publicar(evento: Any)
    fun publicarTodos(eventos: List<Any>) = eventos.forEach { publicar(it) }
}
