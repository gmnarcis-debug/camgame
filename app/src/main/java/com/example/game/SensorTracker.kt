package com.example.game

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.hardware.display.DisplayManager
import android.view.Display
import android.view.Surface
import kotlin.math.PI

/**
 * Tracks 360-degree camera aim orientation using Rotation Vector (or Gyroscope fallback),
 * properly remapped using DisplayManager default display rotation.
 */
class SensorTracker(
    private val context: Context,
    private val onOrientationChanged: (yawDeg: Float, pitchDeg: Float) -> Unit
) : SensorEventListener {

    private val sensorManager = context.getSystemService(Context.SENSOR_SERVICE) as? SensorManager
    private val rotationSensor: Sensor? =
        sensorManager?.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR)
            ?: sensorManager?.getDefaultSensor(Sensor.TYPE_GAME_ROTATION_VECTOR)

    private val rotationMatrix = FloatArray(9)
    private val remappedMatrix = FloatArray(9)
    private val orientationAngles = FloatArray(3)

    private var baselineYawDeg: Float? = null
    private var lastRawYawDeg: Float = 0f
    private var lastPitchDeg: Float = 0f
    private var started = false

    val hasHardwareSensor: Boolean
        get() = rotationSensor != null

    fun start() {
        if (started || rotationSensor == null || sensorManager == null) return
        baselineYawDeg = null
        started = true
        sensorManager.registerListener(this, rotationSensor, SensorManager.SENSOR_DELAY_GAME)
    }

    fun stop() {
        if (!started) return
        started = false
        sensorManager?.unregisterListener(this)
    }

    fun recenter() {
        baselineYawDeg = lastRawYawDeg
    }

    override fun onSensorChanged(event: SensorEvent) {
        if (event.sensor.type != Sensor.TYPE_ROTATION_VECTOR &&
            event.sensor.type != Sensor.TYPE_GAME_ROTATION_VECTOR
        ) return

        SensorManager.getRotationMatrixFromVector(rotationMatrix, event.values)

        val rotation = context.getSystemService(DisplayManager::class.java)
            ?.getDisplay(Display.DEFAULT_DISPLAY)?.rotation ?: Surface.ROTATION_0

        when (rotation) {
            Surface.ROTATION_90 -> SensorManager.remapCoordinateSystem(
                rotationMatrix,
                SensorManager.AXIS_Y,
                SensorManager.AXIS_MINUS_X,
                remappedMatrix
            )
            Surface.ROTATION_270 -> SensorManager.remapCoordinateSystem(
                rotationMatrix,
                SensorManager.AXIS_MINUS_Y,
                SensorManager.AXIS_X,
                remappedMatrix
            )
            Surface.ROTATION_180 -> SensorManager.remapCoordinateSystem(
                rotationMatrix,
                SensorManager.AXIS_MINUS_X,
                SensorManager.AXIS_MINUS_Y,
                remappedMatrix
            )
            else -> SensorManager.remapCoordinateSystem(
                rotationMatrix,
                SensorManager.AXIS_X,
                SensorManager.AXIS_Z,
                remappedMatrix
            )
        }

        SensorManager.getOrientation(remappedMatrix, orientationAngles)
        val rawYaw = (orientationAngles[0] * 180.0 / PI).toFloat()
        val rawPitch = (-orientationAngles[1] * 180.0 / PI).toFloat().coerceIn(-65f, 65f)

        lastRawYawDeg = rawYaw
        if (baselineYawDeg == null) {
            baselineYawDeg = rawYaw
        }

        val relativeYaw = normalizeAngle(rawYaw - (baselineYawDeg ?: 0f))
        lastPitchDeg = rawPitch
        onOrientationChanged(relativeYaw, rawPitch)
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit

    companion object {
        fun normalizeAngle(angle: Float): Float {
            var a = angle % 360f
            if (a > 180f) a -= 360f
            if (a < -180f) a += 360f
            return a
        }
    }
}
