package com.example.game.lan

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager

/**
 * Multiplayer-dedicated 3DoF orientation tracker using the back camera's true
 * device -Z look axis projected onto the horizontal world plane.
 *
 * Unlike SensorTracker (kept untouched for single-player), this tracker does NOT
 * depend on Display.rotation remapping tables and stays continuous across 360 deg
 * in Landscape (ROTATION_90 / ROTATION_270).
 *
 * Note: Starts with a relative heading baseline (0 deg = facing direction at start),
 * NOT magnetic north and NOT a shared physical ARCore anchor.
 */
class MpOrientationTracker(
    context: Context,
    private val onOrientationChanged: (yawDeg: Float, pitchDeg: Float) -> Unit
) : SensorEventListener {

    private val sensorManager = context.getSystemService(Context.SENSOR_SERVICE) as? SensorManager
    private val rotationSensor: Sensor? =
        sensorManager?.getDefaultSensor(Sensor.TYPE_GAME_ROTATION_VECTOR)
            ?: sensorManager?.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR)

    private val rotationMatrix = FloatArray(9)
    private var baselineYawDeg: Float? = null
    private var lastRawYawDeg: Float = 0f
    private var smoothedYawDeg: Float = 0f
    private var smoothedPitchDeg: Float = 0f
    private var hasSample = false
    private var started = false

    val hasHardwareSensor: Boolean
        get() = rotationSensor != null

    val sensorName: String
        get() = rotationSensor?.name ?: "none"

    fun start() {
        if (started || rotationSensor == null || sensorManager == null) return
        baselineYawDeg = null
        hasSample = false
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
        smoothedYawDeg = 0f
    }

    override fun onSensorChanged(event: SensorEvent) {
        if (event.sensor.type != Sensor.TYPE_GAME_ROTATION_VECTOR &&
            event.sensor.type != Sensor.TYPE_ROTATION_VECTOR
        ) return

        SensorManager.getRotationMatrixFromVector(rotationMatrix, event.values)
        val (rawYaw, rawPitch) = MpSpatialMath.computeBackCameraYawPitchFromRotationMatrix(
            r = rotationMatrix,
            fallbackYawDeg = lastRawYawDeg,
            maxPitchDeg = 65f
        )

        lastRawYawDeg = rawYaw
        if (baselineYawDeg == null) {
            baselineYawDeg = rawYaw
        }

        val relativeYaw = MpSpatialMath.normalizeAngle(rawYaw - (baselineYawDeg ?: 0f))
        if (!hasSample) {
            smoothedYawDeg = relativeYaw
            smoothedPitchDeg = rawPitch
            hasSample = true
        } else {
            // Light low-pass smoothing to kill jitter without introducing lag.
            smoothedYawDeg = MpSpatialMath.lerpAngleDeg(smoothedYawDeg, relativeYaw, 0.35f)
            smoothedPitchDeg += (rawPitch - smoothedPitchDeg) * 0.35f
        }
        onOrientationChanged(smoothedYawDeg, smoothedPitchDeg)
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
}
