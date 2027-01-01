package br.com.despachoos

import android.app.DatePickerDialog
import android.app.TimePickerDialog
import android.content.Context
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts.OpenDocument
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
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
import kotlinx.coroutines.launch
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

private enum class Estado { NOVA, REPETIDA, CADASTRADA }
private class Achada(val m: MensagemExportada, val l: Lido, val estado: Estado) {
    val busca = norm("${l.numero} ${l.protocolo156} ${l.cliente} ${l.telefone} ${l.endereco} ${l.bairro} ${l.tipo} ${l.prioridade} ${l.servico}")
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TelaRecuperar(arquivoInicial: Uri?, voltar: () -> Unit) {
    val context = LocalContext.current
    val banco = Banco.de(context)
    val escopo = rememberCoroutineScope()
    var de by rememberSaveable { mutableLongStateOf(Calendar.getInstance().apply { set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0) }.timeInMillis) }
    var ate by rememberSaveable { mutableLongStateOf(Calendar.getInstance().apply { set(Calendar.HOUR_OF_DAY, 23); set(Calendar.MINUTE, 59); set(Calendar.SECOND, 59); set(Calendar.MILLISECOND, 999) }.timeInMillis) }
    var arquivo by rememberSaveable { mutableStateOf(arquivoInicial) }
    var rodada by rememberSaveable { mutableIntStateOf(0) }
    var achadas by remember { mutableStateOf<List<Achada>?>(null) }
    // Posições na conversa lida; valem enquanto arquivo e período não mudam.
    var marcadas by rememberSaveable { mutableStateOf(emptyList<Int>()) }
    var tiradas by rememberSaveable { mutableStateOf(emptyList<Int>()) }
    var busca by rememberSaveable { mutableStateOf("") }
    var soNovas by rememberSaveable { mutableStateOf(true) }
    var gravando by remember { mutableStateOf(false) }
    var erro by remember { mutableStateOf("") }
    var feito by rememberSaveable { mutableStateOf("") }
    val recomecar = { marcadas = emptyList(); tiradas = emptyList(); feito = ""; rodada++ }
    val escolher = rememberLauncherForActivityResult(OpenDocument()) { if (it != null) { arquivo = it; recomecar() } }

    LaunchedEffect(arquivo, de, ate, rodada) {
        val a = arquivo ?: return@LaunchedEffect
        achadas = null; erro = ""
        if (ate < de) { erro = "O fim do período está antes do início."; return@LaunchedEffect }
        val r = withContext(Dispatchers.IO) {
            runCatching {
                val cadastradas = banco.conhecidas()
                val vistas = Conhecidas()
                context.contentResolver.openInputStream(a)!!.use { Conversa.comunicados(it, de, ate) }?.map { m ->
                    val l = Leitor.ler(m.texto)
                    val estado = when {
                        cadastradas.tem(l.numero, l.protocolo156, m.texto) -> Estado.CADASTRADA
                        vistas.tem(l.numero, l.protocolo156, m.texto) -> Estado.REPETIDA
                        else -> Estado.NOVA
                    }
                    vistas.incluir(l.numero, l.protocolo156, m.texto)
                    Achada(m, l, estado)
                }
            }
        }
        achadas = r.getOrNull()
        if (r.isFailure) erro = "Não consegui abrir o arquivo. Escolha-o de novo."
        else if (r.getOrNull() == null) erro = "Este arquivo não parece ser uma conversa exportada do WhatsApp."
    }

    val lista = achadas.orEmpty()
    val escolhidas = remember(marcadas) { marcadas.toSet() }
    val visiveis = remember(achadas, busca, soNovas, tiradas) {
        val termos = norm(busca).split(' ').filter { it.isNotBlank() }
        val fora = tiradas.toSet()
        lista.withIndex().filter { (i, a) -> i !in fora && (!soNovas || a.estado == Estado.NOVA) && termos.all { it in a.busca } }
    }
    val marcaveis = visiveis.filter { it.value.estado != Estado.CADASTRADA }

