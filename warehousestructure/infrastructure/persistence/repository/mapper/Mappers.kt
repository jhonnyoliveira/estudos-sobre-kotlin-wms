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
 */
@Component
class ArmazemMapper(private val enderecoMapper: EnderecoMapper) {

    fun toDomain(entity: ArmazemEntity): Armazem {
        val armazem = Armazem(
            id      = entity.id,
            codigo  = entity.codigo,
            nome    = entity.nome,
            cnpj    = entity.cnpj,
            cidade  = entity.cidade,
            uf      = entity.uf,
            ativo   = entity.ativo,
            criadoEm = entity.criadoEm
        )
        // Não carregamos os endereços aqui para evitar N+1 — use queries dedicadas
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
