package br.com.acordazumbi

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.hardware.Sensor
import android.hardware.SensorManager
import android.os.Looper
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import br.com.acordazumbi.core.*
import br.com.swinglivre.core.Vec3
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.android.controller.ActivityController
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.SensorEventBuilder
import org.robolectric.shadows.ShadowAlertDialog
import org.robolectric.shadows.ShadowChoreographer
import org.robolectric.shadows.ShadowSensor
import java.io.File
import java.util.concurrent.CopyOnWriteArrayList
import kotlin.concurrent.thread

/** Abre as telas de verdade. As capturas ficam em zumbi/build/screens. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w400dp-h800dp-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class AppTest {
    private lateinit var controller: ActivityController<MainActivity>
    private lateinit var app: MainActivity
    private lateinit var gyro: Sensor
    private lateinit var accel: Sensor
    private val sensors get() = shadowOf(RuntimeEnvironment.getApplication().getSystemService(Context.SENSOR_SERVICE) as SensorManager)
    private var nanos = 1_000_000_000L

    @Before fun launch() {
        ShadowChoreographer.setPaused(true)
        gyro = ShadowSensor.newInstance(Sensor.TYPE_GYROSCOPE)
        accel = ShadowSensor.newInstance(Sensor.TYPE_ACCELEROMETER)
        sensors.addSensor(gyro)
        sensors.addSensor(accel)
        controller = Robolectric.buildActivity(MainActivity::class.java).create().start().resume()
        app = controller.get()
    }

    @After fun quit() { controller.pause().stop().destroy() }

    private fun views(v: View): Sequence<View> = sequence {
        yield(v)
        if (v is ViewGroup) for (i in 0 until v.childCount) yieldAll(views(v.getChildAt(i)))
    }
    private fun texts() = views(app.window.decorView).filterIsInstance<TextView>().map { it.text.toString() }.toList()
    private fun tap(label: String) = views(app.window.decorView).filterIsInstance<TextView>().first { it.text.startsWith(label) }
        .let { v -> generateSequence<View>(v) { it.parent as? View }.first { it.hasOnClickListeners() } }.performClick()
    private fun hold(label: String) = views(app.window.decorView).filterIsInstance<HoldButton>().first { label in it.contentDescription }.performClick()

    private fun idle() = shadowOf(Looper.getMainLooper()).idle()
    private fun wait(what: String, test: () -> Boolean) {
        repeat(400) { idle(); if (test()) return; Thread.sleep(10) }
        fail("esperando $what; na tela: ${texts()}")
    }

    private fun capture(name: String, height: Int = 1600) {
        val root = app.window.decorView
        root.measure(View.MeasureSpec.makeMeasureSpec(800, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(height, View.MeasureSpec.EXACTLY))
        root.layout(0, 0, 800, height)
        save(name, Bitmap.createBitmap(800, height, Bitmap.Config.ARGB_8888).also { root.draw(Canvas(it)) })
    }
    private fun save(name: String, b: Bitmap) = File("build/screens/$name.png").apply { parentFile!!.mkdirs() }
        .outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) }

    /** Celular quase deitado, apontando para a frente; [turn] gira em torno da vertical. */
    private fun move(seconds: Double, turn: (Double) -> Double) {
        val n = (seconds / 0.005).toInt()
        repeat(n) {
            nanos += 5_000_000
            fun send(s: Sensor, z: Double) = sensors.sendSensorEventToListeners(
                SensorEventBuilder.newBuilder().setSensor(s).setTimestamp(nanos).setValues(floatArrayOf(0f, 0f, z.toFloat())).build())
            send(accel, 9.81)
            send(gyro, turn(it / n.toDouble()))
        }
    }

    private class Tv(port: Int) {
        val got = CopyOnWriteArrayList<String>()
        val link = WebSocketLink.connect("127.0.0.1", port).also { l -> thread(isDaemon = true) { l.readLoop { got += it } }; l.send("screen|tela-de-teste") }
        fun last(s: String) = got.lastOrNull { it.startsWith("{\"t\":\"s\"") }?.contains(s) == true
    }

    private fun approve() {
        wait("pedido") { ShadowAlertDialog.getLatestAlertDialog()?.isShowing == true }
        // Com o Choreographer pausado, o desenho pendente do diálogo segura a fila; por isso o ouvinte é chamado direto.
        val dialog = ShadowAlertDialog.getLatestAlertDialog()
        fun Any.field(name: String): Any = generateSequence<Class<*>>(javaClass) { it.superclass }.firstNotNullOf { c -> c.declaredFields.find { it.name == name } }
            .apply { isAccessible = true }.get(this)
        val click = (dialog.field("mAlert").field("mButtonPositiveMessage") as android.os.Message).obj as android.content.DialogInterface.OnClickListener
        click.onClick(dialog, android.content.DialogInterface.BUTTON_POSITIVE)
        dialog.dismiss()
    }

    private fun port(): Int {
        val field = ConnectScreen::class.java.getDeclaredField("host").apply { isAccessible = true }
        return (field.get(app.top) as Host).session.port
    }

    @Test fun phoneIsTheSwordAndTheTvShowsTheGame() {
        app.store.difficulty = Difficulty.EASY
        capture("inicio", 1900)
        tap("Jogar")
        capture("seguranca")
        tap("Tudo pronto")
        capture("conectar")
        val tv = Tv(port())
        approve()
        wait("tela conectada") { "Escolher a fase" in texts() }
        assertTrue(tv.got.any { "data:image/png;base64," in it })
        tap("Escolher a fase")
        capture("fases", 1700)
        wait("mapa na TV") { tv.last("\"m\":\"MAP\"") }
        tap("Jogar: Vila Soneca 1")
        wait("preparar") { tv.last("\"m\":\"READY\"") }
        // Parada, apontando para a tela, a espada se centraliza sozinha.
        val until = System.nanoTime() + 12_000_000_000L
        while (!tv.last("\"m\":\"PLAY\"") && System.nanoTime() < until) { move(0.2) { 0.0 }; idle(); Thread.sleep(100) }
        assertTrue("começou", tv.last("\"m\":\"PLAY\""))
        idle()
        capture("espada")
        app.onBackPressed()
        assertTrue("voltar não encerra", app.top is PlayScreen)
        move(0.25) { 14 * kotlin.math.sin(Math.PI * it) }
        wait("golpe na TV") { tv.got.any { "\"k\":\"SWISH\"" in it } }
        hold("pausar")
        wait("pausa") { "Pausa" in texts() && tv.last("\"m\":\"PAUSE\"") }
        capture("pausa")
        hold("sair")
        wait("volta às fases") { tv.last("\"m\":\"MAP\"") && app.top is StagesScreen }
        app.close()
        app.close()
        wait("TV desconectada") { !tv.link.open }
    }

    @Test fun secondPhoneJoinsPlaysAndEarnsAwards() {
        val session = Session({ null }, object : SessionListener {
            override fun onJoin(request: JoinRequest) { assertEquals("Jogador 1", request.name); Thread.sleep(700); request.approve() }
        }, 18180)
        session.setHost(Profile("Ana", BladeKind.FIREFLY, ""), IntArray(Stage.COUNT))
        app.safetyShown = true
        tap("Entrar no jogo de outro")
        wait("entrada") { "Você entrou!" in texts() }
        capture("dupla")
        assertEquals("Jogador 1", session.partner)
        session.play(0, Difficulty.EASY)
        wait("preparar") { "Prepare-se" in texts() }
        session.close()
        wait("queda") { "A conexão caiu" in texts() }
    }

    @Test fun photoBecomesCartoonAndCanBeErased() {
        val photo = System.getenv("FACE_PHOTO")?.let { BitmapFactory.decodeFile(it) } ?: Bitmap.createBitmap(600, 800, Bitmap.Config.ARGB_8888).also {
            val c = Canvas(it); val p = Paint(Paint.ANTI_ALIAS_FLAG)
            c.drawColor(Color.rgb(120, 150, 170))
            p.color = Color.rgb(60, 40, 30); c.drawOval(130f, 130f, 470f, 560f, p)
            p.color = Color.rgb(205, 155, 125); c.drawOval(160f, 200f, 440f, 600f, p)
            p.color = Color.WHITE; c.drawOval(220f, 350f, 280f, 385f, p); c.drawOval(320f, 350f, 380f, 385f, p)
            p.color = Color.BLACK; c.drawCircle(250f, 367f, 14f, p); c.drawCircle(350f, 367f, 14f, p)
            p.color = Color.rgb(170, 60, 70); c.drawOval(250f, 490f, 350f, 525f, p)
        }
        val file = File(app.cacheDir, "teste.png").also { f -> f.outputStream().use { photo.compress(Bitmap.CompressFormat.PNG, 100, it) } }
        val player = app.store.player
        val loaded = Photo.load(app, android.net.Uri.fromFile(file))!!
        app.open(HeroScreen(app, player))
        app.open(CropScreen(app, player, loaded))
        capture("recorte")
        tap("Virar desenho")
        wait("desenho") { "Usar este desenho" in texts() }
        capture("desenho")
        assertNull("nada é salvo antes de confirmar", app.store.face(player))
        tap("Usar este desenho")
        assertNotNull(app.store.face(player))
        capture("heroi", 2900)
        save("avatar", AvatarArt.draw(player, app.store.face(player)))
        tap("Apagar o rosto")
        assertNull(app.store.face(player))
        assertTrue(File(app.filesDir, "rostos").list()!!.isEmpty())
    }

    @Test fun profilesKeepTheirOwnProgress() {
        val s = app.store
        s.player.progress.apply(StageResult(0, 3, false, Difficulty.NORMAL, 500, 60, 25, 1, 20, listOf(60, 10, 0, 0), listOf(0, 2, 4)))
        s.save()
        val second = s.add("Beto")
        second.hat = Hat.CAP
        s.save()
        val back = Store(app)
        assertEquals(listOf(3, 0), back.players.map { it.progress.totalStars })
        assertEquals("Beto", back.player.name)
        assertEquals(Hat.CAP, back.player.hat)
        s.choose(s.players[0])
        for ((name, screen) in listOf("conquistas" to AwardsScreen(app), "espadas" to BladesScreen(app), "pessoas" to PlayersScreen(app), "ajustes" to SettingsScreen(app))) {
            app.open(screen); capture(name); app.close()
        }
        // Folha com todos os chapéus e cabelos.
        val sheet = Bitmap.createBitmap(1600, 1000, Bitmap.Config.ARGB_8888)
        val c = Canvas(sheet); c.drawColor(Palette.background)
        for (h in Hat.entries) {
            val i = h.ordinal
            c.drawBitmap(AvatarArt.draw(Player("x", "x", i % 6, i % 5, i, i % 6, h), null), i % 4 * 400f, i / 4 * 500f, null)
        }
        save("avatares", sheet)
    }
}
