package br.com.carrolivre.core

import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.YearMonth
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import kotlin.math.roundToInt
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull

enum class Fuel { COMBUSTION, HYBRID, PLUGIN, ELECTRIC, UNKNOWN }

@Serializable
data class Car(val id: String, val name: String, val model: String, val fuel: Fuel, val ccs2: Int = 0) {
    /** Ligar o ar liga o motor, com risco de monóxido de carbono em local fechado. Na dúvida, avisa. */
    val startsEngine get() = fuel != Fuel.ELECTRIC
    val hasBattery get() = fuel == Fuel.ELECTRIC || fuel == Fuel.PLUGIN
    val usesFuel get() = fuel != Fuel.ELECTRIC
}

/** Com [air] falso, só liga o motor; temperatura e desembaçador não são enviados. */
data class Climate(val temperature: Int, val minutes: Int, val defrost: Boolean, val air: Boolean = true)
data class Place(val latitude: Double, val longitude: Double)
data class Trip(val time: String?, val km: Double, val minutes: Int, val averageSpeed: Double?, val topSpeed: Int?)
data class DayTrips(val date: LocalDate, val total: Trip, val trips: List<Trip>)
data class MonthTrips(val month: YearMonth, val total: Trip, val tripsPerDay: Map<LocalDate, Int>)

/**
 * Foto das câmeras 360°: um JPEG só, com frente, traseira, esquerda, direita e vista de cima lado a lado.
 * [sizes] é o `imageSize` da Hyundai: total, uma câmera e vista de cima, cada um com largura e altura.
 */
class Photo(val jpeg: ByteArray, sizes: List<Int>) {
    val sizes = sizes.takeIf { it.size == 6 && it.drop(2).all { n -> n > 0 } } ?: DEFAULT
    /** Vista, posição horizontal, largura e altura de cada recorte. */
    val views: List<PhotoView> get() = View.entries.mapIndexed { i, v ->
        val base = if (v == View.TOP) 4 else 2
        PhotoView(v, i * sizes[2], sizes[base], sizes[base + 1])
    }
    enum class View(val label: String) { FRONT("Frente"), REAR("Traseira"), LEFT("Esquerda"), RIGHT("Direita"), TOP("De cima") }
    companion object { val DEFAULT = listOf(4472, 720, 960, 720, 632, 720) }
}
data class PhotoView(val view: Photo.View, val x: Int, val width: Int, val height: Int)

enum class CommandResult { PENDING, DONE, REFUSED, NO_ANSWER, UNKNOWN }

/** Chamadas bloqueantes; use fora da thread principal. Comandos devolvem o id para [commandResult]. */
interface CarService {
    fun cars(): List<Car>
    /** Última leitura guardada pela Hyundai. Não acorda o carro. */
    fun cached(car: Car): Snapshot
    /** Acorda o carro e espera uma leitura nova (cerca de 25 s). Gasta bateria 12 V. */
    fun fresh(car: Car): Snapshot
    fun lock(car: Car): String
    fun unlock(car: Car): String
    fun windows(car: Car, open: Boolean): String
    fun flash(car: Car): String
    fun startClimate(car: Car, climate: Climate): String
    fun stopClimate(car: Car): String
    /** Tira uma foto agora e espera por ela (até uns 2 min). Desdobra os retrovisores e gasta bateria 12 V. */
    fun photo(car: Car): Photo
    fun commandResult(car: Car, id: String): CommandResult
    fun month(car: Car, month: YearMonth): MonthTrips?
    fun day(car: Car, date: LocalDate): DayTrips?
}

fun JsonElement?.at(path: String): JsonElement? = path.split('.').fold(this) { node, key ->
    when (node) {
        is JsonObject -> node[key]
        is JsonArray -> key.toIntOrNull()?.let(node::getOrNull)
        else -> null
    }
}
fun JsonElement?.str(path: String) = (at(path) as? JsonPrimitive)?.contentOrNull
fun JsonElement?.num(path: String) = str(path)?.toDoubleOrNull()
/** Campo ausente continua desconhecido (null); nunca vira "fechado" ou "trancado". */
fun JsonElement?.flag(path: String): Boolean? = when (val v = str(path)) {
    null -> null
    "true" -> true
    "false" -> false
    else -> v.toDoubleOrNull()?.let { it != 0.0 }
}

/** Leitura do carro sobre o JSON CCS2 (`resMsg.state.Vehicle`). */
class Snapshot(val raw: JsonObject) {
    /** A API informa `Date` em UTC. */
    val at: Instant? = raw.str("Date")?.take(14)?.let {
        runCatching { LocalDateTime.parse(it, COMPACT).toInstant(ZoneOffset.UTC) }.getOrNull()
    }
    val odometer = raw.num("Drivetrain.Odometer")
    val engineOn = raw.flag("DrivingReady")
    val fuelPercent = raw.num("Drivetrain.FuelSystem.FuelLevel")?.takeIf { it in 0.0..100.0 }?.roundToInt()
    val lowFuel = raw.flag("Drivetrain.FuelSystem.LowFuelWarning")
    val rangeKm = raw.num("Drivetrain.FuelSystem.DTE.Total")?.takeIf { it in 0.0..4094.0 }?.let {
        when (raw.num("Drivetrain.FuelSystem.DTE.Unit")?.toInt()) {
            1 -> it
            2, 3 -> it * 1.609344
            else -> null
        }
    }?.roundToInt()
    val battery12v = raw.num("Electronics.Battery.Level")
        ?.takeIf { it in 0.0..100.0 && raw.num("Electronics.Battery.SensorReliability") != 1.0 }?.roundToInt()
    val chargePercent = raw.num("Green.BatteryManagement.BatteryRemain.Ratio")?.takeIf { it in 0.0..100.0 }?.roundToInt()
    val charging: Boolean? = when {
        raw.num("Green.ChargingInformation.Charging.State") == 0.0 -> false
        raw.num("Green.ChargingInformation.ConnectorFastening.State") == 0.0 -> false
        else -> raw.num("Green.ChargingInformation.Charging.RemainTime")?.let { it > 0 }
    }
    val chargeMinutes = raw.num("Green.ChargingInformation.Charging.RemainTime")?.toInt()?.takeIf { charging == true }
    val climateOn = raw.num("Cabin.HVAC.Row1.Driver.Blower.SpeedLevel")?.let { it > 0 }
    val outsideTemperature = raw.num("Cabin.HVAC.OutsideTemperature.Value")
        ?.let { if (raw.num("Cabin.HVAC.OutsideTemperature.Unit") == 1.0) (it - 32) / 1.8 else it }

