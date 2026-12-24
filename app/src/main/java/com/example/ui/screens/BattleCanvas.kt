package com.example.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.imageResource
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt
import com.example.game.ActiveExplosion
import com.example.game.BattleEngine
import com.example.game.BattleEntity
import com.example.game.BattleParticle
import com.example.game.BattleUiState
import com.example.game.DyingEntity
import com.example.game.EntityKind
import com.example.game.LaserImpactFx
import com.example.game.ParticleKind
import com.example.game.ThrownGrenade
import com.example.game.ar.Vec3
import com.example.model.ThrowableType
import com.example.ui.theme.ElectricBlue
import com.example.ui.theme.NeonAmber
import com.example.ui.theme.NeonCyan
import com.example.ui.theme.NeonGreen
import com.example.ui.theme.TacticalRed
import kotlin.math.PI
import kotlin.math.asin
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Projects a 3D localPos (relative to ArenaOriginAnchor) onto the 2D yaw/pitch screen.
 */
private fun projectLocalPos(
    pos: Vec3,
    camYaw: Float,
    camPitch: Float,
    fov: Float,
    w: Float,
    h: Float
): Triple<Float, Float, Float>? {
    val dist = pos.length().coerceAtLeast(0.25f)
    val yawDeg = Math.toDegrees(atan2(pos.x.toDouble(), -pos.z.toDouble())).toFloat()
    val pitchDeg = Math.toDegrees(asin((pos.y / dist).coerceIn(-1f, 1f).toDouble())).toFloat()
    val (nx, ny) = BattleEngine.entityScreenOffset(yawDeg, pitchDeg, camYaw, camPitch, fov)
    if (nx < -1.45f || nx > 1.45f || ny < -1.45f || ny > 1.45f) return null
    val ex = (w / 2f) + nx * (w * 0.52f)
    val ey = (h / 2f) + ny * (h * 0.44f)
    val depthScale = (2.8f / dist).coerceIn(0.45f, 2.3f)
    return Triple(ex, ey, depthScale)
}

@Composable
fun BattleWorldCanvas(
    state: BattleUiState,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val spriteBitmaps = remember(context) {
        val res = context.resources
        CharacterSpriteKey.entries.associateWith { key ->
            try {
                ImageBitmap.imageResource(res, key.resId)
            } catch (_: Exception) {
                null
            }
        }
    }

    Canvas(modifier = modifier.fillMaxSize()) {
        val w = size.width
        val h = size.height
        val cx = w / 2f
        val cy = h / 2f
        val fov = if (state.isScoped) 36f else 66f

        // Strong tactical flashlight cone & center illumination behind targets
        val flashCone = (state.flashLightIntensity + state.flashbangLightIntensity * 0.9f).coerceIn(0f, 1.5f)
        if (flashCone > 0.02f) {
            drawFlashlightOverlay(cx, cy, w, h, flashCone)
        }

        // Dynamic explosion illumination tint on the arena
        if (state.explosionLightIntensity > 0.02f && state.explosionLightPos != null) {
            val proj = projectLocalPos(state.explosionLightPos, state.yawDeg, state.pitchDeg, fov, w, h)
            val lCenter = if (proj != null) Offset(proj.first, proj.second) else Offset(cx, cy)
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        state.explosionLightColor.copy(alpha = 0.34f * state.explosionLightIntensity),
                        Color.Transparent
                    ),
                    center = lCenter,
                    radius = w * 0.72f
                ),
                radius = w * 0.72f,
                center = lCenter
            )
        }

        // Detailed combat entities projected from 360° yaw/pitch space
        val scopeScale = if (state.isScoped) 1.35f else 1.0f
        for (entity in state.entities) {
            val (nx, ny) = BattleEngine.entityScreenOffset(
                entity.yawDeg,
                entity.pitchDeg,
                state.yawDeg,
                state.pitchDeg,
                fov
            )
            if (nx < -1.35f || nx > 1.35f || ny < -1.35f || ny > 1.35f) continue
            val ex = cx + nx * (w * 0.52f)
            val ey = cy + ny * (h * 0.44f)
            val distScale = (2.8f / entity.distanceMeters.coerceAtLeast(1.4f)).coerceIn(0.75f, 1.35f)
            val scale = scopeScale * distScale
            val isLocked = entity.id == state.lockedEntityId
            // Extra highlight sheen when illuminated by active tactical flashlight
            val litBoost = if (flashCone > 0.1f && nx * nx + ny * ny < 0.35f) flashCone * 0.35f else 0f

            when (entity.kind) {
                EntityKind.SCOUT_DRONE -> {
                    val key = CharacterSpriteKey.forEntity(entity)
                    val bmp = spriteBitmaps[key]
                    if (bmp != null) {
                        drawEnemySprite2D(ex, ey, 56.dp.toPx() * scale, bmp, key, entity, isLocked, NeonCyan, litBoost, isBoss = false, lowEffects = state.lowEffectsMode)
                    } else {
                        drawDetailedDrone(ex, ey, 46.dp.toPx() * scale, NeonCyan, entity, isLocked, heavy = false, litBoost = litBoost)
                    }
                }
                EntityKind.HEAVY_DRONE -> {
                    val key = CharacterSpriteKey.forEntity(entity)
                    val bmp = spriteBitmaps[key]
                    if (bmp != null) {
                        drawEnemySprite2D(ex, ey, 78.dp.toPx() * scale, bmp, key, entity, isLocked, ElectricBlue, litBoost, isBoss = false, lowEffects = state.lowEffectsMode)
                    } else {
                        drawDetailedDrone(ex, ey, 60.dp.toPx() * scale, ElectricBlue, entity, isLocked, heavy = true, litBoost = litBoost)
                    }
                }
                EntityKind.BOSS_OVERLORD -> {
                    val key = CharacterSpriteKey.forEntity(entity)
                    val bmp = spriteBitmaps[key]
                    if (bmp != null) {
                        drawEnemySprite2D(ex, ey, 128.dp.toPx() * scale, bmp, key, entity, isLocked, TacticalRed, litBoost, isBoss = true, lowEffects = state.lowEffectsMode)
                    } else {
                        drawBossWarship(ex, ey, 90.dp.toPx() * scale, entity, isLocked, litBoost)
                    }
                }
                EntityKind.PRACTICE_TARGET -> drawPracticeTarget(ex, ey, 44.dp.toPx() * scale, entity, isLocked, litBoost)
                EntityKind.BOMB_UNIT -> drawBombUnit(ex, ey, 56.dp.toPx() * scale, state.bombDefuseProgress, state.isBombTargeted)
            }
        }

        // Falling & smoking destroyed wrecks
        for (d in state.dyingEntities) {
            val p = projectLocalPos(d.localPos, state.yawDeg, state.pitchDeg, fov, w, h) ?: continue
            drawDyingEntity2D(p.first, p.second, p.third * 38.dp.toPx() * scopeScale, d)
        }

        // Real thrown spinning grenades + glowing parabolic trajectory trails
        for (g in state.thrownGrenades) {
            drawThrownGrenade2D(g, state.yawDeg, state.pitchDeg, fov, w, h, scopeScale)
        }

        // Multi-layered explosions (fireball, shockwave ring, smoke puffs, radial sparks)
        for (exp in state.explosions) {
            val p = projectLocalPos(exp.localPos, state.yawDeg, state.pitchDeg, fov, w, h) ?: continue
            drawExplosion2D(p.first, p.second, p.third * scopeScale, exp)
        }

        // Crisp laser impact bursts
        for (imp in state.laserImpacts) {
            val p = projectLocalPos(imp.localPos, state.yawDeg, state.pitchDeg, fov, w, h) ?: continue
            drawLaserImpact2D(p.first, p.second, p.third * scopeScale, imp)
        }

        // Limited-TTL sparks, smoke puffs, debris shards, shield ripples & headshot stars
        if (state.particles.isNotEmpty()) {
            drawParticles2D(state.particles, state.yawDeg, state.pitchDeg, fov, w, h, scopeScale, state.lowEffectsMode)
        }

        // Layered glowing laser beam tracer
        if (state.tracerAlpha > 0.01f) {
            val start = Offset(w * 0.68f, h * 0.88f)
            val end = Offset(cx, cy - state.recoilOffset * 10f)
            drawLine(state.tracerColor.copy(alpha = state.tracerAlpha * 0.45f), start, end, 22f, StrokeCap.Round)
            drawLine(state.tracerColor.copy(alpha = state.tracerAlpha), start, end, 7.5f, StrokeCap.Round)
            drawLine(Color.White.copy(alpha = state.tracerAlpha * 0.95f), start, end, 2.8f, StrokeCap.Round)
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(Color.White.copy(alpha = state.muzzleFlashAlpha), state.tracerColor.copy(alpha = state.muzzleFlashAlpha * 0.6f), Color.Transparent),
                    center = start,
                    radius = 74f * state.muzzleFlashAlpha.coerceAtLeast(0.1f)
                ),
                radius = 74f * state.muzzleFlashAlpha.coerceAtLeast(0.1f),
                center = start
            )
        }

        drawCrosshairAndFlashes(state, w, h, cx, cy)
    }
}

