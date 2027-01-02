package br.com.despachoos

import androidx.compose.foundation.horizontalScroll
import kotlinx.coroutines.withContext
import kotlinx.coroutines.Dispatchers
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.foundation.Image
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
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
    val enviar = remember { Ajustes(context).enviarMensagem }
    AlertDialog(
        onDismissRequest = fechar, title = { Text(if (quantas == 1) "Mudar situação" else "Mudar situação de $quantas OS") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), Arrangement.spacedBy(4.dp)) {
                if (enviar) Text("Nada é enviado no WhatsApp.", style = MaterialTheme.typography.bodyMedium)
                for (e in equipes) OutlinedButton({ escolher(Situacao.DESPACHADA, e.nome) }, Modifier.fillMaxWidth()) { Text("Despachar para ${e.nome}") }
                for ((s, n) in listOf(Situacao.CONCLUIDA to "Concluída", Situacao.CANCELADA to "Cancelada", Situacao.NOVA to "Voltar para Novas"))
                    OutlinedButton({ escolher(s, "") }, Modifier.fillMaxWidth()) { Text(n) }
            }
        },
        confirmButton = { TextButton(fechar) { Text("Fechar") } },
    )
}

private data class DadosDaOrdem(
    val ordem: Ordem, val eventos: List<Evento>, val posicao: Int?, val referencia: Boolean, val prevista: Etapa?, val sugestoes: List<Sugestao>, val liberacoes: Map<String, Liberacao>,
)

