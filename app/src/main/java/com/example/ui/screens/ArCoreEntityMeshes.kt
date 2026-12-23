package com.example.ui.screens

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import com.example.game.ActiveExplosion
import com.example.game.BattleEntity
import com.example.game.DyingEntity
import com.example.game.EntityKind
import com.example.game.LaserImpactFx
import com.example.game.ThrownGrenade
import com.example.model.ThrowableType
import com.example.ui.theme.ElectricBlue
import com.example.ui.theme.NeonAmber
import com.example.ui.theme.NeonCyan
import com.example.ui.theme.NeonGreen
import com.example.ui.theme.TacticalRed
import com.google.android.filament.MaterialInstance
import dev.romainguy.kotlin.math.Float3
import io.github.sceneview.NodeScope
import io.github.sceneview.loaders.MaterialLoader
import kotlin.math.cos
import kotlin.math.sin

/**
 * Pre-allocated reusable PBR + unlit emissive Filament materials for smooth FPS.
 */
class ArMaterials(
    val hullDark: MaterialInstance,
    val hullHeavy: MaterialInstance,
    val gunmetal: MaterialInstance,
    val oliveBody: MaterialInstance,
    val titaniumTrim: MaterialInstance,
    val smokeDark: MaterialInstance,
    val smokeWarm: MaterialInstance,
    val cyanGlow: MaterialInstance,
    val blueGlow: MaterialInstance,
    val redGlow: MaterialInstance,
    val amberGlow: MaterialInstance,
    val greenGlow: MaterialInstance,
    val whiteHot: MaterialInstance,
    val orangeFire: MaterialInstance,
    val flashConeOuter: MaterialInstance,
    val flashConeInner: MaterialInstance
)

@Composable
fun rememberArMaterials(materialLoader: MaterialLoader): ArMaterials {
    return remember(materialLoader) {
        ArMaterials(
            hullDark = materialLoader.createColorInstance(Color(0xFF10223A), metallic = 0.85f, roughness = 0.28f, reflectance = 0.68f),
            hullHeavy = materialLoader.createColorInstance(Color(0xFF182F4F), metallic = 0.90f, roughness = 0.24f, reflectance = 0.72f),
            gunmetal = materialLoader.createColorInstance(Color(0xFF2B3748), metallic = 0.88f, roughness = 0.34f, reflectance = 0.65f),
            oliveBody = materialLoader.createColorInstance(Color(0xFF3E4E3C), metallic = 0.65f, roughness = 0.42f, reflectance = 0.45f),
            titaniumTrim = materialLoader.createColorInstance(Color(0xFF9EB4CC), metallic = 0.95f, roughness = 0.18f, reflectance = 0.85f),
            smokeDark = materialLoader.createColorInstance(Color(0xAA262D38), metallic = 0.0f, roughness = 0.95f, reflectance = 0.05f),
            smokeWarm = materialLoader.createColorInstance(Color(0x885C4332), metallic = 0.0f, roughness = 0.92f, reflectance = 0.08f),
            cyanGlow = materialLoader.createUnlitColorInstance(NeonCyan),
            blueGlow = materialLoader.createUnlitColorInstance(ElectricBlue),
            redGlow = materialLoader.createUnlitColorInstance(TacticalRed),
            amberGlow = materialLoader.createUnlitColorInstance(NeonAmber),
            greenGlow = materialLoader.createUnlitColorInstance(NeonGreen),
            whiteHot = materialLoader.createUnlitColorInstance(Color(0xFFFFFBE8)),
            orangeFire = materialLoader.createUnlitColorInstance(Color(0xFFFF7A18)),
            flashConeOuter = materialLoader.createUnlitColorInstance(Color(0x28FFF8DC)),
            flashConeInner = materialLoader.createUnlitColorInstance(Color(0x4DFFFFFF))
        )
    }
}

private fun rotateOffsetY(x: Float, y: Float, z: Float, yawDeg: Float): Float3 {
    val rad = Math.toRadians(yawDeg.toDouble())
    val c = cos(rad).toFloat()
    val s = sin(rad).toFloat()
    return Float3(x * c + z * s, y, -x * s + z * c)
}

