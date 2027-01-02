package br.com.despachoos

import android.content.Intent
import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Ordem de atendimento, horários previstos e caminho de uma equipe. */
@Composable
fun TelaRota(inicial: Int, voltar: () -> Unit, abrir: (Long) -> Unit) {
    val context = LocalContext.current
    val agora by agoraMesmo()
    var escolhida by rememberSaveable { mutableIntStateOf(inicial) }
    val todas by doBanco<List<Programacao>?>(agora, null) { programacoes(context, it.ordens(), agora) }

    TelaBase("Rota de atendimento", voltar) {
        val l = todas
        if (l == null) { LinearProgressIndicator(Modifier.fillMaxWidth()); return@TelaBase }
        Row(Modifier.horizontalScroll(rememberScrollState()), Arrangement.spacedBy(8.dp)) {
            l.forEachIndexed { i, p -> FilterChip(i == escolhida, { escolhida = i }, { Text("${p.equipe}: " + if (p.etapas.isEmpty()) "livre" else "${p.etapas.size} OS · ${horaPrevista(p.livreEm(agora), agora)}") }) }
        }
        val p = l.getOrNull(escolhida) ?: return@TelaBase
        if (p.etapas.isEmpty()) { Text("${p.equipe} está livre, sem OS na fila."); return@TelaBase }
        Text(p.liberacao(agora), style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
        Text(
            (if (p.partida.ponto != null) "Saída: ${p.partida.motivo}. " else "Não sei de onde a equipe saiu, então o primeiro deslocamento não entra na conta. ") +
                "O horário de liberação é o término previsto do último atendimento. São estimativas, sem contar pausas nem o trânsito do momento.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        if (p.etapas[0].atrasada) Aviso(Icons.Default.Warning, "A OS em atendimento passou do fim previsto. As próximas contam a partir de agora. Se ainda vai demorar, aumente a previsão dela em Editar.")
        p.etapas.forEachIndexed { i, e ->
            Card({ abrir(e.ordem.id) }, Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(MaterialTheme.colorScheme.surfaceContainerLow)) {
                Column(Modifier.padding(14.dp), Arrangement.spacedBy(4.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("${i + 1}. ${e.ordem.titulo}", Modifier.weight(1f), color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold)
                        SeloPrioridade(e.ordem)
                    }
                    Text(e.ordem.enderecoCompleto, style = MaterialTheme.typography.titleMedium)
                    Text(e.previsto(agora), fontWeight = FontWeight.Bold)
                    Text(e.percurso() + if (e.lugar == null) ": endereço não localizado" else "", style = MaterialTheme.typography.bodyMedium)
                    Text("Atendimento ${duracao(e.previsao.minutos * 60_000L)} (${e.previsao.fonte})" + if (e.ordem.tipo.isNotBlank()) " · ${e.ordem.tipo}" else "", style = MaterialTheme.typography.bodyMedium)
                }
            }
        }
        val paradas = listOfNotNull(p.partida.origem.takeIf { p.partida.ponto != null }) + p.etapas.map { it.ordem.enderecoCompleto }
        Button({ if (paradas.size > 1) context.abrirRota(paradas) else context.abrirMapa(p.etapas[0].ordem) }, Modifier.fillMaxWidth()) {
            Icon(Icons.Default.Directions, null); Spacer(Modifier.width(8.dp)); Text("Ver rota no Google Maps")
        }
        if (paradas.size > MAXIMO_DE_PONTOS) Text("O Google Maps aceita $MAXIMO_DE_PONTOS pontos por link; os últimos ficam de fora.", style = MaterialTheme.typography.bodySmall)
        OutlinedButton({ context.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, p.texto(agora)), "Compartilhar rota")) }, Modifier.fillMaxWidth()) {
            Icon(Icons.Default.Share, null); Spacer(Modifier.width(8.dp)); Text("Compartilhar horários em texto")
        }
        // Redesenha só quando muda algo que aparece na imagem.
        val chave = p.etapas.map { it.ordem.id to it.previsto(agora) + it.percurso() + it.ordem.enderecoCompleto }
        val imagem by produceState<Pair<Any, Bitmap?>?>(null, p.equipe, chave) { value = chave to withContext(Dispatchers.Default) { runCatching { desenharRota(p, agora, Mapa.de(context)) }.getOrNull() } }
        val b = imagem?.takeIf { it.first == chave }
        if (b == null) { Text("Desenhando o mapa…"); LinearProgressIndicator(Modifier.fillMaxWidth()) }
        b?.second?.let { m ->
            Image(m.asImageBitmap(), "Mapa da rota da ${p.equipe}", Modifier.fillMaxWidth(), contentScale = ContentScale.FillWidth)
            OutlinedButton({ context.compartilharMapa(m, "rota-da-equipe") }, Modifier.fillMaxWidth()) { Icon(Icons.Default.Share, null); Spacer(Modifier.width(8.dp)); Text("Compartilhar mapa da rota") }
        }
    }
}