@Composable
fun TelaOrdem(id: Long, voltar: () -> Unit, editar: () -> Unit, verEquipes: () -> Unit, rota: (Int) -> Unit, despachar: (Ordem, Equipe) -> Unit) {
    val context = LocalContext.current
    val banco = Banco.de(context)
    val agora by agoraMesmo()
    val equipes = remember { Ajustes(context).equipes }
    // Tudo numa leitura só: se um pedaço chegasse depois, os botões de despacho trocariam de lugar debaixo do dedo.
    val dados by doBanco<DadosDaOrdem?>(id to agora, null) { b ->
        b.ordem(id)?.let { o ->
            val todas = b.ordens()
            DadosDaOrdem(
                o, b.eventos(id), posicoes(todas)[id], id in referencias(todas),
                if (o.situacao == Situacao.DESPACHADA) programacoes(context, todas, agora).flatMap { it.etapas }.firstOrNull { it.ordem.id == id } else null,
                sugerirEquipes(o, equipes, todas, Mapa.de(context)),
                if (o.situacao == Situacao.NOVA || o.situacao == Situacao.DESPACHADA) liberacoes(context, o, todas, agora) else emptyMap(),
            )
        }
    }
    var mudando by rememberSaveable { mutableStateOf(false) }
    var cancelando by rememberSaveable { mutableStateOf(false) }
    var excluindo by rememberSaveable { mutableStateOf(false) }
    val (o, eventos, posicao, referencia, prevista, sugestoes, livres) = dados ?: return
    val enviaMensagem = remember { Ajustes(context).enviarMensagem }
    val velocidade = remember { Ajustes(context).velocidade }
    var porLiberacao by remember { mutableStateOf(Ajustes(context).porLiberacao) }
    val juntas = remember(o.mensagem) { Leitor.separar(o.mensagem).ocorrencias.size }
    var comparando by remember { mutableStateOf<Comparacao?>(null) }
    var separando by rememberSaveable { mutableStateOf(false) }
    val chave = remember { Ajustes(context).let { if (it.usarRotas) it.chaveRotas else "" } }
    val acrescimo = remember { Ajustes(context).acrescimo }
    // Só consulta para decidir um despacho; repete apenas se algum dos pontos mudar.
    val consulta = sugestoes.takeIf { chave.isNotEmpty() && o.situacao == Situacao.NOVA }?.map { Triple(it.equipe.nome, it.de, it.para) }?.sortedBy { it.first }
    val rotas by produceState<Pair<Any, Map<String, Rota>>?>(null, consulta) { if (consulta != null) value = consulta to Rotas.calcular(sugestoes, chave) }

    TelaBase(o.titulo, voltar, {
        IconButton(editar) { Icon(Icons.Default.Edit, "Editar") }
        IconButton({ excluindo = true }) { Icon(Icons.Default.Delete, "Excluir") }
    }) {
        Text(o.situacaoNaFila(posicao) + if (o.equipe.isNotBlank()) " · ${o.equipe}" else "", color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold)
        LinhaDeTempos(o, agora, posicao)
        prevista?.let { Text(it.previsto(agora), fontWeight = FontWeight.Bold) }
        val daEquipe = equipes.indexOfFirst { it.nome == o.equipe }
        if (o.situacao == Situacao.DESPACHADA && daEquipe >= 0) FilledTonalButton({ rota(daEquipe) }) { Icon(Icons.Default.Route, null); Spacer(Modifier.width(8.dp)); Text("Rota e horários da ${o.equipe}") }
        if (referencia) {
            SeloReferencia()
            Text("A próxima OS mede a distância da ${o.equipe} a partir daqui. Um novo despacho leva a etiqueta; para trocar antes, abra outra OS da equipe.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        } else if (o.situacao == Situacao.DESPACHADA) OutlinedButton({ banco.usarComoReferencia(id) }) { Icon(Icons.Default.LocationOn, null); Spacer(Modifier.width(8.dp)); Text("Usar como referência de distância") }
        if (o.simulada) Aviso(Icons.Default.Info, "Teste: não é uma ocorrência real.")
        if (juntas > 1) {
            Aviso(Icons.Default.Warning, "Esta OS juntou $juntas ocorrências numa só. Separe para cada uma aparecer na lista.")
            Button({ separando = true }, Modifier.fillMaxWidth()) { Text("Separar em $juntas OS") }
        }
        if (o.situacao == Situacao.CONFERIR) Aviso(Icons.Default.Warning, o.alerta.ifBlank { "Confira os dados antes de despachar." })
        if (o.alta) SeloPrioridade(o) else Campo("Prioridade", o.prioridade)
        Campo("Tipo de ocorrência", o.tipo)
        if (o.emAberto) remember(o) { Ajustes(context).let { prever(o.previsao, o.tipo, it.temposPorTipo, it.tempoPadrao) } }.let { Campo("Previsão de atendimento", "${duracao(it.minutos * 60_000L)} (${it.fonte})") }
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
                Secao(if (o.situacao == Situacao.NOVA) "Despachar para" else if (enviaMensagem) "Enviar de novo ou trocar de equipe" else "Trocar de equipe")
                val porRota = rotas?.takeIf { it.first == consulta }?.second.orEmpty()
                // Espera a resposta antes de mostrar, para os botões não trocarem de lugar debaixo do dedo.
                val consultando = consulta != null && rotas?.first != consulta && sugestoes.any { it.km != null }
                if (consultando) { Text("Consultando o trânsito…"); LinearProgressIndicator(Modifier.fillMaxWidth()) }
                fun minutos(s: Sugestao) = porRota[s.equipe.nome]?.minutos ?: s.km?.let { minutosDeDeslocamento(it, velocidade, acrescimo) }
                fun percurso(s: Sugestao) = (porRota[s.equipe.nome]?.let { "${it.minutos} min · ${distancia(it.km)}" } ?: s.km?.let { "~${minutosDeDeslocamento(it, velocidade, acrescimo)} min · ~${distancia(kmPelasRuas(it, acrescimo))}" })?.let { it + if (s.exato) "" else " (endereço aproximado)" }.orEmpty()
                val lista = if (consultando) emptyList() else sugestoes.sortedBy { if (porRota.isEmpty()) 0 else minutos(it) ?: Int.MAX_VALUE }.filter { enviaMensagem || o.situacao == Situacao.NOVA || it.equipe.nome != o.equipe }
                val comDistancia = lista.any { it.km != null }
                // A comparação no mapa é sempre por distância; só os botões de despacho mudam de ordem.
                val libera = porLiberacao && livres.isNotEmpty()
                if (!consultando) Text(
                    if (libera) "Da equipe que libera antes para a que libera por último, pelo término previsto do último atendimento. Se empatar, a mais próxima." + (if (o.alta) " Prioridade alta fura a fila." else "") else if (comDistancia) (if (porRota.isNotEmpty()) "Da que chega antes para a que demora mais, pelas ruas e com o trânsito de agora (TomTom), a partir da OS de referência de cada equipe. Com ~ é estimativa." else "Da mais próxima para a mais distante, a partir da OS de referência de cada equipe. Distância estimada pelas ruas: linha reta mais $acrescimo%." + if (consulta != null) " O serviço de rotas não respondeu." else "") + if (o.alta) " Prioridade alta fura a fila." else "" else "Ainda não sei quem está mais perto: não localizei o endereço ou falta a posição das equipes.",
                    style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                val destino = lista.firstNotNullOfOrNull { it.para }
                if (comDistancia && destino != null) {
                    OutlinedButton({ comparando = Comparacao(destino, lista.map { Trajeto(it.equipe.nome, it.de, if (it.de == null) "" else it.origem, percurso(it)) }) }, Modifier.fillMaxWidth()) {
                        Icon(Icons.Default.Map, null); Spacer(Modifier.width(8.dp)); Text("Comparar trajetos no mapa")
                    }
                    BotaoTodosNoMaps(lista.filter { it.de != null }.map { it.origem }, o)
                }
                if (livres.isNotEmpty() && !consultando) Row(Modifier.horizontalScroll(rememberScrollState()), Arrangement.spacedBy(8.dp)) {
                    for ((v, nome) in listOf(false to "Mais próxima", true to "Libera antes")) FilterChip(porLiberacao == v, { porLiberacao = v; Ajustes(context).porLiberacao = v }, { Text(nome) })
                }
                val ordenada = if (libera) lista.sortedWith(compareBy({ livres[it.equipe.nome]?.livreEm ?: Long.MAX_VALUE }, { minutos(it) ?: Int.MAX_VALUE })) else lista
                ordenada.forEachIndexed { i, s ->
                    val e = s.equipe
                    val enviar = { despachar(o, e) }
                    val conteudo: @Composable RowScope.() -> Unit = {
                        Column(Modifier.weight(1f).padding(vertical = 4.dp)) {
                            Text(e.nome + if (i == 0 && libera) " · libera antes" else if (i == 0 && s.km != null) (if (porRota.isNotEmpty()) " · chega antes" else " · mais próxima") else "", style = MaterialTheme.typography.titleMedium)
                            val detalhe = listOf(
                                percurso(s), s.motivo.ifEmpty { "posição desconhecida" },
                                if (o.situacao == Situacao.DESPACHADA && o.equipe == e.nome) "equipe atual" else if (s.abertas == 0) "livre" else "entra como aguardando ${s.entra}" + if (s.entra < s.abertas) ", na frente de ${s.abertas - s.entra}" else "",
                            ).filter { it.isNotEmpty() }.joinToString(" · ")
                            if (detalhe.isNotEmpty()) Text(detalhe, style = MaterialTheme.typography.bodySmall)
                            livres[e.nome]?.takeIf { o.equipe != e.nome || o.situacao == Situacao.NOVA }?.let {
                                Text((if (it.livre) "Livre agora" else "Libera às ${horaPrevista(it.livreEm, agora)}") + " · começaria esta às ${horaPrevista(it.inicio, agora)}", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                            }
                        }
                        Icon(if (enviaMensagem) Icons.AutoMirrored.Filled.Send else Icons.AutoMirrored.Filled.ArrowForward, null)
                    }
                    if (o.situacao == Situacao.NOVA && (i == 0 || !comDistancia && !libera)) Button(enviar, Modifier.fillMaxWidth().heightIn(min = 52.dp), content = conteudo)
                    else OutlinedButton(enviar, Modifier.fillMaxWidth(), content = conteudo)
                    if (s.origem.isNotEmpty() && o.endereco.isNotBlank()) TextButton({ context.abrirTrajeto(s.origem, o) }) {
                        Icon(Icons.Default.Directions, null); Spacer(Modifier.width(8.dp)); Text("Ver trajeto da ${e.nome}")
                    }
                }
                TextButton(verEquipes) { Text("Ver equipes e informar posição") }
                TextButton({ mudando = true }) { Text(if (enviaMensagem) "Mudar situação sem enviar" else "Mudar situação") }
                TextButton({ cancelando = true }) { Text("Cancelar OS") }
            }
            Situacao.CONCLUIDA, Situacao.CANCELADA ->
                OutlinedButton({
                    banco.mudar(listOf(id), if (o.equipe.isBlank()) Situacao.NOVA else Situacao.DESPACHADA, o.equipe)
                }, Modifier.fillMaxWidth()) { Text(if (o.equipe.isBlank()) "Reabrir OS" else "Reabrir OS na fila da ${o.equipe}") }
        }

        Secao("Histórico")
        for (e in eventos) Text("${dataHora(e.quando)}  ${e.texto}", style = MaterialTheme.typography.bodyMedium)
        if (o.mensagem.isNotBlank()) {
            Secao("Mensagem original")
            Text(listOf(if (o.simulada) "Teste" else o.remetente, dataHora(o.criadaEm)).filter { it.isNotBlank() }.joinToString(" · "), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Surface(Modifier.fillMaxWidth(), MaterialTheme.shapes.medium, MaterialTheme.colorScheme.surfaceVariant) {
                SelectionContainer { Text(o.mensagem, Modifier.padding(12.dp)) }
            }
        }
    }

    if (mudando) MudarSituacao(1, { mudando = false }) { s, equipe -> banco.mudar(listOf(id), s, equipe); mudando = false }
    comparando?.let { TelaComparar(o, it) { comparando = null } }
    if (separando) Confirmar("Separar em $juntas OS?", "Esta fica só com a própria ocorrência, relida da mensagem original. As outras entram na lista, menos as que já estão no app. O que não parecer ocorrência fica no histórico desta.", "Separar", "Voltar", { separando = false }) {
        val n = banco.separar(id, Ajustes(context).grupo); separando = false
        android.widget.Toast.makeText(context, if (n == 0) "Separada. As outras já estavam no app." else "Separada. Entraram mais $n OS.", android.widget.Toast.LENGTH_LONG).show()
    }
    if (cancelando) Confirmar("Cancelar esta OS?", "Ela vai para a aba Canceladas e pode ser reaberta. A equipe não é avisada.", "Cancelar OS", "Voltar", { cancelando = false }) {
        banco.mudar(listOf(id), Situacao.CANCELADA); cancelando = false
    }
    if (excluindo) Confirmar("Excluir ${o.titulo}?", "Ela e o histórico saem do aplicativo e não voltam. No WhatsApp nada muda.", "Excluir", "Voltar", { excluindo = false }) {
        excluindo = false; banco.excluir(listOf(id)); voltar()
    }
}

/** Só com duas ou mais equipes; com uma, o "Ver trajeto" dela já basta. */
@Composable
private fun BotaoTodosNoMaps(origens: List<String>, o: Ordem) {
    val context = LocalContext.current
    if (origens.size > 1) OutlinedButton({ context.abrirTodosTrajetos(origens, o) }, Modifier.fillMaxWidth()) {
        Icon(Icons.Default.Directions, null); Spacer(Modifier.width(8.dp)); Text("Ver trajeto de todas no Google Maps")
    }
}

private class Comparacao(val destino: Lugar, val trajetos: List<Trajeto>)

/** Todas as equipes num mapa só, da mais próxima para a mais distante. */
@Composable
private fun TelaComparar(o: Ordem, c: Comparacao, fechar: () -> Unit) {
    val context = LocalContext.current
    val imagem by produceState<android.graphics.Bitmap?>(null, c) { value = withContext(Dispatchers.Default) { desenharTrajetos(c.destino, o.enderecoCompleto, c.trajetos, Mapa.de(context)) } }
    Dialog(fechar, DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(Modifier.fillMaxSize()) {
            TelaBase("Comparar trajetos", fechar) {
                val b = imagem
                if (b == null) { Text("Desenhando…"); LinearProgressIndicator(Modifier.fillMaxWidth()) }
                else Image(b.asImageBitmap(), "Mapa com a OS e as equipes", Modifier.fillMaxWidth(), contentScale = ContentScale.FillWidth)
                Text("As linhas são retas, só para comparar. Toque numa equipe para ver o caminho pelas ruas no Google Maps.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                BotaoTodosNoMaps(c.trajetos.filter { it.de != null }.map { it.origem }, o)
                c.trajetos.forEachIndexed { i, t ->
                    OutlinedButton({ context.abrirTrajeto(t.origem, o) }, Modifier.fillMaxWidth(), enabled = t.de != null) {
                        Column(Modifier.weight(1f).padding(vertical = 4.dp)) {
                            Text((if (t.de != null) "${i + 1}. " else "") + t.nome, style = MaterialTheme.typography.titleMedium)
                            if (t.detalhe.isNotEmpty()) Text(t.detalhe, style = MaterialTheme.typography.bodySmall)
                        }
                        if (t.de != null) Icon(Icons.Default.Directions, null)
                    }
                }
                if (b != null) TextButton({ context.compartilharMapa(b, "trajetos-das-equipes") }) { Icon(Icons.Default.Share, null); Spacer(Modifier.width(8.dp)); Text("Compartilhar mapa") }
            }
        }
    }
}

@Composable
private fun Campo(nome: String, valor: String, cor: Color = MaterialTheme.colorScheme.onSurface) {
    if (valor.isNotBlank()) Column {
        Text(nome, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        SelectionContainer { Text(valor, style = MaterialTheme.typography.bodyLarge, color = cor) }
    }
}

/** Lista para mudar a situação ao editar; só vale depois de salvar. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun EscolherSituacao(o: Ordem, escolhida: String?, escolher: (String?) -> Unit) {
    val context = LocalContext.current
    val atual = remember { o.situacaoNaFila(posicoes(Banco.de(context).ordens())[o.id]) + if (o.equipe.isNotBlank()) " · ${o.equipe}" else "" }
    val opcoes = remember {
        buildList<Pair<String?, String>> {
            add(null to atual)
            if (o.situacao != Situacao.CONCLUIDA) add("CONCLUIDA|" to "Concluída")
            for (e in Ajustes(context).equipes) if (o.situacao != Situacao.DESPACHADA || o.equipe != e.nome) add("DESPACHADA|${e.nome}" to "Despachar para ${e.nome}")
            if (o.situacao != Situacao.NOVA) add("NOVA|" to "Voltar para Novas")
            if (o.situacao != Situacao.CANCELADA) add("CANCELADA|" to "Cancelada")
        }
    }
    var aberta by remember { mutableStateOf(false) }
    ExposedDropdownMenuBox(aberta, { aberta = it }) {
        OutlinedTextField(
            opcoes.first { it.first == escolhida }.second, {}, Modifier.fillMaxWidth().menuAnchor(MenuAnchorType.PrimaryNotEditable), readOnly = true, singleLine = true,
            label = { Text("Situação") }, trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(aberta) },
            supportingText = if (escolhida == null) null else ({ Text("Muda ao tocar em Salvar." + if (o.situacao == Situacao.DESPACHADA) " A fila da ${o.equipe} anda." else "") }),
        )
        ExposedDropdownMenu(aberta, { aberta = false }) {
            for ((valor, nome) in opcoes) DropdownMenuItem({ Text(nome) }, { escolher(valor); aberta = false })
        }
    }
}

/** Campos do formulário, na ordem do modelo. */
private fun Ordem.emCampos() = listOf(prioridade, data, tipo, numero, protocolo156, cliente, telefone, endereco, bairro, servico, mensagem, if (previsao > 0) "$previsao" else "")

@Composable
fun TelaEditar(id: Long, rascunho: String, voltar: () -> Unit, salvo: (Long) -> Unit) {
    val context = LocalContext.current
    val banco = Banco.de(context)
    var varias by remember { mutableStateOf(if (id == 0L) Leitor.separar(rascunho).takeIf { it.ocorrencias.size > 1 } else null) }
    fun lida(t: String) = (Leitor.separar(t).ocorrencias.singleOrNull()?.texto ?: t).let { Ordem(mensagem = it).com(Leitor.ler(it)) }
    val base = remember { if (id != 0L) banco.ordem(id) ?: Ordem() else if (rascunho.isBlank() || varias != null) Ordem() else lida(rascunho) }
    var c by rememberSaveable { mutableStateOf(base.emCampos()) }
    var cidade by rememberSaveable { mutableStateOf(base.cidade) }
    var situacao by rememberSaveable { mutableStateOf<String?>(null) } // "SITUACAO|equipe"; nulo: não muda
    var erro by rememberSaveable { mutableStateOf("") }
    var repetida by rememberSaveable { mutableStateOf(false) }
    var fora by rememberSaveable { mutableStateOf(false) }
    val conferindo = base.situacao == Situacao.CONFERIR && id != 0L
    val cidadeAtual = if (cidade != PORTO_ALEGRE) cidade else Leitor.ler("End: ${c[7]}").cidade
    val salvar = {
        val t = c.map { it.trim() }
        val o = base.copy(
            situacao = if (base.situacao == Situacao.CONFERIR) Situacao.NOVA else base.situacao, prioridade = t[0], data = t[1], tipo = t[2], numero = t[3], protocolo156 = t[4],
            cliente = t[5], telefone = t[6], endereco = t[7], bairro = t[8], servico = t[9], mensagem = t[10], previsao = t[11].toIntOrNull() ?: 0, cidade = PORTO_ALEGRE, alerta = "",
        )
        val gravada = banco.salvar(o, if (id == 0L) "Cadastrada manualmente" else if (conferindo) "Conferida e cadastrada" else "Dados editados")
        situacao?.split('|', limit = 2)?.let { (s, e) -> banco.mudar(listOf(gravada), Situacao.valueOf(s), e) }
        salvo(gravada)
    }
    val conferirRepetida = { if (banco.repetida(c[3], c[4], id) != null) repetida = true else salvar() }

    val tentar = { if (c[7].isBlank()) erro = "Informe o endereço" else if (cidadeAtual != PORTO_ALEGRE) fora = true else conferirRepetida() }

    TelaBase(if (id == 0L) "Nova OS" else if (conferindo) "Conferir dados" else "Editar OS", voltar, { TextButton(tentar) { Text("Salvar") } }) {
        if (id == 0L) OutlinedButton({
            val texto = context.getSystemService(ClipboardManager::class.java).primaryClip?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.coerceToText(context)?.toString().orEmpty()
            if (texto.isBlank()) erro = "Copie a mensagem no WhatsApp primeiro" else {
                erro = ""
                varias = Leitor.separar(texto).takeIf { it.ocorrencias.size > 1 }
                if (varias == null) lida(texto).let { c = it.emCampos(); cidade = it.cidade }
            }
        }, Modifier.fillMaxWidth()) { Icon(Icons.Default.ContentPaste, null); Spacer(Modifier.width(8.dp)); Text("Colar mensagem do WhatsApp") }
        if (cidadeAtual != PORTO_ALEGRE) Aviso(Icons.Default.Warning, "O endereço parece ser de outra cidade: $cidadeAtual")

        @Composable
        fun campo(i: Int, nome: String, teclado: KeyboardType = KeyboardType.Text, linhas: Int = 1) = OutlinedTextField(
            c[i], { v -> c = c.toMutableList().also { it[i] = v }; erro = "" }, Modifier.fillMaxWidth(), label = { Text(nome) },
            keyboardOptions = KeyboardOptions(keyboardType = teclado), minLines = linhas,
        )
        if (id != 0L && !conferindo) EscolherSituacao(base, situacao) { situacao = it }
        campo(7, "Endereço em Porto Alegre *")
        if (erro.isNotEmpty()) Text(erro, color = MaterialTheme.colorScheme.error)
        campo(8, "Bairro")
        campo(0, "Prioridade")
        campo(2, "Tipo de ocorrência")
        val doTipo = remember(c[2]) { Ajustes(context).let { prever(0, c[2], it.temposPorTipo, it.tempoPadrao) } }
        OutlinedTextField(
            c[11], { v -> c = c.toMutableList().also { it[11] = v.filter(Char::isDigit).take(4) } }, Modifier.fillMaxWidth(), singleLine = true, label = { Text("Previsão de atendimento (min)") },
            supportingText = { Text("Vazio: ${duracao(doTipo.minutos * 60_000L)}, ${doTipo.fonte}.") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
        )
        campo(9, "Descrição", linhas = 3)
        campo(5, "Nome")
        campo(6, "Telefone", KeyboardType.Phone)
        campo(3, "Protocolo CAD")
        campo(4, "Protocolo Turbina 156")
        campo(1, "Data")
        Button(tentar, Modifier.fillMaxWidth().heightIn(min = 52.dp)) { Text("Salvar OS") }
        if (c[10].isNotBlank()) {
            Secao("Mensagem original")
            Surface(Modifier.fillMaxWidth(), MaterialTheme.shapes.medium, MaterialTheme.colorScheme.surfaceVariant) { Text(c[10], Modifier.padding(12.dp), style = MaterialTheme.typography.bodyMedium) }
        }
    }
    varias?.let { v ->
        val lidas = remember(v) { val k = banco.conhecidas(); v.ocorrencias.map { p -> Leitor.ler(p.texto).let { it to k.tem(it.numero, it.protocolo156, p.texto) } } }
        val novas = lidas.count { !it.second }
        Confirmar(
            "Encontrei ${lidas.size} ocorrências",
            lidas.take(8).joinToString("\n\n") { (l, ja) -> listOf(l.numero, l.endereco.ifEmpty { "sem endereço" }).filter { it.isNotEmpty() }.joinToString("\n") + if (ja) "\n(já está no app)" else "" } +
                (if (lidas.size > 8) "\n\ne mais ${lidas.size - 8}" else "") + if (v.ignoradas.isNotEmpty()) "\n\nTrechos que não são ocorrência, ignorados: ${v.ignoradas.size}" else "",
            if (novas > 0) "Cadastrar $novas" else "Fechar", "Cancelar", { varias = null }, fechaFora = false,
        ) {
            val n = banco.colar(Ajustes(context).grupo, v.ocorrencias); varias = null
            android.widget.Toast.makeText(context, if (n == 1) "1 OS cadastrada" else "$n OS cadastradas", android.widget.Toast.LENGTH_LONG).show()
            voltar()
        }
    }
    if (fora) Confirmar("O endereço é em Porto Alegre?", "A mensagem indica $cidadeAtual, e o atendimento é só em Porto Alegre.", "É em Porto Alegre", "Voltar", { fora = false }) { fora = false; conferirRepetida() }
    if (repetida) Confirmar("Protocolo repetido", "Já existe uma OS com este protocolo. Salvar mesmo assim?", "Salvar", "Voltar", { repetida = false }) { repetida = false; salvar() }
}
