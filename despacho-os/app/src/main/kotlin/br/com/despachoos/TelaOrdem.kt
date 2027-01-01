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
import androidx.compose.ui.graphics.Color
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
fun Confirmar(titulo: String, texto: String, sim: String, nao: String, aoNegar: () -> Unit, fechaFora: Boolean = true, aoConfirmar: () -> Unit) = AlertDialog(
    onDismissRequest = { if (fechaFora) aoNegar() }, title = { Text(titulo) }, text = { Text(texto) },
    confirmButton = { TextButton(aoConfirmar) { Text(sim) } }, dismissButton = { TextButton(aoNegar) { Text(nao) } },
)

/** Escolha direta da situação, sem abrir o WhatsApp. */
@Composable
fun MudarSituacao(quantas: Int, fechar: () -> Unit, escolher: (Situacao, String) -> Unit) {
    val context = LocalContext.current
    val equipes = remember { Ajustes(context).equipes }
    AlertDialog(
        onDismissRequest = fechar, title = { Text(if (quantas == 1) "Mudar situação" else "Mudar situação de $quantas OS") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), Arrangement.spacedBy(4.dp)) {
                Text("Nada é enviado no WhatsApp.", style = MaterialTheme.typography.bodyMedium)
                for (e in equipes) OutlinedButton({ escolher(Situacao.DESPACHADA, e.nome) }, Modifier.fillMaxWidth()) { Text("Em campo com ${e.nome}") }
                for ((s, n) in listOf(Situacao.CONCLUIDA to "Concluída", Situacao.CANCELADA to "Cancelada", Situacao.NOVA to "Voltar para Novas"))
                    OutlinedButton({ escolher(s, "") }, Modifier.fillMaxWidth()) { Text(n) }
            }
        },
        confirmButton = { TextButton(fechar) { Text("Fechar") } },
    )
}

