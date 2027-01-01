package br.com.despachoos

import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.produceState
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

/** Da abertura da OS até o despacho; enquanto não for despachada, continua contando. */
fun Ordem.espera(agora: Long): Long = ((if (despachadaEm > 0) despachadaEm else if (encerradaEm > 0) encerradaEm else agora) - criadaEm).coerceAtLeast(0)

/** Do despacho até a conclusão; nulo se ainda não foi despachada. */
fun Ordem.atendimento(agora: Long): Long? = if (despachadaEm == 0L) null else ((if (encerradaEm > 0) encerradaEm else agora) - despachadaEm).coerceAtLeast(0)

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

/** A referência de onde a equipe está: sempre a última despachada, aberta ou já concluída. */
fun ultimaDespachada(ordens: List<Ordem>, equipe: String): Ordem? =
    ordens.filter { it.equipe == equipe && it.despachadaEm > 0 && (it.situacao == Situacao.DESPACHADA || it.situacao == Situacao.CONCLUIDA) }.maxWithOrNull(compareBy({ it.despachadaEm }, { it.id }))

data class Resumo(val equipe: String, val emCampo: List<Ordem>, val concluidasHoje: Int, val mediaHoje: Long?, val ultima: Ordem?)

/** Um resumo por equipe cadastrada e também por nome antigo que ainda tenha OS em campo. */
fun resumir(equipes: List<String>, ordens: List<Ordem>, agora: Long): List<Resumo> {
    val outras = ordens.filter { it.situacao == Situacao.DESPACHADA && it.equipe.isNotBlank() }.map { it.equipe }
    return (equipes + outras).distinct().map { nome ->
        val dela = ordens.filter { it.equipe == nome }
        val hoje = dela.filter { it.situacao == Situacao.CONCLUIDA && it.encerradaEm >= inicioDoDia(agora) }
        val tempos = hoje.mapNotNull { it.atendimento(agora) }
        Resumo(nome, dela.filter { it.situacao == Situacao.DESPACHADA }.sortedBy { it.despachadaEm }, hoje.size, if (tempos.isEmpty()) null else tempos.average().toLong(), ultimaDespachada(dela, nome))
    }
}

/** Relógio das telas: atualiza os tempos sozinho. */
@Composable
fun agoraMesmo(): State<Long> = produceState(System.currentTimeMillis()) { while (true) { delay(20_000); value = System.currentTimeMillis() } }
