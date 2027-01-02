package br.com.despachoos

import android.content.Context
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Tempo médio de atendimento de um tipo de ocorrência. */
data class TempoDoTipo(val tipo: String, val minutos: Int)

/** De onde veio a previsão: a própria OS manda, depois o cadastro do tipo, depois o tempo padrão. */
data class Previsao(val minutos: Int, val fonte: String)

fun prever(previsao: Int, tipo: String, tempos: List<TempoDoTipo>, padrao: Int): Previsao {
    if (previsao > 0) return Previsao(previsao, "informado na OS")
    val t = norm(tipo).trim()
    val validos = tempos.filter { it.minutos > 0 && it.tipo.isNotBlank() }
    // "Vistoria técnica no telhado" usa o tempo de "Vistoria técnica"; com mais de um, vale o nome mais completo.
    val achado = validos.firstOrNull { norm(it.tipo).trim() == t } ?: validos.filter { Regex("(?<![a-z0-9])" + Regex.escape(norm(it.tipo).trim()) + "(?![a-z0-9])") in t }.maxByOrNull { it.tipo.length }
    return if (achado != null) Previsao(achado.minutos, "média de ${achado.tipo.trim()}") else Previsao(padrao, "tempo padrão")
}

/** Uma OS na rota da equipe. [deslocamento] em minutos; nulo quando falta saber um dos dois lugares, e então não entra na conta. */
data class Etapa(
    val ordem: Ordem, val lugar: Lugar?, val deslocamento: Int?, val km: Double?, val saida: Long, val inicio: Long, val fim: Long, val previsao: Previsao, val atrasada: Boolean,
)

data class Programacao(val equipe: String, val partida: Partida, val etapas: List<Etapa>) {
    val termina get() = etapas.lastOrNull()?.fim
}

/**
 * Horários previstos da fila de uma equipe, na ordem em que ela vai atender.
 * A primeira conta do momento em que entrou em atendimento; cada uma das outras, do fim da anterior mais o deslocamento.
 * Se a primeira passou do previsto, as seguintes contam a partir de agora.
 */
fun programar(equipe: Equipe, ordens: List<Ordem>, mapa: Mapa, agora: Long, velocidade: Int, acrescimo: Int, prever: (Ordem) -> Previsao): Programacao {
    val fila = filas(ordens)[equipe.nome].orEmpty()
    val comeco = fila.firstOrNull()?.iniciadaEm?.takeIf { it > 0 } ?: agora
    val partida = partida(equipe, ordens, mapa, comeco)
    var livre = comeco
    var onde = partida.ponto
    val etapas = fila.map { o ->
        val lugar = mapa.localizar(o.endereco, o.bairro)
        val reta = onde?.let { a -> lugar?.let { a.km(it) } }
        val minutos = reta?.let { minutosDeDeslocamento(it, velocidade, acrescimo) }
        val p = prever(o)
        val inicio = livre + (minutos ?: 0) * 60_000L
        val fim = inicio + p.minutos * 60_000L
        Etapa(o, lugar, minutos, reta?.let { kmPelasRuas(it, acrescimo) }, livre, inicio, fim, p, fim < agora).also { livre = maxOf(fim, agora); if (lugar != null) onde = lugar }
    }
    return Programacao(equipe.nome, partida, etapas)
}

/** A programação de todas as equipes cadastradas, com os parâmetros de Ajustes. */
fun programacoes(c: Context, ordens: List<Ordem>, agora: Long): List<Programacao> {
    val a = Ajustes(c)
    val tempos = a.temposPorTipo; val padrao = a.tempoPadrao; val velocidade = a.velocidade; val acrescimo = a.acrescimo
    return a.equipes.map { e -> programar(e, ordens, Mapa.de(c), agora, velocidade, acrescimo) { o -> prever(o.previsao, o.tipo, tempos, padrao) } }
}

/**
 * Quando a equipe fica livre e quando começaria a OS que está sendo despachada.
 * [livreEm] é o término do último atendimento da fila, ou agora se ela já está livre. Com prioridade alta, [inicio] pode vir antes dele.
 */
data class Liberacao(val livre: Boolean, val livreEm: Long, val inicio: Long)

fun liberacoes(c: Context, alvo: Ordem, ordens: List<Ordem>, agora: Long): Map<String, Liberacao> {
    val outras = ordens.filter { it.id != alvo.id }
    val atuais = programacoes(c, outras, agora).associateBy { it.equipe }
    return atuais.mapValues { (nome, p) ->
        // Como ficaria a fila com esta OS nela.
        val com = outras + alvo.copy(situacao = Situacao.DESPACHADA, equipe = nome, despachadaEm = agora, encerradaEm = 0, iniciadaEm = if (p.etapas.isEmpty()) agora else 0)
        Liberacao(p.etapas.isEmpty(), p.livreEm(agora), programacoes(c, com, agora).first { it.equipe == nome }.etapas.first { it.ordem.id == alvo.id }.inicio)
    }
}

/** Término do último atendimento; se ele já devia ter acabado, ou se não há fila, agora. */
fun Programacao.livreEm(agora: Long) = maxOf(termina ?: agora, agora)

/** "Livre agora" ou "Libera às 17:30" */
fun Programacao.liberacao(agora: Long) = if (etapas.isEmpty()) "Livre agora" else "Libera às ${horaPrevista(livreEm(agora), agora)}"

/** Só a hora para hoje; com a data nos outros dias, inclusive amanhã. */
fun horaPrevista(t: Long, agora: Long): String =
    SimpleDateFormat(if (inicioDoDia(t) == inicioDoDia(agora)) "HH:mm" else "dd/MM HH:mm", Locale("pt", "BR")).format(Date(t))

fun Etapa.previsto(agora: Long) = "Início previsto ${horaPrevista(inicio, agora)} · fim ${horaPrevista(fim, agora)}"
fun Etapa.percurso() = if (deslocamento != null && km != null) "Deslocamento ~$deslocamento min · ~${distancia(km)}" else "Deslocamento não calculado"

fun Programacao.texto(agora: Long): String = buildString {
    appendLine("*Rota da $equipe*")
    etapas.forEachIndexed { i, e ->
        appendLine(); appendLine("*${i + 1}. ${e.ordem.titulo}*" + if (e.ordem.alta) " (prioridade ${e.ordem.prioridade.trim().lowercase()})" else "")
        appendLine(e.ordem.enderecoCompleto); if (e.ordem.tipo.isNotBlank()) appendLine(e.ordem.tipo)
        appendLine(e.percurso()); appendLine(e.previsto(agora))
    }
    termina?.let { appendLine(); append("Previsão de término: ${horaPrevista(it, agora)}") }
}.trim()
