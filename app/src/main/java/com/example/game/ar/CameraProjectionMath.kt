package com.example.game.ar

import com.example.game.BattleEngine
import com.example.game.SensorTracker
import kotlin.math.abs
import kotlin.math.atan
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.tan

/**
 * Exact optical parameters extracted from the active CameraX/Camera2 device camera.
 * [isMeasuredFromHardware] is true ONLY when sensor physical size and focal length
 * were read directly from [android.hardware.camera2.CameraCharacteristics].
 */
data class CameraOpticalSpecs(
    val isMeasuredFromHardware: Boolean = false,
    val cameraId: String = "unavailable",
    val sensorWidthMm: Float = 0f,
    val sensorHeightMm: Float = 0f,
    val focalLengthMm: Float = 0f,
    val sensorOrientationDeg: Int = 90,
    val previewWidthPx: Int = 0,
    val previewHeightPx: Int = 0,
    val viewWidthPx: Int = 0,
    val viewHeightPx: Int = 0,
    val zoomRatio: Float = 1.0f,
    val minZoomRatio: Float = 1.0f,
    val maxZoomRatio: Float = 1.0f,
    val nativeSensorHFovDeg: Float = 0f,
    val nativeSensorVFovDeg: Float = 0f,
    val effectiveViewHFovDeg: Float = 66f,
    val effectiveViewVFovDeg: Float = 40f,
    val scopeActive: Boolean = false,
    val sourceLabel: String = "FALLBACK_NO_CAMERA2_SPECS"
)

data class ProjectedPoint(
    val screenX: Float,
    val screenY: Float,
    val nx: Float,
    val ny: Float
)

data class ProjectionErrorSample(
    val offsetYawDeg: Float,
    val offsetPitchDeg: Float,
    val pinholeX: Float,
    val pinholeY: Float,
    val legacyX: Float,
    val legacyY: Float,
    val errorXPx: Float,
    val errorYPx: Float
)

/**
 * Exact pinhole camera projection & Camera2 FOV derivation utilities for Single-Player.
 *
 * Replaces ad-hoc multipliers (0.52f horizontal, 0.44f vertical, linear fov*0.5f,
 * hardcoded portrait fov*0.72f) with true camera-space tangent-plane projection matching
 * PreviewView.ScaleType.FILL_CENTER and active CameraX zoomRatio.
 */
object CameraProjectionMath {

    /** Desired optical/digital zoom multiplier when player toggles Scope in CameraX mode. */
    const val DESIRED_SCOPE_ZOOM_MULTIPLIER = 1.6f

    /**
     * Exact pinhole FOV in degrees from physical sensor dimension (mm) and focal length (mm):
     *   fov = 2 * atan(sensorMm / (2 * focalLengthMm))
     */
    fun fovDegFromSensorAndFocal(sensorDimensionMm: Float, focalLengthMm: Float): Float {
        if (sensorDimensionMm <= 0f || focalLengthMm <= 0f) return 0f
        return Math.toDegrees(2.0 * atan((sensorDimensionMm / (2.0 * focalLengthMm)))).toFloat()
    }

