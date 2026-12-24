package com.example.ui.screens.multiplayer

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.PlayerState
import com.example.game.SoundAndHaptics
import com.example.game.lan.LanScreenPhase
import com.example.game.lan.MultiplayerCoordinator
import com.example.model.WeaponComputedStats
import com.example.ui.components.CyberBackdrop

@Composable
fun MultiplayerRootFlow(
    playerState: PlayerState,
    soundAndHaptics: SoundAndHaptics,
    onExitToMain: () -> Unit
) {
    val context = LocalContext.current
    val coordinator = remember(context, soundAndHaptics) {
        MultiplayerCoordinator(context, soundAndHaptics)
    }
    val uiState by coordinator.state.collectAsStateWithLifecycle()

    val primaryStats = remember(playerState.primaryWeapon, playerState.weaponLoadouts, playerState.evenFooting) {
        WeaponComputedStats.compute(
            playerState.primaryWeapon,
            playerState.loadoutFor(playerState.primaryWeapon),
            playerState.evenFooting
        )
    }

    var hasCameraPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
                PackageManager.PERMISSION_GRANTED
        )
    }
    val permLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted -> hasCameraPermission = granted }

    LaunchedEffect(Unit) {
        coordinator.startDiscovery()
    }
    LaunchedEffect(uiState.phase) {
        if (uiState.phase == LanScreenPhase.BATTLE && !hasCameraPermission) {
            permLauncher.launch(Manifest.permission.CAMERA)
        }
    }

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner, coordinator, context) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_STOP -> coordinator.onAppBackgrounded()
                Lifecycle.Event.ON_START -> coordinator.onAppForegrounded()
                Lifecycle.Event.ON_RESUME -> {
                    hasCameraPermission = ContextCompat.checkSelfPermission(
                        context,
                        Manifest.permission.CAMERA
                    ) == PackageManager.PERMISSION_GRANTED
                }
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            coordinator.release()
        }
    }

    BackHandler {
        when (uiState.phase) {
            LanScreenPhase.HUB -> {
                coordinator.leaveRoom()
                onExitToMain()
            }
            LanScreenPhase.ROOM_LOBBY, LanScreenPhase.BATTLE -> {
                coordinator.leaveRoom()
                coordinator.startDiscovery()
            }
        }
    }

    CyberBackdrop(modifier = Modifier.fillMaxSize()) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .then(
                    if (uiState.phase != LanScreenPhase.BATTLE) {
                        Modifier
                            .windowInsetsPadding(WindowInsets.statusBars)
                            .windowInsetsPadding(WindowInsets.navigationBars)
                            .windowInsetsPadding(WindowInsets.displayCutout.only(WindowInsetsSides.Horizontal))
                    } else Modifier
                )
        ) {
            when (uiState.phase) {
                LanScreenPhase.HUB -> MultiplayerHubScreen(
                    uiState = uiState,
                    defaultCallsign = playerState.callsign,
                    onCreateRoom = { name -> coordinator.createRoom(name, primaryStats) },
                    onJoinRoom = { ip, port, code, name ->
                        coordinator.joinRoom(ip, port, code, name, primaryStats)
                    },
                    onJoinQrPayload = { raw, name ->
                        coordinator.joinFromQrText(raw, name, primaryStats)
                    },
                    onRefreshScan = { coordinator.startDiscovery() },
                    onDismissError = { coordinator.dismissError() },
                    onBack = {
                        coordinator.leaveRoom()
                        onExitToMain()
                    }
                )

                LanScreenPhase.ROOM_LOBBY -> MultiplayerLobbyScreen(
                    uiState = uiState,
                    onToggleReady = coordinator::toggleReady,
                    onSelectMode = { coordinator.configureRoom(mode = it) },
                    onSelectWinCondition = { coordinator.configureRoom(winCondition = it) },
                    onSelectDuration = { coordinator.configureRoom(durationSec = it) },
                    onSelectDifficulty = { coordinator.configureRoom(difficulty = it) },
                    onKickPlayer = coordinator::kickPlayer,
                    onStartMatch = coordinator::startMatch,
                    onLeaveRoom = {
                        coordinator.leaveRoom()
                        coordinator.startDiscovery()
                    }
                )

                LanScreenPhase.BATTLE -> MultiplayerBattleScreen(
                    uiState = uiState,
                    weaponStats = primaryStats,
                    hasCameraPermission = hasCameraPermission,
                    onRequestCameraPermission = {
                        permLauncher.launch(Manifest.permission.CAMERA)
                    },
                    onPoseUpdate = { pos, yaw, pitch ->
                        coordinator.updateLocalPose(
                            rawLocalPos = pos,
                            rawLocalYawDeg = yaw,
                            pitchDeg = pitch,
                            weaponCode = primaryStats.weapon.code,
                            hasTranslation = false
                        )
                    },
                    onFire = { origin, dir ->
                        coordinator.fire(
                            rawLocalOrigin = origin,
                            rawLocalDir = dir,
                            weaponStats = primaryStats,
                            hasOrigin = false
                        )
                    },
                    onReload = { coordinator.reload(primaryStats) },
                    onRevive = coordinator::reviveTeammate,
                    onCalibrateHere = coordinator::calibrateHere,
                    onResetCalibration = coordinator::resetCalibration,
                    onRematch = coordinator::requestRematch,
                    onReturnToLobby = coordinator::returnToLobbyFromMatch,
                    onExitRoom = {
                        coordinator.leaveRoom()
                        coordinator.startDiscovery()
                    }
                )
            }
        }
    }
}
