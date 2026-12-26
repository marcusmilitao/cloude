package br.com.acordazumbi.core

import br.com.swinglivre.core.Quat
import br.com.swinglivre.core.Vec3
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/** Mão simulada: move a lâmina entre direções e gera o que giroscópio e acelerômetro mediriam. */
class Motion(private val heading: Double = 0.0, private val roll: Double = 0.0, private val sample: (Long, Vec3, Vec3) -> Unit) {
    private var nanos = 1_000_000_000L
    private var q = Quat.between(Vec3.Y, aim(0.0, 0.3)) * Quat.fromRotationVector(Vec3.Y * roll)
    private var dir = aim(0.0, 0.3)

    /** Direção da lâmina: [side] para a direita e [up] para cima, em radianos, vista por quem joga. */
    private fun aim(side: Double, up: Double) =
        Quat.fromRotationVector(Vec3(0.0, 0.0, heading)).rotate(Vec3(sin(side) * cos(up), cos(side) * cos(up), sin(up)))

    fun to(side: Double, up: Double, seconds: Double, push: Double = 0.0) {
        val from = dir
        val target = aim(side, up)
        val full = Quat.between(from, target)
        val angle = 2 * kotlin.math.acos(full.w.coerceIn(-1.0, 1.0))
        val axis = Vec3(full.x, full.y, full.z).normalized()
        val start = q
        val n = (seconds / 0.005).toInt()
        for (i in 1..n) {
            val f = i / n.toDouble()
            val next = Quat.fromRotationVector(axis * (angle * (1 - cos(PI * f)) / 2)) * start
            val delta = q.conjugate() * next
            val a = 2 * kotlin.math.acos(delta.w.coerceIn(-1.0, 1.0))
            val omega = Vec3(delta.x, delta.y, delta.z).normalized() * (a / 0.005)
            q = next.normalized()
            // Vai e volta: acelera para a frente e depois freia.
            val along = push * sin(2 * PI * f)
            nanos += 5_000_000
            sample(nanos, omega, q.conjugate().rotate(Vec3.Z * 9.81) + Vec3.Y * along)
        }
        dir = target
    }

    fun hold(seconds: Double) = to0(seconds)
    private fun to0(seconds: Double) {
        repeat((seconds / 0.005).toInt()) {
            nanos += 5_000_000
            sample(nanos, Vec3.ZERO, q.conjugate().rotate(Vec3.Z * 9.81))
        }
    }

    fun cut(c: Cut, flip: Boolean = false) {
        val s = if (flip) -1.0 else 1.0
        when (c) {
            Cut.HORIZONTAL -> { to(0.8 * s, 0.1, 0.5); hold(0.1); to(-0.8 * s, 0.05, 0.22) }
            Cut.VERTICAL -> { to(0.0, 1.2, 0.5); hold(0.1); to(0.0, -0.4, 0.22) }
            Cut.DIAGONAL -> { to(0.7 * s, 0.8, 0.5); hold(0.1); to(-0.7 * s, -0.4, 0.22) }
            Cut.THRUST -> { to(0.0, 0.1, 0.5); hold(0.4); to(0.0, 0.1, 0.3, 18.0) }
        }
        hold(0.25)
    }
}
