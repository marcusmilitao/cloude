package br.com.carrolivre

import android.app.Activity
import android.app.KeyguardManager
import android.app.NotificationManager
import android.graphics.Bitmap
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.lifecycle.Lifecycle
import androidx.test.core.app.ApplicationProvider
import androidx.work.Configuration
import androidx.work.testing.WorkManagerTestInitHelper
import br.com.carrolivre.core.Alert
import br.com.carrolivre.core.AlertKind
import br.com.carrolivre.core.Car
import br.com.carrolivre.core.CarException
import br.com.carrolivre.core.CarService
import br.com.carrolivre.core.CommandResult
import br.com.carrolivre.core.DemoCar
import br.com.carrolivre.core.Guard
import br.com.carrolivre.core.PinDenied
import br.com.carrolivre.core.Place
import br.com.carrolivre.core.Refuel
import br.com.carrolivre.core.Snapshot
import androidx.test.espresso.IdlingPolicies
import java.io.File
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime
import java.util.concurrent.TimeUnit
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.ExternalResource
import org.junit.rules.RuleChain
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Demonstração com relógio e falhas sob controle do teste. */
class FakeCar(private val inner: DemoCar) : CarService by inner {
    var wakes = 0; var sent = 0; var reads = 0; var unreachable = false
    var results = ArrayDeque<CommandResult>()
    override fun fresh(car: Car): Snapshot { wakes++; if (unreachable) throw CarException("sem sinal"); return inner.fresh(car) }
    override fun cached(car: Car): Snapshot { reads++; return inner.cached(car) }
    override fun lock(car: Car): String { sent++; return inner.lock(car) }
    override fun unlock(car: Car): String { sent++; return inner.unlock(car) }
    override fun commandResult(car: Car, id: String) = results.removeFirstOrNull() ?: CommandResult.DONE
}

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class MonitorTest {
    private val app = ApplicationProvider.getApplicationContext<CarApp>()
    private var time = Instant.now()
    private val fake = FakeCar(DemoCar(now = { time }))
    private val garage = app.garage.apply { use(fake) }
    private val car = garage.car!!
    private val got = mutableListOf<Alert>()
    private fun poll() = Monitor(garage, { _, a -> got += a }, { time }).check(car).let { got.map { it.kind }.also { got.clear() } }

    @Test fun `destrancado avisa uma vez, acorda o carro uma vez e volta a avisar depois de trancar`() {
        assertEquals(listOf(AlertKind.UNLOCKED, AlertKind.OPEN), poll())
        assertEquals(1, fake.wakes)
        repeat(4) { time = time.plusSeconds(1800); assertEquals(emptyList<AlertKind>(), poll()) }
        assertEquals(1, fake.wakes)
        fake.lock(car); fake.windows(car, false); time = time.plusSeconds(1800); assertTrue(poll().isEmpty())
        fake.unlock(car); time = time.plusSeconds(1800)
        assertEquals(listOf(AlertKind.UNLOCKED), poll())
    }

    @Test fun `carro sem sinal avisa com a ressalva`() {
        fake.unreachable = true
        Monitor(garage, { _, a -> got += a }, { time }).check(car)
        assertTrue(got.all { "última leitura" in it.text }); assertEquals(2, got.size)
        got.clear(); time = time.plusSeconds(1800)
        assertTrue(poll().isEmpty()); assertEquals(1, fake.wakes)
    }

    @Test fun `modo vigia avisa quando o carro sai`() {
        fake.lock(car); fake.windows(car, false)
        garage.settings.setGuard(car, Guard(12480.4, Place(-23.5614, -46.6559)))
        assertTrue(poll().isEmpty())
        garage.settings.setGuard(car, Guard(12400.0, null))
        assertEquals(listOf(AlertKind.MOVED), poll()); assertTrue(poll().isEmpty())
    }

    @Test fun `comando vai uma vez so mesmo demorando`() {
        fake.results.addAll(listOf(CommandResult.UNKNOWN, CommandResult.PENDING, CommandResult.DONE))
        assertEquals(CommandResult.DONE, garage.execute(car, {}) { lock(it) })
        assertEquals(1, fake.sent)
        fake.results.addAll(List(30) { CommandResult.PENDING })
        assertEquals(CommandResult.NO_ANSWER, garage.execute(car, {}) { lock(it) })
    }

    @Test @GraphicsMode(GraphicsMode.Mode.NATIVE) fun `recorta cada vista e sair apaga as fotos`() {
        val saved = garage.db.add(car, DemoCar().photo(car))
        val sizes = br.com.carrolivre.core.Photo.View.entries.map { v -> crop(garage.db.file(saved), saved.sizes, v)!!.let { it.width to it.height } }
        assertEquals(List(4) { 480 to 360 } + (316 to 360), sizes)
        // medidas que não batem com o arquivo: mostra tudo em vez de falhar
        assertEquals(2236, crop(garage.db.file(saved), br.com.carrolivre.core.Photo.DEFAULT, br.com.carrolivre.core.Photo.View.TOP)!!.width)
        garage.signOut(eraseHistory = true)
        assertFalse(garage.db.file(saved).exists())
    }

    @Test fun `atualizar da versao 1 mantem o diario`() {
        val path = app.getDatabasePath("carro.db")
        garage.db.add(car, Refuel(0, LocalDate.now(), 100.0, 10.0, 60.0, true))
        garage.db.writableDatabase.apply { execSQL("DROP TABLE photo"); version = 1 }
        garage.db.close()
        val updated = Database(app)
        assertEquals(1, updated.refuels(car).size); assertTrue(updated.photos(car).isEmpty()); assertTrue(path.exists())
        updated.close()
    }

    @Test fun `PIN errado nao para a vigilancia`() {
        runCatching { garage.execute(car, {}) { throw PinDenied() } }
        assertFalse(garage.settings.blocked)
    }

    @Test fun `notificacao de destrancado traz o botao Trancar`() {
        shadowOf(app).grantPermissions(android.Manifest.permission.POST_NOTIFICATIONS)
        Notifications.alert(app, car, Alert(AlertKind.UNLOCKED, "k", "t", "x"))
        val n = shadowOf(app.getSystemService(NotificationManager::class.java)).allNotifications.single()
        assertEquals("Trancar", n.actions.single().title)
    }

    @Test fun `proximo lembrete respeita os dias`() {
        val friday = ZonedDateTime.of(2026, 12, 25, 8, 0, 0, 0, ZoneId.of("America/Sao_Paulo"))
        assertEquals("2026-12-28T07:30", Reminder(7, 30, (1..5).toSet()).next(friday)!!.toLocalDateTime().toString())
        assertEquals("2026-12-25T08:01", Reminder(8, 1, setOf(5)).next(friday)!!.toLocalDateTime().toString())
        assertEquals("2027-01-01T08:00", Reminder(8, 0, setOf(5)).next(friday)!!.toLocalDateTime().toString())
        assertNull(Reminder(8, 0, emptySet()).next(friday))
    }

    @Test fun `numeros e datas digitados em portugues`() {
        assertEquals(listOf(1234.5, 1234.5, 45.32, 12480.0, 45.0, null, null), listOf("1.234,5", "1234,5", "45.32", "12.480", "45", "abc", "").map(::number))
        assertEquals(LocalDate.of(2026, 12, 5), date("5/12/2026")); assertNull(date("31/02/x"))
    }
}

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w400dp-h860dp-xhdpi")
class ScreensTest {
    private val app get() = ApplicationProvider.getApplicationContext<CarApp>()
    private val compose = createAndroidComposeRule<MainActivity>()
    @get:Rule val rules: RuleChain = RuleChain.outerRule(object : ExternalResource() {
        override fun before() {
            IdlingPolicies.setMasterPolicyTimeout(8, TimeUnit.SECONDS) // o padrão de 60 s só atrasa a falha
            WorkManagerTestInitHelper.initializeTestWorkManager(app, Configuration.Builder().build())
        }
    }).around(compose)

