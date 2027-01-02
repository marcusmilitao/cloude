package br.com.despachoos

import android.Manifest
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts.RequestPermission
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.IntentCompat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class MainActivity : ComponentActivity() {
    /** Texto recebido pelo "Compartilhar" do WhatsApp, à espera de virar OS. */
    private val compartilhado = mutableStateOf<String?>(null)
    /** Conversa exportada do WhatsApp direto para o app. */
    private val conversa = mutableStateOf<Uri?>(null)
    /** OS do aviso em que a pessoa tocou. */
    private val avisada = mutableStateOf<Long?>(null)
    private val pedirAviso = registerForActivityResult(RequestPermission()) {}

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        if (savedInstanceState == null) receber(intent)
        setContent { Tema { App(compartilhado.value, conversa.value, avisada.value) { compartilhado.value = null; conversa.value = null; avisada.value = null } } }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        receber(intent)
    }

    private val fila = Handler(Looper.getMainLooper())

    override fun onResume() {
        super.onResume()
        Vigia.agendar(this)
        Avisos.limpar(this)
        val ajustes = Ajustes(this)
        if (BuildConfig.LEITURA && Build.VERSION.SDK_INT >= 33 && ajustes.avisarNova && !ajustes.pediuAviso && GroupListener.permitido(this) && !Avisos.permitido(this)) {
            ajustes.pediuAviso = true; pedirAviso.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
        if (GroupListener.ligado.value) GroupListener.verificar(this)
        else fila.postDelayed({ GroupListener.verificar(applicationContext) }, GroupListener.TOLERANCIA)
    }

    override fun onPause() { fila.removeCallbacksAndMessages(null); super.onPause() }

    private fun receber(i: Intent) {
        i.getLongExtra(Avisos.ORDEM, 0).let { if (it != 0L && Banco.de(this).ordem(it) != null) avisada.value = it }
        if (i.action == Intent.ACTION_SEND || i.action == Intent.ACTION_SEND_MULTIPLE) {
            val arquivo = IntentCompat.getParcelableExtra(i, Intent.EXTRA_STREAM, Uri::class.java)
                ?: IntentCompat.getParcelableArrayListExtra(i, Intent.EXTRA_STREAM, Uri::class.java)?.firstOrNull()
            if (arquivo != null) { conversa.value = arquivo; return }
        }
        if (i.action == Intent.ACTION_SEND) i.getStringExtra(Intent.EXTRA_TEXT)?.takeIf { it.isNotBlank() }?.let { compartilhado.value = it }
    }
}

private val claro = lightColorScheme(
    primary = Color(0xFF0B4F6C), onPrimary = Color.White, primaryContainer = Color(0xFFD2E9F3), onPrimaryContainer = Color(0xFF062C3D),
    secondaryContainer = Color(0xFFDCE9EF), onSecondaryContainer = Color(0xFF12323F),
    background = Color(0xFFF4F7F9), onBackground = Color(0xFF17232A), surface = Color(0xFFF4F7F9), onSurface = Color(0xFF17232A),
    surfaceVariant = Color(0xFFE3EAEE), onSurfaceVariant = Color(0xFF47575F), surfaceContainerLow = Color.White, surfaceContainer = Color.White,
    surfaceContainerHigh = Color.White, surfaceContainerHighest = Color(0xFFE9EFF2),
    tertiaryContainer = Color(0xFFFFE3C2), onTertiaryContainer = Color(0xFF5A3200), outline = Color(0xFF76868E), outlineVariant = Color(0xFFCAD5DA),
)
private val escuro = darkColorScheme(
    primary = Color(0xFF8FCDE6), onPrimary = Color(0xFF00344A), primaryContainer = Color(0xFF0B4F6C), onPrimaryContainer = Color(0xFFD2E9F3),
    secondaryContainer = Color(0xFF2A4754), onSecondaryContainer = Color(0xFFD5E7EF),
    background = Color(0xFF0F171B), surface = Color(0xFF0F171B), surfaceContainerLow = Color(0xFF192328), surfaceContainer = Color(0xFF192328),
    surfaceContainerHigh = Color(0xFF202C32), tertiaryContainer = Color(0xFF5A3A12), onTertiaryContainer = Color(0xFFFFDDB3),
)

@Composable
fun Tema(conteudo: @Composable () -> Unit) = MaterialTheme(if (isSystemInDarkTheme()) escuro else claro, content = conteudo)