@Composable
fun TelaOrdem(id: Long, voltar: () -> Unit, editar: () -> Unit, verEquipes: () -> Unit, despachar: (Ordem, Equipe) -> Unit) {
    val context = LocalContext.current
    val banco = Banco.de(context)
    val dados by doBanco<Pair<Ordem, List<Evento>>?>(id, null) { b -> b.ordem(id)?.let { it to b.eventos(id) } }
    var mudando by rememberSaveable { mutableStateOf(false) }
    var cancelando by rememberSaveable { mutableStateOf(false) }
    var excluindo by rememberSaveable { mutableStateOf(false) }
    val (o, eventos) = dados ?: return
    val agora by agoraMesmo()
    val equipes = remember { Ajustes(context).equipes }
    val sugestoes by doBanco<List<Sugestao>?>(o, null) { b -> sugerirEquipes(o, equipes, b.ordens(), Mapa.de(context)) }

    TelaBase(o.titulo, voltar, {
        IconButton(editar) { Icon(Icons.Default.Edit, "Editar") }
        IconButton({ excluindo = true }) { Icon(Icons.Default.Delete, "Excluir") }
    }) {
        Text(o.situacao.nome + if (o.equipe.isNotBlank()) " · ${o.equipe}" else "", color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold)
        LinhaDeTempos(o, agora)
        if (o.simulada) Aviso(Icons.Default.Info, "Simulação: não é uma ocorrência real.")
        if (o.situacao == Situacao.CONFERIR) Aviso(Icons.Default.Warning, o.alerta.ifBlank { "Confira os dados antes de despachar." })
        Campo("Prioridade", o.prioridade, if (o.ordemDePrioridade < 2) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface)
        Campo("Tipo de ocorrência", o.tipo)
        if (o.endereco.isNotBlank()) {
            SelectionContainer { Text(o.enderecoCompleto, style = MaterialTheme.typography.headlineSmall) }
            FilledTonalButton({ context.abrirMapa(o) }) { Icon(Icons.Default.Map, null); Spacer(Modifier.width(8.dp)); Text("Ver no mapa") }
        }
        Campo("Nome", o.cliente)
        Campo("Telefone", o.telefone)
        if (o.telefone.any { it.isDigit() }) FilledTonalButton({ context.ligar(o.telefone) }) { Icon(Icons.Default.Call, null); Spacer(Modifier.width(8.dp)); Text("Ligar") }
        Campo("Descrição", o.servico)
        Campo("Data", o.data)
        if (o.numero.isNotBlank()) TextButton({ context.copiar(o.numero, "Protocolo copiado. Use na busca do grupo.") }) { Text("Copiar protocolo") }
        Campo("Protocolo Turbina 156", o.protocolo156)

        when (o.situacao) {
            Situacao.CONFERIR -> {
                Button(editar, Modifier.fillMaxWidth()) { Text("Conferir e cadastrar como OS") }
                OutlinedButton({ excluindo = true }, Modifier.fillMaxWidth()) { Text("Não é OS, descartar") }
            }
            Situacao.NOVA, Situacao.DESPACHADA -> {
                if (o.situacao == Situacao.DESPACHADA)
                    Button({ banco.mudar(listOf(id), Situacao.CONCLUIDA) }, Modifier.fillMaxWidth()) {
                        Icon(Icons.Default.Check, null); Spacer(Modifier.width(8.dp)); Text("Marcar como concluída")
                    }
                Secao(if (o.situacao == Situacao.NOVA) "Despachar para" else "Enviar de novo ou trocar de equipe")
                val lista = sugestoes ?: equipes.map { Sugestao(it, null, false, "", 0) }
                val comDistancia = lista.any { it.km != null }
                if (sugestoes != null) Text(
                    if (comDistancia) "Da mais próxima para a mais distante, em linha reta, a partir da última OS despachada para cada equipe." else "Ainda não sei quem está mais perto: não localizei o endereço ou falta a posição das equipes.",
                    style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                lista.forEachIndexed { i, s ->
                    val e = s.equipe
                    val enviar = { despachar(o, e) }
                    val conteudo: @Composable RowScope.() -> Unit = {
                        Column(Modifier.weight(1f).padding(vertical = 4.dp)) {
                            Text(e.nome + if (i == 0 && s.km != null) " · mais próxima" else "", style = MaterialTheme.typography.titleMedium)
                            val detalhe = if (sugestoes == null) "" else listOf(
                                s.km?.let { (if (s.exato) "" else "cerca de ") + distancia(it) }.orEmpty(), s.motivo.ifEmpty { "posição desconhecida" },
                                if (s.emCampo == 0) "livre" else "${s.emCampo} em campo",
                            ).filter { it.isNotEmpty() }.joinToString(" · ")
                            if (detalhe.isNotEmpty()) Text(detalhe, style = MaterialTheme.typography.bodySmall)
                        }
                        Icon(Icons.AutoMirrored.Filled.Send, null)
                    }
                    if (o.situacao == Situacao.NOVA && (i == 0 || !comDistancia)) Button(enviar, Modifier.fillMaxWidth().heightIn(min = 52.dp), content = conteudo)
                    else OutlinedButton(enviar, Modifier.fillMaxWidth(), content = conteudo)
                }
                TextButton(verEquipes) { Text("Ver equipes e informar posição") }
                TextButton({ mudando = true }) { Text("Mudar situação sem enviar") }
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

    if (mudando) MudarSituacao(1, { mudando = false }) { s, equipe -> banco.mudar(listOf(id), s, equipe); mudando = false }
    if (cancelando) Confirmar("Cancelar esta OS?", "Ela vai para a aba Canceladas e pode ser reaberta. A equipe não é avisada.", "Cancelar OS", "Voltar", { cancelando = false }) {
        banco.mudar(listOf(id), Situacao.CANCELADA); cancelando = false
    }
    if (excluindo) Confirmar("Excluir ${o.titulo}?", "Ela e o histórico saem do aplicativo e não voltam. No WhatsApp nada muda.", "Excluir", "Voltar", { excluindo = false }) {
        excluindo = false; banco.excluir(listOf(id)); voltar()
    }
}

@Composable
private fun Campo(nome: String, valor: String, cor: Color = MaterialTheme.colorScheme.onSurface) {
    if (valor.isNotBlank()) Column {
        Text(nome, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        SelectionContainer { Text(valor, style = MaterialTheme.typography.bodyLarge, color = cor) }
    }
}

/** Campos do formulário, na ordem do modelo. */
private fun Ordem.emCampos() = listOf(prioridade, data, tipo, numero, protocolo156, cliente, telefone, endereco, bairro, servico, mensagem)

@Composable
fun TelaEditar(id: Long, rascunho: String, voltar: () -> Unit, salvo: (Long) -> Unit) {
    val context = LocalContext.current
    val banco = Banco.de(context)
    val base = remember { if (id != 0L) banco.ordem(id) ?: Ordem() else Ordem(mensagem = rascunho).let { if (rascunho.isBlank()) it else it.com(Leitor.ler(rascunho)) } }
    var c by rememberSaveable { mutableStateOf(base.emCampos()) }
    var cidade by rememberSaveable { mutableStateOf(base.cidade) }
    var erro by rememberSaveable { mutableStateOf("") }
    var repetida by rememberSaveable { mutableStateOf(false) }
    var fora by rememberSaveable { mutableStateOf(false) }
    val conferindo = base.situacao == Situacao.CONFERIR && id != 0L
    val cidadeAtual = if (cidade != PORTO_ALEGRE) cidade else Leitor.ler("End: ${c[7]}").cidade
    val salvar = {
        val t = c.map { it.trim() }
        val o = base.copy(
            situacao = if (base.situacao == Situacao.CONFERIR) Situacao.NOVA else base.situacao, prioridade = t[0], data = t[1], tipo = t[2], numero = t[3], protocolo156 = t[4],
            cliente = t[5], telefone = t[6], endereco = t[7], bairro = t[8], servico = t[9], mensagem = t[10], cidade = PORTO_ALEGRE, alerta = "",
        )
        salvo(banco.salvar(o, if (id == 0L) "Cadastrada manualmente" else if (conferindo) "Conferida e cadastrada" else "Dados editados"))
    }
    val conferirRepetida = { if (banco.repetida(c[3], c[4], id) != null) repetida = true else salvar() }

    TelaBase(if (id == 0L) "Nova OS" else if (conferindo) "Conferir dados" else "Editar OS", voltar) {
        if (id == 0L) OutlinedButton({
            val texto = context.getSystemService(ClipboardManager::class.java).primaryClip?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.coerceToText(context)?.toString().orEmpty()
            if (texto.isBlank()) erro = "Copie a mensagem no WhatsApp primeiro" else {
                val lida = Ordem(mensagem = texto).com(Leitor.ler(texto))
                c = lida.emCampos(); cidade = lida.cidade; erro = ""
            }
        }, Modifier.fillMaxWidth()) { Icon(Icons.Default.ContentPaste, null); Spacer(Modifier.width(8.dp)); Text("Colar mensagem do WhatsApp") }
        if (cidadeAtual != PORTO_ALEGRE) Aviso(Icons.Default.Warning, "O endereço parece ser de outra cidade: $cidadeAtual")

        @Composable
        fun campo(i: Int, nome: String, teclado: KeyboardType = KeyboardType.Text, linhas: Int = 1) = OutlinedTextField(
            c[i], { v -> c = c.toMutableList().also { it[i] = v }; erro = "" }, Modifier.fillMaxWidth(), label = { Text(nome) },
            keyboardOptions = KeyboardOptions(keyboardType = teclado), minLines = linhas,
        )
        campo(7, "Endereço em Porto Alegre *")
        campo(8, "Bairro")
        campo(0, "Prioridade")
        campo(2, "Tipo de ocorrência")
        campo(9, "Descrição", linhas = 3)
        campo(5, "Nome")
        campo(6, "Telefone", KeyboardType.Phone)
        campo(3, "Protocolo CAD")
        campo(4, "Protocolo Turbina 156")
        campo(1, "Data")
        if (erro.isNotEmpty()) Text(erro, color = MaterialTheme.colorScheme.error)
        Button({
            if (c[7].isBlank()) erro = "Informe o endereço" else if (cidadeAtual != PORTO_ALEGRE) fora = true else conferirRepetida()
        }, Modifier.fillMaxWidth().heightIn(min = 52.dp)) { Text("Salvar OS") }
        if (c[10].isNotBlank()) {
            Secao("Mensagem original")
            Surface(Modifier.fillMaxWidth(), MaterialTheme.shapes.medium, MaterialTheme.colorScheme.surfaceVariant) { Text(c[10], Modifier.padding(12.dp), style = MaterialTheme.typography.bodyMedium) }
        }
    }
    if (fora) Confirmar("O endereço é em Porto Alegre?", "A mensagem indica $cidadeAtual, e o atendimento é só em Porto Alegre.", "É em Porto Alegre", "Voltar", { fora = false }) { fora = false; conferirRepetida() }
    if (repetida) Confirmar("Protocolo repetido", "Já existe uma OS com este protocolo. Salvar mesmo assim?", "Salvar", "Voltar", { repetida = false }) { repetida = false; salvar() }
}