    /**
     * Computes exact effective horizontal & vertical FOV visible inside a Landscape
     * PreviewView using [android.view.View] dimensions, Camera2 sensor physical size,
     * active focal length, preview buffer resolution, FILL_CENTER crop, and live zoomRatio.
     */
    fun computeCameraOpticalSpecs(
        cameraId: String,
        sensorWidthMm: Float,
        sensorHeightMm: Float,
        focalLengthMm: Float,
        sensorOrientationDeg: Int,
        previewWidthPx: Int,
        previewHeightPx: Int,
        viewWidthPx: Int,
        viewHeightPx: Int,
        zoomRatio: Float = 1.0f,
        minZoomRatio: Float = 1.0f,
        maxZoomRatio: Float = 1.0f,
        scopeActive: Boolean = false
    ): CameraOpticalSpecs {
        val safeZoom = zoomRatio.coerceIn(
            minZoomRatio.coerceAtLeast(0.5f),
            maxZoomRatio.coerceAtLeast(1.0f)
        )
        if (sensorWidthMm <= 0f || sensorHeightMm <= 0f || focalLengthMm <= 0f) {
            return buildAspectFallbackSpecs(
                viewWidthPx = viewHeightPx.coerceAtLeast(1).let { viewWidthPx.coerceAtLeast(1) },
                viewHeightPx = viewHeightPx.coerceAtLeast(1),
                baseHFovDeg = 66f,
                zoomRatio = safeZoom,
                scopeActive = scopeActive,
                sourceLabel = "FALLBACK_INVALID_CAMERA2_METRICS"
            )
        }

        // Physical sensor axes in Android Camera2 are reported in the sensor's native orientation.
        // Align sensor long/short axes with the current Landscape display viewport (w >= h)
        // or Portrait viewport (h > w) using sensor orientation modulo 180.
        val isViewLandscape = viewWidthPx >= viewHeightPx
        val sensorLongMm = maxOf(sensorWidthMm, sensorHeightMm)
        val sensorShortMm = minOf(sensorWidthMm, sensorHeightMm)
        val orientedSensorWMm = if (isViewLandscape) sensorLongMm else sensorShortMm
        val orientedSensorHMm = if (isViewLandscape) sensorShortMm else sensorLongMm

        val nativeSensorHFovDeg = fovDegFromSensorAndFocal(orientedSensorWMm, focalLengthMm)
        val nativeSensorVFovDeg = fovDegFromSensorAndFocal(orientedSensorHMm, focalLengthMm)

        var tanHalfH = tan(Math.toRadians(nativeSensorHFovDeg * 0.5)).toFloat()
        var tanHalfV = tan(Math.toRadians(nativeSensorVFovDeg * 0.5)).toFloat()

        // Step 1: Account for CameraX Preview stream aspect crop relative to the physical sensor.
        if (previewWidthPx > 0 && previewHeightPx > 0) {
            val previewLong = maxOf(previewWidthPx, previewHeightPx).toFloat()
            val previewShort = minOf(previewWidthPx, previewHeightPx).toFloat()
            val previewAspect = if (isViewLandscape) previewLong / previewShort else previewShort / previewLong
            val sensorAspect = orientedSensorWMm / orientedSensorHMm
            if (previewAspect > sensorAspect) {
                // Stream is wider than sensor -> top/bottom cropped
                tanHalfV *= (sensorAspect / previewAspect)
            } else if (previewAspect < sensorAspect) {
                // Stream is taller than sensor -> left/right cropped
                tanHalfH *= (previewAspect / sensorAspect)
            }
        }

        // Step 2: Account for PreviewView.ScaleType.FILL_CENTER crop to actual view size.
        if (viewWidthPx > 0 && viewHeightPx > 0) {
            val viewAspect = viewWidthPx.toFloat() / viewHeightPx.toFloat()
            val streamAspect = tanHalfH / tanHalfV.coerceAtLeast(1e-5f)
            if (viewAspect > streamAspect) {
                // View is wider than stream (e.g. 20:9 phone showing 16:9 or 4:3 buffer)
                // FILL_CENTER fills width and crops top/bottom -> vertical FOV narrows.
                tanHalfV *= (streamAspect / viewAspect)
            } else if (viewAspect < streamAspect) {
                // View is taller than stream -> FILL_CENTER fills height and crops left/right.
                tanHalfH *= (viewAspect / streamAspect)
            }
        }

        // Step 3: Apply live CameraX zoomRatio (zoom narrows tan(halfFov) exactly by 1 / zoom).
        tanHalfH /= safeZoom
        tanHalfV /= safeZoom

        val effectiveHFov = Math.toDegrees(2.0 * atan(tanHalfH.toDouble())).toFloat()
        val effectiveVFov = Math.toDegrees(2.0 * atan(tanHalfV.toDouble())).toFloat()

        return CameraOpticalSpecs(
            isMeasuredFromHardware = true,
            cameraId = cameraId,
            sensorWidthMm = sensorWidthMm,
            sensorHeightMm = sensorHeightMm,
            focalLengthMm = focalLengthMm,
            sensorOrientationDeg = sensorOrientationDeg,
            previewWidthPx = previewWidthPx,
            previewHeightPx = previewHeightPx,
            viewWidthPx = viewWidthPx,
            viewHeightPx = viewHeightPx,
            zoomRatio = safeZoom,
            minZoomRatio = minZoomRatio,
            maxZoomRatio = maxZoomRatio,
            nativeSensorHFovDeg = nativeSensorHFovDeg,
            nativeSensorVFovDeg = nativeSensorVFovDeg,
            effectiveViewHFovDeg = effectiveHFov,
            effectiveViewVFovDeg = effectiveVFov,
            scopeActive = scopeActive,
            sourceLabel = "HARDWARE_CAMERA2"
        )
    }

