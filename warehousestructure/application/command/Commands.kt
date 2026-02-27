package br.com.wms.warehousestructure.application.command

import br.com.wms.warehousestructure.domain.vo.TipoEndereco
import br.com.wms.warehousestructure.domain.vo.UnidadeCapacidade

/**
 * Commands são objetos imutáveis que carregam a intenção de alterar o estado do sistema.
 *
 * Chegam da camada web (DTOs de request) já validados sintaticamente (Bean Validation).
 * A validação de negócio acontece no domínio.
 */

data class CriarArmazemCommand(
    val codigo: String,
    val nome: String,
    val cnpj: String,
    val cidade: String,
    val uf: String
)

data class AdicionarEnderecoCommand(
    val armazemId: Long,
    val corredor: String,
    val modulo: Int,
    val nivel: Int,
    val posicao: Int,
    val tipo: TipoEndereco,
    val capacidadeQuantidade: Int,
    val capacidadeUnidade: UnidadeCapacidade,
    val descricao: String? = null,
    val pesoMaximoKg: Double? = null,
    val temperaturaMinGraus: Int? = null,
    val temperaturaMaxGraus: Int? = null,
    val familiasPermitidas: Set<String> = emptySet()
)

/**
 * Criação em lote — usado quando o cliente importa o layout do armazém
 * de uma planilha ou configura um novo armazém de uma só vez.
 */
data class AdicionarEnderecoEmLoteCommand(
    val armazemId: Long,
    val enderecos: List<AdicionarEnderecoCommand>
)

data class DesativarEnderecoCommand(
    val armazemId: Long,
    val codigoEndereco: String
)

data class ReativarEnderecoCommand(
    val armazemId: Long,
    val codigoEndereco: String
)
