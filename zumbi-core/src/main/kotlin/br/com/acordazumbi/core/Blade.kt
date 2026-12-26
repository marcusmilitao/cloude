package br.com.acordazumbi.core

import br.com.swinglivre.core.OrientationFilter
import br.com.swinglivre.core.Quat
import br.com.swinglivre.core.Vec3
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.hypot

enum class Cut(val label: String) {
    HORIZONTAL("de lado"), VERTICAL("de cima para baixo"), DIAGONAL("na diagonal"), THRUST("uma estocada")
}

/**
 * Um golpe, já no plano da tela: x para a direita, y para cima, de -1 a 1.
 * [angle] vai de 0° (horizontal) a 90° (vertical); não vale para estocada.
 */
class Strike(val thrust: Boolean, val fromX: Double, val fromY: Double, val toX: Double, val toY: Double, val power: Double) {
    val angle get() = Math.toDegrees(atan2(abs(toY - fromY), abs(toX - fromX)))

    val cut get() = when {
        thrust -> Cut.THRUST
        angle < 27 -> Cut.HORIZONTAL
        angle > 63 -> Cut.VERTICAL
        else -> Cut.DIAGONAL
    }

    /** As faixas se sobrepõem de propósito: um golpe quase certo de criança deve valer. */
    fun matches(need: Cut) = when (need) {
        Cut.THRUST -> thrust
        Cut.HORIZONTAL -> !thrust && angle <= 38
        Cut.VERTICAL -> !thrust && angle >= 52
        Cut.DIAGONAL -> !thrust && angle in 18.0..72.0
    }
}

/** Situação da lâmina agora. [dir] é unitário: X direita, Y para a tela, Z para cima. */
class BladePose(val dir: Vec3, val speed: Double, val stillFor: Double) {
    /** Lâmina em pé e parada: defende. */
    val guarding get() = dir.z > 0.55 && stillFor > 0.12
    val raised get() = dir.z > 0.85 && stillFor > 0.5
    val pointing get() = dir.z < 0.8 && stillFor > 0.8
}

/**
 * Segue a lâmina e reconhece golpes. O celular é o cabo: o eixo Y (topo do aparelho) é a lâmina.
 * O giroscópio não sabe onde está a tela, então [recenter] define que a frente é para onde a lâmina aponta.
 */
class BladeTracker(private val onStrike: (Strike) -> Unit) {
    private class Point(val t: Double, val x: Double, val y: Double)
    private enum class Phase { READY, SWINGING, FOLLOWING }

    private val filter = OrientationFilter()
    private val trail = ArrayDeque<Point>()
    private var phase = Phase.READY
    private var lastNanos = 0L
    private var omega = Vec3.ZERO
    private var heading: Double? = null
    private var stillFor = 0.0
    private var start = Point(0.0, 0.0, 0.0)
    private var peak = 0.0
    private var fired = Point(0.0, 0.0, 0.0)
    private var push = 0.0
    private var quietUntil = 0.0
    private var lastFast = 0.0

    @Volatile var pose = BladePose(Vec3.Y, 0.0, 0.0); private set

    @Volatile private var recenterAsked = false

    /** Pode ser chamado de qualquer thread; vale na próxima leitura em que a lâmina não esteja na vertical. */
    fun recenter() { recenterAsked = true }

