package br.com.carrolivre

import android.app.Application
import android.content.Context
import br.com.carrolivre.core.AccessDenied
import br.com.carrolivre.core.BluelinkBrazil
import br.com.carrolivre.core.Car
import br.com.carrolivre.core.CarException
import br.com.carrolivre.core.CarService
import br.com.carrolivre.core.CommandResult
import br.com.carrolivre.core.Credentials
import br.com.carrolivre.core.DemoCar
import br.com.carrolivre.core.Snapshot
import java.io.IOException

class CarApp : Application() {
    val garage by lazy { Garage(this) }
    override fun onCreate() {
        super.onCreate()
        Notifications.createChannels(this)
    }
}

val Context.garage get() = (applicationContext as CarApp).garage

/** Conta, carros e dados locais. Telas e tarefas em segundo plano usam a mesma instância. */
class Garage(context: Context) {
    val settings = Settings(context)
    val db = Database(context)
    private val vault = Vault(context)
    private var current: CarService? = null

    val signedIn get() = settings.demo || service() != null
    val car: Car? get() = settings.cars.let { all -> all.firstOrNull { it.id == settings.selected } ?: all.firstOrNull() }

    @Synchronized
    fun service(): CarService? {
        current?.let { return it }
        return (if (settings.demo) DemoCar() else vault.load()?.let { connect(it) }).also { current = it }
    }

    /** Para testes: troca a Hyundai por outro serviço. */
    @Synchronized
    internal fun use(service: CarService) { current = service; settings.cars = service.cars() }

    private fun connect(secret: Secret) = BluelinkBrazil(secret.credentials, secret.session,
        onSession = { vault.save(Secret(secret.credentials, it)) })

    /** Só guarda a senha depois que a Hyundai aceita o login. */
    fun signIn(credentials: Credentials) {
        var session: br.com.carrolivre.core.Session? = null
        val cars = BluelinkBrazil(credentials, onSession = { session = it }).cars()
        if (cars.isEmpty()) throw CarException("Esta conta não tem nenhum carro com Bluelink.")
        val secret = Secret(credentials, session)
        synchronized(this) {
            vault.save(secret)
            settings.demo = false
            settings.blocked = false
            settings.cars = cars
            current = connect(secret)
        }
    }

    @Synchronized
    fun startDemo() {
        settings.demo = true
        current = DemoCar().also { settings.cars = it.cars() }
    }

    @Synchronized
    fun signOut(eraseHistory: Boolean) {
        val demo = settings.demo
        if (demo || eraseHistory) settings.cars.forEach { db.forget(it.id); settings.setGuard(it, null); settings.setSent(it, emptySet()) }
        vault.clear()
        settings.demo = false
        settings.cars = emptyList()
        settings.selected = null
        current = null
    }

    fun read(car: Car, wake: Boolean): Snapshot = guarded { s -> (if (wake) s.fresh(car) else s.cached(car)).also { db.record(car, it) } }

    /** Guarda a foto assim que chega, mesmo que a tela já tenha fechado. */
    fun photo(car: Car): SavedPhoto = guarded { s -> db.add(car, s.photo(car)) }

    /** Envia o comando uma vez e acompanha a resposta do carro por até 90 s. */
    fun execute(car: Car, pause: (Long) -> Unit = Thread::sleep, command: CarService.(Car) -> String): CommandResult = guarded { s ->
        val id = s.command(car)
        repeat(18) {
            val result = try { s.commandResult(car, id) } catch (_: AccessDenied) { return@guarded CommandResult.UNKNOWN }
                catch (_: IOException) { CommandResult.PENDING } // o comando já foi; só a consulta falhou
            if (result != CommandResult.PENDING && result != CommandResult.UNKNOWN) return@guarded result
            pause(5_000)
        }
        CommandResult.NO_ANSWER
    }

    private fun <T> guarded(use: (CarService) -> T): T {
        val s = service() ?: throw CarException("Entre na sua conta.")
        return try { use(s) } catch (e: AccessDenied) { settings.blocked = true; throw e }
    }
}
