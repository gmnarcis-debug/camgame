package com.example.ui.screens.multiplayer

import android.hardware.display.DisplayManager
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.view.Display
import android.view.Surface
import android.view.ViewGroup
import androidx.camera.core.CameraSelector
import androidx.camera.core.CameraState
import androidx.camera.core.ImageAnalysis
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BugReport
import androidx.compose.material.icons.filled.CenterFocusStrong
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.GpsFixed
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material.icons.filled.VideocamOff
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
import androidx.compose.runtime.mutableLongStateOf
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
import androidx.lifecycle.Observer
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.R
import com.example.game.EntityKind
import com.example.game.ar.Vec3
import com.example.game.lan.LanEnemySnapshot
import com.example.game.lan.LanMatchMode
import com.example.game.lan.LanPlayerInfo
import com.example.game.lan.LanRole
import com.example.game.lan.LanUiState
import com.example.game.lan.MpCameraDiagnostics
import com.example.game.lan.MpOrientationTracker
import com.example.game.lan.MpSpatialMath
import com.example.game.lan.RemotePoseSmoother
import com.example.game.radar.RadarDebugReport
import com.example.game.radar.RadarMath
import com.example.model.WeaponComputedStats
import java.util.Locale
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicLong
import com.example.ui.components.GlassCard
import com.example.ui.components.NeonGradientButton
import com.example.ui.components.RadarCanvasView
import com.example.ui.components.RadarDebugPanel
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
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