/** Cadastro do tempo médio de atendimento de cada tipo de ocorrência. */
@Composable
fun TelaTempos(voltar: () -> Unit) {
    val context = LocalContext.current
    val ajustes = remember { Ajustes(context) }
    var tempos by remember { mutableStateOf(ajustes.temposPorTipo) }
    val gravar = { l: List<TempoDoTipo> -> tempos = l; ajustes.temposPorTipo = l }
    val tipos by doBanco(Unit, emptyList<String>()) { b -> b.ordens().map { it.tipo.trim() }.filter { it.isNotEmpty() }.distinctBy(::norm).sorted() }

    TelaBase("Tempo por tipo", voltar) {
        Text("Tempo médio de atendimento no local, sem o deslocamento. Serve para prever os horários da rota. Em cada OS dá para informar outro tempo.", style = MaterialTheme.typography.bodyMedium)
        CampoMinutos("Tempo padrão (min), para os tipos sem cadastro", ajustes.tempoPadrao, Modifier.fillMaxWidth()) { ajustes.tempoPadrao = it }
        Secao("Tipos de ocorrência")
        if (tempos.isEmpty()) Text("Nenhum tipo cadastrado ainda.")
        tempos.forEachIndexed { i, t ->
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(t.tipo, { v -> gravar(tempos.toMutableList().also { it[i] = t.copy(tipo = v) }) }, Modifier.weight(1f), label = { Text("Tipo") })
                OutlinedTextField(
                    if (t.minutos > 0) "${t.minutos}" else "", { v -> gravar(tempos.toMutableList().also { it[i] = t.copy(minutos = v.filter(Char::isDigit).take(4).toIntOrNull() ?: 0) }) },
                    Modifier.width(92.dp), singleLine = true, label = { Text("Min") }, isError = t.minutos == 0, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                )
                IconButton({ gravar(tempos.filterIndexed { j, _ -> j != i }) }) { Icon(Icons.Default.Delete, "Remover ${t.tipo}") }
            }
        }
        OutlinedButton({ gravar(tempos + TempoDoTipo("", 0)) }, Modifier.fillMaxWidth()) { Icon(Icons.Default.Add, null); Spacer(Modifier.width(8.dp)); Text("Adicionar tipo") }
        val faltam = tipos.filter { t -> tempos.none { norm(it.tipo).trim() == norm(t) } }
        if (faltam.isNotEmpty()) {
            Secao("Tipos que já apareceram nas OS")
            Text("Toque para cadastrar; depois ajuste os minutos.", style = MaterialTheme.typography.bodyMedium)
            for (t in faltam) OutlinedButton({ gravar(tempos + TempoDoTipo(t, ajustes.tempoPadrao)) }, Modifier.fillMaxWidth()) { Text("+ $t") }
        }
    }
}
