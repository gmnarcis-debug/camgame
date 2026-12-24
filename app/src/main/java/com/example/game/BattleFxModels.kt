package com.example.game

import androidx.compose.ui.graphics.Color
import com.example.game.ar.Vec3
import com.example.model.ThrowableType
import com.example.ui.theme.NeonAmber

/**
 * Real-time thrown projectile simulated in meters relative to ArenaOriginAnchor
 * so the exact same physics arc, spin, trail, bounce, and fuse detonation drive
 * ARCORE_3D, CAMERAX_3DOF, and VIRTUAL_ARENA consistently.
 */
data class ThrownGrenade(
    val id: Long,
    val type: ThrowableType,
    val localPos: Vec3,
    val velocity: Vec3,
    val rotX: Float = 0f,
    val rotY: Float = 0f,
    val rotZ: Float = 0f,
    val fuseRemainingMs: Long,
    val fuseTotalMs: Long,
    val floorLocalY: Float = -1.2f,
    val bounces: Int = 0,
    val trail: List<Vec3> = emptyList()
)

/**
 * Expanding fireball / flash / EMP shockwave / smoke / spark explosion.
 */
data class ActiveExplosion(
    val id: Long,
    val type: ThrowableType?, // null = entity destruction explosion
    val localPos: Vec3,
    val ageMs: Long = 0L,
    val durationMs: Long = 900L,
    val maxRadiusMeters: Float = 1.6f,
    val seed: Float = 0f
) {
    val progress: Float get() = (ageMs.toFloat() / durationMs.coerceAtLeast(1L)).coerceIn(0f, 1f)
}

/**
 * Destroyed drone/boss/target falling with gravity, tumbling, and smoking before final burst.
 */
data class DyingEntity(
    val id: Long,
    val kind: EntityKind,
    val localPos: Vec3,
    val velocity: Vec3,
    val yawDeg: Float,
    val pitchDeg: Float,
    val spinDeg: Float = 0f,
    val ageMs: Long = 0L,
    val durationMs: Long = 780L
) {
    val progress: Float get() = (ageMs.toFloat() / durationMs.coerceAtLeast(1L)).coerceIn(0f, 1f)
}

/**
 * Short glowing spark burst at the exact laser raycast impact point.
 */
data class LaserImpactFx(
    val id: Long,
    val localPos: Vec3,
    val color: Color = NeonAmber,
    val isHeadshot: Boolean = false,
    val ageMs: Long = 0L,
    val durationMs: Long = 320L
) {
    val progress: Float get() = (ageMs.toFloat() / durationMs.coerceAtLeast(1L)).coerceIn(0f, 1f)
}

enum class ParticleKind {
    SPARK,
    SMOKE,
    DEBRIS,
    SHIELD_PULSE,
    GOLD_STAR
}

/**
 * Lightweight limited-lifetime particle simulated in ArenaOriginAnchor coordinates.
 * Automatically capped & pruned by BattleEngine; respects lowEffectsMode for weak devices.
 */
data class BattleParticle(
    val id: Long,
    val kind: ParticleKind,
    val localPos: Vec3,
    val velocity: Vec3,
    val color: Color,
    val ageMs: Long = 0L,
    val durationMs: Long = 450L,
    val sizeMeters: Float = 0.055f
) {
    val progress: Float get() = (ageMs.toFloat() / durationMs.coerceAtLeast(1L)).coerceIn(0f, 1f)
}