/**
 * Lightweight 2D reticle, volumetric flash glow, hitmarker, scope vignette, and screen-flash overlay
 * used exclusively on top of real 3D ARCore + SceneView rendering.
 */
@Composable
fun BattleCrosshairOverlay(
    state: BattleUiState,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier.fillMaxSize()) {
        val w = size.width
        val h = size.height
        val cx = w / 2f
        val cy = h / 2f

        val flashCone = (state.flashLightIntensity + state.flashbangLightIntensity * 0.5f).coerceIn(0f, 1.3f)
        if (flashCone > 0.03f) {
            drawFlashlightOverlay(cx, cy, w, h, flashCone * 0.72f)
        }

        drawCrosshairAndFlashes(state, w, h, cx, cy)
    }
}

private fun DrawScope.drawFlashlightOverlay(
    cx: Float,
    cy: Float,
    w: Float,
    h: Float,
    intensity: Float
) {
    val alpha = intensity.coerceIn(0f, 1f)
    // Bright radial illumination pool centered on aim axis
    drawCircle(
        brush = Brush.radialGradient(
            colors = listOf(
                Color(0xFFFFFDF0).copy(alpha = 0.28f * alpha),
                Color(0xFFFFF5CC).copy(alpha = 0.14f * alpha),
                Color.Transparent
            ),
            center = Offset(cx, cy),
            radius = minOf(w, h) * (0.58f + 0.18f * alpha)
        ),
        radius = minOf(w, h) * (0.58f + 0.18f * alpha),
        center = Offset(cx, cy)
    )
    // Subtle angled beam shafts rising from bottom tactical rail into center crosshair
    val beam = Path().apply {
        moveTo(w * 0.54f, h * 0.94f)
        lineTo(w * 0.62f, h * 0.94f)
        lineTo(cx + minOf(w, h) * 0.30f, cy - minOf(w, h) * 0.22f)
        lineTo(cx - minOf(w, h) * 0.30f, cy - minOf(w, h) * 0.22f)
        close()
    }
    drawPath(
        path = beam,
        brush = Brush.verticalGradient(
            colors = listOf(
                Color(0xFFFFFBE6).copy(alpha = 0.05f * alpha),
                Color(0xFFFFFBE6).copy(alpha = 0.22f * alpha)
            )
        )
    )
}

