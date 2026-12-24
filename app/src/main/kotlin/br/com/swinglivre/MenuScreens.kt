package br.com.swinglivre

import android.app.AlertDialog
import android.graphics.Canvas
import android.graphics.Paint
import android.view.View
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.NumberPicker
import br.com.swinglivre.core.Drill
import br.com.swinglivre.core.Level
import br.com.swinglivre.core.Sensitivity
import br.com.swinglivre.core.ShotType
import br.com.swinglivre.core.Sport
import java.text.DateFormat
import java.util.Date

private fun <T> MainActivity.choose(title: String, options: List<T>, label: (T) -> String, onPick: (T) -> Unit) {
    AlertDialog.Builder(this).setTitle(title)
        .setItems(options.map(label).toTypedArray()) { _, i -> onPick(options[i]) }.show()
}

/** Tela que remonta o conteúdo sempre que aparece ou muda. */
abstract class ListScreen(app: MainActivity) : Screen(app) {
    final override val view = FrameLayout(app)
    abstract fun LinearLayout.build()
    override fun start() = refresh()
    protected fun refresh() {
        val scroll = (view.getChildAt(0) as? android.widget.ScrollView)?.scrollY ?: 0
        view.removeAllViews()
        val content = app.scrolling { build() }
        view.addView(content, MATCH, MATCH)
        content.post { content.scrollTo(0, scroll) }
    }
}

class HomeScreen(app: MainActivity) : ListScreen(app) {
    override fun LinearLayout.build() {
        title("Swing Livre")
        text("Seu celular é a raquete. ${app.settings.sport.label}, ${if (app.settings.leftHanded) "canhoto" else "destro"}.", color = Palette.muted, top = 2)
        if (!app.sensor.available) text("Este aparelho não tem giroscópio, então os golpes não podem ser detectados.", color = Palette.warn, top = 12)
        card("Treino livre", "Bata à vontade: som, velocidade e tipo de golpe") { app.open(PracticeScreen(app, null)) }
        card("Exercícios", "Treinos guiados por voz, ou monte o seu") { app.open(DrillsScreen(app)) }
        card("Análise de golpe", "Replay 3D do trajeto da raquete") { app.open(AnalysisScreen(app)) }
        card("Simulador", "Partida contra o computador, também na TV") {
            app.choose("Dificuldade", Level.entries, { it.label }) { app.open(SimulatorScreen(app, it)) }
        }
        card("Progresso", "Golpes por dia, recordes e médias") { app.open(ProgressScreen(app)) }
        card("Ajustes", "Esporte, mão, sensibilidade, som e voz") { app.open(SettingsScreen(app)) }
        text("Segure firme o celular em pé, como um cabo, com o topo apontando para onde estaria a cabeça da raquete e a tela no lugar das cordas. Use uma alça de pulso e deixe espaço livre em volta.", 14, Palette.muted, top = 20)
    }
}

class DrillsScreen(app: MainActivity) : ListScreen(app) {
    override fun LinearLayout.build() {
        title("Exercícios")
        card("Montar meu treino", "Escolha golpe, séries, repetições e descanso") { pickStroke() }
        for (drill in Drill.ALL) card(drill.name, drill.description) { app.open(PracticeScreen(app, drill)) }
    }

    private fun pickStroke() {
        val options = ShotType.entries + null
        app.choose("Golpe", options, { it?.label ?: "Qualquer golpe" }, ::pickAmounts)
    }

    private fun pickAmounts(type: ShotType?) {
        lateinit var pickers: List<NumberPicker>
        val form = LinearLayout(app).apply {
            setPadding(app.dp(16), app.dp(12), app.dp(16), 0)
            fun picker(name: String, min: Int, max: Int, initial: Int): NumberPicker {
                val picker = NumberPicker(app).apply { minValue = min; maxValue = max; value = initial; contentDescription = name }
                addView(app.column { text(name, 14, center = true); addView(picker, MATCH, WRAP) }, LinearLayout.LayoutParams(0, WRAP, 1f))
                return picker
            }
            pickers = listOf(picker("Séries", 1, 50, 3), picker("Repetições", 1, 500, 10), picker("Descanso (s)", 0, 600, 20))
        }
        AlertDialog.Builder(app).setTitle("Meu treino").setView(form).setNegativeButton("Cancelar", null)
            .setPositiveButton("Começar") { _, _ ->
                pickers.forEach { it.clearFocus() } // confirma o número ainda em digitação
                val (sets, reps, rest) = pickers.map { it.value }
                app.open(PracticeScreen(app, Drill.custom(type, sets, reps, rest)))
            }.show()
    }
}

