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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Quem está atendendo o quê, e onde cada equipe está. */
@Composable
fun TelaEquipes(voltar: () -> Unit, abrir: (Long) -> Unit) {
    val context = LocalContext.current
    val ajustes = remember { Ajustes(context) }
    val escopo = rememberCoroutineScope()
    var equipes by remember { mutableStateOf(ajustes.equipes) }
    val abertas by doBanco(Unit, emptyList<Ordem>()) { b -> b.ordens().filter { it.situacao == Situacao.DESPACHADA } }

    TelaBase("Equipes", voltar) {
        Text("O app usa estes pontos para sugerir a equipe mais próxima de cada ocorrência.", style = MaterialTheme.typography.bodyMedium)
        equipes.forEachIndexed { i, e ->
            val mudar = { nova: Equipe -> equipes = equipes.toMutableList().also { it[i] = nova }; ajustes.equipes = equipes }
            fun conferir(texto: String, gravar: () -> Unit) {
                escopo.launch(Dispatchers.Main) {
                    val l = withContext(Dispatchers.Default) { Mapa.de(context).localizar(texto) }
                    if (l != null) gravar()
                    Toast.makeText(context, if (l == null) "Não achei este lugar em Porto Alegre. Tente rua e número, ou só o bairro." else if (l.exato) "Posição salva" else "Posição aproximada salva", Toast.LENGTH_LONG).show()
                }
            }
            val minhas = abertas.filter { it.equipe == e.nome }
            Card(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(MaterialTheme.colorScheme.surfaceContainerLow)) {
                Column(Modifier.padding(16.dp), Arrangement.spacedBy(8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(e.nome, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        Text(if (minhas.isEmpty()) "Livre" else "${minhas.size} em campo", color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.SemiBold)
                    }
                    for (o in minhas) OutlinedCard({ abrir(o.id) }, Modifier.fillMaxWidth()) {
                        Column(Modifier.padding(12.dp)) {
                            Text(o.endereco.ifBlank { o.titulo }, maxLines = 2, overflow = TextOverflow.Ellipsis)
                            Text(listOf(o.tipo, haQuanto(o.despachadaEm)).filter { it.isNotBlank() }.joinToString(" · "), style = MaterialTheme.typography.bodySmall)
                        }
                    }
                    CampoLugar("Está agora em", e.onde, e.onde.takeIf { it.isNotBlank() }?.let { "Informado ${haQuanto(e.ondeEm).lowercase()}. Vale por 12 horas." } ?: "Opcional. Rua e número, ou só o bairro.") { t ->
                        if (t.isBlank()) mudar(e.copy(onde = "", ondeEm = 0)) else conferir(t) { mudar(e.copy(onde = t, ondeEm = System.currentTimeMillis())) }
                    }
                    CampoLugar("Base da equipe", e.base, "De onde ela sai no começo do dia.") { t -> if (t.isBlank()) mudar(e.copy(base = "")) else conferir(t) { mudar(e.copy(base = t)) } }
                }
            }
        }
        Text("Ruas e bairros: Overture Maps, OpenAddresses e © colaboradores do OpenStreetMap.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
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
