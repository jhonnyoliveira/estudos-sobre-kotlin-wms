package br.com.wms.warehousestructure.domain.vo

/**
 * Representa o código único de um endereço físico no armazém.
 *
 * Formato: {CORREDOR}-{MODULO}-{NIVEL}-{POSICAO}
 * Exemplo: A-01-02-03 → Corredor A, Módulo 01, Nível 02, Posição 03
 *
 * Regras:
 * - Corredor: letra(s) maiúscula(s)
 * - Módulo, Nível e Posição: número com dois dígitos (01 a 99)
 */
@JvmInline
value class CodigoEndereco(val valor: String) {

    init {
        require(valor.matches(FORMATO)) {
            "Código de endereço inválido: '$valor'. Formato esperado: {CORREDOR}-{MM}-{NN}-{PP} (ex: A-01-02-03)"
        }
    }

    val corredor: String get() = valor.split("-")[0]
    val modulo: Int     get() = valor.split("-")[1].toInt()
    val nivel: Int      get() = valor.split("-")[2].toInt()
    val posicao: Int    get() = valor.split("-")[3].toInt()

    override fun toString(): String = valor

    companion object {
        private val FORMATO = Regex("^[A-Z]+-\\d{2}-\\d{2}-\\d{2}$")

        fun de(corredor: String, modulo: Int, nivel: Int, posicao: Int): CodigoEndereco {
            return CodigoEndereco(
                "${corredor.uppercase()}-${modulo.toString().padStart(2, '0')}" +
                "-${nivel.toString().padStart(2, '0')}" +
                "-${posicao.toString().padStart(2, '0')}"
            )
        }
    }
}