@Composable
fun NodeScope.renderScoutDrone3D(
    entity: BattleEntity,
    pos: Float3,
    faceYawDeg: Float,
    isLocked: Boolean,
    mats: ArMaterials,
    animSec: Float
) {
    val flash = entity.hitFlashMs > 0L
    val stunned = entity.stunRemainingMs > 0L
    val tilt = if (stunned) sin(animSec * 24f) * 8f else entity.damageTiltDeg
    val rot = Float3(tilt, faceYawDeg, sin(animSec * 3.5f + entity.bobPhase) * 6f)
    val rimMat = when {
        flash -> mats.whiteHot
        stunned -> mats.amberGlow
        isLocked -> mats.redGlow
        else -> mats.cyanGlow
    }
    val bodyMat = if (flash) mats.whiteHot else mats.hullDark
    val trimMat = if (flash) mats.whiteHot else mats.titaniumTrim
    val bladeSpin = animSec * 720f

    // Main angled fuselage + top sensor canopy
    CubeNode(size = Float3(0.30f, 0.14f, 0.42f), materialInstance = bodyMat, position = pos, rotation = rot)
    SphereNode(radius = 0.14f, stacks = 10, slices = 14, materialInstance = bodyMat, position = pos + Float3(0f, 0.08f, 0f))
    // Armored nose visor + glowing headshot optical eye
    SphereNode(
        radius = 0.085f,
        stacks = 10,
        slices = 12,
        materialInstance = if (isLocked) mats.redGlow else mats.cyanGlow,
        position = pos + rotateOffsetY(0f, 0.02f, 0.19f, faceYawDeg)
    )
    SphereNode(
        radius = 0.04f,
        stacks = 8,
        slices = 8,
        materialInstance = mats.whiteHot,
        position = pos + rotateOffsetY(0f, 0.02f, 0.25f, faceYawDeg)
    )
    // Forward twin micro-blaster pods
    CubeNode(size = Float3(0.055f, 0.055f, 0.22f), materialInstance = mats.gunmetal, position = pos + rotateOffsetY(-0.16f, -0.05f, 0.14f, faceYawDeg), rotation = rot)
    CubeNode(size = Float3(0.055f, 0.055f, 0.22f), materialInstance = mats.gunmetal, position = pos + rotateOffsetY(0.16f, -0.05f, 0.14f, faceYawDeg), rotation = rot)

    // Swept quadcopter struts + 4 shrouded rotors with spinning blades
    CubeNode(size = Float3(0.76f, 0.035f, 0.07f), materialInstance = trimMat, position = pos + Float3(0f, 0.03f, 0f), rotation = Float3(tilt, faceYawDeg + 28f, 0f))
    CubeNode(size = Float3(0.76f, 0.035f, 0.07f), materialInstance = trimMat, position = pos + Float3(0f, 0.03f, 0f), rotation = Float3(tilt, faceYawDeg - 28f, 0f))
    val rotorOffsets = listOf(
        Triple(-0.34f, 0.05f, 0.17f),
        Triple(0.34f, 0.05f, 0.17f),
        Triple(-0.34f, 0.05f, -0.17f),
        Triple(0.34f, 0.05f, -0.17f)
    )
    for ((rx, ry, rz) in rotorOffsets) {
        val rp = pos + rotateOffsetY(rx, ry, rz, faceYawDeg)
        TorusNode(majorRadius = 0.125f, minorRadius = 0.018f, majorSegments = 16, minorSegments = 8, materialInstance = rimMat, position = rp, rotation = Float3(90f, faceYawDeg, 0f))
        CubeNode(size = Float3(0.22f, 0.012f, 0.025f), materialInstance = trimMat, position = rp, rotation = Float3(0f, bladeSpin, 0f))
    }

    // Pulsing rear thruster flame cone
    val pulse = 0.9f + 0.25f * sin(animSec * 18f)
    ConeNode(
        radius = 0.055f,
        height = 0.16f * pulse,
        sideCount = 8,
        materialInstance = if (stunned) mats.amberGlow else mats.cyanGlow,
        position = pos + rotateOffsetY(0f, -0.01f, -0.28f, faceYawDeg),
        rotation = Float3(-90f, faceYawDeg, 0f)
    )

    // Framed 3D HP bar
    renderHealthBar3D(pos + Float3(0f, 0.36f, 0f), faceYawDeg, 0.54f, entity, mats)
}

