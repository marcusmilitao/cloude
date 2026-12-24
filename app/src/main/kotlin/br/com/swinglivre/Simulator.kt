package br.com.swinglivre

import android.content.Intent
import android.content.pm.ActivityInfo
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Typeface
import android.provider.Settings as SystemSettings
import android.view.Choreographer
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import br.com.swinglivre.core.Level
import br.com.swinglivre.core.Match
import br.com.swinglivre.core.Shot
import br.com.swinglivre.core.ShotType
import br.com.swinglivre.core.Vec3

class SimulatorScreen(app: MainActivity, private val level: Level) : Screen(app), Choreographer.FrameCallback {
    val match = Match(app.settings.sport, level, app.settings.leftHanded)
    private val court = CourtView(app, match)
    private var lastFrame = 0L
    private lateinit var again: TextView

    override val view = FrameLayout(app).apply {
        addView(court, MATCH, MATCH)
        val bar = LinearLayout(app).apply {
            fun item(label: String, onLongPress: () -> Unit) = TextView(app).apply {
                text = label
                textSize = 14f
                gravity = Gravity.CENTER
                setTextColor(Palette.text)
                setBackgroundColor(0x66000000)
                minHeight = app.dp(48)
                setPadding(app.dp(14), 0, app.dp(14), 0)
                setOnLongClickListener { onLongPress(); true }
            }.also(::addView)
            item("Segure: TV") { openCast() }
            item("Segure: sair") { app.close() }
            again = item("Segure: jogar de novo") { app.replace(SimulatorScreen(app, level)) }
            again.visibility = View.GONE
        }
        addView(bar, FrameLayout.LayoutParams(WRAP, WRAP, Gravity.TOP or Gravity.END))
    }

    private fun openCast() {
        try {
            app.startActivity(Intent(SystemSettings.ACTION_CAST_SETTINGS))
        } catch (e: android.content.ActivityNotFoundException) {
            Toast.makeText(app, "Abra o espelhamento de tela (Smart View, Transmitir) pelos atalhos do sistema.", Toast.LENGTH_LONG).show()
        }
    }

    override fun start() {
        app.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE
        lastFrame = 0L
        app.listen { onShot(it) }
        Choreographer.getInstance().postFrameCallback(this)
    }

    override fun stop() {
        Choreographer.getInstance().removeFrameCallback(this)
        app.stopListening()
        app.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
    }

    // Um toque acidental não deve encerrar a partida.
    override fun onBack() = match.phase != Match.Phase.OVER

    fun onShot(shot: Shot) = match.onShot(shot)

    override fun doFrame(now: Long) {
        if (lastFrame != 0L) advance(((now - lastFrame) / 1e9).coerceAtMost(0.1))
        lastFrame = now
        Choreographer.getInstance().postFrameCallback(this)
    }

    fun advance(seconds: Double) {
        match.tick(seconds)
        if (match.phase == Match.Phase.OVER) again.visibility = View.VISIBLE
        court.invalidate()
    }
}

class CourtView(app: MainActivity, private val match: Match) : View(app) {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val leftHanded = app.settings.leftHanded
    private var opponentX = 0.0

    /** Câmera atrás e acima do jogador, olhando para a rede. */
    private fun project(p: Vec3): FloatArray {
        val scale = match.halfLength / 11.9
        val depth = p.y + match.halfLength + 7.5 * scale
        val k = height * 1.15 / depth
        val x = width / 2 + p.x * k
        val y = height * 0.2 + (4.6 * scale - p.z) * k
        return floatArrayOf(x.toFloat(), y.toFloat(), k.toFloat())
    }

    private fun Canvas.quad(color: Int, vararg points: Vec3) {
        val path = Path()
        points.forEachIndexed { i, v ->
            val p = project(v)
            if (i == 0) path.moveTo(p[0], p[1]) else path.lineTo(p[0], p[1])
        }
        path.close()
        paint.style = Paint.Style.FILL
        paint.color = color
        drawPath(path, paint)
    }

    private fun Canvas.line(x1: Double, y1: Double, x2: Double, y2: Double) {
        val a = project(Vec3(x1, y1, 0.0)); val b = project(Vec3(x2, y2, 0.0))
        paint.color = Palette.text
        paint.strokeWidth = context.dp(2).toFloat()
        drawLine(a[0], a[1], b[0], b[1], paint)
    }

    private fun Canvas.label(text: String, x: Float, y: Float, size: Int, color: Int, align: Paint.Align) {
        paint.style = Paint.Style.FILL
        paint.textAlign = align
        paint.typeface = Typeface.DEFAULT_BOLD
        paint.textSize = context.dp(size).toFloat()
        paint.color = color
        drawText(text, x, y, paint)
    }

