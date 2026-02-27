package br.com.wms.receiving.domain.vo

// =============================================================================
// Identificadores tipados
// =============================================================================

@JvmInline value class ArmazemId(val valor: Long)
@JvmInline value class SkuId(val valor: Long)
@JvmInline value class EnderecoId(val valor: Long)
@JvmInline value class FornecedorId(val valor: Long)

// =============================================================================
// Modalidade de recebimento
// =============================================================================

/**
 * Define a origem do documento que embasou a criação da OrdemRecebimento.
 *
 * PEDIDO_COMPRA: o comprador já registrou um PO no sistema — o recebimento
 *   confere contra os itens esperados. Divergências são detectadas
 *   automaticamente pela comparação esperado x recebido.
 *
 * NFE: a nota fiscal chegou antes ou junto com a mercadoria. O operador
 *   informa a chave de acesso da NF-e e o sistema importa os itens
 *   da nota como base de conferência.
 *
 * CEGO: sem documento prévio — operador registra o que chegou fisicamente.
 *   Mais sujeito a erros; usado em devoluções ou entregas sem aviso prévio.
 */
enum class ModalidadeRecebimento(val descricao: String) {
    PEDIDO_COMPRA ("Contra Pedido de Compra"),
    NFE           ("Contra NF-e"),
    CEGO          ("Recebimento Cego")
}

// =============================================================================
// Configuração de comportamento do armazém
// =============================================================================

/**
 * Configuração que governa o comportamento do recebimento neste armazém.
 *
 * Cada armazém pode ter uma política diferente — uma distribuidora de
 * alimentos pode exigir bloqueio em divergência; uma de peças industriais
 * pode preferir registrar e seguir em frente.
 *
 * [divergenciaBloqueiaRecebimento]: se true, qualquer divergência na
 *   conferência coloca a OrdemRecebimento em PENDENTE_APROVACAO até que
 *   um supervisor aprove ou rejeite. Se false, a divergência é registrada
 *   mas a entrada segue normalmente.
 *
 * [putawayAutomatico]: se true, o sistema sugere o endereço de destino
 *   para cada item conferido com base nas regras de endereçamento.
 *   Se false, o operador define manualmente o endereço no putaway.
 */
data class ConfiguracaoRecebimento(
    val armazemId                    : ArmazemId,
    val divergenciaBloqueiaRecebimento: Boolean = false,
    val putawayAutomatico            : Boolean  = true,
    val diasToleranciaVencimento     : Int       = 30,   // rejeita lotes que vencem em menos de X dias
    val exigeConferenciaDupla        : Boolean  = false  // dois operadores conferem independentemente
)

// =============================================================================
// Status do ciclo de vida
// =============================================================================

/**
 * Ciclo de vida da OrdemRecebimento.
 *
 * AGUARDANDO_CHEGADA → EM_CONFERENCIA → CONFERIDO → PUTAWAY_PENDENTE
 *                                     ↘ PENDENTE_APROVACAO (se divergência bloqueante)
 *                                                        ↓ (supervisor aprova)
 *                                                   PUTAWAY_PENDENTE → CONCLUIDO
 *                                                        ↓ (supervisor rejeita)
 *                                                      REJEITADO
 * Qualquer estado → CANCELADO
 */
enum class StatusOrdemRecebimento(val descricao: String) {
    AGUARDANDO_CHEGADA  ("Aguardando chegada da mercadoria"),
    EM_CONFERENCIA      ("Em conferência — operador registrando itens"),
    PENDENTE_APROVACAO  ("Pendente de aprovação — divergência detectada"),
    CONFERIDO           ("Conferido — aguardando putaway"),
    PUTAWAY_PENDENTE    ("Putaway em andamento"),
    CONCLUIDO           ("Concluído — estoque disponível"),
    REJEITADO           ("Rejeitado pelo supervisor"),
    CANCELADO           ("Cancelado")
}

/**
 * Status de cada item dentro da ordem.
 */
enum class StatusItemRecebimento(val descricao: String) {
    PENDENTE    ("Aguardando conferência"),
    CONFERIDO   ("Conferido — quantidade registrada"),
    DIVERGENTE  ("Divergente — quantidade diferente do esperado"),
    REJEITADO   ("Rejeitado — item não aceito (avaria, validade, etc.)")
}

/**
 * Resultado de um putaway — para onde o item foi direcionado.
 */
enum class OrigemSugestaoPutaway(val descricao: String) {
    REGRA_FAMILIA    ("Regra por família de produto"),
    REGRA_HISTORICO  ("Histórico de armazenagem do SKU"),
    ENDERECO_LIVRE   ("Endereço livre disponível"),
    MANUAL           ("Definido manualmente pelo operador")
}
