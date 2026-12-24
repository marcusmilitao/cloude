package br.com.swinglivre.core

import kotlin.math.abs

/**
 * Transforma leituras de giroscópio/acelerômetro em golpes.
 * O aparelho é segurado como cabo: o eixo Y aponta para a cabeça da raquete e o eixo Z é a face.
 */
class SwingDetector(
    var config: SwingConfig,
    private val onContact: (Shot) -> Unit,
    private val onFinished: (Swing) -> Unit = {},
) {
    private class Reading(
        val t: Double, val dt: Double, val q: Quat, val omega: Vec3, val velocity: Vec3,
        val speed: Double, val saturated: Boolean,
    )

    private enum class Phase { READY, SWINGING, FOLLOW_THROUGH, COOLDOWN }

    private val filter = OrientationFilter()
    private val readings = ArrayDeque<Reading>()
    private var phase = Phase.READY
    private var lastNanos = 0L
    private var smoothed = Vec3.ZERO
    private var swingStart = 0.0
    private var peak: Reading? = null
    private var phaseStart = 0.0
    private var shot: Shot? = null

    fun onSample(nanos: Long, gyro: Vec3, accel: Vec3) {
        val dt = if (lastNanos == 0L) 0.0 else (nanos - lastNanos) / 1e9
        if (lastNanos != 0L && dt <= 0) return
        lastNanos = nanos
        if (dt > MAX_GAP_S) {
            // Houve uma pausa nas leituras: o que estava em curso já não é confiável.
            reset()
            return
        }
        filter.update(gyro, accel, dt)
        smoothed = smoothed * 0.4 + gyro * 0.6
        val q = filter.orientation
        val velocity = q.rotate(smoothed cross (Vec3.Y * config.sport.radius))
        val limit = config.gyroLimit * 0.98
        val saturated = maxOf(abs(gyro.x), abs(gyro.y), abs(gyro.z)) >= limit
        val r = Reading(nanos / 1e9, dt, q, q.rotate(smoothed), velocity, velocity.length, saturated)
        readings.addLast(r)
        while (r.t - readings.first().t > BUFFER_S) readings.removeFirst()
        advance(r)
    }

    private fun reset() {
        readings.clear()
        phase = Phase.READY
        peak = null
        smoothed = Vec3.ZERO
    }

    private fun advance(r: Reading) {
        when (phase) {
            Phase.READY -> if (r.speed > START_SPEED) {
                phase = Phase.SWINGING
                swingStart = r.t
                peak = r
            }
            Phase.SWINGING -> {
                val p = peak!!
                if (r.speed > p.speed) {
                    peak = r
                } else if (p.speed >= config.sensitivity.minHeadSpeed && r.speed < p.speed * 0.9) {
                    shot = classify(p).also(onContact)
                    phase = Phase.FOLLOW_THROUGH
                    phaseStart = r.t
                } else if (r.speed < START_SPEED * 0.8) {
                    phase = Phase.READY
                }
            }
            Phase.FOLLOW_THROUGH -> if (r.speed < START_SPEED * 0.8 || r.t - phaseStart > 0.7) {
                finish()
                phase = Phase.COOLDOWN
                phaseStart = r.t
            }
            Phase.COOLDOWN -> if (r.t - phaseStart > 0.25 && r.speed < START_SPEED) phase = Phase.READY
        }
    }

    private fun classify(p: Reading): Shot {
        val forward = readings.filter { it.t in swingStart..p.t }
        val sweptAngle = forward.sumOf { it.speed / config.sport.radius * it.dt }
        val window = forward.filter { p.t - it.t <= 0.08 }
        // Visto de cima, o forehand de um destro gira no sentido anti-horário (+Z).
        val turn = window.sumOf { it.omega.z } * if (config.leftHanded) -1 else 1
        val headHeight = p.q.rotate(Vec3.Y).z
        val type = when {
            headHeight > 0.6 && p.speed > config.sensitivity.minHeadSpeed * 1.15 -> ShotType.OVERHEAD
            sweptAngle < VOLLEY_ANGLE -> ShotType.VOLLEY
            turn >= 0 -> ShotType.FOREHAND
            else -> ShotType.BACKHAND
        }
        val climb = p.velocity.z / p.speed
        val spin = when {
            type == ShotType.OVERHEAD -> Spin.FLAT
            climb > 0.25 -> Spin.TOPSPIN
            climb < -0.25 -> Spin.SLICE
            else -> Spin.FLAT
        }
        val head = p.speed * 3.6
        return Shot(type, spin, head, head * config.sport.ballFactor, forward.any { it.saturated })
    }

    private fun finish() {
        val p = peak ?: return
        val from = swingStart - 0.35
        val kept = readings.filter { it.t >= from }
        val t0 = kept.first().t
        onFinished(
            Swing(
                shot!!,
                kept.map { SwingSample((it.t - t0) * 1000, it.q, it.speed * 3.6) },
                kept.indexOf(p).coerceAtLeast(0),
            )
        )
    }

    private companion object {
        const val MAX_GAP_S = 0.25
        const val BUFFER_S = 2.5
        const val START_SPEED = 3.0
        const val VOLLEY_ANGLE = 0.95 // rad, cerca de 55°
    }
}
