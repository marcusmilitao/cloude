package br.com.despachoos

import android.content.Intent
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class LinhaDaEquipe(val equipe: String, val fechadas: Int, val media: Long?, val abertas: Int)

/** Números de um período. As OS em "A conferir" ainda não são ocorrências confirmadas e ficam à parte. */
data class Relatorio(
    val de: Long, val ate: Long, val abertas: Int, val fechadas: Int, val canceladas: Int, val pendentes: Int, val altasAbertas: Int, val altasFechadas: Int, val altasPendentes: Int,
    val mediaEspera: Long?, val mediaAtendimento: Long?, val equipes: List<LinhaDaEquipe>, val conferir: Int,
)

fun relatorio(ordens: List<Ordem>, equipes: List<String>, de: Long, ate: Long, agora: Long): Relatorio {
    val periodo = de..ate
    val validas = ordens.filter { it.situacao != Situacao.CONFERIR }
    val abertas = validas.filter { it.criadaEm in periodo }
    val fechadas = validas.filter { it.situacao == Situacao.CONCLUIDA && it.encerradaEm in periodo }
    // Como estava no fim do período: já tinha chegado e ainda não tinha sido encerrada.
    val corrente = ate >= agora
    val pendentes = validas.filter { if (corrente) it.emAberto else it.criadaEm <= ate && (it.emAberto || it.encerradaEm > ate) }
    fun List<Long>.media() = if (isEmpty()) null else average().toLong()
    val nomes = (equipes + (fechadas + pendentes).map { it.equipe }.filter { it.isNotBlank() }).distinct()
    return Relatorio(
        de, ate, abertas.size, fechadas.size, validas.count { it.situacao == Situacao.CANCELADA && it.encerradaEm in periodo }, pendentes.size,
        abertas.count { it.alta }, fechadas.count { it.alta }, pendentes.count { it.alta },
        fechadas.filter { it.iniciadaEm > 0 }.map { it.espera(agora) }.media(), fechadas.mapNotNull { it.atendimento(agora) }.media(),
        nomes.map { n -> fechadas.filter { it.equipe == n }.let { f -> LinhaDaEquipe(n, f.size, f.mapNotNull { it.atendimento(agora) }.media(), pendentes.count { it.equipe == n && it.despachadaEm in 1..ate }) } },
        ordens.count { it.situacao == Situacao.CONFERIR && it.criadaEm in periodo },
    )
}

private fun Relatorio.titulo() = if (inicioDoDia(ate) == de) "Fechamento de ${dataHora(de).take(10)}" else "Relatório de ${dataHora(de)} a ${dataHora(ate)}"

fun Relatorio.texto(): String = buildString {
    appendLine("*${titulo()}*"); appendLine()
    appendLine("Abertas no período: $abertas"); appendLine("Fechadas no período: $fechadas")
    if (canceladas > 0) appendLine("Canceladas: $canceladas")
    appendLine("Em aberto no fim: $pendentes"); appendLine()
    appendLine("Prioridade alta: $altasAbertas abertas, $altasFechadas fechadas, $altasPendentes em aberto")
    mediaEspera?.let { appendLine("Espera média: ${duracao(it)}") }
    mediaAtendimento?.let { appendLine("Atendimento médio: ${duracao(it)}") }
    appendLine(); appendLine("*Por equipe*")
    for (e in equipes) appendLine("${e.equipe}: ${e.fechadas} fechadas, ${e.abertas} em aberto" + (e.media?.let { ", média ${duracao(it)}" } ?: ""))
    if (conferir > 0) { appendLine(); appendLine("Mensagens a conferir, fora da conta: $conferir") }
}.trim()

private const val DIA = 24 * 3_600_000L

