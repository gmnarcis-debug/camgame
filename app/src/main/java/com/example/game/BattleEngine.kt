package com.example.game

import androidx.compose.ui.graphics.Color
import com.example.game.ar.SpatialLaserBeam
import com.example.game.ar.SpatialRay
import com.example.game.ar.Vec3
import com.example.model.DifficultyLevel
import com.example.model.GameMode
import com.example.model.ThrowableType
import com.example.model.WeaponComputedStats
import com.example.model.WeaponId
import com.example.util.PersianUtils.fa
import com.example.ui.theme.NeonAmber
import com.example.ui.theme.NeonCyan
import com.example.ui.theme.TacticalRed
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlin.math.abs
import kotlin.math.asin
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

enum class EntityKind {
    SCOUT_DRONE,
    HEAVY_DRONE,
    BOSS_OVERLORD,
    PRACTICE_TARGET,
    BOMB_UNIT
}

data class BattleEntity(
    val id: Long,
    val kind: EntityKind,
    val yawDeg: Float,
    val pitchDeg: Float,
    val hp: Int,
    val maxHp: Int,
    val shield: Int = 0,
    val maxShield: Int = 0,
    val hitRadiusDeg: Float = 13f,
    val driftSpeedYaw: Float = 0f,
    val bobPhase: Float = 0f,
    val attackCooldownMs: Long = 2200L,
    val stunRemainingMs: Long = 0L,
    val hitFlashMs: Long = 0L,
    // 3D coordinates in meters relative to ArenaOriginAnchor (ready for ARCore & future multiplayer sync)
    val distanceMeters: Float = 2.6f,
    val localPos: Vec3 = Vec3.fromSpherical(yawDeg, pitchDeg, 2.6f),
    val hitRadiusMeters: Float = 0.42f,
    val bossPhase: Int = 1,
    val damageTiltDeg: Float = 0f,
    val movementSeed: Float = 0f,
    val shieldFlashMs: Long = 0L,
    val attackFlashMs: Long = 0L,
    val entryProgress: Float = 1f
)

data class HitPopup(
    val id: Long,
    val text: String,
    val isHeadshot: Boolean,
    val ageMs: Long = 0L
)

data class BattleSummary(
    val mode: GameMode,
    val victory: Boolean,
    val score: Int,
    val eliminations: Int,
    val headshots: Int,
    val accuracyPercent: Int,
    val waveReached: Int,
    val xpEarned: Int,
    val coinsEarned: Int,
    val weaponCode: String,
    val evenFooting: Boolean,
    val difficulty: DifficultyLevel = DifficultyLevel.NORMAL
)

data class BattleUiState(
    val mode: GameMode = GameMode.DRONE_WAVES,
    val difficulty: DifficultyLevel = DifficultyLevel.NORMAL,
    val lowEffectsMode: Boolean = false,
    val isRunning: Boolean = false,
    val isPaused: Boolean = false,
    val evenFooting: Boolean = false,
    val yawDeg: Float = 0f,
    val pitchDeg: Float = 0f,
    val playerHp: Int = 100,
    val playerMaxHp: Int = 100,
    val playerShield: Int = 50,
    val playerMaxShield: Int = 50,
    val score: Int = 0,
    val combo: Int = 0,
    val eliminations: Int = 0,
    val headshots: Int = 0,
    val shotsFired: Int = 0,
    val shotsHit: Int = 0,
    val wave: Int = 1,
    val waveBannerText: String? = null,
    val waveBannerMs: Long = 0L,
    val timeRemainingSec: Int = 60,
    val bombTimerSec: Int = 55,
    val bombDefuseProgress: Float = 0f,
    val isDefusingBomb: Boolean = false,
    val isBombTargeted: Boolean = false,
    val primaryStats: WeaponComputedStats = WeaponComputedStats.compute(WeaponId.AR47_WAVE, com.example.model.WeaponLoadout(), false),
    val secondaryStats: WeaponComputedStats = WeaponComputedStats.compute(WeaponId.PX1_PISTOL, com.example.model.WeaponLoadout(), false),
    val usingPrimary: Boolean = true,
    val primaryAmmo: Int = 28,
    val secondaryAmmo: Int = 15,
    val isReloading: Boolean = false,
    val reloadProgress: Float = 0f,
    val isScoped: Boolean = false,
    val cooldownFragMs: Long = 0L,
    val cooldownFlashMs: Long = 0L,
    val cooldownEmpMs: Long = 0L,
    val entities: List<BattleEntity> = emptyList(),
    val lockedEntityId: Long? = null,
    val lockedIsHeadshot: Boolean = false,
    val tracerAlpha: Float = 0f,
    val tracerColor: Color = NeonCyan,
    val muzzleFlashAlpha: Float = 0f,
    val hitMarkerAlpha: Float = 0f,
    val hitMarkerHeadshot: Boolean = false,
    val damageFlashAlpha: Float = 0f,
    val empFlashAlpha: Float = 0f,
    val flashbangAlpha: Float = 0f,
    val recoilOffset: Float = 0f,
    val lastSpatialBeam: SpatialLaserBeam? = null,
    val thrownGrenades: List<ThrownGrenade> = emptyList(),
    val explosions: List<ActiveExplosion> = emptyList(),
    val dyingEntities: List<DyingEntity> = emptyList(),
    val laserImpacts: List<LaserImpactFx> = emptyList(),
    val flashBeamActive: Boolean = false,
    val flashLightIntensity: Float = 0f,
    val flashbangLightIntensity: Float = 0f,
    val explosionLightPos: Vec3? = null,
    val explosionLightIntensity: Float = 0f,
    val explosionLightColor: Color = NeonAmber,
    val particles: List<BattleParticle> = emptyList(),
    val bossIntroBannerMs: Long = 0L,
    val comboSurgeAlpha: Float = 0f,
    val headshotFlashAlpha: Float = 0f,
    val dangerProximityLevel: Float = 0f,
    val popups: List<HitPopup> = emptyList(),
    val summary: BattleSummary? = null
) {
    val activeStats: WeaponComputedStats get() = if (usingPrimary) primaryStats else secondaryStats
    val activeAmmo: Int get() = if (usingPrimary) primaryAmmo else secondaryAmmo
    val accuracyPercent: Int
        get() = if (shotsFired <= 0) 0 else ((shotsHit.toFloat() / shotsFired.toFloat()) * 100f).toInt().coerceIn(0, 100)
}

/**
 * Self-contained real-time AR Laser Tag combat engine driven by a Compose frame loop.
 */