@Composable
fun NodeScope.renderHeavyDrone3D(
    entity: BattleEntity,
    pos: Float3,
    faceYawDeg: Float,
    isLocked: Boolean,
    mats: ArMaterials,
    animSec: Float
) {
    val flash = entity.hitFlashMs > 0L
    val stunned = entity.stunRemainingMs > 0L
    val tilt = if (stunned) sin(animSec * 20f) * 6f else entity.damageTiltDeg * 0.7f
    val rot = Float3(tilt, faceYawDeg, 0f)
    val rimMat = when {
        flash -> mats.whiteHot
        stunned -> mats.amberGlow
        isLocked -> mats.redGlow
        else -> mats.blueGlow
    }
    val hullMat = if (flash) mats.whiteHot else mats.hullHeavy

    // Twin-deck armored gunship core + front sloped reactive plate
    CubeNode(size = Float3(0.48f, 0.28f, 0.44f), materialInstance = hullMat, position = pos, rotation = rot)
    CubeNode(size = Float3(0.36f, 0.13f, 0.32f), materialInstance = mats.gunmetal, position = pos + Float3(0f, 0.19f, -0.02f), rotation = rot)
    CubeNode(size = Float3(0.54f, 0.16f, 0.08f), materialInstance = mats.titaniumTrim, position = pos + rotateOffsetY(0f, -0.02f, 0.24f, faceYawDeg), rotation = rot)

    // Heavy armored eye core + dual warning beacons
    SphereNode(
        radius = 0.115f,
        stacks = 10,
        slices = 14,
        materialInstance = if (isLocked) mats.redGlow else mats.amberGlow,
        position = pos + rotateOffsetY(0f, 0.04f, 0.24f, faceYawDeg)
    )
    SphereNode(radius = 0.045f, stacks = 8, slices = 8, materialInstance = mats.whiteHot, position = pos + rotateOffsetY(0f, 0.04f, 0.33f, faceYawDeg))

    // Dual heavy side engine nacelles + missile tubes + afterburners
    CubeNode(size = Float3(0.98f, 0.09f, 0.14f), materialInstance = mats.gunmetal, position = pos + Float3(0f, 0.02f, 0f), rotation = rot)
    val nacelleX = listOf(-0.50f, 0.50f)
    val flameScale = 0.85f + 0.3f * sin(animSec * 16f)
    for (nx in nacelleX) {
        val np = pos + rotateOffsetY(nx, 0.02f, 0f, faceYawDeg)
        CylinderNode(radius = 0.105f, height = 0.42f, sideCount = 12, materialInstance = hullMat, position = np, rotation = Float3(90f, faceYawDeg, 0f))
        TorusNode(majorRadius = 0.11f, minorRadius = 0.018f, majorSegments = 16, minorSegments = 8, materialInstance = rimMat, position = np + rotateOffsetY(0f, 0f, 0.18f, faceYawDeg), rotation = Float3(0f, faceYawDeg, 0f))
        ConeNode(
            radius = 0.085f,
            height = 0.22f * flameScale,
            sideCount = 8,
            materialInstance = mats.orangeFire,
            position = np + rotateOffsetY(0f, 0f, -0.28f, faceYawDeg),
            rotation = Float3(-90f, faceYawDeg, 0f)
        )
    }

    // Active energy shield aura ring
    if (entity.shield > 0) {
        TorusNode(
            majorRadius = 0.56f,
            minorRadius = 0.022f,
            majorSegments = 24,
            minorSegments = 8,
            materialInstance = mats.cyanGlow,
            position = pos,
            rotation = Float3(18f, animSec * 65f, 12f)
        )
    }

    renderHealthBar3D(pos + Float3(0f, 0.46f, 0f), faceYawDeg, 0.68f, entity, mats)
}