    /**
     * Aspect-ratio-correct pinhole fallback used ONLY when Camera2 hardware metrics
     * are unavailable (e.g. Virtual Arena without camera). Explicitly marks
     * [CameraOpticalSpecs.isMeasuredFromHardware] as false.
     */
    fun buildAspectFallbackSpecs(
        viewWidthPx: Int,
        viewHeightPx: Int,
        baseHFovDeg: Float = 66f,
        zoomRatio: Float = 1.0f,
        scopeActive: Boolean = false,
        sourceLabel: String = "FALLBACK_NO_CAMERA2_SPECS"
    ): CameraOpticalSpecs {
        val safeW = viewWidthPx.coerceAtLeast(1)
        val safeH = viewHeightPx.coerceAtLeast(1)
        val safeZoom = zoomRatio.coerceAtLeast(0.5f)
        val tanHalfH = (tan(Math.toRadians(baseHFovDeg * 0.5)) / safeZoom).toFloat()
        val tanHalfV = tanHalfH * (safeH.toFloat() / safeW.toFloat())
        val hFov = Math.toDegrees(2.0 * atan(tanHalfH.toDouble())).toFloat()
        val vFov = Math.toDegrees(2.0 * atan(tanHalfV.toDouble())).toFloat()
        return CameraOpticalSpecs(
            isMeasuredFromHardware = false,
            viewWidthPx = safeW,
            viewHeightPx = safeH,
            zoomRatio = safeZoom,
            effectiveViewHFovDeg = hFov,
            effectiveViewVFovDeg = vFov,
            scopeActive = scopeActive,
            sourceLabel = sourceLabel
        )
    }

    /**
     * Clamps desired Scope zoom to the active camera's real supported zoom range so
     * CameraX preview zoom, projection FOV, and sprite scaling remain strictly synchronized.
     */
    fun computeTargetScopeZoom(
        isScoped: Boolean,
        minZoomRatio: Float,
        maxZoomRatio: Float,
        desiredMult: Float = DESIRED_SCOPE_ZOOM_MULTIPLIER
    ): Float {
        val base = 1.0f.coerceIn(minZoomRatio.coerceAtLeast(0.5f), maxZoomRatio.coerceAtLeast(1.0f))
        return if (isScoped) {
            (base * desiredMult).coerceIn(minZoomRatio.coerceAtLeast(0.5f), maxZoomRatio.coerceAtLeast(1.0f))
        } else {
            base
        }
    }

