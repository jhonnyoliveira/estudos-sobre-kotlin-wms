package br.com.wms.picking.application.query

import br.com.wms.picking.domain.vo.ModoOnda
import br.com.wms.picking.domain.vo.MotivoDivergencia
import br.com.wms.picking.domain.vo.StatusOnda
import br.com.wms.picking.domain.vo.StatusTarefa
import java.time.Instant

// Visão resumida de uma onda — para listagens
data class OndaResumoQuery(
    val id              : Long,
    val armazemId       : Long,
    val operadorId      : Long?,
    val modo            : ModoOnda,
    val modoDescricao   : String,
    val status          : StatusOnda,
    val statusDescricao : String,
    val totalPedidos    : Int,
    val totalTarefas    : Int,
    val tarefasConcluidas: Int,
    val progressoPercent: Int,
    val temDivergencias : Boolean,
    val criadaEm        : Instant,
    val iniciadaEm      : Instant?
)

// Visão completa com roteiro — para o coletor do operador
data class OndaDetalheQuery(
    val id              : Long,
    val armazemId       : Long,
    val operadorId      : Long?,
    val modo            : ModoOnda,
    val status          : StatusOnda,
    val statusDescricao : String,
    val pedidosRef      : List<String>,
    val tarefas         : List<TarefaQuery>,
    val progressoPercent: Int,
    val totalItensColetados : Int,
    val totalItensSolicitados: Int,
    val temDivergencias : Boolean,
    val criadaEm        : Instant,
    val iniciadaEm      : Instant?,
    val concluidaEm     : Instant?
)

data class TarefaQuery(
    val id                   : Long,
    val sequencia            : Int,
    val enderecoId           : Long,
    val codigoEndereco       : String,
    val skuId                : Long,
    val loteNumero           : String,
    val loteValidade         : String?,
    val quantidadeSolicitada : Int,
    val quantidadeColetada   : Int?,
    val status               : StatusTarefa,
    val statusDescricao      : String,
    val instrucoes           : List<InstrucaoColetaQuery>,
    val divergencia          : DivergenciaQuery?,
    val iniciadaEm           : Instant?,
    val concluidaEm          : Instant?
)

data class InstrucaoColetaQuery(
    val pedidoRef  : String,
    val quantidade : Int,
    val slotLabel  : String?
)

data class DivergenciaQuery(
    val quantidadeSolicitada : Int,
    val quantidadeEncontrada : Int,
    val motivo               : MotivoDivergencia,
    val motivoDescricao      : String,
    val observacao           : String?,
    val registradaEm         : Instant
)

// Próxima tarefa para o coletor — view minimalista otimizada para tela pequena
data class ProximaTarefaQuery(
    val ondaId               : Long,
    val tarefaId             : Long,
    val sequencia            : Int,
    val totalTarefas         : Int,
    val progressoPercent     : Int,
    val codigoEndereco       : String,
    val skuId                : Long,
    val loteNumero           : String,
    val loteValidade         : String?,
    val quantidadeSolicitada : Int,
    val instrucoes           : List<InstrucaoColetaQuery>
)
