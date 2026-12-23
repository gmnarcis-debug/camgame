package com.example.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import com.example.game.BattleEngine
import com.example.game.BattleEntity
import com.example.game.BattleUiState
import com.example.game.EntityKind
import com.example.ui.theme.ElectricBlue
import com.example.ui.theme.NeonAmber
import com.example.ui.theme.NeonCyan
import com.example.ui.theme.NeonGreen
import com.example.ui.theme.TacticalRed
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

@Composable
fun BattleWorldCanvas(
    state: BattleUiState,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier.fillMaxSize()) {
        val w = size.width
        val h = size.height
        val cx = w / 2f
        val cy = h / 2f
        val fov = if (state.isScoped) 36f else 66f

        // Draw entities projected from 360° yaw/pitch space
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
            val scale = (if (state.isScoped) 1.35f else 1.0f)
            val isLocked = entity.id == state.lockedEntityId

            when (entity.kind) {
                EntityKind.SCOUT_DRONE -> drawDrone(ex, ey, 46.dp.toPx() * scale, NeonCyan, entity, isLocked)
                EntityKind.HEAVY_DRONE -> drawDrone(ex, ey, 58.dp.toPx() * scale, ElectricBlue, entity, isLocked, heavy = true)
                EntityKind.BOSS_OVERLORD -> drawBossDrone(ex, ey, 88.dp.toPx() * scale, entity, isLocked)
                EntityKind.PRACTICE_TARGET -> drawPracticeTarget(ex, ey, 44.dp.toPx() * scale, entity, isLocked)
                EntityKind.BOMB_UNIT -> drawBombUnit(ex, ey, 56.dp.toPx() * scale, state.bombDefuseProgress, state.isBombTargeted)
            }
        }

        // Laser beam tracer effect firing from bottom blaster position toward reticle
        if (state.tracerAlpha > 0.01f) {
            val start = Offset(w * 0.68f, h * 0.88f)
            val end = Offset(cx, cy - state.recoilOffset * 10f)
            drawLine(
                color = state.tracerColor.copy(alpha = state.tracerAlpha * 0.45f),
                start = start,
                end = end,
                strokeWidth = 20f,
                cap = StrokeCap.Round
            )
            drawLine(
                color = state.tracerColor.copy(alpha = state.tracerAlpha),
                start = start,
                end = end,
                strokeWidth = 7f,
                cap = StrokeCap.Round
            )
            drawLine(
                color = Color.White.copy(alpha = state.tracerAlpha * 0.9f),
                start = start,
                end = end,
                strokeWidth = 2.5f,
                cap = StrokeCap.Round
            )
            drawCircle(
                color = state.tracerColor.copy(alpha = state.muzzleFlashAlpha),
                radius = 48f * state.muzzleFlashAlpha,
                center = start
            )
        }

        // ADS Scope Vignette overlay when zoomed in
        if (state.isScoped) {
            val scopeR = minOf(w, h) * 0.42f
            drawCircle(
                color = Color.Black.copy(alpha = 0.52f),
                radius = scopeR * 2.2f,
                center = Offset(cx, cy),
                style = Stroke(width = scopeR * 2.4f)
            )
            drawCircle(
                color = state.activeStats.beamColor.copy(alpha = 0.85f),
                radius = scopeR,
                center = Offset(cx, cy),
                style = Stroke(width = 3f)
            )
            drawLine(
                color = state.activeStats.beamColor.copy(alpha = 0.45f),
                start = Offset(cx - scopeR, cy),
                end = Offset(cx + scopeR, cy),
                strokeWidth = 1.5f
            )
            drawLine(
                color = state.activeStats.beamColor.copy(alpha = 0.45f),
                start = Offset(cx, cy - scopeR),
                end = Offset(cx, cy + scopeR),
                strokeWidth = 1.5f
            )
        }

        // Dynamic Tactical Crosshair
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

        // Hitmarker X flash
        if (state.hitMarkerAlpha > 0.02f) {
            val hmColor = if (state.hitMarkerHeadshot) TacticalRed else Color.White
            val inner = 8.dp.toPx()
            val outer = 20.dp.toPx()
            drawLine(hmColor.copy(alpha = state.hitMarkerAlpha), Offset(cx - outer, cy - outer), Offset(cx - inner, cy - inner), 4f, StrokeCap.Round)
            drawLine(hmColor.copy(alpha = state.hitMarkerAlpha), Offset(cx + outer, cy - outer), Offset(cx + inner, cy - inner), 4f, StrokeCap.Round)
            drawLine(hmColor.copy(alpha = state.hitMarkerAlpha), Offset(cx - outer, cy + outer), Offset(cx - inner, cy + inner), 4f, StrokeCap.Round)
            drawLine(hmColor.copy(alpha = state.hitMarkerAlpha), Offset(cx + outer, cy + outer), Offset(cx + inner, cy + inner), 4f, StrokeCap.Round)
        }

        // Screen-space tactical flashes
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
            drawRect(color = NeonCyan.copy(alpha = state.empFlashAlpha * 0.35f))
        }
        if (state.flashbangAlpha > 0.01f) {
            drawRect(color = Color.White.copy(alpha = state.flashbangAlpha * 0.52f))
        }
    }
}