@Composable
fun NodeScope.renderBossOverlord3D(
    entity: BattleEntity,
    pos: Float3,
    faceYawDeg: Float,
    isLocked: Boolean,
    mats: ArMaterials,
    animSec: Float
) {
    val flash = entity.hitFlashMs > 0L
    val stunned = entity.stunRemainingMs > 0L
    val phase = entity.bossPhase
    val phaseMat = when {
        stunned -> mats.amberGlow
        phase >= 3 -> mats.redGlow
        phase == 2 -> mats.orangeFire
        else -> mats.cyanGlow
    }
    val hullMat = if (flash) mats.whiteHot else mats.hullHeavy
    val rot = Float3(entity.damageTiltDeg * 0.45f, faceYawDeg, sin(animSec * 1.8f) * (if (phase >= 3) 8f else 3f))

    // Dreadnought armored core + dorsal bridge tower + prow armor
    SphereNode(radius = 0.46f, stacks = 14, slices = 18, materialInstance = hullMat, position = pos)
    CubeNode(size = Float3(0.76f, 0.28f, 0.82f), materialInstance = mats.gunmetal, position = pos + Float3(0f, 0.06f, 0f), rotation = rot)
    CubeNode(size = Float3(0.42f, 0.22f, 0.36f), materialInstance = hullMat, position = pos + Float3(0f, 0.34f, -0.05f), rotation = rot)
    // Menacing glowing reactor core eye (shifts cyan -> orange -> red by phase!)
    SphereNode(
        radius = 0.20f + 0.02f * sin(animSec * (4f + phase * 3f)),
        stacks = 12,
        slices = 14,
        materialInstance = if (isLocked || phase >= 3) mats.redGlow else phaseMat,
        position = pos + rotateOffsetY(0f, 0.04f, 0.38f, faceYawDeg)
    )
    SphereNode(radius = 0.09f, stacks = 8, slices = 10, materialInstance = mats.whiteHot, position = pos + rotateOffsetY(0f, 0.04f, 0.54f, faceYawDeg))

    // Four heavy wing thrusters
    CubeNode(size = Float3(1.62f, 0.12f, 0.26f), materialInstance = mats.titaniumTrim, position = pos, rotation = rot)
    val wingPositions = listOf(-0.78f, -0.48f, 0.48f, 0.78f)
    for (wx in wingPositions) {
        val wp = pos + rotateOffsetY(wx, -0.02f, -0.06f, faceYawDeg)
        CylinderNode(radius = 0.11f, height = 0.48f, sideCount = 10, materialInstance = mats.gunmetal, position = wp, rotation = Float3(90f, faceYawDeg, 0f))
        ConeNode(
            radius = 0.09f,
            height = 0.28f + 0.08f * sin(animSec * 20f + wx),
            sideCount = 8,
            materialInstance = phaseMat,
            position = wp + rotateOffsetY(0f, 0f, -0.32f, faceYawDeg),
            rotation = Float3(-90f, faceYawDeg, 0f)
        )
    }

    // Counter-rotating multi-phase defense rings
    val ringSpin = animSec * (35f + phase * 35f)
    TorusNode(majorRadius = 0.78f, minorRadius = 0.042f, majorSegments = 28, minorSegments = 8, materialInstance = phaseMat, position = pos, rotation = Float3(90f, ringSpin, 0f))
    if (phase >= 2) {
        TorusNode(majorRadius = 0.92f, minorRadius = 0.028f, majorSegments = 28, minorSegments = 8, materialInstance = if (phase == 3) mats.redGlow else mats.cyanGlow, position = pos, rotation = Float3(25f, -ringSpin * 1.25f, 32f))
    }
    if (phase >= 3) {
        TorusNode(majorRadius = 0.66f, minorRadius = 0.030f, majorSegments = 24, minorSegments = 8, materialInstance = mats.orangeFire, position = pos, rotation = Float3(-45f, ringSpin * 1.5f, 0f))
    }

    renderHealthBar3D(pos + Float3(0f, 0.88f, 0f), faceYawDeg, 1.22f, entity, mats)
}

