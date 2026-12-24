package br.com.swinglivre

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.Handler
import android.os.HandlerThread
import android.os.Looper
import br.com.swinglivre.core.Shot
import br.com.swinglivre.core.Swing
import br.com.swinglivre.core.SwingConfig
import br.com.swinglivre.core.SwingDetector
import br.com.swinglivre.core.Vec3

/** Lê os sensores numa thread própria e entrega os golpes na thread principal. */
class SwingSensor(context: Context) {
    private val manager = context.applicationContext.getSystemService(Context.SENSOR_SERVICE) as SensorManager
    private val gyro: Sensor? = manager.getDefaultSensor(Sensor.TYPE_GYROSCOPE)
    private val accelerometer: Sensor? = manager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
    private val main = Handler(Looper.getMainLooper())
    private var thread: HandlerThread? = null
    private var listener: SensorEventListener? = null

    val available get() = gyro != null && accelerometer != null

    /** [onImpact] roda na thread dos sensores, para o som sair sem esperar a tela. */
    fun start(config: SwingConfig, onImpact: (Shot) -> Unit, onShot: (Shot) -> Unit, onSwing: (Swing) -> Unit) {
        stop()
        if (!available) return
        lateinit var self: SensorEventListener
        fun deliver(block: () -> Unit) = main.post { if (listener === self) block() }
        val detector = SwingDetector(
            config.copy(gyroLimit = gyro!!.maximumRange.toDouble()),
            { shot -> onImpact(shot); deliver { onShot(shot) } },
            { swing -> deliver { onSwing(swing) } },
        )
        self = object : SensorEventListener {
            private var accel: Vec3? = null
            override fun onSensorChanged(e: SensorEvent) {
                val v = Vec3(e.values[0].toDouble(), e.values[1].toDouble(), e.values[2].toDouble())
                if (e.sensor.type == Sensor.TYPE_ACCELEROMETER) accel = v
                else accel?.let { detector.onSample(e.timestamp, v, it) }
            }
            override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {}
        }
        listener = self
        val t = HandlerThread("sensores").apply { start() }
        thread = t
        val handler = Handler(t.looper)
        manager.registerListener(self, accelerometer, PERIOD_US, handler)
        manager.registerListener(self, gyro, PERIOD_US, handler)
    }

    fun stop() {
        listener?.let(manager::unregisterListener)
        listener = null
        thread?.quitSafely()
        thread = null
    }

    private companion object {
        const val PERIOD_US = 5000 // 200 Hz, o máximo sem permissão especial
    }
}
