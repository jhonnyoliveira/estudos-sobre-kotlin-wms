package br.com.wms.picking.domain.vo

// =============================================================================
// Identificadores tipados — referências cross-context sem importar o modelo alheio
// =============================================================================

@JvmInline value class ArmazemId(val valor: Long)
@JvmInline value class EnderecoId(val valor: Long)
@JvmInline value class SkuId(val valor: Long)
@JvmInline value class OperadorId(val valor: Long)
@JvmInline value class PosicaoEstoqueId(val valor: Long)

/** Referência externa ao pedido de venda (contexto Order Management ou ERP). */
@JvmInline value class PedidoRef(val valor: String)

// =============================================================================
// Localização no armazém — usada para ordenação do roteiro
// =============================================================================

/**
 * Localização física de um endereço no armazém.
 *
 * Carregada do contexto Warehouse Structure via anti-corruption layer.
 * O Picking precisa apenas dos dados de posição para calcular o roteiro —
 * não precisa do modelo completo de EnderecoArmazenagem.
 *
 * A ordenação padrão (Comparable) implementa a estratégia S-shape:
 * corredores ímpares de baixo para cima, pares de cima para baixo,
 * minimizando o deslocamento total do operador.
 */
data class LocalizacaoEndereco(
    val enderecoId : EnderecoId,
    val codigo     : String,
    val corredor   : String,
    val modulo     : Int,
    val nivel      : Int,
    val posicao    : Int
) : Comparable<LocalizacaoEndereco> {

    /**
     * Índice numérico do corredor para ordenação (A=1, B=2, AA=27...).
     * Suporta corredores com mais de uma letra.
     */
    val indiceCorredor: Int get() = corredor.fold(0) { acc, c -> acc * 26 + (c - 'A' + 1) }

    /**
     * Ordenação S-shape: corredores ímpares ascendente, pares descendente.
     * Isso simula o percurso natural de um operador com carrinho no armazém.
     */
    override fun compareTo(other: LocalizacaoEndereco): Int {
        val corredorCmp = indiceCorredor.compareTo(other.indiceCorredor)
        if (corredorCmp != 0) return corredorCmp

        // Dentro do mesmo corredor: ímpares sobem (1→99), pares descem (99→1)
        val ascendente = indiceCorredor % 2 != 0
        val moduloCmp = if (ascendente)
            modulo.compareTo(other.modulo)
        else
            other.modulo.compareTo(modulo)
        if (moduloCmp != 0) return moduloCmp

        val nivelCmp = if (ascendente)
            nivel.compareTo(other.nivel)
        else
            other.nivel.compareTo(nivel)
        if (nivelCmp != 0) return nivelCmp

        return posicao.compareTo(other.posicao)
    }

    override fun toString() = codigo
}

// =============================================================================
// Status dos agregados
// =============================================================================

/**
 * Ciclo de vida de uma Onda de Separação.
 *
 * RASCUNHO → CONFIRMADA → EM_ANDAMENTO → CONCLUIDA
 *                       ↘ CANCELADA
 *
 * Uma onda só pode ser editada em RASCUNHO.
 * Uma onda CONFIRMADA está com estoque reservado no Inventory.
 */
enum class StatusOnda(val descricao: String) {
    RASCUNHO     ("Rascunho — aguardando confirmação"),
    CONFIRMADA   ("Confirmada — estoque reservado, aguardando início"),
    EM_ANDAMENTO ("Em andamento — operador em percurso"),
    CONCLUIDA    ("Concluída — todos os itens coletados"),
    CANCELADA    ("Cancelada")
}

/**
 * Ciclo de vida de uma Tarefa de Picking (por endereço).
 *
 * PENDENTE → EM_COLETA → COLETADA
 *                      ↘ DIVERGENTE (quantidade diferente do esperado)
 *                      ↘ NAO_ENCONTRADO (produto ausente no endereço)
 */
enum class StatusTarefa(val descricao: String) {
    PENDENTE       ("Pendente — aguardando operador"),
    EM_COLETA      ("Em coleta — operador neste endereço"),
    COLETADA       ("Coletada — quantidade confirmada"),
    DIVERGENTE     ("Divergente — quantidade diferente do esperado"),
    NAO_ENCONTRADO ("Não encontrado — produto ausente no endereço")
}

/**
 * Modo de geração da onda.
 * Determina se a onda agrupa vários pedidos (wave) ou serve um único pedido.
 */
enum class ModoOnda(val descricao: String) {
    PEDIDO_UNICO ("Pedido único — um operador, um pedido"),
    WAVE         ("Wave — múltiplos pedidos agrupados por roteiro")
}

/** Motivo de divergência registrado pelo operador no coletor. */
enum class MotivoDivergencia(val descricao: String) {
    QUANTIDADE_INSUFICIENTE ("Quantidade física menor que o sistema indica"),
    PRODUTO_NAO_LOCALIZADO  ("Produto não encontrado no endereço"),
    LOTE_DIVERGENTE         ("Lote físico diferente do indicado pelo sistema"),
    PRODUTO_AVARIADO        ("Produto encontrado com avaria"),
    OUTRO                   ("Outro motivo")
}
