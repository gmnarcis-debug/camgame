package com.example.ui.screens

import com.example.BuildConfig
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import android.Manifest
import android.content.pm.PackageManager
import android.hardware.display.DisplayManager
import android.os.Handler
import android.os.Looper
import android.view.Display
import android.view.Surface
import android.view.ViewGroup
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateIntAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.BugReport
import androidx.compose.material.icons.filled.CenterFocusStrong
import androidx.compose.material.icons.filled.FlashOn
import androidx.compose.material.icons.filled.FlashlightOn
import androidx.compose.material.icons.filled.GpsFixed
import androidx.compose.material.icons.filled.LocalFireDepartment
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.SwapHoriz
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
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.example.R
import com.example.data.PlayerState
import com.example.game.BattleEngine
import com.example.game.BattleSummary
import com.example.game.SensorTracker
import com.example.game.SoundAndHaptics
import com.example.game.ar.ArAvailabilityHelper
import com.example.game.ar.BattleRenderMode
import com.example.game.ar.SpatialTrackingStatus
import com.example.game.ar.Vec3
import com.example.game.radar.RadarMath
import com.example.model.GameMode
import com.example.model.RedlineApps
import com.example.model.ThrowableType
import com.example.model.WeaponComputedStats
import com.example.ui.components.GlassCard
import com.example.ui.components.NeonGradientButton
import com.example.ui.components.RadarDebugPanel
import com.example.ui.components.RedlineCompactPromoCard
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
import com.example.util.PersianUtils.formatPercent
import com.example.util.PersianUtils.formatTime
import kotlin.math.ceil

