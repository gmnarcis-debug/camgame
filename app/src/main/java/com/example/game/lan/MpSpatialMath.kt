package com.example.game.lan

import com.example.game.ar.Vec3
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.hypot
import kotlin.math.sqrt

/**
 * Pure-Kotlin right-handed spatial math, back-camera orientation extraction,
 * FOV projection, and pose smoothing helpers for Multiplayer.
 *
 * Coordinate convention (matches Vec3.fromSpherical & ARCore):
 * - +X: Right
 * - +Y: Up
 * - -Z: Forward (yaw = 0 deg, pitch = 0 deg)
 * - Increasing yaw (+deg): Turning RIGHT (clockwise when viewed from above)
 * - Increasing pitch (+deg): Tilting UP
 */
object MpSpatialMath {

    const val MIN_VALID_DISTANCE_METERS = 0.15f
    const val POSE_STALE_MS = 2_000L
    const val POSE_EXPIRE_MS = 10_000L
    const val CAMERA_FREEZE_THRESHOLD_MS = 1_500L

    fun normalizeAngle(angleDeg: Float): Float {
        if (!angleDeg.isFinite()) return 0f
        var a = angleDeg % 360f
        if (a > 180f) a -= 360f
        if (a < -180f) a += 360f
        return a
    }

    /** Shortest signed angular difference from [fromDeg] to [toDeg] in (-180, 180]. */
    fun shortestAngleDelta(fromDeg: Float, toDeg: Float): Float =
        normalizeAngle(toDeg - fromDeg)

    fun lerpAngleDeg(fromDeg: Float, toDeg: Float, alpha: Float): Float {
        val t = alpha.coerceIn(0f, 1f)
        return normalizeAngle(fromDeg + shortestAngleDelta(fromDeg, toDeg) * t)
    }

    fun lerpVec3(from: Vec3, to: Vec3, alpha: Float): Vec3 {
        val t = alpha.coerceIn(0f, 1f)
        return Vec3(
            x = from.x + (to.x - from.x) * t,
            y = from.y + (to.y - from.y) * t,
            z = from.z + (to.z - from.z) * t
        )
    }

    /**
     * Extracts rotation-mode-independent back-camera yaw & pitch from Android's
     * 3x3 row-major rotation matrix (SensorManager.getRotationMatrixFromVector).
     *
     * Because the back camera always looks along natural device -Z regardless of
     * whether the display is ROTATION_0, ROTATION_90, ROTATION_180, or ROTATION_270,
     * world forward = (-R[2], -R[5], -R[8]) is immune to landscape remap bugs and
     * avoids Euler gimbal lock.
     *
     * World frame: +x = East, +y = North, +z = Up.
     * Returns (yawDeg CW from North, pitchDeg positive looking up).
     */
    fun computeBackCameraYawPitchFromRotationMatrix(
        r: FloatArray,
        fallbackYawDeg: Float = 0f,
        maxPitchDeg: Float = 65f
    ): Pair<Float, Float> {
        if (r.size < 9) return fallbackYawDeg to 0f
        val fx = -r[2]
        val fy = -r[5]
        val fz = -r[8]
        if (!fx.isFinite() || !fy.isFinite() || !fz.isFinite()) return fallbackYawDeg to 0f

        val horiz = hypot(fx.toDouble(), fy.toDouble())
        val yawDeg = if (horiz > 0.08) {
            normalizeAngle(Math.toDegrees(atan2(fx.toDouble(), fy.toDouble())).toFloat())
        } else {
            // Near zenith/nadir horizontal heading is undefined; hold last stable yaw.
            normalizeAngle(fallbackYawDeg)
        }
        val pitchDeg = Math.toDegrees(atan2(fz.toDouble(), horiz)).toFloat()
            .coerceIn(-maxPitchDeg, maxPitchDeg)
        return yawDeg to pitchDeg
    }

    data class ProjectedTarget(
        val screenX: Float,
        val screenY: Float,
        val distanceMeters: Float,
        val targetYawDeg: Float,
        val targetPitchDeg: Float,
        val deltaYawDeg: Float,
        val deltaPitchDeg: Float,
        val inFov: Boolean,
        val inRenderMargin: Boolean,
        val isDegenerate: Boolean
    )

