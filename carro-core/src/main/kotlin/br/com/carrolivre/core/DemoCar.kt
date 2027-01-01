package br.com.carrolivre.core

import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import kotlinx.serialization.json.JsonObjectBuilder
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonObject

/** Carro de mentira para conhecer o app sem conta. Nada sai do aparelho. */
class DemoCar(private val today: () -> LocalDate = LocalDate::now, private val now: () -> Instant = Instant::now) : CarService {
    private var locked = false
    private var windowOpen = true
    private var climate = false
    private var engine = false
    private var read = now().minusSeconds(26 * 60)

    override fun cars() = listOf(Car("demo", "Creta (demonstração)", "Creta", Fuel.COMBUSTION))
    override fun cached(car: Car) = snapshot()
    override fun fresh(car: Car): Snapshot { read = now(); return snapshot() }
    override fun lock(car: Car) = did { locked = true }
    override fun unlock(car: Car) = did { locked = false }
    override fun windows(car: Car, open: Boolean) = did { windowOpen = open }
    override fun flash(car: Car) = did {}
    override fun startClimate(car: Car, climate: Climate) = did { engine = true; this.climate = climate.air }
    override fun stopClimate(car: Car) = did { engine = false; climate = false }
    override fun photo(car: Car) = Photo(DemoCar::class.java.getResourceAsStream("/demo-360.jpg")!!.use { it.readBytes() },
        listOf(2236, 360, 480, 360, 316, 360))
    override fun commandResult(car: Car, id: String) = CommandResult.DONE

    private fun did(change: () -> Unit): String { change(); read = now(); return "demo" }

    private fun snapshot() = Snapshot(buildJsonObject {
        put("Date", DateTimeFormatter.ofPattern("uuuuMMddHHmmss").withZone(ZoneOffset.UTC).format(read))
        put("DrivingReady", if (engine) 1 else 0)
        node("Drivetrain") {
            put("Odometer", 12480.4)
            node("FuelSystem") { put("FuelLevel", 62); node("DTE") { put("Total", 345); put("Unit", 1) } }
        }
        node("Electronics") { node("Battery") { put("Level", 81) } }
        node("Cabin") {
            for (kind in listOf("Door", "Window")) node(kind) {
                for ((row, sides) in listOf("Row1" to listOf("Driver", "Passenger"), "Row2" to listOf("Left", "Right"))) node(row) {
                    sides.forEach { side -> node(side) {
                        put("Open", if (kind == "Window" && side == "Passenger" && windowOpen) 1 else 0)
                        if (kind == "Door") put("Lock", if (locked) 0 else 1)
                    } }
                }
            }
            node("HVAC") { node("Row1") { node("Driver") { node("Blower") { put("SpeedLevel", if (climate) 3 else 0) } } } }
        }
        node("Location") { node("GeoCoord") { put("Latitude", -23.5614); put("Longitude", -46.6559) } }
    })

    private fun JsonObjectBuilder.node(key: String, content: JsonObjectBuilder.() -> Unit) { putJsonObject(key, content) }

    private fun trips(date: LocalDate): List<Trip> {
        if (date > today() || date.dayOfWeek.value == 7) return emptyList()
        val km = 9.0 + date.dayOfMonth % 5
        return listOf(Trip("074200", km, 31, 24.0, 72), Trip("181500", km + 1.5, 44, 21.0, 68))
    }

    private fun sum(trips: List<Trip>): Trip {
        val km = trips.sumOf { it.km }; val minutes = trips.sumOf { it.minutes }
        return Trip(null, km, minutes, km / minutes * 60, trips.maxOf { it.topSpeed ?: 0 })
    }

    override fun day(car: Car, date: LocalDate) = trips(date).takeIf { it.isNotEmpty() }?.let { DayTrips(date, sum(it), it) }
    override fun month(car: Car, month: YearMonth): MonthTrips? {
        val days = (1..month.lengthOfMonth()).map(month::atDay).associateWith(::trips).filterValues { it.isNotEmpty() }
        return if (days.isEmpty()) null else MonthTrips(month, sum(days.values.flatten()), days.mapValues { it.value.size })
    }
}
