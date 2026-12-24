package br.com.swinglivre.core

import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

data class Vec3(val x: Double, val y: Double, val z: Double) {
    operator fun plus(o: Vec3) = Vec3(x + o.x, y + o.y, z + o.z)
    operator fun minus(o: Vec3) = Vec3(x - o.x, y - o.y, z - o.z)
    operator fun times(k: Double) = Vec3(x * k, y * k, z * k)
    infix fun cross(o: Vec3) = Vec3(y * o.z - z * o.y, z * o.x - x * o.z, x * o.y - y * o.x)
    infix fun dot(o: Vec3) = x * o.x + y * o.y + z * o.z
    val length get() = sqrt(this dot this)
    fun normalized() = length.let { if (it < 1e-9) this else this * (1 / it) }

    companion object {
        val ZERO = Vec3(0.0, 0.0, 0.0)
        val X = Vec3(1.0, 0.0, 0.0)
        val Y = Vec3(0.0, 1.0, 0.0)
        val Z = Vec3(0.0, 0.0, 1.0)
    }
}

data class Quat(val w: Double, val x: Double, val y: Double, val z: Double) {
    operator fun times(o: Quat) = Quat(
        w * o.w - x * o.x - y * o.y - z * o.z,
        w * o.x + x * o.w + y * o.z - z * o.y,
        w * o.y - x * o.z + y * o.w + z * o.x,
        w * o.z + x * o.y - y * o.x + z * o.w,
    )

    fun conjugate() = Quat(w, -x, -y, -z)

    fun rotate(v: Vec3): Vec3 {
        val u = Vec3(x, y, z)
        val t = (u cross v) * 2.0
        return v + t * w + (u cross t)
    }

    fun normalized(): Quat {
        val n = sqrt(w * w + x * x + y * y + z * z)
        return Quat(w / n, x / n, y / n, z / n)
    }

    companion object {
        val IDENTITY = Quat(1.0, 0.0, 0.0, 0.0)

        /** Rotação cujo eixo é a direção de [v] e cujo ângulo (rad) é o seu comprimento. */
        fun fromRotationVector(v: Vec3): Quat {
            val angle = v.length
            if (angle < 1e-12) return IDENTITY
            val s = sin(angle / 2) / angle
            return Quat(cos(angle / 2), v.x * s, v.y * s, v.z * s)
        }

        /** Menor rotação que leva a direção [from] à direção [to]. */
        fun between(from: Vec3, to: Vec3): Quat {
            val a = from.normalized()
            val b = to.normalized()
            val d = a dot b
            if (d < -0.999999) {
                val helper = if (kotlin.math.abs(a.x) < 0.9) Vec3.X else Vec3.Y
                return fromRotationVector((a cross helper).normalized() * Math.PI)
            }
            val c = a cross b
            return Quat(1 + d, c.x, c.y, c.z).normalized()
        }
    }
}

/**
 * Orientação do aparelho em relação ao mundo (Z para cima, rumo arbitrário).
 * O giroscópio é integrado sempre; a gravidade só corrige a deriva quando o braço está calmo,
 * porque durante o golpe o acelerômetro mede sobretudo a aceleração do movimento.
 */
class OrientationFilter {
    var orientation = Quat.IDENTITY
        private set
    private var initialized = false

    fun update(gyro: Vec3, accel: Vec3, dt: Double) {
        if (!initialized) {
            if (accel.length < 1) return
            orientation = Quat.between(accel, Vec3.Z)
            initialized = true
            return
        }
        orientation = orientation * Quat.fromRotationVector(gyro * dt)
        if (kotlin.math.abs(accel.length - GRAVITY) < 1.5 && gyro.length < 3) {
            val error = orientation.rotate(accel.normalized()) cross Vec3.Z
            orientation = Quat.fromRotationVector(error * (CORRECTION * dt).coerceAtMost(1.0)) * orientation
        }
        orientation = orientation.normalized()
    }

    private companion object {
        const val GRAVITY = 9.81
        const val CORRECTION = 2.5
    }
}