@Composable
fun BattleScreen(
    mode: GameMode,
    playerState: PlayerState,
    soundAndHaptics: SoundAndHaptics,
    onMatchFinished: (BattleSummary) -> Unit,
    onExitBattle: () -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    var hasCameraPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
                PackageManager.PERMISSION_GRANTED
        )
    }
    var useVirtualArena by remember { mutableStateOf(false) }
    var cameraFailed by remember { mutableStateOf(false) }
    var arCoreFailedReason by remember { mutableStateOf<String?>(null) }
    var isArCoreInstalled by remember { mutableStateOf(false) }
    var activeRenderMode by remember { mutableStateOf<BattleRenderMode?>(null) }
    var arTrackingStatus by remember { mutableStateOf(SpatialTrackingStatus()) }
    val arController = remember { ArCoreController() }
    var showRadarDebug by remember { mutableStateOf(false) }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasCameraPermission = granted
        if (!granted) {
            useVirtualArena = true
            activeRenderMode = BattleRenderMode.VIRTUAL_ARENA
        }
    }

    val battleEngine = remember { BattleEngine(soundAndHaptics) }
    val uiState by battleEngine.state.collectAsState()

    val primaryStats = remember(playerState.primaryWeapon, playerState.weaponLoadouts, playerState.evenFooting) {
        WeaponComputedStats.compute(
            playerState.primaryWeapon,
            playerState.loadoutFor(playerState.primaryWeapon),
            playerState.evenFooting
        )
    }
    val secondaryStats = remember(playerState.secondaryWeapon, playerState.weaponLoadouts, playerState.evenFooting) {
        WeaponComputedStats.compute(
            playerState.secondaryWeapon,
            playerState.loadoutFor(playerState.secondaryWeapon),
            playerState.evenFooting
        )
    }

    val sensorTracker = remember(context) {
        SensorTracker(context) { yaw, pitch ->
            battleEngine.updateOrientation(yaw, pitch)
        }
    }

    // Probe ARCore hardware/software availability cleanly whenever permission changes
    LaunchedEffect(hasCameraPermission, useVirtualArena) {
        if (useVirtualArena || !hasCameraPermission) {
            activeRenderMode = BattleRenderMode.VIRTUAL_ARENA
        } else {
            val report = ArAvailabilityHelper.probeCapability(context, hasCameraPermission = true)
            isArCoreInstalled = report.isArCoreInstalled
            activeRenderMode = if (arCoreFailedReason != null) {
                if (report.hasCameraHardware && !cameraFailed) BattleRenderMode.CAMERAX_3DOF
                else BattleRenderMode.VIRTUAL_ARENA
            } else {
                report.recommendedMode
            }
        }
    }

    val activeArenaReady = hasCameraPermission || useVirtualArena
    val effectiveRenderMode = activeRenderMode ?: when {
        useVirtualArena || cameraFailed || !hasCameraPermission -> BattleRenderMode.VIRTUAL_ARENA
        else -> BattleRenderMode.CAMERAX_3DOF
    }

    LaunchedEffect(activeArenaReady, mode) {
        if (activeArenaReady) {
            battleEngine.startMatch(
                mode = mode,
                primaryStats = primaryStats,
                secondaryStats = secondaryStats,
                evenFooting = playerState.evenFooting,
                difficulty = playerState.difficulty,
                lowEffectsMode = playerState.lowEffectsMode
            )
        }
    }

    // Run 3DoF SensorTracker strictly in CameraX / Virtual fallback modes (never fighting ARCore 6DoF)
    DisposableEffect(activeArenaReady, effectiveRenderMode) {
        if (activeArenaReady && effectiveRenderMode != BattleRenderMode.ARCORE_3D) {
            sensorTracker.start()
        } else {
            sensorTracker.stop()
        }
        onDispose {
            sensorTracker.stop()
        }
    }

    val latestRenderMode by rememberUpdatedState(effectiveRenderMode)
    val latestSummary by rememberUpdatedState(uiState.summary)

    // Auto-pause active match when app goes to background or screen locks
    DisposableEffect(lifecycleOwner, activeArenaReady) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_PAUSE && activeArenaReady && latestSummary == null) {
                battleEngine.togglePause(true)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    // Smooth real-time game frame loop
    LaunchedEffect(activeArenaReady) {
        if (!activeArenaReady) return@LaunchedEffect
        var lastFrameNanos = 0L
        while (true) {
            withFrameNanos { frameNanos ->
                if (lastFrameNanos != 0L) {
                    val deltaMs = (frameNanos - lastFrameNanos) / 1_000_000L
                    battleEngine.step(
                        deltaMsRaw = deltaMs,
                        useSpatialAim = (latestRenderMode == BattleRenderMode.ARCORE_3D)
                    ) { summary ->
                        onMatchFinished(summary)
                    }
                }
                lastFrameNanos = frameNanos
            }
        }
    }

    BackHandler {
        if (uiState.summary != null) {
            onExitBattle()
        } else if (activeArenaReady) {
            battleEngine.togglePause(!uiState.isPaused)
        } else {
            onExitBattle()
        }
    }

    if (!activeArenaReady) {
        CameraPermissionGate(
            onGrantClick = { permissionLauncher.launch(Manifest.permission.CAMERA) },
            onVirtualArenaClick = { useVirtualArena = true },
            onBackClick = onExitBattle
        )
        return
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(CyberVoid)
            .pointerInput(playerState.aimSensitivity, effectiveRenderMode) {
                if (effectiveRenderMode != BattleRenderMode.ARCORE_3D) {
                    detectDragGestures { change, dragAmount ->
                        change.consume()
                        val scale = 0.16f * playerState.aimSensitivity
                        battleEngine.applyTouchPan(-dragAmount.x * scale, -dragAmount.y * scale)
                    }
                }
            }
    ) {
        // Exclusive 3-tier rendering pipeline (only ONE camera owner mounted at a time!)
        when (effectiveRenderMode) {
            BattleRenderMode.ARCORE_3D -> {
                ArCoreBattleViewport(
                    uiState = uiState,
                    controller = arController,
                    onTrackingStatusChanged = { arTrackingStatus = it },
                    onAimUpdate = { ray, origin, bombPos ->
                        battleEngine.updateSpatialAimLock(ray, origin, bombPos)
                    },
                    onSessionFailed = { reason ->
                        arCoreFailedReason = reason
                        activeRenderMode = if (!cameraFailed) BattleRenderMode.CAMERAX_3DOF else BattleRenderMode.VIRTUAL_ARENA
                    },
                    modifier = Modifier.fillMaxSize()
                )
                BattleCrosshairOverlay(state = uiState, modifier = Modifier.fillMaxSize())
            }

            BattleRenderMode.CAMERAX_3DOF -> {
                CameraLivePreview(
                    onCameraError = {
                        cameraFailed = true
                        activeRenderMode = BattleRenderMode.VIRTUAL_ARENA
                    },
                    modifier = Modifier.fillMaxSize()
                )
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color(0x20081B33))
                )
                BattleWorldCanvas(state = uiState, modifier = Modifier.fillMaxSize())
            }

            BattleRenderMode.VIRTUAL_ARENA -> {
                Image(
                    painter = painterResource(id = R.drawable.img_virtual_arena),
                    contentDescription = stringResource(R.string.virtual_arena_badge),
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
                BattleWorldCanvas(state = uiState, modifier = Modifier.fillMaxSize())
            }
        }

        // Top HUD Overlay
        Column(
            modifier = Modifier
                .fillMaxSize()
                .safeDrawingPadding()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    // Tactical Radar
                    TacticalRadar(
                        state = uiState,
                        modifier = Modifier.size(76.dp)
                    )

                    // Center Match Stats Pill
                    GlassCard(
                        borderColor = uiState.mode.accentColor.copy(alpha = 0.65f),
                        cornerRadius = 16.dp
                    ) {
                        Column(
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text(
                                text = when (uiState.mode) {
                                    GameMode.DRONE_WAVES -> "موج ${uiState.wave.fa()}"
                                    GameMode.BOMB_DEFUSAL -> "بمب: ${formatTime(uiState.bombTimerSec)}"
                                    GameMode.PRACTICE_RANGE -> formatTime(uiState.timeRemainingSec)
                                },
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                color = if (uiState.mode == GameMode.BOMB_DEFUSAL && uiState.bombTimerSec <= 12) TacticalRed else NeonCyan
                            )
                            val animatedScore by animateIntAsState(
                                targetValue = uiState.score,
                                animationSpec = tween(durationMillis = 320, easing = FastOutSlowInEasing),
                                label = "hud_score"
                            )
                            Text(
                                text = "امتیاز ${animatedScore.fa()}  |  حذف ${uiState.eliminations.fa()}",
                                style = MaterialTheme.typography.labelSmall,
                                color = TextPrimary
                            )
                        }
                    }

                    // Recenter, Radar Debug & Pause controls
                    Row {
                        if (BuildConfig.DEBUG) {
                            IconButton(
                                onClick = { showRadarDebug = !showRadarDebug },
                                modifier = Modifier.testTag("radar_debug_toggle_button")
                            ) {
                                Icon(
                                    Icons.Default.BugReport,
                                    "دیباگ رادار",
                                    tint = if (showRadarDebug) NeonAmber else TextSecondary
                                )
                            }
                        }
                        IconButton(
                            onClick = {
                                if (effectiveRenderMode == BattleRenderMode.ARCORE_3D) {
                                    arController.requestResetAnchors?.invoke()
                                } else {
                                    battleEngine.resetTouchAim()
                                    sensorTracker.recenter()
                                }
                            },
                            modifier = Modifier.testTag("recenter_aim_button")
                        ) {
                            Icon(Icons.Default.MyLocation, "تنظیم مرکز / لنگر AR", tint = NeonCyan)
                        }
                        IconButton(
                            onClick = { battleEngine.togglePause(true) },
                            modifier = Modifier.testTag("pause_battle_button")
                        ) {
                            Icon(Icons.Default.Pause, "توقف بازی", tint = TextPrimary)
                        }
                    }
                }

                if (showRadarDebug) {
                    val radarReport = remember(uiState.entities, uiState.thrownGrenades, uiState.yawDeg) {
                        RadarMath.buildSinglePlayerRadar(
                            viewerPos = Vec3.ZERO,
                            viewerYawDeg = uiState.yawDeg,
                            entities = uiState.entities,
                            grenadePositions = uiState.thrownGrenades.map { it.localPos },
                            maxRangeMeters = RadarMath.DEFAULT_SINGLEPLAYER_RANGE_METERS
                        )
                    }
                    RadarDebugPanel(report = radarReport)
                }

                // Health & Shield Mini HUD + Virtual Arena Indicator
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    GlassCard(
                        borderColor = TacticalRed.copy(alpha = 0.5f),
                        cornerRadius = 12.dp
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Default.LocalFireDepartment, "سلامتی", tint = TacticalRed, modifier = Modifier.size(15.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(uiState.playerHp.fa(), style = MaterialTheme.typography.labelMedium, color = TextPrimary)
                        }
                    }
                    GlassCard(
                        borderColor = NeonCyan.copy(alpha = 0.5f),
                        cornerRadius = 12.dp
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Default.Shield, "زره", tint = NeonCyan, modifier = Modifier.size(15.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(uiState.playerShield.fa(), style = MaterialTheme.typography.labelMedium, color = TextPrimary)
                        }
                    }
                    GlassCard(
                        borderColor = uiState.difficulty.accentColor.copy(alpha = 0.65f),
                        cornerRadius = 12.dp
                    ) {
                        Text(
                            text = uiState.difficulty.titleFa,
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                            color = uiState.difficulty.accentColor,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp)
                        )
                    }
                    Spacer(modifier = Modifier.weight(1f))
                    val badgeColor = when (effectiveRenderMode) {
                        BattleRenderMode.ARCORE_3D -> NeonGreen
                        BattleRenderMode.CAMERAX_3DOF -> NeonCyan
                        BattleRenderMode.VIRTUAL_ARENA -> NeonAmber
                    }
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .background(Color(0xB80A1F38))
                            .border(1.dp, badgeColor.copy(alpha = 0.7f), RoundedCornerShape(10.dp))
                            .clickable {
                                activeRenderMode = when (effectiveRenderMode) {
                                    BattleRenderMode.ARCORE_3D -> BattleRenderMode.CAMERAX_3DOF
                                    BattleRenderMode.CAMERAX_3DOF -> BattleRenderMode.VIRTUAL_ARENA
                                    BattleRenderMode.VIRTUAL_ARENA -> {
                                        if (hasCameraPermission && isArCoreInstalled && arCoreFailedReason == null) {
                                            useVirtualArena = false
                                            BattleRenderMode.ARCORE_3D
                                        } else if (hasCameraPermission && !cameraFailed) {
                                            useVirtualArena = false
                                            BattleRenderMode.CAMERAX_3DOF
                                        } else {
                                            BattleRenderMode.VIRTUAL_ARENA
                                        }
                                    }
                                }
                            }
                            .padding(horizontal = 9.dp, vertical = 5.dp)
                            .testTag("render_mode_badge")
                    ) {
                        Text(
                            text = effectiveRenderMode.shortLabelFa,
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                            color = badgeColor
                        )
                    }
                }

                // Live ARCore Tracking / Plane Detection status hint
                if (effectiveRenderMode == BattleRenderMode.ARCORE_3D) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(10.dp))
                                .background(Color(0x9907182E))
                                .border(0.8.dp, NeonCyan.copy(alpha = 0.45f), RoundedCornerShape(10.dp))
                                .padding(horizontal = 10.dp, vertical = 4.dp)
                        ) {
                            Text(
                                text = arTrackingStatus.statusMessageFa,
                                style = MaterialTheme.typography.labelSmall,
                                color = if (arTrackingStatus.isTracking) NeonCyan else NeonAmber
                            )
                        }
                        if (mode == GameMode.BOMB_DEFUSAL && !arTrackingStatus.hasBombAnchor && arTrackingStatus.isTracking) {
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(NeonAmber.copy(alpha = 0.22f))
                                    .border(1.dp, NeonAmber, RoundedCornerShape(10.dp))
                                    .clickable { arController.requestPlaceBombHere?.invoke() }
                                    .padding(horizontal = 10.dp, vertical = 4.dp)
                                    .testTag("place_bomb_here_button")
                            ) {
                                Text(
                                    text = "نصب بمب اینجا",
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                    color = NeonAmber
                                )
                            }
                        }
                    }
                }
                // Boss phase warning indicator when fighting multi-phase boss warship
                val activeBoss = uiState.entities.firstOrNull { it.kind == com.example.game.EntityKind.BOSS_OVERLORD }
                if (activeBoss != null) {
                    val phaseColor = when (activeBoss.bossPhase) {
                        3 -> TacticalRed
                        2 -> NeonAmber
                        else -> NeonCyan
                    }
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .background(Color(0xAA101B30))
                            .border(1.dp, phaseColor, RoundedCornerShape(10.dp))
                            .padding(horizontal = 10.dp, vertical = 4.dp)
                    ) {
                        Text(
                            text = "باس سایبری • فاز ${activeBoss.bossPhase.fa()} از ۳",
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                            color = phaseColor
                        )
                    }
                }
            }

            // Center Wave Banner & Hit Popups
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                AnimatedVisibility(
                    visible = uiState.bossIntroBannerMs > 0L,
                    enter = fadeIn() + scaleIn(initialScale = 0.84f),
                    exit = fadeOut() + scaleOut(targetScale = 1.08f)
                ) {
                    GlassCard(
                        borderColor = TacticalRed,
                        containerColor = Color(0xDD2A0B14),
                        cornerRadius = 16.dp
                    ) {
                        Text(
                            text = "هشدار ورود باس سایبری!",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.ExtraBold),
                            color = TacticalRed,
                            modifier = Modifier.padding(horizontal = 22.dp, vertical = 10.dp)
                        )
                    }
                }
                AnimatedVisibility(
                    visible = uiState.waveBannerText != null && uiState.bossIntroBannerMs == 0L,
                    enter = fadeIn() + slideInVertically { -it / 2 },
                    exit = fadeOut() + slideOutVertically { -it / 2 }
                ) {
                    GlassCard(
                        borderColor = NeonCyan,
                        containerColor = CyberGlassStrong,
                        cornerRadius = 14.dp
                    ) {
                        Text(
                            text = uiState.waveBannerText ?: "",
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                            color = NeonCyan,
                            modifier = Modifier.padding(horizontal = 18.dp, vertical = 8.dp)
                        )
                    }
                }
                uiState.popups.lastOrNull()?.let { pop ->
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = pop.text,
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        color = if (pop.isHeadshot) TacticalRed else NeonAmber
                    )
                }
            }

            // Bottom Tactical Control Deck
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                // Hold-to-Defuse Bomb Prompt when targeted
                AnimatedVisibility(visible = uiState.mode == GameMode.BOMB_DEFUSAL && uiState.isBombTargeted) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(54.dp)
                            .clip(RoundedCornerShape(16.dp))
                            .background(NeonGreen.copy(alpha = 0.25f))
                            .border(1.5.dp, NeonGreen, RoundedCornerShape(16.dp))
                            .pointerInput(Unit) {
                                detectTapGestures(
                                    onPress = {
                                        battleEngine.setDefusingBomb(true)
                                        tryAwaitRelease()
                                        battleEngine.setDefusingBomb(false)
                                    }
                                )
                            }
                            .testTag("defuse_bomb_button"),
                        contentAlignment = Alignment.Center
                    ) {
                        Box(
                            modifier = Modifier
                                .align(Alignment.CenterStart)
                                .fillMaxHeight()
                                .fillMaxWidth(uiState.bombDefuseProgress.coerceIn(0f, 1f))
                                .background(NeonGreen.copy(alpha = 0.35f))
                        )
                        val pct = (uiState.bombDefuseProgress * 100).toInt()
                        Text(
                            text = if (uiState.isDefusingBomb) "در حال خنثی‌سازی... ${formatPercent(pct)}" else "نگه دارید برای خنثی‌سازی بمب",
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                            color = NeonGreen
                        )
                    }
                }

                // Throwables row (Frag / Flash / EMP) launching real 3D projectiles
                val onThrow: (ThrowableType) -> Unit = { type ->
                    if (effectiveRenderMode == BattleRenderMode.ARCORE_3D) {
                        battleEngine.throwGear(
                            type = type,
                            launchRay = arController.latestCameraRay,
                            arenaOrigin = arController.arenaOriginWorld,
                            floorWorldY = arController.detectedFloorWorldY
                        )
                    } else {
                        battleEngine.throwGear(type)
                    }
                }
                val wideHud = LocalConfiguration.current.screenWidthDp >= 700
                val throwables: @Composable (Modifier) -> Unit = { slot ->
                    Row(
                        modifier = slot,
                        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally)
                    ) {
                        ThrowableChip(
                            type = ThrowableType.FRAG,
                            icon = Icons.Default.LocalFireDepartment,
                            remainingMs = uiState.cooldownFragMs,
                            onClick = { onThrow(ThrowableType.FRAG) }
                        )
                        ThrowableChip(
                            type = ThrowableType.FLASH,
                            icon = Icons.Default.FlashOn,
                            remainingMs = uiState.cooldownFlashMs,
                            onClick = { onThrow(ThrowableType.FLASH) }
                        )
                        ThrowableChip(
                            type = ThrowableType.EMP,
                            icon = Icons.Default.Bolt,
                            remainingMs = uiState.cooldownEmpMs,
                            onClick = { onThrow(ThrowableType.EMP) }
                        )
                    }
                }
                if (!wideHud) throwables(Modifier.fillMaxWidth())

                // Weapon info + Fire / Reload / Scope / Switch
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally)
                ) {
                    // Left cluster: Weapon Card + Switch
                    GlassCard(
                        borderColor = uiState.activeStats.beamColor.copy(alpha = 0.65f),
                        cornerRadius = 16.dp,
                        onClick = { battleEngine.switchWeapon() },
                        modifier = Modifier.testTag("switch_weapon_button")
                    ) {
                        Column(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp)
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    text = uiState.activeStats.weapon.code,
                                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                    color = uiState.activeStats.beamColor
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Icon(Icons.Default.SwapHoriz, "تعویض سلاح", tint = TextSecondary, modifier = Modifier.size(16.dp))
                            }
                            Text(
                                text = if (uiState.isReloading) {
                                    "تعویض خشاب ${(uiState.reloadProgress * 100).toInt().fa()}٪"
                                } else {
                                    "${uiState.activeAmmo.fa()} / ${uiState.activeStats.magSize.fa()}"
                                },
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                color = if (uiState.activeAmmo <= 3) TacticalRed else TextPrimary
                            )
                        }
                    }

                    if (wideHud) throwables(Modifier.weight(1f)) else Spacer(Modifier.weight(1f))

                    // Secondary actions: Flashlight, Scope & Reload
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        CircleHudAction(
                            icon = Icons.Default.FlashlightOn,
                            contentDesc = "چراغ تاکتیکی",
                            accent = if (uiState.flashBeamActive) NeonAmber else Color(0xFFBEC2D9),
                            onClick = { battleEngine.toggleFlashLight() },
                            tag = "flashlight_button"
                        )
                        CircleHudAction(
                            icon = Icons.Default.CenterFocusStrong,
                            contentDesc = "زوم دوربین",
                            accent = if (uiState.isScoped) NeonAmber else NeonCyan,
                            onClick = { battleEngine.toggleScope() },
                            tag = "scope_button"
                        )
                        CircleHudAction(
                            icon = Icons.Default.Refresh,
                            contentDesc = "تعویض خشاب",
                            accent = ElectricBlue,
                            onClick = { battleEngine.startReload() },
                            tag = "reload_button"
                        )
                    }

                    // Big Neon Trigger Fire Button
                    Box(
                        modifier = Modifier
                            .size(84.dp)
                            .clip(CircleShape)
                            .background(
                                Brush.radialGradient(
                                    colors = listOf(
                                        uiState.activeStats.beamColor.copy(alpha = 0.9f),
                                        ElectricBlue.copy(alpha = 0.85f)
                                    )
                                )
                            )
                            .border(3.dp, Color.White.copy(alpha = 0.75f), CircleShape)
                            .clickable {
                                if (effectiveRenderMode == BattleRenderMode.ARCORE_3D) {
                                    val ray = arController.latestCameraRay
                                    val muzzle = arController.latestMuzzleStart
                                    if (ray != null && muzzle != null) {
                                        battleEngine.fireSpatialRay(
                                            ray = ray,
                                            arenaOrigin = arController.arenaOriginWorld,
                                            bombWorldPos = arController.bombAnchorWorld,
                                            muzzleStartWorld = muzzle
                                        )
                                    } else {
                                        battleEngine.fire()
                                    }
                                } else {
                                    battleEngine.fire()
                                }
                            }
                            .testTag("fire_button"),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.GpsFixed,
                            contentDescription = "شلیک",
                            tint = CyberVoid,
                            modifier = Modifier.size(38.dp)
                        )
                    }
                }
                }
            }
        }

        // Pause Modal
        if (uiState.isPaused && uiState.summary == null) {
            AlertDialog(
                onDismissRequest = { battleEngine.togglePause(false) },
                properties = DialogProperties(dismissOnClickOutside = false),
                containerColor = CyberGlassStrong,
                title = { Text("توقف نبرد", color = TextPrimary, fontWeight = FontWeight.Bold) },
                text = { Text("می‌خواهید مأموریت را ادامه دهید یا به منوی اصلی بازگردید؟", color = TextSecondary) },
                confirmButton = {
                    NeonGradientButton(
                        text = "ادامه نبرد",
                        onClick = { battleEngine.togglePause(false) },
                        modifier = Modifier.testTag("resume_battle_button")
                    )
                },
                dismissButton = {
                    TextButton(onClick = onExitBattle) {
                        Text("خروج به منو", color = TacticalRed, fontWeight = FontWeight.Bold)
                    }
                }
            )
        }

        // Battle Summary Modal
        uiState.summary?.let { summary ->
            AlertDialog(
                onDismissRequest = onExitBattle,
                properties = DialogProperties(dismissOnClickOutside = false),
                containerColor = CyberGlassStrong,
                title = {
                    Text(
                        text = if (summary.victory) "مأموریت موفق!" else "نبرد به پایان رسید",
                        color = if (summary.victory) NeonGreen else TacticalRed,
                        fontWeight = FontWeight.Bold
                    )
                },
                text = {
                    Column(
                        modifier = Modifier.verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        val animFinalScore by animateIntAsState(
                            targetValue = summary.score,
                            animationSpec = tween(650, easing = FastOutSlowInEasing),
                            label = "sum_score"
                        )
                        val animXp by animateIntAsState(
                            targetValue = summary.xpEarned,
                            animationSpec = tween(720, easing = FastOutSlowInEasing),
                            label = "sum_xp"
                        )
                        val animCoins by animateIntAsState(
                            targetValue = summary.coinsEarned,
                            animationSpec = tween(780, easing = FastOutSlowInEasing),
                            label = "sum_coins"
                        )
                        SummaryRow("حالت نبرد", summary.mode.titleFa, NeonCyan)
                        SummaryRow(
                            "درجه سختی",
                            "${summary.difficulty.titleFa} (${summary.difficulty.rewardLabelFa})",
                            summary.difficulty.accentColor
                        )
                        SummaryRow("امتیاز نهایی", animFinalScore.fa(), TextPrimary)
                        SummaryRow("تعداد حذف", summary.eliminations.fa(), TextPrimary)
                        SummaryRow("هدشات", summary.headshots.fa(), TacticalRed)
                        SummaryRow("دقت تیراندازی", formatPercent(summary.accuracyPercent), ElectricBlue)
                        SummaryRow("پاداش XP", "+${animXp.fa()}", NeonCyan)
                        SummaryRow("سکه دریافتی", "+${animCoins.fa()}", NeonAmber)
                        Spacer(modifier = Modifier.height(4.dp))
                        val promoApp = RedlineApps.all[(summary.score + summary.eliminations) % RedlineApps.all.size]
                        RedlineCompactPromoCard(
                            app = promoApp,
                            labelFa = "اپلیکیشن دیگر ما"
                        )
                    }
                },
                confirmButton = {
                    NeonGradientButton(
                        text = "بازگشت به لابی",
                        onClick = onExitBattle,
                        modifier = Modifier.testTag("battle_summary_close_button")
                    )
                },
                dismissButton = {
                    TextButton(
                        onClick = {
                            arController.requestResetAnchors?.invoke()
                            battleEngine.startMatch(
                                mode = mode,
                                primaryStats = primaryStats,
                                secondaryStats = secondaryStats,
                                evenFooting = playerState.evenFooting,
                                difficulty = playerState.difficulty,
                                lowEffectsMode = playerState.lowEffectsMode
                            )
                        }
                    ) {
                        Text("بازی مجدد", color = NeonCyan, fontWeight = FontWeight.Bold)
                    }
                }
            )
        }
    }
}