private fun DrawScope.drawDrone(
    x: Float,
    y: Float,
    radius: Float,
    accent: Color,
    entity: BattleEntity,
    isLocked: Boolean,
    heavy: Boolean = false
) {
    val flash = entity.hitFlashMs > 0L
    val bodyColor = if (flash) Color.White else Color(0xFF0A1B33)
    val rim = when {
        entity.stunRemainingMs > 0L -> NeonAmber
        isLocked -> TacticalRed
        else -> accent
    }

    // Rotor arms
    drawLine(rim.copy(alpha = 0.7f), Offset(x - radius * 1.15f, y - radius * 0.3f), Offset(x + radius * 1.15f, y - radius * 0.3f), 6f, StrokeCap.Round)
    drawCircle(rim.copy(alpha = 0.32f), radius * 0.36f, Offset(x - radius * 1.08f, y - radius * 0.32f), style = Stroke(3f))
    drawCircle(rim.copy(alpha = 0.32f), radius * 0.36f, Offset(x + radius * 1.08f, y - radius * 0.32f), style = Stroke(3f))

    // Main armored hexagon-like hull
    val hull = Path().apply {
        moveTo(x, y - radius * 0.72f)
        lineTo(x + radius * 0.76f, y - radius * 0.16f)
        lineTo(x + radius * 0.52f, y + radius * 0.62f)
        lineTo(x - radius * 0.52f, y + radius * 0.62f)
        lineTo(x - radius * 0.76f, y - radius * 0.16f)
        close()
    }
    drawPath(hull, color = bodyColor)
    drawPath(hull, color = rim, style = Stroke(width = if (heavy) 5f else 3.5f))

    // Glowing sensor eye (headshot weak spot!)
    drawCircle(color = if (isLocked) TacticalRed else accent, radius = radius * 0.25f, center = Offset(x, y - radius * 0.08f))
    drawCircle(color = Color.White, radius = radius * 0.1f, center = Offset(x, y - radius * 0.08f))

    // AR Bounding Box lock indicator
    if (isLocked) {
        val boxS = radius * 1.32f
        drawRoundRect(
            color = TacticalRed.copy(alpha = 0.85f),
            topLeft = Offset(x - boxS, y - boxS * 0.85f),
            size = Size(boxS * 2f, boxS * 1.7f),
            cornerRadius = CornerRadius(12f, 12f),
            style = Stroke(width = 3f)
        )
    }

    drawHealthAndShieldBar(x, y - radius * 1.08f, radius * 1.5f, entity, rim)
}

private fun DrawScope.drawBossDrone(
    x: Float,
    y: Float,
    radius: Float,
    entity: BattleEntity,
    isLocked: Boolean
) {
    val rim = if (entity.stunRemainingMs > 0L) NeonAmber else TacticalRed
    // Outer menace aura
    drawCircle(
        brush = Brush.radialGradient(
            colors = listOf(rim.copy(alpha = 0.35f), Color.Transparent),
            center = Offset(x, y),
            radius = radius * 1.3f
        ),
        radius = radius * 1.3f,
        center = Offset(x, y)
    )
    // Wing pods
    drawLine(NeonCyan, Offset(x - radius * 1.28f, y), Offset(x + radius * 1.28f, y), 10f, StrokeCap.Round)
    drawCircle(Color(0xFF10203A), radius * 0.85f, Offset(x, y))
    drawCircle(rim, radius * 0.85f, Offset(x, y), style = Stroke(6f))
    drawCircle(if (entity.hitFlashMs > 0L) Color.White else NeonCyan, radius * 0.42f, Offset(x, y), style = Stroke(4f))
    drawCircle(TacticalRed, radius * 0.24f, Offset(x, y))
    drawCircle(Color.White, radius * 0.1f, Offset(x, y))

    if (isLocked) {
        drawCircle(TacticalRed, radius * 1.15f, Offset(x, y), style = Stroke(3.5f))
    }
    drawHealthAndShieldBar(x, y - radius * 1.2f, radius * 2.1f, entity, TacticalRed)
}