    /**
     * Exact 3D pinhole projection from spherical world (yawDeg, pitchDeg) onto screen pixels
     * using right-handed Y-up camera axes matching [Vec3.fromSpherical]:
     *   world forward = (sin(yaw)*cos(pitch), sin(pitch), -cos(yaw)*cos(pitch))
     *   camera right  = (cos(camYaw), 0, sin(camYaw))
     *   camera up     = (-sin(camYaw)*sin(camPitch), cos(camPitch), cos(camYaw)*sin(camPitch))
     *
     * Returns null if target lies behind the camera near plane.
     */
    fun projectToScreen(
        entityYawDeg: Float,
        entityPitchDeg: Float,
        camYawDeg: Float,
        camPitchDeg: Float,
        viewHFovDeg: Float,
        viewVFovDeg: Float,
        widthPx: Float,
        heightPx: Float
    ): ProjectedPoint? {
        if (widthPx <= 0f || heightPx <= 0f || viewHFovDeg <= 1f || viewVFovDeg <= 1f) return null

        val eVec = Vec3.fromSpherical(entityYawDeg, entityPitchDeg, 1f)
        val cy = Math.toRadians(camYawDeg.toDouble())
        val cp = Math.toRadians(camPitchDeg.toDouble())

        val sinY = sin(cy); val cosY = cos(cy)
        val sinP = sin(cp); val cosP = cos(cp)

        // Camera orthonormal basis in world frame (matches Vec3.fromSpherical exactly)
        val fwdX = (sinY * cosP).toFloat()
        val fwdY = sinP.toFloat()
        val fwdZ = (-cosY * cosP).toFloat()

        val rightX = cosY.toFloat()
        val rightY = 0f
        val rightZ = sinY.toFloat()

        val upX = (-sinY * sinP).toFloat()
        val upY = cosP.toFloat()
        val upZ = (cosY * sinP).toFloat()

        val depth = eVec.x * fwdX + eVec.y * fwdY + eVec.z * fwdZ
        if (depth <= 0.05f) return null

        val localX = eVec.x * rightX + eVec.y * rightY + eVec.z * rightZ
        val localY = eVec.x * upX + eVec.y * upY + eVec.z * upZ

        val tanHalfH = tan(Math.toRadians(viewHFovDeg * 0.5)).toFloat().coerceAtLeast(1e-4f)
        val tanHalfV = tan(Math.toRadians(viewVFovDeg * 0.5)).toFloat().coerceAtLeast(1e-4f)

        val nx = (localX / depth) / tanHalfH
        val ny = -(localY / depth) / tanHalfV

        val sx = (widthPx * 0.5f) + nx * (widthPx * 0.5f)
        val sy = (heightPx * 0.5f) + ny * (heightPx * 0.5f)
        return ProjectedPoint(screenX = sx, screenY = sy, nx = nx, ny = ny)
    }

    /**
     * Measures exact pixel discrepancy between the legacy BattleCanvas formula
     * (`entityScreenOffset` linear `fov*0.5` / `fov*0.72` + `w*0.52` / `h*0.44`)
     * and the true pinhole projection for the given optical specs and screen size.
     */
    fun compareLegacyVsPinhole(
        offsetYawDeg: Float,
        offsetPitchDeg: Float,
        specs: CameraOpticalSpecs,
        legacyFovDeg: Float = if (specs.scopeActive) 36f else 66f
    ): ProjectionErrorSample? {
        val w = specs.viewWidthPx.coerceAtLeast(1).toFloat()
        val h = specs.viewHeightPx.coerceAtLeast(1).toFloat()
        val pin = projectToScreen(
            entityYawDeg = SensorTracker.normalizeAngle(offsetYawDeg),
            entityPitchDeg = offsetPitchDeg,
            camYawDeg = 0f,
            camPitchDeg = 0f,
            viewHFovDeg = specs.effectiveViewHFovDeg,
            viewVFovDeg = specs.effectiveViewVFovDeg,
            widthPx = w,
            heightPx = h
        ) ?: return null

        val (lnx, lny) = BattleEngine.entityScreenOffset(
            entityYaw = offsetYawDeg,
            entityPitch = offsetPitchDeg,
            camYaw = 0f,
            camPitch = 0f,
            fovDeg = legacyFovDeg
        )
        val lx = (w * 0.5f) + lnx * (w * 0.52f)
        val ly = (h * 0.5f) + lny * (h * 0.44f)

        return ProjectionErrorSample(
            offsetYawDeg = offsetYawDeg,
            offsetPitchDeg = offsetPitchDeg,
            pinholeX = pin.screenX,
            pinholeY = pin.screenY,
            legacyX = lx,
            legacyY = ly,
            errorXPx = abs(lx - pin.screenX),
            errorYPx = abs(ly - pin.screenY)
        )
    }
}
