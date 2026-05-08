package it.unimi.thetacamera.sensors

import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager


class AccelerationSensor(sensorManager: SensorManager) : SensorEventListener {
    private val FILTER = 0.1F
    private val currentGravityValues = floatArrayOf(0.0f, 0.0f, 0.0f)
    private val currentAccelerationValues = floatArrayOf(0.0f, 0.0f, 0.0f)

    fun toArray() = arrayOf(x, y, z)

    @get:Synchronized
    val x: Float
        get() = currentAccelerationValues[0]

    @get:Synchronized
    val y: Float
        get() = currentAccelerationValues[1]

    @get:Synchronized
    val z: Float
        get() = currentAccelerationValues[2]

    init {
        val s = sensorManager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
        sensorManager.registerListener(this, s, SensorManager.SENSOR_DELAY_UI)
    }

    override fun onSensorChanged(event: SensorEvent) {
        if (event.sensor.type == Sensor.TYPE_ACCELEROMETER) {
            currentGravityValues[0] =
                event.values[0] * FILTER + currentGravityValues[0] * (1.0f - FILTER)
            currentGravityValues[1] =
                event.values[1] * FILTER + currentGravityValues[1] * (1.0f - FILTER)
            currentGravityValues[2] =
                event.values[2] * FILTER + currentGravityValues[2] * (1.0f - FILTER)

            synchronized(this) {
                currentAccelerationValues[0] = event.values[0] - currentGravityValues[0]
                currentAccelerationValues[1] = event.values[1] - currentGravityValues[1]
                currentAccelerationValues[2] = event.values[2] - currentGravityValues[2]
            }
        }
    }

    override fun onAccuracyChanged(sensor: Sensor, accuracy: Int) {}

}