private fun DrawScope.drawCrosshairAndFlashes(
    state: BattleUiState,
    w: Float,
    h: Float,
    cx: Float,
    cy: Float
) {
    if (state.isScoped) {
        val scopeR = minOf(w, h) * 0.42f
        drawCircle(
            color = Color.Black.copy(alpha = 0.52f),
            radius = scopeR * 2.2f,
            center = Offset(cx, cy),
            style = Stroke(width = scopeR * 2.4f)
        )
        drawCircle(color = state.activeStats.beamColor.copy(alpha = 0.85f), radius = scopeR, center = Offset(cx, cy), style = Stroke(width = 3f))
        drawLine(state.activeStats.beamColor.copy(alpha = 0.45f), Offset(cx - scopeR, cy), Offset(cx + scopeR, cy), 1.5f)
        drawLine(state.activeStats.beamColor.copy(alpha = 0.45f), Offset(cx, cy - scopeR), Offset(cx, cy + scopeR), 1.5f)
    }

    val reticleColor = when {
        state.lockedIsHeadshot -> TacticalRed
        state.lockedEntityId != null -> NeonAmber
        state.isBombTargeted -> NeonGreen
        else -> state.activeStats.beamColor
    }
    val spread = 14.dp.toPx() + state.recoilOffset * 12.dp.toPx()
    val len = 10.dp.toPx()
    drawLine(reticleColor, Offset(cx - spread - len, cy), Offset(cx - spread, cy), 3.2f, StrokeCap.Round)
    drawLine(reticleColor, Offset(cx + spread, cy), Offset(cx + spread + len, cy), 3.2f, StrokeCap.Round)
    drawLine(reticleColor, Offset(cx, cy - spread - len), Offset(cx, cy - spread), 3.2f, StrokeCap.Round)
    drawLine(reticleColor, Offset(cx, cy + spread), Offset(cx, cy + spread + len), 3.2f, StrokeCap.Round)
    drawCircle(reticleColor, radius = 3.2f, center = Offset(cx, cy))

    if (state.hitMarkerAlpha > 0.02f) {
        val hmColor = if (state.hitMarkerHeadshot) TacticalRed else Color.White
        val inner = 8.dp.toPx()
        val outer = 22.dp.toPx()
        drawLine(hmColor.copy(alpha = state.hitMarkerAlpha), Offset(cx - outer, cy - outer), Offset(cx - inner, cy - inner), 4.2f, StrokeCap.Round)
        drawLine(hmColor.copy(alpha = state.hitMarkerAlpha), Offset(cx + outer, cy - outer), Offset(cx + inner, cy - inner), 4.2f, StrokeCap.Round)
        drawLine(hmColor.copy(alpha = state.hitMarkerAlpha), Offset(cx - outer, cy + outer), Offset(cx - inner, cy + inner), 4.2f, StrokeCap.Round)
        drawLine(hmColor.copy(alpha = state.hitMarkerAlpha), Offset(cx + outer, cy + outer), Offset(cx + inner, cy + inner), 4.2f, StrokeCap.Round)
    }

    // Graphic pulsing danger vignette for approaching enemies or bomb timer <= 12s
    if (state.dangerProximityLevel > 0.1f && state.summary == null) {
        val pulseAlpha = (state.dangerProximityLevel * 0.34f).coerceIn(0f, 0.38f)
        drawRect(
            brush = Brush.radialGradient(
                colors = listOf(Color.Transparent, TacticalRed.copy(alpha = pulseAlpha)),
                center = Offset(cx, cy),
                radius = maxOf(w, h) * 0.62f
            )
        )
    }

    // Golden headshot cross-flare
    if (state.headshotFlashAlpha > 0.02f) {
        val a = state.headshotFlashAlpha
        val r = 28.dp.toPx() + (1f - a) * 26.dp.toPx()
        drawCircle(
            color = NeonAmber.copy(alpha = a * 0.68f),
            radius = r,
            center = Offset(cx, cy),
            style = Stroke(width = 4f * a + 1.5f)
        )
        if (!state.lowEffectsMode) {
            drawRect(
                brush = Brush.radialGradient(
                    colors = listOf(Color.Transparent, NeonAmber.copy(alpha = a * 0.18f)),
                    center = Offset(cx, cy),
                    radius = maxOf(w, h) * 0.72f
                )
            )
        }
    }

    // Combo surge glowing aura ring when player reaches combo >= 3
    if (state.comboSurgeAlpha > 0.02f) {
        val a = state.comboSurgeAlpha
        val ringR = minOf(w, h) * (0.28f + (1f - a) * 0.14f)
        drawCircle(
            color = ElectricBlue.copy(alpha = a * 0.45f),
            radius = ringR,
            center = Offset(cx, cy),
            style = Stroke(width = 5f * a + 1f)
        )
    }

    if (state.damageFlashAlpha > 0.01f) {
        drawRect(
            brush = Brush.radialGradient(
                colors = listOf(Color.Transparent, TacticalRed.copy(alpha = state.damageFlashAlpha * 0.65f)),
                center = Offset(cx, cy),
                radius = w * 0.85f
            )
        )
    }
    if (state.empFlashAlpha > 0.01f) {
        drawRect(color = NeonCyan.copy(alpha = state.empFlashAlpha * 0.42f))
    }
    if (state.flashbangAlpha > 0.01f) {
        drawRect(
            brush = Brush.radialGradient(
                colors = listOf(
                    Color.White.copy(alpha = (state.flashbangAlpha * 0.92f).coerceIn(0f, 0.92f)),
                    Color(0xFFFFF4D2).copy(alpha = (state.flashbangAlpha * 0.65f).coerceIn(0f, 0.72f))
                ),
                center = Offset(cx, cy),
                radius = maxOf(w, h) * 0.82f
            )
        )
    }

    // Victory / Defeat ambient screen FX overlay
    val summary = state.summary
    if (summary != null) {
        if (summary.victory) {
            drawRect(
                brush = Brush.radialGradient(
                    colors = listOf(NeonGreen.copy(alpha = 0.22f), NeonCyan.copy(alpha = 0.10f), Color.Transparent),
                    center = Offset(cx, cy),
                    radius = maxOf(w, h) * 0.75f
                )
            )
            if (!state.lowEffectsMode) {
                for (i in 0 until 14) {
                    val px = (w * ((i * 73 % 100) / 100f))
                    val py = (h * (((i * 37) % 100) / 100f))
                    val c = when (i % 3) {
                        0 -> NeonAmber
                        1 -> NeonCyan
                        else -> NeonGreen
                    }
                    drawCircle(color = c.copy(alpha = 0.55f), radius = (5 + (i % 4) * 2).toFloat(), center = Offset(px, py))
                }
            }
        } else {
            drawRect(
                brush = Brush.radialGradient(
                    colors = listOf(Color.Transparent, TacticalRed.copy(alpha = 0.36f)),
                    center = Offset(cx, cy),
                    radius = maxOf(w, h) * 0.68f
                )
            )
        }
    }
}

