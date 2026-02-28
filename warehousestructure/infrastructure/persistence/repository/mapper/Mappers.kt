package br.com.wms.warehousestructure.infrastructure.persistence.mapper

import br.com.wms.warehousestructure.domain.model.Armazem
import br.com.wms.warehousestructure.domain.model.EnderecoArmazenagem
import br.com.wms.warehousestructure.domain.vo.*
import br.com.wms.warehousestructure.infrastructure.persistence.entity.*
import org.springframework.stereotype.Component

/**
 * Mappers entre o modelo de domínio e as entidades JPA.
 *
 * Esse é o ponto de tradução entre os dois mundos — domínio puro e persistência.
 * Mantendo essa lógica aqui, nenhum dos dois lados precisa conhecer o outro.
 *
 * ## Por que dois métodos de leitura?
 *
 * O agregado [Armazem] carrega os endereços em memória para garantir unicidade
 * de código — `adicionarEndereco()` depende de `_enderecos` populado para
 * chamar `exigirCodigoUnico()`. Sem isso, a invariante central do agregado
 * estaria silenciosamente quebrada.
 *
 * Mas carregar 5.000 endereços para uma listagem de armazéns ou uma busca
 * de dados cadastrais seria um desperdício enorme.
 *
 * A solução é tornar a distinção explícita:
 *
 * - [toDomain]: leitura leve — sem endereços. Uso: consultas, listagens.
 * - [toDomainComEnderecos]: leitura completa — endereços populados. Uso:
 *   operações de escrita que precisam das invariantes do agregado.
 */
@Component
class ArmazemMapper(private val enderecoMapper: EnderecoMapper) {

    /**
     * Reconstitui o [Armazem] **sem** os endereços.
     *
     * Adequado para: listagens, consultas de dados cadastrais, contextos
     * onde os endereços não serão acessados.
     *
     * ⚠️ NÃO use este método antes de operações que chamam
     * [Armazem.adicionarEndereco] ou [Armazem.desativarEndereco] — a
     * verificação de unicidade estará operando sobre uma lista vazia.
     * Use [toDomainComEnderecos] nesses casos.
     */
    fun toDomain(entity: ArmazemEntity): Armazem {
        return Armazem(
            id       = entity.id,
            codigo   = entity.codigo,
            nome     = entity.nome,
            cnpj     = entity.cnpj,
            cidade   = entity.cidade,
            uf       = entity.uf,
            ativo    = entity.ativo,
            criadoEm = entity.criadoEm
        )
    }

    /**
     * Reconstitui o [Armazem] **com** todos os endereços populados.
     *
     * Use antes de qualquer operação de escrita no agregado:
     * - [Armazem.adicionarEndereco] — exige endereços para verificar unicidade
     * - [Armazem.desativarEndereco] — exige endereços para localizar o alvo
     * - [Armazem.reativarEndereco] — idem
     *
     * Os endereços são passados como parâmetro (já carregados pelo adapter
     * via query própria) para evitar lazy loading acidental e manter o
     * controle de quando a query acontece.
     */
    fun toDomainComEnderecos(
        entity   : ArmazemEntity,
        enderecos: List<EnderecoArmazenagemEntity>
    ): Armazem {
        val armazem = toDomain(entity)
        enderecos.forEach { enderecoEntity ->
            // Usamos o método interno para popular a lista sem disparar
            // validações de negócio (os endereços já existem — não é uma adição nova)
            armazem.carregarEndereco(enderecoMapper.toDomain(enderecoEntity))
        }
        return armazem
    }

    fun toEntity(domain: Armazem): ArmazemEntity {
        return ArmazemEntity(
            id       = domain.id,
            codigo   = domain.codigo,
            nome     = domain.nome,
            cnpj     = domain.cnpj,
            cidade   = domain.cidade,
            uf       = domain.uf,
            ativo    = domain.ativo,
            criadoEm = domain.criadoEm
        )
    }
}

@Component
class EnderecoMapper {

    fun toDomain(entity: EnderecoArmazenagemEntity): EnderecoArmazenagem {
        val familiasPermitidas = entity.familiasPermitidas
            ?.split(",")
            ?.map { it.trim() }
            ?.filter { it.isNotEmpty() }
            ?.toSet()
            ?: emptySet()

        return EnderecoArmazenagem(
            id        = entity.id,
            armazemId = entity.armazem.id!!,
            codigo    = CodigoEndereco(entity.codigo),
            tipo      = TipoEndereco.valueOf(entity.tipo.name),
            capacidade = Capacidade(
                quantidade = entity.capacidadeQuantidade,
                unidade    = UnidadeCapacidade.valueOf(entity.capacidadeUnidade.name)
            ),
            restricao = RestricaoArmazenagem(
                pesoMaximoKg = entity.pesoMaximoKg,
                temperaturaControladaGraus = if (entity.temperaturaMinGraus != null && entity.temperaturaMaxGraus != null)
                    entity.temperaturaMinGraus..entity.temperaturaMaxGraus else null,
                familiasPermitidas = familiasPermitidas
            ),
            descricao  = entity.descricao,
            ativo      = entity.ativo,
            criadoEm   = entity.criadoEm
        )
    }

    fun toEntity(domain: EnderecoArmazenagem, armazemEntity: ArmazemEntity): EnderecoArmazenagemEntity {
        return EnderecoArmazenagemEntity(
            id                   = domain.id,
            armazem              = armazemEntity,
            codigo               = domain.codigo.valor,
            corredor             = domain.codigo.corredor,
            modulo               = domain.codigo.modulo,
            nivel                = domain.codigo.nivel,
            posicao              = domain.codigo.posicao,
            tipo                 = TipoEnderecoEntity.valueOf(domain.tipo.name),
            capacidadeQuantidade = domain.capacidade.quantidade,
            capacidadeUnidade    = UnidadeCapacidadeEntity.valueOf(domain.capacidade.unidade.name),
            descricao            = domain.descricao,
            ativo                = domain.ativo,
            pesoMaximoKg         = domain.restricao.pesoMaximoKg,
            temperaturaMinGraus  = domain.restricao.temperaturaControladaGraus?.first,
            temperaturaMaxGraus  = domain.restricao.temperaturaControladaGraus?.last,
            familiasPermitidas   = domain.restricao.familiasPermitidas
                .takeIf { it.isNotEmpty() }
                ?.joinToString(","),
            criadoEm             = domain.criadoEm
        )
    }
}