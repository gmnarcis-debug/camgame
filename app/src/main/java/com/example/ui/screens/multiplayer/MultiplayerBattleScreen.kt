package com.example.ui.screens.multiplayer

import android.hardware.display.DisplayManager
import android.os.Handler
import android.os.Looper
import android.view.Display
import android.view.Surface
import android.view.ViewGroup
import androidx.camera.core.CameraSelector
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CenterFocusStrong
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.GpsFixed
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.R
import com.example.game.EntityKind
import com.example.game.SensorTracker
import com.example.game.ar.Vec3
import com.example.game.lan.LanEnemySnapshot
import com.example.game.lan.LanMatchMode
import com.example.game.lan.LanPlayerInfo
import com.example.game.lan.LanRole
import com.example.game.lan.LanUiState
import com.example.model.WeaponComputedStats
import com.example.ui.components.GlassCard
import com.example.ui.components.NeonGradientButton
import com.example.ui.theme.CyberGlassStrong
import com.example.ui.theme.CyberVoid
import com.example.ui.theme.ElectricBlue
import com.example.ui.theme.NeonAmber
import com.example.ui.theme.NeonCyan
import com.example.ui.theme.NeonGreen
import com.example.ui.theme.TacticalRed
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.util.PersianUtils.fa
import com.example.util.PersianUtils.formatTime
import kotlinx.coroutines.delay
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