    private fun shot(name: String, dialog: Boolean = false) {
        compose.waitForIdle()
        lateinit var image: Bitmap
        compose.runOnUiThread {
            val view = if (dialog) org.robolectric.shadows.ShadowDialog.getLatestDialog().window!!.decorView else compose.activity.window.decorView
            image = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888).also { view.draw(android.graphics.Canvas(it)) }
        }
        File("build/telas").apply { mkdirs() }.resolve("$name.png").outputStream().use { image.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }
    private fun tap(text: String, scroll: Boolean = true) {
        compose.runOnUiThread { compose.activity.model().message = null } // a barra de mensagem pode cobrir o botão
        compose.waitForIdle()
        compose.onNodeWithText(text).apply { if (scroll) performScrollTo() }.performClick(); compose.waitForIdle() }
    private fun waitFor(text: String) = compose.waitUntil(10_000) { runCatching { compose.onNodeWithText(text, substring = true).assertExists() }.isSuccess }
    private fun idle() = compose.waitUntil(10_000) { compose.activityRule.scenario.let { var ok = false; it.onActivity { a -> ok = a.model().busy == null }; ok } }
    private fun MainActivity.model() = androidx.lifecycle.ViewModelProvider(this)[CarModel::class.java]
    private fun demo() { tap("Ver com um carro de demonstração"); waitFor("Destrancado"); idle() }