private fun DrawScope.drawEnemySprite2D(
    x: Float,
    y: Float,
    baseHeightPx: Float,
    bitmap: ImageBitmap,
    key: CharacterSpriteKey,
    entity: BattleEntity,
    isLocked: Boolean,
    accent: Color,
    litBoost: Float,
    isBoss: Boolean,
    lowEffects: Boolean = false
) {
    val flash = entity.hitFlashMs > 0L
    val shieldPulse = entity.shieldFlashMs > 0L
    val attackTelegraph = entity.attackFlashMs > 0L
    val stunned = entity.stunRemainingMs > 0L
    val phase = entity.bossPhase
    val rimColor = when {
        stunned -> NeonAmber
        attackTelegraph -> TacticalRed
        isBoss && phase >= 3 -> TacticalRed
        isBoss && phase == 2 -> Color(0xFFFF7A18)
        isLocked -> TacticalRed
        else -> accent
    }

    val entryScale = if (isBoss) (0.35f + 0.65f * entity.entryProgress).coerceIn(0.35f, 1.0f) else 1.0f
    val aspect = key.aspectRatio.coerceIn(0.65f, 2.35f)
    val maxWidthPx = if (isBoss) baseHeightPx * 1.45f else baseHeightPx * 1.55f
    var drawH = baseHeightPx * entryScale
    var drawW = drawH * aspect
    if (drawW > maxWidthPx * entryScale) {
        drawW = maxWidthPx * entryScale
        drawH = drawW / aspect
    }
    if (flash) {
        drawW *= 1.07f
        drawH *= 1.07f
    } else if (attackTelegraph) {
        drawW *= 1.04f
        drawH *= 1.04f
    }

    val isFlying = key == CharacterSpriteKey.SCOUT_DRONE ||
        key == CharacterSpriteKey.MINE_ORB ||
        key == CharacterSpriteKey.HEAVY_DRONE
    val bobY = if (isFlying) sin(entity.bobPhase * 2.2f) * 8f else 0f
    val cy = y + bobY
    val bankTilt = if (isFlying) (entity.driftSpeedYaw * 0.35f).coerceIn(-8f, 8f) else 0f
    val tilt = if (stunned) sin(entity.bobPhase * 12f) * 8f else bankTilt + entity.damageTiltDeg * 0.5f

    // Ground/back aura glow for readability over bright camera backgrounds
    if (!lowEffects || isBoss || isLocked) {
        val glowR = maxOf(drawW, drawH) * 0.68f
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(
                    rimColor.copy(alpha = if (isBoss) 0.42f else if (isLocked) 0.34f else 0.22f),
                    Color.Transparent
                ),
                center = Offset(x, cy),
                radius = glowR
            ),
            radius = glowR,
            center = Offset(x, cy)
        )
    }

    // Attack telegraph red warning ring before enemy fires
    if (attackTelegraph && !stunned) {
        drawCircle(
            color = TacticalRed.copy(alpha = 0.85f),
            radius = maxOf(drawW, drawH) * 0.60f,
            center = Offset(x, cy),
            style = Stroke(width = 5f)
        )
    }

    // Shield activation / hit ripple ring
    if (shieldPulse) {
        drawCircle(
            color = NeonCyan.copy(alpha = 0.9f),
            radius = maxOf(drawW, drawH) * 0.64f,
            center = Offset(x, cy),
            style = Stroke(width = 6f)
        )
    }

    // Multi-phase boss orbital rings
    if (isBoss) {
        drawCircle(rimColor.copy(alpha = 0.72f), maxOf(drawW, drawH) * 0.56f, Offset(x, cy), style = Stroke(4.5f))
        if (phase >= 2 && !lowEffects) {
            drawCircle(Color(0xFFFF7A18).copy(alpha = 0.65f), maxOf(drawW, drawH) * 0.66f, Offset(x, cy), style = Stroke(3.2f))
        }
        if (phase >= 3) {
            drawCircle(TacticalRed.copy(alpha = 0.75f), maxOf(drawW, drawH) * 0.76f, Offset(x, cy), style = Stroke(3.8f))
        }
    } else if (entity.shield > 0 && !shieldPulse) {
        drawCircle(NeonCyan.copy(alpha = 0.52f), maxOf(drawW, drawH) * 0.56f, Offset(x, cy), style = Stroke(3.4f))
    }

    val colorFilter = when {
        flash -> ColorFilter.tint(Color.White.copy(alpha = 0.72f), BlendMode.SrcAtop)
        stunned -> ColorFilter.tint(NeonAmber.copy(alpha = 0.35f), BlendMode.SrcAtop)
        litBoost > 0.1f -> ColorFilter.tint(Color(0xFFFFFBE8).copy(alpha = (litBoost * 0.5f).coerceAtMost(0.32f)), BlendMode.SrcAtop)
        else -> null
    }

    rotate(degrees = tilt, pivot = Offset(x, cy)) {
        drawImage(
            image = bitmap,
            dstOffset = IntOffset((x - drawW / 2f).roundToInt(), (cy - drawH / 2f).roundToInt()),
            dstSize = IntSize(drawW.roundToInt().coerceAtLeast(1), drawH.roundToInt().coerceAtLeast(1)),
            colorFilter = colorFilter
        )
    }

    // Crisp tactical target lock-on brackets
    if (isLocked) {
        val bw = drawW * 0.56f
        val bh = drawH * 0.54f
        drawRoundRect(
            color = TacticalRed.copy(alpha = 0.88f),
            topLeft = Offset(x - bw, cy - bh),
            size = Size(bw * 2f, bh * 2f),
            cornerRadius = CornerRadius(12f, 12f),
            style = Stroke(width = 3.2f)
        )
    }

    drawHealthAndShieldBar(
        centerX = x,
        topY = cy - drawH * 0.56f - 10f,
        barWidth = maxOf(drawW * 0.82f, if (isBoss) 150f else 78f),
        entity = entity,
        hpColor = rimColor
    )
}

