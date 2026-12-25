package br.com.carrolivre.core

import java.time.LocalDate
import java.time.temporal.ChronoUnit

data class Refuel(val id: Long, val date: LocalDate, val odometer: Double, val liters: Double, val cost: Double, val full: Boolean)

data class Consumption(val km: Double, val liters: Double, val cost: Double) {
    val kmPerLiter get() = km / liters
    val costPerKm get() = cost / km
}

/**
 * Método tanque a tanque: só conta entre o primeiro e o último tanque cheio. O litro do primeiro
 * abastecimento foi gasto antes dele, por isso fica de fora.
 */
fun consumption(refuels: List<Refuel>): Consumption? {
    val sorted = refuels.sortedBy { it.odometer }
    val first = sorted.indexOfFirst { it.full }
    val last = sorted.indexOfLast { it.full }
    if (first < 0 || last <= first) return null
    val used = sorted.subList(first + 1, last + 1)
    val km = sorted[last].odometer - sorted[first].odometer
    val liters = used.sumOf { it.liters }
    return if (km > 0 && liters > 0) Consumption(km, liters, used.sumOf { it.cost }) else null
}

fun refuelsCsv(refuels: List<Refuel>): String = buildString {
    append("data;hodometro_km;litros;valor_reais;tanque_cheio\r\n")
    refuels.sortedBy { it.odometer }.forEach {
        append("${it.date};${"%.1f".format(PT, it.odometer)};${"%.2f".format(PT, it.liters)};${"%.2f".format(PT, it.cost)};${if (it.full) "sim" else "não"}\r\n")
    }
}

data class Maintenance(val id: Long, val name: String, val everyKm: Int?, val everyMonths: Int?, val lastKm: Double, val lastDate: LocalDate) {
    val dueKm get() = everyKm?.let { lastKm + it }
    val dueDate: LocalDate? get() = everyMonths?.let { lastDate.plusMonths(it.toLong()) }
    fun kmLeft(odometer: Double?) = odometer?.let { now -> dueKm?.let { it - now } }
    fun daysLeft(today: LocalDate) = dueDate?.let { ChronoUnit.DAYS.between(today, it) }
    fun overdue(odometer: Double?, today: LocalDate) = (kmLeft(odometer) ?: 1.0) <= 0 || (daysLeft(today) ?: 1) < 0
    fun soon(odometer: Double?, today: LocalDate) = (kmLeft(odometer) ?: 1e9) <= 500 || (daysLeft(today) ?: 9999) <= 15
}