/** Recarrega do banco sempre que algo é gravado, inclusive pela leitura do grupo. */
@Composable
fun <T> doBanco(chave: Any?, inicial: T, ler: (Banco) -> T): State<T> {
    val banco = Banco.de(LocalContext.current)
    val versao by banco.versao.collectAsState()
    return produceState(inicial, chave, versao) { value = withContext(Dispatchers.IO) { ler(banco) } }
}

@Composable
fun App(compartilhado: String?, conversa: Uri?, avisada: Long?, consumido: () -> Unit) {
    // Cada tela é "nome" ou "nome/id"; a última é a visível.
    var pilha by rememberSaveable { mutableStateOf(listOf("inicio")) }
    var rascunho by rememberSaveable { mutableStateOf("") }
    val abrir = { t: String -> pilha = pilha + t }
    val voltar = { if (pilha.size > 1) pilha = pilha.dropLast(1) }

    LaunchedEffect(compartilhado) {
        if (compartilhado != null) { rascunho = compartilhado; pilha = listOf("inicio", "nova"); consumido() }
    }
    var arquivo by rememberSaveable { mutableStateOf<Uri?>(null) }
    LaunchedEffect(conversa) {
        if (conversa != null) { arquivo = conversa; pilha = listOf("inicio", "recuperar"); consumido() }
    }
    LaunchedEffect(avisada) {
        if (avisada != null) { pilha = listOf("inicio", "ordem/$avisada"); consumido() }
    }
    BackHandler(pilha.size > 1) { voltar() }

    val context = LocalContext.current
    val ajustes = remember { Ajustes(context) }
    var pendente by remember { mutableStateOf(ajustes.pendente) }
    val entregar = { ordem: Long, equipe: String ->
        val banco = Banco.de(context)
        val n = banco.mudar(listOf(ordem), Situacao.DESPACHADA, equipe)
        Toast.makeText(context, if (n == 1) "$equipe: ${banco.ordem(ordem)?.situacaoNaFila(posicoes(banco.ordens())[ordem])}" else "A situação da OS não mudou", Toast.LENGTH_LONG).show()
    }
    val despachar = { o: Ordem, e: Equipe ->
        if (!ajustes.enviarMensagem) entregar(o.id, e.nome) else {
            ajustes.pendente = Pendente(o.id, e.nome)
            if (!context.enviarParaEquipe(o, e)) ajustes.pendente = null
            pendente = ajustes.pendente
        }
    }

    val tela = pilha.last()
    val id = tela.substringAfter('/', "0").toLong()
    key(tela, if (tela == "nova") rascunho else if (tela == "recuperar") arquivo else "") {
        when (tela.substringBefore('/')) {
            "nova" -> TelaEditar(0, rascunho, voltar) { pilha = listOf("inicio", "ordem/$it") }
            "editar" -> TelaEditar(id, "", voltar) { voltar() }
            "ordem" -> TelaOrdem(id, voltar, { abrir("editar/$id") }, { abrir("equipes") }, { abrir("rota/$it") }, despachar)
            "ajustes" -> TelaAjustes(voltar) { arquivo = null; abrir(it) }
            "equipes" -> TelaEquipes(voltar, { abrir("rota/$it") }) { abrir("ordem/$it") }
            "rota" -> TelaRota(id.toInt(), voltar) { abrir("ordem/$it") }
            "tempos" -> TelaTempos(voltar)
            "simular" -> TelaSimular(voltar) { abrir("ordem/$it") }
            "recuperar" -> TelaRecuperar(arquivo, voltar)
            else -> TelaInicio({ abrir("ordem/$it") }, { rascunho = ""; abrir("nova") }, { abrir("ajustes") }, { abrir("equipes") }, { abrir("rota/$it") })
        }
    }
    pendente?.let { p ->
        val banco = Banco.de(context)
        val o = remember(p) { banco.ordem(p.ordem) }
        val fechar = { ajustes.pendente = null; pendente = null }
        if (o == null) LaunchedEffect(p) { fechar() }
        else Confirmar(
            "Você enviou a OS?", "${o.titulo}\n${o.endereco}\n\nConfirme só se a mensagem para ${p.equipe} saiu no WhatsApp.", "Sim, enviei", "Não enviei", fechar, fechaFora = false,
        ) {
            entregar(p.ordem, p.equipe)
            fechar()
        }
    }
}
