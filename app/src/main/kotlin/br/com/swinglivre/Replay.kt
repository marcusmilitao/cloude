package br.com.swinglivre

import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.view.Choreographer
import android.view.MotionEvent
import android.view.View
import android.widget.LinearLayout
import android.widget.SeekBar
import android.widget.TextView
import br.com.swinglivre.core.Quat
import br.com.swinglivre.core.Swing
import br.com.swinglivre.core.Vec3
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin

class ReplayScreen(app: MainActivity, private val swing: Swing, private val replayId: Long) : Screen(app), Choreographer.FrameCallback {
    private val scene = ReplayView(app, swing)
    private val duration = swing.samples.last().timeMs
    private var position = 0.0
    private var playing = true
    private var lastFrame = 0L
    private lateinit var seek: SeekBar
    private lateinit var play: TextView
    private lateinit var moment: TextView

    override val view = app.column {
        setPadding(app.dp(20), app.dp(12), app.dp(20), app.dp(16))
        val s = swing.shot
        title("${s.type.label} · ${s.spin.label}")
        text("Bola ${s.ballText} km/h · raquete ${s.headText} km/h (estimado)", color = Palette.muted, top = 2)
        addView(scene, LinearLayout.LayoutParams(MATCH, 0, 1f))
        moment = text("", 15, center = true)
        seek = SeekBar(app).apply {
            max = 1000
            contentDescription = "Posição no golpe"
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(bar: SeekBar, value: Int, fromUser: Boolean) {
                    if (fromUser) { pause(); moveTo(value / 1000.0 * duration) }
                }
                override fun onStartTrackingTouch(bar: SeekBar) {}
                override fun onStopTrackingTouch(bar: SeekBar) {}
            })
        }
        addView(seek, LinearLayout.LayoutParams(MATCH, app.dp(40)))
        play = button("Pausar") { if (playing) pause() else resume() }
        button("Ver o impacto", primary = false) { pause(); moveTo(swing.samples[swing.contactIndex].timeMs) }
        button("Apagar", primary = false) { app.history.deleteReplay(replayId); app.close() }
    }

    private fun pause() { playing = false; play.text = "Tocar em câmera lenta" }
    private fun resume() { playing = true; play.text = "Pausar"; if (position >= duration) moveTo(0.0) }

    private fun moveTo(ms: Double) {
        position = ms.coerceIn(0.0, duration)
        val i = swing.samples.indexOfLast { it.timeMs <= position }.coerceAtLeast(0)
        scene.show(i)
        val fromImpact = Math.round(swing.samples[i].timeMs - swing.samples[swing.contactIndex].timeMs)
        moment.text = "${Math.round(swing.samples[i].speedKmh)} km/h na raquete · ${if (fromImpact > 0) "+" else ""}$fromImpact ms do impacto"
        seek.progress = (position / duration * 1000).toInt()
    }

    override fun start() {
        lastFrame = 0L
        moveTo(position)
        Choreographer.getInstance().postFrameCallback(this)
    }

    override fun stop() = Choreographer.getInstance().removeFrameCallback(this)

    override fun doFrame(now: Long) {
        if (playing && lastFrame != 0L) {
            moveTo(position + (now - lastFrame) / 1e6 * 0.25)
            if (position >= duration) pause()
        }
        lastFrame = now
        Choreographer.getInstance().postFrameCallback(this)
    }
}

/**
 * Trajeto em 3D. Os sensores dão a rotação, não a posição da mão; por isso o braço é desenhado
 * girando em torno de um ponto fixo na altura do ombro.
 */
class ReplayView(app: MainActivity, private val swing: Swing) : View(app) {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { strokeCap = Paint.Cap.ROUND }
    private val turn: Quat
    private val tips: List<Vec3>
    private val fastest = swing.samples.maxOf { it.speedKmh }
    private var index = 0
    private var yaw = 0.6
    private var pitch = 0.35
    private var touchX = 0f
    private var touchY = 0f

    init {
        contentDescription = "Replay 3D. Arraste para girar."
        // Gira a cena para que, no impacto, a raquete avance no sentido +Y (a rede).
        val c = swing.contactIndex.coerceIn(1, swing.samples.size - 2)
        val v = tip(swing.samples[c + 1].orientation) - tip(swing.samples[c - 1].orientation)
        turn = Quat.fromRotationVector(Vec3.Z * (PI / 2 - atan2(v.y, v.x)))
        tips = swing.samples.map { point(it.orientation, Vec3.Y * REACH) }
    }

