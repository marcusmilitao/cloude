package br.com.acordazumbi

import android.annotation.SuppressLint
import android.app.AlertDialog
import android.content.ActivityNotFoundException
import android.content.Intent
import android.graphics.Typeface
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.text.InputType
import android.view.Gravity
import android.view.View
import android.webkit.WebView
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import br.com.acordazumbi.core.*
import java.util.UUID
import kotlin.concurrent.thread

private val main = Handler(Looper.getMainLooper())

/** Aplica o resultado ao perfil e devolve o que foi conquistado, para mostrar na tela. */
private fun MainActivity.reward(player: Player, result: StageResult): List<String> {
    val u = player.progress.apply(result)
    store.save()
    return u.awards.map { it.label } + u.blades.map { "Nova: ${it.label}" }
}

/** O jogo hospedado neste celular. Vive enquanto a tela de conexão estiver na pilha. */
class Host(private val app: MainActivity) : SessionListener {
    val player = app.store.player
    private val token = UUID.randomUUID().toString()
    val session = Session({ name -> runCatching { app.assets.open(name).use { it.readBytes() } }.getOrNull() }, this)
    val page get() = "http://127.0.0.1:${session.port}/#embed=$token"
    var onChange: () -> Unit = {}
    var fresh = listOf<String>(); private set
    private var closed = false
    private var dialog: AlertDialog? = null
    private val waiting = ArrayDeque<JoinRequest>()

    init {
        session.trust(token)
        session.setHost(app.store.profile(player), player.progress.stars)
        app.holdWifi(true)
    }

    override fun onMode(mode: Mode) = ui {
        if (mode == Mode.READY) fresh = emptyList()
        onChange()
    }
    override fun onPeers() = ui { onChange() }
    override fun recenter() = app.sensor.recenter()
    override fun onEvent(event: GameEvent) = ui {
        if (event.player <= 0) app.feedback.event(event.type, event.value)
        if (event.type == GameEvent.Type.BONK && event.player == 0) app.feedback.hint("Tente ${event.text}")
    }
    override fun onResult(result: StageResult) = ui {
        fresh = app.reward(player, result)
        session.awards(fresh)
        onChange()
    }
    override fun onJoin(request: JoinRequest) = ui { waiting += request; ask() }

    private fun ask() {
        if (dialog != null || app.isFinishing) return
        val r = waiting.removeFirstOrNull() ?: return
        dialog = AlertDialog.Builder(app).setTitle(if (r.isScreen) "Conectar uma tela?" else "${r.name} quer jogar junto")
            .setMessage("O outro aparelho está mostrando o número ${r.number}?")
            .setPositiveButton("Sim, conectar") { _, _ -> r.approve() }
            .setNegativeButton("Não") { _, _ -> r.deny() }
            .setOnCancelListener { r.deny() }
            .setOnDismissListener { dialog = null; ask() }.show()
    }

    private fun ui(block: () -> Unit) { main.post { if (!closed) block() } }

    fun close() {
        closed = true
        dialog?.dismiss()
        app.holdWifi(false)
        thread { session.close() }
    }
}

class ConnectScreen(app: MainActivity) : ListScreen(app) {
    private val host = Host(app)
    override fun start() { host.onChange = ::refresh; super.start() }
    override fun closed() = host.close()

    override fun LinearLayout.fill() {
        val address = Discovery.address()
        val screens = host.session.screenCount
        title("Onde vai aparecer?")
        context.column {
            background = rounded(context, Palette.card, border = if (screens > 0) Palette.sun else 0)
            setPadding(app.dp(18), app.dp(16), app.dp(18), app.dp(16))
            text(if (screens > 0) "Tela conectada!" else "Na TV ou no computador", 20, bold = true)
            if (address == null) text("Conecte este celular ao Wi-Fi de casa e volte aqui.", 16, Palette.muted, top = 6)
            else if (screens == 0) {
                text("No mesmo Wi-Fi, abra o navegador e digite:", 16, Palette.muted, top = 6)
                text("$address:${host.session.port}", 28, Palette.sun, bold = true, center = true, top = 10).apply { typeface = Typeface.MONOSPACE }
                text("Se não abrir, escreva http:// antes. Depois confirme o número aqui.", 14, Palette.muted, top = 8)
            }
        }.also { addView(it, LinearLayout.LayoutParams(MATCH, WRAP).apply { topMargin = app.dp(12) }) }
        if (screens > 0) button("Escolher a fase") { app.open(StagesScreen(app, host, mirror = false)) }
        val partner = host.session.partner
        card(if (partner != null) "$partner entrou no jogo!" else "Jogar em dupla",
            if (partner != null) "Dois celulares, duas espadas" else "No outro celular, abra o app e toque em \"Entrar no jogo de outro celular\".", if (partner != null) Palette.sun else 0, null)
        card("Sem navegador na TV? Jogue neste celular", "O jogo aparece aqui, e você espelha a tela na TV. O espelhamento sem fio pode atrasar um pouco; com cabo é melhor.") {
            app.open(StagesScreen(app, host, mirror = true))
        }
        card("Abrir o espelhamento do sistema", "Transmitir, Smart View ou nome parecido") {
            try { app.startActivity(Intent(Settings.ACTION_CAST_SETTINGS)) } catch (_: ActivityNotFoundException) { app.toast("Abra o espelhamento pelos atalhos do sistema") }
        }
    }
}