private fun DrawScope.drawDetailedDrone(
    x: Float,
    y: Float,
    radius: Float,
    accent: Color,
    entity: BattleEntity,
    isLocked: Boolean,
    heavy: Boolean,
    litBoost: Float
) {
    val flash = entity.hitFlashMs > 0L
    val bodyColor = if (flash) Color.White else if (heavy) Color(0xFF142B47) else Color(0xFF0C1E36)
    val rim = when {
        entity.stunRemainingMs > 0L -> NeonAmber
        isLocked -> TacticalRed
        else -> accent
    }
    val tilt = if (entity.stunRemainingMs > 0L) sin(entity.bobPhase * 12f) * 8f else entity.damageTiltDeg

    rotate(degrees = tilt * 0.55f, pivot = Offset(x, y)) {
        // Afterburner exhaust plumes
        val exhaustY = y + radius * (if (heavy) 0.72f else 0.58f)
        if (heavy) {
            drawCircle(Color(0xFFFF7A18).copy(alpha = 0.7f), radius * 0.18f, Offset(x - radius * 0.86f, exhaustY))
            drawCircle(Color(0xFFFF7A18).copy(alpha = 0.7f), radius * 0.18f, Offset(x + radius * 0.86f, exhaustY))
        } else {
            drawCircle(accent.copy(alpha = 0.55f), radius * 0.16f, Offset(x, exhaustY))
        }

        // Rotor arms + shrouded spinning rings
        drawLine(Color(0xFF8CA5C2), Offset(x - radius * 1.25f, y - radius * 0.28f), Offset(x + radius * 1.25f, y - radius * 0.28f), if (heavy) 8f else 6f, StrokeCap.Round)
        drawCircle(rim.copy(alpha = 0.22f), radius * 0.38f, Offset(x - radius * 1.15f, y - radius * 0.30f))
        drawCircle(rim, radius * 0.38f, Offset(x - radius * 1.15f, y - radius * 0.30f), style = Stroke(3.5f))
        drawCircle(rim.copy(alpha = 0.22f), radius * 0.38f, Offset(x + radius * 1.15f, y - radius * 0.30f))
        drawCircle(rim, radius * 0.38f, Offset(x + radius * 1.15f, y - radius * 0.30f), style = Stroke(3.5f))

        // Main angular stealth armored fuselage
        val hull = Path().apply {
            moveTo(x, y - radius * 0.78f)
            lineTo(x + radius * 0.78f, y - radius * 0.18f)
            lineTo(x + radius * 0.62f, y + radius * 0.56f)
            lineTo(x + radius * 0.28f, y + radius * 0.70f)
            lineTo(x - radius * 0.28f, y + radius * 0.70f)
            lineTo(x - radius * 0.62f, y + radius * 0.56f)
            lineTo(x - radius * 0.78f, y - radius * 0.18f)
            close()
        }
        drawPath(hull, color = bodyColor)
        if (litBoost > 0f) {
            drawPath(hull, color = Color(0xFFFFFBE8).copy(alpha = litBoost.coerceAtMost(0.4f)))
        }
        drawPath(hull, color = rim, style = Stroke(width = if (heavy) 5.5f else 3.8f))

        // Twin underside blaster pods
        drawRoundRect(Color(0xFF334254), Offset(x - radius * 0.48f, y + radius * 0.38f), Size(radius * 0.18f, radius * 0.34f), CornerRadius(4f, 4f))
        drawRoundRect(Color(0xFF334254), Offset(x + radius * 0.30f, y + radius * 0.38f), Size(radius * 0.18f, radius * 0.34f), CornerRadius(4f, 4f))

        // Energy shield aura ring for shielded heavy drones
        if (heavy && entity.shield > 0) {
            drawCircle(NeonCyan.copy(alpha = 0.45f), radius * 1.05f, Offset(x, y), style = Stroke(3.2f))
        }

        // Glowing headshot optical core
        drawCircle(if (isLocked) TacticalRed else if (heavy) NeonAmber else accent, radius * 0.26f, Offset(x, y - radius * 0.06f))
        drawCircle(Color.White, radius * 0.11f, Offset(x, y - radius * 0.06f))
    }

    if (isLocked) {
        val boxS = radius * 1.38f
        drawRoundRect(
            color = TacticalRed.copy(alpha = 0.85f),
            topLeft = Offset(x - boxS, y - boxS * 0.85f),
            size = Size(boxS * 2f, boxS * 1.7f),
            cornerRadius = CornerRadius(12f, 12f),
            style = Stroke(width = 3f)
        )
    }

    drawHealthAndShieldBar(x, y - radius * 1.12f, radius * 1.55f, entity, rim)
}

