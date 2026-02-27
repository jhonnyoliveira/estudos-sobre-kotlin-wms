package br.com.wms.warehousestructure.domain.vo

/**
 * Restrições físicas ou operacionais de um endereço.
 *
 * Um endereço pode ter zero ou mais restrições. Elas são consultadas
 * pelo contexto de Inventory durante o putaway para garantir compatibilidade
 * entre o produto e o endereço sugerido.
 *
 * Exemplos:
 * - Um endereço refrigerado só aceita produtos termossensíveis
 * - Um endereço de alto giro só aceita a família BEBIDAS
 * - Um endereço com limite de peso não aceita paletes acima do limite
 */
data class RestricaoArmazenagem(
    val pesoMaximoKg: Double? = null,
    val temperaturaControladaGraus: IntRange? = null,
    val familiasPermitidas: Set<String> = emptySet()
) {
    fun temRestricaoDePeso(): Boolean = pesoMaximoKg != null
    fun temControleDeTemperatura(): Boolean = temperaturaControladaGraus != null
    fun temRestricaoDeFamilia(): Boolean = familiasPermitidas.isNotEmpty()
    fun semRestricoes(): Boolean = !temRestricaoDePeso() && !temControleDeTemperatura() && !temRestricaoDeFamilia()

    companion object {
        val NENHUMA = RestricaoArmazenagem()

        fun refrigerado(minGraus: Int, maxGraus: Int) = RestricaoArmazenagem(
            temperaturaControladaGraus = minGraus..maxGraus
        )

        fun pesoMaximo(kg: Double) = RestricaoArmazenagem(pesoMaximoKg = kg)

        fun apenasParaFamilias(vararg familias: String) = RestricaoArmazenagem(
            familiasPermitidas = familias.toSet()
        )
    }
}