class StagesScreen(app: MainActivity, private val host: Host, private val mirror: Boolean) : ListScreen(app) {
    private var selected = host.player.progress.let { p -> (0 until Stage.COUNT).firstOrNull { p.stars[it] == 0 } ?: 0 }

    override fun start() { host.onChange = {}; host.session.map(); host.session.select(selected); super.start() }

    override fun LinearLayout.fill() {
        val p = host.player.progress
        title("Escolha a fase")
        row(8) {
            for (d in Difficulty.entries) addView(TextView(app).apply {
                val on = d == app.store.difficulty
                text = d.label
                textSize = 16f
                typeface = Typeface.DEFAULT_BOLD
                gravity = Gravity.CENTER
                setTextColor(if (on) Palette.ink else Palette.text)
                background = pressable(app, if (on) Palette.sun else Palette.card, 24)
                setOnClickListener { app.store.difficulty = d; refresh() }
            }, LinearLayout.LayoutParams(0, app.dp(48), 1f).apply { marginEnd = app.dp(6) })
        }
        text(app.store.difficulty.detail, 14, Palette.muted, center = true, top = 6)
        button("Jogar: ${Stage.build(selected).title}") {
            host.session.play(selected, app.store.difficulty)
            app.open(PlayScreen(app, host, mirror))
        }
        for (w in World.entries) context.column {
            background = rounded(app, Palette.worlds[w.ordinal])
            setPadding(app.dp(12), app.dp(10), app.dp(12), app.dp(12))
            text(w.label, 17, bold = true)
            row(6) {
                for (s in 0 until Stage.PER_WORLD) {
                    val i = w.ordinal * Stage.PER_WORLD + s
                    val open = p.open(i)
                    addView(TextView(app).apply {
                        text = (if (!open) "🔒" else if (s == Stage.PER_WORLD - 1) "👑" else "${s + 1}") + "\n" + "★".repeat(p.stars[i]).ifEmpty { " " }
                        contentDescription = "${Stage.build(i).title}, " + if (open) "${p.stars[i]} estrelas" else "fechada"
                        textSize = 16f
                        gravity = Gravity.CENTER
                        setTextColor(if (i == selected) Palette.ink else Palette.text)
                        background = pressable(app, if (i == selected) Palette.sun else 0x552A1746, 16)
                        setOnClickListener {
                            if (open) { selected = i; host.session.select(i); refresh() } else app.toast("Termine a fase anterior para abrir esta")
                        }
                    }, LinearLayout.LayoutParams(0, app.dp(60), 1f).apply { marginEnd = app.dp(5) })
                }
            }
        }.also { addView(it, LinearLayout.LayoutParams(MATCH, WRAP).apply { topMargin = app.dp(10) }) }
    }
}

/** O celular como espada: quase nada na tela, e só botões de segurar. */
abstract class SwordScreen(app: MainActivity, mirror: Boolean) : Screen(app) {
    protected val panel = app.column { gravity = Gravity.CENTER_HORIZONTAL }
    protected val frame = FrameLayout(app).apply {
        isClickable = true // Toques soltos morrem aqui.
        setBackgroundColor(0xFF0B0720.toInt())
    }
    override val view: View get() = frame
    private val landscape = mirror

    override fun start() = app.playMode(true, landscape)
    override fun stop() { app.sensor.stop(); app.feedback.hush(); app.playMode(false) }
    override fun onBack(): Boolean { app.toast("Segure o botão na tela para sair"); return true }
    override fun onVolume(): Boolean { app.sensor.recenter(); return true }

    protected fun page(heading: String, detail: String, player: Player?, buttons: LinearLayout.() -> Unit) = panel.run {
        removeAllViews()
        setPadding(app.dp(24), app.dp(36), app.dp(24), app.dp(36))
        if (player != null) avatar(player, app.store, 200)
        text(heading, 30, Palette.sun, bold = true, center = true, top = 12)
        text(detail, 17, Palette.muted, center = true, top = 8)
        space()
        buttons()
    }
}