    override fun onDraw(canvas: Canvas) {
        val w = match.halfWidth
        val l = match.halfLength
        canvas.drawColor(0xFF16302A.toInt())
        canvas.quad(0xFF1E4D3E.toInt(), Vec3(-w * 1.7, -l * 1.25, 0.0), Vec3(w * 1.7, -l * 1.25, 0.0), Vec3(w * 1.7, l * 1.4, 0.0), Vec3(-w * 1.7, l * 1.4, 0.0))
        canvas.quad(0xFF2B6CA3.toInt(), Vec3(-w, -l, 0.0), Vec3(w, -l, 0.0), Vec3(w, l, 0.0), Vec3(-w, l, 0.0))
        for (y in listOf(-l, -l * 0.54, l * 0.54, l)) canvas.line(-w, y, w, y)
        for (x in listOf(-w, w)) canvas.line(x, -l, x, l)
        canvas.line(0.0, -l * 0.54, 0.0, l * 0.54)

        val ball = match.ball
        val target = if (match.phase == Match.Phase.OUTGOING) match.path!!.to.x.coerceIn(-w, w) else 0.0
        opponentX += (target - opponentX) * 0.06
        drawOpponent(canvas)
        val outgoing = ball != null && ball.y > 0
        if (outgoing) drawBall(canvas, ball!!)
        canvas.quad(0x99101814.toInt(), Vec3(-w * 1.1, 0.0, 0.0), Vec3(w * 1.1, 0.0, 0.0), Vec3(w * 1.1, 0.0, 0.95), Vec3(-w * 1.1, 0.0, 0.95))
        canvas.quad(Palette.text, Vec3(-w * 1.1, 0.0, 0.9), Vec3(w * 1.1, 0.0, 0.9), Vec3(w * 1.1, 0.0, 0.97), Vec3(-w * 1.1, 0.0, 0.97))
        if (match.phase == Match.Phase.INCOMING) drawTiming(canvas)
        if (ball != null && !outgoing) drawBall(canvas, ball)

        val pad = context.dp(20).toFloat()
        canvas.label("Você  ${match.score.text()}", pad, context.dp(32).toFloat(), 20, Palette.text, Paint.Align.LEFT)
        canvas.label("Troca ${match.rally} · melhor ${match.bestRally}", pad, context.dp(54).toFloat(), 14, Palette.muted, Paint.Align.LEFT)
        val message = if (match.phase == Match.Phase.OVER) (if (match.score.iWon) "Vitória!" else "Fim de jogo") else match.message
        canvas.label(message, width / 2f, height * 0.62f, 30, Palette.text, Paint.Align.CENTER)
        if (match.phase == Match.Phase.INCOMING) {
            val right = (match.expected == ShotType.FOREHAND) != leftHanded
            canvas.label(match.expected.label, width * (if (right) 0.84f else 0.16f), height * 0.36f, 26, Palette.ball, Paint.Align.CENTER)
        }
    }

    private fun drawOpponent(canvas: Canvas) {
        val feet = project(Vec3(opponentX, match.halfLength + 0.5, 0.0))
        val k = feet[2]
        paint.style = Paint.Style.FILL
        paint.color = Palette.warn
        canvas.drawRoundRect(feet[0] - 0.27f * k, feet[1] - 1.45f * k, feet[0] + 0.27f * k, feet[1], 0.2f * k, 0.2f * k, paint)
        canvas.drawCircle(feet[0], feet[1] - 1.65f * k, 0.17f * k, paint)
        paint.color = Palette.text
        canvas.drawOval(feet[0] + 0.45f * k, feet[1] - 1.45f * k, feet[0] + 0.75f * k, feet[1] - 1.0f * k, paint)
    }

    /** Anel que se fecha sobre o ponto de batida: bater quando ele encosta na bola. */
    private fun drawTiming(canvas: Canvas) {
        val path = match.path!!
        val left = path.duration - match.time
        val p = project(path.to)
        val radius = context.dp(16) + (left.coerceIn(0.0, 1.0) * context.dp(110)).toFloat()
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = context.dp(4).toFloat()
        paint.color = if (left < 0.15) Palette.ball else Palette.text
        canvas.drawCircle(p[0], p[1], radius, paint)
    }

    private fun drawBall(canvas: Canvas, ball: Vec3) {
        val p = project(ball)
        val s = project(Vec3(ball.x, ball.y, 0.0))
        val r = (0.13f * p[2]).coerceAtLeast(context.dp(4).toFloat())
        paint.style = Paint.Style.FILL
        paint.color = 0x66000000
        canvas.drawOval(s[0] - r, s[1] - r * 0.4f, s[0] + r, s[1] + r * 0.4f, paint)
        paint.color = Palette.ball
        canvas.drawCircle(p[0], p[1], r, paint)
    }
}