private fun DrawScope.drawPracticeTarget(
    x: Float,
    y: Float,
    radius: Float,
    entity: BattleEntity,
    isLocked: Boolean
) {
    val ringColor = if (isLocked) TacticalRed else NeonCyan
    drawCircle(color = ringColor.copy(alpha = 0.16f), radius = radius, center = Offset(x, y))
    drawCircle(color = ringColor, radius = radius, center = Offset(x, y), style = Stroke(4f))
    drawCircle(color = ElectricBlue, radius = radius * 0.65f, center = Offset(x, y), style = Stroke(3.5f))
    drawCircle(color = TacticalRed, radius = radius * 0.30f, center = Offset(x, y))
    drawCircle(color = Color.White, radius = radius * 0.10f, center = Offset(x, y))
    if (entity.stunRemainingMs > 0L) {
        drawCircle(color = NeonAmber, radius = radius * 1.12f, center = Offset(x, y), style = Stroke(3f))
    }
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
        brush = Brush.radialGradient(
            colors = listOf(ringColor.copy(alpha = 0.36f), Color.Transparent),
            center = Offset(x, y),
            radius = radius * 1.45f
        ),
        radius = radius * 1.45f,
        center = Offset(x, y)
    )
    drawRoundRect(
        color = Color(0xFF0A192D),
        topLeft = Offset(x - radius * 0.85f, y - radius * 0.56f),
        size = Size(radius * 1.7f, radius * 1.12f),
        cornerRadius = CornerRadius(14f, 14f)
    )
    drawRoundRect(
        color = ringColor,
        topLeft = Offset(x - radius * 0.85f, y - radius * 0.56f),
        size = Size(radius * 1.7f, radius * 1.12f),
        cornerRadius = CornerRadius(14f, 14f),
        style = Stroke(4.5f)
    )
    drawCircle(color = ringColor, radius = radius * 0.22f, center = Offset(x, y))
    if (defuseProgress > 0f) {
        drawArc(
            color = NeonGreen,
            startAngle = -90f,
            sweepAngle = 360f * defuseProgress,
            useCenter = false,
            topLeft = Offset(x - radius * 1.1f, y - radius * 1.1f),
            size = Size(radius * 2.2f, radius * 2.2f),
            style = Stroke(8f, cap = StrokeCap.Round)
        )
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
    drawRoundRect(
        color = Color.Black.copy(alpha = 0.6f),
        topLeft = Offset(left, topY),
        size = Size(barWidth, 9f),
        cornerRadius = CornerRadius(5f, 5f)
    )
    drawRoundRect(
        color = hpColor,
        topLeft = Offset(left, topY),
        size = Size(barWidth * hpRatio, 9f),
        cornerRadius = CornerRadius(5f, 5f)
    )
    if (entity.maxShield > 0 && entity.shield > 0) {
        val shRatio = (entity.shield.toFloat() / entity.maxShield).coerceIn(0f, 1f)
        drawRoundRect(
            color = NeonCyan,
            topLeft = Offset(left, topY - 10f),
            size = Size(barWidth * shRatio, 6f),
            cornerRadius = CornerRadius(4f, 4f)
        )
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

        // FOV cone facing upward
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

        // Enemy & bomb blips
        for (e in state.entities) {
            val (dx, dy) = BattleEngine.radarDotOffset(e.yawDeg, state.yawDeg, r * 0.78f)
            val color = when (e.kind) {
                EntityKind.BOMB_UNIT -> NeonAmber
                EntityKind.BOSS_OVERLORD -> TacticalRed
                EntityKind.HEAVY_DRONE -> ElectricBlue
                else -> TacticalRed
            }
            val dotR = if (e.kind == EntityKind.BOSS_OVERLORD || e.kind == EntityKind.BOMB_UNIT) 6f else 4.2f
            drawCircle(color = color, radius = dotR, center = Offset(center.x + dx, center.y + dy))
        }
        // Player dot
        drawCircle(color = NeonCyan, radius = 4f, center = center)
    }
}

/**
 * Lightweight 2D reticle, hitmarker, scope vignette, and screen-flash overlay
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

        if (state.isScoped) {
            val scopeR = minOf(w, h) * 0.42f
            drawCircle(
                color = Color.Black.copy(alpha = 0.52f),
                radius = scopeR * 2.2f,
                center = Offset(cx, cy),
                style = Stroke(width = scopeR * 2.4f)
            )
            drawCircle(
                color = state.activeStats.beamColor.copy(alpha = 0.85f),
                radius = scopeR,
                center = Offset(cx, cy),
                style = Stroke(width = 3f)
            )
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
            val outer = 20.dp.toPx()
            drawLine(hmColor.copy(alpha = state.hitMarkerAlpha), Offset(cx - outer, cy - outer), Offset(cx - inner, cy - inner), 4f, StrokeCap.Round)
            drawLine(hmColor.copy(alpha = state.hitMarkerAlpha), Offset(cx + outer, cy - outer), Offset(cx + inner, cy - inner), 4f, StrokeCap.Round)
            drawLine(hmColor.copy(alpha = state.hitMarkerAlpha), Offset(cx - outer, cy + outer), Offset(cx - inner, cy + inner), 4f, StrokeCap.Round)
            drawLine(hmColor.copy(alpha = state.hitMarkerAlpha), Offset(cx + outer, cy + outer), Offset(cx + inner, cy + inner), 4f, StrokeCap.Round)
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
            drawRect(color = NeonCyan.copy(alpha = state.empFlashAlpha * 0.35f))
        }
        if (state.flashbangAlpha > 0.01f) {
            drawRect(color = Color.White.copy(alpha = state.flashbangAlpha * 0.52f))
        }
    }
}
