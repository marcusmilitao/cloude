package br.com.carrolivre.core

import java.time.Instant
import java.time.LocalDate
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.assertFalse
import org.junit.Test

class RulesTest {
    private val car = Car("1", "Creta", "Creta", Fuel.COMBUSTION)
    private val creta = resource("creta_2025.json").at("resMsg.state.Vehicle")!!.jsonObject
    private val today = LocalDate.of(2026, 7, 17)
    private val later = Instant.parse("2026-07-17T18:30:00Z")

    private fun JsonObject.with(path: String, value: String): JsonObject {
        val key = path.substringBefore('.')
        val child = if ('.' in path) ((this[key] as? JsonObject) ?: JsonObject(emptyMap())).with(path.substringAfter('.'), value)
            else Json.parseToJsonElement(value)
        return JsonObject(this + (key to child))
    }
    private fun check(now: JsonObject, previous: JsonObject? = null, guard: Guard? = null, items: List<Maintenance> = emptyList(), time: Instant = later) =
        alerts(car, Snapshot(now), previous?.let(::Snapshot), guard, items, time, today).map { it.kind }

    @Test fun `le um Creta 2025 real`() {
        val s = Snapshot(creta)
        assertEquals(Instant.parse("2026-07-17T17:42:32Z"), s.at)
        assertEquals(6208.1, s.odometer!!, 0.0)
        assertEquals(listOf(20, 102, 59), listOf(s.fuelPercent, s.rangeKm, s.battery12v))
        assertEquals(true, s.locked)
        assertTrue(s.open.isEmpty() && s.opensKnown && s.warnings.isEmpty() && s.tirePressures.isEmpty())
        assertEquals(listOf(false, false), listOf(s.engineOn, s.climateOn))
        assertEquals(Place(-23.5, -46.6), s.place)
        assertNull(s.chargePercent)
        assertTrue(check(creta).isEmpty())
    }

    @Test fun `campo ausente fica desconhecido`() {
        val s = Snapshot(JsonObject(emptyMap()))
        assertNull(s.locked); assertNull(s.engineOn); assertNull(s.at); assertFalse(s.opensKnown)
        assertTrue(alerts(car, s, null, null, emptyList(), later, today).isEmpty())
    }

    @Test fun `sentinelas de sensor sao ignorados`() {
        val s = Snapshot(creta.with("Electronics.Battery.Level", "255").with("Drivetrain.FuelSystem.DTE.Total", "4095")
            .with("Chassis.Axle.Tire.PressureUnit", "0").with("Chassis.Axle.Row1.Left.Tire.Pressure", "255").with("Chassis.Axle.Row1.Right.Tire.Pressure", "33"))
        assertNull(s.battery12v); assertNull(s.rangeKm)
        assertEquals(listOf("dianteiro direito" to "33 psi"), s.tirePressures)
    }

    @Test fun `destrancado so avisa parado e depois da carencia`() {
        val open = creta.with("Cabin.Door.Row2.Left.Lock", "1")
        assertEquals(listOf(AlertKind.UNLOCKED), check(open))
        assertTrue(check(open, time = Instant.parse("2026-07-17T17:45:00Z")).isEmpty())
        assertTrue(check(open.with("DrivingReady", "1")).isEmpty())
        assertEquals(listOf(AlertKind.OPEN), check(creta.with("Cabin.Window.Row1.Driver.OpenLevel", "2")))
    }

    @Test fun `vigia percebe km, distancia e partida`() {
        assertEquals(listOf(AlertKind.MOVED), check(creta, guard = Guard(6200.0, null)))
        assertEquals(listOf(AlertKind.MOVED), check(creta, guard = Guard(6208.1, Place(-23.51, -46.6))))
        assertEquals(listOf(AlertKind.MOVED), check(creta.with("DrivingReady", "1"), guard = Guard(6208.1, null)))
        assertTrue(check(creta, guard = Guard(6208.1, Place(-23.5005, -46.6))).isEmpty())
    }

    @Test fun `bateria, combustivel, avisos e abastecimento`() {
        assertEquals(listOf(AlertKind.BATTERY_12V), check(creta.with("Electronics.Battery.Level", "41")))
        assertEquals(listOf(AlertKind.LOW_ENERGY), check(creta.with("Drivetrain.FuelSystem.FuelLevel", "12")))
        assertEquals(listOf(AlertKind.WARNING), check(creta.with("Chassis.Brake.Fluid.Warning", "1")))
        assertEquals(listOf(AlertKind.REFUEL), check(creta.with("Drivetrain.FuelSystem.FuelLevel", "90"), previous = creta))
    }

    @Test fun `manutencao por km ou por data`() {
        fun item(km: Int?, months: Int?, lastKm: Double, date: LocalDate) = Maintenance(1, "Revisão", km, months, lastKm, date)
        assertTrue(check(creta, items = listOf(item(10000, 12, 0.0, today.minusMonths(3)))).isEmpty())
        assertEquals(1, check(creta, items = listOf(item(6500, null, 0.0, today))).size)
        assertTrue(item(null, 12, 0.0, today.minusMonths(13)).overdue(null, today))
        assertTrue(item(null, 12, 0.0, today.minusMonths(12).plusDays(10)).soon(null, today))
    }

    @Test fun `consumo tanque a tanque inclui parciais e ignora o primeiro`() {
        fun r(km: Double, l: Double, full: Boolean = true) = Refuel(0, today, km, l, l * 6, full)
        val c = consumption(listOf(r(1500.0, 20.0, false), r(1000.0, 45.0), r(1800.0, 44.0), r(1900.0, 9.0, false)))!!
        assertEquals(800.0 / 64, c.kmPerLiter, 1e-9)
        assertEquals(64 * 6 / 800.0, c.costPerKm, 1e-9)
        assertNull(consumption(listOf(r(1000.0, 45.0))))
        assertNull(consumption(listOf(r(1000.0, 45.0), r(1000.0, 5.0))))
    }

    @Test fun `demonstracao responde aos comandos`() {
        val demo = DemoCar(); val c = demo.cars().single()
        assertEquals(false, demo.cached(c).locked)
        demo.lock(c); demo.windows(c, false)
        assertEquals(true, demo.cached(c).locked)
        assertTrue(demo.cached(c).open.isEmpty() && demo.cached(c).opensKnown)
    }
}