class BattleEngine(
    private val soundAndHaptics: SoundAndHaptics
) {
    private val _state = MutableStateFlow(BattleUiState())
    val state: StateFlow<BattleUiState> = _state.asStateFlow()

    private var nextId = 1L
    private var lastShotMs = 0L
    private var elapsedMs = 0L
    private var lastTimerTickMs = 0L
    private var reloadElapsedMs = 0L
    private var spawnCooldownMs = 0L
    private var bombTickAccumMs = 0L
    private var summaryReported = false
    private var activeDifficulty: DifficultyLevel = DifficultyLevel.NORMAL
    private var activeLowEffects: Boolean = false

    fun startMatch(
        mode: GameMode,
        primaryStats: WeaponComputedStats,
        secondaryStats: WeaponComputedStats,
        evenFooting: Boolean,
        difficulty: DifficultyLevel = DifficultyLevel.NORMAL,
        lowEffectsMode: Boolean = false
    ) {
        nextId = 1L
        lastShotMs = 0L
        elapsedMs = 0L
        lastTimerTickMs = 0L
        reloadElapsedMs = 0L
        spawnCooldownMs = 1200L
        bombTickAccumMs = 0L
        summaryReported = false
        touchYawOffset = 0f
        touchPitchOffset = 0f
        activeDifficulty = difficulty
        activeLowEffects = lowEffectsMode

        val initialEntities = when (mode) {
            GameMode.DRONE_WAVES -> spawnWaveEntities(1, difficulty)
            GameMode.BOMB_DEFUSAL -> buildBombScenario(difficulty)
            GameMode.PRACTICE_RANGE -> spawnPracticeTargets(4)
        }

        _state.value = BattleUiState(
            mode = mode,
            difficulty = difficulty,
            lowEffectsMode = lowEffectsMode,
            isRunning = true,
            isPaused = false,
            evenFooting = evenFooting,
            primaryStats = primaryStats,
            secondaryStats = secondaryStats,
            usingPrimary = true,
            primaryAmmo = primaryStats.magSize,
            secondaryAmmo = secondaryStats.magSize,
            wave = 1,
            waveBannerText = when (mode) {
                GameMode.DRONE_WAVES -> "موج ۱ آغاز شد • ${difficulty.titleFa}"
                GameMode.BOMB_DEFUSAL -> "بمب سایبری را پیدا و خنثی کنید • ${difficulty.titleFa}"
                GameMode.PRACTICE_RANGE -> "تمرین ${difficulty.practiceTimeSec.fa()} ثانیه‌ای (${difficulty.titleFa})"
            },
            waveBannerMs = 2400L,
            timeRemainingSec = difficulty.practiceTimeSec,
            bombTimerSec = difficulty.bombTimerSec,
            entities = initialEntities,
            tracerColor = primaryStats.beamColor
        )
    }

    // Touch drag is kept as an offset so the next sensor sample does not undo it.
    private var touchYawOffset = 0f
    private var touchPitchOffset = 0f

    fun resetTouchAim() {
        touchYawOffset = 0f
        touchPitchOffset = 0f
    }

    fun updateOrientation(yawDeg: Float, pitchDeg: Float) {
        _state.update { s ->
            if (!s.isRunning || s.isPaused) s
            else s.copy(
                yawDeg = SensorTracker.normalizeAngle(yawDeg + touchYawOffset),
                pitchDeg = (pitchDeg + touchPitchOffset).coerceIn(-55f, 55f)
            )
        }
    }

    fun applyTouchPan(deltaYawDeg: Float, deltaPitchDeg: Float) {
        val current = _state.value
        if (!current.isRunning || current.isPaused) return
        touchYawOffset += deltaYawDeg
        touchPitchOffset = (touchPitchOffset + deltaPitchDeg).coerceIn(-104f, 104f)
        _state.update { s ->
            if (!s.isRunning || s.isPaused) s
            else s.copy(
                yawDeg = SensorTracker.normalizeAngle(s.yawDeg + deltaYawDeg),
                pitchDeg = (s.pitchDeg + deltaPitchDeg).coerceIn(-52f, 52f)
            )
        }
    }

    fun togglePause(paused: Boolean) {
        _state.update { it.copy(isPaused = paused, isDefusingBomb = it.isDefusingBomb && !paused) }
    }

    fun toggleScope() {
        _state.update { it.copy(isScoped = !it.isScoped) }
    }

    fun toggleFlashLight() {
        val next = !_state.value.flashBeamActive
        soundAndHaptics.playFlashToggle(next)
        _state.update { it.copy(flashBeamActive = next) }
    }

    fun switchWeapon() {
        val current = _state.value
        if (!current.isRunning || current.isPaused) return
        soundAndHaptics.playReload()
        _state.update {
            it.copy(
                usingPrimary = !it.usingPrimary,
                isReloading = false,
                reloadProgress = 0f,
                isScoped = false,
                tracerColor = if (!it.usingPrimary) it.primaryStats.beamColor else it.secondaryStats.beamColor
            )
        }
        reloadElapsedMs = 0L
    }

    fun startReload() {
        val s = _state.value
        if (!s.isRunning || s.isPaused || s.isReloading) return
        if (s.activeAmmo >= s.activeStats.magSize) return
        soundAndHaptics.playReload()
        reloadElapsedMs = 0L
        _state.update { it.copy(isReloading = true, reloadProgress = 0f, isScoped = false) }
    }

    fun setDefusingBomb(active: Boolean) {
        _state.update { it.copy(isDefusingBomb = active && it.isBombTargeted) }
    }

    /**
     * Updates crosshair target lock & bomb targeting directly from ARCore 3D camera raycast.
     */
    fun updateSpatialAimLock(ray: SpatialRay, arenaOrigin: Vec3, bombWorldPos: Vec3?) {
        _state.update { s ->
            if (!s.isRunning || s.isPaused) return@update s
            val dir = ray.direction.normalized()
            val camYaw = SensorTracker.normalizeAngle(Math.toDegrees(atan2(dir.x.toDouble(), -dir.z.toDouble())).toFloat())
            val camPitch = Math.toDegrees(asin(dir.y.coerceIn(-1f, 1f).toDouble())).toFloat().coerceIn(-55f, 55f)
            var bestId: Long? = null
            var bestDist = Float.MAX_VALUE
            var bestHead = false
            for (e in s.entities) {
                if (e.kind == EntityKind.BOMB_UNIT) continue
                val center = arenaOrigin + e.localPos
                val t = ray.intersectSphere(center, e.hitRadiusMeters * (if (s.isScoped) 1.25f else 1.0f))
                if (t != null && t < bestDist) {
                    bestDist = t
                    bestId = e.id
                    val headCenter = center + Vec3(0f, e.hitRadiusMeters * 0.12f, 0f)
                    bestHead = ray.intersectSphere(headCenter, e.hitRadiusMeters * 0.46f) != null
                }
            }
            val bombTargeted = if (bombWorldPos != null && s.mode == GameMode.BOMB_DEFUSAL) {
                ray.intersectSphere(bombWorldPos, 0.55f) != null
            } else {
                false
            }
            val lockChanged = bestId != s.lockedEntityId ||
                bestHead != s.lockedIsHeadshot ||
                bombTargeted != s.isBombTargeted
            val angleChanged = abs(SensorTracker.normalizeAngle(camYaw - s.yawDeg)) >= 0.35f ||
                abs(camPitch - s.pitchDeg) >= 0.35f
            if (!lockChanged && !angleChanged) return@update s
            s.copy(
                yawDeg = camYaw,
                pitchDeg = camPitch,
                lockedEntityId = bestId,
                lockedIsHeadshot = bestHead,
                isBombTargeted = bombTargeted
            )
        }
    }

    /**
     * True 3D raycast shot used by ARCore + SceneView mode.
     * Reuses exact weapon damage, headshot multiplier, ammo, reload, combo, and score rules.
     */
    fun fireSpatialRay(ray: SpatialRay, arenaOrigin: Vec3, bombWorldPos: Vec3?, muzzleStartWorld: Vec3) {
        val s = _state.value
        if (!s.isRunning || s.isPaused || s.summary != null || s.isReloading) return

        val stats = s.activeStats
        if (s.activeAmmo <= 0) {
            startReload()
            return
        }
        if (elapsedMs - lastShotMs < stats.fireRateMs) return
        lastShotMs = elapsedMs

        soundAndHaptics.playShot(stats.weapon.category)

        val newAmmo = s.activeAmmo - 1
        var hitAny = false
        var hitHead = false
        var newScore = s.score
        var newCombo = s.combo
        var newElims = s.eliminations
        var newHeads = s.headshots
        val newPopups = s.popups.toMutableList()
        val updatedEntities = mutableListOf<BattleEntity>()
        val newDying = s.dyingEntities.toMutableList()
        val newExplosions = s.explosions.toMutableList()
        val newImpacts = s.laserImpacts.toMutableList()
        val newParticles = s.particles.toMutableList()
        var headshotFlash = s.headshotFlashAlpha
        var comboSurge = s.comboSurgeAlpha
        var bossIntroMs = s.bossIntroBannerMs

        val scopeBoost = if (s.isScoped) 1.25f else 1.0f
        var primaryHitId: Long? = null
        var primaryHitDist = Float.MAX_VALUE
        var primaryHitPoint = ray.pointAt(5.5f)
        var primaryIsHead = false

        for (e in s.entities) {
            if (e.kind == EntityKind.BOMB_UNIT) continue
            val center = arenaOrigin + e.localPos
            val t = ray.intersectSphere(center, e.hitRadiusMeters * scopeBoost)
            if (t != null && t < primaryHitDist) {
                primaryHitDist = t
                primaryHitId = e.id
                primaryHitPoint = ray.pointAt(t)
                val headCenter = center + Vec3(0f, e.hitRadiusMeters * 0.12f, 0f)
                primaryIsHead = ray.intersectSphere(headCenter, e.hitRadiusMeters * 0.46f) != null
            }
        }

        // Check bomb hit point purely for laser end visual (bomb is indestructible)
        if (primaryHitId == null && bombWorldPos != null) {
            val tb = ray.intersectSphere(bombWorldPos, 0.4f)
            if (tb != null) {
                primaryHitPoint = ray.pointAt(tb)
            }
        }

        val splashMeters = when {
            stats.weapon.splashRadiusDeg >= 12f -> 1.65f
            stats.weapon.splashRadiusDeg >= 4f -> 0.55f
            else -> 0f
        }

        for (e in s.entities) {
            if (e.kind == EntityKind.BOMB_UNIT) {
                updatedEntities.add(e)
                continue
            }
            val center = arenaOrigin + e.localPos
            val directHit = e.id == primaryHitId
            val splashHit = !directHit && primaryHitId != null && splashMeters > 0f &&
                center.distanceTo(primaryHitPoint) <= splashMeters
            if (directHit || splashHit) {
                hitAny = true
                val isHead = directHit && primaryIsHead
                if (isHead) hitHead = true
                val mult = when {
                    isHead -> 1.8f
                    directHit -> 1.0f
                    else -> 0.6f
                }
                val dmg = (stats.damage * mult).toInt().coerceAtLeast(1)
                var remainingShield = e.shield
                var remainingHp = e.hp
                var shieldAbsorbed = false
                if (remainingShield > 0) {
                    val absorbed = minOf(remainingShield, dmg)
                    shieldAbsorbed = absorbed > 0
                    remainingShield -= absorbed
                    remainingHp -= (dmg - absorbed)
                } else {
                    remainingHp -= dmg
                }
                newPopups.add(HitPopup(nextId++, if (isHead) "هدشات! -$dmg" else "-$dmg", isHead))
                if (isHead) headshotFlash = 1.0f
                if (remainingHp <= 0) {
                    newElims += 1
                    if (isHead) newHeads += 1
                    newCombo += 1
                    if (newCombo >= 3) comboSurge = (0.45f + (newCombo - 3) * 0.14f).coerceAtMost(1.0f)
                    val basePts = when (e.kind) {
                        EntityKind.SCOUT_DRONE -> 100
                        EntityKind.HEAVY_DRONE -> 180
                        EntityKind.BOSS_OVERLORD -> 650
                        EntityKind.PRACTICE_TARGET -> if (isHead) 150 else 85
                        EntityKind.BOMB_UNIT -> 0
                    }
                    newScore += basePts + (newCombo.coerceAtMost(8) * 15)
                    newDying.add(createDyingEntity(e, ray.direction.normalized()))
                    newExplosions.add(createEntityBurst(e, isInitialKill = true))
                    if (e.kind == EntityKind.BOSS_OVERLORD) {
                        addBossCascadeExplosions(e.localPos, newExplosions)
                    }
                    addKillParticles(e, isHead, newParticles)
                    soundAndHaptics.playExplosion()
                } else {
                    val tilt = if (isHead) 22f else 14f
                    if (shieldAbsorbed) {
                        addShieldPulseParticles(e.localPos, newParticles)
                    } else if (isHead) {
                        addHeadshotStarParticles(e.localPos, newParticles)
                    }
                    updatedEntities.add(
                        e.copy(
                            hp = remainingHp,
                            shield = remainingShield,
                            hitFlashMs = 175L,
                            shieldFlashMs = if (shieldAbsorbed) 260L else e.shieldFlashMs,
                            damageTiltDeg = tilt
                        )
                    )
                }
            } else {
                updatedEntities.add(e)
            }
        }

        if (hitAny || (primaryHitId == null && bombWorldPos != null)) {
            val localHit = primaryHitPoint - arenaOrigin
            newImpacts.add(
                LaserImpactFx(
                    id = nextId++,
                    localPos = localHit,
                    color = if (hitHead) TacticalRed else stats.beamColor,
                    isHeadshot = hitHead
                )
            )
            addImpactSparks(localHit, if (hitHead) NeonAmber else stats.beamColor, newParticles)
        }

        if (hitAny) soundAndHaptics.playHit(hitHead) else newCombo = 0
        val shouldAutoReload = newAmmo == 0

        _state.update {
            it.copy(
                primaryAmmo = if (it.usingPrimary) newAmmo else it.primaryAmmo,
                secondaryAmmo = if (!it.usingPrimary) newAmmo else it.secondaryAmmo,
                isReloading = shouldAutoReload,
                reloadProgress = 0f,
                shotsFired = it.shotsFired + 1,
                shotsHit = if (hitAny) it.shotsHit + 1 else it.shotsHit,
                score = newScore,
                combo = newCombo,
                eliminations = newElims,
                headshots = newHeads,
                entities = updatedEntities,
                dyingEntities = newDying.takeLast(8),
                explosions = newExplosions.takeLast(if (activeLowEffects) 6 else 10),
                laserImpacts = newImpacts.takeLast(6),
                particles = capParticles(newParticles),
                headshotFlashAlpha = headshotFlash,
                comboSurgeAlpha = comboSurge,
                bossIntroBannerMs = bossIntroMs,
                tracerAlpha = 1f,
                tracerColor = stats.beamColor,
                muzzleFlashAlpha = 1.0f,
                hitMarkerAlpha = if (hitAny) 1f else it.hitMarkerAlpha,
                hitMarkerHeadshot = hitHead,
                recoilOffset = 1f,
                lastSpatialBeam = SpatialLaserBeam(muzzleStartWorld, primaryHitPoint),
                popups = newPopups.takeLast(5)
            )
        }
        if (shouldAutoReload) {
            reloadElapsedMs = 0L
            soundAndHaptics.playReload()
        }
    }

    fun fire() {
        val s = _state.value
        if (!s.isRunning || s.isPaused || s.summary != null) return
        if (s.isReloading) return

        val stats = s.activeStats
        if (s.activeAmmo <= 0) {
            startReload()
            return
        }
        if (elapsedMs - lastShotMs < stats.fireRateMs) return
        lastShotMs = elapsedMs

        soundAndHaptics.playShot(stats.weapon.category)

        val newAmmo = s.activeAmmo - 1
        var hitAny = false
        var hitHead = false
        var newScore = s.score
        var newCombo = s.combo
        var newElims = s.eliminations
        var newHeads = s.headshots
        val newPopups = s.popups.toMutableList()
        val updatedEntities = mutableListOf<BattleEntity>()
        val newDying = s.dyingEntities.toMutableList()
        val newExplosions = s.explosions.toMutableList()
        val newImpacts = s.laserImpacts.toMutableList()
        val newParticles = s.particles.toMutableList()
        var headshotFlash = s.headshotFlashAlpha
        var comboSurge = s.comboSurgeAlpha
        val splash = stats.weapon.splashRadiusDeg

        val targetId = findBestTargetId(s.entities, s.yawDeg, s.pitchDeg, allowBomb = false)

        for (e in s.entities) {
            if (e.kind == EntityKind.BOMB_UNIT) {
                updatedEntities.add(e)
                continue
            }
            val dist = angleDistance(s.yawDeg, s.pitchDeg, e.yawDeg, e.pitchDeg)
            val directHit = (e.id == targetId && dist <= e.hitRadiusDeg * (if (s.isScoped) 1.25f else 1.0f))
            val splashHit = splash > 0f && dist <= (e.hitRadiusDeg + splash)
            if (directHit || splashHit) {
                hitAny = true
                val isHead = directHit && dist <= e.hitRadiusDeg * 0.44f
                if (isHead) hitHead = true
                val multiplier = when {
                    isHead -> 1.8f
                    directHit -> 1.0f
                    else -> 0.6f
                }
                val dmg = (stats.damage * multiplier).toInt().coerceAtLeast(1)
                var remainingShield = e.shield
                var remainingHp = e.hp
                var shieldAbsorbed = false
                if (remainingShield > 0) {
                    val absorbed = minOf(remainingShield, dmg)
                    shieldAbsorbed = absorbed > 0
                    remainingShield -= absorbed
                    remainingHp -= (dmg - absorbed)
                } else {
                    remainingHp -= dmg
                }
                newPopups.add(
                    HitPopup(
                        id = nextId++,
                        text = if (isHead) "هدشات! -$dmg" else "-$dmg",
                        isHeadshot = isHead
                    )
                )
                if (isHead) headshotFlash = 1.0f
                if (remainingHp <= 0) {
                    newElims += 1
                    if (isHead) newHeads += 1
                    newCombo += 1
                    if (newCombo >= 3) comboSurge = (0.45f + (newCombo - 3) * 0.14f).coerceAtMost(1.0f)
                    val basePts = when (e.kind) {
                        EntityKind.SCOUT_DRONE -> 100
                        EntityKind.HEAVY_DRONE -> 180
                        EntityKind.BOSS_OVERLORD -> 650
                        EntityKind.PRACTICE_TARGET -> if (isHead) 150 else 85
                        EntityKind.BOMB_UNIT -> 0
                    }
                    newScore += basePts + (newCombo.coerceAtMost(8) * 15)
                    newDying.add(createDyingEntity(e, Vec3.fromSpherical(s.yawDeg, s.pitchDeg, 1f)))
                    newExplosions.add(createEntityBurst(e, isInitialKill = true))
                    if (e.kind == EntityKind.BOSS_OVERLORD) {
                        addBossCascadeExplosions(e.localPos, newExplosions)
                    }
                    addKillParticles(e, isHead, newParticles)
                    soundAndHaptics.playExplosion()
                } else {
                    if (shieldAbsorbed) {
                        addShieldPulseParticles(e.localPos, newParticles)
                    } else if (isHead) {
                        addHeadshotStarParticles(e.localPos, newParticles)
                    }
                    updatedEntities.add(
                        e.copy(
                            hp = remainingHp,
                            shield = remainingShield,
                            hitFlashMs = 175L,
                            shieldFlashMs = if (shieldAbsorbed) 260L else e.shieldFlashMs,
                            damageTiltDeg = if (isHead) 22f else 14f
                        )
                    )
                }
                newImpacts.add(
                    LaserImpactFx(
                        id = nextId++,
                        localPos = e.localPos,
                        color = if (isHead) TacticalRed else stats.beamColor,
                        isHeadshot = isHead
                    )
                )
                addImpactSparks(e.localPos, if (isHead) NeonAmber else stats.beamColor, newParticles)
            } else {
                updatedEntities.add(e)
            }
        }

        if (hitAny) {
            soundAndHaptics.playHit(hitHead)
        } else {
            newCombo = 0
        }

        val shouldAutoReload = newAmmo == 0

        _state.update {
            it.copy(
                primaryAmmo = if (it.usingPrimary) newAmmo else it.primaryAmmo,
                secondaryAmmo = if (!it.usingPrimary) newAmmo else it.secondaryAmmo,
                isReloading = shouldAutoReload,
                reloadProgress = 0f,
                shotsFired = it.shotsFired + 1,
                shotsHit = if (hitAny) it.shotsHit + 1 else it.shotsHit,
                score = newScore,
                combo = newCombo,
                eliminations = newElims,
                headshots = newHeads,
                entities = updatedEntities,
                dyingEntities = newDying.takeLast(8),
                explosions = newExplosions.takeLast(if (activeLowEffects) 6 else 10),
                laserImpacts = newImpacts.takeLast(6),
                particles = capParticles(newParticles),
                headshotFlashAlpha = headshotFlash,
                comboSurgeAlpha = comboSurge,
                tracerAlpha = 1f,
                tracerColor = stats.beamColor,
                muzzleFlashAlpha = 1.0f,
                hitMarkerAlpha = if (hitAny) 1f else it.hitMarkerAlpha,
                hitMarkerHeadshot = hitHead,
                recoilOffset = 1f,
                popups = newPopups.takeLast(5)
            )
        }
        if (shouldAutoReload) {
            reloadElapsedMs = 0L
            soundAndHaptics.playReload()
        }
    }

    /**
     * Launches a real 3D physical grenade with parabolic arc, spin, trail, surface bounce,
     * and timed fuse detonation. Compatible with ARCORE_3D, CAMERAX_3DOF, and VIRTUAL_ARENA.
     */
    fun throwGear(
        type: ThrowableType,
        launchRay: SpatialRay? = null,
        arenaOrigin: Vec3 = Vec3.ZERO,
        floorWorldY: Float? = null
    ) {
        val s = _state.value
        if (!s.isRunning || s.isPaused || s.summary != null) return
        val ready = when (type) {
            ThrowableType.FRAG -> s.cooldownFragMs <= 0L
            ThrowableType.FLASH -> s.cooldownFlashMs <= 0L
            ThrowableType.EMP -> s.cooldownEmpMs <= 0L
        }
        if (!ready) return

        val cooldownMs = type.cooldownSec * 1000L
        val dir = launchRay?.direction?.normalized()
            ?: Vec3.fromSpherical(s.yawDeg, s.pitchDeg, 1f).normalized()
        val right = Vec3(-dir.z, 0f, dir.x).let { if (it.lengthSq() > 1e-4f) it.normalized() else Vec3(1f, 0f, 0f) }

        val startLocal = if (launchRay != null) {
            (launchRay.origin - arenaOrigin) + dir * 0.42f + right * 0.14f - Vec3(0f, 0.14f, 0f)
        } else {
            dir * 0.45f + right * 0.14f - Vec3(0f, 0.16f, 0f)
        }

        val throwSpeed = when (type) {
            ThrowableType.FRAG -> 4.9f
            ThrowableType.FLASH -> 5.4f
            ThrowableType.EMP -> 5.1f
        }
        val velocity = dir * throwSpeed + Vec3(0f, 2.35f, 0f)
        val fuseMs = when (type) {
            ThrowableType.FRAG -> 1350L
            ThrowableType.FLASH -> 980L
            ThrowableType.EMP -> 1150L
        }
        val floorLocalY = if (floorWorldY != null) {
            (floorWorldY - arenaOrigin.y).coerceIn(-2.2f, -0.35f)
        } else {
            -1.18f
        }

        val grenade = ThrownGrenade(
            id = nextId++,
            type = type,
            localPos = startLocal,
            velocity = velocity,
            fuseRemainingMs = fuseMs,
            fuseTotalMs = fuseMs,
            floorLocalY = floorLocalY,
            trail = listOf(startLocal)
        )

        soundAndHaptics.playThrow()

        val label = when (type) {
            ThrowableType.FRAG -> "نارنجک پرتاب شد!"
            ThrowableType.FLASH -> "فلش‌بنگ پرتاب شد!"
            ThrowableType.EMP -> "پالس EMP پرتاب شد!"
        }

        _state.update {
            it.copy(
                thrownGrenades = (it.thrownGrenades + grenade).takeLast(5),
                popups = (it.popups + HitPopup(nextId++, label, false)).takeLast(5),
                cooldownFragMs = if (type == ThrowableType.FRAG) cooldownMs else it.cooldownFragMs,
                cooldownFlashMs = if (type == ThrowableType.FLASH) cooldownMs else it.cooldownFlashMs,
                cooldownEmpMs = if (type == ThrowableType.EMP) cooldownMs else it.cooldownEmpMs
            )
        }
    }

    fun step(deltaMsRaw: Long, useSpatialAim: Boolean = false, onFinished: (BattleSummary) -> Unit) {
        val dt = deltaMsRaw.coerceIn(1L, 64L)
        val s = _state.value
        if (!s.isRunning || s.isPaused || s.summary != null) return

        elapsedMs += dt
        val dtSec = dt / 1000f

        var isReloading = s.isReloading
        var reloadProgress = s.reloadProgress
        var primaryAmmo = s.primaryAmmo
        var secondaryAmmo = s.secondaryAmmo
        if (isReloading) {
            reloadElapsedMs += dt
            val totalReload = s.activeStats.reloadMs.coerceAtLeast(500L)
            reloadProgress = (reloadElapsedMs.toFloat() / totalReload.toFloat()).coerceIn(0f, 1f)
            if (reloadElapsedMs >= totalReload) {
                isReloading = false
                reloadProgress = 0f
                if (s.usingPrimary) primaryAmmo = s.primaryStats.magSize
                else secondaryAmmo = s.secondaryStats.magSize
            }
        }

        var hp = s.playerHp
        var shield = s.playerShield
        var score = s.score
        var eliminations = s.eliminations
        var damageFlash = (s.damageFlashAlpha - dtSec * 2.8f).coerceAtLeast(0f)
        var empFlash = (s.empFlashAlpha - dtSec * 1.9f).coerceAtLeast(0f)
        var flashbangAlpha = (s.flashbangAlpha - dtSec * 1.15f).coerceAtLeast(0f)
        var flashbangLight = (s.flashbangLightIntensity - dtSec * 1.35f).coerceAtLeast(0f)
        var expLightPos = s.explosionLightPos
        var expLightIntensity = (s.explosionLightIntensity - dtSec * 1.8f).coerceAtLeast(0f)
        var expLightColor = s.explosionLightColor
        if (expLightIntensity <= 0.01f) expLightPos = null

        var wave = s.wave
        var waveBannerText = s.waveBannerText
        var waveBannerMs = (s.waveBannerMs - dt).coerceAtLeast(0L)
        if (waveBannerMs == 0L) waveBannerText = null
        var bossIntroBannerMs = (s.bossIntroBannerMs - dt).coerceAtLeast(0L)
        val headshotFlash = (s.headshotFlashAlpha - dtSec * 3.1f).coerceAtLeast(0f)
        val comboSurge = (s.comboSurgeAlpha - dtSec * 1.45f).coerceAtLeast(0f)

        val newPopups = s.popups.mapNotNull {
            val age = it.ageMs + dt
            if (age > 950L) null else it.copy(ageMs = age)
        }.toMutableList()
        val activeExplosions = s.explosions.mapNotNull {
            val age = it.ageMs + dt
            if (age >= it.durationMs) null else it.copy(ageMs = age)
        }.toMutableList()
        val activeImpacts = s.laserImpacts.mapNotNull {
            val age = it.ageMs + dt
            if (age >= it.durationMs) null else it.copy(ageMs = age)
        }.toMutableList()
        val activeParticles = s.particles.mapNotNull { pt ->
            val age = pt.ageMs + dt
            if (age >= pt.durationMs) {
                null
            } else {
                val vy = when (pt.kind) {
                    ParticleKind.DEBRIS -> pt.velocity.y - 7.8f * dtSec
                    ParticleKind.SMOKE -> pt.velocity.y + 0.45f * dtSec
                    ParticleKind.SPARK -> pt.velocity.y - 2.6f * dtSec
                    ParticleKind.SHIELD_PULSE -> pt.velocity.y
                    ParticleKind.GOLD_STAR -> pt.velocity.y + 0.6f * dtSec
                }
                val drag = if (pt.kind == ParticleKind.SPARK || pt.kind == ParticleKind.SMOKE) 0.96f else 0.99f
                pt.copy(
                    localPos = pt.localPos + Vec3(pt.velocity.x * dtSec, vy * dtSec, pt.velocity.z * dtSec),
                    velocity = Vec3(pt.velocity.x * drag, vy, pt.velocity.z * drag),
                    ageMs = age
                )
            }
        }.toMutableList()
        val activeDying = mutableListOf<DyingEntity>()
        for (d in s.dyingEntities) {
            val age = d.ageMs + dt
            if (age >= d.durationMs) {
                activeExplosions.add(
                    ActiveExplosion(
                        id = nextId++,
                        type = null,
                        localPos = d.localPos,
                        durationMs = if (d.kind == EntityKind.BOSS_OVERLORD) 950L else 620L,
                        maxRadiusMeters = if (d.kind == EntityKind.BOSS_OVERLORD) 2.0f else 0.95f,
                        seed = (d.id % 17L) * 0.41f
                    )
                )
            } else {
                val vy = d.velocity.y - 8.6f * dtSec
                val nextPos = d.localPos + Vec3(d.velocity.x * dtSec, vy * dtSec, d.velocity.z * dtSec)
                activeDying.add(
                    d.copy(
                        localPos = nextPos,
                        velocity = Vec3(d.velocity.x * 0.985f, vy, d.velocity.z * 0.985f),
                        spinDeg = d.spinDeg + 420f * dtSec,
                        ageMs = age
                    )
                )
            }
        }

        // Entity AI, varied organic movement, boss 3-phase transitions, & attack loop
        val updatedEntities = s.entities.map { e ->
            val stunned = e.stunRemainingMs > 0L
            var bossPhase = e.bossPhase
            var curShield = e.shield
            if (e.kind == EntityKind.BOSS_OVERLORD) {
                val hpRatio = e.hp.toFloat() / e.maxHp.coerceAtLeast(1)
                val targetPhase = when {
                    hpRatio <= 0.35f -> 3
                    hpRatio <= 0.65f -> 2
                    else -> 1
                }
                if (targetPhase > bossPhase) {
                    bossPhase = targetPhase
                    soundAndHaptics.playBossPhaseAlert()
                    if (bossPhase == 2) {
                        curShield = (curShield + activeDifficulty.bossPhaseShieldBonus).coerceAtMost(e.maxShield)
                        waveBannerText = "باس وارد فاز ۲ شد — سپر فعال و شلیک سریع!"
                        waveBannerMs = 2400L
                    } else if (bossPhase == 3) {
                        waveBannerText = "هشدار بحرانی! فاز نهایی باس!"
                        waveBannerMs = 2600L
                    }
                    activeExplosions.add(
                        ActiveExplosion(
                            id = nextId++,
                            type = ThrowableType.EMP,
                            localPos = e.localPos,
                            durationMs = 780L,
                            maxRadiusMeters = 1.65f,
                            seed = bossPhase * 1.1f
                        )
                    )
                }
            }

            val phaseSpeedMult = when {
                e.kind == EntityKind.BOSS_OVERLORD && bossPhase == 3 -> 2.0f
                e.kind == EntityKind.BOSS_OVERLORD && bossPhase == 2 -> 1.45f
                else -> 1.0f
            }
            val nextPhase = e.bobPhase + dtSec * when (e.kind) {
                EntityKind.SCOUT_DRONE -> 2.8f
                EntityKind.HEAVY_DRONE -> 1.65f
                EntityKind.BOSS_OVERLORD -> 2.1f * phaseSpeedMult
                EntityKind.PRACTICE_TARGET -> 1.9f
                EntityKind.BOMB_UNIT -> 1.0f
            }
            val weaveMod = if (e.kind == EntityKind.SCOUT_DRONE || (e.kind == EntityKind.BOSS_OVERLORD && bossPhase >= 2)) {
                1f + 0.35f * sin(nextPhase * 0.7f)
            } else 1f
            val nextYaw = if (!stunned && e.kind != EntityKind.BOMB_UNIT) {
                SensorTracker.normalizeAngle(e.yawDeg + e.driftSpeedYaw * phaseSpeedMult * weaveMod * dtSec)
            } else e.yawDeg
            val nextPitch = when (e.kind) {
                EntityKind.BOMB_UNIT -> e.pitchDeg
                EntityKind.PRACTICE_TARGET -> (e.pitchDeg + sin(nextPhase) * 3.8f * dtSec).coerceIn(-20f, 24f)
                EntityKind.SCOUT_DRONE -> (e.pitchDeg + sin(nextPhase) * 6.5f * dtSec).coerceIn(-24f, 26f)
                EntityKind.HEAVY_DRONE -> (e.pitchDeg + sin(nextPhase) * 3.2f * dtSec).coerceIn(-20f, 22f)
                EntityKind.BOSS_OVERLORD -> (e.pitchDeg + sin(nextPhase * 0.9f) * (4.5f * phaseSpeedMult) * dtSec).coerceIn(-16f, 22f)
            }
            val nextDist = when (e.kind) {
                EntityKind.SCOUT_DRONE -> (e.distanceMeters + cos(nextPhase * 0.45f) * 0.14f * dtSec).coerceIn(2.0f, 4.1f)
                EntityKind.BOSS_OVERLORD -> (e.distanceMeters + sin(nextPhase * 0.55f) * 0.22f * dtSec).coerceIn(2.6f, 4.3f)
                else -> e.distanceMeters
            }

            var nextCooldown = e.attackCooldownMs
            var attackFlashMs = (e.attackFlashMs - dt).coerceAtLeast(0L)
            var shieldFlashMs = (e.shieldFlashMs - dt).coerceAtLeast(0L)
            val nextEntry = (e.entryProgress + dtSec * 0.95f).coerceAtMost(1f)
            if (!stunned && e.kind in setOf(EntityKind.SCOUT_DRONE, EntityKind.HEAVY_DRONE, EntityKind.BOSS_OVERLORD)) {
                nextCooldown -= dt
                if (nextCooldown in 1L..460L && attackFlashMs == 0L) {
                    attackFlashMs = 420L
                }
                if (nextCooldown <= 0L) {
                    val baseDmg = when (e.kind) {
                        EntityKind.SCOUT_DRONE -> 5
                        EntityKind.HEAVY_DRONE -> 9
                        EntityKind.BOSS_OVERLORD -> if (bossPhase == 3) 18 else 14
                        else -> 0
                    }
                    val dmg = (baseDmg * activeDifficulty.enemyDamageMult).toInt().coerceAtLeast(if (baseDmg > 0) 1 else 0)
                    if (shield > 0) {
                        val absorb = minOf(shield, dmg)
                        shield -= absorb
                        hp = (hp - (dmg - absorb)).coerceAtLeast(0)
                    } else {
                        hp = (hp - dmg).coerceAtLeast(0)
                    }
                    damageFlash = 0.72f
                    attackFlashMs = 300L
                    soundAndHaptics.playDamage()
                    val baseCooldown = when (e.kind) {
                        EntityKind.SCOUT_DRONE -> 3200L
                        EntityKind.HEAVY_DRONE -> 2800L
                        EntityKind.BOSS_OVERLORD -> when (bossPhase) {
                            3 -> 1400L
                            2 -> 1850L
                            else -> 2350L
                        }
                        else -> 3000L
                    }
                    nextCooldown = (baseCooldown * activeDifficulty.attackCooldownMult).toLong().coerceAtLeast(850L)
                }
            }
            val nextLocal = Vec3.fromSpherical(nextYaw, nextPitch, nextDist)
            e.copy(
                yawDeg = nextYaw,
                pitchDeg = nextPitch,
                shield = curShield,
                bobPhase = nextPhase,
                attackCooldownMs = nextCooldown,
                stunRemainingMs = (e.stunRemainingMs - dt).coerceAtLeast(0L),
                hitFlashMs = (e.hitFlashMs - dt).coerceAtLeast(0L),
                shieldFlashMs = shieldFlashMs,
                attackFlashMs = attackFlashMs,
                entryProgress = nextEntry,
                distanceMeters = nextDist,
                localPos = nextLocal,
                bossPhase = bossPhase,
                damageTiltDeg = (e.damageTiltDeg - dtSec * 48f).coerceAtLeast(0f)
            )
        }.toMutableList()

        // Real 3D grenade arc, spin, trail, bounce, collision, and fuse detonation simulation
        val survivingGrenades = mutableListOf<ThrownGrenade>()
        for (g in s.thrownGrenades) {
            var pos = g.localPos
            var vel = Vec3(g.velocity.x, g.velocity.y - 9.8f * dtSec, g.velocity.z)
            var bounces = g.bounces
            var fuseRem = g.fuseRemainingMs - dt

            pos = pos + vel * dtSec

            // Surface/floor collision with realistic bounce & damping
            if (pos.y <= g.floorLocalY + 0.08f && vel.y < 0f) {
                pos = Vec3(pos.x, g.floorLocalY + 0.08f, pos.z)
                vel = Vec3(vel.x * 0.68f, -vel.y * 0.44f, vel.z * 0.68f)
                if (bounces < 3 && kotlin.math.abs(vel.y) > 0.45f) {
                    soundAndHaptics.playGrenadeBounce()
                }
                bounces += 1
            }

            // Proximity collision with flying drones/targets for tactile impact
            val hitEnemy = updatedEntities.firstOrNull { e ->
                e.kind != EntityKind.BOMB_UNIT && pos.distanceTo(e.localPos) <= (e.hitRadiusMeters + 0.16f)
            }
            if (hitEnemy != null) {
                vel = Vec3(-vel.x * 0.25f, kotlin.math.max(vel.y * 0.2f, -0.8f), -vel.z * 0.25f)
                fuseRem = minOf(fuseRem, 90L)
            }

            val nextTrail = (g.trail + pos).takeLast(12)
            val rotSpeed = if (bounces == 0) 540f else 220f
            val updatedG = g.copy(
                localPos = pos,
                velocity = vel,
                rotX = g.rotX + rotSpeed * dtSec,
                rotY = g.rotY + (rotSpeed * 0.72f) * dtSec,
                rotZ = g.rotZ + (rotSpeed * 0.45f) * dtSec,
                fuseRemainingMs = fuseRem,
                bounces = bounces,
                trail = nextTrail
            )

            if (fuseRem <= 0L) {
                val blast = detonateGrenade(updatedG, updatedEntities, activeDying, newPopups)
                score += blast.scoreGain
                eliminations += blast.elimsGain
                activeExplosions.add(blast.explosion)
                val burstCount = if (activeLowEffects) 3 else 8
                repeat(burstCount) { idx ->
                    activeParticles.add(
                        BattleParticle(
                            id = nextId++,
                            kind = when {
                                updatedG.type == ThrowableType.EMP -> ParticleKind.SHIELD_PULSE
                                idx % 3 == 0 -> ParticleKind.SMOKE
                                idx % 3 == 1 -> ParticleKind.DEBRIS
                                else -> ParticleKind.SPARK
                            },
                            localPos = pos,
                            velocity = Vec3(
                                Random.nextFloat() * 5.0f - 2.5f,
                                Random.nextFloat() * 3.4f + 0.4f,
                                Random.nextFloat() * 5.0f - 2.5f
                            ),
                            color = when (updatedG.type) {
                                ThrowableType.FRAG -> if (idx % 2 == 0) NeonAmber else Color(0xFFFF7A18)
                                ThrowableType.FLASH -> Color.White
                                ThrowableType.EMP -> NeonCyan
                            },
                            durationMs = Random.nextLong(380L, 780L),
                            sizeMeters = if (idx % 3 == 0) 0.16f else 0.06f
                        )
                    )
                }
                expLightPos = pos
                expLightIntensity = 1.0f
                expLightColor = when (updatedG.type) {
                    ThrowableType.FRAG -> NeonAmber
                    ThrowableType.FLASH -> Color.White
                    ThrowableType.EMP -> NeonCyan
                }
                when (updatedG.type) {
                    ThrowableType.FRAG -> {
                        soundAndHaptics.playExplosion()
                        damageFlash = maxOf(damageFlash, 0.35f)
                    }
                    ThrowableType.FLASH -> {
                        soundAndHaptics.playFlashBurst()
                        flashbangAlpha = 0.92f
                        flashbangLight = 1.0f
                    }
                    ThrowableType.EMP -> {
                        soundAndHaptics.playEmp()
                        empFlash = 0.92f
                    }
                }
            } else {
                survivingGrenades.add(updatedG)
            }
        }

        // Smooth tactical flashlight intensity ramp (bright visible cone + LightNode illumination)
        val targetFlashLight = if (s.flashBeamActive) 1.0f else 0.0f
        val nextFlashLight = s.flashLightIntensity + (targetFlashLight - s.flashLightIntensity) * (dtSec * 12f).coerceIn(0f, 1f)

        // Lock-on check (in ARCORE_3D mode, preserve real 3D raycast results from updateSpatialAimLock)
        val bestTargetId: Long?
        val lockedHead: Boolean
        val isBombTargeted: Boolean
        if (useSpatialAim) {
            bestTargetId = s.lockedEntityId?.takeIf { id -> updatedEntities.any { it.id == id } }
            lockedHead = bestTargetId != null && s.lockedIsHeadshot
            isBombTargeted = updatedEntities.any { it.kind == EntityKind.BOMB_UNIT } && s.isBombTargeted
        } else {
            bestTargetId = findBestTargetId(updatedEntities, s.yawDeg, s.pitchDeg, allowBomb = false)
            val bestTarget = updatedEntities.firstOrNull { it.id == bestTargetId }
            lockedHead = bestTarget != null &&
                angleDistance(s.yawDeg, s.pitchDeg, bestTarget.yawDeg, bestTarget.pitchDeg) <= bestTarget.hitRadiusDeg * 0.44f
            val bombEntity = updatedEntities.firstOrNull { it.kind == EntityKind.BOMB_UNIT }
            isBombTargeted = bombEntity != null &&
                angleDistance(s.yawDeg, s.pitchDeg, bombEntity.yawDeg, bombEntity.pitchDeg) <= 22f
        }

        var bombDefuseProgress = s.bombDefuseProgress
        var isDefusing = s.isDefusingBomb && isBombTargeted
        var finishedSummary: BattleSummary? = null

        if (isDefusing) {
            bombDefuseProgress = (bombDefuseProgress + dtSec / 3.4f).coerceIn(0f, 1f)
            if (bombDefuseProgress >= 1f) {
                soundAndHaptics.playVictory()
                finishedSummary = buildSummary(s.copy(score = score + 500, eliminations = eliminations), victory = true)
            }
        } else {
            bombDefuseProgress = (bombDefuseProgress - dtSec * 0.4f).coerceAtLeast(0f)
        }

        // Countdown timers
        var timeRem = s.timeRemainingSec
        var bombTimer = s.bombTimerSec
        if (elapsedMs - lastTimerTickMs >= 1000L) {
            lastTimerTickMs = elapsedMs
            when (s.mode) {
                GameMode.PRACTICE_RANGE -> {
                    timeRem = (timeRem - 1).coerceAtLeast(0)
                    if (timeRem == 0 && finishedSummary == null) {
                        soundAndHaptics.playVictory()
                        finishedSummary = buildSummary(s.copy(score = score, eliminations = eliminations), victory = true)
                    }
                }
                GameMode.BOMB_DEFUSAL -> {
                    bombTimer = (bombTimer - 1).coerceAtLeast(0)
                    if (bombTimer == 0 && finishedSummary == null) {
                        soundAndHaptics.playExplosion()
                        finishedSummary = buildSummary(s.copy(score = score, eliminations = eliminations), victory = false)
                    }
                }
                GameMode.DRONE_WAVES -> Unit
            }
        }

        if (s.mode == GameMode.BOMB_DEFUSAL && bombTimer in 1..20) {
            bombTickAccumMs += dt
            val tickInterval = if (bombTimer <= 7) 420L else 850L
            if (bombTickAccumMs >= tickInterval) {
                bombTickAccumMs = 0L
                soundAndHaptics.playBombTick()
            }
        }

        // Wave progression & respawning
        when (s.mode) {
            GameMode.DRONE_WAVES -> {
                if (updatedEntities.isEmpty()) {
                    wave += 1
                    shield = (shield + 20).coerceAtMost(s.playerMaxShield)
                    val nextWave = spawnWaveEntities(wave, activeDifficulty)
                    updatedEntities.addAll(nextWave)
                    val spawnedBoss = nextWave.firstOrNull { it.kind == EntityKind.BOSS_OVERLORD }
                    if (spawnedBoss != null) {
                        bossIntroBannerMs = 2800L
                        soundAndHaptics.playBossPhaseAlert()
                        activeExplosions.add(
                            ActiveExplosion(
                                id = nextId++,
                                type = ThrowableType.EMP,
                                localPos = spawnedBoss.localPos,
                                durationMs = 950L,
                                maxRadiusMeters = 2.1f,
                                seed = wave * 0.77f
                            )
                        )
                    }
                    waveBannerText = if (spawnedBoss != null) "هشدار! باس سایبری موج ${wave.fa()}" else "موج ${wave.fa()} آغاز شد"
                    waveBannerMs = 2600L
                }
            }
            GameMode.PRACTICE_RANGE -> {
                spawnCooldownMs -= dt
                if (updatedEntities.size < 4 && spawnCooldownMs <= 0L) {
                    updatedEntities.addAll(spawnPracticeTargets(4 - updatedEntities.size))
                    spawnCooldownMs = 600L
                }
            }
            GameMode.BOMB_DEFUSAL -> Unit
        }

        if (hp <= 0 && finishedSummary == null) {
            soundAndHaptics.playExplosion()
            finishedSummary = buildSummary(s.copy(score = score, eliminations = eliminations), victory = false)
        }

        val closestEnemyDist = updatedEntities
            .filter { it.kind != EntityKind.BOMB_UNIT && it.kind != EntityKind.PRACTICE_TARGET }
            .minOfOrNull { it.distanceMeters } ?: 10f
        val enemyDanger = ((2.65f - closestEnemyDist) / 1.1f).coerceIn(0f, 1f)
        val bombDanger = if (s.mode == GameMode.BOMB_DEFUSAL && bombTimer in 1..12) {
            ((13 - bombTimer) / 12f).coerceIn(0.2f, 1f)
        } else 0f
        val dangerProximity = maxOf(enemyDanger, bombDanger)

        _state.update {
            it.copy(
                playerHp = hp,
                playerShield = shield,
                score = score,
                eliminations = eliminations,
                primaryAmmo = primaryAmmo,
                secondaryAmmo = secondaryAmmo,
                isReloading = isReloading,
                reloadProgress = reloadProgress,
                wave = wave,
                waveBannerText = waveBannerText,
                waveBannerMs = waveBannerMs,
                bossIntroBannerMs = bossIntroBannerMs,
                timeRemainingSec = timeRem,
                bombTimerSec = bombTimer,
                bombDefuseProgress = bombDefuseProgress,
                isDefusingBomb = isDefusing,
                isBombTargeted = isBombTargeted,
                entities = updatedEntities,
                dyingEntities = activeDying.takeLast(8),
                thrownGrenades = survivingGrenades,
                explosions = activeExplosions.takeLast(if (activeLowEffects) 6 else 10),
                laserImpacts = activeImpacts.takeLast(6),
                particles = capParticles(activeParticles),
                lockedEntityId = bestTargetId,
                lockedIsHeadshot = lockedHead,
                cooldownFragMs = (it.cooldownFragMs - dt).coerceAtLeast(0L),
                cooldownFlashMs = (it.cooldownFlashMs - dt).coerceAtLeast(0L),
                cooldownEmpMs = (it.cooldownEmpMs - dt).coerceAtLeast(0L),
                tracerAlpha = (it.tracerAlpha - dtSec * 8.0f).coerceAtLeast(0f),
                lastSpatialBeam = if (it.tracerAlpha > 0.08f) it.lastSpatialBeam else null,
                muzzleFlashAlpha = (it.muzzleFlashAlpha - dtSec * 10.5f).coerceAtLeast(0f),
                hitMarkerAlpha = (it.hitMarkerAlpha - dtSec * 5.2f).coerceAtLeast(0f),
                damageFlashAlpha = damageFlash,
                empFlashAlpha = empFlash,
                flashbangAlpha = flashbangAlpha,
                headshotFlashAlpha = headshotFlash,
                comboSurgeAlpha = comboSurge,
                dangerProximityLevel = dangerProximity,
                flashLightIntensity = nextFlashLight,
                flashbangLightIntensity = flashbangLight,
                explosionLightPos = expLightPos,
                explosionLightIntensity = expLightIntensity,
                explosionLightColor = expLightColor,
                recoilOffset = (it.recoilOffset - dtSec * 9f).coerceAtLeast(0f),
                popups = newPopups.takeLast(5),
                summary = finishedSummary,
                isRunning = finishedSummary == null
            )
        }

        if (finishedSummary != null && !summaryReported) {
            summaryReported = true
            onFinished(finishedSummary)
        }
    }

    private data class BlastOutcome(
        val explosion: ActiveExplosion,
        val scoreGain: Int,
        val elimsGain: Int
    )

    private fun detonateGrenade(
        g: ThrownGrenade,
        entities: MutableList<BattleEntity>,
        dying: MutableList<DyingEntity>,
        popups: MutableList<HitPopup>
    ): BlastOutcome {
        val radius = when (g.type) {
            ThrowableType.FRAG -> 2.45f
            ThrowableType.FLASH -> 3.6f
            ThrowableType.EMP -> 3.4f
        }
        var scoreGain = 0
        var elimsGain = 0
        val survivors = mutableListOf<BattleEntity>()
        var affected = 0

        for (e in entities) {
            if (e.kind == EntityKind.BOMB_UNIT) {
                survivors.add(e)
                continue
            }
            val dist = e.localPos.distanceTo(g.localPos)
            if (dist <= radius) {
                affected += 1
                val falloff = (1f - (dist / radius) * 0.45f).coerceIn(0.45f, 1f)
                when (g.type) {
                    ThrowableType.FRAG -> {
                        val dmg = (135 * falloff).toInt().coerceAtLeast(35)
                        val left = e.hp + e.shield - dmg
                        if (left <= 0) {
                            elimsGain += 1
                            scoreGain += if (e.kind == EntityKind.BOSS_OVERLORD) 650 else 150
                            dying.add(createDyingEntity(e, (e.localPos - g.localPos).normalized()))
                        } else {
                            survivors.add(
                                e.copy(
                                    shield = 0,
                                    hp = left,
                                    hitFlashMs = 260L,
                                    damageTiltDeg = 28f
                                )
                            )
                        }
                    }
                    ThrowableType.FLASH -> {
                        survivors.add(
                            e.copy(
                                stunRemainingMs = maxOf(e.stunRemainingMs, (4800L * falloff).toLong().coerceAtLeast(2500L)),
                                hitFlashMs = 280L,
                                damageTiltDeg = 18f
                            )
                        )
                    }
                    ThrowableType.EMP -> {
                        survivors.add(
                            e.copy(
                                shield = 0,
                                stunRemainingMs = maxOf(e.stunRemainingMs, (5400L * falloff).toLong().coerceAtLeast(2800L)),
                                hitFlashMs = 290L,
                                damageTiltDeg = 20f
                            )
                        )
                    }
                }
            } else {
                survivors.add(e)
            }
        }
        entities.clear()
        entities.addAll(survivors)

        val msg = when (g.type) {
            ThrowableType.FRAG -> if (affected > 0) "انفجار! برخورد با $affected هدف" else "نارنجک منفجر شد"
            ThrowableType.FLASH -> if (affected > 0) "فلش‌بنگ! $affected دشمن کور شدند" else "فلش‌بنگ فعال شد"
            ThrowableType.EMP -> if (affected > 0) "پالس EMP! سپر $affected هدف قطع شد" else "پالس EMP تخلیه شد"
        }
        popups.add(HitPopup(nextId++, msg, false))

        return BlastOutcome(
            explosion = ActiveExplosion(
                id = nextId++,
                type = g.type,
                localPos = g.localPos,
                durationMs = when (g.type) {
                    ThrowableType.FRAG -> 950L
                    ThrowableType.FLASH -> 1100L
                    ThrowableType.EMP -> 980L
                },
                maxRadiusMeters = when (g.type) {
                    ThrowableType.FRAG -> 1.95f
                    ThrowableType.FLASH -> 2.35f
                    ThrowableType.EMP -> 2.45f
                },
                seed = (g.id % 19L) * 0.53f
            ),
            scoreGain = scoreGain,
            elimsGain = elimsGain
        )
    }

    private fun createDyingEntity(e: BattleEntity, knockDir: Vec3): DyingEntity {
        val dir = knockDir.normalized()
        return DyingEntity(
            id = nextId++,
            kind = e.kind,
            localPos = e.localPos,
            velocity = Vec3(dir.x * 1.4f, 1.55f, dir.z * 1.4f),
            yawDeg = e.yawDeg,
            pitchDeg = e.pitchDeg,
            durationMs = if (e.kind == EntityKind.BOSS_OVERLORD) 1150L else 760L
        )
    }

    private fun createEntityBurst(e: BattleEntity, isInitialKill: Boolean): ActiveExplosion {
        val isBoss = e.kind == EntityKind.BOSS_OVERLORD
        return ActiveExplosion(
            id = nextId++,
            type = null,
            localPos = e.localPos,
            durationMs = if (isBoss) 1100L else if (isInitialKill) 720L else 560L,
            maxRadiusMeters = if (isBoss) 2.15f else 1.05f,
            seed = (e.id % 23L) * 0.37f
        )
    }

    private fun capParticles(list: MutableList<BattleParticle>): List<BattleParticle> {
        val max = if (activeLowEffects) 16 else 48
        return if (list.size <= max) list else list.takeLast(max)
    }

    private fun addImpactSparks(pos: Vec3, color: Color, out: MutableList<BattleParticle>) {
        val count = if (activeLowEffects) 2 else 4
        repeat(count) {
            out.add(
                BattleParticle(
                    id = nextId++,
                    kind = ParticleKind.SPARK,
                    localPos = pos,
                    velocity = Vec3(
                        Random.nextFloat() * 3.4f - 1.7f,
                        Random.nextFloat() * 2.4f - 0.5f,
                        Random.nextFloat() * 3.4f - 1.7f
                    ),
                    color = color,
                    durationMs = Random.nextLong(220L, 400L),
                    sizeMeters = 0.042f
                )
            )
        }
    }

    private fun addShieldPulseParticles(pos: Vec3, out: MutableList<BattleParticle>) {
        val count = if (activeLowEffects) 2 else 5
        repeat(count) {
            val a = Random.nextFloat() * 6.283f
            out.add(
                BattleParticle(
                    id = nextId++,
                    kind = ParticleKind.SHIELD_PULSE,
                    localPos = pos + Vec3(cos(a) * 0.25f, Random.nextFloat() * 0.2f - 0.1f, sin(a) * 0.25f),
                    velocity = Vec3(cos(a) * 1.4f, 0.2f, sin(a) * 1.4f),
                    color = NeonCyan,
                    durationMs = 340L,
                    sizeMeters = 0.065f
                )
            )
        }
    }

    private fun addHeadshotStarParticles(pos: Vec3, out: MutableList<BattleParticle>) {
        val count = if (activeLowEffects) 2 else 4
        repeat(count) {
            out.add(
                BattleParticle(
                    id = nextId++,
                    kind = ParticleKind.GOLD_STAR,
                    localPos = pos + Vec3(0f, 0.22f, 0f),
                    velocity = Vec3(
                        Random.nextFloat() * 2.0f - 1.0f,
                        Random.nextFloat() * 1.6f + 0.6f,
                        Random.nextFloat() * 2.0f - 1.0f
                    ),
                    color = NeonAmber,
                    durationMs = 500L,
                    sizeMeters = 0.06f
                )
            )
        }
    }

    private fun addKillParticles(e: BattleEntity, isHead: Boolean, out: MutableList<BattleParticle>) {
        val isBoss = e.kind == EntityKind.BOSS_OVERLORD
        val sparkCount = if (activeLowEffects) 3 else if (isBoss) 14 else 7
        val smokeCount = if (activeLowEffects) 1 else if (isBoss) 6 else 3
        val debrisCount = if (activeLowEffects) 2 else if (isBoss) 8 else 4
        repeat(sparkCount) {
            out.add(
                BattleParticle(
                    id = nextId++,
                    kind = ParticleKind.SPARK,
                    localPos = e.localPos,
                    velocity = Vec3(
                        Random.nextFloat() * 5.2f - 2.6f,
                        Random.nextFloat() * 3.8f - 0.6f,
                        Random.nextFloat() * 5.2f - 2.6f
                    ),
                    color = if (it % 2 == 0) NeonAmber else Color(0xFFFF7A18),
                    durationMs = Random.nextLong(320L, 620L),
                    sizeMeters = if (isBoss) 0.075f else 0.05f
                )
            )
        }
        repeat(smokeCount) {
            out.add(
                BattleParticle(
                    id = nextId++,
                    kind = ParticleKind.SMOKE,
                    localPos = e.localPos + Vec3(Random.nextFloat() * 0.3f - 0.15f, 0f, Random.nextFloat() * 0.3f - 0.15f),
                    velocity = Vec3(Random.nextFloat() * 0.9f - 0.45f, 0.55f + Random.nextFloat() * 0.5f, Random.nextFloat() * 0.9f - 0.45f),
                    color = Color(0xFF3A424E),
                    durationMs = Random.nextLong(650L, 1050L),
                    sizeMeters = if (isBoss) 0.24f else 0.14f
                )
            )
        }
        repeat(debrisCount) {
            out.add(
                BattleParticle(
                    id = nextId++,
                    kind = ParticleKind.DEBRIS,
                    localPos = e.localPos,
                    velocity = Vec3(
                        Random.nextFloat() * 4.4f - 2.2f,
                        Random.nextFloat() * 2.8f + 1.0f,
                        Random.nextFloat() * 4.4f - 2.2f
                    ),
                    color = if (isBoss) TacticalRed else Color(0xFF1F3654),
                    durationMs = Random.nextLong(550L, 950L),
                    sizeMeters = if (isBoss) 0.095f else 0.06f
                )
            )
        }
        if (isHead) {
            addHeadshotStarParticles(e.localPos, out)
        }
    }

    private fun addBossCascadeExplosions(pos: Vec3, out: MutableList<ActiveExplosion>) {
        val offsets = listOf(
            Vec3(-0.48f, 0.22f, 0.18f),
            Vec3(0.52f, -0.18f, -0.14f),
            Vec3(0.0f, 0.46f, 0.22f)
        )
        offsets.forEachIndexed { idx, off ->
            out.add(
                ActiveExplosion(
                    id = nextId++,
                    type = if (idx == 2) ThrowableType.EMP else ThrowableType.FRAG,
                    localPos = pos + off,
                    durationMs = 820L + idx * 140L,
                    maxRadiusMeters = 1.45f + idx * 0.28f,
                    seed = idx * 1.9f
                )
            )
        }
    }

    private fun buildSummary(s: BattleUiState, victory: Boolean): BattleSummary {
        val baseXp = (s.score / 5) + (s.eliminations * 15) + (if (victory) 120 else 30)
        val baseCoins = (s.score / 12) + (s.eliminations * 6) + (if (victory) 60 else 15)
        val xp = (baseXp * s.difficulty.rewardMult).toInt()
        val coins = (baseCoins * s.difficulty.rewardMult).toInt()
        return BattleSummary(
            mode = s.mode,
            victory = victory,
            score = s.score,
            eliminations = s.eliminations,
            headshots = s.headshots,
            accuracyPercent = s.accuracyPercent,
            waveReached = s.wave,
            xpEarned = xp.coerceAtLeast(25),
            coinsEarned = coins.coerceAtLeast(15),
            weaponCode = s.activeStats.weapon.code,
            evenFooting = s.evenFooting,
            difficulty = s.difficulty
        )
    }

    private fun spawnWaveEntities(wave: Int, difficulty: DifficultyLevel = activeDifficulty): List<BattleEntity> {
        val list = mutableListOf<BattleEntity>()
        val scoutCount = (2 + wave + difficulty.extraHardScouts).coerceAtMost(8)
        val heavyCount = if (wave >= 2) (wave / 2).coerceAtMost(3) else 0
        repeat(scoutCount) { idx ->
            val yaw = SensorTracker.normalizeAngle(-70f + (idx * 55f) + Random.nextFloat() * 35f)
            val pitch = Random.nextFloat() * 20f - 4f
            val dist = 2.4f + Random.nextFloat() * 1.4f
            val hp = ((50 + wave * 10) * difficulty.enemyHpMult).toInt().coerceAtLeast(25)
            val speed = (9f + wave * 1.4f) * difficulty.enemySpeedMult
            val cooldown = (Random.nextLong(2200L, 4200L) * difficulty.attackCooldownMult).toLong().coerceAtLeast(1100L)
            list.add(
                BattleEntity(
                    id = nextId++,
                    kind = EntityKind.SCOUT_DRONE,
                    yawDeg = yaw,
                    pitchDeg = pitch,
                    hp = hp,
                    maxHp = hp,
                    hitRadiusDeg = 13f,
                    driftSpeedYaw = if (idx % 2 == 0) speed else -speed,
                    bobPhase = Random.nextFloat() * 6f,
                    attackCooldownMs = cooldown,
                    distanceMeters = dist,
                    localPos = Vec3.fromSpherical(yaw, pitch, dist),
                    hitRadiusMeters = 0.36f
                )
            )
        }
        repeat(heavyCount) { idx ->
            val yaw = SensorTracker.normalizeAngle((idx * 120f) - 40f)
            val pitch = Random.nextFloat() * 12f - 2f
            val dist = 2.8f + Random.nextFloat() * 1.2f
            val hp = ((95 + wave * 18) * difficulty.enemyHpMult).toInt().coerceAtLeast(50)
            val sh = ((40 + wave * 10) * difficulty.enemyShieldMult).toInt().coerceAtLeast(15)
            val speed = 5.5f * difficulty.enemySpeedMult
            val cooldown = (Random.nextLong(2400L, 3800L) * difficulty.attackCooldownMult).toLong().coerceAtLeast(1200L)
            list.add(
                BattleEntity(
                    id = nextId++,
                    kind = EntityKind.HEAVY_DRONE,
                    yawDeg = yaw,
                    pitchDeg = pitch,
                    hp = hp,
                    maxHp = hp,
                    shield = sh,
                    maxShield = sh,
                    hitRadiusDeg = 15.5f,
                    driftSpeedYaw = if (idx % 2 == 0) speed else -speed,
                    bobPhase = Random.nextFloat() * 6f,
                    attackCooldownMs = cooldown,
                    distanceMeters = dist,
                    localPos = Vec3.fromSpherical(yaw, pitch, dist),
                    hitRadiusMeters = 0.46f
                )
            )
        }
        if (wave % 3 == 0) {
            val dist = 3.5f
            val hp = ((380 + wave * 65) * difficulty.enemyHpMult).toInt().coerceAtLeast(220)
            val sh = ((160 + wave * 35) * difficulty.enemyShieldMult).toInt().coerceAtLeast(60)
            list.add(
                BattleEntity(
                    id = nextId++,
                    kind = EntityKind.BOSS_OVERLORD,
                    yawDeg = 0f,
                    pitchDeg = 6f,
                    hp = hp,
                    maxHp = hp,
                    shield = sh,
                    maxShield = sh,
                    hitRadiusDeg = 20f,
                    driftSpeedYaw = 6.5f * difficulty.enemySpeedMult,
                    bobPhase = 0f,
                    attackCooldownMs = (2300L * difficulty.attackCooldownMult).toLong().coerceAtLeast(1200L),
                    distanceMeters = dist,
                    localPos = Vec3.fromSpherical(0f, 6f, dist),
                    hitRadiusMeters = 0.72f,
                    entryProgress = 0f
                )
            )
        }
        return list
    }

    private fun buildBombScenario(difficulty: DifficultyLevel = activeDifficulty): List<BattleEntity> {
        val bombYaw = if (Random.nextBoolean()) Random.nextFloat() * 50f + 35f else -(Random.nextFloat() * 50f + 35f)
        val bombDist = 2.4f
        val list = mutableListOf(
            BattleEntity(
                id = nextId++,
                kind = EntityKind.BOMB_UNIT,
                yawDeg = bombYaw,
                pitchDeg = -10f,
                hp = 9999,
                maxHp = 9999,
                hitRadiusDeg = 18f,
                distanceMeters = bombDist,
                localPos = Vec3.fromSpherical(bombYaw, -10f, bombDist),
                hitRadiusMeters = 0.45f
            )
        )
        val scoutHp1 = (60 * difficulty.enemyHpMult).toInt().coerceAtLeast(30)
        val heavyHp = (110 * difficulty.enemyHpMult).toInt().coerceAtLeast(55)
        val heavySh = (45 * difficulty.enemyShieldMult).toInt().coerceAtLeast(15)
        val scoutHp2 = (55 * difficulty.enemyHpMult).toInt().coerceAtLeast(28)
        val speed = difficulty.enemySpeedMult
        val cdBase = difficulty.attackCooldownMult
        list.addAll(
            listOf(
                BattleEntity(
                    id = nextId++,
                    kind = EntityKind.SCOUT_DRONE,
                    yawDeg = SensorTracker.normalizeAngle(bombYaw - 22f),
                    pitchDeg = 6f,
                    hp = scoutHp1,
                    maxHp = scoutHp1,
                    hitRadiusDeg = 13f,
                    driftSpeedYaw = 6f * speed,
                    attackCooldownMs = (2800L * cdBase).toLong().coerceAtLeast(1100L),
                    distanceMeters = 2.6f,
                    localPos = Vec3.fromSpherical(SensorTracker.normalizeAngle(bombYaw - 22f), 6f, 2.6f),
                    hitRadiusMeters = 0.36f
                ),
                BattleEntity(
                    id = nextId++,
                    kind = EntityKind.HEAVY_DRONE,
                    yawDeg = SensorTracker.normalizeAngle(bombYaw + 20f),
                    pitchDeg = 2f,
                    hp = heavyHp,
                    maxHp = heavyHp,
                    shield = heavySh,
                    maxShield = heavySh,
                    hitRadiusDeg = 15f,
                    driftSpeedYaw = -4.5f * speed,
                    attackCooldownMs = (3000L * cdBase).toLong().coerceAtLeast(1200L),
                    distanceMeters = 2.9f,
                    localPos = Vec3.fromSpherical(SensorTracker.normalizeAngle(bombYaw + 20f), 2f, 2.9f),
                    hitRadiusMeters = 0.46f
                ),
                BattleEntity(
                    id = nextId++,
                    kind = EntityKind.SCOUT_DRONE,
                    yawDeg = SensorTracker.normalizeAngle(-bombYaw * 0.5f),
                    pitchDeg = 10f,
                    hp = scoutHp2,
                    maxHp = scoutHp2,
                    hitRadiusDeg = 13f,
                    driftSpeedYaw = 8f * speed,
                    attackCooldownMs = (2600L * cdBase).toLong().coerceAtLeast(1100L),
                    distanceMeters = 2.7f,
                    localPos = Vec3.fromSpherical(SensorTracker.normalizeAngle(-bombYaw * 0.5f), 10f, 2.7f),
                    hitRadiusMeters = 0.36f
                )
            )
        )
        if (difficulty.extraHardScouts > 0) {
            repeat(difficulty.extraHardScouts) { idx ->
                val y = SensorTracker.normalizeAngle(bombYaw + 46f + idx * 30f)
                list.add(
                    BattleEntity(
                        id = nextId++,
                        kind = EntityKind.SCOUT_DRONE,
                        yawDeg = y,
                        pitchDeg = 14f,
                        hp = scoutHp2,
                        maxHp = scoutHp2,
                        hitRadiusDeg = 13f,
                        driftSpeedYaw = -9.5f * speed,
                        attackCooldownMs = (2400L * cdBase).toLong().coerceAtLeast(1000L),
                        distanceMeters = 3.0f,
                        localPos = Vec3.fromSpherical(y, 14f, 3.0f),
                        hitRadiusMeters = 0.36f
                    )
                )
            }
        }
        return list
    }

    private fun spawnPracticeTargets(count: Int): List<BattleEntity> {
        return List(count) {
            val yaw = Random.nextFloat() * 140f - 70f
            val pitch = Random.nextFloat() * 28f - 8f
            val dist = 2.5f + Random.nextFloat() * 1.5f
            BattleEntity(
                id = nextId++,
                kind = EntityKind.PRACTICE_TARGET,
                yawDeg = yaw,
                pitchDeg = pitch,
                hp = 1,
                maxHp = 1,
                hitRadiusDeg = 12.5f,
                driftSpeedYaw = if (Random.nextFloat() > 0.55f) (Random.nextFloat() * 12f - 6f) else 0f,
                bobPhase = Random.nextFloat() * 6f,
                distanceMeters = dist,
                localPos = Vec3.fromSpherical(yaw, pitch, dist),
                hitRadiusMeters = 0.38f
            )
        }
    }

    private fun findBestTargetId(
        entities: List<BattleEntity>,
        yaw: Float,
        pitch: Float,
        allowBomb: Boolean
    ): Long? {
        return entities
            .filter { allowBomb || it.kind != EntityKind.BOMB_UNIT }
            .map { it to angleDistance(yaw, pitch, it.yawDeg, it.pitchDeg) }
            .filter { (e, d) -> d <= e.hitRadiusDeg * 1.15f }
            .minByOrNull { it.second }
            ?.first?.id
    }

    companion object {
        fun angleDistance(yawA: Float, pitchA: Float, yawB: Float, pitchB: Float): Float {
            val dYaw = abs(SensorTracker.normalizeAngle(yawA - yawB))
            val dPitch = abs(pitchA - pitchB)
            return sqrt(dYaw * dYaw + dPitch * dPitch)
        }

        fun entityScreenOffset(entityYaw: Float, entityPitch: Float, camYaw: Float, camPitch: Float, fovDeg: Float): Pair<Float, Float> {
            val dYaw = SensorTracker.normalizeAngle(entityYaw - camYaw)
            val dPitch = entityPitch - camPitch
            val nx = dYaw / (fovDeg * 0.5f)
            val ny = -dPitch / (fovDeg * 0.72f)
            return nx to ny
        }

        fun radarDotOffset(entityYaw: Float, camYaw: Float, maxDist: Float): Pair<Float, Float> {
            val relRad = Math.toRadians(SensorTracker.normalizeAngle(entityYaw - camYaw).toDouble())
            val x = (sin(relRad) * maxDist).toFloat()
            val y = (-cos(relRad) * maxDist).toFloat()
            return x to y
        }
    }
}