    fun onSample(nanos: Long, gyro: Vec3, accel: Vec3) {
        val dt = if (lastNanos == 0L) 0.0 else (nanos - lastNanos) / 1e9
        if (lastNanos != 0L && dt <= 0) return
        lastNanos = nanos
        if (dt > 0.25) { // As leituras pararam: esquece o golpe em curso e pede nova referência.
            trail.clear(); phase = Phase.READY; push = 0.0; omega = Vec3.ZERO; stillFor = 0.0
            return
        }
        filter.update(gyro, accel, dt)
        omega = omega * 0.4 + gyro * 0.6
        val q = filter.orientation
        val world = q.rotate(Vec3.Y)
        val flat = hypot(world.x, world.y)
        if (flat > 0.35 && (heading == null || recenterAsked)) {
            heading = atan2(world.x, world.y)
            recenterAsked = false
            trail.clear()
            phase = Phase.READY
        }
        val dir = turn(world, heading ?: 0.0)
        // Só conta a rotação que move a ponta: girar o cabo em torno de si mesmo não é golpe.
        val speed = hypot(omega.x, omega.z)
        stillFor = if (speed < STILL) stillFor + dt else 0.0
        if (speed > THRUST_MAX_TURN) lastFast = nanos / 1e9
        if (heading != null && dir.y > 0.5) heading = heading!! + atan2(dir.x, dir.y) * dt / DRIFT_S
        pose = BladePose(dir, speed, stillFor)
        val now = Point(nanos / 1e9, dir.x, dir.z)
        trail.addLast(now)
        while (now.t - trail.first().t > 0.4) trail.removeFirst()
        detectCut(now, speed)
        detectThrust(now, dir, turn(q.rotate(accel), heading ?: 0.0) - Vec3(0.0, 0.0, 9.81), dt)
    }

    private fun detectCut(now: Point, speed: Double) {
        when (phase) {
            Phase.READY -> if (speed > START) {
                phase = Phase.SWINGING
                start = trail.last { now.t - it.t >= 0.04 || it === trail.first() }
                peak = speed
            }
            Phase.SWINGING -> {
                peak = maxOf(peak, speed)
                val moved = hypot(now.x - start.x, now.y - start.y)
                val ending = speed < START * 0.7
                if (peak > MIN_PEAK && (moved > TRAVEL || ending && moved > TRAVEL * 0.7)) {
                    strike(Strike(false, start.x, start.y, now.x, now.y, ((peak - MIN_PEAK) / 14).coerceIn(0.0, 1.0)), now)
                    fired = Point(now.t, now.x - start.x, now.y - start.y)
                    phase = Phase.FOLLOWING
                } else if (ending) phase = Phase.READY
            }
            Phase.FOLLOWING -> {
                // Acaba quando a lâmina para ou volta: assim dois cortes de vaivém contam como dois.
                val before = trail.last { now.t - it.t >= 0.04 || it === trail.first() }
                val along = (now.x - before.x) * fired.x + (now.y - before.y) * fired.y
                if (speed < START * 0.7 || now.t - fired.t > 0.08 && along < -0.002) phase = Phase.READY
            }
        }
    }

    /** Estocada: a mão avança na direção da lâmina quase sem girar. */
    private fun detectThrust(now: Point, dir: Vec3, linear: Vec3, dt: Double) {
        if (now.t - lastFast < 0.15 || now.t < quietUntil || dir.y < 0.5) {
            push = 0.0
            return
        }
        val a = linear dot dir
        push = ((push + (if (abs(a) < 1.0) 0.0 else a) * dt) * (1 - dt / 0.35)).coerceAtLeast(0.0)
        if (push > THRUST_SPEED) strike(Strike(true, dir.x, dir.z, dir.x, dir.z, (push - 0.2).coerceIn(0.0, 1.0)), now)
    }

    private fun strike(s: Strike, now: Point) {
        push = 0.0
        quietUntil = now.t + 0.35
        onStrike(s)
    }

    private companion object {
        const val START = 3.2 // rad/s
        const val MIN_PEAK = 5.0
        const val TRAVEL = 0.45
        const val STILL = 1.3
        const val THRUST_MAX_TURN = 3.0
        const val THRUST_SPEED = 0.75 // m/s
        /** O rumo volta ao centro devagar, para compensar a deriva sem brigar com quem joga. */
        const val DRIFT_S = 25.0

        fun turn(v: Vec3, heading: Double) = Quat.fromRotationVector(Vec3(0.0, 0.0, heading)).rotate(v)
    }
}
