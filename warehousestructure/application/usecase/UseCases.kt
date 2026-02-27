package br.com.wms.warehousestructure.application.usecase

import br.com.wms.warehousestructure.application.command.*
import br.com.wms.warehousestructure.application.query.*
import br.com.wms.warehousestructure.domain.exception.ArmazemNaoEncontradoException
import br.com.wms.warehousestructure.domain.exception.EnderecoNaoEncontradoException
import br.com.wms.warehousestructure.domain.model.Armazem
import br.com.wms.warehousestructure.domain.model.EnderecoArmazenagem
import br.com.wms.warehousestructure.domain.port.ArmazemRepository
import br.com.wms.warehousestructure.domain.port.EnderecoRepository
import br.com.wms.warehousestructure.domain.port.EventPublisher
import br.com.wms.warehousestructure.domain.vo.*
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional

// =============================================================================
// USE CASE: Criar Armazém
// =============================================================================

@Service
class CriarArmazemUseCase(
    private val armazemRepository: ArmazemRepository,
    private val eventPublisher: EventPublisher
) {
    @Transactional
    fun executar(command: CriarArmazemCommand): ArmazemQuery {
        val armazem = Armazem(
            codigo  = command.codigo,
            nome    = command.nome,
            cnpj    = command.cnpj,
            cidade  = command.cidade,
            uf      = command.uf
        )

        val salvo = armazemRepository.salvar(armazem)
        eventPublisher.publicarTodos(armazem.eventos)
        armazem.limparEventos()

        return salvo.toQuery()
    }
}

// =============================================================================
// USE CASE: Adicionar Endereço
// =============================================================================

@Service
class AdicionarEnderecoUseCase(
    private val armazemRepository: ArmazemRepository,
    private val enderecoRepository: EnderecoRepository,
    private val eventPublisher: EventPublisher
) {
    @Transactional
    fun executar(command: AdicionarEnderecoCommand): EnderecoDetalheQuery {
        val armazem = armazemRepository.buscarPorId(command.armazemId)
            ?: throw ArmazemNaoEncontradoException(command.armazemId)

        val codigo = CodigoEndereco.de(
            corredor = command.corredor,
            modulo   = command.modulo,
            nivel    = command.nivel,
            posicao  = command.posicao
        )

        val endereco = EnderecoArmazenagem(
            armazemId  = armazem.id!!,
            codigo     = codigo,
            tipo       = command.tipo,
            capacidade = Capacidade(command.capacidadeQuantidade, command.capacidadeUnidade),
            restricao  = command.toRestricao(),
            descricao  = command.descricao
        )

        // O agregado valida unicidade antes de aceitar o endereço
        armazem.adicionarEndereco(endereco)

        val salvo = enderecoRepository.salvar(endereco)
        eventPublisher.publicarTodos(armazem.eventos)
        armazem.limparEventos()

        return salvo.toDetalheQuery()
    }
}

// =============================================================================
// USE CASE: Adicionar Endereços em Lote
// =============================================================================

@Service
class AdicionarEnderecoEmLoteUseCase(
    private val armazemRepository: ArmazemRepository,
    private val enderecoRepository: EnderecoRepository,
    private val eventPublisher: EventPublisher
) {
    @Transactional
    fun executar(command: AdicionarEnderecoEmLoteCommand): List<EnderecoQuery> {
        val armazem = armazemRepository.buscarPorId(command.armazemId)
            ?: throw ArmazemNaoEncontradoException(command.armazemId)

        val enderecos = command.enderecos.map { cmd ->
            val codigo = CodigoEndereco.de(cmd.corredor, cmd.modulo, cmd.nivel, cmd.posicao)
            EnderecoArmazenagem(
                armazemId  = armazem.id!!,
                codigo     = codigo,
                tipo       = cmd.tipo,
                capacidade = Capacidade(cmd.capacidadeQuantidade, cmd.capacidadeUnidade),
                restricao  = cmd.toRestricao(),
                descricao  = cmd.descricao
            ).also { armazem.adicionarEndereco(it) } // validação no agregado
        }

        val salvos = enderecoRepository.salvarTodos(enderecos)
        eventPublisher.publicarTodos(armazem.eventos)
        armazem.limparEventos()

        return salvos.map { it.toQuery() }
    }
}

// =============================================================================
// USE CASE: Desativar / Reativar Endereço
// =============================================================================

@Service
class DesativarEnderecoUseCase(
    private val armazemRepository: ArmazemRepository,
    private val eventPublisher: EventPublisher
) {
    @Transactional
    fun executar(command: DesativarEnderecoCommand) {
        val armazem = armazemRepository.buscarPorId(command.armazemId)
            ?: throw ArmazemNaoEncontradoException(command.armazemId)

        armazem.desativarEndereco(CodigoEndereco(command.codigoEndereco))
        armazemRepository.salvar(armazem)
        eventPublisher.publicarTodos(armazem.eventos)
        armazem.limparEventos()
    }
}

