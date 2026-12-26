package br.com.acordazumbi

import android.annotation.SuppressLint
import android.app.AlertDialog
import android.graphics.Color
import android.text.Editable
import android.text.InputFilter
import android.text.InputType
import android.text.TextWatcher
import android.view.Gravity
import android.view.View
import android.webkit.WebView
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import br.com.acordazumbi.core.Award
import br.com.acordazumbi.core.BladeKind
import br.com.acordazumbi.core.Hat
import br.com.acordazumbi.core.Progress

/** Tela cujo conteúdo é refeito sempre que aparece ou que algo muda. */
abstract class ListScreen(app: MainActivity) : Screen(app) {
    private val frame = FrameLayout(app)
    final override val view: View = frame
    abstract fun LinearLayout.fill()
    fun refresh() {
        val y = frame.getChildAt(0)?.scrollY ?: 0
        frame.removeAllViews()
        val list = app.scrolling { fill() }
        frame.addView(list, MATCH, MATCH)
        if (y > 0) list.post { list.scrollTo(0, y) }
    }
    override fun start() = refresh()
}

class HomeScreen(app: MainActivity) : ListScreen(app) {
    override fun LinearLayout.fill() {
        val p = app.store.player
        text("Acorda, Zumbi!", 34, Palette.sun, bold = true, center = true)
        avatar(p, app.store, 230)
        text(p.name, 22, bold = true, center = true)
        text("★ ${p.progress.totalStars}   ·   ${p.progress.woken} acordados", 16, Palette.muted, center = true, top = 2)
        button("Jogar") { safely { ConnectScreen(app) } }
        button("Entrar no jogo de outro celular", primary = false) { safely { JoinScreen(app) } }
        card("Meu herói", "Rosto, cabelo, roupa e chapéu") { app.open(HeroScreen(app, p)) }
        card("Espadas", p.blade.label) { app.open(BladesScreen(app)) }
        card("Conquistas e álbum", "${p.progress.awards.size} de ${Award.entries.size} conquistas · ${p.progress.looks.size} de ${Progress.LOOKS} vizinhos") { app.open(AwardsScreen(app)) }
        card("Quem joga", if (app.store.players.size == 1) "Só ${p.name} por enquanto" else app.store.players.joinToString(", ") { it.name }) { app.open(PlayersScreen(app)) }
        card("Ajustes", "Som, voz, vibração e privacidade") { app.open(SettingsScreen(app)) }
    }

    private fun safely(next: () -> Screen) {
        if (!app.sensor.available) app.toast("Este celular não tem giroscópio, então não dá para usá-lo como espada")
        else if (app.safetyShown) app.open(next()) else app.open(SafetyScreen(app, next))
    }
}

class SafetyScreen(app: MainActivity, next: () -> Screen) : Screen(app) {
    override val view = app.scrolling {
        title("Antes de começar")
        for ((head, detail) in listOf(
            "Prenda o celular no pulso" to "Use uma alça de pulso ou uma capinha com cordão. Celular solto vira foguete!",
            "Abra espaço" to "Dois passos livres para todo lado, longe da TV, de móveis, de gente e de bichos.",
            "Segure firme, como um cabo" to "Celular em pé na mão: a parte de cima é a ponta da espada.",
            "Em dupla, cada um no seu canto" to "Fiquem lado a lado, com três passos entre vocês.",
            "Crianças com um adulto por perto" to "Golpe rápido e curto funciona melhor do que golpe forte.",
        )) card(head, detail, onClick = null)
        button("Tudo pronto!") { app.safetyShown = true; app.replace(next()) }
    }
}

