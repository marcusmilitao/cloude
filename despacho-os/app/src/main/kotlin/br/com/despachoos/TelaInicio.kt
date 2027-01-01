package br.com.despachoos

import android.text.format.DateUtils
import androidx.compose.foundation.clickable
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
fun TelaInicio(abrir: (Long) -> Unit, nova: () -> Unit, ajustes: () -> Unit) {
    val context = LocalContext.current
    val ordens by doBanco<List<Ordem>?>(Unit, null) { it.ordens() }
    var aba by rememberSaveable { mutableStateOf(Situacao.NOVA) }
    var busca by rememberSaveable { mutableStateOf("") }
    var pronto by remember { mutableStateOf(true) }
    LifecycleResumeEffect(Unit) { pronto = !BuildConfig.LEITURA || GroupListener.permitido(context) && Ajustes(context).grupo.isNotEmpty(); onPauseOrDispose { } }

    Scaffold(
        topBar = { TopAppBar({ Text("Despacho OS", fontWeight = FontWeight.Bold) }, actions = { IconButton(ajustes) { Icon(Icons.Default.Settings, "Ajustes") } }) },
        floatingActionButton = { ExtendedFloatingActionButton({ Text("Nova OS") }, { Icon(Icons.Default.Add, "Nova OS") }, nova) },
    ) { margem ->
        Column(Modifier.padding(margem).fillMaxSize()) {
            if (!pronto) Aviso(Icons.Default.NotificationsOff, "A leitura do grupo está desligada. Toque para configurar.", Modifier.padding(horizontal = 16.dp).clickable(onClick = ajustes))
            OutlinedTextField(
                busca, { busca = it }, Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp), singleLine = true,
                placeholder = { Text("Buscar protocolo, rua, bairro, equipe") }, leadingIcon = { Icon(Icons.Default.Search, null) },
                trailingIcon = { if (busca.isNotEmpty()) IconButton({ busca = "" }) { Icon(Icons.Default.Close, "Limpar busca") } },
            )
            val todas = ordens ?: return@Column
            if (busca.isBlank()) ScrollableTabRow(aba.ordinal, edgePadding = 8.dp) {
                for (s in Situacao.entries) {
                    val n = todas.count { it.situacao == s }
                    Tab(aba == s, { aba = s }, text = { Text(if (n > 0) "${s.aba} ($n)" else s.aba) })
                }
            }
            val termos = norm(busca).split(' ').filter { it.isNotBlank() }
            val lista = if (termos.isEmpty()) todas.filter { it.situacao == aba }.let { l -> if (aba == Situacao.NOVA) l.sortedBy { it.ordemDePrioridade } else l } else todas.filter { o ->
                val tudo = norm("${o.numero} ${o.cliente} ${o.telefone} ${o.enderecoCompleto} ${o.servico} ${o.equipe} ${o.tipo} ${o.protocolo156} ${o.prioridade}")
                termos.all { it in tudo }
            }
            if (lista.isEmpty()) Text(
                when {
                    termos.isNotEmpty() -> "Nada encontrado para \"$busca\"."
                    aba == Situacao.NOVA -> "Nenhuma OS esperando despacho."
                    aba == Situacao.CONFERIR -> "Nada para conferir. Comunicados sem endereço claro, repetidos ou de fora de Porto Alegre aparecem aqui."
                    else -> "Nenhuma OS aqui."
                },
                Modifier.fillMaxWidth().padding(40.dp), textAlign = TextAlign.Center, color = MaterialTheme.colorScheme.onSurfaceVariant,
            ) else LazyColumn(contentPadding = PaddingValues(16.dp, 12.dp, 16.dp, 96.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                items(lista, { it.id }) { CartaoOrdem(it, termos.isNotEmpty()) { abrir(it.id) } }
            }
        }
    }
}

@Composable
private fun CartaoOrdem(o: Ordem, mostrarSituacao: Boolean, abrir: () -> Unit) = Card(
    onClick = abrir, modifier = Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(MaterialTheme.colorScheme.surfaceContainerLow),
) {
    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(o.titulo, Modifier.weight(1f), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
            Text(haQuanto(o.criadaEm), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Text(
            if (o.endereco.isNotBlank()) o.enderecoCompleto else o.mensagem.ifBlank { "Sem endereço" },
            style = MaterialTheme.typography.titleMedium, maxLines = 3, overflow = TextOverflow.Ellipsis,
        )
        val resumo = listOf(o.tipo, o.prioridade.takeIf { it.isNotBlank() }?.let { "Prioridade $it" }.orEmpty()).filter { it.isNotBlank() }.joinToString(" · ")
        if (resumo.isNotEmpty()) Text(resumo, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold, color = if (o.ordemDePrioridade < 2) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface)
        if (o.servico.isNotBlank() && o.endereco.isNotBlank())
            Text(o.servico, maxLines = 2, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        if (o.simulada) Text("SIMULAÇÃO", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.tertiary)
        if (o.equipe.isNotBlank() || mostrarSituacao)
            Text(listOf(o.situacao.nome.takeIf { mostrarSituacao }.orEmpty(), o.equipe).filter { it.isNotBlank() }.joinToString(" · "), fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.bodyMedium)
        if (o.alerta.isNotBlank() && o.situacao == Situacao.CONFERIR) Aviso(Icons.Default.Warning, o.alerta, Modifier.padding(top = 4.dp))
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
