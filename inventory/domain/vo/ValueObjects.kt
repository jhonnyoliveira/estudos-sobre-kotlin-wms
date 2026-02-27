package br.com.wms.inventory.domain.vo

import java.time.LocalDate

// =============================================================================
// Identificadores tipados — evitam confusão entre IDs de contextos diferentes
// =============================================================================

/**
 * Referência ao EnderecoArmazenagem do contexto Warehouse Structure.
 * Inventory não importa o modelo do outro contexto — apenas carrega o ID.
 */
@JvmInline
value class EnderecoId(val valor: Long) {
    override fun toString() = valor.toString()
}

/**
 * Referência ao SKU do catálogo de produtos (contexto futuro: Product Catalog).
 * No MVP pode ser um código simples até o contexto de produtos ser modelado.
 */
@JvmInline
value class SkuId(val valor: Long) {
    override fun toString() = valor.toString()
}

@JvmInline
value class ArmazemId(val valor: Long) {
    override fun toString() = valor.toString()
}

// =============================================================================
// Lote — Value Object central de rastreabilidade
// =============================================================================

/**
 * Lote de produto com número e validade opcional.
 *
 * É um Value Object — não tem identidade própria. Dois lotes com o mesmo
 * número e validade são o mesmo lote. A validade pode ser nula para
 * produtos que não têm controle de validade.
 *
 * A lógica de FEFO depende deste VO: quando a validade está presente,
 * o StockAllocationService usa ela para ordenar as alocações.
 */
data class Lote(
    val numero: String,
    val validade: LocalDate? = null
) {
    init {
        require(numero.isNotBlank()) { "Número do lote não pode ser vazio" }
    }

    fun estaVencido(): Boolean =
        validade != null && validade.isBefore(LocalDate.now())

    fun venceEm(dias: Int): Boolean =
        validade != null && validade.isBefore(LocalDate.now().plusDays(dias.toLong()))

    fun diasAteVencimento(): Long? =
        validade?.let { java.time.temporal.ChronoUnit.DAYS.between(LocalDate.now(), it) }

    fun semValidade(): Boolean = validade == null

    override fun toString(): String =
        if (validade != null) "$numero (val: $validade)" else numero

    companion object {
        val SEM_CONTROLE = Lote(numero = "S/L")
    }
}

// =============================================================================
// Quantidade — garante que estoque nunca fica negativo no nível do VO
// =============================================================================

/**
 * Quantidade com proteção contra valores negativos.
 * Operações aritméticas retornam novas instâncias — imutabilidade garantida.
 */
@JvmInline
value class Quantidade(val valor: Int) {
    init {
        require(valor >= 0) { "Quantidade não pode ser negativa: $valor" }
    }

    operator fun plus(outra: Quantidade) = Quantidade(valor + outra.valor)
    operator fun minus(outra: Quantidade): Quantidade {
        require(valor >= outra.valor) {
            "Operação resultaria em quantidade negativa: $valor - ${outra.valor}"
        }
        return Quantidade(valor - outra.valor)
    }

    operator fun compareTo(outra: Quantidade) = valor.compareTo(outra.valor)
    fun eZero(): Boolean = valor == 0
    fun maiorQue(outra: Quantidade): Boolean = valor > outra.valor
    fun menorQue(outra: Quantidade): Boolean = valor < outra.valor

    override fun toString() = valor.toString()

    companion object {
        val ZERO = Quantidade(0)
    }
}

// =============================================================================
// Status de estoque
// =============================================================================

/**
 * Status operacional de uma posição de estoque.
 *
 * A transição entre status segue regras de negócio:
 * - DISPONIVEL → RESERVADO (quando um pedido aloca o estoque)
 * - RESERVADO → CONSUMIDO (quando a separação é confirmada)
 * - RESERVADO → DISPONIVEL (quando o pedido é cancelado)
 * - DISPONIVEL → BLOQUEADO (quando há ocorrência de qualidade)
 * - BLOQUEADO → DISPONIVEL (quando a ocorrência é resolvida)
 * - BLOQUEADO → AVARIADO (quando o produto é descartado)
 * - qualquer → AVARIADO (registro de avaria direta)
 */
enum class StatusEstoque(val descricao: String, val computaDisponivel: Boolean) {
    DISPONIVEL("Disponível",  true),
    RESERVADO ("Reservado",   false),  // alocado para um pedido, aguardando picking
    BLOQUEADO ("Bloqueado",   false),  // suspenso por qualidade ou auditoria
    AVARIADO  ("Avariado",    false),  // danificado, aguarda descarte ou devolução
    CONSUMIDO ("Consumido",   false);  // saiu definitivamente — status final

    fun podeReservar(): Boolean = this == DISPONIVEL
    fun podeCancelarReserva(): Boolean = this == RESERVADO
    fun podeConsumirse(): Boolean = this == RESERVADO
    fun podeBloquearse(): Boolean = this == DISPONIVEL
    fun podeDesbloquear(): Boolean = this == BLOQUEADO
}

// =============================================================================
// Estratégia de alocação
// =============================================================================

/**
 * Estratégia de saída configurável por produto ou armazém.
 *
 * FEFO: produtos com validade mais próxima saem primeiro — ideal para alimentos,
 *       cosméticos, medicamentos.
 * FIFO: o que entrou primeiro sai primeiro — adequado para produtos sem validade
 *       ou com validade longa irrelevante.
 */
enum class EstrategiaAlocacao(val descricao: String) {
    FEFO("First Expired, First Out — menor validade primeiro"),
    FIFO("First In, First Out — entrada mais antiga primeiro")
}
