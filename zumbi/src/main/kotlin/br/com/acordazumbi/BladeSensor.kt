package br.com.acordazumbi

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.Handler
import android.os.HandlerThread
import br.com.acordazumbi.core.BladePose
import br.com.acordazumbi.core.BladeTracker
import br.com.acordazumbi.core.Strike
import br.com.swinglivre.core.Vec3

/** Lê os sensores numa thread própria. Os avisos saem nessa thread, para não esperar a tela. */
class BladeSensor(context: Context) {
    private val manager = context.applicationContext.getSystemService(Context.SENSOR_SERVICE) as SensorManager
    private val gyro: Sensor? = manager.getDefaultSensor(Sensor.TYPE_GYROSCOPE)
    private val accelerometer: Sensor? = manager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
    private var thread: HandlerThread? = null
    private var listener: SensorEventListener? = null
    @Volatile private var tracker: BladeTracker? = null

    val available get() = gyro != null && accelerometer != null

    fun recenter() { tracker?.recenter() }

    fun start(onPose: (BladePose) -> Unit, onStrike: (Strike) -> Unit) {
        stop()
        if (!available) return
        val t = BladeTracker(onStrike).also { tracker = it }
        val l = object : SensorEventListener {
            private var accel: Vec3? = null
            override fun onSensorChanged(e: SensorEvent) {
                val v = Vec3(e.values[0].toDouble(), e.values[1].toDouble(), e.values[2].toDouble())
                if (e.sensor.type == Sensor.TYPE_ACCELEROMETER) accel = v
                else accel?.let { t.onSample(e.timestamp, v, it); onPose(t.pose) }
            }
            override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {}
        }
        listener = l
        val h = HandlerThread("sensores").apply { start() }
        thread = h
        val handler = Handler(h.looper)
        manager.registerListener(l, accelerometer, PERIOD_US, handler)
        manager.registerListener(l, gyro, PERIOD_US, handler)
    }

    fun stop() {
        listener?.let(manager::unregisterListener)
        listener = null
        tracker = null
        thread?.quitSafely()
        thread = null
    }

    private companion object {
        const val PERIOD_US = 5000 // 200 Hz, o máximo sem permissão especial
    }
}