@Composable
fun MultiplayerBattleScreen(
    uiState: LanUiState,
    weaponStats: WeaponComputedStats,
    hasCameraPermission: Boolean,
    onRequestCameraPermission: () -> Unit = {},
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
    var sensorPitchDeg by remember { mutableFloatStateOf(0f) }
    var dragYawOffset by remember { mutableFloatStateOf(0f) }
    var dragPitchOffset by remember { mutableFloatStateOf(0f) }
    // Never latch virtual arena to true on initial missing permission; auto-enter live camera when granted.
    var manualVirtualArena by remember { mutableStateOf(false) }
    var showCalibrationDialog by remember { mutableStateOf(false) }
    var showDebugOverlay by remember { mutableStateOf(false) }
    var cameraDiag by remember { mutableStateOf(MpCameraDiagnostics()) }
    var nowClockMs by remember { mutableLongStateOf(System.currentTimeMillis()) }

    val showLiveCamera = hasCameraPermission && !manualVirtualArena

    val battle = uiState.battle
    val localId = uiState.localPlayerId
    val me = battle?.players?.firstOrNull { it.playerId == localId }
    val poseSmoother = remember(battle?.matchId) { RemotePoseSmoother() }

    // Raw device-local position (ready for future real ARCore 6DoF Shared Anchor feed).
    // NEVER initialize or overwrite this from me.pos (which is host-shared coordinates).
    val rawLocalPos = remember(battle?.matchId) { Vec3.ZERO }
    val sharedLocalPos = me?.pos ?: uiState.calibration.toSharedPos(rawLocalPos)

    val aimYawDeg = MpSpatialMath.normalizeAngle(sensorYawDeg + dragYawOffset)
    val aimPitchDeg = (sensorPitchDeg + dragPitchOffset).coerceIn(-65f, 65f)
    // PvP spawns sit around the room centre, so "straight ahead" at calibration must point
    // at the centre for each player; otherwise a face-to-face opponent appears behind one of them.
    val homeYawDeg = me?.pos
        ?.takeIf { battle?.matchMode != LanMatchMode.COOP && (it.x != 0f || it.z != 0f) }
        ?.let { Math.toDegrees(kotlin.math.atan2(-it.x.toDouble(), it.z.toDouble())).toFloat() }
        ?: 0f
    val roomAimYawDeg = MpSpatialMath.normalizeAngle(aimYawDeg + homeYawDeg)
    val sharedAimYawDeg = MpSpatialMath.normalizeAngle(roomAimYawDeg - uiState.calibration.yawOffsetDeg)
    val cameraHalfFovX = remember(context) { backCameraHalfFovX(context) }

    // Smooth remote player positions so transient packet loss never causes flicker/disappearance.
    val smoothedRemotePlayers = remember(battle?.players, battle?.seq, localId, nowClockMs) {
        val rawRemotes = battle?.players?.filter { it.playerId != localId }.orEmpty()
        poseSmoother.update(rawRemotes, nowClockMs)
    }

    // Shared real-data radar report (8.5m range covers 6.4m PvP spawn cleanly + radial rim clamp).
    val radarReport = remember(
        localId,
        sharedLocalPos,
        sharedAimYawDeg,
        battle?.players,
        smoothedRemotePlayers,
        battle?.enemies,
        battle?.matchMode
    ) {
        RadarMath.buildMultiplayerRadar(
            localId = localId,
            localPos = sharedLocalPos,
            localYawDeg = sharedAimYawDeg,
            allPlayers = battle?.players.orEmpty(),
            smoothedRemotePlayers = smoothedRemotePlayers,
            enemies = battle?.enemies.orEmpty(),
            isPvp = battle?.matchMode != LanMatchMode.COOP,
            maxRangeMeters = RadarMath.DEFAULT_MULTIPLAYER_RANGE_METERS
        )
    }

    // Keep screen awake during multiplayer battle
    DisposableEffect(view) {
        val prevKeepScreenOn = view.keepScreenOn
        view.keepScreenOn = true
        onDispose { view.keepScreenOn = prevKeepScreenOn }
    }

    // Track real phone orientation using rotation-independent back-camera math (Landscape-safe).
    DisposableEffect(context) {
        val tracker = MpOrientationTracker(context) { y, p ->
            sensorYawDeg = y
            sensorPitchDeg = p
        }
        tracker.start()
        onDispose { tracker.stop() }
    }

    // Always capture fresh values inside the streaming loop via rememberUpdatedState.
    val currentRawPos by rememberUpdatedState(rawLocalPos)
    val currentAimYaw by rememberUpdatedState(roomAimYawDeg)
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

    LaunchedEffect(showDebugOverlay, battle?.matchId) {
        while (true) {
            nowClockMs = System.currentTimeMillis()
            delay(if (showDebugOverlay) 250L else 500L)
        }
    }

    // Compute debug text for primary opponent purely in composition without conditional effects.
    val debugOpponentText = remember(smoothedRemotePlayers, sharedLocalPos, sharedAimYawDeg, aimPitchDeg) {
        val first = smoothedRemotePlayers.firstOrNull()
        if (first == null) {
            "ندارد"
        } else {
            val proj = MpSpatialMath.projectToScreen(
                targetSharedPos = first.smoothedPos,
                viewerSharedPos = sharedLocalPos,
                viewerYawDeg = sharedAimYawDeg,
                viewerPitchDeg = aimPitchDeg,
                widthPx = 1920f,
                heightPx = 1080f,
                halfFovXDeg = 36f,
                halfFovYDeg = 26f,
                marginDeg = 14f
            )
            val fovTag = when {
                proj.isDegenerate -> "OVERLAP"
                proj.inFov -> "IN-FOV"
                else -> "OUT-FOV"
            }
            val staleTag = if (first.isStale) " [STALE]" else ""
            String.format(
                Locale.US,
                "%s | d=%.2fm | dy=%.1f° dp=%.1f° | %s%s",
                first.player.playerId,
                proj.distanceMeters,
                proj.deltaYawDeg,
                proj.deltaPitchDeg,
                fovTag,
                staleTag
            )
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(CyberVoid)
            .pointerInput(Unit) {
                detectDragGestures { change, drag ->
                    change.consume()
                    dragYawOffset = MpSpatialMath.normalizeAngle(dragYawOffset - drag.x * 0.16f)
                    dragPitchOffset = (dragPitchOffset + drag.y * 0.14f).coerceIn(-60f, 60f)
                }
            }
    ) {
        // 1) Live Camera Preview or explicit Virtual Arena fallback
        if (showLiveCamera) {
            MpCameraPreview(
                modifier = Modifier.fillMaxSize(),
                onDiagnostics = { diag -> cameraDiag = diag }
            )
            if (cameraDiag.errorMessage != null || cameraDiag.isFrozen) {
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(bottom = 110.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(TacticalRed.copy(alpha = 0.82f))
                        .padding(horizontal = 12.dp, vertical = 6.dp)
                ) {
                    Text(
                        text = if (cameraDiag.isFrozen) {
                            "تصویر دوربین متوقف شده است"
                        } else {
                            "خطا در نمایش تصویر دوربین"
                        },
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                        color = Color.White
                    )
                }
            }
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
            if (!hasCameraPermission && !manualVirtualArena) {
                Box(
                    modifier = Modifier
                        .align(Alignment.Center)
                        .padding(24.dp)
                ) {
                    GlassCard(borderColor = NeonAmber, cornerRadius = 16.dp) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = "برای نمایش تصویر زنده دوربین، مجوز دوربین لازم است",
                                color = TextPrimary,
                                style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Bold),
                                textAlign = TextAlign.Center
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                NeonGradientButton(
                                    text = "فعال‌سازی دوربین",
                                    onClick = onRequestCameraPermission
                                )
                                TextButton(onClick = { manualVirtualArena = true }) {
                                    Text("میدان مجازی", color = TextSecondary)
                                }
                            }
                        }
                    }
                }
            }
        }

        // 2) World-projected Co-op Enemies & Remote Players (shared coordinates)
        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            val wPx = constraints.maxWidth.toFloat()
            val hPx = constraints.maxHeight.toFloat()
            val halfFovX = cameraHalfFovX
            val halfFovY = Math.toDegrees(
                kotlin.math.atan(kotlin.math.tan(Math.toRadians(halfFovX.toDouble())) * hPx / wPx)
            ).toFloat()

            // Co-op enemies
            battle?.enemies?.forEach { enemy ->
                val proj = MpSpatialMath.projectToScreen(
                    targetSharedPos = enemy.pos,
                    viewerSharedPos = sharedLocalPos,
                    viewerYawDeg = sharedAimYawDeg,
                    viewerPitchDeg = aimPitchDeg,
                    widthPx = wPx,
                    heightPx = hPx,
                    halfFovXDeg = halfFovX,
                    halfFovYDeg = halfFovY,
                    marginDeg = 12f
                )
                if (!proj.isDegenerate && proj.inRenderMargin) {
                    val dist = proj.distanceMeters.coerceAtLeast(0.8f)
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
                            IntOffset(
                                (proj.screenX - halfSizePx).roundToInt(),
                                (proj.screenY - halfSizePx - hpBarOffsetPx).roundToInt()
                            )
                        }
                    )
                }
            }

            // Remote Players (smoothed + distance-scaled + stale indicator instead of instant flicker)
            smoothedRemotePlayers.forEach { smoothed ->
                val other = smoothed.player
                val proj = MpSpatialMath.projectToScreen(
                    targetSharedPos = smoothed.smoothedPos,
                    viewerSharedPos = sharedLocalPos,
                    viewerYawDeg = sharedAimYawDeg,
                    viewerPitchDeg = aimPitchDeg,
                    widthPx = wPx,
                    heightPx = hPx,
                    halfFovXDeg = halfFovX,
                    halfFovYDeg = halfFovY,
                    marginDeg = 14f
                )
                if (!proj.isDegenerate && proj.inRenderMargin) {
                    val isRival = battle?.matchMode == LanMatchMode.PVP ||
                        (battle?.matchMode == LanMatchMode.TEAM && other.team != me?.team)
                    val spriteSizeDp = MpSpatialMath.playerSpriteSizeDp(proj.distanceMeters)
                    val halfPlayerW = with(density) { (spriteSizeDp.dp.toPx() * 0.5f) }
                    val halfPlayerH = with(density) { ((spriteSizeDp + 22f).dp.toPx() * 0.5f) }
                    MpPlayerSprite(
                        player = other,
                        sizeDp = spriteSizeDp.dp,
                        distanceMeters = proj.distanceMeters,
                        showDistance = showDebugOverlay,
                        isStale = smoothed.isStale,
                        isRival = isRival,
                        onRevive = if (!isRival && other.isDowned) { { onRevive(other.playerId) } } else null,
                        modifier = Modifier.offset {
                            IntOffset(
                                (proj.screenX - halfPlayerW).roundToInt(),
                                (proj.screenY - halfPlayerH).roundToInt()
                            )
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
                            val modeTitle = if (battle?.matchMode == LanMatchMode.TEAM) {
                                if (me?.team == 1) "شما: تیم قرمز" else "شما: تیم آبی"
                            } else if (battle?.matchMode != LanMatchMode.COOP) "رقابت PvP" else "همکاری • موج ${(battle?.wave ?: 1).fa()}"
                            Text(
                                text = "$modeTitle • ${formatTime(battle?.timerSec ?: 0)}",
                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                color = NeonCyan
                            )
                            Text(
                                text = if (battle?.matchMode != LanMatchMode.COOP) {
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
                            report = radarReport,
                            modifier = Modifier.size(76.dp)
                        )
                        IconButton(
                            onClick = { showDebugOverlay = !showDebugOverlay },
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(CyberGlassStrong)
                                .testTag("mp_debug_toggle_btn")
                        ) {
                            Icon(
                                Icons.Default.BugReport,
                                contentDescription = "اطلاعات دیباگ شبکه و دوربین",
                                tint = if (showDebugOverlay) NeonAmber else TextSecondary
                            )
                        }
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
                            onClick = {
                                if (!hasCameraPermission) {
                                    onRequestCameraPermission()
                                } else {
                                    manualVirtualArena = !manualVirtualArena
                                }
                            },
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(CyberGlassStrong)
                        ) {
                            Icon(
                                if (showLiveCamera) Icons.Default.Videocam else Icons.Default.VideocamOff,
                                contentDescription = "تغییر پس‌زمینه دوربین",
                                tint = if (showLiveCamera) NeonCyan else NeonAmber
                            )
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

                // Temporary toggleable debug overlay (off by default)
                if (showDebugOverlay) {
                    val poseRxAge = if (uiState.lastPoseReceivedMs > 0L) "${(nowClockMs - uiState.lastPoseReceivedMs).coerceAtLeast(0L)}ms" else "—"
                    val poseTxAge = if (uiState.lastPoseSentMs > 0L) "${(nowClockMs - uiState.lastPoseSentMs).coerceAtLeast(0L)}ms" else "—"
                    val snapAge = if (uiState.lastSnapshotReceivedMs > 0L) "${(nowClockMs - uiState.lastSnapshotReceivedMs).coerceAtLeast(0L)}ms" else "—"
                    val camAge = if (cameraDiag.lastFrameAgeMs >= 0L) "${cameraDiag.lastFrameAgeMs}ms" else "—"
                    val remoteIds = battle?.players?.filter { it.playerId != localId }?.joinToString(",") { it.playerId }.orEmpty().ifEmpty { "—" }
                    val dispRot = view.display?.rotation ?: -1
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 152.dp)
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(Color(0xD9050B14))
                                .border(1.dp, NeonAmber.copy(alpha = 0.6f), RoundedCornerShape(10.dp))
                                .padding(horizontal = 10.dp, vertical = 6.dp)
                        ) {
                            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(
                                    text = "ID: $localId (${uiState.role.name}) | Remote: $remoteIds | TCP=${uiState.tcpConnected} UDP=${uiState.udpActive}",
                                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                    color = NeonAmber
                                )
                                Text(
                                    text = "POSE tx=$poseTxAge rx=$poseRxAge snap=$snapAge | 6DoF=${uiState.hasLocalTranslation}",
                                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                    color = TextPrimary
                                )
                                Text(
                                    text = String.format(
                                        Locale.US,
                                        "rawPos=(%.2f,%.2f,%.2f) sharedPos=(%.2f,%.2f,%.2f) camPos=(%.2f,%.2f,%.2f)",
                                        rawLocalPos.x, rawLocalPos.y, rawLocalPos.z,
                                        sharedLocalPos.x, sharedLocalPos.y, sharedLocalPos.z,
                                        sharedLocalPos.x, sharedLocalPos.y, sharedLocalPos.z
                                    ),
                                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                    color = NeonCyan
                                )
                                Text(
                                    text = String.format(
                                        Locale.US,
                                        "localYaw=%.1f° sharedYaw=%.1f° pitch=%.1f° rot=%d | opp: %s",
                                        aimYawDeg, sharedAimYawDeg, aimPitchDeg, dispRot, debugOpponentText
                                    ),
                                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                    color = TextPrimary
                                )
                                Text(
                                    text = String.format(
                                        Locale.US,
                                        "CAM: live=%s perm=%s state=%s stream=%s fps=%.1f age=%s frozen=%s err=%s",
                                        showLiveCamera, hasCameraPermission, cameraDiag.cameraState,
                                        cameraDiag.streamState, cameraDiag.fps, camAge, cameraDiag.isFrozen,
                                        cameraDiag.errorMessage ?: "none"
                                    ),
                                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                    color = if (cameraDiag.isFrozen || cameraDiag.errorMessage != null) TacticalRed else NeonGreen
                                )
                            }
                        }
                        RadarDebugPanel(report = radarReport)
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
                } else if (battle != null && battle.matchMode != LanMatchMode.COOP) {
                    val top = battle.players.sortedWith(compareByDescending<LanPlayerInfo> { it.kills }.thenByDescending { it.score })
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        top.take(4).forEachIndexed { idx, p ->
                            GlassCard(
                                borderColor = if (p.playerId == localId) NeonCyan else Color(0x447C8CFF),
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
                                .height(48.dp)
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
                                battle.matchMode != LanMatchMode.COOP -> "بازگشت به میدان تا ${me.respawnInSec.fa()} ثانیه دیگر..."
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
                    GlassCard(borderColor = Color(0x557C8CFF), cornerRadius = 14.dp) {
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
                                text = if (uiState.isReloading) "در حال خشاب‌گذاری..." else "مهمات: ${uiState.localAmmo.fa()}/${uiState.localMagSize.fa()}",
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
                                    val dir = Vec3.fromSpherical(roomAimYawDeg, aimPitchDeg, 1f).normalized()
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
            title = { Text("کالیبراسیون دید مشترک", color = TextPrimary, fontWeight = FontWeight.Bold) },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = uiState.calibration.statusFa,
                        color = if (uiState.calibration.isCalibrated) NeonGreen else NeonAmber,
                        style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Bold)
                    )
                    Text(
                        text = "در نسخه آفلاین، موقعیت بازیکنان روی مختصات مجازی سرور حفظ می‌شود و این دکمه فقط جهت نگاه افقی را هم‌تراز می‌کند. کد QR فقط برای اتصال سریع به اتاق است.",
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
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    if (battle.winnerReasonFa.isNotBlank()) {
                        Text(battle.winnerReasonFa, color = NeonAmber, style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Bold))
                    }
                    ranked.forEachIndexed { idx, p ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(if (p.playerId == localId) NeonCyan.copy(alpha = 0.14f) else Color(0xFF1B1E2D))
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
    sizeDp: androidx.compose.ui.unit.Dp,
    distanceMeters: Float,
    showDistance: Boolean,
    isStale: Boolean,
    isRival: Boolean,
    onRevive: (() -> Unit)?,
    modifier: Modifier = Modifier
) {
    val tint = when {
        isStale -> NeonAmber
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
            val statusSuffix = when {
                isStale -> " (سیگنال ضعیف)"
                player.isDowned -> " (احیا)"
                showDistance -> " • ${String.format(Locale.US, "%.1fm", distanceMeters)}"
                else -> ""
            }
            Text(
                text = player.callsign + statusSuffix,
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp, fontWeight = FontWeight.Bold),
                color = tint
            )
        }
        Image(
            painter = painterResource(R.drawable.char_hero_soldier),
            contentDescription = player.callsign,
            contentScale = ContentScale.Fit,
            alpha = if (isStale) 0.55f else 1f,
            modifier = Modifier.size(sizeDp)
        )
    }
}

@Composable
private fun MpMiniRadar(
    report: RadarDebugReport,
    modifier: Modifier = Modifier
) {
    RadarCanvasView(
        report = report,
        modifier = modifier,
        fovHalfAngleDeg = 36f
    )
}

@Composable
private fun MpCameraPreview(
    modifier: Modifier = Modifier,
    onDiagnostics: (MpCameraDiagnostics) -> Unit = {}
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val currentOnDiagnostics by rememberUpdatedState(onDiagnostics)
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
        var analysisUseCase: ImageAnalysis? = null
        var boundCameraStateLiveData: androidx.lifecycle.LiveData<CameraState>? = null
        var disposed = false
        val mainHandler = Handler(Looper.getMainLooper())
        val analysisExecutor = Executors.newSingleThreadExecutor()
        val frameCounter = AtomicLong(0L)
        val lastFrameMs = AtomicLong(0L)
        var lastWindowStartMs = System.currentTimeMillis()
        var lastWindowFrames = 0L
        var latestStreamState = "IDLE"
        var latestCameraState = "BINDING"
        var latestError: String? = null
        var latestFps = 0f

        fun pushDiag() {
            val now = System.currentTimeMillis()
            val lastTs = lastFrameMs.get()
            val age = if (lastTs > 0L) (now - lastTs).coerceAtLeast(0L) else -1L
            val frozen = (lastTs > 0L && age > MpSpatialMath.CAMERA_FREEZE_THRESHOLD_MS) ||
                (latestStreamState != "STREAMING" && age > MpSpatialMath.CAMERA_FREEZE_THRESHOLD_MS)
            currentOnDiagnostics(
                MpCameraDiagnostics(
                    streamState = latestStreamState,
                    cameraState = latestCameraState,
                    fps = latestFps,
                    frameCount = frameCounter.get(),
                    lastFrameAgeMs = age,
                    isFrozen = frozen,
                    errorMessage = latestError
                )
            )
        }

        val diagTicker = object : Runnable {
            override fun run() {
                if (disposed) return
                val now = System.currentTimeMillis()
                val total = frameCounter.get()
                val elapsedSec = ((now - lastWindowStartMs) / 1000f).coerceAtLeast(0.001f)
                if (elapsedSec >= 0.5f) {
                    latestFps = (total - lastWindowFrames).coerceAtLeast(0L) / elapsedSec
                    lastWindowFrames = total
                    lastWindowStartMs = now
                }
                pushDiag()
                mainHandler.postDelayed(this, 500L)
            }
        }
        mainHandler.postDelayed(diagTicker, 500L)

        val streamObserver = Observer<PreviewView.StreamState> { state ->
            latestStreamState = state.name
            pushDiag()
        }
        previewView.previewStreamState.observe(lifecycleOwner, streamObserver)

        val cameraStateObserver = Observer<CameraState> { state ->
            latestCameraState = state.type.name
            val err = state.error
            if (err != null) {
                latestError = "code=${err.code}"
                Log.e("MpCameraPreview", "CameraState error code=${err.code}", err.cause)
            } else {
                latestError = null
            }
            pushDiag()
        }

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
                    val rot = currentRotation()
                    previewUseCase?.targetRotation = rot
                    analysisUseCase?.targetRotation = rot
                }
            }
        }
        displayManager?.registerDisplayListener(displayListener, mainHandler)

        try {
            val future = ProcessCameraProvider.getInstance(context)
            future.addListener({
                if (disposed) return@addListener
                try {
                    val provider = future.get()
                    boundProvider = provider
                    val rot = currentRotation()
                    val preview = Preview.Builder()
                        .setTargetRotation(rot)
                        .build()
                        .also {
                            it.surfaceProvider = previewView.surfaceProvider
                        }
                    val analysis = ImageAnalysis.Builder()
                        .setTargetRotation(rot)
                        .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                        .build()
                        .also {
                            it.setAnalyzer(analysisExecutor) { imageProxy ->
                                try {
                                    frameCounter.incrementAndGet()
                                    lastFrameMs.set(System.currentTimeMillis())
                                } finally {
                                    imageProxy.close()
                                }
                            }
                        }
                    previewUseCase = preview
                    analysisUseCase = analysis
                    provider.unbindAll()
                    val camera = provider.bindToLifecycle(
                        lifecycleOwner,
                        CameraSelector.DEFAULT_BACK_CAMERA,
                        preview,
                        analysis
                    )
                    boundCameraStateLiveData = camera.cameraInfo.cameraState
                    camera.cameraInfo.cameraState.observe(lifecycleOwner, cameraStateObserver)
                    latestCameraState = "BOUND"
                    latestError = null
                    pushDiag()
                } catch (e: Exception) {
                    latestCameraState = "BIND_FAILED"
                    latestError = e.message ?: e::class.java.simpleName
                    Log.e("MpCameraPreview", "Failed to bind back camera preview", e)
                    pushDiag()
                }
            }, ContextCompat.getMainExecutor(context))
        } catch (e: Exception) {
            latestCameraState = "PROVIDER_ERROR"
            latestError = e.message ?: e::class.java.simpleName
            Log.e("MpCameraPreview", "ProcessCameraProvider.getInstance failed", e)
            pushDiag()
        }

        onDispose {
            disposed = true
            mainHandler.removeCallbacks(diagTicker)
            previewView.previewStreamState.removeObserver(streamObserver)
            boundCameraStateLiveData?.removeObserver(cameraStateObserver)
            displayManager?.unregisterDisplayListener(displayListener)
            runCatching { boundProvider?.unbindAll() }
            analysisExecutor.shutdownNow()
        }
    }

    AndroidView(
        modifier = modifier,
        factory = { previewView }
    )
}

/** Half of the back camera's horizontal field of view, so sprites stay pinned to the preview. */
private fun backCameraHalfFovX(context: android.content.Context): Float = try {
    val manager = context.getSystemService(android.hardware.camera2.CameraManager::class.java)
    val info = manager.cameraIdList
        .map { manager.getCameraCharacteristics(it) }
        .first {
            it.get(android.hardware.camera2.CameraCharacteristics.LENS_FACING) ==
                android.hardware.camera2.CameraCharacteristics.LENS_FACING_BACK
        }
    val width = info.get(android.hardware.camera2.CameraCharacteristics.SENSOR_INFO_PHYSICAL_SIZE)!!.width
    val focal = info.get(android.hardware.camera2.CameraCharacteristics.LENS_INFO_AVAILABLE_FOCAL_LENGTHS)!![0]
    Math.toDegrees(kotlin.math.atan(width / (2.0 * focal))).toFloat().coerceIn(25f, 45f)
} catch (_: Exception) {
    33f
}