@Service
class ReativarEnderecoUseCase(
    private val armazemRepository: ArmazemRepository
) {
    @Transactional
    fun executar(command: ReativarEnderecoCommand) {
        val armazem = armazemRepository.buscarPorId(command.armazemId)
            ?: throw ArmazemNaoEncontradoException(command.armazemId)

        armazem.reativarEndereco(CodigoEndereco(command.codigoEndereco))
        armazemRepository.salvar(armazem)
    }
}

// =============================================================================
// USE CASE: Consultas
// =============================================================================

@Service
class ConsultarArmazemUseCase(
    private val armazemRepository: ArmazemRepository
) {
    @Transactional(readOnly = true)
    fun buscarPorId(id: Long): ArmazemQuery =
        armazemRepository.buscarPorId(id)?.toQuery()
            ?: throw ArmazemNaoEncontradoException(id)

    @Transactional(readOnly = true)
    fun listarTodos(): List<ArmazemQuery> =
        armazemRepository.listarTodos().map { it.toQuery() }
}

@Service
class ConsultarEnderecoUseCase(
    private val enderecoRepository: EnderecoRepository
) {
    @Transactional(readOnly = true)
    fun listarPorArmazem(armazemId: Long): List<EnderecoQuery> =
        enderecoRepository.listarPorArmazem(armazemId).map { it.toQuery() }

    @Transactional(readOnly = true)
    fun listarPorTipo(armazemId: Long, tipo: TipoEndereco): List<EnderecoQuery> =
        enderecoRepository.listarPorArmazemETipo(armazemId, tipo).map { it.toQuery() }

    @Transactional(readOnly = true)
    fun listarEnderecosDePicking(armazemId: Long): List<EnderecoQuery> =
        enderecoRepository.listarAtivosParaPicking(armazemId).map { it.toQuery() }

    @Transactional(readOnly = true)
    fun buscarPorCodigo(armazemId: Long, codigo: String): EnderecoDetalheQuery {
        val codigoVO = CodigoEndereco(codigo)
        return enderecoRepository.buscarPorCodigo(armazemId, codigoVO)?.toDetalheQuery()
            ?: throw EnderecoNaoEncontradoException(codigoVO)
    }
}

// =============================================================================
// Funções de mapeamento (domain → query)
// Ficam aqui por serem de responsabilidade da camada de aplicação,
// não do domínio nem da infraestrutura.
// =============================================================================

private fun Armazem.toQuery() = ArmazemQuery(
    id       = id!!,
    codigo   = codigo,
    nome     = nome,
    cnpj     = cnpj,
    cidade   = cidade,
    uf       = uf,
    ativo    = ativo,
    criadoEm = criadoEm,
    totalEnderecos  = enderecos.size,
    enderecosPorTipo = enderecos.groupingBy { it.tipo.name }.eachCount()
)

private fun EnderecoArmazenagem.toQuery() = EnderecoQuery(
    id                  = id!!,
    armazemId           = armazemId,
    codigo              = codigo.valor,
    tipo                = tipo,
    tipDescricao        = tipo.descricao,
    capacidadeQuantidade = capacidade.quantidade,
    capacidadeUnidade   = capacidade.unidade,
    descricao           = descricao,
    ativo               = ativo,
    temRestricoes       = temRestricoes(),
    visivelParaPicking  = eVisívelParaPicking(),
    criadoEm           = criadoEm
)

private fun EnderecoArmazenagem.toDetalheQuery() = EnderecoDetalheQuery(
    id                   = id!!,
    armazemId            = armazemId,
    codigo               = codigo.valor,
    corredor             = codigo.corredor,
    modulo               = codigo.modulo,
    nivel                = codigo.nivel,
    posicao              = codigo.posicao,
    tipo                 = tipo,
    tipoDescricao        = tipo.descricao,
    capacidadeQuantidade = capacidade.quantidade,
    capacidadeUnidade    = capacidade.unidade,
    descricao            = descricao,
    ativo                = ativo,
    restricoes = RestricaoQuery(
        pesoMaximoKg        = restricao.pesoMaximoKg,
        temperaturaMinGraus = restricao.temperaturaControladaGraus?.first,
        temperaturaMaxGraus = restricao.temperaturaControladaGraus?.last,
        familiasPermitidas  = restricao.familiasPermitidas
    ),
    visivelParaPicking   = eVisívelParaPicking(),
    permiteEntrada       = tipo.permiteEntrada(),
    permiteSaida         = tipo.permiteSaida(),
    permiteTransferencia = tipo.permiteTransferencia(),
    criadoEm             = criadoEm
)

private fun AdicionarEnderecoCommand.toRestricao() = RestricaoArmazenagem(
    pesoMaximoKg = pesoMaximoKg,
    temperaturaControladaGraus = if (temperaturaMinGraus != null && temperaturaMaxGraus != null)
        temperaturaMinGraus..temperaturaMaxGraus else null,
    familiasPermitidas = familiasPermitidas
)