private fun DrawScope.drawBossWarship(
    x: Float,
    y: Float,
    radius: Float,
    entity: BattleEntity,
    isLocked: Boolean,
    litBoost: Float
) {
    val phase = entity.bossPhase
    val phaseColor = when {
        entity.stunRemainingMs > 0L -> NeonAmber
        phase >= 3 -> TacticalRed
        phase == 2 -> Color(0xFFFF7A18)
        else -> NeonCyan
    }
    drawCircle(
        brush = Brush.radialGradient(
            colors = listOf(phaseColor.copy(alpha = 0.45f), Color.Transparent),
            center = Offset(x, y),
            radius = radius * 1.48f
        ),
        radius = radius * 1.48f,
        center = Offset(x, y)
    )
    // Quad wing struts + glowing thruster engines
    drawLine(Color(0xFF9EB4CC), Offset(x - radius * 1.45f, y), Offset(x + radius * 1.45f, y), 12f, StrokeCap.Round)
    listOf(-1.2f, -0.78f, 0.78f, 1.2f).forEach { wx ->
        drawCircle(phaseColor, radius * 0.16f, Offset(x + radius * wx, y + radius * 0.25f))
    }
    // Armored dreadnought silhouette
    val body = Path().apply {
        moveTo(x, y - radius * 0.92f)
        lineTo(x + radius * 0.96f, y - radius * 0.22f)
        lineTo(x + radius * 0.72f, y + radius * 0.68f)
        lineTo(x - radius * 0.72f, y + radius * 0.68f)
        lineTo(x - radius * 0.96f, y - radius * 0.22f)
        close()
    }
    drawPath(body, if (entity.hitFlashMs > 0L) Color.White else Color(0xFF10223D))
    if (litBoost > 0f) {
        drawPath(body, Color(0xFFFFFBE8).copy(alpha = litBoost.coerceAtMost(0.35f)))
    }
    drawPath(body, phaseColor, style = Stroke(width = 6.5f))

    // Multi-phase rotating defense rings
    drawCircle(phaseColor, radius * 0.56f, Offset(x, y), style = Stroke(4.5f))
    if (phase >= 2) drawCircle(NeonCyan, radius * 0.78f, Offset(x, y), style = Stroke(3.2f))
    if (phase >= 3) drawCircle(Color(0xFFFF7A18), radius * 1.04f, Offset(x, y), style = Stroke(3.8f))

    drawCircle(if (isLocked || phase >= 3) TacticalRed else phaseColor, radius * 0.26f, Offset(x, y))
    drawCircle(Color.White, radius * 0.11f, Offset(x, y))
    drawHealthAndShieldBar(x, y - radius * 1.28f, radius * 2.15f, entity, phaseColor)
}

private fun DrawScope.drawPracticeTarget(
    x: Float,
    y: Float,
    radius: Float,
    entity: BattleEntity,
    isLocked: Boolean,
    litBoost: Float
) {
    val ringColor = if (isLocked) TacticalRed else NeonCyan
    drawCircle(Color(0xFF1E293B), radius * 1.04f, Offset(x, y))
    if (litBoost > 0f) drawCircle(Color.White.copy(alpha = litBoost.coerceAtMost(0.3f)), radius * 1.04f, Offset(x, y))
    drawCircle(ringColor, radius, Offset(x, y), style = Stroke(4.5f))
    drawCircle(ElectricBlue, radius * 0.65f, Offset(x, y), style = Stroke(3.8f))
    drawCircle(if (entity.hitFlashMs > 0L) Color.White else TacticalRed, radius * 0.30f, Offset(x, y))
    drawCircle(Color.White, radius * 0.10f, Offset(x, y))
    if (entity.stunRemainingMs > 0L) drawCircle(NeonAmber, radius * 1.15f, Offset(x, y), style = Stroke(3.2f))
}

private fun DrawScope.drawBombUnit(
    x: Float,
    y: Float,
    radius: Float,
    defuseProgress: Float,
    isTargeted: Boolean
) {
    val ringColor = if (isTargeted) NeonGreen else TacticalRed
    drawCircle(
        brush = Brush.radialGradient(colors = listOf(ringColor.copy(alpha = 0.42f), Color.Transparent), center = Offset(x, y), radius = radius * 1.55f),
        radius = radius * 1.55f,
        center = Offset(x, y)
    )
    drawLine(Color(0xFF9EB4CC), Offset(x + radius * 0.55f, y - radius * 0.4f), Offset(x + radius * 0.55f, y - radius * 1.15f), 4f, StrokeCap.Round)
    drawCircle(ringColor, radius * 0.14f, Offset(x + radius * 0.55f, y - radius * 1.15f))
    drawRoundRect(Color(0xFF0A192D), Offset(x - radius * 0.88f, y - radius * 0.56f), Size(radius * 1.76f, radius * 1.12f), CornerRadius(14f, 14f))
    drawRoundRect(ringColor, Offset(x - radius * 0.88f, y - radius * 0.56f), Size(radius * 1.76f, radius * 1.12f), CornerRadius(14f, 14f), style = Stroke(4.5f))
    drawCircle(ringColor, radius * 0.22f, Offset(x, y))
    if (defuseProgress > 0f) {
        drawArc(NeonGreen, -90f, 360f * defuseProgress, false, Offset(x - radius * 1.15f, y - radius * 1.15f), Size(radius * 2.3f, radius * 2.3f), style = Stroke(8f, cap = StrokeCap.Round))
    }
}