    val unlockedDoors: List<String> = DOORS.filter { raw.flag("Cabin.Door.${it.first}.Lock") == true }.map { it.second }
    val locked: Boolean? = when {
        unlockedDoors.isNotEmpty() -> false
        DOORS.all { raw.flag("Cabin.Door.${it.first}.Lock") == false } -> true
        else -> null
    }
    val open: List<String> = buildList {
        DOORS.forEach { (key, name) -> if (raw.flag("Cabin.Door.$key.Open") == true) add(name) }
        DOORS.forEach { (key, name) ->
            if (raw.flag("Cabin.Window.$key.Open") == true || raw.flag("Cabin.Window.$key.OpenLevel") == true)
                add(name.replace("Porta", "Janela"))
        }
        if (raw.flag("Body.Trunk.Open") == true) add("Porta-malas")
        if (raw.flag("Body.Hood.Open") == true) add("Capô")
        if (raw.flag("Body.Sunroof.Glass.Open") == true) add("Teto solar")
    }
    /** Só dá para dizer "tudo fechado" se o carro informou portas e janelas. */
    val opensKnown = DOORS.all { (key, _) -> raw.flag("Cabin.Door.$key.Open") != null } &&
        DOORS.all { (key, _) -> raw.flag("Cabin.Window.$key.Open") != null || raw.flag("Cabin.Window.$key.OpenLevel") != null }

    val warnings: List<String> = buildList {
        fun warn(path: String, text: String) { if (raw.flag(path) == true) add(text) }
        val tires = TIRES.filter { raw.flag("Chassis.Axle.${it.first}.Tire.PressureLow") == true }
        tires.forEach { add("Pressão baixa: ${it.second}") }
        if (tires.isEmpty()) warn("Chassis.Axle.Tire.PressureLow", "Pressão dos pneus baixa")
        warn("Chassis.Brake.Fluid.Warning", "Fluido de freio baixo")
        warn("Drivetrain.InternalCombustionEngine.OilLevelWarning", "Nível de óleo baixo")
        warn("Body.Windshield.Front.WasherFluid.LevelLow", "Água do limpador baixa")
        warn("Electronics.FOB.LowBattery", "Bateria da chave fraca")
        if (raw.flag("Body.Lights.Front.HeadLamp.SystemWarning") == true || LAMPS.any { raw.flag("Body.Lights.$it.Warning") == true }) add("Lâmpada com defeito")
    }
    val tirePressures: List<Pair<String, String>> = run {
        val (scale, unit) = when (raw.num("Chassis.Axle.Tire.PressureUnit")?.toInt()) {
            0 -> 1.0 to "psi"
            1 -> 5.0 to "kPa"
            2 -> 0.1 to "bar"
            else -> return@run emptyList()
        }
        TIRES.mapNotNull { (key, name) ->
            raw.num("Chassis.Axle.$key.Tire.Pressure")?.takeIf { it != 255.0 }?.let {
                val v = it * scale
                name to (if (unit == "bar") "%.1f".format(PT, v) else v.roundToInt().toString()) + " $unit"
            }
        }
    }
    val place: Place? = raw.num("Location.GeoCoord.Latitude")?.let { lat ->
        raw.num("Location.GeoCoord.Longitude")?.let { lon -> Place(lat, lon).takeUnless { lat == 0.0 && lon == 0.0 } }
    }
    val remoteAvailable = raw.flag("Service.ConnectedCar.RemoteControl.Available")

    private companion object {
        val COMPACT: DateTimeFormatter = DateTimeFormatter.ofPattern("uuuuMMddHHmmss")
        // No Brasil o motorista senta à esquerda.
        val DOORS = listOf("Row1.Driver" to "Porta do motorista", "Row1.Passenger" to "Porta do passageiro",
            "Row2.Left" to "Porta traseira esquerda", "Row2.Right" to "Porta traseira direita")
        val TIRES = listOf("Row1.Left" to "dianteiro esquerdo", "Row1.Right" to "dianteiro direito",
            "Row2.Left" to "traseiro esquerdo", "Row2.Right" to "traseiro direito")
        val LAMPS = listOf("Front.Left.Low", "Front.Right.Low", "Front.Left.High", "Front.Right.High",
            "Front.Left.TurnSignal", "Front.Right.TurnSignal", "Rear.Left.StopLamp", "Rear.Right.StopLamp",
            "Rear.Left.TurnSignal", "Rear.Right.TurnSignal")
    }
}

val PT: java.util.Locale = java.util.Locale.forLanguageTag("pt-BR")
