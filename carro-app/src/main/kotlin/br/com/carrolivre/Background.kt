package br.com.carrolivre

import android.Manifest
import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.drawable.Icon
import android.os.Build
import androidx.work.Constraints
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.Worker
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import br.com.carrolivre.core.AccessDenied
import br.com.carrolivre.core.Alert
import br.com.carrolivre.core.AlertKind
import br.com.carrolivre.core.AlertRules
import br.com.carrolivre.core.Car
import br.com.carrolivre.core.CommandResult
import br.com.carrolivre.core.Snapshot
import br.com.carrolivre.core.alerts
import java.io.IOException
import java.time.Instant
import java.time.LocalDate
import java.time.ZonedDateTime
import java.util.concurrent.TimeUnit

object Notifications {
    private const val URGENT = "seguranca"
    private const val NORMAL = "cuidados"

    fun createChannels(context: Context) = context.getSystemService(NotificationManager::class.java).createNotificationChannels(listOf(
        NotificationChannel(URGENT, "Segurança do carro", NotificationManager.IMPORTANCE_HIGH),
        NotificationChannel(NORMAL, "Cuidados e lembretes", NotificationManager.IMPORTANCE_DEFAULT),
    ))

    fun allowed(context: Context) = Build.VERSION.SDK_INT < 33 ||
        context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

    fun alert(context: Context, car: Car, alert: Alert) {
        val urgent = alert.kind in setOf(AlertKind.UNLOCKED, AlertKind.OPEN, AlertKind.MOVED)
        val screen = when (alert.kind) { AlertKind.REFUEL -> "refuel"; AlertKind.MAINTENANCE -> "log"; else -> "car" }
        val lock = if (alert.kind != AlertKind.UNLOCKED) null else PendingIntent.getBroadcast(context, car.id.hashCode(),
            Intent(context, LockReceiver::class.java).putExtra("car", car.id), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        show(context, tag(car, alert.kind) + if (alert.kind == AlertKind.WARNING || alert.kind == AlertKind.MAINTENANCE) alert.key else "",
            alert.title, alert.text, urgent, screen, car.id, lock)
    }

    fun tag(car: Car, kind: AlertKind) = "${car.id}:$kind"

    fun show(context: Context, tag: String, title: String, text: String, urgent: Boolean = false, screen: String = "car", car: String? = null, lock: PendingIntent? = null) {
        if (!allowed(context)) return
        val open = PendingIntent.getActivity(context, (screen + car).hashCode(),
            Intent(context, MainActivity::class.java).putExtra("screen", screen).putExtra("car", car).addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        val builder = Notification.Builder(context, if (urgent) URGENT else NORMAL).setSmallIcon(R.drawable.ic_car)
            .setContentTitle(title).setContentText(text).setStyle(Notification.BigTextStyle().bigText(text))
            .setContentIntent(open).setAutoCancel(true)
        lock?.let { builder.addAction(Notification.Action.Builder(Icon.createWithResource(context, R.drawable.ic_car), "Trancar", it).build()) }
        context.getSystemService(NotificationManager::class.java).notify(tag, 1, builder.build())
    }
}

/** Decide o que avisar. Separado do Worker para poder ser testado. */
class Monitor(private val garage: Garage, private val notify: (Car, Alert) -> Unit, private val now: () -> Instant = Instant::now) {
    fun check(car: Car) {
        val settings = garage.settings
        val previous = garage.db.at(car, settings.checked(car))
        var snapshot = garage.read(car, wake = false)
        val sent = settings.sent(car)
        fun evaluate(s: Snapshot, time: Instant) = alerts(car, s, previous, settings.guard(car), garage.db.maintenance(car), time, LocalDate.now())

        var found = evaluate(snapshot, now())
        if (settings.confirm && found.any { it.needsConfirmation && it.key !in sent }) try {
            snapshot = garage.read(car, wake = true)
            found = evaluate(snapshot, afterGrace(snapshot))
        } catch (e: AccessDenied) {
            throw e
        } catch (_: IOException) {
            found = found.map { if (it.needsConfirmation) it.copy(text = it.text + ". Segundo a última leitura; o carro não respondeu agora.") else it }
        }
        found.filter { it.key !in sent }.forEach { notify(car, it) }
        // Ignora a carência: uma leitura nova não pode fazer o mesmo alerta tocar de novo.
        val active = evaluate(snapshot, afterGrace(snapshot)).map { it.key }.toSet()
        settings.setSent(car, sent.intersect(active) + found.map { it.key })
        snapshot.at?.let { settings.setChecked(car, it.epochSecond) }
    }

    private fun afterGrace(s: Snapshot) = (s.at ?: now()).plusSeconds(AlertRules().parkedMinutes * 60)
}

class WatchWorker(context: Context, params: WorkerParameters) : Worker(context, params) {
    override fun doWork(): Result {
        val garage = applicationContext.garage
        val settings = garage.settings
        if (settings.demo || settings.blocked || !settings.watch) return Result.success()
        for (car in settings.cars) try {
            Monitor(garage, { c, a -> Notifications.alert(applicationContext, c, a) }).check(car)
        } catch (e: AccessDenied) {
            Notifications.show(applicationContext, "login", "Vigilância parada", e.message.orEmpty())
            return Result.success()
        } catch (_: IOException) { /* tenta de novo no próximo ciclo */ }
        return Result.success()
    }

    companion object {
        fun schedule(context: Context) {
            val settings = context.garage.settings
            val work = WorkManager.getInstance(context)
            if (settings.demo || !settings.watch || settings.cars.isEmpty()) { work.cancelUniqueWork("watch"); return }
            work.enqueueUniquePeriodicWork("watch", ExistingPeriodicWorkPolicy.UPDATE,
                PeriodicWorkRequestBuilder<WatchWorker>(settings.interval.toLong(), TimeUnit.MINUTES)
                    .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build()).build())
        }
    }
}

class LockReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val id = intent.getStringExtra("car") ?: return
        WorkManager.getInstance(context).enqueueUniqueWork("lock:$id", ExistingWorkPolicy.KEEP,
            OneTimeWorkRequestBuilder<LockWorker>().setInputData(workDataOf("car" to id)).build())
    }
}