private fun DrawScope.drawThrownGrenade2D(
    g: ThrownGrenade,
    camYaw: Float,
    camPitch: Float,
    fov: Float,
    w: Float,
    h: Float,
    scopeScale: Float
) {
    val accent = when (g.type) {
        ThrowableType.FRAG -> Color(0xFFFF7A18)
        ThrowableType.FLASH -> Color.White
        ThrowableType.EMP -> NeonCyan
    }
    // Glowing parabolic trail
    val pts = g.trail.mapNotNull { projectLocalPos(it, camYaw, camPitch, fov, w, h) }
    for (i in 0 until pts.size - 1) {
        val alpha = ((i + 1).toFloat() / pts.size) * 0.72f
        drawLine(
            color = accent.copy(alpha = alpha),
            start = Offset(pts[i].first, pts[i].second),
            end = Offset(pts[i + 1].first, pts[i + 1].second),
            strokeWidth = (2.5f + alpha * 5.5f) * scopeScale,
            cap = StrokeCap.Round
        )
    }

    val cur = projectLocalPos(g.localPos, camYaw, camPitch, fov, w, h) ?: return
    val r = (14.dp.toPx() * cur.third * scopeScale).coerceIn(8f, 36f)
    val bodyColor = when (g.type) {
        ThrowableType.FRAG -> Color(0xFF3E4E3C)
        ThrowableType.FLASH -> Color(0xFF9EB4CC)
        ThrowableType.EMP -> Color(0xFF182F4F)
    }
    rotate(degrees = g.rotZ, pivot = Offset(cur.first, cur.second)) {
        drawRoundRect(
            color = bodyColor,
            topLeft = Offset(cur.first - r * 0.65f, cur.second - r),
            size = Size(r * 1.3f, r * 2f),
            cornerRadius = CornerRadius(r * 0.4f, r * 0.4f)
        )
        drawLine(accent, Offset(cur.first - r * 0.65f, cur.second), Offset(cur.first + r * 0.65f, cur.second), 4f, StrokeCap.Round)
        drawCircle(if (g.fuseRemainingMs < 400L) TacticalRed else accent, r * 0.28f, Offset(cur.first, cur.second - r * 0.95f))
    }
}

private fun DrawScope.drawExplosion2D(
    x: Float,
    y: Float,
    scale: Float,
    exp: ActiveExplosion
) {
    val p = exp.progress
    val inv = (1f - p).coerceIn(0f, 1f)
    val maxR = (exp.maxRadiusMeters * 64.dp.toPx() * scale)
    val curR = maxR * sqrt(p.toDouble()).toFloat()

    val (coreColor, outerColor, waveColor) = when (exp.type) {
        ThrowableType.FLASH -> Triple(Color.White, Color(0xFFFFF4C2), NeonAmber)
        ThrowableType.EMP -> Triple(Color.White, NeonCyan, ElectricBlue)
        ThrowableType.FRAG -> Triple(Color(0xFFFFF8D6), Color(0xFFFF7A18), NeonAmber)
        null -> Triple(Color.White, Color(0xFFFF7A18), TacticalRed)
    }

    // Smoke cloud layer
    for (i in 0 until 5) {
        val ang = exp.seed + i * 1.25f
        val sx = x + cos(ang) * curR * 0.38f
        val sy = y + sin(ang) * curR * 0.38f - p * 44f
        drawCircle(
            color = (if (exp.type == ThrowableType.EMP) ElectricBlue else Color(0xFF282E38)).copy(alpha = 0.48f * inv),
            radius = curR * 0.42f + 14f,
            center = Offset(sx, sy)
        )
    }
    // Fireball burst
    if (p < 0.72f) {
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(coreColor.copy(alpha = inv), outerColor.copy(alpha = inv * 0.78f), Color.Transparent),
                center = Offset(x, y),
                radius = curR * 0.95f + 12f
            ),
            radius = curR * 0.95f + 12f,
            center = Offset(x, y)
        )
    }
    // Shockwave ring
    drawCircle(color = waveColor.copy(alpha = inv * 0.92f), radius = curR * 1.1f + 8f, center = Offset(x, y), style = Stroke(width = (10f * inv).coerceAtLeast(1.5f)))
    // Flying sparks
    for (i in 0 until 10) {
        val ang = exp.seed * 2f + i * 0.628f
        val inner = curR * 0.55f
        val outer = curR * 1.25f
        drawLine(
            color = coreColor.copy(alpha = inv),
            start = Offset(x + cos(ang) * inner, y + sin(ang) * inner),
            end = Offset(x + cos(ang) * outer, y + sin(ang) * outer),
            strokeWidth = 3.2f,
            cap = StrokeCap.Round
        )
    }
}

private fun DrawScope.drawDyingEntity2D(x: Float, y: Float, sizePx: Float, d: DyingEntity) {
    val inv = (1f - d.progress).coerceIn(0f, 1f)
    rotate(degrees = d.spinDeg, pivot = Offset(x, y)) {
        drawRoundRect(Color(0xFF142238).copy(alpha = inv), Offset(x - sizePx * 0.55f, y - sizePx * 0.35f), Size(sizePx * 1.1f, sizePx * 0.7f), CornerRadius(8f, 8f))
        drawCircle(Color(0xFFFF7A18).copy(alpha = inv), sizePx * 0.28f, Offset(x, y - sizePx * 0.1f))
    }
    drawCircle(Color(0xFF282E38).copy(alpha = inv * 0.65f), sizePx * 0.45f, Offset(x, y - sizePx * 0.6f))
}

private fun DrawScope.drawLaserImpact2D(x: Float, y: Float, scale: Float, imp: LaserImpactFx) {
    val p = imp.progress
    val inv = (1f - p).coerceIn(0f, 1f)
    val len = (10f + p * 38f) * scale
    drawCircle(Color.White.copy(alpha = inv), (10f * inv * scale).coerceAtLeast(2f), Offset(x, y))
    for (i in 0 until 6) {
        val a = i * 1.047f + imp.id * 0.4f
        drawLine(
            color = imp.color.copy(alpha = inv),
            start = Offset(x, y),
            end = Offset(x + cos(a) * len, y + sin(a) * len),
            strokeWidth = 3f,
            cap = StrokeCap.Round
        )
    }
}

