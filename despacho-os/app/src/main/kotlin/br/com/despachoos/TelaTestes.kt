package br.com.despachoos

import android.app.DatePickerDialog
import android.app.TimePickerDialog
import android.content.Context
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts.OpenDocument
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

private fun modeloDeTeste(): String {
    val br = Locale("pt", "BR")
    return "*DESPACHO DE OCORRÊNCIA*\n\n*Prioridade:* Alta\n\n*Data:* ${SimpleDateFormat("dd/MM/yyyy", br).format(Date())}\n\n*Tipo de ocorrência:* Vistoria técnica\n\n" +
        "*Protocolo CAD:* TESTE-${SimpleDateFormat("yyyyMMddHHmmss", br).format(Date())}\n\n*Protocolo Turbina 156:* \n\n*Nome:* : Pessoa de Teste\n\n*Tel:* 199\n\n" +
        "*End:* : Rua dos Andradas 1001 Centro Histórico\n\n*Descrição:* Mensagem de teste do aplicativo"
}

@Composable
fun TelaSimular(voltar: () -> Unit, abrir: (Long) -> Unit) {
    val context = LocalContext.current
    val banco = Banco.de(context)
    val grupo = remember { Ajustes(context).grupo }
    var texto by rememberSaveable { mutableStateOf(modeloDeTeste()) }
    var resultado by rememberSaveable { mutableStateOf("") }
    var criada by rememberSaveable { mutableStateOf(0L) }
    val simuladas by doBanco(Unit, 0) { b -> b.ordens().count { it.simulada } }

    TelaBase("Simular mensagem", voltar) {
        Text("O app trata o texto abaixo como se tivesse acabado de chegar no grupo. Troque por uma mensagem já recebida, se quiser. Nada é enviado ao WhatsApp.")
        OutlinedTextField(texto, { texto = it; resultado = "" }, Modifier.fillMaxWidth(), label = { Text("Mensagem") }, minLines = 6, maxLines = 14)
        TextButton({ texto = modeloDeTeste(); resultado = "" }) { Text("Usar modelo com protocolo novo") }
        if (grupo.isEmpty()) Aviso(Icons.Default.Warning, "Escreva primeiro o nome do grupo em Ajustes.")
        Button({
            criada = GroupListener.simular(context, grupo, texto) ?: 0
            val o = if (criada != 0L) banco.ordem(criada) else null
            resultado = when {
                o == null -> "Ignorada: o texto não está no modelo do comunicado."
                o.situacao == Situacao.CONFERIR -> "Cadastrada em A conferir. ${o.alerta}."
                else -> "Cadastrada em Novas."
            }
        }, Modifier.fillMaxWidth().heightIn(min = 52.dp), enabled = grupo.isNotEmpty() && texto.isNotBlank()) { Text("Simular chegada no grupo") }
        if (resultado.isNotEmpty()) Aviso(if (criada != 0L) Icons.Default.CheckCircle else Icons.Default.Info, resultado)
        if (criada != 0L) OutlinedButton({ abrir(criada) }, Modifier.fillMaxWidth()) { Text("Abrir a OS") }
        if (simuladas > 0) TextButton({ banco.excluirSimuladas(); criada = 0; resultado = "" }) { Text("Apagar simulações ($simuladas)") }
    }
}

private class Achada(val m: MensagemExportada, val cadastrada: Boolean)

