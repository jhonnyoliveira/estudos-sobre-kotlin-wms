package br.com.wms.warehousestructure.domain.vo

/**
 * Representa a capacidade máxima de um endereço de armazenagem.
 *
 * A unidade define como a capacidade é medida — um endereço do tipo
 * pulmão costuma ser medido em paletes; um endereço de picking, em caixas ou unidades.
 */
data class Capacidade(
    val quantidade: Int,
    val unidade: UnidadeCapacidade
) {
    init {
        require(quantidade > 0) { "Capacidade deve ser maior que zero" }
    }

    fun comporta(quantidadeOcupada: Int): Boolean = quantidadeOcupada <= quantidade

    override fun toString(): String = "$quantidade ${unidade.descricao}"

    companion object {
        fun emPaletes(quantidade: Int) = Capacidade(quantidade, UnidadeCapacidade.PALETE)
        fun emCaixas(quantidade: Int)  = Capacidade(quantidade, UnidadeCapacidade.CAIXA)
        fun emUnidades(quantidade: Int) = Capacidade(quantidade, UnidadeCapacidade.UNIDADE)
    }
}

enum class UnidadeCapacidade(val descricao: String) {
    PALETE("palete(s)"),
    CAIXA("caixa(s)"),
    UNIDADE("unidade(s)")
}