class PlayersScreen(app: MainActivity) : ListScreen(app) {
    override fun LinearLayout.fill() {
        title("Quem joga")
        for (p in app.store.players.toList()) {
            val current = p === app.store.player
            card(p.name, "★ ${p.progress.totalStars} · ${p.progress.woken} acordados" + if (current) " · jogando agora" else "", if (current) Palette.sun else 0) {
                app.store.choose(p); app.close()
            }
        }
        if (app.store.players.size < 8) button("Nova pessoa") {
            val p = app.store.add("Jogador ${app.store.players.size + 1}")
            app.replace(HeroScreen(app, p))
        }
        text("Cada pessoa tem o próprio avatar, estrelas e conquistas.", 14, Palette.muted, center = true, top = 12)
    }
}

class HeroScreen(app: MainActivity, private val player: Player) : ListScreen(app) {
    override fun LinearLayout.fill() {
        val store = app.store
        val photo = store.face(player) != null
        fun change(block: () -> Unit) { block(); store.save(); refresh() }
        avatar(player, store, 220)
        addView(EditText(app).apply {
            setText(player.name)
            hint = "Nome ou apelido"
            textSize = 22f
            gravity = Gravity.CENTER
            setTextColor(Palette.text)
            setHintTextColor(Palette.muted)
            filters = arrayOf(InputFilter.LengthFilter(14))
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_WORDS
            setHorizontallyScrolling(false)
            addTextChangedListener(object : TextWatcher {
                override fun afterTextChanged(s: Editable) { s.toString().trim().takeIf { it.isNotEmpty() }?.let { player.name = it; store.save() } }
                override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
                override fun onTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
            })
        }, LinearLayout.LayoutParams(MATCH, WRAP))
        button(if (photo) "Tirar outra foto" else "Tirar foto do rosto") { app.takePhoto(player) }
        button("Escolher uma foto", primary = false) { app.pickPhoto(player) }
        if (photo) button("Apagar o rosto da foto", primary = false) { change { store.deleteFace(player) } }
        text("A foto vira desenho aqui no celular e é descartada. Se preferir, monte o rosto sem foto.", 14, Palette.muted, center = true, top = 8)
        swatches("Pele", AvatarArt.SKINS, player.skin) { change { player.skin = it } }
        if (!photo) {
            options("Cabelo", AvatarArt.HAIRS, player.hair) { change { player.hair = it } }
            swatches("Cor do cabelo", AvatarArt.HAIR_COLORS, player.hairColor) { change { player.hairColor = it } }
        }
        swatches("Roupa", AvatarArt.OUTFITS, player.outfit) { change { player.outfit = it } }
        text("Chapéu", 18, bold = true, top = 18)
        for (h in Hat.entries) {
            val open = h.unlocked(player.progress)
            card(if (open) h.label else "🔒 ${h.label}", if (!open) "Conquista \"${h.award!!.label}\": ${h.award!!.detail.lowercase()}" else if (h == player.hat) "Usando" else "Toque para usar",
                if (h == player.hat) Palette.sun else 0, if (open) { _ -> change { player.hat = h } } else null)
        }
        if (store.players.size > 1 || player.progress.woken > 0 || photo) button("Apagar esta pessoa", primary = false) {
            AlertDialog.Builder(app).setTitle("Apagar ${player.name}?").setMessage("O avatar, as estrelas e as conquistas somem de vez.")
                .setPositiveButton("Apagar") { _, _ -> store.remove(player); app.close() }.setNegativeButton("Cancelar", null).show()
        }
        button("Pronto") { app.close() }
    }

    private fun LinearLayout.swatches(label: String, colors: List<Int>, selected: Int, pick: (Int) -> Unit) {
        text(label, 18, bold = true, top = 18)
        row(8) {
            gravity = Gravity.START
            colors.forEachIndexed { i, color ->
                addView(View(app).apply {
                    background = pressable(app, color, 24, if (i == selected) Color.WHITE else 0)
                    contentDescription = "$label ${i + 1}" + if (i == selected) ", escolhida" else ""
                    setOnClickListener { pick(i) }
                }, LinearLayout.LayoutParams(0, app.dp(40), 1f).apply { marginEnd = app.dp(6) })
            }
        }
    }