private fun DrawScope.drawParticles2D(
    particles: List<BattleParticle>,
    camYaw: Float,
    camPitch: Float,
    fov: Float,
    w: Float,
    h: Float,
    scopeScale: Float,
    lowEffects: Boolean
) {
    val cap = if (lowEffects) 14 else 40
    for (pt in particles.takeLast(cap)) {
        val p = projectLocalPos(pt.localPos, camYaw, camPitch, fov, w, h) ?: continue
        val inv = (1f - pt.progress).coerceIn(0f, 1f)
        val r = (pt.sizeMeters * 135f * p.third * scopeScale).coerceIn(2.5f, 44f)
        when (pt.kind) {
            ParticleKind.SPARK -> drawCircle(
                color = pt.color.copy(alpha = inv),
                radius = r * inv.coerceAtLeast(0.25f),
                center = Offset(p.first, p.second)
            )
            ParticleKind.SMOKE -> drawCircle(
                color = pt.color.copy(alpha = inv * 0.48f),
                radius = r * (0.85f + pt.progress * 0.9f),
                center = Offset(p.first, p.second)
            )
            ParticleKind.DEBRIS -> rotate(degrees = pt.ageMs * 0.5f, pivot = Offset(p.first, p.second)) {
                drawRoundRect(
                    color = pt.color.copy(alpha = inv),
                    topLeft = Offset(p.first - r * 0.7f, p.second - r * 0.45f),
                    size = Size(r * 1.4f, r * 0.9f),
                    cornerRadius = CornerRadius(3f, 3f)
                )
            }
            ParticleKind.SHIELD_PULSE -> drawCircle(
                color = NeonCyan.copy(alpha = inv * 0.85f),
                radius = r * (0.7f + pt.progress * 0.8f),
                center = Offset(p.first, p.second),
                style = Stroke(width = (3.5f * inv).coerceAtLeast(1.2f))
            )
            ParticleKind.GOLD_STAR -> drawCircle(
                color = NeonAmber.copy(alpha = inv),
                radius = r * 1.15f * inv.coerceAtLeast(0.3f),
                center = Offset(p.first, p.second)
            )
        }
    }
}

private fun DrawScope.drawHealthAndShieldBar(
    centerX: Float,
    topY: Float,
    barWidth: Float,
    entity: BattleEntity,
    hpColor: Color
) {
    val left = centerX - barWidth / 2f
    val hpRatio = (entity.hp.toFloat() / entity.maxHp.coerceAtLeast(1)).coerceIn(0f, 1f)
    drawRoundRect(Color.Black.copy(alpha = 0.65f), Offset(left, topY), Size(barWidth, 9f), CornerRadius(5f, 5f))
    drawRoundRect(hpColor, Offset(left, topY), Size(barWidth * hpRatio, 9f), CornerRadius(5f, 5f))
    if (entity.maxShield > 0 && entity.shield > 0) {
        val shRatio = (entity.shield.toFloat() / entity.maxShield).coerceIn(0f, 1f)
        drawRoundRect(NeonCyan, Offset(left, topY - 10f), Size(barWidth * shRatio, 6f), CornerRadius(4f, 4f))
    }
}

@Composable
fun TacticalRadar(
    state: BattleUiState,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier) {
        val r = size.minDimension / 2f
        val center = Offset(size.width / 2f, size.height / 2f)

        drawCircle(color = Color(0xAA061428), radius = r, center = center)
        drawCircle(color = NeonCyan.copy(alpha = 0.65f), radius = r, center = center, style = Stroke(2.5f))
        drawCircle(color = ElectricBlue.copy(alpha = 0.35f), radius = r * 0.55f, center = center, style = Stroke(1.5f))

        val fovHalf = 30.0 * PI / 180.0
        val leftX = center.x - (sin(fovHalf) * r).toFloat()
        val leftY = center.y - (cos(fovHalf) * r).toFloat()
        val rightX = center.x + (sin(fovHalf) * r).toFloat()
        val rightY = center.y - (cos(fovHalf) * r).toFloat()
        val cone = Path().apply {
            moveTo(center.x, center.y)
            lineTo(leftX, leftY)
            lineTo(rightX, rightY)
            close()
        }
        drawPath(cone, color = NeonCyan.copy(alpha = 0.16f))

        for (e in state.entities) {
            val (dx, dy) = BattleEngine.radarDotOffset(e.yawDeg, state.yawDeg, r * 0.78f)
            val color = when (e.kind) {
                EntityKind.BOMB_UNIT -> NeonAmber
                EntityKind.BOSS_OVERLORD -> if (e.bossPhase >= 3) TacticalRed else Color(0xFFFF7A18)
                EntityKind.HEAVY_DRONE -> ElectricBlue
                else -> TacticalRed
            }
            val dotR = if (e.kind == EntityKind.BOSS_OVERLORD || e.kind == EntityKind.BOMB_UNIT) 6f else 4.2f
            drawCircle(color = color, radius = dotR, center = Offset(center.x + dx, center.y + dy))
        }
        // Show active thrown grenades on radar!
        for (g in state.thrownGrenades) {
            val gYaw = Math.toDegrees(atan2(g.localPos.x.toDouble(), -g.localPos.z.toDouble())).toFloat()
            val (gx, gy) = BattleEngine.radarDotOffset(gYaw, state.yawDeg, r * 0.55f)
            drawCircle(color = NeonAmber, radius = 3.5f, center = Offset(center.x + gx, center.y + gy))
        }
        drawCircle(color = NeonCyan, radius = 4f, center = center)
    }
}