class PlayScreen(app: MainActivity, private val host: Host, private val mirror: Boolean) : SwordScreen(app, mirror) {
    private val session = host.session
    private var played = 0.0
    private var since = 0L
    private var spokenFor: Mode? = null

    @SuppressLint("SetJavaScriptEnabled")
    private val web = if (!mirror) null else WebView(app).apply {
        settings.javaScriptEnabled = true
        settings.domStorageEnabled = true
        settings.mediaPlaybackRequiresUserGesture = false
        setBackgroundColor(Palette.background)
        loadUrl(host.page)
    }

    init {
        if (web != null) {
            frame.addView(web, MATCH, MATCH)
            frame.addView(View(app).apply { isClickable = true }, MATCH, MATCH) // A página não recebe toques.
            frame.addView(panel, FrameLayout.LayoutParams(app.dp(330), WRAP, Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL).apply { bottomMargin = app.dp(10) })
        } else frame.addView(panel, MATCH, MATCH)
    }

    override fun start() {
        super.start()
        host.onChange = ::update
        app.sensor.start(session::blade) { s -> app.feedback.swing(host.player.blade, s.power); session.strike(s) }
        spokenFor = null
        update()
    }

    override fun stop() {
        session.pause()
        host.onChange = {}
        super.stop()
    }

    override fun closed() { web?.destroy() }

    private fun update() {
        val mode = session.mode
        val stage = Stage.build(session.selected)
        if (mode != spokenFor) {
            if (mode == Mode.PLAY) since = System.nanoTime()
            else if (spokenFor == Mode.PLAY) played += (System.nanoTime() - since) / 1e9
            app.feedback.mode(mode, stage.title, stage.newFoe)
            spokenFor = mode
        }
        val leave: LinearLayout.() -> Unit = { hold("sair da fase") { app.close() } }
        if (mirror) return panel.run {
            removeAllViews()
            setPadding(0, 0, 0, 0)
            when (mode) {
                Mode.PLAY, Mode.READY -> { alpha = 0.45f; hold("pausar") { session.pause() } }
                Mode.PAUSE -> { alpha = 1f; hold("continuar", 500) { session.resume() }; leave() }
                Mode.RESULT -> { alpha = 0.8f; hold("escolher outra fase") { app.close() } }
                Mode.MAP -> {}
            }
        }
        when (mode) {
            Mode.READY -> page(stage.title, "Aponte a espada para a tela e segure firme.", host.player) { hold("pausar") { session.pause() } }
            Mode.PLAY -> page("Acorda!", "Olhe para a outra tela.\nEspada torta? Aponte para a tela e aperte o botão de volume.", host.player) { hold("pausar") { session.pause() } }
            Mode.PAUSE -> page("Pausa", "Respire, beba água e confira a alça do pulso.", host.player) { hold("continuar", 500) { session.resume() }; leave() }
            Mode.RESULT -> page("Fim da fase", (if (host.fresh.isEmpty()) "" else "Conquistas: ${host.fresh.joinToString(", ")}\n\n") +
                (if (played > BREAK_S) { played = 0.0; "Você já jogou bastante. Que tal uma pausa para água?\n\n" } else "") +
                "Corte de cima para baixo para continuar.", host.player) { hold("escolher outra fase") { app.close() } }
            Mode.MAP -> {}
        }
    }

    private companion object {
        const val BREAK_S = 15 * 60.0
    }
}

/** Segundo celular: procura o jogo na rede e vira a outra espada. */
class JoinScreen(app: MainActivity) : SwordScreen(app, false) {
    private val player = app.store.player
    private var link: WebSocketLink? = null
    private var alive = true
    private var visible = false
    private var searching = false
    private var address: Pair<String, Int>? = null
    private var mode: Mode? = null
    private var fresh = listOf<String>()
    @Volatile private var lastPose = 0L

    init { frame.addView(panel, MATCH, MATCH) }

    override fun start() {
        super.start()
        visible = true
        app.holdWifi(true)
        val l = link
        if (l == null) search() else { sword(l); show() }
    }

    override fun stop() {
        visible = false
        link?.send("pause")
        super.stop()
    }

    override fun closed() { alive = false; link?.close(); app.holdWifi(false) }
    override fun onBack() = if (mode != null) super.onBack() else false

    private fun ui(block: () -> Unit) { main.post { if (alive) block() } }

    private fun search() {
        if (searching) return
        searching = true
        page("Procurando o jogo…", "No outro celular, toque em \"Jogar\". Os dois precisam estar no mesmo Wi-Fi.", player) { button("Voltar", primary = false) { app.close() } }
        thread(name = "busca") {
            val found = runCatching { Discovery.find(6000) }.getOrNull()
            ui { searching = false; if (found != null) connect(found) else notFound("Não achei o jogo") }
        }
    }