@Composable
fun NodeScope.renderPracticeTarget3D(
    entity: BattleEntity,
    pos: Float3,
    faceYawDeg: Float,
    isLocked: Boolean,
    mats: ArMaterials,
    animSec: Float
) {
    val rot = Float3(entity.damageTiltDeg, faceYawDeg, 0f)
    // Backing armored plate
    CylinderNode(radius = 0.36f, height = 0.05f, sideCount = 20, materialInstance = mats.gunmetal, position = pos, rotation = Float3(90f, faceYawDeg, 0f))
    TorusNode(majorRadius = 0.36f, minorRadius = 0.028f, majorSegments = 22, minorSegments = 8, materialInstance = if (isLocked) mats.redGlow else mats.cyanGlow, position = pos, rotation = rot)
    TorusNode(majorRadius = 0.23f, minorRadius = 0.024f, majorSegments = 18, minorSegments = 8, materialInstance = mats.blueGlow, position = pos + rotateOffsetY(0f, 0f, 0.02f, faceYawDeg), rotation = rot)
    SphereNode(radius = 0.105f, stacks = 10, slices = 12, materialInstance = if (entity.hitFlashMs > 0L) mats.whiteHot else mats.redGlow, position = pos + rotateOffsetY(0f, 0f, 0.03f, faceYawDeg))
    if (entity.stunRemainingMs > 0L) {
        TorusNode(majorRadius = 0.44f, minorRadius = 0.02f, majorSegments = 18, minorSegments = 8, materialInstance = mats.amberGlow, position = pos, rotation = Float3(0f, faceYawDeg, animSec * 90f))
    }
}

@Composable
fun NodeScope.renderBombGeometry3D(
    pos: Float3,
    mats: ArMaterials,
    isTargeted: Boolean,
    defuseProgress: Float,
    animSec: Float
) {
    val accentMat = if (isTargeted) mats.greenGlow else if (sin(animSec * 9f) > 0f) mats.redGlow else mats.amberGlow
    // Tactical ruggedized case + metallic lid stripes + corner latches
    CubeNode(size = Float3(0.46f, 0.22f, 0.32f), materialInstance = mats.gunmetal, position = pos)
    CubeNode(size = Float3(0.48f, 0.06f, 0.34f), materialInstance = mats.hullHeavy, position = pos + Float3(0f, 0.09f, 0f))
    CubeNode(size = Float3(0.14f, 0.04f, 0.10f), materialInstance = accentMat, position = pos + Float3(-0.10f, 0.14f, 0.04f))
    CylinderNode(radius = 0.022f, height = 0.32f, sideCount = 8, materialInstance = mats.titaniumTrim, position = pos + Float3(0.15f, 0.24f, 0f))
    SphereNode(radius = 0.065f, stacks = 8, slices = 10, materialInstance = accentMat, position = pos + Float3(0.15f, 0.40f, 0f))
    TorusNode(
        majorRadius = 0.38f + defuseProgress * 0.12f + sin(animSec * 4.5f) * 0.025f,
        minorRadius = 0.022f,
        majorSegments = 24,
        minorSegments = 8,
        materialInstance = if (isTargeted) mats.greenGlow else accentMat,
        position = pos + Float3(0f, -0.05f, 0f),
        rotation = Float3(90f, 0f, 0f)
    )
}

@Composable
internal fun NodeScope.renderHealthBar3D(
    pos: Float3,
    faceYawDeg: Float,
    width: Float,
    entity: BattleEntity,
    mats: ArMaterials
) {
    val hpFrac = (entity.hp.toFloat() / entity.maxHp.coerceAtLeast(1)).coerceIn(0.04f, 1f)
    val rot = Float3(0f, faceYawDeg, 0f)
    // Dark backing bar
    CubeNode(size = Float3(width + 0.04f, 0.052f, 0.015f), materialInstance = mats.smokeDark, position = pos, rotation = rot)
    // Active HP fill
    CubeNode(
        size = Float3(width * hpFrac, 0.036f, 0.022f),
        materialInstance = if (hpFrac < 0.35f) mats.redGlow else if (entity.kind == EntityKind.BOSS_OVERLORD) mats.orangeFire else mats.greenGlow,
        position = pos + rotateOffsetY(-width * (1f - hpFrac) * 0.5f, 0f, 0f, faceYawDeg),
        rotation = rot
    )
    if (entity.maxShield > 0 && entity.shield > 0) {
        val shFrac = (entity.shield.toFloat() / entity.maxShield).coerceIn(0.04f, 1f)
        CubeNode(
            size = Float3(width * shFrac, 0.026f, 0.022f),
            materialInstance = mats.cyanGlow,
            position = pos + Float3(0f, 0.05f, 0f) + rotateOffsetY(-width * (1f - shFrac) * 0.5f, 0f, 0f, faceYawDeg),
            rotation = rot
        )
    }
}