@Composable
fun MultiplayerBattleScreen(
    uiState: LanUiState,
    weaponStats: WeaponComputedStats,
    hasCameraPermission: Boolean,
    onPoseUpdate: (pos: Vec3, yawDeg: Float, pitchDeg: Float) -> Unit,
    onFire: (origin: Vec3, dir: Vec3) -> Unit,
    onReload: () -> Unit,
    onRevive: (targetPlayerId: String) -> Unit,
    onCalibrateHere: (pos: Vec3, yawDeg: Float) -> Unit,
    onResetCalibration: () -> Unit,
    onRematch: () -> Unit,
    onReturnToLobby: () -> Unit,
    onExitRoom: () -> Unit
) {
    val context = LocalContext.current
    val view = LocalView.current
    val density = LocalDensity.current

    // Keep sensor orientation strictly separate from touch-drag offset so they never fight each other.
    var sensorYawDeg by remember { mutableFloatStateOf(0f) }
    var sensorPitchDeg by remember { mutableFloatStateOf(6f) }
    var dragYawOffset by remember { mutableFloatStateOf(0f) }
    var dragPitchOffset by remember { mutableFloatStateOf(0f) }
    var useVirtualArena by remember { mutableStateOf(!hasCameraPermission) }
    var showCalibrationDialog by remember { mutableStateOf(false) }

    val battle = uiState.battle
    val localId = uiState.localPlayerId
    val me = battle?.players?.firstOrNull { it.playerId == localId }

    // Raw device-local position (ready for future real ARCore 6DoF Shared Anchor feed).
    // NEVER initialize or overwrite this from me.pos (which is host-shared coordinates).
    val rawLocalPos = remember(battle?.matchId) { Vec3.ZERO }
    val sharedLocalPos = me?.pos ?: uiState.calibration.toSharedPos(rawLocalPos)

    val aimYawDeg = SensorTracker.normalizeAngle(sensorYawDeg + dragYawOffset)
    val aimPitchDeg = (sensorPitchDeg + dragPitchOffset).coerceIn(-65f, 65f)
    val sharedAimYawDeg = SensorTracker.normalizeAngle(aimYawDeg - uiState.calibration.yawOffsetDeg)

    // Keep screen awake during multiplayer battle
    DisposableEffect(view) {
        val prevKeepScreenOn = view.keepScreenOn
        view.keepScreenOn = true
        onDispose { view.keepScreenOn = prevKeepScreenOn }
    }

    // Track real phone orientation (gyroscope / rotation vector)
    DisposableEffect(context) {
        val tracker = SensorTracker(context) { y, p ->
            sensorYawDeg = y
            sensorPitchDeg = p
        }
        tracker.start()
        onDispose { tracker.stop() }
    }

    // Always capture fresh values inside the streaming loop via rememberUpdatedState.
    val currentRawPos by rememberUpdatedState(rawLocalPos)
    val currentAimYaw by rememberUpdatedState(aimYawDeg)
    val currentAimPitch by rememberUpdatedState(aimPitchDeg)
    val currentOnPoseUpdate by rememberUpdatedState(onPoseUpdate)
    val isMatchFinished = battle?.isFinished == true

    LaunchedEffect(battle?.matchId, isMatchFinished) {
        if (isMatchFinished) return@LaunchedEffect
        while (true) {
            currentOnPoseUpdate(currentRawPos, currentAimYaw, currentAimPitch)
            delay(70L)
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(CyberVoid)
            .pointerInput(Unit) {
                detectDragGestures { change, drag ->
                    change.consume()
                    dragYawOffset = SensorTracker.normalizeAngle(dragYawOffset - drag.x * 0.16f)
                    dragPitchOffset = (dragPitchOffset + drag.y * 0.14f).coerceIn(-60f, 60f)
                }
            }
    ) {
        // 1) Camera Preview or Virtual Arena background
        if (!useVirtualArena && hasCameraPermission) {
            MpCameraPreview(modifier = Modifier.fillMaxSize())
        } else {
            Image(
                painter = painterResource(R.drawable.img_virtual_arena),
                contentDescription = "میدان مجازی",
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(CyberVoid.copy(alpha = 0.35f))
            )
        }

        // 2) World-projected Co-op Enemies & Remote Players (shared coordinates)
        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            val wPx = constraints.maxWidth.toFloat()
            val hPx = constraints.maxHeight.toFloat()
            val halfFovX = 36f
            val halfFovY = 30f

            // Co-op enemies
            battle?.enemies?.forEach { enemy ->
                val rel = enemy.pos - sharedLocalPos
                val dist = sqrt(rel.x * rel.x + rel.y * rel.y + rel.z * rel.z).coerceAtLeast(0.8f)
                val targetYaw = (atan2(rel.x.toDouble(), -rel.z.toDouble()) * 180.0 / PI).toFloat()
                val targetPitch = (atan2(rel.y.toDouble(), sqrt((rel.x * rel.x + rel.z * rel.z).toDouble())) * 180.0 / PI).toFloat()
                val dy = SensorTracker.normalizeAngle(targetYaw - sharedAimYawDeg)
                val dp = targetPitch - aimPitchDeg
                if (kotlin.math.abs(dy) <= halfFovX + 12f && kotlin.math.abs(dp) <= halfFovY + 12f) {
                    val sx = wPx * 0.5f + (dy / halfFovX) * (wPx * 0.45f)
                    val sy = hPx * 0.5f - (dp / halfFovY) * (hPx * 0.42f)
                    val sizeDp = when (enemy.kind) {
                        EntityKind.BOSS_OVERLORD -> (155f / (dist * 0.32f)).coerceIn(96f, 175f)
                        EntityKind.HEAVY_DRONE -> (105f / (dist * 0.35f)).coerceIn(66f, 120f)
                        else -> (82f / (dist * 0.35f)).coerceIn(50f, 95f)
                    }
                    val halfSizePx = with(density) { (sizeDp.dp.toPx() * 0.5f) }
                    val hpBarOffsetPx = with(density) { 6.dp.toPx() }
                    MpEnemySprite(
                        enemy = enemy,
                        sizeDp = sizeDp.dp,
                        modifier = Modifier.offset {
                            IntOffset((sx - halfSizePx).roundToInt(), (sy - halfSizePx - hpBarOffsetPx).roundToInt())
                        }
                    )
                }
            }

            // Remote Players (Green teammate in Co-op, Red rival in PvP)
            battle?.players?.filter { it.playerId != localId && it.isConnected && !it.isEliminated }?.forEach { other ->
                val rel = other.pos - sharedLocalPos
                val targetYaw = (atan2(rel.x.toDouble(), -rel.z.toDouble()) * 180.0 / PI).toFloat()
                val targetPitch = (atan2(rel.y.toDouble(), sqrt((rel.x * rel.x + rel.z * rel.z).toDouble())) * 180.0 / PI).toFloat()
                val dy = SensorTracker.normalizeAngle(targetYaw - sharedAimYawDeg)
                val dp = targetPitch - aimPitchDeg
                if (kotlin.math.abs(dy) <= halfFovX + 14f && kotlin.math.abs(dp) <= halfFovY + 14f) {
                    val sx = wPx * 0.5f + (dy / halfFovX) * (wPx * 0.45f)
                    val sy = hPx * 0.5f - (dp / halfFovY) * (hPx * 0.42f)
                    val isRival = battle.matchMode == LanMatchMode.PVP
                    val halfPlayerW = with(density) { 41.dp.toPx() }
                    val halfPlayerH = with(density) { 52.dp.toPx() }
                    MpPlayerSprite(
                        player = other,
                        isRival = isRival,
                        onRevive = if (!isRival && other.isDowned) { { onRevive(other.playerId) } } else null,
                        modifier = Modifier.offset {
                            IntOffset((sx - halfPlayerW).roundToInt(), (sy - halfPlayerH).roundToInt())
                        }
                    )
                }
            }
        }

        // 3) Laser Tracer, Crosshair & Hit Marker
        Canvas(modifier = Modifier.fillMaxSize()) {
            val center = Offset(size.width / 2f, size.height / 2f)
            if (uiState.tracerAlpha > 0f) {
                drawLine(
                    color = weaponStats.beamColor.copy(alpha = uiState.tracerAlpha),
                    start = Offset(size.width * 0.5f, size.height * 0.88f),
                    end = center,
                    strokeWidth = 6f
                )
            }
            // Crosshair
            val ringColor = if (uiState.hitMarkerAlpha > 0f) TacticalRed else NeonCyan
            drawCircle(ringColor, radius = 22f, center = center, style = Stroke(width = 2.5f))
            drawLine(ringColor, Offset(center.x - 32f, center.y), Offset(center.x - 14f, center.y), strokeWidth = 2.5f)
            drawLine(ringColor, Offset(center.x + 14f, center.y), Offset(center.x + 32f, center.y), strokeWidth = 2.5f)
            drawLine(ringColor, Offset(center.x, center.y - 32f), Offset(center.x, center.y - 14f), strokeWidth = 2.5f)
            drawLine(ringColor, Offset(center.x, center.y + 14f), Offset(center.x, center.y + 32f), strokeWidth = 2.5f)
        }

        // Red damage flash edge overlay
        if (uiState.damageFlashAlpha > 0f) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .border(8.dp, TacticalRed.copy(alpha = uiState.damageFlashAlpha))
            )
        }

        // 4) Top Tactical HUD + Mini Radar
        Column(
            modifier = Modifier
                .fillMaxSize()
                .safeDrawingPadding()
                .padding(12.dp),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.Top
                ) {
                    // Mode + Timer + Score Pill
                    GlassCard(borderColor = NeonCyan.copy(alpha = 0.55f), cornerRadius = 14.dp) {
                        Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
                            val modeTitle = if (battle?.matchMode == LanMatchMode.PVP) "رقابت PvP" else "همکاری • موج ${(battle?.wave ?: 1).fa()}"
                            Text(
                                text = "$modeTitle • ${formatTime(battle?.timerSec ?: 0)}",
                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                color = NeonCyan
                            )
                            Text(
                                text = if (battle?.matchMode == LanMatchMode.PVP) {
                                    "حذف: ${(me?.kills ?: 0).fa()} • مرگ: ${(me?.deaths ?: 0).fa()} • امتیاز: ${(me?.score ?: 0).fa()}"
                                } else {
                                    "امتیاز تیم: ${(battle?.teamScore ?: 0).fa()} • شما: ${(me?.score ?: 0).fa()}"
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = TextPrimary
                            )
                        }
                    }

                    // Mini Radar + Calibration + Camera Toggle + Exit
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        MpMiniRadar(
                            localId = localId,
                            localPos = sharedLocalPos,
                            localYawDeg = sharedAimYawDeg,
                            players = battle?.players.orEmpty(),
                            enemies = battle?.enemies.orEmpty(),
                            isPvp = battle?.matchMode == LanMatchMode.PVP,
                            modifier = Modifier.size(64.dp)
                        )
                        IconButton(
                            onClick = { showCalibrationDialog = true },
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(CyberGlassStrong)
                                .testTag("mp_calibrate_btn")
                        ) {
                            Icon(Icons.Default.MyLocation, contentDescription = "کالیبراسیون مبدأ", tint = if (uiState.calibration.isCalibrated) NeonGreen else NeonAmber)
                        }
                        IconButton(
                            onClick = { useVirtualArena = !useVirtualArena },
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(CyberGlassStrong)
                        ) {
                            Icon(Icons.Default.Videocam, contentDescription = "تغییر پس‌زمینه دوربین", tint = NeonCyan)
                        }
                        IconButton(
                            onClick = onExitRoom,
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(CyberGlassStrong)
                        ) {
                            Icon(Icons.Default.Close, contentDescription = "خروج", tint = TacticalRed)
                        }
                    }
                }

                // Boss Phase Banner (Co-op) OR Live Leaderboard strip (PvP)
                if (battle?.matchMode == LanMatchMode.COOP && battle.bossActive) {
                    GlassCard(
                        borderColor = TacticalRed,
                        containerColor = TacticalRed.copy(alpha = 0.22f),
                        cornerRadius = 10.dp
                    ) {
                        Text(
                            text = "هشدار باس مشترک • فاز ${battle.bossPhase.fa()} از ۳",
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                            color = TextPrimary,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 4.dp),
                            textAlign = TextAlign.Center
                        )
                    }
                } else if (battle?.matchMode == LanMatchMode.PVP) {
                    val top = battle.players.sortedWith(compareByDescending<LanPlayerInfo> { it.kills }.thenByDescending { it.score })
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        top.take(4).forEachIndexed { idx, p ->
                            GlassCard(
                                borderColor = if (p.playerId == localId) NeonCyan else Color(0x442979FF),
                                cornerRadius = 10.dp,
                                modifier = Modifier.weight(1f)
                            ) {
                                Column(
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 4.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally
                                ) {
                                    Text(
                                        text = "${(idx + 1).fa()}. ${p.callsign}",
                                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                        color = if (p.isEliminated) TextSecondary else TextPrimary,
                                        maxLines = 1
                                    )
                                    Text(
                                        text = "${p.kills.fa()} حذف",
                                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold, fontSize = 10.sp),
                                        color = NeonAmber
                                    )
                                }
                            }
                        }
                    }
                }

                // Latest combat event feed
                uiState.recentEvents.firstOrNull { it.labelFa.isNotBlank() }?.let { ev ->
                    Box(
                        modifier = Modifier
                            .align(Alignment.CenterHorizontally)
                            .clip(RoundedCornerShape(10.dp))
                            .background(CyberVoid.copy(alpha = 0.72f))
                            .padding(horizontal = 10.dp, vertical = 4.dp)
                    ) {
                        Text(ev.labelFa, style = MaterialTheme.typography.labelSmall, color = NeonAmber)
                    }
                }

                // Downed teammates quick revive button in Co-op
                if (battle?.matchMode == LanMatchMode.COOP && me?.isDowned != true) {
                    val downedAlly = battle.players.firstOrNull { it.playerId != localId && it.isDowned && it.isConnected }
                    if (downedAlly != null) {
                        NeonGradientButton(
                            text = "احیای هم‌تیمی: ${downedAlly.callsign}",
                            colors = listOf(NeonGreen, Color(0xFF00B248)),
                            contentColor = CyberVoid,
                            onClick = { onRevive(downedAlly.playerId) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(46.dp)
                        )
                    }
                }
            }

            // Bottom Controls (HP/Shield + Ammo + Reload + Fire)
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (me?.isDowned == true) {
                    GlassCard(
                        borderColor = TacticalRed,
                        containerColor = TacticalRed.copy(alpha = 0.25f),
                        cornerRadius = 14.dp
                    ) {
                        Text(
                            text = when {
                                me.isEliminated -> "از دور مسابقه حذف شدید — منتظر پایان نبرد باشید"
                                battle.matchMode == LanMatchMode.PVP -> "بازگشت به میدان تا ${me.respawnInSec.fa()} ثانیه دیگر..."
                                else -> "زمین‌گیر شدید! منتظر احیای هم‌تیمی باشید"
                            },
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                            color = TextPrimary,
                            textAlign = TextAlign.Center,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(10.dp)
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.Bottom,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    // HP / Shield / Ammo card
                    GlassCard(borderColor = Color(0x552979FF), cornerRadius = 14.dp) {
                        Column(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                Icon(Icons.Default.Favorite, contentDescription = null, tint = TacticalRed, modifier = Modifier.size(16.dp))
                                Text("${(me?.hp ?: 0).fa()}/${(me?.maxHp ?: 100).fa()}", style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold), color = TextPrimary)
                                Spacer(modifier = Modifier.width(6.dp))
                                Icon(Icons.Default.Shield, contentDescription = null, tint = NeonCyan, modifier = Modifier.size(16.dp))
                                Text("${(me?.shield ?: 0).fa()}", style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold), color = NeonCyan)
                            }
                            Text(
                                text = if (uiState.isReloading) "در حال خشاب‌گذاری..." else "مهمات: ${uiState.localAmmo.fa()}/${uiState.localMagSize.fa()} (${weaponStats.weapon.code})",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (uiState.localAmmo <= 4) NeonAmber else TextSecondary
                            )
                        }
                    }

                    // Reload + Fire
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(52.dp)
                                .clip(CircleShape)
                                .background(CyberGlassStrong)
                                .border(1.dp, NeonCyan.copy(alpha = 0.55f), CircleShape)
                                .clickable { onReload() },
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Default.Refresh, contentDescription = "خشاب‌گذاری", tint = NeonCyan)
                        }

                        Box(
                            modifier = Modifier
                                .size(76.dp)
                                .clip(CircleShape)
                                .background(
                                    Brush.radialGradient(listOf(TacticalRed, Color(0xFFB71C1C)))
                                )
                                .border(2.5.dp, Color.White.copy(alpha = 0.7f), CircleShape)
                                .clickable(enabled = me?.isDowned != true) {
                                    val dir = Vec3.fromSpherical(aimYawDeg, aimPitchDeg, 1f).normalized()
                                    onFire(rawLocalPos, dir)
                                }
                                .testTag("mp_fire_btn"),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.GpsFixed,
                                contentDescription = "شلیک",
                                tint = Color.White,
                                modifier = Modifier.size(34.dp)
                            )
                        }
                    }
                }
            }
        }
    }

    // AR Shared Coordinate Calibration Dialog
    if (showCalibrationDialog) {
        AlertDialog(
            onDismissRequest = { showCalibrationDialog = false },
            containerColor = CyberGlassStrong,
            icon = { Icon(Icons.Default.CenterFocusStrong, contentDescription = null, tint = NeonCyan) },
            title = { Text("کالیبراسیون مبدأ مشترک (AR)", color = TextPrimary, fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = uiState.calibration.statusFa,
                        color = if (uiState.calibration.isCalibrated) NeonGreen else NeonAmber,
                        style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Bold)
                    )
                    Text(
                        text = "هر بازیکن گوشی خود را روی نقطه مرجع مشترک (یا مقابل کارت QR میزبان) قرار دهد و دکمه «ثبت مبدأ اینجا» را بزند. دقت هم‌ترازی بین دو گوشی به شرایط نور و حسگر ARCore دستگاه وابسته است و باید روی گوشی‌های واقعی آزمایش شود.",
                        color = TextSecondary,
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            },
            confirmButton = {
                NeonGradientButton(
                    text = "ثبت مبدأ اینجا",
                    onClick = {
                        onCalibrateHere(rawLocalPos, aimYawDeg)
                        showCalibrationDialog = false
                    }
                )
            },
            dismissButton = {
                TextButton(onClick = {
                    onResetCalibration()
                    showCalibrationDialog = false
                }) {
                    Text("بازنشانی", color = NeonAmber)
                }
            }
        )
    }

    // Finished Match Results Modal (Co-op Victory/Defeat or PvP Podium)
    if (battle?.isFinished == true) {
        val ranked = battle.players.sortedWith(
            compareByDescending<LanPlayerInfo> { it.kills }
                .thenByDescending { it.score }
        )
        AlertDialog(
            onDismissRequest = {},
            containerColor = CyberGlassStrong,
            title = {
                Text(
                    text = if (battle.matchMode == LanMatchMode.COOP) {
                        if (battle.victory) "پیروزی تیمی!" else "عملیات ناموفق"
                    } else "جدول پایانی رقابت PvP",
                    color = if (battle.victory) NeonGreen else TacticalRed,
                    fontWeight = FontWeight.ExtraBold
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (battle.winnerReasonFa.isNotBlank()) {
                        Text(battle.winnerReasonFa, color = NeonAmber, style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Bold))
                    }
                    ranked.forEachIndexed { idx, p ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(if (p.playerId == localId) NeonCyan.copy(alpha = 0.14f) else Color(0xFF0A1A30))
                                .padding(horizontal = 10.dp, vertical = 6.dp),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text("${(idx + 1).fa()}. ${p.callsign}", color = TextPrimary, style = MaterialTheme.typography.labelLarge)
                            Text(
                                text = "${p.kills.fa()} حذف • ${p.score.fa()} امتیاز",
                                color = NeonCyan,
                                style = MaterialTheme.typography.labelMedium
                            )
                        }
                    }
                }
            },
            confirmButton = {
                if (uiState.role == LanRole.HOST) {
                    NeonGradientButton(text = "مسابقه مجدد", onClick = onRematch)
                } else {
                    NeonGradientButton(text = "بازگشت به اتاق", onClick = onReturnToLobby)
                }
            },
            dismissButton = {
                TextButton(onClick = onExitRoom) {
                    Text("خروج به منو", color = TextSecondary)
                }
            }
        )
    }
}