@Composable
private fun SummaryRow(label: String, value: String, valueColor: Color) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(label, style = MaterialTheme.typography.bodyMedium, color = TextSecondary)
        Text(value, style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold), color = valueColor)
    }
}

@Composable
private fun ThrowableChip(
    type: ThrowableType,
    icon: ImageVector,
    remainingMs: Long,
    onClick: () -> Unit
) {
    val ready = remainingMs <= 0L
    val remainSec = ceil(remainingMs / 1000.0).toInt().coerceAtLeast(1)
    GlassCard(
        borderColor = if (ready) type.accentColor else Color(0x44FFFFFF),
        containerColor = if (ready) type.accentColor.copy(alpha = 0.22f) else Color(0x88181B28),
        cornerRadius = 14.dp,
        onClick = if (ready) onClick else null,
        modifier = Modifier.testTag("throwable_${type.id}")
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = icon,
                contentDescription = type.titleFa,
                tint = if (ready) type.accentColor else TextSecondary,
                modifier = Modifier.size(18.dp)
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = if (ready) type.titleFa else "${remainSec.fa()}ث",
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                color = if (ready) TextPrimary else TextSecondary
            )
        }
    }
}

@Composable
private fun CircleHudAction(
    icon: ImageVector,
    contentDesc: String,
    accent: Color,
    onClick: () -> Unit,
    tag: String
) {
    Box(
        modifier = Modifier
            .size(48.dp)
            .clip(CircleShape)
            .background(Color(0xC00A1B33))
            .border(1.5.dp, accent.copy(alpha = 0.7f), CircleShape)
            .clickable(onClick = onClick)
            .testTag(tag),
        contentAlignment = Alignment.Center
    ) {
        Icon(icon, contentDescription = contentDesc, tint = accent, modifier = Modifier.size(22.dp))
    }
}