/**
 * Renders a real spinning 3D grenade canister with glowing fuse beacon and arc trail.
 */
@Composable
fun NodeScope.renderThrownGrenade3D(
    g: ThrownGrenade,
    mats: ArMaterials,
    animSec: Float
) {
    val pos = Float3(g.localPos.x, g.localPos.y, g.localPos.z)
    val rot = Float3(g.rotX, g.rotY, g.rotZ)
    val bandMat = when (g.type) {
        ThrowableType.FRAG -> mats.orangeFire
        ThrowableType.FLASH -> mats.whiteHot
        ThrowableType.EMP -> mats.cyanGlow
    }
    val bodyMat = when (g.type) {
        ThrowableType.FRAG -> mats.oliveBody
        ThrowableType.FLASH -> mats.titaniumTrim
        ThrowableType.EMP -> mats.hullHeavy
    }
    val blinkFreq = if (g.fuseRemainingMs < 400L) 32f else 14f
    val ledMat = if (sin(animSec * blinkFreq) > 0f) bandMat else mats.redGlow

    // Main ribbed military canister + collar + spoon lever + blinking fuse LED
    CylinderNode(radius = 0.068f, height = 0.16f, sideCount = 12, materialInstance = bodyMat, position = pos, rotation = rot)
    TorusNode(majorRadius = 0.070f, minorRadius = 0.012f, majorSegments = 14, minorSegments = 6, materialInstance = bandMat, position = pos, rotation = rot)
    CubeNode(size = Float3(0.03f, 0.11f, 0.025f), materialInstance = mats.titaniumTrim, position = pos + Float3(0.05f, 0.03f, 0f), rotation = rot)
    SphereNode(radius = 0.028f, stacks = 6, slices = 8, materialInstance = ledMat, position = pos + Float3(0f, 0.095f, 0f))

    // Glowing parabolic trajectory trail behind grenade
    val trail = g.trail
    if (trail.size >= 2) {
        for (i in 0 until trail.size - 1) {
            val a = trail[i]
            val b = trail[i + 1]
            LineNode(
                start = Float3(a.x, a.y, a.z),
                end = Float3(b.x, b.y, b.z),
                materialInstance = bandMat
            )
        }
    }
}

/**
 * Multi-layered 3D explosion: white-hot core, expanding shockwave torus,
 * rising smoke puffs, and radial flying sparks.
 */