@Composable
fun AbaRelatorio(ordens: List<Ordem>, agora: Long) {
    val context = LocalContext.current
    val equipes = remember { Ajustes(context).equipes.map { it.nome } }
    val hoje = inicioDoDia(agora)
    var de by rememberSaveable { mutableLongStateOf(hoje) }
    var ate by rememberSaveable { mutableLongStateOf(hoje + DIA - 1) }
    var gerado by rememberSaveable { mutableStateOf<Pair<Long, Long>?>(null) }
    val escopo = rememberCoroutineScope()
    var simuladas by rememberSaveable { mutableStateOf(false) }
    val temSimuladas = ordens.any { it.simulada }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), Arrangement.spacedBy(12.dp)) {
        Button({ gerado = hoje to hoje + DIA - 1 }, Modifier.fillMaxWidth().heightIn(min = 52.dp)) { Icon(Icons.Default.Today, null); Spacer(Modifier.width(8.dp)); Text("Fechamento do dia") }
        Secao("Outro período")
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton({ context.escolherMomento(de) { de = it } }, Modifier.weight(1f)) { Text("De\n${dataHora(de)}") }
            OutlinedButton({ context.escolherMomento(ate) { ate = it + 59_999 } }, Modifier.weight(1f)) { Text("Até\n${dataHora(ate)}") }
        }
        if (ate < de) Aviso(Icons.Default.Warning, "O fim do período está antes do início.")
        OutlinedButton({ gerado = de to ate }, Modifier.fillMaxWidth(), enabled = ate >= de) { Text("Gerar relatório do período") }
        if (temSimuladas) FilterChip(simuladas, { simuladas = !simuladas }, { Text("Incluir testes (${ordens.count { it.simulada }})") })

        val g = gerado ?: return@Column
        val r = remember(ordens, g, simuladas, agora) { relatorio(ordens.filter { simuladas || !it.simulada }, equipes, g.first, g.second, agora) }
        Card(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(MaterialTheme.colorScheme.surfaceContainerLow)) {
            Column(Modifier.padding(16.dp), Arrangement.spacedBy(10.dp)) {
                if (temSimuladas && !simuladas) Aviso(Icons.Default.Info, "As OS de teste não estão nesta conta. Para somar, marque Incluir testes.")
                Text(r.titulo(), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                Row {
                    for ((n, nome) in listOf(r.abertas to "Abertas", r.fechadas to "Fechadas", r.pendentes to "Em aberto")) Column(Modifier.weight(1f)) {
                        Text("$n", style = MaterialTheme.typography.displaySmall, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                        Text(nome, style = MaterialTheme.typography.bodyMedium)
                    }
                }
                Text("Abertas: chegaram no período. Fechadas: concluídas no período, mesmo que tenham chegado antes. Em aberto: o que restava no fim.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                HorizontalDivider()
                Linha("Prioridade alta", "${r.altasAbertas} abertas · ${r.altasFechadas} fechadas · ${r.altasPendentes} em aberto")
                if (r.canceladas > 0) Linha("Canceladas", "${r.canceladas}")
                Linha("Espera média", r.mediaEspera?.let(::duracao) ?: "-")
                Linha("Atendimento médio", r.mediaAtendimento?.let(::duracao) ?: "-")
                if (r.conferir > 0) Linha("A conferir, fora da conta", "${r.conferir}")
                HorizontalDivider()
                for (e in r.equipes) Linha(e.equipe, "${e.fechadas} fechadas · ${e.abertas} em aberto" + (e.media?.let { " · média ${duracao(it)}" } ?: ""))
            }
        }
        val noPeriodo = remember(ordens, g, simuladas) { ordens.filter { (simuladas || !it.simulada) && it.situacao != Situacao.CONFERIR && it.criadaEm in g.first..g.second } }
        var gerando by remember { mutableStateOf(false) }
        var mapa by remember(noPeriodo) { mutableStateOf<MapaDoPeriodo?>(null) }
        var falhou by remember(noPeriodo) { mutableStateOf(false) }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton({ context.copiar(r.texto(), "Relatório copiado") }, Modifier.weight(1f)) { Text("Copiar") }
            Button({ context.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, r.texto()), "Compartilhar relatório")) }, Modifier.weight(1f)) { Text("Compartilhar") }
        }
        OutlinedButton({
            gerando = true; falhou = false
            escopo.launch {
                mapa = withContext(Dispatchers.Default) { runCatching { desenharMapa(noPeriodo, r.titulo(), Mapa.de(context)) }.getOrNull() }
                falhou = mapa == null; gerando = false
            }
        }, Modifier.fillMaxWidth(), enabled = !gerando && noPeriodo.isNotEmpty()) {
            Icon(Icons.Default.Map, null); Spacer(Modifier.width(8.dp)); Text(if (gerando) "Desenhando…" else if (noPeriodo.isEmpty()) "Sem ocorrências para o mapa" else "Gerar mapa das ocorrências")
        }
        if (falhou) Aviso(Icons.Default.Warning, "Não localizei nenhum endereço deste período para pôr no mapa.")
        mapa?.let { m ->
            Image(m.imagem.asImageBitmap(), "Mapa com ${m.noMapa} ocorrências", Modifier.fillMaxWidth(), contentScale = ContentScale.FillWidth)
            Button({ context.compartilharMapa(m.imagem) }, Modifier.fillMaxWidth()) { Icon(Icons.Default.Share, null); Spacer(Modifier.width(8.dp)); Text("Compartilhar mapa") }
        }
    }
}

@Composable
private fun Linha(nome: String, valor: String) = Column {
    Text(nome, fontWeight = FontWeight.SemiBold)
    Text(valor, style = MaterialTheme.typography.bodyMedium)
}
