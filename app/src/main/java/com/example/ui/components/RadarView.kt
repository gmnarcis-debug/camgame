package com.example.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.game.radar.RadarDebugReport
import com.example.game.radar.RadarMarkerKind
import com.example.ui.theme.CyberVoid
import com.example.ui.theme.ElectricBlue
import com.example.ui.theme.NeonAmber
import com.example.ui.theme.NeonCyan
import com.example.ui.theme.NeonGreen
import com.example.ui.theme.TacticalRed
import com.example.ui.theme.TextPrimary
import java.util.Locale
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * Shared high-DPI-safe circular radar renderer using dp-scaled markers and radial
 * clamping so players and enemies are never clipped by CircleShape or rendered as
 * sub-millimeter pixel specks on high-density displays.
 */
@Composable
fun RadarCanvasView(
    report: RadarDebugReport,
    modifier: Modifier = Modifier,
    fovHalfAngleDeg: Float = 36f
) {
    Canvas(
        modifier = modifier
            .clip(CircleShape)
            .background(CyberVoid.copy(alpha = 0.82f))
            .border(1.5.dp, NeonCyan.copy(alpha = 0.72f), CircleShape)
    ) {
        val center = Offset(size.width / 2f, size.height / 2f)
        val outerR = (size.minDimension / 2f) - 2.dp.toPx()

        // Inner range rings & subtle crosshair axes
        drawCircle(
            color = ElectricBlue.copy(alpha = 0.30f),
            radius = outerR * 0.5f,
            center = center,
            style = Stroke(width = 1.dp.toPx())
        )
        drawLine(
            color = NeonCyan.copy(alpha = 0.16f),
            start = Offset(center.x - outerR, center.y),
            end = Offset(center.x + outerR, center.y),
            strokeWidth = 0.8.dp.toPx()
        )
        drawLine(
            color = NeonCyan.copy(alpha = 0.16f),
            start = Offset(center.x, center.y - outerR),
            end = Offset(center.x, center.y + outerR),
            strokeWidth = 0.8.dp.toPx()
        )

        // Forward FOV cone (always points UP = player's real facing direction)
        val fovRad = fovHalfAngleDeg.toDouble() * PI / 180.0
        val cone = Path().apply {
            moveTo(center.x, center.y)
            lineTo(center.x - (sin(fovRad) * outerR).toFloat(), center.y - (cos(fovRad) * outerR).toFloat())
            lineTo(center.x + (sin(fovRad) * outerR).toFloat(), center.y - (cos(fovRad) * outerR).toFloat())
            close()
        }
        drawPath(cone, color = NeonCyan.copy(alpha = 0.15f))

        // Draw real markers using dp-scaled radii and safe circular inner radius.
        for (m in report.markers) {
            val dotRadiusPx = when (m.kind) {
                RadarMarkerKind.BOSS -> 5.2.dp.toPx()
                RadarMarkerKind.BOMB -> 4.6.dp.toPx()
                RadarMarkerKind.TEAMMATE, RadarMarkerKind.RIVAL -> 4.2.dp.toPx()
                RadarMarkerKind.HEAVY_ENEMY -> 3.8.dp.toPx()
                RadarMarkerKind.ENEMY -> 3.2.dp.toPx()
                RadarMarkerKind.GRENADE -> 2.4.dp.toPx()
            }
            val color = when {
                m.isDisconnected -> NeonAmber.copy(alpha = 0.55f)
                m.isDowned -> NeonAmber
                m.kind == RadarMarkerKind.TEAMMATE -> NeonGreen
                m.kind == RadarMarkerKind.RIVAL -> TacticalRed
                m.kind == RadarMarkerKind.BOSS -> Color(0xFFFF6D00)
                m.kind == RadarMarkerKind.HEAVY_ENEMY -> ElectricBlue
                m.kind == RadarMarkerKind.BOMB -> NeonAmber
                m.kind == RadarMarkerKind.GRENADE -> NeonAmber
                else -> TacticalRed
            }

            // Guarantee the entire dot fits strictly inside the clipped circle.
            val usableR = (outerR - dotRadiusPx - 1.dp.toPx()).coerceAtLeast(1f)
            val pos = Offset(
                x = center.x + m.normX * usableR,
                y = center.y + m.normY * usableR
            )

            // Draw Boss / edge-clamped / stale halo rings for clear distinction.
            if (m.kind == RadarMarkerKind.BOSS) {
                drawCircle(
                    color = Color.White,
                    radius = dotRadiusPx + 1.4.dp.toPx(),
                    center = pos,
                    style = Stroke(width = 1.4.dp.toPx())
                )
            } else if (m.clampedToEdge || m.isStale || m.isDisconnected) {
                drawCircle(
                    color = if (m.isStale || m.isDisconnected) NeonAmber else Color.White.copy(alpha = 0.85f),
                    radius = dotRadiusPx + 1.dp.toPx(),
                    center = pos,
                    style = Stroke(width = 1.dp.toPx())
                )
            }

            drawCircle(
                color = if (m.isStale) color.copy(alpha = 0.65f) else color,
                radius = dotRadiusPx,
                center = pos
            )
        }

        // Draw local player heading arrow/triangle at exact center pointing UP.
        val triH = 5.dp.toPx()
        val triW = 3.8.dp.toPx()
        val playerArrow = Path().apply {
            moveTo(center.x, center.y - triH)
            lineTo(center.x + triW, center.y + triH * 0.65f)
            lineTo(center.x, center.y + triH * 0.2f)
            lineTo(center.x - triW, center.y + triH * 0.65f)
            close()
        }
        drawPath(playerArrow, color = NeonCyan)
        drawPath(playerArrow, color = Color.White, style = Stroke(width = 0.7.dp.toPx()))
    }
}

/**
 * Temporary toggleable Radar Debug panel displaying exact received player/enemy counts,
 * coordinates, drawn marker count, and explicit exclusion reasons.
 */
@Composable
fun RadarDebugPanel(
    report: RadarDebugReport,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(Color(0xDC050B14))
            .border(1.dp, NeonCyan.copy(alpha = 0.65f), RoundedCornerShape(10.dp))
            .padding(horizontal = 10.dp, vertical = 6.dp)
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = String.format(
                    Locale.US,
                    "RADAR DBG | players=%d enemies=%d drawn=%d range=%.1fm yaw=%.1f°",
                    report.receivedPlayersCount,
                    report.aliveEnemiesCount,
                    report.drawnMarkersCount,
                    report.maxRangeMeters,
                    report.localYawDeg
                ),
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp, fontWeight = FontWeight.Bold),
                color = NeonCyan
            )
            Text(
                text = String.format(
                    Locale.US,
                    "selfPos=(%.2f, %.2f, %.2f)",
                    report.localPos.x,
                    report.localPos.y,
                    report.localPos.z
                ),
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                color = TextPrimary
            )
            if (report.otherPlayerCoords.isNotEmpty()) {
                Text(
                    text = "others: " + report.otherPlayerCoords.take(3).joinToString(" | "),
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp),
                    color = NeonGreen
                )
            }
            if (report.enemyCoords.isNotEmpty()) {
                Text(
                    text = "enemies: " + report.enemyCoords.take(4).joinToString(" | "),
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp),
                    color = NeonAmber
                )
            }
            if (report.exclusions.isNotEmpty()) {
                Text(
                    text = "excluded: " + report.exclusions.take(4).joinToString(" | ") { "${it.id}:${it.reason}" },
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp),
                    color = TacticalRed
                )
            } else {
                Text(
                    text = "excluded: none",
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp),
                    color = NeonGreen
                )
            }
        }
    }
}
