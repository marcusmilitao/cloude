package br.com.despachoos

import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.produceState
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

/** Da abertura da OS até a equipe começar; na fila, continua contando. */
fun Ordem.espera(agora: Long): Long = ((if (iniciadaEm > 0) iniciadaEm else if (encerradaEm > 0) encerradaEm else agora) - criadaEm).coerceAtLeast(0)

/** Do início do atendimento até a conclusão; nulo se ainda não chegou a vez dela. */
fun Ordem.atendimento(agora: Long): Long? = if (iniciadaEm == 0L) null else ((if (encerradaEm > 0) encerradaEm else agora) - iniciadaEm).coerceAtLeast(0)

/** Prioridade na fila: só alta e acima passam na frente; média e baixa seguem a ordem do despacho. */
val Ordem.vez get() = minOf(ordemDePrioridade, 2)

/** As OS abertas de cada equipe, na ordem: a que está em atendimento, depois as de prioridade alta e as demais, conforme foram despachadas. */
fun filas(ordens: List<Ordem>): Map<String, List<Ordem>> = ordens.filter { it.situacao == Situacao.DESPACHADA }
    .sortedWith(compareBy({ it.iniciadaEm == 0L }, { it.vez }, { it.despachadaEm }, { it.id })).groupBy { it.equipe }

/** Lugar de cada OS aberta na fila da equipe: 0 em atendimento, 1 aguardando 1... */
fun posicoes(ordens: List<Ordem>): Map<Long, Int> = filas(ordens).values.flatMap { f -> f.mapIndexed { i, o -> o.id to i } }.toMap()

fun Ordem.situacaoNaFila(posicao: Int?): String = if (situacao == Situacao.DESPACHADA && (posicao ?: 0) > 0) "Aguardando $posicao" else situacao.nome

internal val Ordem.pesoDeReferencia get() = maxOf(despachadaEm, referenciaEm)

/** A OS aberta da equipe de onde sai o cálculo da mais próxima: a última despachada ou, se for mais recente, a escolhida à mão. */
fun referencia(fila: List<Ordem>): Ordem? = fila.maxWithOrNull(compareBy({ it.pesoDeReferencia }, { it.id }))

/** A referência de cada equipe. */
fun referencias(ordens: List<Ordem>): Set<Long> = filas(ordens).values.mapNotNull { referencia(it)?.id }.toSet()

/** "1 + 2 na fila" */
fun quantidade(abertas: Int): String = if (abertas > 1) "1 + ${abertas - 1} na fila" else "$abertas"

fun duracao(ms: Long): String {
    val min = ms / 60_000
    return when {
        min < 1 -> "menos de 1 min"
        min < 60 -> "$min min"
        min < 24 * 60 -> "${min / 60}h" + (min % 60).let { if (it == 0L) "" else "%02d".format(it) }
        else -> "${min / 1440}d" + (min % 1440 / 60).let { if (it == 0L) "" else " ${it}h" }
    }
}

fun inicioDoDia(agora: Long): Long = Calendar.getInstance().apply {
    timeInMillis = agora; set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
}.timeInMillis

/** Só a hora para hoje; com a data nos outros dias. */
fun horario(t: Long, agora: Long): String = SimpleDateFormat(if (t >= inicioDoDia(agora)) "HH:mm" else "dd/MM HH:mm", Locale("pt", "BR")).format(Date(t))

/** [fila]: a primeira está em atendimento e as demais aguardam. */
data class Resumo(val equipe: String, val fila: List<Ordem>, val concluidasHoje: Int, val mediaHoje: Long?)

/** Um resumo por equipe cadastrada e também por nome antigo que ainda tenha OS aberta. */
fun resumir(equipes: List<String>, ordens: List<Ordem>, agora: Long): List<Resumo> {
    val filas = filas(ordens)
    return (equipes + filas.keys.filter { it.isNotBlank() }).distinct().map { nome ->
        val hoje = ordens.filter { it.equipe == nome && it.situacao == Situacao.CONCLUIDA && it.encerradaEm >= inicioDoDia(agora) }
        val tempos = hoje.mapNotNull { it.atendimento(agora) }
        Resumo(nome, filas[nome].orEmpty(), hoje.size, if (tempos.isEmpty()) null else tempos.average().toLong())
    }
}

/** Relógio das telas: atualiza os tempos sozinho. */
@Composable
fun agoraMesmo(): State<Long> = produceState(System.currentTimeMillis()) { while (true) { delay(20_000); value = System.currentTimeMillis() } }