    /**
     * Projects a target in shared room coordinates onto the viewer's screen.
     * Guards strictly against near-zero distances (no NaN, no wild angle flips).
     */
    fun projectToScreen(
        targetSharedPos: Vec3,
        viewerSharedPos: Vec3,
        viewerYawDeg: Float,
        viewerPitchDeg: Float,
        widthPx: Float,
        heightPx: Float,
        halfFovXDeg: Float = 36f,
        halfFovYDeg: Float = 26f,
        marginDeg: Float = 14f
    ): ProjectedTarget {
        val rel = targetSharedPos - viewerSharedPos
        val rawDist = sqrt(rel.x * rel.x + rel.y * rel.y + rel.z * rel.z)
        if (!rawDist.isFinite() || !viewerYawDeg.isFinite() || !viewerPitchDeg.isFinite() ||
            widthPx <= 0f || heightPx <= 0f || halfFovXDeg <= 0f || halfFovYDeg <= 0f
        ) {
            return ProjectedTarget(
                screenX = -10000f,
                screenY = -10000f,
                distanceMeters = 0f,
                targetYawDeg = 0f,
                targetPitchDeg = 0f,
                deltaYawDeg = 180f,
                deltaPitchDeg = 0f,
                inFov = false,
                inRenderMargin = false,
                isDegenerate = true
            )
        }

        if (rawDist < MIN_VALID_DISTANCE_METERS) {
            // Overlapping/collapsed coordinates: report honestly as degenerate instead of
            // producing bogus atan2 bearing flicker.
            return ProjectedTarget(
                screenX = -10000f,
                screenY = -10000f,
                distanceMeters = rawDist,
                targetYawDeg = 0f,
                targetPitchDeg = 0f,
                deltaYawDeg = 180f,
                deltaPitchDeg = 0f,
                inFov = false,
                inRenderMargin = false,
                isDegenerate = true
            )
        }

        val horizDist = sqrt(rel.x * rel.x + rel.z * rel.z)
        val targetYaw = (atan2(rel.x.toDouble(), -rel.z.toDouble()) * 180.0 / PI).toFloat()
        val targetPitch = (atan2(rel.y.toDouble(), horizDist.toDouble()) * 180.0 / PI).toFloat()
        val dy = normalizeAngle(targetYaw - viewerYawDeg)
        val dp = targetPitch - viewerPitchDeg

        val inFov = abs(dy) <= halfFovXDeg && abs(dp) <= halfFovYDeg
        val inRenderMargin = abs(dy) <= (halfFovXDeg + marginDeg) && abs(dp) <= (halfFovYDeg + marginDeg)
        // Pinhole projection with one focal length for both axes, matching the camera preview.
        val yawRad = Math.toRadians(dy.toDouble())
        val camPitchRad = Math.toRadians(viewerPitchDeg.toDouble())
        val right = horizDist * kotlin.math.sin(yawRad)
        val ahead = horizDist * kotlin.math.cos(yawRad)
        val depth = ahead * kotlin.math.cos(camPitchRad) + rel.y * kotlin.math.sin(camPitchRad)
        val up = rel.y * kotlin.math.cos(camPitchRad) - ahead * kotlin.math.sin(camPitchRad)
        val focalPx = widthPx * 0.5 / kotlin.math.tan(Math.toRadians(halfFovXDeg.toDouble()))
        val sx = if (depth > 0.05) (widthPx * 0.5 + focalPx * right / depth).toFloat() else -10000f
        val sy = if (depth > 0.05) (heightPx * 0.5 - focalPx * up / depth).toFloat() else -10000f

        return ProjectedTarget(
            screenX = sx,
            screenY = sy,
            distanceMeters = rawDist,
            targetYawDeg = targetYaw,
            targetPitchDeg = targetPitch,
            deltaYawDeg = dy,
            deltaPitchDeg = dp,
            inFov = inFov,
            inRenderMargin = inRenderMargin,
            isDegenerate = false
        )
    }

