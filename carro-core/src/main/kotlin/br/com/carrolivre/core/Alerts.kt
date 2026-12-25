package br.com.carrolivre.core

import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import kotlin.math.asin
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

enum class AlertKind { UNLOCKED, OPEN, MOVED, BATTERY_12V, LOW_ENERGY, WARNING, REFUEL, MAINTENANCE }

/** [key] identifica a ocorrência: enquanto continuar ativa, avisa uma vez só. */
data class Alert(val kind: AlertKind, val key: String, val title: String, val text: String) {
    /** Leituras feitas ao desligar o carro podem mostrar portas ainda abertas; confirme antes de avisar. */
    val needsConfirmation get() = kind == AlertKind.UNLOCKED || kind == AlertKind.OPEN
}

/** Situação do carro quando o modo vigia foi ligado. */
data class Guard(val odometer: Double?, val place: Place?)

data class AlertRules(val batteryBelow: Int = 50, val energyBelow: Int = 20, val parkedMinutes: Long = 10)

fun alerts(
    car: Car, now: Snapshot, previous: Snapshot?, guard: Guard?, maintenance: List<Maintenance>,
    time: Instant, today: LocalDate, rules: AlertRules = AlertRules(),
): List<Alert> = buildList {
    val stop = now.odometer?.toInt().toString()
    val parked = now.engineOn == false && now.at != null && Duration.between(now.at, time).toMinutes() >= rules.parkedMinutes
    if (parked && now.locked == false) add(Alert(AlertKind.UNLOCKED, "unlocked@$stop", "${car.name} está destrancado", now.unlockedDoors.joinToString()))
    if (parked && now.open.isNotEmpty()) add(Alert(AlertKind.OPEN, "open@$stop:${now.open.joinToString()}", "${car.name} ficou aberto", now.open.joinToString()))

    if (guard != null) {
        val driven = if (guard.odometer != null && now.odometer != null) now.odometer - guard.odometer else 0.0
        val meters = guard.place?.let { a -> now.place?.let { b -> distance(a, b) } } ?: 0.0
        when {
            driven >= 0.5 -> add(Alert(AlertKind.MOVED, "moved", "${car.name} saiu do lugar", "Rodou ${"%.1f".format(PT, driven)} km desde que você ligou o modo vigia."))
            meters >= 250 -> add(Alert(AlertKind.MOVED, "moved", "${car.name} saiu do lugar", "Está a ${"%,.0f".format(PT, meters)} m de onde estava."))
            now.engineOn == true -> add(Alert(AlertKind.MOVED, "moved", "${car.name} foi ligado", "O modo vigia está ativo."))
        }
    }

    now.battery12v?.takeIf { it < rules.batteryBelow }?.let {
        add(Alert(AlertKind.BATTERY_12V, "12v", "Bateria 12 V em $it%", "Ela dá a partida. Rode com o carro ou mande testar a bateria."))
    }
    val energy = if (car.fuel == Fuel.ELECTRIC) now.chargePercent else now.fuelPercent
    if (now.lowFuel == true || (energy != null && energy < rules.energyBelow)) {
        val what = if (car.fuel == Fuel.ELECTRIC) "Carga" else "Combustível"
        add(Alert(AlertKind.LOW_ENERGY, "energy", "$what baixo".let { if (what == "Carga") "Carga baixa" else it },
            listOfNotNull(energy?.let { "$it%" }, now.rangeKm?.let { "cerca de $it km de autonomia" }).joinToString(", ")))
    }
    now.warnings.forEach { add(Alert(AlertKind.WARNING, "warning:$it", it, "Aviso informado pelo ${car.name}.")) }

    val before = previous?.fuelPercent
    if (car.usesFuel && before != null && now.fuelPercent != null && now.fuelPercent - before >= 10)
        add(Alert(AlertKind.REFUEL, "refuel@$stop", "Abasteceu?", "O tanque foi de $before% para ${now.fuelPercent}%. Toque para registrar."))

    maintenance.filter { it.overdue(now.odometer, today) || it.soon(now.odometer, today) }.forEach {
        val late = it.overdue(now.odometer, today)
        add(Alert(AlertKind.MAINTENANCE, "maintenance:${it.id}:${it.lastDate}:$late", if (late) "${it.name}: venceu" else "${it.name}: está chegando",
            listOfNotNull(it.dueKm?.let { km -> "%,.0f km".format(PT, km) }, it.dueDate?.let(::shortDate)).joinToString(" ou ")))
    }
}

fun shortDate(d: LocalDate): String = "%02d/%02d/%d".format(d.dayOfMonth, d.monthValue, d.year)

/** Metros entre dois pontos (haversine). */
fun distance(a: Place, b: Place): Double {
    val la = Math.toRadians(a.latitude); val lb = Math.toRadians(b.latitude)
    val h = sin((lb - la) / 2).pow(2) + cos(la) * cos(lb) * sin(Math.toRadians(b.longitude - a.longitude) / 2).pow(2)
    return 2 * 6_371_000 * asin(sqrt(h.coerceIn(0.0, 1.0)))
}