class SettingsScreen(app: MainActivity) : ListScreen(app) {
    override fun LinearLayout.build() {
        val s = app.settings
        title("Ajustes")
        card("Esporte", s.sport.label) { app.choose("Esporte", Sport.entries, { it.label }) { s.sport = it; refresh() } }
        card("Mão da raquete", if (s.leftHanded) "Esquerda" else "Direita") { s.leftHanded = !s.leftHanded; refresh() }
        card("Sensibilidade", s.sensitivity.label) {
            app.choose("Sensibilidade", Sensitivity.entries, { it.label }) { s.sensitivity = it; refresh() }
        }
        text("Se a preparação do golpe estiver contando como batida, use a sensibilidade baixa.", 14, Palette.muted, top = 8)
        card("Som da bola", if (s.sound) "Ligado" else "Desligado") { s.sound = !s.sound; refresh() }
        card("Voz do treinador", if (s.voice) "Ligada" else "Desligada") { s.voice = !s.voice; refresh() }
        card("Apagar histórico", "Remove todos os golpes e replays deste aparelho") {
            AlertDialog.Builder(app).setTitle("Apagar todo o histórico?").setMessage("Não dá para desfazer.")
                .setNegativeButton("Cancelar", null).setPositiveButton("Apagar") { _, _ -> app.history.clear() }.show()
        }
    }
}

class ProgressScreen(app: MainActivity) : ListScreen(app) {
    override fun LinearLayout.build() {
        val sport = app.settings.sport
        val types = app.history.types(sport)
        title("Progresso")
        text(sport.label, color = Palette.muted)
        if (types.isEmpty()) {
            text("Nenhum golpe ainda. Faça um treino livre para começar.", top = 24)
            return
        }
        text(shotCount(types.sumOf { it.shots }), 24, bold = true, top = 16)
        val days = app.history.days(sport, 14)
        text("Golpes por dia", 16, bold = true, top = 20)
        addView(BarChart(app, days.map { it.day to it.shots.toDouble() }), MATCH, app.dp(170))
        text("Bola mais rápida do dia (km/h)", 16, bold = true, top = 20)
        addView(BarChart(app, days.map { it.day to it.best }), MATCH, app.dp(170))
        text("Por golpe", 16, bold = true, top = 20)
        for (t in types) {
            text(t.type.label, 16, top = 12)
            text("${shotCount(t.shots)} · média ${Math.round(t.average)} km/h · recorde ${Math.round(t.best)} km/h", 14, Palette.muted)
        }
        text("As velocidades são estimativas a partir da rotação do celular. Servem para comparar você com você mesmo.", 13, Palette.muted, top = 20)
    }
}

class AnalysisScreen(app: MainActivity) : ListScreen(app) {
    override fun LinearLayout.build() {
        title("Análise de golpe")
        text("Toque em gravar, espere o sinal de voz e faça um golpe completo.", color = Palette.muted, top = 4)
        button("Gravar um golpe") { app.open(RecordScreen(app)) }
        val replays = app.history.replays(app.settings.sport)
        if (replays.isNotEmpty()) text("Gravados", 18, bold = true, top = 24)
        val format = DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT)
        for (r in replays) {
            card("${r.shot.type.label} · ${r.shot.ballText} km/h", "${format.format(Date(r.time))} · ${r.shot.spin.label}") {
                app.history.replay(r.id)?.let { swing -> app.open(ReplayScreen(app, swing, r.id)) }
            }
        }
    }
}

class BarChart(app: MainActivity, private val data: List<Pair<String, Double>>) : View(app) {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { textAlign = Paint.Align.CENTER; textSize = app.dp(11).toFloat() }

    init {
        contentDescription = data.joinToString { "${it.first}: ${Math.round(it.second)}" }
    }

    override fun onDraw(canvas: Canvas) {
        val label = context.dp(20).toFloat()
        val slot = width / maxOf(data.size, 7).toFloat()
        val max = data.maxOf { it.second }.coerceAtLeast(1.0)
        data.forEachIndexed { i, (day, value) ->
            val x = slot * (i + 0.5f)
            val top = height - label - ((height - 2 * label) * (value / max)).toFloat()
            paint.color = Palette.ball
            val half = minOf(slot * 0.32f, context.dp(16).toFloat())
            canvas.drawRoundRect(x - half, top, x + half, height - label, 6f, 6f, paint)
            paint.color = Palette.text
            canvas.drawText(Math.round(value).toString(), x, top - context.dp(4), paint)
            // Com muitos dias, uma data sim e outra não, para não se sobreporem.
            if (data.size <= 7 || (data.size - 1 - i) % 2 == 0) {
                paint.color = Palette.muted
                canvas.drawText("${day.substring(8)}/${day.substring(5, 7)}", x, height - context.dp(4).toFloat(), paint)
            }
        }
    }
}