@Composable
private fun MpEnemySprite(
    enemy: LanEnemySnapshot,
    sizeDp: androidx.compose.ui.unit.Dp,
    modifier: Modifier = Modifier
) {
    val res = when (enemy.kind) {
        EntityKind.BOSS_OVERLORD -> R.drawable.char_boss_mech
        EntityKind.HEAVY_DRONE -> R.drawable.char_heavy_drone
        else -> R.drawable.char_scout_drone
    }
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // HP Bar
        val hpRatio = (enemy.hp.toFloat() / enemy.maxHp.coerceAtLeast(1)).coerceIn(0f, 1f)
        Box(
            modifier = Modifier
                .width(sizeDp * 0.8f)
                .height(6.dp)
                .clip(CircleShape)
                .background(CyberVoid.copy(alpha = 0.8f))
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(hpRatio)
                    .height(6.dp)
                    .background(if (enemy.kind == EntityKind.BOSS_OVERLORD) NeonAmber else TacticalRed)
            )
        }
        Image(
            painter = painterResource(res),
            contentDescription = "دشمن",
            contentScale = ContentScale.Fit,
            modifier = Modifier
                .size(sizeDp)
                .then(if (enemy.hitFlashMs > 0L) Modifier.border(2.dp, Color.White, RoundedCornerShape(12.dp)) else Modifier)
        )
    }
}