class LockWorker(context: Context, params: WorkerParameters) : Worker(context, params) {
    override fun doWork(): Result {
        val garage = applicationContext.garage
        val car = garage.settings.cars.firstOrNull { it.id == inputData.getString("car") } ?: return Result.success()
        val tag = Notifications.tag(car, AlertKind.UNLOCKED)
        Notifications.show(applicationContext, tag, "Trancando ${car.name}…", "Aguardando o carro confirmar.")
        val (title, text) = try {
            when (garage.execute(car) { lock(it) }) {
                CommandResult.DONE -> "${car.name} trancado" to "O carro confirmou."
                CommandResult.REFUSED -> "Não trancou" to "O carro recusou. Pode haver uma porta aberta."
                else -> "Sem confirmação" to "O carro não respondeu. Confira no app."
            }
        } catch (e: IOException) { "Não trancou" to e.message.orEmpty() }
        Notifications.show(applicationContext, tag, title, text, urgent = !title.endsWith("trancado"), car = car.id)
        return Result.success()
    }
}

fun Reminder.next(after: ZonedDateTime): ZonedDateTime? = (0L..7L).map { after.toLocalDate().plusDays(it).atTime(hour, minute).atZone(after.zone) }
    .firstOrNull { it.isAfter(after) && it.dayOfWeek.value in days }

/** Avisa a hora de climatizar; quem liga o carro é sempre a pessoa. */
object Reminders {
    fun schedule(context: Context, now: ZonedDateTime = ZonedDateTime.now()) {
        val alarm = PendingIntent.getBroadcast(context, 7, Intent(context, ReminderReceiver::class.java), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        val manager = context.getSystemService(AlarmManager::class.java)
        val next = context.garage.settings.takeIf { it.cars.isNotEmpty() }?.reminders?.mapNotNull { it.next(now) }?.minOrNull()
        if (next == null) manager.cancel(alarm)
        else manager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, next.toInstant().toEpochMilli(), alarm)
    }
}

class ReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val car = context.garage.car
        if (car != null) Notifications.show(context, "climate", "Hora de climatizar o ${car.name}", "Toque para escolher a temperatura.", screen = "climate", car = car.id)
        Reminders.schedule(context)
    }
}

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) = Reminders.schedule(context)
}
