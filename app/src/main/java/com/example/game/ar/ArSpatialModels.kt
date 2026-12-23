package com.example.game.ar

import com.google.ar.core.Pose
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Right-handed 3D vector in meters relative to ARCore world or ArenaOriginAnchor.
 * Designed with lightweight serialization hooks for future LAN / online multiplayer sync.
 */
data class Vec3(
    val x: Float = 0f,
    val y: Float = 0f,
    val z: Float = 0f
) {
    operator fun plus(other: Vec3): Vec3 = Vec3(x + other.x, y + other.y, z + other.z)
    operator fun minus(other: Vec3): Vec3 = Vec3(x - other.x, y - other.y, z - other.z)
    operator fun times(scalar: Float): Vec3 = Vec3(x * scalar, y * scalar, z * scalar)

    fun dot(other: Vec3): Float = x * other.x + y * other.y + z * other.z

    fun lengthSq(): Float = x * x + y * y + z * z

    fun length(): Float = sqrt(lengthSq())

    fun normalized(): Vec3 {
        val len = length()
        return if (len > 1e-5f) Vec3(x / len, y / len, z / len) else Vec3(0f, 0f, -1f)
    }

    fun distanceTo(other: Vec3): Float = (this - other).length()

    fun encode(): String = "%.3f,%.3f,%.3f".format(x, y, z)

    companion object {
        val ZERO = Vec3(0f, 0f, 0f)

        fun fromPose(pose: Pose): Vec3 = Vec3(pose.tx(), pose.ty(), pose.tz())

        /**
         * Converts ARCore camera pose into a forward ray (ARCore looks down -Z axis).
         */
        fun forwardFromPose(pose: Pose): Vec3 {
            val zAxis = pose.zAxis
            return Vec3(-zAxis[0], -zAxis[1], -zAxis[2]).normalized()
        }

        fun upFromPose(pose: Pose): Vec3 {
            val yAxis = pose.yAxis
            return Vec3(yAxis[0], yAxis[1], yAxis[2]).normalized()
        }

        fun rightFromPose(pose: Pose): Vec3 {
            val xAxis = pose.xAxis
            return Vec3(xAxis[0], xAxis[1], xAxis[2]).normalized()
        }

        /**
         * Projects angular spherical offset (yaw/pitch) to a local 3D coordinate in meters.
         */
        fun fromSpherical(yawDeg: Float, pitchDeg: Float, radiusMeters: Float): Vec3 {
            val yawRad = Math.toRadians(yawDeg.toDouble())
            val pitchRad = Math.toRadians(pitchDeg.toDouble())
            val cosP = cos(pitchRad)
            val x = (sin(yawRad) * cosP * radiusMeters).toFloat()
            val y = (sin(pitchRad) * radiusMeters).toFloat()
            val z = (-cos(yawRad) * cosP * radiusMeters).toFloat()
            return Vec3(x, y, z)
        }
    }
}

/**
 * 3D ray originating from the ARCore camera center pointing along the crosshair view axis.
 */
data class SpatialRay(
    val origin: Vec3,
    val direction: Vec3
) {
    fun pointAt(distanceMeters: Float): Vec3 = origin + direction.normalized() * distanceMeters

    /**
     * Exact ray-sphere intersection distance (or null if missed or behind origin).
     */
    fun intersectSphere(center: Vec3, radiusMeters: Float): Float? {
        val dir = direction.normalized()
        val oc = origin - center
        val b = oc.dot(dir)
        val c = oc.dot(oc) - radiusMeters * radiusMeters
        val discriminant = b * b - c
        if (discriminant < 0f) return null
        val sqrtD = sqrt(discriminant)
        val t1 = -b - sqrtD
        val t2 = -b + sqrtD
        return when {
            t1 > 0.05f -> t1
            t2 > 0.05f -> t2
            else -> null
        }
    }

    companion object {
        fun fromCameraPose(pose: Pose): SpatialRay = SpatialRay(
            origin = Vec3.fromPose(pose),
            direction = Vec3.forwardFromPose(pose)
        )
    }
}

data class SpatialLaserBeam(
    val startWorld: Vec3,
    val endWorld: Vec3
)

data class SpatialTrackingStatus(
    val isTracking: Boolean = false,
    val planesDetected: Int = 0,
    val hasArenaAnchor: Boolean = false,
    val hasBombAnchor: Boolean = false,
    val statusMessageFa: String = "دوربین را به آرامی حرکت دهید تا سطوح شناسایی شوند"
)

data class SpatialRaycastResult(
    val entityId: Long,
    val hitDistanceMeters: Float,
    val hitPointWorld: Vec3,
    val isHeadshot: Boolean
)