@Composable
private fun MpPlayerSprite(
    player: LanPlayerInfo,
    isRival: Boolean,
    onRevive: (() -> Unit)?,
    modifier: Modifier = Modifier
) {
    val tint = when {
        player.isDowned -> NeonAmber
        isRival -> TacticalRed
        else -> NeonGreen
    }
    Column(
        modifier = modifier.then(if (onRevive != null) Modifier.clickable(onClick = onRevive) else Modifier),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            modifier = Modifier
                .clip(RoundedCornerShape(6.dp))
                .background(CyberVoid.copy(alpha = 0.8f))
                .border(1.dp, tint, RoundedCornerShape(6.dp))
                .padding(horizontal = 6.dp, vertical = 2.dp)
        ) {
            Text(
                text = player.callsign + if (player.isDowned) " (احیا)" else "",
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp, fontWeight = FontWeight.Bold),
                color = tint
            )
        }
        Image(
            painter = painterResource(R.drawable.char_hero_soldier),
            contentDescription = player.callsign,
            contentScale = ContentScale.Fit,
            modifier = Modifier.size(82.dp)
        )
    }
}

@Composable
private fun MpMiniRadar(
    localId: String,
    localPos: Vec3,
    localYawDeg: Float,
    players: List<LanPlayerInfo>,
    enemies: List<LanEnemySnapshot>,
    isPvp: Boolean,
    modifier: Modifier = Modifier
) {
    Canvas(
        modifier = modifier
            .clip(CircleShape)
            .background(CyberVoid.copy(alpha = 0.78f))
            .border(1.dp, NeonCyan.copy(alpha = 0.55f), CircleShape)
    ) {
        val c = Offset(size.width / 2f, size.height / 2f)
        val r = size.minDimension / 2f - 4f
        drawCircle(NeonCyan.copy(alpha = 0.25f), radius = r * 0.5f, center = c, style = Stroke(1f))
        drawCircle(NeonCyan, radius = 3.5f, center = c)

        val yawRad = Math.toRadians((-localYawDeg).toDouble())
        val cosY = cos(yawRad).toFloat()
        val sinY = sin(yawRad).toFloat()
        val scale = r / 6f

        fun plot(worldPos: Vec3, color: Color, dotR: Float) {
            val dx = worldPos.x - localPos.x
            val dz = worldPos.z - localPos.z
            val rx = dx * cosY - dz * sinY
            val rz = dx * sinY + dz * cosY
            val px = (c.x + rx * scale).coerceIn(6f, size.width - 6f)
            val py = (c.y + rz * scale).coerceIn(6f, size.height - 6f)
            drawCircle(color, radius = dotR, center = Offset(px, py))
        }

        enemies.forEach { e ->
            plot(e.pos, if (e.kind == EntityKind.BOSS_OVERLORD) NeonAmber else TacticalRed, if (e.kind == EntityKind.BOSS_OVERLORD) 4.5f else 3f)
        }
        players.filter { it.playerId != localId && it.isConnected && !it.isEliminated }.forEach { p ->
            plot(p.pos, if (isPvp) TacticalRed else NeonGreen, 4f)
        }
    }
}

