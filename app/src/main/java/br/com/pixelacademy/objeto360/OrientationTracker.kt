package br.com.pixelacademy.objeto360

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.SystemClock
import android.view.WindowManager
import java.util.ArrayDeque
import kotlin.math.abs

/** Guarda a pose no relógio do sensor para associar a imagem à orientação na sua exposição. */
internal class OrientationTracker(context: Context) : SensorEventListener {
    private val manager = context.getSystemService(Context.SENSOR_SERVICE) as SensorManager
    private val windows = context.getSystemService(Context.WINDOW_SERVICE) as WindowManager
    private val timeline = ArrayDeque<Pair<Long, ScanPose>>()
    private var gravity: FloatArray? = null
    private var magnetic: FloatArray? = null
    private var gravityAt = 0L
    private var magneticAt = 0L
    @Volatile private var running = false

    fun start(): Boolean {
        stop()
        running = true
        for (type in listOf(Sensor.TYPE_GAME_ROTATION_VECTOR, Sensor.TYPE_ROTATION_VECTOR, Sensor.TYPE_GEOMAGNETIC_ROTATION_VECTOR)) {
            val source = manager.getDefaultSensor(type) ?: continue
            if (manager.registerListener(this, source, SensorManager.SENSOR_DELAY_GAME)) return true
        }
        val down = manager.getDefaultSensor(Sensor.TYPE_GRAVITY) ?: manager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
        val compass = manager.getDefaultSensor(Sensor.TYPE_MAGNETIC_FIELD)
        if (down != null && compass != null &&
            manager.registerListener(this, down, SensorManager.SENSOR_DELAY_GAME) &&
            manager.registerListener(this, compass, SensorManager.SENSOR_DELAY_GAME)) return true
        stop()
        return false
    }

    fun stop() {
        running = false
        manager.unregisterListener(this)
        synchronized(timeline) { timeline.clear() }
        gravity = null
        magnetic = null
    }

    fun poseAt(timestampNanos: Long): ScanPose? = synchronized(timeline) {
        val whenNanos = if (timestampNanos > 0L) timestampNanos else SystemClock.elapsedRealtimeNanos()
        val closest = timeline.minByOrNull { abs(it.first - whenNanos) }
        closest?.takeIf { abs(it.first - whenNanos) <= 350_000_000L }?.second
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit

    @Suppress("DEPRECATION")
    override fun onSensorChanged(event: SensorEvent) {
        if (!running) return
        val matrix = FloatArray(9)
        when (event.sensor.type) {
            Sensor.TYPE_GAME_ROTATION_VECTOR, Sensor.TYPE_ROTATION_VECTOR, Sensor.TYPE_GEOMAGNETIC_ROTATION_VECTOR ->
                SensorManager.getRotationMatrixFromVector(matrix, event.values)
            else -> {
                if (event.sensor.type == Sensor.TYPE_MAGNETIC_FIELD) {
                    if (event.accuracy == SensorManager.SENSOR_STATUS_UNRELIABLE) return
                    magnetic = event.values.copyOf(3)
                    magneticAt = event.timestamp
                } else {
                    val previous = gravity
                    gravity = if (event.sensor.type == Sensor.TYPE_ACCELEROMETER && previous != null) {
                        FloatArray(3) { .85f * previous[it] + .15f * event.values[it] }
                    } else event.values.copyOf(3)
                    gravityAt = event.timestamp
                }
                val g = gravity ?: return
                val m = magnetic ?: return
                if (abs(gravityAt - magneticAt) > 500_000_000L || !SensorManager.getRotationMatrix(matrix, null, g, m)) return
            }
        }
        val pose = ScanPose.fromDeviceMatrix(matrix, windows.defaultDisplay.rotation) ?: return
        synchronized(timeline) {
            if (running) {
                timeline.addLast(event.timestamp to pose)
                while (timeline.size > 96) timeline.removeFirst()
            }
        }
    }
}