    private fun LinearLayout.options(label: String, names: List<String>, selected: Int, pick: (Int) -> Unit) {
        text(label, 18, bold = true, top = 18)
        for (part in names.indices.chunked(3)) row(8) {
            gravity = Gravity.START
            for (i in part) addView(TextView(app).apply {
                text = names[i]
                textSize = 14f
                gravity = Gravity.CENTER
                setTextColor(if (i == selected) Palette.ink else Palette.text)
                background = pressable(app, if (i == selected) Palette.sun else Palette.card, 24)
                setOnClickListener { pick(i) }
            }, LinearLayout.LayoutParams(0, app.dp(48), 1f).apply { marginEnd = app.dp(6) })
        }
    }
}

class BladesScreen(app: MainActivity) : ListScreen(app) {
    override fun LinearLayout.fill() {
        val p = app.store.player
        title("Espadas")
        text("Você tem ★ ${p.progress.totalStars}", 16, Palette.muted)
        for (b in BladeKind.entries) {
            val open = p.progress.unlocked(b)
            card(if (open) b.label else "🔒 ${b.label}", if (open) b.detail else "Abre com ★ ${b.stars}", if (b == p.blade) Palette.sun else 0,
                if (open) { _ -> p.blade = b; app.store.save(); app.feedback.swing(b, 0.6); refresh() } else null)
        }
        button("Pronto") { app.close() }
    }
}

class AwardsScreen(app: MainActivity) : ListScreen(app) {
    override fun LinearLayout.fill() {
        val g = app.store.player.progress
        title("Conquistas")
        text("${g.woken} acordados · maior sequência: ${g.bestCombo}", 16, Palette.muted)
        button("Álbum de vizinhos (${g.looks.size} de ${Progress.LOOKS})") { app.open(AlbumScreen(app, g.looks)) }
        for (a in Award.entries.sortedBy { it !in g.awards }) card((if (a in g.awards) "🏅 " else "") + a.label, a.detail, if (a in g.awards) Palette.sun else 0, null)
    }
}

/** Usa a mesma página que desenha o jogo, para os vizinhos serem iguais aos da tela. */
class AlbumScreen(app: MainActivity, looks: Set<Int>) : Screen(app) {
    @SuppressLint("SetJavaScriptEnabled")
    private val web = WebView(app).apply {
        settings.javaScriptEnabled = true
        setBackgroundColor(Palette.background)
        loadUrl("file:///android_asset/index.html#album=" + looks.joinToString(","))
    }
    override val view = app.column {
        setPadding(app.dp(12), app.dp(12), app.dp(12), app.dp(12))
        title("Vizinhos acordados")
        addView(web, LinearLayout.LayoutParams(MATCH, 0, 1f).apply { topMargin = app.dp(8) })
        button("Voltar") { app.close() }
    }
    override fun closed() = web.destroy()
}

class SettingsScreen(app: MainActivity) : ListScreen(app) {
    override fun LinearLayout.fill() {
        val s = app.store
        title("Ajustes")
        fun toggle(label: String, detail: String, on: Boolean, set: (Boolean) -> Unit) =
            card("$label: ${if (on) "ligado" else "desligado"}", detail) { set(!on); refresh() }
        toggle("Som da espada", "Sai do celular", s.sound) { s.sound = it }
        toggle("Voz", "Explica os golpes, para quem ainda não lê", s.voice) { s.voice = it; if (!it) app.feedback.hush() }
        toggle("Vibração", "A cada acerto e defesa", s.vibration) { s.vibration = it }
        text("Privacidade", 20, Palette.sun, bold = true, top = 24)
        text("Sem conta, anúncio, compra ou coleta de dados. O app não acessa a internet: a conexão é só entre os aparelhos da sua casa, e só entra quem você aprovar neste celular.\n\n" +
            "A foto do rosto vira desenho no próprio aparelho e é descartada. O desenho fica guardado aqui, aparece na tela do jogo enquanto você joga e pode ser apagado em \"Meu herói\".", 15, Palette.muted, top = 6)
        button("Voltar") { app.close() }
    }
}
