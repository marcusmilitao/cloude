package br.com.despachoos

import android.text.format.DateUtils
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TelaInicio(abrir: (Long) -> Unit, nova: () -> Unit, ajustes: () -> Unit, equipes: () -> Unit) {
    val context = LocalContext.current
    val ordens by doBanco<List<Ordem>?>(Unit, null) { it.ordens() }
    var aba by rememberSaveable { mutableStateOf(Situacao.NOVA) }
    var busca by rememberSaveable { mutableStateOf("") }
    var equipe by rememberSaveable { mutableStateOf("") } // vazio: todas
    val agora by agoraMesmo()
    val cadastradas = remember { Ajustes(context).equipes.map { it.nome } }
    var selecao by rememberSaveable { mutableStateOf<List<Long>?>(null) } // null: fora do modo de seleção
    var excluindo by rememberSaveable { mutableStateOf(false) }
    var mudando by rememberSaveable { mutableStateOf(false) }
    val banco = Banco.de(context)
    BackHandler(selecao != null) { selecao = null }
    var pronto by remember { mutableStateOf(true) }
    LifecycleResumeEffect(Unit) { pronto = !BuildConfig.LEITURA || GroupListener.permitido(context) && Ajustes(context).grupo.isNotEmpty(); onPauseOrDispose { } }

    Scaffold(
        topBar = {
            val s = selecao
            if (s == null) TopAppBar({ Text("Despacho OS", fontWeight = FontWeight.Bold) }, actions = {
                if (!ordens.isNullOrEmpty()) IconButton({ selecao = emptyList() }) { Icon(Icons.Default.Checklist, "Selecionar várias") }
                IconButton(equipes) { Icon(Icons.Default.Groups, "Equipes") }
                IconButton(ajustes) { Icon(Icons.Default.Settings, "Ajustes") }
            }) else TopAppBar(
                { Text(if (s.size == 1) "1 marcada" else "${s.size} marcadas") },
                navigationIcon = { IconButton({ selecao = null }) { Icon(Icons.Default.Close, "Sair da seleção") } },
                actions = {
                    IconButton({ mudando = true }, enabled = s.isNotEmpty()) { Icon(Icons.Default.SwapHoriz, "Mudar situação") }
                    IconButton({ excluindo = true }, enabled = s.isNotEmpty()) { Icon(Icons.Default.Delete, "Excluir marcadas") }
                },
            )
        },
        floatingActionButton = { if (selecao == null) ExtendedFloatingActionButton({ Text("Nova OS") }, { Icon(Icons.Default.Add, "Nova OS") }, nova) },
    ) { margem ->
        Column(Modifier.padding(margem).fillMaxSize()) {
            if (!pronto) Aviso(Icons.Default.NotificationsOff, "A leitura do grupo está desligada. Toque para configurar.", Modifier.padding(horizontal = 16.dp).clickable(onClick = ajustes))
            OutlinedTextField(
                busca, { busca = it; if (selecao != null) selecao = emptyList() }, Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp), singleLine = true,
                placeholder = { Text("Buscar protocolo, rua, bairro, equipe") }, leadingIcon = { Icon(Icons.Default.Search, null) },
                trailingIcon = { if (busca.isNotEmpty()) IconButton({ busca = "" }) { Icon(Icons.Default.Close, "Limpar busca") } },
            )
            val todas = ordens ?: return@Column
            val filas = remember(todas) { filas(todas) }
            val posicoes = remember(todas) { posicoes(todas) }
            if (busca.isBlank()) ScrollableTabRow(aba.ordinal, edgePadding = 8.dp) {
                for (s in Situacao.entries) {
                    val n = if (s == Situacao.DESPACHADA) filas.size else todas.count { it.situacao == s }
                    Tab(aba == s, { aba = s; equipe = ""; if (selecao != null) selecao = emptyList() }, text = { Text(if (n > 0) "${s.aba} ($n)" else s.aba) })
                }
            }
            val termos = norm(busca).split(' ').filter { it.isNotBlank() }
            val lista = if (termos.isEmpty()) todas.filter { it.situacao == aba }.let { l -> 
                when (aba) {
                    Situacao.NOVA -> l.sortedBy { it.ordemDePrioridade }
                    Situacao.DESPACHADA -> (cadastradas + filas.keys).distinct().filter { equipe.isEmpty() || it == equipe }.flatMap { filas[it].orEmpty() }
                    Situacao.CONCLUIDA -> l.filter { equipe.isEmpty() || it.equipe == equipe }.sortedByDescending { it.encerradaEm }
                    else -> l
                }
            } else todas.filter { o ->
                val tudo = norm("${o.numero} ${o.cliente} ${o.telefone} ${o.enderecoCompleto} ${o.servico} ${o.equipe} ${o.tipo} ${o.protocolo156} ${o.prioridade}")
                termos.all { it in tudo }
            }
            if (termos.isEmpty() && (aba == Situacao.DESPACHADA || aba == Situacao.CONCLUIDA)) {
                val daAba = todas.filter { it.situacao == aba }
                Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp), Arrangement.spacedBy(8.dp)) {
                    for (nome in listOf("") + (cadastradas + daAba.map { it.equipe }.filter { it.isNotBlank() }).distinct()) {
                        val n = if (nome.isEmpty()) daAba.size else daAba.count { it.equipe == nome }
                        FilterChip(equipe == nome, { equipe = nome; if (selecao != null) selecao = emptyList() }, { Text("${nome.ifEmpty { "Todas" }}: " + if (aba == Situacao.CONCLUIDA) "$n" else if (nome.isNotEmpty()) quantidade(n) else "${filas.size}" + if (n > filas.size) " + ${n - filas.size} na fila" else "") })
                    }
                }
            }
            selecao?.let { s -> MarcarTodas(s.size, lista.size, { selecao = lista.map { it.id } }, { selecao = emptyList() }) }
            if (lista.isEmpty()) Text(
                when {
                    termos.isNotEmpty() -> "Nada encontrado para \"$busca\"."
                    aba == Situacao.NOVA -> "Nenhuma OS esperando despacho."
                    aba == Situacao.CONFERIR -> "Nada para conferir. Comunicados sem endereço claro, repetidos ou de fora de Porto Alegre aparecem aqui."
                    else -> "Nenhuma OS aqui."
                },
                Modifier.fillMaxWidth().padding(40.dp), textAlign = TextAlign.Center, color = MaterialTheme.colorScheme.onSurfaceVariant,
            ) else LazyColumn(contentPadding = PaddingValues(16.dp, 12.dp, 16.dp, 96.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                items(lista, { it.id }) { o ->
                    val s = selecao
                    if (termos.isEmpty() && aba == Situacao.DESPACHADA && posicoes[o.id] == 0) Row(Modifier.padding(top = 8.dp, bottom = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(o.equipe, Modifier.weight(1f), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                        Text(filas[o.equipe].orEmpty().size.let { if (it > 1) "${it - 1} na fila" else "Fila vazia" }, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    CartaoOrdem(o, agora, posicoes[o.id], termos.isNotEmpty(), s?.let { o.id in it }) { if (s == null) abrir(o.id) else selecao = if (o.id in s) s - o.id else s + o.id }
                }
            }
        }
    }
    val marcadas = selecao.orEmpty()
    if (excluindo) Confirmar(
        if (marcadas.size == 1) "Excluir 1 OS?" else "Excluir ${marcadas.size} OS?", "Elas e o histórico saem do aplicativo e não voltam. No WhatsApp nada muda.", "Excluir", "Voltar", { excluindo = false },
    ) { excluindo = false; banco.excluir(marcadas); selecao = null }
    if (mudando) MudarSituacao(marcadas.size, { mudando = false }) { s, equipe ->
        val n = banco.mudar(marcadas, s, equipe)
        Toast.makeText(context, if (n == marcadas.size) "$n OS alteradas" else "$n OS alteradas. As que estão em A conferir precisam ser conferidas antes.", Toast.LENGTH_LONG).show()
        mudando = false; selecao = null
    }
}

@Composable
fun MarcarTodas(marcadas: Int, total: Int, marcar: () -> Unit, desmarcar: () -> Unit) = Row(Modifier.padding(horizontal = 8.dp)) {
    TextButton(marcar, enabled = marcadas < total) { Text("Marcar todas ($total)") }
    TextButton(desmarcar, enabled = marcadas > 0) { Text("Desmarcar todas") }
}

@Composable
private fun CartaoOrdem(o: Ordem, agora: Long, posicao: Int?, mostrarSituacao: Boolean, marcada: Boolean?, abrir: () -> Unit) = Card(
    onClick = abrir, modifier = Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(MaterialTheme.colorScheme.surfaceContainerLow),
) {
    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (marcada != null) Checkbox(marcada, null, Modifier.padding(end = 10.dp))
            Text(o.titulo, Modifier.weight(1f), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
        }
        Text(
            if (o.endereco.isNotBlank()) o.enderecoCompleto else o.mensagem.ifBlank { "Sem endereço" },
            style = MaterialTheme.typography.titleMedium, maxLines = 3, overflow = TextOverflow.Ellipsis,
        )
        val resumo = listOf(o.tipo, o.prioridade.takeIf { it.isNotBlank() }?.let { "Prioridade $it" }.orEmpty()).filter { it.isNotBlank() }.joinToString(" · ")
        if (resumo.isNotEmpty()) Text(resumo, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold, color = if (o.ordemDePrioridade < 2) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface)
        if (o.servico.isNotBlank() && o.endereco.isNotBlank())
            Text(o.servico, maxLines = 2, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        LinhaDeTempos(o, agora, posicao)
        if (o.simulada) Text("SIMULAÇÃO", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.tertiary)
        if (o.equipe.isNotBlank() || mostrarSituacao)
            Text(listOf(o.situacaoNaFila(posicao).takeIf { mostrarSituacao }.orEmpty(), o.equipe).filter { it.isNotBlank() }.joinToString(" · "), fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.bodyMedium)
        if (o.alerta.isNotBlank() && o.situacao == Situacao.CONFERIR) Aviso(Icons.Default.Warning, o.alerta, Modifier.padding(top = 4.dp))
    }
}

/** Horários de abertura, despacho e início, com o tempo que mais importa na situação atual em destaque. */
@Composable
fun LinhaDeTempos(o: Ordem, agora: Long, posicao: Int?) {
    val context = LocalContext.current
    val ajustes = remember { Ajustes(context) }
    val atendimento = o.atendimento(agora)
    val (destaque, limite) = when (o.situacao) {
        Situacao.DESPACHADA ->
            if ((posicao ?: 0) > 0) "Aguardando $posicao · esperando há ${duracao(o.espera(agora))}" to (o.espera(agora) to ajustes.limiteEspera)
            else "Em atendimento há ${duracao(atendimento ?: 0L)}" to ((atendimento ?: 0L) to ajustes.limiteAtendimento)
        Situacao.CONCLUIDA -> (if (atendimento != null) "Atendida em ${duracao(atendimento)}" else "Concluída") to ((atendimento ?: 0L) to ajustes.limiteAtendimento)
        Situacao.CANCELADA -> return
        else -> "Esperando há ${duracao(o.espera(agora))}" to (o.espera(agora) to ajustes.limiteEspera)
    }
    val vencida = limite.second > 0 && limite.first > limite.second * 60_000L
    val resto = listOfNotNull("aberta ${horario(o.criadaEm, agora)}", if (o.despachadaEm > 0) "despachada ${horario(o.despachadaEm, agora)}" else null, 
        if (o.iniciadaEm > o.despachadaEm + 60_000) "iniciada ${horario(o.iniciadaEm, agora)}" else null, if (o.iniciadaEm > 0) "esperou ${duracao(o.espera(agora))}" else null)
    Row(Modifier.padding(top = 4.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
        Icon(Icons.Default.Schedule, null, Modifier.size(18.dp), tint = if (vencida) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary)
        Column {
            Text(destaque + if (vencida) " · passou do prazo" else "", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.bodyMedium, color = if (vencida) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary)
            Text(resto.joinToString(" · ").replaceFirstChar { it.uppercase() }, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
fun Aviso(icone: ImageVector, texto: String, modifier: Modifier = Modifier) = Surface(
    modifier.fillMaxWidth(), MaterialTheme.shapes.medium, MaterialTheme.colorScheme.tertiaryContainer, MaterialTheme.colorScheme.onTertiaryContainer,
) {
    Row(Modifier.padding(12.dp), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) {
        Icon(icone, null, Modifier.size(20.dp))
        Text(texto, style = MaterialTheme.typography.bodyMedium)
    }
}

fun haQuanto(t: Long): String =
    if (System.currentTimeMillis() - t < DateUtils.MINUTE_IN_MILLIS) "agora" else DateUtils.getRelativeTimeSpanString(t, System.currentTimeMillis(), DateUtils.MINUTE_IN_MILLIS, DateUtils.FORMAT_ABBREV_RELATIVE).toString()
