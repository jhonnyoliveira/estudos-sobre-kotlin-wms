package br.com.wms.warehousestructure.domain.model

import br.com.wms.warehousestructure.domain.exception.OperacaoNaoPermitidaException
import br.com.wms.warehousestructure.domain.vo.Capacidade
import br.com.wms.warehousestructure.domain.vo.CodigoEndereco
import br.com.wms.warehousestructure.domain.vo.RestricaoArmazenagem
import br.com.wms.warehousestructure.domain.vo.TipoEndereco
import java.time.Instant

/**
 * Endereço físico de armazenagem dentro de um armazém.
 *
 * Entidade com identidade própria — cada endereço é único pelo seu [id]
 * e pelo seu [codigo] dentro do armazém. Pertence ao agregado [Armazem].
 *
 * Um endereço não sabe se está cheio ou vazio — essa responsabilidade
 * pertence ao contexto de Inventory. O que o endereço sabe é:
 * - Qual é sua capacidade máxima
 * - Quais operações são permitidas (determinado pelo [tipo])
 * - Se está ativo ou desativado
 * - Quais restrições físicas ele possui
 */
class EnderecoArmazenagem(
    val id: Long? = null,
    val armazemId: Long,
    val codigo: CodigoEndereco,
    val tipo: TipoEndereco,
    val capacidade: Capacidade,
    val restricao: RestricaoArmazenagem = RestricaoArmazenagem.NENHUMA,
    val descricao: String? = null,
    ativo: Boolean = true,
    val criadoEm: Instant = Instant.now()
) {
    var ativo: Boolean = ativo
        private set

    // -------------------------------------------------------------------------
    // Comportamentos
    // -------------------------------------------------------------------------

    /**
     * Desativa o endereço, impedindo qualquer nova operação sobre ele.
     * Endereços desativados são preservados no histórico — nunca excluídos.
     */
    fun desativar() {
        if (!ativo) throw OperacaoNaoPermitidaException(
            "Endereço ${codigo} já está desativado"
        )
        ativo = false
    }

    fun reativar() {
        if (ativo) throw OperacaoNaoPermitidaException(
            "Endereço ${codigo} já está ativo"
        )
        ativo = true
    }

    /**
     * Valida se uma entrada de estoque pode ocorrer neste endereço.
     * A regra é: ativo + tipo permite entrada.
     */
    fun validarEntradaDeEstoque() {
        exigirAtivo()
        if (!tipo.permiteEntrada()) throw OperacaoNaoPermitidaException(
            "Endereço ${codigo} do tipo '${tipo.descricao}' não aceita entrada de estoque"
        )
    }

    /**
     * Valida se uma saída de estoque pode ocorrer neste endereço.
     */
    fun validarSaidaDeEstoque() {
        exigirAtivo()
        if (!tipo.permiteSaida()) throw OperacaoNaoPermitidaException(
            "Endereço ${codigo} do tipo '${tipo.descricao}' não permite saída de estoque"
        )
    }

    /**
     * Valida se uma transferência interna pode ter este endereço como destino.
     */
    fun validarTransferenciaComoDestino() {
        exigirAtivo()
        if (!tipo.permiteTransferencia()) throw OperacaoNaoPermitidaException(
            "Endereço ${codigo} do tipo '${tipo.descricao}' não aceita transferências internas"
        )
    }

    // -------------------------------------------------------------------------
    // Consultas
    // -------------------------------------------------------------------------

    fun estaAtivo(): Boolean = ativo
    fun estaDesativado(): Boolean = !ativo
    fun eDoTipo(tipoEsperado: TipoEndereco): Boolean = tipo == tipoEsperado
    fun eVisívelParaPicking(): Boolean = ativo && tipo.visivelParaPicking
    fun temRestricoes(): Boolean = !restricao.semRestricoes()

    // -------------------------------------------------------------------------
    // Privados
    // -------------------------------------------------------------------------

    private fun exigirAtivo() {
        if (!ativo) throw OperacaoNaoPermitidaException(
            "Endereço ${codigo} está desativado e não aceita operações"
        )
    }

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is EnderecoArmazenagem) return false
        return id != null && id == other.id
    }

    override fun hashCode(): Int = id?.hashCode() ?: 0

    override fun toString(): String =
        "EnderecoArmazenagem(id=$id, codigo=$codigo, tipo=$tipo, ativo=$ativo)"
}
