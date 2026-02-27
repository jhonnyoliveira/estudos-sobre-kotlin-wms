package br.com.wms.receiving.domain.service

import br.com.wms.receiving.domain.model.SugestaoPutaway
import br.com.wms.receiving.domain.port.EnderecoDisponivel
import br.com.wms.receiving.domain.port.EnderecoDisponivelPort
import br.com.wms.receiving.domain.vo.*
import org.springframework.stereotype.Service

/**
 * Serviço de domínio — Estratégia de Putaway.
 *
 * Calcula a sugestão de endereço de destino para cada item conferido,
 * quando [ConfiguracaoRecebimento.putawayAutomatico] = true.
 *
 * Hierarquia de regras (ordem de prioridade):
 *
 * 1. REGRA_FAMILIA — se o endereço tem restrição de família e o SKU
 *    pertence a essa família, é o endereço ideal.
 *
 * 2. REGRA_HISTORICO — se o SKU já foi armazenado em algum endereço
 *    recentemente, prefere o mesmo endereço (localização consistente
 *    reduz erros de picking).
 *
 * 3. ENDERECO_LIVRE — qualquer endereço do tipo PULMAO com capacidade
 *    disponível, sem restrições incompatíveis.
 *
 * Se nenhuma regra encontra endereço, retorna null — o operador define
 * manualmente.
 *
 * Nota: este serviço não valida a capacidade real (ocupação) do endereço
 * — isso é responsabilidade do Inventory. Aqui apenas sugerimos; o
 * operador ou o sistema confirma no momento do putaway.
 */
@Service
class PutawayStrategyService(
    private val enderecoPort: EnderecoDisponivelPort
) {

    /**
     * Calcula sugestões de putaway para um lote de itens conferidos.
     *
     * @param armazemId armazém onde buscar endereços
     * @param itens lista de (skuId, familiaDoSku, historicoPorSku)
     * @return mapa de skuId → SugestaoPutaway (null se não encontrou)
     */
    fun sugerirEnderecos(
        armazemId : ArmazemId,
        itens     : List<ItemParaSugestao>
    ): Map<Long, SugestaoPutaway?> {

        val enderecosPulmao = enderecoPort.listarEnderecosPorTipo(armazemId, "PULMAO")

        return itens.associate { item ->
            item.itemId to calcularSugestao(item, enderecosPulmao)
        }
    }

    private fun calcularSugestao(
        item     : ItemParaSugestao,
        enderecos: List<EnderecoDisponivel>
    ): SugestaoPutaway? {

        // 1. Endereço restrito à família do SKU
        if (item.familia != null) {
            val porFamilia = enderecos.firstOrNull { endereco ->
                endereco.familiasPermitidas.isNotEmpty() &&
                endereco.familiasPermitidas.any {
                    it.equals(item.familia, ignoreCase = true)
                }
            }
            if (porFamilia != null) return SugestaoPutaway(
                enderecoId     = porFamilia.enderecoId,
                codigoEndereco = porFamilia.codigoEndereco,
                origem         = OrigemSugestaoPutaway.REGRA_FAMILIA,
                justificativa  = "Endereço restrito à família '${item.familia}'"
            )
        }

        // 2. Histórico de armazenagem do SKU
        if (item.enderecoHistoricoId != null) {
            val historico = enderecos.firstOrNull {
                it.enderecoId == item.enderecoHistoricoId
            }
            if (historico != null) return SugestaoPutaway(
                enderecoId     = historico.enderecoId,
                codigoEndereco = historico.codigoEndereco,
                origem         = OrigemSugestaoPutaway.REGRA_HISTORICO,
                justificativa  = "SKU foi armazenado anteriormente neste endereço"
            )
        }

        // 3. Primeiro endereço livre sem restrições incompatíveis
        val livre = enderecos.firstOrNull { endereco ->
            endereco.familiasPermitidas.isEmpty() &&
            (!item.requerTemperaturaControlada || endereco.temperaturaControlada)
        }

        return livre?.let {
            SugestaoPutaway(
                enderecoId     = it.enderecoId,
                codigoEndereco = it.codigoEndereco,
                origem         = OrigemSugestaoPutaway.ENDERECO_LIVRE,
                justificativa  = "Primeiro endereço livre disponível"
            )
        }
    }
}

data class ItemParaSugestao(
    val itemId                    : Long,
    val skuId                     : SkuId,
    val familia                   : String?,
    val enderecoHistoricoId       : EnderecoId?,
    val requerTemperaturaControlada: Boolean = false
)
