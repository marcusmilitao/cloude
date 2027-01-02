package br.com.despachoos

import android.widget.Toast
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Quem está atendendo o quê, e onde cada equipe está. */
@Composable
fun TelaEquipes(voltar: () -> Unit, rota: (Int) -> Unit, abrir: (Long) -> Unit) {
    val context = LocalContext.current
    val ajustes = remember { Ajustes(context) }
    val banco = Banco.de(context)
    val escopo = rememberCoroutineScope()
    var equipes by remember { mutableStateOf(ajustes.equipes) }
    val ordens by doBanco(Unit, emptyList<Ordem>()) { it.ordens() }
    val agora by agoraMesmo()
    val resumos = remember(ordens, equipes, agora) { resumir(equipes.map { it.nome }, ordens, agora) }

    val programacoes by doBanco(equipes to agora, emptyMap<String, Programacao>()) { b -> programacoes(context, b.ordens(), agora).associateBy { it.equipe } }

    TelaBase("Equipes", voltar) {
        Card(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(MaterialTheme.colorScheme.primaryContainer)) {
            Column(Modifier.padding(16.dp), Arrangement.spacedBy(6.dp)) {
                LinhaDoResumo("", "Atende", "Fila", "Hoje", "Média", true)
                for (x in resumos) LinhaDoResumo(x.equipe, "${x.fila.size.coerceAtMost(1)}", "${(x.fila.size - 1).coerceAtLeast(0)}", "${x.concluidasHoje}", x.mediaHoje?.let { duracao(it).replace("menos de ", "<") } ?: "-", false)
                LinhaDoResumo("Total", "${resumos.count { it.fila.isNotEmpty() }}", "${resumos.sumOf { (it.fila.size - 1).coerceAtLeast(0) }}", "${resumos.sumOf { it.concluidasHoje }}", "", true)
                Text("Hoje: concluídas hoje. Média: do início do atendimento à conclusão.", style = MaterialTheme.typography.bodySmall)
            }
        }
        equipes.forEachIndexed { i, e ->
            val mudar = { nova: Equipe -> equipes = equipes.toMutableList().also { it[i] = nova }; ajustes.equipes = equipes }
            fun conferir(texto: String, gravar: () -> Unit) {
                escopo.launch(Dispatchers.Main) {
                    val l = withContext(Dispatchers.Default) { Mapa.de(context).localizar(texto) }
                    if (l != null) gravar()
                    Toast.makeText(context, if (l == null) "Não achei este lugar em Porto Alegre. Tente rua e número, ou só o bairro." else if (l.exato) "Posição salva" else "Posição aproximada salva", Toast.LENGTH_LONG).show()
                }
            }
            val resumo = resumos.firstOrNull { it.equipe == e.nome } ?: return@forEachIndexed
            Card(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(MaterialTheme.colorScheme.surfaceContainerLow)) {
                Column(Modifier.padding(16.dp), Arrangement.spacedBy(8.dp)) {
                    OrdensDaEquipe(resumo, agora, abrir, banco::usarComoReferencia)
                    if (resumo.fila.isNotEmpty()) Text(programacoes[e.nome]?.liberacao(agora) ?: "…", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    if (resumo.fila.isNotEmpty()) FilledTonalButton({ rota(i) }, Modifier.fillMaxWidth()) { Icon(Icons.Default.Route, null); Spacer(Modifier.width(8.dp)); Text("Rota e horários da ${e.nome}") }
                    CampoLugar("Está agora em", e.onde, e.onde.takeIf { it.isNotBlank() }?.let { "Informado ${haQuanto(e.ondeEm).lowercase()}. Vale por 12 horas, com a fila vazia." } ?: "Opcional, para quando a fila estiver vazia. Rua e número, ou só o bairro.") { t ->
                        if (t.isBlank()) mudar(e.copy(onde = "", ondeEm = 0)) else conferir(t) { mudar(e.copy(onde = t, ondeEm = System.currentTimeMillis())) }
                    }
                    CampoLugar("Base da equipe", e.base, "De onde ela sai no começo do dia.") { t -> if (t.isBlank()) mudar(e.copy(base = "")) else conferir(t) { mudar(e.copy(base = t)) } }
                }
            }
        }
        for (x in resumos.drop(equipes.distinctBy { it.nome }.size)) Card(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(MaterialTheme.colorScheme.surfaceContainerLow)) {
            Column(Modifier.padding(16.dp), Arrangement.spacedBy(8.dp)) {
                OrdensDaEquipe(x, agora, abrir, banco::usarComoReferencia)
                Text("Esta equipe foi renomeada ou removida em Ajustes.", style = MaterialTheme.typography.bodySmall)
            }
        }
        Text("Ruas e bairros: Overture Maps, OpenAddresses e © colaboradores do OpenStreetMap.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun LinhaDoResumo(nome: String, atende: String, fila: String, hoje: String, media: String, forte: Boolean) = Row(Modifier.fillMaxWidth()) {
    val peso = if (forte) FontWeight.Bold else FontWeight.Normal
    Text(nome, Modifier.weight(1.5f), fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
    for (t in listOf(atende, fila, hoje, media)) Text(t, Modifier.weight(1f), fontWeight = peso, textAlign = TextAlign.End, maxLines = 1, style = MaterialTheme.typography.bodyMedium)
}

@Composable
private fun OrdensDaEquipe(x: Resumo, agora: Long, abrir: (Long) -> Unit, referenciar: (Long) -> Unit) {
    val referencia = referencia(x.fila)?.id
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(x.equipe, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        Text(when (x.fila.size) { 0 -> "Livre"; 1 -> "Em atendimento"; else -> "${x.fila.size - 1} na fila" }, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.SemiBold)
    }
    x.fila.forEachIndexed { i, o -> OutlinedCard({ abrir(o.id) }, Modifier.fillMaxWidth()) {
        Column(Modifier.padding(12.dp)) {
            SeloPrioridade(o)
            Text(o.endereco.ifBlank { o.titulo }, maxLines = 2, overflow = TextOverflow.Ellipsis)
            if (o.tipo.isNotBlank()) Text(o.tipo, style = MaterialTheme.typography.bodySmall)
            LinhaDeTempos(o, agora, i)
            if (o.id == referencia) Box(Modifier.padding(top = 6.dp)) { SeloReferencia() }
            else TextButton({ referenciar(o.id) }, contentPadding = PaddingValues(0.dp)) { Text("Usar como referência") }
        }
    } }
}

@Composable
private fun CampoLugar(nome: String, salvo: String, ajuda: String, salvar: (String) -> Unit) {
    var texto by rememberSaveable(salvo) { mutableStateOf(salvo) }
    OutlinedTextField(
        texto, { texto = it }, Modifier.fillMaxWidth(), singleLine = true, label = { Text(nome) },
        supportingText = { Text(if (texto.trim() != salvo) "Toque no ✓ para salvar." else ajuda) },
        trailingIcon = {
            if (texto.trim() != salvo) IconButton({ salvar(texto.trim()) }) { Icon(Icons.Default.Check, "Salvar $nome") }
            else if (salvo.isNotEmpty()) IconButton({ texto = ""; salvar("") }) { Icon(Icons.Default.Close, "Limpar $nome") }
        },
    )
}
