package br.com.carrolivre

import android.Manifest
import android.app.Application
import android.app.KeyguardManager
import android.content.Intent
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts.RequestPermission
import androidx.activity.result.contract.ActivityResultContracts.StartActivityForResult
import androidx.activity.viewModels
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import br.com.carrolivre.core.AccessDenied
import br.com.carrolivre.core.Car
import br.com.carrolivre.core.CarService
import br.com.carrolivre.core.Climate
import br.com.carrolivre.core.CommandResult
import br.com.carrolivre.core.Credentials
import br.com.carrolivre.core.Guard
import br.com.carrolivre.core.Snapshot
import java.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

enum class Tab(val label: String) { CAR("Carro"), TRIPS("Viagens"), LOG("Diário"), SETTINGS("Ajustes") }

class CarModel(app: Application) : AndroidViewModel(app) {
    val garage = app.garage
    val settings = garage.settings
    var signedIn by mutableStateOf(garage.signedIn); private set
    var car by mutableStateOf(garage.car); private set
    var snapshot by mutableStateOf(car?.let(garage.db::last)); private set
    /** O que está acontecendo agora; enquanto existir, os botões ficam travados. */
    var busy by mutableStateOf<String?>(null); private set
    var message by mutableStateOf<String?>(null)
    var tab by mutableStateOf(Tab.CAR)
    var climateOpen by mutableStateOf(false)
    var refuelOpen by mutableStateOf(false)
    /** Foto aberta na tela das câmeras. */
    var photo by mutableStateOf<SavedPhoto?>(null)
    /** Muda quando dados locais mudam, para as telas relerem. */
    var version by mutableIntStateOf(0); private set

    fun changed() { version++ }

    private fun task(label: String, work: suspend () -> Unit) {
        if (busy != null) return
        busy = label
        viewModelScope.launch {
            try { work() } catch (e: AccessDenied) { message = e.message; changed() }
            catch (e: IOException) { message = if (e is br.com.carrolivre.core.CarException) e.message else "Sem conexão com a Hyundai. Confira a internet." }
            finally { busy = null }
        }
    }

    fun signIn(email: String, password: String, pin: String) = task("Entrando…") {
        withContext(Dispatchers.IO) { garage.signIn(Credentials(email.trim(), password, pin)) }
        entered()
        load(wake = false)
    }

    fun startDemo() { garage.startDemo(); entered(); refresh(false) }

    private fun entered() {
        signedIn = true
        car = garage.car
        snapshot = car?.let(garage.db::last)
        tab = Tab.CAR
        reschedule()
    }

    fun reschedule() { WatchWorker.schedule(getApplication()); Reminders.schedule(getApplication()); changed() }

    fun signOut(erase: Boolean) {
        garage.signOut(erase)
        signedIn = false; car = null; snapshot = null; photo = null
        reschedule()
    }

    fun select(c: Car) { settings.selected = c.id; car = c; photo = null; snapshot = garage.db.last(c); changed(); refresh(false) }

    /** Ao abrir o app. Com login recusado não insiste, para não bloquear a conta. */
    fun autoRefresh() { if (signedIn && !settings.blocked) refresh(false) }

    fun refresh(wake: Boolean) = task(if (wake) "Falando com o carro (uns 30 s)…" else "Atualizando…") { load(wake) }

    private suspend fun load(wake: Boolean) {
        val c = car ?: return
        val s = withContext(Dispatchers.IO) { garage.read(c, wake) }
        if (car == c) snapshot = s
        changed()
    }

    fun command(label: String, done: String, block: CarService.(Car) -> String) = task(label) {
        val c = car ?: return@task
        val result = withContext(Dispatchers.IO) { garage.execute(c, command = block) }
        message = when (result) {
            CommandResult.DONE -> done
            CommandResult.REFUSED -> "O carro recusou o comando. Confira portas fechadas, motor desligado e chave fora do carro."
            else -> "O carro não confirmou. Confira antes de repetir."
        }
        // O aviso do comando vale mais que uma falha ao reler o estado.
        try { load(wake = false) } catch (_: IOException) {}
    }

    fun takePhoto() = task("Pedindo a foto ao carro (até 2 min)…") {
        val c = car ?: return@task
        val taken = withContext(Dispatchers.IO) { garage.photo(c) }
        changed()
        if (car == c && tab == Tab.CAR) photo = taken else message = "A foto das câmeras chegou."
    }

    fun delete(p: SavedPhoto) { garage.db.remove(p); photo = null; changed() }

    fun startClimate(c: Climate) = command(if (car?.startsEngine == false) "Ligando a climatização…" else "Ligando o motor…",
        (if (car?.startsEngine == false) "Climatização ligada" else "Motor ligado") + " por até ${c.minutes} min.") { startClimate(it, c) }

    fun guard(on: Boolean) {
        val c = car ?: return
        val s = snapshot
        if (on && s?.place == null && s?.odometer == null) { message = "Atualize o carro antes de ligar o modo vigia."; return }
        settings.setGuard(c, if (on) Guard(s?.odometer, s?.place) else null)
        settings.setSent(c, settings.sent(c) - "moved")
        if (on && !settings.watch) settings.watch = true
        reschedule()
    }

    fun open(intent: Intent) {
        val screen = intent.getStringExtra("screen") ?: return
        intent.removeExtra("screen")
        if (!signedIn) return
        intent.getStringExtra("car")?.let { id -> settings.cars.firstOrNull { it.id == id }?.takeIf { it != car }?.let(::select) }
        tab = if (screen == "refuel" || screen == "log") Tab.LOG else Tab.CAR
        photo = null
        climateOpen = screen == "climate"
        refuelOpen = screen == "refuel"
    }
}

class MainActivity : ComponentActivity() {
    private val model by viewModels<CarModel> { viewModelFactory { initializer { CarModel(application) } } }
    private var afterUnlock: (() -> Unit)? = null
    private val confirm = registerForActivityResult(StartActivityForResult()) {
        if (it.resultCode == RESULT_OK) afterUnlock?.invoke()
        afterUnlock = null
    }
    private val permission = registerForActivityResult(RequestPermission()) { model.changed() }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        model.open(intent)
        setContent { AppTheme { Screens(model, ::authenticate, ::askNotifications) } }
    }

    override fun onNewIntent(intent: Intent) { super.onNewIntent(intent); setIntent(intent); model.open(intent) }
    override fun onStart() {
        super.onStart()
        // Voltando da digital há um comando esperando: atualizar agora o faria ser descartado.
        if (afterUnlock == null) model.autoRefresh()
    }

    /** Digital, rosto ou senha do celular antes de destrancar, abrir vidros ou ligar o carro. */
    @Suppress("DEPRECATION")
    private fun authenticate(reason: String, action: () -> Unit) {
        val ask = getSystemService(KeyguardManager::class.java).createConfirmDeviceCredentialIntent("Carro Livre", reason)
        if (model.settings.demo) action()
        else if (ask == null) model.message = "Ative um bloqueio de tela no celular para usar este comando."
        else { afterUnlock = action; confirm.launch(ask) }
    }

    private fun askNotifications() {
        if (Build.VERSION.SDK_INT >= 33 && !Notifications.allowed(this)) permission.launch(Manifest.permission.POST_NOTIFICATIONS)
    }
}
