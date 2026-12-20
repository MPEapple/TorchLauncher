package com.torch.launcher.input.platform

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import com.torch.launcher.input.runtime.Output

class GyroLook(
    context: Context,
    private val output: () -> Output,
) : SensorEventListener {

    private val manager = context.getSystemService(Context.SENSOR_SERVICE) as SensorManager
    private val sensor: Sensor? = manager.getDefaultSensor(Sensor.TYPE_GYROSCOPE)

    var sensitivity: Float = 1.0f

    var invertY: Boolean = false

    var enabled: Boolean = false
        set(value) {
            if (field == value) return
            field = value
            if (value) start() else stop()
        }

    private var lastTs = 0L

    val available: Boolean get() = sensor != null

    fun start() {
        val s = sensor ?: return
        lastTs = 0L
        manager.registerListener(this, s, SensorManager.SENSOR_DELAY_GAME)
    }

    fun stop() {
        manager.unregisterListener(this)
        lastTs = 0L
    }

    override fun onSensorChanged(event: SensorEvent) {
        if (!enabled) return
        if (event.sensor.type != Sensor.TYPE_GYROSCOPE) return

        val dt = if (lastTs == 0L) {
            DEFAULT_DT
        } else {
            ((event.timestamp - lastTs) / NS_PER_SECOND).coerceIn(MIN_DT, MAX_DT)
        }
        lastTs = event.timestamp

        val yaw = -event.values[1] * RAD_TO_DEG * dt * sensitivity
        val pitch = event.values[0] * RAD_TO_DEG * dt * sensitivity

        if (yaw == 0f && pitch == 0f) return
        output().look(yaw, if (invertY) -pitch else pitch)
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit

    fun release() {
        stop()
    }

    companion object {
        private const val NS_PER_SECOND = 1_000_000_000f
        private const val RAD_TO_DEG = 57.29578f
        private const val DEFAULT_DT = 1f / 60f
        private const val MIN_DT = 1f / 240f
        private const val MAX_DT = 1f / 10f
    }
}
