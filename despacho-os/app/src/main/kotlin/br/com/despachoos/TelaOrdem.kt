package br.com.despachoos

import android.content.ClipboardManager
import android.content.Context
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

fun dataHora(t: Long): String = SimpleDateFormat("dd/MM/yyyy HH:mm", Locale("pt", "BR")).format(Date(t))

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TelaBase(titulo: String, voltar: () -> Unit, acoes: @Composable RowScope.() -> Unit = {}, conteudo: @Composable ColumnScope.() -> Unit) = Scaffold(
    topBar = { TopAppBar({ Text(titulo) }, navigationIcon = { IconButton(voltar) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Voltar") } }, actions = acoes) },
) { margem ->
    Column(
        Modifier.padding(margem).consumeWindowInsets(margem).imePadding().fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        Arrangement.spacedBy(12.dp), content = conteudo,
    )
}

@Composable
fun Secao(t: String) = Text(t, Modifier.padding(top = 8.dp), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)

@Composable
fun Confirmar(titulo: String, texto: String, sim: String, nao: String, aoNegar: () -> Unit, aoConfirmar: () -> Unit) = AlertDialog(
    onDismissRequest = aoNegar, title = { Text(titulo) }, text = { Text(texto) },
    confirmButton = { TextButton(aoConfirmar) { Text(sim) } }, dismissButton = { TextButton(aoNegar) { Text(nao) } },
)

@Composable
fun TelaOrdem(id: Long, voltar: () -> Unit, editar: () -> Unit) {
    val context = LocalContext.current
    val banco = Banco.de(context)
    val dados by doBanco<Pair<Ordem, List<Evento>>?>(id, null) { b -> b.ordem(id)?.let { it to b.eventos(id) } }
    var enviando by rememberSaveable { mutableStateOf<String?>(null) }
    var cancelando by rememberSaveable { mutableStateOf(false) }
    var excluindo by rememberSaveable { mutableStateOf(false) }
    val (o, eventos) = dados ?: return
    val equipes = remember { Ajustes(context).equipes }
    val agora = { System.currentTimeMillis() }

    TelaBase(o.titulo, voltar, { IconButton(editar) { Icon(Icons.Default.Edit, "Editar") } }) {
        Text(o.situacao.nome + if (o.equipe.isNotBlank()) " · ${o.equipe}" else "", color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold)
        if (o.situacao == Situacao.CONFERIR) Aviso(Icons.Default.Warning, o.alerta.ifBlank { "Confira os dados antes de despachar." })
        if (o.endereco.isNotBlank()) {
            SelectionContainer { Text(o.enderecoCompleto, style = MaterialTheme.typography.headlineSmall) }
            FilledTonalButton({ context.abrirMapa(o) }) { Icon(Icons.Default.Map, null); Spacer(Modifier.width(8.dp)); Text("Ver no mapa") }
        }
        Campo("Cliente", o.cliente)
        Campo("Telefone", o.telefone)
        if (o.telefone.any { it.isDigit() }) FilledTonalButton({ context.ligar(o.telefone) }) { Icon(Icons.Default.Call, null); Spacer(Modifier.width(8.dp)); Text("Ligar") }
        Campo("Serviço", o.servico)

        when (o.situacao) {
            Situacao.CONFERIR -> {
                Button(editar, Modifier.fillMaxWidth()) { Text("Conferir e cadastrar como OS") }
                OutlinedButton({ excluindo = true }, Modifier.fillMaxWidth()) { Text("Não é OS, descartar") }
            }
            Situacao.NOVA, Situacao.DESPACHADA -> {
                if (o.situacao == Situacao.DESPACHADA)
                    Button({ banco.salvar(o.copy(situacao = Situacao.CONCLUIDA, encerradaEm = agora()), "Concluída por ${o.equipe}") }, Modifier.fillMaxWidth()) {
                        Icon(Icons.Default.Check, null); Spacer(Modifier.width(8.dp)); Text("Marcar como concluída")
                    }
                Secao(if (o.situacao == Situacao.NOVA) "Despachar para" else "Enviar de novo ou trocar de equipe")
                for (e in equipes) {
                    val enviar = { if (context.enviarParaEquipe(o, e)) enviando = e.nome }
                    val conteudo: @Composable RowScope.() -> Unit = { Icon(Icons.AutoMirrored.Filled.Send, null); Spacer(Modifier.width(8.dp)); Text(e.nome) }
                    if (o.situacao == Situacao.NOVA) Button(enviar, Modifier.fillMaxWidth().heightIn(min = 52.dp), content = conteudo)
                    else OutlinedButton(enviar, Modifier.fillMaxWidth(), content = conteudo)
                }
                if (o.situacao == Situacao.DESPACHADA) TextButton({ banco.salvar(o.copy(situacao = Situacao.NOVA, equipe = "", despachadaEm = 0), "Voltou para Novas") }) { Text("Voltar para Novas") }
                TextButton({ cancelando = true }) { Text("Cancelar OS") }
            }
            Situacao.CONCLUIDA, Situacao.CANCELADA ->
                OutlinedButton({
                    val volta = if (o.equipe.isBlank()) Situacao.NOVA else Situacao.DESPACHADA
                    banco.salvar(o.copy(situacao = volta, encerradaEm = 0), "Reaberta")
                }, Modifier.fillMaxWidth()) { Text("Reabrir OS") }
        }

        Secao("Histórico")
        for (e in eventos) Text("${dataHora(e.quando)}  ${e.texto}", style = MaterialTheme.typography.bodyMedium)
        if (o.mensagem.isNotBlank()) {
            Secao("Mensagem original")
            Text(listOf(o.remetente, dataHora(o.criadaEm)).filter { it.isNotBlank() }.joinToString(" · "), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Surface(Modifier.fillMaxWidth(), MaterialTheme.shapes.medium, MaterialTheme.colorScheme.surfaceVariant) {
                SelectionContainer { Text(o.mensagem, Modifier.padding(12.dp)) }
            }
        }
    }

    enviando?.let { nome ->
        Confirmar("Você enviou a OS?", "Confirme só se a mensagem para $nome saiu no WhatsApp.", "Sim, enviei", "Não enviei", { enviando = null }) {
            banco.salvar(o.copy(situacao = Situacao.DESPACHADA, equipe = nome, despachadaEm = agora()), "Despachada para $nome")
            enviando = null
        }
    }
    if (cancelando) Confirmar("Cancelar esta OS?", "Ela vai para a aba Canceladas e pode ser reaberta. A equipe não é avisada.", "Cancelar OS", "Voltar", { cancelando = false }) {
        banco.salvar(o.copy(situacao = Situacao.CANCELADA, encerradaEm = agora()), "Cancelada"); cancelando = false
    }
    if (excluindo) Confirmar("Descartar esta mensagem?", "Ela sai do aplicativo. No WhatsApp nada muda.", "Descartar", "Voltar", { excluindo = false }) {
        excluindo = false; banco.excluir(id); voltar()
    }
}

@Composable
private fun Campo(nome: String, valor: String) {
    if (valor.isNotBlank()) Column {
        Text(nome, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        SelectionContainer { Text(valor, style = MaterialTheme.typography.bodyLarge) }
    }
}

@Composable
fun TelaEditar(id: Long, rascunho: String, voltar: () -> Unit, salvo: (Long) -> Unit) {
    val context = LocalContext.current
    val banco = Banco.de(context)
    val base = remember { if (id != 0L) banco.ordem(id) ?: Ordem() else Ordem(mensagem = rascunho).let { if (rascunho.isBlank()) it else it.com(Leitor.ler(rascunho)) } }
    // Ordem dos campos: número, cliente, telefone, endereço, bairro, cidade, serviço, mensagem original.
    var c by rememberSaveable { mutableStateOf(listOf(base.numero, base.cliente, base.telefone, base.endereco, base.bairro, base.cidade, base.servico, base.mensagem)) }
    var erro by rememberSaveable { mutableStateOf("") }
    var repetida by rememberSaveable { mutableStateOf(false) }
    val salvar = {
        val t = c.map { it.trim() }
        val situacao = if (base.situacao == Situacao.CONFERIR) Situacao.NOVA else base.situacao
        val o = base.copy(situacao = situacao, numero = t[0], cliente = t[1], telefone = t[2], endereco = t[3], bairro = t[4], cidade = t[5].ifEmpty { PORTO_ALEGRE }, servico = t[6], mensagem = t[7], alerta = "")
        salvo(banco.salvar(o, if (id == 0L) "Cadastrada manualmente" else if (base.situacao == Situacao.CONFERIR) "Conferida e cadastrada" else "Dados editados"))
    }

    TelaBase(if (id == 0L) "Nova OS" else if (base.situacao == Situacao.CONFERIR) "Conferir dados" else "Editar OS", voltar) {
        if (id == 0L) OutlinedButton({
            val texto = context.getSystemService(ClipboardManager::class.java).primaryClip?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.coerceToText(context)?.toString().orEmpty()
            if (texto.isBlank()) erro = "Copie a mensagem no WhatsApp primeiro" else {
                val l = Leitor.ler(texto)
                c = listOf(l.numero, l.cliente, l.telefone, l.endereco, l.bairro, l.cidade, l.servico, texto); erro = ""
            }
        }, Modifier.fillMaxWidth()) { Icon(Icons.Default.ContentPaste, null); Spacer(Modifier.width(8.dp)); Text("Colar mensagem do WhatsApp") }
        if (c[7].isNotBlank()) Surface(Modifier.fillMaxWidth(), MaterialTheme.shapes.medium, MaterialTheme.colorScheme.surfaceVariant) { Text(c[7], Modifier.padding(12.dp), style = MaterialTheme.typography.bodyMedium) }

        @Composable
        fun campo(i: Int, nome: String, teclado: KeyboardType = KeyboardType.Text, linhas: Int = 1) = OutlinedTextField(
            c[i], { v -> c = c.toMutableList().also { it[i] = v }; erro = "" }, Modifier.fillMaxWidth(), label = { Text(nome) },
            keyboardOptions = KeyboardOptions(keyboardType = teclado), minLines = linhas,
        )
        campo(3, "Endereço *")
        campo(4, "Bairro")
        campo(5, "Cidade")
        if (c[5].isNotBlank() && norm(c[5]).trim() != "porto alegre") Aviso(Icons.Default.Warning, "Endereço fora de Porto Alegre")
        campo(0, "Número da OS")
        campo(1, "Cliente")
        campo(2, "Telefone", KeyboardType.Phone)
        campo(6, "Serviço", linhas = 3)
        if (erro.isNotEmpty()) Text(erro, color = MaterialTheme.colorScheme.error)
        Button({
            if (c[3].isBlank()) erro = "Informe o endereço" else if (banco.repetida(c[0], id) != null) repetida = true else salvar()
        }, Modifier.fillMaxWidth().heightIn(min = 52.dp)) { Text("Salvar OS") }
    }
    if (repetida) Confirmar("Número repetido", "Já existe uma OS com o número ${c[0].trim()}. Salvar mesmo assim?", "Salvar", "Voltar", { repetida = false }) { repetida = false; salvar() }
}
