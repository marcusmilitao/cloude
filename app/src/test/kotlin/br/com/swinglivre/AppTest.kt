package br.com.swinglivre

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.hardware.Sensor
import android.hardware.SensorManager
import android.os.Looper
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import br.com.swinglivre.core.Drill
import br.com.swinglivre.core.Level
import br.com.swinglivre.core.Match
import br.com.swinglivre.core.Shot
import br.com.swinglivre.core.ShotType
import br.com.swinglivre.core.Spin
import br.com.swinglivre.core.Sport
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.SensorEventBuilder
import org.robolectric.shadows.ShadowChoreographer
import org.robolectric.shadows.ShadowSensor
import java.io.File
import java.util.concurrent.TimeUnit
import kotlin.math.PI
import kotlin.math.sin

/** Abre as telas de verdade. As capturas ficam em app/build/screens. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w400dp-h800dp-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class AppTest {
    private lateinit var app: MainActivity
    private lateinit var gyro: Sensor
    private lateinit var accel: Sensor
    private val sensors get() = shadowOf(RuntimeEnvironment.getApplication().getSystemService(Context.SENSOR_SERVICE) as SensorManager)
    private var nanos = 1_000_000_000L

    @Before fun launch() {
        // Sem isto os quadros de animação se encadeiam sem fim num só idle().
        ShadowChoreographer.setPaused(true)
        gyro = ShadowSensor.newInstance(Sensor.TYPE_GYROSCOPE)
        accel = ShadowSensor.newInstance(Sensor.TYPE_ACCELEROMETER)
        shadowOf(gyro).setMaximumRange(34.9f)
        sensors.addSensor(gyro)
        sensors.addSensor(accel)
        // Sem visible(): com o Choreographer pausado, um redesenho pendente bloquearia a fila principal.
        app = Robolectric.buildActivity(MainActivity::class.java).create().start().resume().get()
    }

    private fun views(v: View): Sequence<View> = sequence {
        yield(v)
        if (v is ViewGroup) for (i in 0 until v.childCount) yieldAll(views(v.getChildAt(i)))
    }

    private fun texts() = views(app.window.decorView).filterIsInstance<TextView>().map { it.text.toString() }.toList()

    private fun capture(name: String, width: Int = 800, height: Int = 1600) {
        val root = app.window.decorView
        root.measure(View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(height, View.MeasureSpec.EXACTLY))
        root.layout(0, 0, width, height)
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        root.draw(Canvas(bitmap))
        val file = File("build/screens/$name.png").apply { parentFile!!.mkdirs() }
        file.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    /** Celular deitado girando em torno da vertical: a gravidade fica parada no eixo Z do aparelho. */
    private fun move(seconds: Double, omega: (Double) -> Double) {
        val n = (seconds / 0.005).toInt()
        repeat(n) {
            nanos += 5_000_000
            fun send(s: Sensor, z: Double) = sensors.sendSensorEventToListeners(
                SensorEventBuilder.newBuilder().setSensor(s).setTimestamp(nanos).setValues(floatArrayOf(0f, 0f, z.toFloat())).build())
            send(accel, 9.81)
            send(gyro, omega(it / n.toDouble()))
        }
        shadowOf(Looper.getMainLooper()).idle()
    }

    private fun swing(peak: Double) {
        move(0.5) { 0.0 }
        move(0.35) { peak * sin(PI * it) }
        move(1.0) { 0.0 }
    }

    private fun shot(type: ShotType, ball: Double) = Shot(type, Spin.TOPSPIN, ball / 1.35, ball, false)

    @Test fun sensorsDriveFreePractice() {
        app.open(PracticeScreen(app, null))
        swing(24.0)
        swing(-20.0)
        assertTrue(texts().toString(), texts().any { it.startsWith("Backhand") })
        assertEquals(setOf(ShotType.FOREHAND, ShotType.BACKHAND), app.history.types(Sport.TENNIS).map { it.type }.toSet())
        capture("treino")
        app.close()
        swing(24.0)
        assertEquals("sensores continuam ligados fora do treino", 2, app.history.types(Sport.TENNIS).sumOf { it.shots })
    }

    @Test fun recordedSwingIsSavedAndReplayed() {
        app.open(AnalysisScreen(app))
        app.open(RecordScreen(app))
        shadowOf(Looper.getMainLooper()).idleFor(3, TimeUnit.SECONDS)
        swing(24.0)
        assertTrue(texts().toString(), "Ver o impacto" in texts())
        views(app.window.decorView).first { it is TextView && it.text == "Ver o impacto" }.performClick()
        capture("replay")
        val saved = app.history.replays(Sport.TENNIS).single()
        val swing = app.history.replay(saved.id)!!
        assertEquals(saved.shot.headKmh, swing.samples[swing.contactIndex].speedKmh, 0.01)
        app.close()
        capture("analises")
        app.history.deleteReplay(saved.id)
        assertTrue(app.history.replays(Sport.TENNIS).isEmpty())
    }

    @Test fun drillRestsAndEnds() {
        val screen = PracticeScreen(app, Drill.custom(ShotType.FOREHAND, 2, 3, 5))
        app.open(screen)
        repeat(3) { screen.onShot(shot(ShotType.FOREHAND, 80.0)) }
        assertTrue(texts().toString(), texts().any { it.startsWith("Descanso") })
        capture("exercicio")
        shadowOf(Looper.getMainLooper()).idleFor(6, TimeUnit.SECONDS)
        repeat(3) { screen.onShot(shot(ShotType.FOREHAND, 80.0)) }
        assertTrue(texts().toString(), texts().any { it.startsWith("Concluído") })
    }

    @Test fun menusOpen() {
        capture("inicio")
        for ((type, speed) in listOf(ShotType.FOREHAND to 96.0, ShotType.BACKHAND to 81.0, ShotType.OVERHEAD to 132.0)) app.history.add(Sport.TENNIS, shot(type, speed))
        for ((name, screen) in listOf("exercicios" to DrillsScreen(app), "progresso" to ProgressScreen(app), "ajustes" to SettingsScreen(app))) {
            app.open(screen)
            capture(name)
            app.close()
        }
    }

    @Config(qualifiers = "w800dp-h400dp-xhdpi")
    @Test fun simulatorPlaysToTheEnd() {
        val screen = SimulatorScreen(app, Level.MEDIUM)
        app.open(screen)
        val m = screen.match
        var captured = false
        repeat(200_000) {
            if (m.phase == Match.Phase.OVER) return@repeat
            screen.advance(0.016)
            if (m.phase == Match.Phase.MY_SERVE || m.phase == Match.Phase.INCOMING && m.time >= m.path!!.duration) screen.onShot(shot(m.expected, 90.0))
            if (!captured && m.phase == Match.Phase.INCOMING && m.time > m.path!!.duration * 0.75) { capture("simulador", 1600, 800); captured = true }
        }
        assertEquals(Match.Phase.OVER, m.phase)
        capture("simulador_fim", 1600, 800)
    }
}
