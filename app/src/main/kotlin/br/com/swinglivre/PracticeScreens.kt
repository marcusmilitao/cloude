package br.com.swinglivre

import android.os.Handler
import android.os.Looper
import android.widget.TextView
import br.com.swinglivre.core.Drill
import br.com.swinglivre.core.DrillRunner
import br.com.swinglivre.core.Shot
import br.com.swinglivre.core.ShotType
import br.com.swinglivre.core.Swing

/** Treino livre ([drill] nulo) ou guiado. */
class PracticeScreen(app: MainActivity, private val drill: Drill?) : Screen(app) {
    private val handler = Handler(Looper.getMainLooper())
    private val counts = IntArray(ShotType.entries.size)
    private var total = 0
    private var best = 0.0
    private var sum = 0.0
    private val runner = drill?.let { DrillRunner(it) { phrase -> app.feedback.say(phrase) } }
    private var begun = false

    private lateinit var goal: TextView
    private lateinit var speed: TextView
    private lateinit var kind: TextView
    private lateinit var summary: TextView
    private lateinit var end: TextView

    override val view = app.column {
        setPadding(app.dp(20), app.dp(12), app.dp(20), app.dp(20))
        title(drill?.name ?: "Treino livre")
        goal = text("", 20, Palette.ball, bold = true, top = 8)
        space()
        speed = text("–", 96, bold = true, center = true)
        text("km/h da bola (estimado)", 14, Palette.muted, center = true)
        kind = text("Faça um golpe", 24, bold = true, center = true, top = 12)
        space()
        summary = text("", 16, Palette.muted, center = true)
        // Toque longo: a mão que segura o "cabo" encosta na tela o tempo todo.
        end = button("Segure para encerrar", primary = false) {
            if (runner?.finished == true) app.close()
        }.apply { setOnLongClickListener { app.close(); true } }
    }

    private val ticker = object : Runnable {
        override fun run() {
            runner?.tick(TICK)
            showGoal()
            handler.postDelayed(this, TICK)
        }
    }

    override fun start() {
        app.listen(onShot = ::onShot)
        if (runner != null) {
            if (!begun) runner.start()
            handler.postDelayed(ticker, TICK)
        }
        begun = true
        showGoal()
        showSummary()
    }

    override fun stop() {
        handler.removeCallbacks(ticker)
        app.stopListening()
        app.feedback.hush()
    }

    // Voltar por engano perderia o treino; a saída é o toque longo.
    override fun onBack() = total > 0 && runner?.finished != true

    fun onShot(shot: Shot) {
        total++
        counts[shot.type.ordinal]++
        best = maxOf(best, shot.ballKmh)
        sum += shot.ballKmh
        speed.text = shot.ballText
        kind.text = "${shot.type.label} · ${shot.spin.label}"
        runner?.onShot(shot.type)
        showGoal()
        showSummary()
    }

    private fun showGoal() {
        val r = runner ?: return
        val step = r.current
        goal.text = when {
            step == null -> "Concluído! ${r.wrong} golpes trocados"
            r.resting -> "Descanso: ${(r.restLeftMs + 999) / 1000} s"
            step.reps == 1 -> "${r.index + 1} de ${r.steps.size}: ${step.type?.label ?: "livre"}"
            else -> "Série ${r.index + 1} de ${r.steps.size}: ${step.type?.plural ?: "golpes"} ${r.done}/${step.reps}"
        }
        if (step == null) end.text = "Concluir"
    }

    private fun showSummary() {
        val byType = ShotType.entries.filter { counts[it.ordinal] > 0 }.joinToString(" · ") { "${it.label} ${counts[it.ordinal]}" }
        summary.text = if (total == 0) "Celular em pé, tela no lugar das cordas"
            else "${shotCount(total)} · média ${Math.round(sum / total)} · máx. ${Math.round(best)} km/h\n$byType"
    }

    private companion object {
        const val TICK = 200L
    }
}

/** Espera um golpe completo e abre o replay. */
class RecordScreen(app: MainActivity) : Screen(app) {
    private val handler = Handler(Looper.getMainLooper())
    private lateinit var status: TextView

    override val view = app.column {
        setPadding(app.dp(20), app.dp(12), app.dp(20), app.dp(20))
        space()
        status = text("Prepare-se…", 34, bold = true, center = true)
        text("Comece parado, faça o golpe e termine o movimento.", color = Palette.muted, center = true, top = 8)
        space()
        button("Cancelar", primary = false) { app.close() }
    }

    override fun start() {
        status.text = "Prepare-se…"
        app.feedback.say("Prepare-se")
        handler.postDelayed({
            status.text = "Pode bater!"
            app.feedback.say("Pode bater")
            app.listen(onSwing = ::onSwing) {}
        }, 2500)
    }

    fun onSwing(swing: Swing) {
        val id = app.history.saveReplay(app.settings.sport, swing)
        app.replace(ReplayScreen(app, swing, id))
    }

    override fun stop() {
        handler.removeCallbacksAndMessages(null)
        app.stopListening()
    }
}