    /** Computes player sprite height/size in dp from real distance in meters. */
    fun playerSpriteSizeDp(distanceMeters: Float): Float {
        val safeDist = distanceMeters.coerceAtLeast(1.0f)
        return (260f / safeDist).coerceIn(48f, 130f)
    }
}

data class SmoothedPlayerPose(
    val player: LanPlayerInfo,
    val smoothedPos: Vec3,
    val smoothedYawDeg: Float,
    val smoothedPitchDeg: Float,
    val lastValidMs: Long,
    val isStale: Boolean
)

/**
 * Pure-Kotlin smoothing cache keeping remote player poses stable across transient
 * UDP/snapshot jitter so opponents never flicker out during brief packet hiccups.
 */
class RemotePoseSmoother(
    private val posLerpAlpha: Float = 0.28f,
    private val angleLerpAlpha: Float = 0.30f,
    private val staleAfterMs: Long = MpSpatialMath.POSE_STALE_MS,
    private val expireAfterMs: Long = MpSpatialMath.POSE_EXPIRE_MS
) {
    private val entries = LinkedHashMap<String, SmoothedPlayerPose>()

    fun update(
        remotePlayers: List<LanPlayerInfo>,
        nowMs: Long
    ): List<SmoothedPlayerPose> {
        val seenIds = HashSet<String>()
        for (p in remotePlayers) {
            if (p.isEliminated) {
                entries.remove(p.playerId)
                continue
            }
            seenIds.add(p.playerId)
            val prev = entries[p.playerId]
            val hasFreshPacket = p.isConnected &&
                p.pos.x.isFinite() && p.pos.y.isFinite() && p.pos.z.isFinite() &&
                p.yawDeg.isFinite() && p.pitchDeg.isFinite()

            if (prev == null) {
                if (hasFreshPacket) {
                    entries[p.playerId] = SmoothedPlayerPose(
                        player = p,
                        smoothedPos = p.pos,
                        smoothedYawDeg = MpSpatialMath.normalizeAngle(p.yawDeg),
                        smoothedPitchDeg = p.pitchDeg.coerceIn(-89f, 89f),
                        lastValidMs = nowMs,
                        isStale = false
                    )
                }
            } else if (hasFreshPacket) {
                val jumpDist = prev.smoothedPos.distanceTo(p.pos)
                val nextPos = if (jumpDist > 4.0f) p.pos else MpSpatialMath.lerpVec3(prev.smoothedPos, p.pos, posLerpAlpha)
                entries[p.playerId] = SmoothedPlayerPose(
                    player = p,
                    smoothedPos = nextPos,
                    smoothedYawDeg = MpSpatialMath.lerpAngleDeg(prev.smoothedYawDeg, p.yawDeg, angleLerpAlpha),
                    smoothedPitchDeg = prev.smoothedPitchDeg + (p.pitchDeg - prev.smoothedPitchDeg) * angleLerpAlpha,
                    lastValidMs = nowMs,
                    isStale = false
                )
            } else {
                // Keep last valid position for brief drops; mark stale instead of flickering out.
                val age = (nowMs - prev.lastValidMs).coerceAtLeast(0L)
                entries[p.playerId] = prev.copy(
                    player = p,
                    isStale = age >= staleAfterMs
                )
            }
        }

        // Remove expired entries or players no longer in snapshot beyond expire window.
        val iter = entries.entries.iterator()
        while (iter.hasNext()) {
            val e = iter.next()
            val age = (nowMs - e.value.lastValidMs).coerceAtLeast(0L)
            if (age > expireAfterMs) {
                iter.remove()
            } else if (e.key !in seenIds) {
                e.setValue(e.value.copy(isStale = age >= staleAfterMs))
            }
        }
        return entries.values.toList()
    }

    fun clear() {
        entries.clear()
    }
}

data class MpCameraDiagnostics(
    val streamState: String = "UNKNOWN",
    val cameraState: String = "IDLE",
    val fps: Float = 0f,
    val frameCount: Long = 0L,
    val lastFrameAgeMs: Long = -1L,
    val isFrozen: Boolean = false,
    val errorMessage: String? = null
)