    Scaffold(
        topBar = { TopAppBar({ Text("Recuperar por período") }, navigationIcon = { IconButton(voltar) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Voltar") } }) },
        bottomBar = {
            if (marcadas.isNotEmpty()) Surface(color = MaterialTheme.colorScheme.surfaceContainer, shadowElevation = 8.dp) {
                Row(Modifier.fillMaxWidth().navigationBarsPadding().padding(12.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
                    OutlinedButton({ tiradas = tiradas + marcadas; marcadas = emptyList() }, Modifier.weight(1f), enabled = !gravando) { Text("Tirar da lista") }
                    Button({
                        gravando = true
                        val m = marcadas.sorted().map { lista[it].m }
                        escopo.launch(Dispatchers.Main) {
                            val n = withContext(Dispatchers.IO) { banco.recuperar(Ajustes(context).grupo, m) }
                            marcadas = emptyList(); gravando = false; rodada++
                            feito = if (n == 1) "1 ocorrência cadastrada." else "$n ocorrências cadastradas."
                        }
                    }, Modifier.weight(1f), enabled = !gravando && achadas != null) { Text("Cadastrar ${marcadas.size}") }
                }
            }
        },
    ) { margem ->
        LazyColumn(Modifier.padding(margem).consumeWindowInsets(margem).imePadding().fillMaxSize(), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton({ context.escolherMomento(de) { de = it; recomecar() } }, Modifier.weight(1f)) { Text("De\n${dataHora(de)}") }
                        OutlinedButton({ context.escolherMomento(ate) { ate = it + 59_999; recomecar() } }, Modifier.weight(1f)) { Text("Até\n${dataHora(ate)}") }
                    }
                    if (arquivo == null) Text("No WhatsApp, abra o grupo, toque nos três pontos, Mais, Exportar conversa, Sem mídia, e salve o arquivo. Depois escolha o arquivo aqui.")
                    val abrirArquivo = { escolher.launch(arrayOf("text/*", "application/zip", "application/octet-stream")) }
                    if (arquivo == null) Button(abrirArquivo, Modifier.fillMaxWidth()) { Text("Escolher arquivo") }
                    else OutlinedButton(abrirArquivo, Modifier.fillMaxWidth()) { Text("Escolher outro arquivo") }
                    if (erro.isNotEmpty()) Aviso(Icons.Default.Warning, erro)
                    if (feito.isNotEmpty()) Aviso(Icons.Default.CheckCircle, feito)
                    if (gravando || arquivo != null && achadas == null && erro.isEmpty()) LinearProgressIndicator(Modifier.fillMaxWidth())
                }
            }
            if (achadas != null) {
                item {
                    Column {
                        Text(if (lista.isEmpty()) "Nenhum comunicado neste período." else "${lista.size} no período, ${lista.count { it.estado == Estado.CADASTRADA }} já no aplicativo.")
                        if (lista.isNotEmpty()) {
                            OutlinedTextField(
                                busca, { busca = it; marcadas = emptyList() }, Modifier.fillMaxWidth(), singleLine = true, placeholder = { Text("Filtrar por protocolo, rua, tipo") },
                                leadingIcon = { Icon(Icons.Default.Search, null) }, trailingIcon = { if (busca.isNotEmpty()) IconButton({ busca = "" }) { Icon(Icons.Default.Close, "Limpar filtro") } },
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                FilterChip(soNovas, { soNovas = !soNovas; marcadas = emptyList() }, { Text("Só as que faltam") })
                                if (tiradas.isNotEmpty()) TextButton({ tiradas = emptyList() }) { Text("Trazer de volta (${tiradas.size})") }
                            }
                            MarcarTodas(marcadas.size, marcaveis.size, { marcadas = marcaveis.map { it.index } }, { marcadas = emptyList() })
                        }
                    }
                }
                items(visiveis, { it.index }) { (i, a) ->
                    val marcada = i in escolhidas
                    Row(
                        Modifier.fillMaxWidth().toggleable(marcada, enabled = a.estado != Estado.CADASTRADA && !gravando) { marcadas = if (it) marcadas + i else marcadas - i },
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Checkbox(marcada, null, Modifier.padding(12.dp), enabled = a.estado != Estado.CADASTRADA)
                        Column(Modifier.padding(vertical = 6.dp)) {
                            val nota = when (a.estado) { Estado.CADASTRADA -> " · já cadastrada"; Estado.REPETIDA -> " · repetida na conversa"; else -> "" }
                            Text(dataHora(a.m.quando) + nota, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(a.l.endereco.ifEmpty { "Sem endereço" }, maxLines = 2, overflow = TextOverflow.Ellipsis)
                            Text(listOf(a.l.tipo, a.l.numero).filter { it.isNotEmpty() }.joinToString(" · "), style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
            }
        }
    }
}

internal fun Context.escolherMomento(atual: Long, pronto: (Long) -> Unit) {
    val c = Calendar.getInstance().apply { timeInMillis = atual }
    DatePickerDialog(this, { _, ano, mes, dia ->
        TimePickerDialog(this, { _, h, m ->
            pronto(Calendar.getInstance().apply { clear(); set(ano, mes, dia, h, m) }.timeInMillis)
        }, c[Calendar.HOUR_OF_DAY], c[Calendar.MINUTE], true).show()
    }, c[Calendar.YEAR], c[Calendar.MONTH], c[Calendar.DAY_OF_MONTH]).show()
}