    private fun notFound(heading: String) = page(heading, "Digite o endereço que aparece no outro celular, em \"Jogar\".", null) {
        val field = EditText(app).apply {
            hint = "192.168.0.10:8080"
            textSize = 22f
            gravity = Gravity.CENTER
            setTextColor(Palette.text)
            setHintTextColor(Palette.muted)
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_URI
        }
        addView(field, 0, LinearLayout.LayoutParams(MATCH, WRAP))
        button("Entrar") {
            val m = Regex("""(?:http://)?(\d{1,3}(?:\.\d{1,3}){3})(?::(\d{1,5}))?/?""").matchEntire(field.text.toString().trim())
            if (m == null) app.toast("Escreva como no exemplo: 192.168.0.10:8080") else connect(m.groupValues[1] to (m.groupValues[2].toIntOrNull() ?: 8080).coerceIn(1, 65535))
        }
        button("Procurar de novo", primary = false) { search() }
        button("Voltar", primary = false) { app.close() }
    }

    private fun connect(to: Pair<String, Int>) {
        address = to
        page("Conectando…", "", player) {}
        val profile = app.store.profile(player)
        thread(name = "jogo-remoto") {
            val l = runCatching { WebSocketLink.connect(to.first, to.second) }.getOrNull()
            if (l == null) return@thread ui { notFound("Não consegui entrar") }
            if (!alive) return@thread l.close()
            l.send("player|${app.store.device}|${profile.blade.ordinal}|${profile.name}|${profile.avatar}")
            ui { link = l }
            l.readLoop { if (it == "center") app.sensor.recenter() else ui { receive(l, it) } }
            ui { link = null; app.sensor.stop(); lost() }
        }
    }

    private fun receive(l: WebSocketLink, text: String) {
        val word = text.substringBefore(" ")
        val rest = text.substringAfter(" ", "")
        when (word) {
            "wait" -> page(rest, "No outro celular, confirme este número.", player) { button("Cancelar", primary = false) { app.close() } }
            "ok" -> { mode = Mode.MAP; sword(l) }
            "full" -> { app.toast("O jogo já tem duas pessoas"); app.close() }
            "busy" -> { app.toast("Espere a fase acabar para entrar"); app.close() }
            "mode" -> { mode = Mode.entries.find { it.name == rest }; if (mode == Mode.READY) fresh = emptyList(); show() }
            "ev" -> GameEvent.Type.entries.find { it.name == rest.substringBefore(" ") }?.let { app.feedback.event(it, rest.substringAfter(" ").toIntOrNull() ?: 0) }
            "result" -> StageResult.decode(rest)?.let { fresh = app.reward(player, it); if (fresh.isNotEmpty()) l.send("awards " + fresh.joinToString("|")); show() }
        }
    }

    private fun sword(l: WebSocketLink) {
        if (!visible) return
        app.sensor.start({ p ->
            // A rede recebe um terço das leituras; os golpes vão na hora.
            val now = System.nanoTime()
            if (now - lastPose > 14_000_000) { lastPose = now; l.latest("b ${n(p.dir.x)} ${n(p.dir.y)} ${n(p.dir.z)} ${n(p.speed)} ${n(p.stillFor)}") }
        }) { s ->
            app.feedback.swing(player.blade, s.power)
            l.send("k ${if (s.thrust) 1 else 0} ${n(s.fromX)} ${n(s.fromY)} ${n(s.toX)} ${n(s.toY)} ${n(s.power)}")
        }
    }

    private fun n(v: Double) = Json.number(v)

    private fun show() {
        val leave: LinearLayout.() -> Unit = { hold("sair do jogo") { app.close() } }
        when (mode) {
            Mode.READY -> page("Prepare-se", "Aponte a espada para a tela e segure firme.", player) { hold("pausar") { link?.send("pause") } }
            Mode.PLAY -> page("Acorda!", "Olhe para a tela do jogo.\nEspada torta? Aponte para a tela e aperte o botão de volume.", player) { hold("pausar") { link?.send("pause") } }
            Mode.PAUSE -> page("Pausa", "Continue pelo outro celular.", player, leave)
            Mode.RESULT -> page("Fim da fase", if (fresh.isEmpty()) "Corte de cima para baixo para continuar." else "Conquistas: ${fresh.joinToString(", ")}", player, leave)
            else -> page("Você entrou!", "A fase é escolhida no outro celular.", player, leave)
        }
    }

    private fun lost() {
        mode = null
        page("A conexão caiu", "", player) {
            button("Entrar de novo") { address?.let(::connect) ?: search() }
            button("Voltar", primary = false) { app.close() }
        }
    }
}