@Composable
fun NodeScope.renderExplosion3D(
    exp: ActiveExplosion,
    mats: ArMaterials
) {
    val p = exp.progress
    val center = Float3(exp.localPos.x, exp.localPos.y, exp.localPos.z)
    val coreScale = (1f - p * 0.55f).coerceAtLeast(0.05f)
    val expand = exp.maxRadiusMeters * kotlin.math.sqrt(p.toDouble()).toFloat()

    val (coreMat, shellMat, waveMat, smokeMat) = when (exp.type) {
        ThrowableType.FLASH -> QuadMats(mats.whiteHot, mats.whiteHot, mats.amberGlow, mats.flashConeInner)
        ThrowableType.EMP -> QuadMats(mats.whiteHot, mats.cyanGlow, mats.blueGlow, mats.cyanGlow)
        ThrowableType.FRAG -> QuadMats(mats.whiteHot, mats.orangeFire, mats.amberGlow, mats.smokeWarm)
        null -> QuadMats(mats.whiteHot, mats.orangeFire, mats.redGlow, mats.smokeDark)
    }

    // Blinding initial fireball core
    if (p < 0.65f) {
        SphereNode(
            radius = (exp.maxRadiusMeters * 0.36f) * coreScale,
            stacks = 10,
            slices = 12,
            materialInstance = coreMat,
            position = center
        )
        SphereNode(
            radius = (exp.maxRadiusMeters * 0.48f) * (0.4f + p * 0.8f),
            stacks = 10,
            slices = 12,
            materialInstance = shellMat,
            position = center
        )
    }

    // Expanding horizontal shockwave ring
    TorusNode(
        majorRadius = (0.12f + expand * 0.92f),
        minorRadius = (0.048f * (1f - p * 0.7f)).coerceAtLeast(0.008f),
        majorSegments = 24,
        minorSegments = 6,
        materialInstance = waveMat,
        position = center,
        rotation = Float3(90f, 0f, 0f)
    )

    // Billowing smoke clouds drifting upward
    for (i in 0 until 4) {
        val ang = exp.seed + i * 1.57f
        val r = expand * (0.28f + p * 0.25f)
        val smokePos = center + Float3(cos(ang) * r, p * (0.45f + i * 0.14f), sin(ang) * r)
        SphereNode(
            radius = (0.14f + p * 0.28f) * (if (exp.type == ThrowableType.FLASH) 0.75f else 1f),
            stacks = 8,
            slices = 8,
            materialInstance = smokeMat,
            position = smokePos
        )
    }

    // Radial spark streaks flying outward
    if (p < 0.82f) {
        for (i in 0 until 8) {
            val az = exp.seed * 2f + i * 0.785f
            val el = ((i % 3) - 1) * 0.48f
            val dir = Float3(cos(az) * cos(el), sin(el) + 0.18f, sin(az) * cos(el))
            val innerR = expand * 0.45f
            val outerR = expand * 0.95f
            LineNode(
                start = center + dir * innerR,
                end = center + dir * outerR,
                materialInstance = if (i % 2 == 0) coreMat else waveMat
            )
        }
    }
}

@Composable
fun NodeScope.renderDyingEntity3D(
    d: DyingEntity,
    mats: ArMaterials
) {
    val p = d.progress
    val pos = Float3(d.localPos.x, d.localPos.y, d.localPos.z)
    val rot = Float3(d.spinDeg, d.yawDeg + d.spinDeg * 0.6f, d.spinDeg * 0.5f)
    val size = when (d.kind) {
        EntityKind.BOSS_OVERLORD -> Float3(0.75f, 0.36f, 0.65f)
        EntityKind.HEAVY_DRONE -> Float3(0.42f, 0.24f, 0.38f)
        else -> Float3(0.28f, 0.14f, 0.32f)
    }
    CubeNode(size = size * (1f - p * 0.3f), materialInstance = mats.hullDark, position = pos, rotation = rot)
    SphereNode(radius = 0.14f * (1f - p * 0.2f), stacks = 8, slices = 8, materialInstance = mats.orangeFire, position = pos + Float3(0f, 0.12f, 0f))
    SphereNode(radius = 0.18f + p * 0.18f, stacks = 8, slices = 8, materialInstance = mats.smokeDark, position = pos + Float3(0f, 0.28f + p * 0.22f, 0f))
}

@Composable
fun NodeScope.renderLaserImpact3D(
    impact: LaserImpactFx,
    mats: ArMaterials
) {
    val p = impact.progress
    val pos = Float3(impact.localPos.x, impact.localPos.y, impact.localPos.z)
    val sparkMat = if (impact.isHeadshot) mats.redGlow else mats.amberGlow
    SphereNode(radius = (0.09f * (1f - p)).coerceAtLeast(0.015f), stacks = 6, slices = 8, materialInstance = mats.whiteHot, position = pos)
    val len = 0.10f + p * 0.26f
    for (i in 0 until 6) {
        val a = i * 1.047f + impact.id * 0.5f
        val d = Float3(cos(a), sin(a * 2f) * 0.6f, sin(a))
        LineNode(start = pos, end = pos + d * len, materialInstance = sparkMat)
    }
}

private data class QuadMats(
    val core: MaterialInstance,
    val shell: MaterialInstance,
    val wave: MaterialInstance,
    val smoke: MaterialInstance
)