@Composable
private fun CameraPermissionGate(
    onGrantClick: () -> Unit,
    onVirtualArenaClick: () -> Unit,
    onBackClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(CyberVoid)
    ) {
        Image(
            painter = painterResource(id = R.drawable.img_virtual_arena),
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize()
        )
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(CyberVoid.copy(alpha = 0.72f))
        )
        Column(
            modifier = Modifier
                .fillMaxSize()
                .safeDrawingPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp, vertical = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            GlassCard(
                borderColor = NeonCyan,
                containerColor = CyberGlassStrong,
                cornerRadius = 24.dp,
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 520.dp)
            ) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Icon(
                        imageVector = Icons.Default.Videocam,
                        contentDescription = null,
                        tint = NeonCyan,
                        modifier = Modifier.size(44.dp)
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = stringResource(R.string.camera_permission_title),
                        style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                        color = TextPrimary,
                        textAlign = TextAlign.Center
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = stringResource(R.string.camera_permission_desc),
                        style = MaterialTheme.typography.bodyMedium,
                        color = TextSecondary,
                        textAlign = TextAlign.Center
                    )
                    Spacer(modifier = Modifier.height(14.dp))
                    NeonGradientButton(
                        text = stringResource(R.string.camera_grant_btn),
                        icon = Icons.Default.Security,
                        onClick = onGrantClick,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("grant_camera_button")
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    NeonGradientButton(
                        text = stringResource(R.string.virtual_arena_btn),
                        colors = listOf(Color(0xFF1A3A63), Color(0xFF122847)),
                        contentColor = NeonCyan,
                        onClick = onVirtualArenaClick,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("enter_virtual_arena_button")
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    TextButton(onClick = onBackClick) {
                        Text("بازگشت", color = TextSecondary)
                    }
                }
            }
        }
    }
}

@Composable
private fun CameraLivePreview(
    onCameraError: () -> Unit,
    modifier: Modifier = Modifier
) {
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

        try {
            val cameraProviderFuture = ProcessCameraProvider.getInstance(context)
            cameraProviderFuture.addListener({
                if (disposed) return@addListener
                try {
                    val cameraProvider = cameraProviderFuture.get()
                    boundProvider = cameraProvider
                    val preview = Preview.Builder()
                        .setTargetRotation(currentRotation())
                        .build()
                        .also {
                            it.surfaceProvider = previewView.surfaceProvider
                        }
                    previewUseCase = preview
                    val selector = CameraSelector.DEFAULT_BACK_CAMERA
                    cameraProvider.unbindAll()
                    cameraProvider.bindToLifecycle(lifecycleOwner, selector, preview)
                } catch (_: Exception) {
                    onCameraError()
                }
            }, ContextCompat.getMainExecutor(context))
        } catch (_: Exception) {
            onCameraError()
        }
        onDispose {
            disposed = true
            displayManager?.unregisterDisplayListener(displayListener)
            try {
                boundProvider?.unbindAll()
            } catch (_: Exception) {}
        }
    }

    AndroidView(
        modifier = modifier,
        factory = { previewView }
    )
}