@Composable
private fun MpCameraPreview(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val previewView = remember(context) {
        PreviewView(context).apply {
            layoutParams = ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
            scaleType = PreviewView.ScaleType.FILL_CENTER
        }
    }

    DisposableEffect(context, lifecycleOwner, previewView) {
        var boundProvider: ProcessCameraProvider? = null
        var previewUseCase: Preview? = null
        var disposed = false
        val displayManager = context.getSystemService(DisplayManager::class.java)
        val currentRotation = {
            displayManager?.getDisplay(Display.DEFAULT_DISPLAY)?.rotation
                ?: previewView.display?.rotation
                ?: Surface.ROTATION_90
        }
        val displayListener = object : DisplayManager.DisplayListener {
            override fun onDisplayAdded(displayId: Int) = Unit
            override fun onDisplayRemoved(displayId: Int) = Unit
            override fun onDisplayChanged(displayId: Int) {
                if (displayId == Display.DEFAULT_DISPLAY) {
                    previewUseCase?.targetRotation = currentRotation()
                }
            }
        }
        displayManager?.registerDisplayListener(displayListener, Handler(Looper.getMainLooper()))

        runCatching {
            val future = ProcessCameraProvider.getInstance(context)
            future.addListener({
                if (disposed) return@addListener
                runCatching {
                    val provider = future.get()
                    boundProvider = provider
                    val preview = Preview.Builder()
                        .setTargetRotation(currentRotation())
                        .build()
                        .also {
                            it.surfaceProvider = previewView.surfaceProvider
                        }
                    previewUseCase = preview
                    provider.unbindAll()
                    provider.bindToLifecycle(
                        lifecycleOwner,
                        CameraSelector.DEFAULT_BACK_CAMERA,
                        preview
                    )
                }
            }, ContextCompat.getMainExecutor(context))
        }

        onDispose {
            disposed = true
            displayManager?.unregisterDisplayListener(displayListener)
            runCatching { boundProvider?.unbindAll() }
        }
    }

    AndroidView(
        modifier = modifier,
        factory = { previewView }
    )
}