    @Test fun `percorre o app na demonstracao`() {
        compose.onNodeWithText("Entrar").assertIsNotEnabled()
        shot("1-entrar"); demo(); shot("2-carro")
        tap("Trancar"); waitFor("Trancado"); idle()
        tap("Ligar motor"); shot("3-clima", dialog = true); tap("Está ao ar livre, ligar", false); waitFor("Ar ligado na última leitura"); idle()
        tap("Desligar motor"); waitFor("Motor desligado ·"); idle()
        tap("Ligar motor"); tap("Ligar o ar junto", false); shot("3b-motor", dialog = true); tap("Está ao ar livre, ligar", false); waitFor("Motor ligado ·"); idle()
        compose.onNodeWithText("Ar ligado na última leitura.").assertDoesNotExist()
        tap("Tirar foto agora"); tap("Tirar foto", false); waitFor("Compartilhar"); idle()
        compose.waitUntil(10_000) { runCatching { compose.onNodeWithContentDescription("Câmera: Frente").assertExists() }.isSuccess }; shot("10-camera")
        tap("De cima"); compose.waitUntil(10_000) { runCatching { compose.onNodeWithContentDescription("Câmera: De cima").assertExists() }.isSuccess }; shot("11-camera-cima")
        tap("Compartilhar"); compose.waitUntil(10_000) { File(app.cacheDir, "shared").list().orEmpty().size == 1 }
        val saved = app.garage.db.photos(app.garage.car!!).single()
        tap("Voltar"); tap("Ver fotos (1)"); tap("Apagar")
        compose.onNode(androidx.compose.ui.test.hasText("Apagar") and androidx.compose.ui.test.hasAnyAncestor(isDialog())).performClick(); compose.waitForIdle()
        assertTrue(app.garage.db.photos(app.garage.car!!).isEmpty()); assertFalse(app.garage.db.file(saved).exists())
        tap("Viagens", false); compose.waitUntil(10_000) { runCatching { compose.onNodeWithText("Tempo dirigindo").assertExists() }.isSuccess }
        shot("4-viagens")
        tap("Diário", false)
        listOf(40.0 to 11600.0, 38.5 to 12050.0, 36.2 to 12470.0).forEach { (l, km) -> app.garage.db.add(app.garage.car!!, Refuel(0, LocalDate.now(), km, l, l * 5.99, true)) }
        tap("Registrar abastecimento"); shot("5-abastecer")
        compose.onNodeWithText("Litros").performTextInput("10,5"); compose.onNodeWithText("Valor total (R$)").performTextInput("62,90")
        tap("Salvar"); waitFor("km/l")
        assertEquals(4, app.garage.db.refuels(app.garage.car!!).size)
        tap("Adicionar item"); compose.onNodeWithText("O quê (ex.: revisão)").performTextInput("Revisão"); tap("Salvar"); waitFor("faltam 10.000 km")
        shot("6-diario")
        tap("Ajustes", false); tap("Adicionar horário"); tap("Salvar"); waitFor("07:30, seg, ter, qua, qui, sex"); shot("7-ajustes")
    }

    @Test @Config(qualifiers = "+night") fun `modo escuro`() { demo(); shot("8-escuro") }

    @Test @Config(fontScale = 1.6f) fun `letra grande`() { demo(); shot("9-letra-grande") }

    /** A volta da tela de bloqueio dispara onStart antes do resultado; o comando não pode se perder. */
    @Test fun `destrancar passa pela digital e o comando nao se perde`() {
        val fake = FakeCar(DemoCar())
        app.garage.use(fake)
        shadowOf(app.getSystemService(KeyguardManager::class.java)).apply { setIsDeviceSecure(true); setIsKeyguardSecure(true) }
        compose.activityRule.scenario.onActivity { it.model().apply { javaClass.getDeclaredMethod("entered").apply { isAccessible = true }.invoke(this) } }
        tap("Atualizar"); waitFor("Destrancado"); idle()
        compose.onNodeWithText("Destrancar").performScrollTo().performClick()
        compose.onNode(androidx.compose.ui.test.hasText("Destrancar") and androidx.compose.ui.test.hasAnyAncestor(isDialog())).performClick()
        compose.waitForIdle()
        assertEquals(0, fake.sent)
        val reads = fake.reads
        lateinit var asked: android.content.Intent
        compose.activityRule.scenario.apply {
            onActivity { a -> asked = generateSequence { shadowOf(a).nextStartedActivityForResult }.map { it.intent }.first { "CONFIRM_DEVICE_CREDENTIAL" in it.action.orEmpty() } }
            moveToState(Lifecycle.State.CREATED); moveToState(Lifecycle.State.RESUMED)
            assertEquals("não pode atualizar com um comando esperando", reads, fake.reads)
            onActivity { shadowOf(it).receiveResult(asked, Activity.RESULT_OK, null) }
        }
        compose.waitUntil(10_000) { fake.sent == 1 }
    }
}
