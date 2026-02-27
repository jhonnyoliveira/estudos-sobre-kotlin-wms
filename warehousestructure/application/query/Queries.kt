package br.com.wms.warehousestructure.application.query

import br.com.wms.warehousestructure.domain.vo.TipoEndereco
import br.com.wms.warehousestructure.domain.vo.UnidadeCapacidade
import java.time.Instant

/**
 * Queries são representações de leitura — sem efeito colateral no domínio.
 *
 * Seguem o padrão de projeções leves: retornam apenas os dados
 * que o consumidor precisa, sem expor o agregado completo.
 * Isso facilita evolução independente da API vs. do domínio.
 */

data class ArmazemQuery(
    val id: Long,
    val codigo: String,
    val nome: String,
    val cnpj: String,
    val cidade: String,
    val uf: String,
    val ativo: Boolean,
    val criadoEm: Instant,
    val totalEnderecos: Int,
    val enderecosPorTipo: Map<String, Int>
)

data class EnderecoQuery(
    val id: Long,
    val armazemId: Long,
    val codigo: String,
    val tipo: TipoEndereco,
    val tipDescricao: String,
    val capacidadeQuantidade: Int,
    val capacidadeUnidade: UnidadeCapacidade,
    val descricao: String?,
    val ativo: Boolean,
    val temRestricoes: Boolean,
    val visivelParaPicking: Boolean,
    val criadoEm: Instant
)

data class EnderecoDetalheQuery(
    val id: Long,
    val armazemId: Long,
    val codigo: String,
    val corredor: String,
    val modulo: Int,
    val nivel: Int,
    val posicao: Int,
    val tipo: TipoEndereco,
    val tipoDescricao: String,
    val capacidadeQuantidade: Int,
    val capacidadeUnidade: UnidadeCapacidade,
    val descricao: String?,
    val ativo: Boolean,
    val restricoes: RestricaoQuery,
    val visivelParaPicking: Boolean,
    val permiteEntrada: Boolean,
    val permiteSaida: Boolean,
    val permiteTransferencia: Boolean,
    val criadoEm: Instant
)

data class RestricaoQuery(
    val pesoMaximoKg: Double?,
    val temperaturaMinGraus: Int?,
    val temperaturaMaxGraus: Int?,
    val familiasPermitidas: Set<String>
)