@Composable
fun TelaRecuperar(arquivoInicial: Uri?, voltar: () -> Unit) {
    val context = LocalContext.current
    val banco = Banco.de(context)
    var de by rememberSaveable { mutableLongStateOf(Calendar.getInstance().apply { set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0) }.timeInMillis) }
    var ate by rememberSaveable { mutableLongStateOf(Calendar.getInstance().apply { set(Calendar.HOUR_OF_DAY, 23); set(Calendar.MINUTE, 59); set(Calendar.SECOND, 59); set(Calendar.MILLISECOND, 999) }.timeInMillis) }
    var arquivo by rememberSaveable { mutableStateOf(arquivoInicial) }
    var rodada by rememberSaveable { mutableIntStateOf(0) }
    var achadas by remember { mutableStateOf<List<Achada>?>(null) }
    var fora by remember { mutableStateOf(emptySet<Int>()) }
    var erro by remember { mutableStateOf("") }
    var feito by rememberSaveable { mutableStateOf("") }
    val escolher = rememberLauncherForActivityResult(OpenDocument()) { if (it != null) { arquivo = it; rodada++; feito = "" } }

    LaunchedEffect(arquivo, de, ate, rodada) {
        val a = arquivo ?: return@LaunchedEffect
        achadas = null; fora = emptySet(); erro = ""
        if (ate < de) { erro = "O fim do período está antes do início."; return@LaunchedEffect }
        val r = withContext(Dispatchers.IO) {
            runCatching { context.contentResolver.openInputStream(a)!!.use { Conversa.comunicados(it, de, ate) }?.map { Achada(it, banco.jaCadastrada(it.texto)) } }
        }
        achadas = r.getOrNull()
        if (r.isFailure) erro = "Não consegui abrir o arquivo. Escolha-o de novo."
        else if (r.getOrNull() == null) erro = "Este arquivo não parece ser uma conversa exportada do WhatsApp."
    }

    TelaBase("Recuperar por período", voltar) {
        Text("Use quando alguma ocorrência não entrou, por exemplo se o celular ficou desligado.")
        Secao("1. Período")
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton({ context.escolherMomento(de) { de = it; feito = "" } }, Modifier.weight(1f)) { Text("De\n${dataHora(de)}") }
            OutlinedButton({ context.escolherMomento(ate) { ate = it + 59_999; feito = "" } }, Modifier.weight(1f)) { Text("Até\n${dataHora(ate)}") }
        }
        Secao("2. Conversa do grupo")
        Text("No WhatsApp, abra o grupo, toque nos três pontos, Mais, Exportar conversa, Sem mídia, e salve o arquivo. Depois escolha o arquivo aqui.")
        Button({ escolher.launch(arrayOf("text/*", "application/zip", "application/octet-stream")) }, Modifier.fillMaxWidth()) { Text(if (arquivo == null) "Escolher arquivo" else "Escolher outro arquivo") }
        if (erro.isNotEmpty()) Aviso(Icons.Default.Warning, erro)
        if (feito.isNotEmpty()) Aviso(Icons.Default.CheckCircle, feito)
        val lista = achadas ?: return@TelaBase
        val marcadas = lista.filterIndexed { i, a -> !a.cadastrada && i !in fora }

        Secao("3. Ocorrências encontradas")
        Text(if (lista.isEmpty()) "Nenhum comunicado neste período." else "${lista.size} no período, ${lista.count { it.cadastrada }} já no aplicativo.")
        lista.forEachIndexed { i, a ->
            val l = remember(a) { Leitor.ler(a.m.texto) }
            Row(
                Modifier.fillMaxWidth().toggleable(!a.cadastrada && i !in fora, enabled = !a.cadastrada) { fora = if (it) fora - i else fora + i },
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Checkbox(!a.cadastrada && i !in fora, null, Modifier.padding(12.dp), enabled = !a.cadastrada)
                Column(Modifier.padding(vertical = 6.dp)) {
                    Text("${dataHora(a.m.quando)}${if (a.cadastrada) " · já cadastrada" else ""}", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(l.endereco.ifEmpty { "Sem endereço" }, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    if (l.numero.isNotEmpty()) Text(l.numero, style = MaterialTheme.typography.bodySmall)
                }
            }
        }
        if (marcadas.isNotEmpty()) Button({
            val n = marcadas.count { banco.receber(Ajustes(context).grupo, it.m.remetente, it.m.texto, it.m.quando, "Recuperada da conversa exportada", forcar = true) != null }
            feito = if (n == 1) "1 ocorrência cadastrada." else "$n ocorrências cadastradas."
            rodada++
        }, Modifier.fillMaxWidth().heightIn(min = 52.dp)) { Text("Cadastrar ${marcadas.size}") }
    }
}

private fun Context.escolherMomento(atual: Long, pronto: (Long) -> Unit) {
    val c = Calendar.getInstance().apply { timeInMillis = atual }
    DatePickerDialog(this, { _, ano, mes, dia ->
        TimePickerDialog(this, { _, h, m ->
            pronto(Calendar.getInstance().apply { clear(); set(ano, mes, dia, h, m) }.timeInMillis)
        }, c[Calendar.HOUR_OF_DAY], c[Calendar.MINUTE], true).show()
    }, c[Calendar.YEAR], c[Calendar.MONTH], c[Calendar.DAY_OF_MONTH]).show()
}