    private fun tip(q: Quat) = q.rotate(Vec3.Y)
    private fun point(q: Quat, local: Vec3) = SHOULDER + turn.rotate(q.rotate(local))

    fun show(i: Int) { index = i; invalidate() }

    private fun project(p: Vec3): FloatArray {
        val q = p - Vec3(0.0, 0.0, 1.1)
        val x = q.x * cos(yaw) - q.y * sin(yaw)
        val depth = q.x * sin(yaw) + q.y * cos(yaw)
        val up = q.z * cos(pitch) - depth * sin(pitch) * -1
        val away = depth * cos(pitch) - q.z * sin(pitch) + CAMERA
        val k = minOf(width, height) * 1.15 / away
        return floatArrayOf((width / 2 + x * k).toFloat(), (height / 2 - up * k).toFloat())
    }

    private fun Canvas.segment(a: Vec3, b: Vec3, color: Int, thickness: Float) {
        val p = project(a); val q = project(b)
        paint.style = Paint.Style.STROKE
        paint.color = color
        paint.strokeWidth = context.dp(thickness).toFloat().coerceAtLeast(1f)
        drawLine(p[0], p[1], q[0], q[1], paint)
    }

    override fun onDraw(canvas: Canvas) {
        for (i in -4..4) {
            val g = i * 0.5
            canvas.segment(Vec3(g, -2.0, 0.0), Vec3(g, 2.0, 0.0), Palette.line, 1f)
            canvas.segment(Vec3(-2.0, g, 0.0), Vec3(2.0, g, 0.0), Palette.line, 1f)
        }
        canvas.segment(Vec3(0.0, 1.2, 0.0), Vec3(0.0, 1.9, 0.0), Palette.muted, 3f)
        canvas.segment(Vec3(-0.15, 1.7, 0.0), Vec3(0.0, 1.9, 0.0), Palette.muted, 3f)
        canvas.segment(Vec3(0.15, 1.7, 0.0), Vec3(0.0, 1.9, 0.0), Palette.muted, 3f)

        for (i in 1 until tips.size) {
            val color = speedColor(swing.samples[i].speedKmh / fastest)
            canvas.segment(tips[i - 1], tips[i], if (i <= index) color else (color and 0x00FFFFFF) or 0x40000000, 4f)
        }
        val hit = project(tips[swing.contactIndex])
        paint.style = Paint.Style.FILL
        paint.color = Palette.ball
        canvas.drawCircle(hit[0], hit[1], context.dp(8).toFloat(), paint)

        val q = swing.samples[index].orientation
        canvas.segment(SHOULDER, point(q, Vec3.Y * GRIP), Palette.muted, 4f)
        canvas.segment(point(q, Vec3.Y * GRIP), point(q, Vec3.Y * (REACH - HEAD_LENGTH)), Palette.text, 4f)
        val outline = Path()
        for (step in 0..24) {
            val a = step / 24.0 * 2 * PI
            val p = project(point(q, Vec3(HEAD_WIDTH * sin(a), REACH - HEAD_LENGTH * cos(a), 0.0)))
            if (step == 0) outline.moveTo(p[0], p[1]) else outline.lineTo(p[0], p[1])
        }
        paint.color = 0x40FFFFFF
        canvas.drawPath(outline, paint)
        paint.style = Paint.Style.STROKE
        paint.color = Palette.text
        paint.strokeWidth = context.dp(3).toFloat()
        canvas.drawPath(outline, paint)
        // Seta perpendicular às cordas: para onde a face aponta.
        canvas.segment(point(q, Vec3.Y * REACH), point(q, Vec3(0.0, REACH, 0.3)), Palette.warn, 3f)
    }

    override fun onTouchEvent(e: MotionEvent): Boolean {
        if (e.action == MotionEvent.ACTION_MOVE) {
            yaw += (touchX - e.x) / width * 3
            pitch = (pitch + (e.y - touchY) / height * 2).coerceIn(-0.1, 1.4)
            invalidate()
        }
        touchX = e.x
        touchY = e.y
        return true
    }

    private companion object {
        val SHOULDER = Vec3(0.0, 0.0, 1.35)
        const val GRIP = 0.45
        const val REACH = 0.95
        const val HEAD_LENGTH = 0.17
        const val HEAD_WIDTH = 0.13
        const val CAMERA = 4.0
    }
}
