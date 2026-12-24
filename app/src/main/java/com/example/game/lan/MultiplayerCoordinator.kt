package com.example.game.lan

import android.content.Context
import com.example.game.SoundAndHaptics
import com.example.game.ar.Vec3
import com.example.model.DifficultyLevel
import com.example.model.WeaponComputedStats
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * Lifecycle-safe coordinator uniting LanDiscovery, LanHostServer, and LanClient
 * into a single reactive StateFlow<LanUiState> for Compose multiplayer screens.
 */
class MultiplayerCoordinator(
    context: Context,
    private val soundAndHaptics: SoundAndHaptics
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val discovery = LanDiscovery(context.applicationContext, scope)

    private val _state = MutableStateFlow(LanUiState())
    val state: StateFlow<LanUiState> = _state.asStateFlow()

    @Volatile
    private var dismissedFinishedMatchId: String = ""

    @Volatile
    private var lastSubmittedRawPose: Vec3 = Vec3.ZERO

    init {
        discovery.startNetworkMonitoring { available, ips ->
            _state.update { curr ->
                val banner = if (!available && curr.role != LanRole.NONE) {
                    "اتصال Wi-Fi / هات‌اسپات قطع شد"
                } else if (available && curr.statusBannerFa == "اتصال Wi-Fi / هات‌اسپات قطع شد") {
                    null
                } else {
                    curr.statusBannerFa
                }
                curr.copy(
                    isLanAvailable = available,
                    localIpAddresses = ips,
                    statusBannerFa = banner
                )
            }
            if (_state.value.role == LanRole.HOST && ips.isNotEmpty()) {
                hostServer.updateHostIp(ips.first())
            }
        }
    }

    private val hostServer: LanHostServer = LanHostServer(
        scope = scope,
        onRoomUpdated = { room ->
            _state.update { curr ->
                val phase = if (room.inMatch) LanScreenPhase.BATTLE
                else if (curr.role == LanRole.HOST) LanScreenPhase.ROOM_LOBBY
                else curr.phase
                curr.copy(room = room, phase = phase, connectionState = LanConnectionState.CONNECTED)
            }
        },
        onBattleUpdated = { snap ->
            val now = System.currentTimeMillis()
            _state.update {
                it.copy(
                    battle = snap,
                    phase = LanScreenPhase.BATTLE,
                    lastSnapshotReceivedMs = now,
                    lastPoseReceivedMs = hostServer.lastRemotePoseReceivedMs,
                    tcpConnected = hostServer.hasConnectedRemoteTcp(),
                    udpActive = hostServer.hasRemoteUdpPeer()
                )
            }
        },
        onCombatEvent = { ev -> handleCombatEvent(ev) },
        onError = { msg -> _state.update { it.copy(errorFa = msg) } }
    )

    private val client: LanClient = LanClient(
        scope = scope,
        onConnectionChanged = { conn ->
            val shouldRestartDiscovery =
                conn == LanConnectionState.HOST_LEFT || conn == LanConnectionState.KICKED
            _state.update { curr ->
                when (conn) {
                    LanConnectionState.HOST_LEFT -> LanUiState(
                        phase = LanScreenPhase.HUB,
                        role = LanRole.NONE,
                        connectionState = LanConnectionState.HOST_LEFT,
                        localIpAddresses = curr.localIpAddresses,
                        isLanAvailable = curr.isLanAvailable,
                        calibration = curr.calibration,
                        statusBannerFa = "میزبان اتاق را ترک کرد",
                        errorFa = curr.errorFa
                    )
                    LanConnectionState.KICKED -> LanUiState(
                        phase = LanScreenPhase.HUB,
                        role = LanRole.NONE,
                        connectionState = LanConnectionState.KICKED,
                        localIpAddresses = curr.localIpAddresses,
                        isLanAvailable = curr.isLanAvailable,
                        calibration = curr.calibration,
                        statusBannerFa = "شما از اتاق خارج شدید",
                        errorFa = curr.errorFa
                    )
                    LanConnectionState.RECONNECTING -> curr.copy(
                        connectionState = conn,
                        statusBannerFa = "ارتباط قطع شد، در حال تلاش مجدد..."
                    )
                    LanConnectionState.CONNECTED -> curr.copy(
                        connectionState = conn,
                        statusBannerFa = null
                    )
                    else -> curr.copy(connectionState = conn)
                }
            }
            if (shouldRestartDiscovery) {
                dismissedFinishedMatchId = ""
                startDiscovery()
            }
        },
        onRoomUpdated = { room ->
            if (!room.inMatch) {
                dismissedFinishedMatchId = ""
            }
            _state.update { curr ->
                val stayInLobbyForDismissed =
                    room.inMatch && room.matchId.isNotBlank() && room.matchId == dismissedFinishedMatchId
                val nextPhase = when {
                    stayInLobbyForDismissed -> LanScreenPhase.ROOM_LOBBY
                    room.inMatch -> LanScreenPhase.BATTLE
                    curr.role == LanRole.CLIENT && curr.connectionState == LanConnectionState.CONNECTED -> LanScreenPhase.ROOM_LOBBY
                    else -> curr.phase
                }
                curr.copy(
                    room = room,
                    battle = if (!room.inMatch || stayInLobbyForDismissed) null else curr.battle,
                    localPlayerId = clientLocalIdOrCurrent(curr.localPlayerId),
                    phase = nextPhase,
                    errorFa = null
                )
            }
        },
        onMatchStarted = { room ->
            dismissedFinishedMatchId = ""
            _state.update {
                it.copy(
                    room = room,
                    phase = LanScreenPhase.BATTLE,
                    battle = null,
                    recentEvents = emptyList(),
                    errorFa = null,
                    statusBannerFa = null,
                    localAmmo = it.localMagSize,
                    isReloading = false
                )
            }
        },
        onBattleUpdated = { snap ->
            if (snap.isFinished && snap.matchId.isNotBlank() && snap.matchId == dismissedFinishedMatchId) {
                return@LanClient
            }
            val now = System.currentTimeMillis()
            _state.update { curr ->
                curr.copy(
                    battle = snap,
                    phase = LanScreenPhase.BATTLE,
                    lastSnapshotReceivedMs = client.lastSnapshotReceivedMs.takeIf { it > 0L } ?: now,
                    lastPoseReceivedMs = now,
                    tcpConnected = client.isTcpConnected,
                    udpActive = client.udpSnapshotReceived
                )
            }
        },
        onCombatEvent = { ev -> handleCombatEvent(ev) },
        onError = { msg -> _state.update { it.copy(errorFa = msg) } }
    )

    private fun clientLocalIdOrCurrent(fallback: String): String =
        client.localPlayerId.ifBlank { fallback }

    fun refreshNetworkInfo() {
        val ips = discovery.getLocalLanIpv4Addresses()
        val available = discovery.isWifiOrHotspotLikelyActive()
        _state.update {
            it.copy(
                localIpAddresses = ips,
                isLanAvailable = available
            )
        }
        if (_state.value.role == LanRole.HOST && ips.isNotEmpty()) {
            hostServer.updateHostIp(ips.first())
        }
    }

    fun startDiscovery() {
        refreshNetworkInfo()
        _state.update { it.copy(isDiscovering = true, errorFa = null) }
        discovery.startScanning { hosts ->
            _state.update { it.copy(discoveredHosts = hosts) }
        }
    }

    fun stopDiscovery() {
        discovery.stopScanning()
        _state.update { it.copy(isDiscovering = false) }
    }

    fun onAppBackgrounded() {
        if (_state.value.phase == LanScreenPhase.HUB) {
            stopDiscovery()
        }
    }

    fun onAppForegrounded() {
        refreshNetworkInfo()
        if (_state.value.phase == LanScreenPhase.HUB && _state.value.role == LanRole.NONE) {
            startDiscovery()
        }
    }

    fun createRoom(callsign: String, primaryStats: WeaponComputedStats) {
        refreshNetworkInfo()
        stopDiscovery()
        val hostIp = discovery.getLocalLanIpv4Addresses().firstOrNull() ?: "192.168.43.1"
        val created = hostServer.start(hostIp, callsign, primaryStats.weapon.code) ?: return
        discovery.startHostAdvertising(
            roomProvider = { hostServer.currentRoom() },
            hostNameProvider = { hostServer.hostCallsign() }
        )
        _state.update {
            it.copy(
                role = LanRole.HOST,
                phase = LanScreenPhase.ROOM_LOBBY,
                connectionState = LanConnectionState.CONNECTED,
                localPlayerId = created.hostId,
                room = created,
                battle = null,
                recentEvents = emptyList(),
                localMagSize = primaryStats.magSize,
                localAmmo = primaryStats.magSize,
                errorFa = null,
                statusBannerFa = null
            )
        }
    }

    fun joinRoom(
        ip: String,
        port: Int,
        code: String,
        callsign: String,
        primaryStats: WeaponComputedStats
    ) {
        val cleanIp = ip.trim()
        val cleanCode = LanProtocol.normalizeRoomCode(code)
        if (!LanProtocol.isValidIpv4(cleanIp)) {
            _state.update { it.copy(errorFa = "آدرس IP میزبان معتبر نیست (مثال: 192.168.43.1)") }
            return
        }
        if (!LanProtocol.isValidRoomCode(cleanCode)) {
            _state.update { it.copy(errorFa = "کد اتاق باید ۴ کاراکتر معتبر باشد") }
            return
        }
        stopDiscovery()
        _state.update {
            it.copy(
                role = LanRole.CLIENT,
                connectionState = LanConnectionState.CONNECTING,
                localMagSize = primaryStats.magSize,
                localAmmo = primaryStats.magSize,
                errorFa = null,
                statusBannerFa = "در حال اتصال به $cleanIp ..."
            )
        }
        client.connect(cleanIp, port, cleanCode, callsign, primaryStats.weapon.code)
    }

    fun joinFromQrText(raw: String, callsign: String, primaryStats: WeaponComputedStats) {
        val parsed = LanProtocol.parseQrPayload(raw)
        if (parsed == null) {
            _state.update { it.copy(errorFa = "متن کد QR اتاق نامعتبر است") }
            return
        }
        val (code, ip, port) = parsed
        joinRoom(ip, port, code, callsign, primaryStats)
    }

    fun toggleReady() {
        val curr = _state.value
        val me = curr.room.players.firstOrNull { it.playerId == curr.localPlayerId } ?: return
        val next = !me.isReady
        if (curr.role == LanRole.HOST) {
            hostServer.hostSetReady(next)
        } else if (curr.role == LanRole.CLIENT) {
            client.sendReady(next)
        }
    }

    fun configureRoom(
        mode: LanMatchMode = _state.value.room.matchMode,
        winCondition: PvpWinCondition = _state.value.room.winCondition,
        durationSec: Int = _state.value.room.matchDurationSec,
        difficulty: DifficultyLevel = _state.value.room.difficulty
    ) {
        if (_state.value.role != LanRole.HOST) return
        hostServer.hostConfigureRoom(mode, winCondition, durationSec, difficulty)
    }

    fun kickPlayer(playerId: String) {
        if (_state.value.role != LanRole.HOST) return
        hostServer.hostKickPlayer(playerId)
    }

    fun startMatch() {
        if (_state.value.role != LanRole.HOST) return
        dismissedFinishedMatchId = ""
        if (hostServer.hostStartMatch()) {
            _state.update {
                it.copy(
                    localAmmo = it.localMagSize,
                    isReloading = false,
                    recentEvents = emptyList(),
                    errorFa = null
                )
            }
        }
    }

    fun requestRematch() {
        if (_state.value.role == LanRole.HOST) {
            dismissedFinishedMatchId = ""
            hostServer.hostRematch()
            _state.update { it.copy(localAmmo = it.localMagSize, isReloading = false, recentEvents = emptyList()) }
        }
    }

    fun returnToLobbyFromMatch() {
        if (_state.value.role == LanRole.HOST) {
            dismissedFinishedMatchId = ""
            hostServer.returnToLobby()
        } else {
            val finishedId = _state.value.battle?.matchId?.ifBlank { _state.value.room.matchId }.orEmpty()
            dismissedFinishedMatchId = finishedId
            _state.update { it.copy(phase = LanScreenPhase.ROOM_LOBBY, battle = null) }
        }
    }

    /**
     * Converts raw device-local pose into shared room coordinates EXACTLY ONCE.
     * Never pass host-echoed shared coordinates into this method.
     *
     * When [hasTranslation] is false (orientation-only 3DoF mode without ARCore 6DoF),
     * the server preserves its assigned spawn position so players do not collapse to (0,0,0).
     */
    fun updateLocalPose(
        rawLocalPos: Vec3,
        rawLocalYawDeg: Float,
        pitchDeg: Float,
        weaponCode: String,
        hasTranslation: Boolean = false
    ) {
        if (!LanProtocol.isFiniteVec3(rawLocalPos) || !rawLocalYawDeg.isFinite() || !pitchDeg.isFinite()) return
        lastSubmittedRawPose = rawLocalPos
        val curr = _state.value
        val cal = curr.calibration
        val sharedPos = cal.toSharedPos(rawLocalPos)
        val sharedYaw = cal.toSharedYaw(rawLocalYawDeg)
        val now = System.currentTimeMillis()
        if (curr.role == LanRole.HOST) {
            hostServer.hostUpdatePose(sharedPos, sharedYaw, pitchDeg, weaponCode, hasPos = hasTranslation)
            _state.update {
                it.copy(
                    rawLocalPos = rawLocalPos,
                    rawLocalYawDeg = rawLocalYawDeg,
                    hasLocalTranslation = hasTranslation,
                    lastPoseSentMs = now,
                    lastPoseReceivedMs = hostServer.lastRemotePoseReceivedMs,
                    tcpConnected = hostServer.hasConnectedRemoteTcp(),
                    udpActive = hostServer.hasRemoteUdpPeer()
                )
            }
        } else if (curr.role == LanRole.CLIENT) {
            client.sendPose(sharedPos, sharedYaw, pitchDeg, weaponCode, hasPos = hasTranslation)
            _state.update {
                it.copy(
                    rawLocalPos = rawLocalPos,
                    rawLocalYawDeg = rawLocalYawDeg,
                    hasLocalTranslation = hasTranslation,
                    lastPoseSentMs = client.lastPoseSentMs.takeIf { ts -> ts > 0L } ?: now,
                    tcpConnected = client.isTcpConnected,
                    udpActive = client.udpSnapshotReceived
                )
            }
        }
    }

    fun fire(
        rawLocalOrigin: Vec3,
        rawLocalDir: Vec3,
        weaponStats: WeaponComputedStats,
        hasOrigin: Boolean = false
    ) {
        val curr = _state.value
        if (curr.isReloading) return
        if (curr.localAmmo <= 0) {
            reload(weaponStats)
            return
        }
        if (!LanProtocol.isFiniteVec3(rawLocalOrigin) || !LanProtocol.isFiniteVec3(rawLocalDir)) return
        val cal = curr.calibration
        val sharedOrigin = cal.toSharedPos(rawLocalOrigin)
        val sharedDir = cal.toSharedDir(rawLocalDir)

        soundAndHaptics.playShot(weaponStats.weapon.category)
        _state.update {
            it.copy(
                localAmmo = (it.localAmmo - 1).coerceAtLeast(0),
                tracerAlpha = 1f
            )
        }
        scope.launch {
            delay(95L)
            _state.update { it.copy(tracerAlpha = 0f) }
        }

        if (curr.role == LanRole.HOST) {
            hostServer.hostFire(sharedOrigin, sharedDir, weaponStats.weapon.code, hasOrigin = hasOrigin)
        } else if (curr.role == LanRole.CLIENT) {
            client.sendFire(sharedOrigin, sharedDir, weaponStats.weapon.code, hasOrigin = hasOrigin)
        }
    }

    fun reload(weaponStats: WeaponComputedStats) {
        if (_state.value.isReloading) return
        soundAndHaptics.playReload()
        _state.update { it.copy(isReloading = true) }
        scope.launch {
            delay(weaponStats.reloadMs.coerceIn(600L, 2800L))
            _state.update {
                it.copy(
                    isReloading = false,
                    localMagSize = weaponStats.magSize,
                    localAmmo = weaponStats.magSize
                )
            }
        }
    }

    fun reviveTeammate(targetPlayerId: String) {
        if (_state.value.role == LanRole.HOST) {
            hostServer.hostRevive(targetPlayerId)
        } else if (_state.value.role == LanRole.CLIENT) {
            client.sendRevive(targetPlayerId)
        }
    }

    fun calibrateHere(localPos: Vec3, localYawDeg: Float) {
        _state.update {
            it.copy(
                calibration = LanCalibrationState(
                    isCalibrated = true,
                    originOffset = localPos,
                    yawOffsetDeg = localYawDeg,
                    statusFa = "مبدأ و جهت دوربین روی نقطه مرجع کالیبره شد"
                )
            )
        }
    }

    fun resetCalibration() {
        _state.update {
            it.copy(
                calibration = LanCalibrationState(
                    isCalibrated = false,
                    originOffset = Vec3.ZERO,
                    yawOffsetDeg = 0f,
                    statusFa = "کالیبراسیون بازنشانی شد — دوباره تنظیم کنید"
                )
            )
        }
    }

    fun dismissError() {
        _state.update { it.copy(errorFa = null) }
    }

    fun leaveRoom() {
        discovery.stopHostAdvertising()
        if (_state.value.role == LanRole.HOST) {
            hostServer.stop()
        } else if (_state.value.role == LanRole.CLIENT) {
            client.disconnect(sendLeave = true)
        }
        _state.update {
            LanUiState(
                localIpAddresses = it.localIpAddresses,
                isLanAvailable = it.isLanAvailable,
                calibration = it.calibration
            )
        }
    }

    fun release() {
        leaveRoom()
        discovery.release()
        scope.cancel()
    }

    private fun handleCombatEvent(ev: LanCombatEvent) {
        val localId = _state.value.localPlayerId
        when (ev.type) {
            "HIT" -> {
                if (ev.actorId == localId) {
                    soundAndHaptics.playHit(ev.labelFa.contains("هدشات"))
                    _state.update { it.copy(hitMarkerAlpha = 1f) }
                    scope.launch {
                        delay(180L)
                        _state.update { it.copy(hitMarkerAlpha = 0f) }
                    }
                }
                if (ev.targetId == localId) {
                    soundAndHaptics.playDamage()
                    _state.update { it.copy(damageFlashAlpha = 0.7f) }
                    scope.launch {
                        delay(220L)
                        _state.update { it.copy(damageFlashAlpha = 0f) }
                    }
                }
            }
            "KILL" -> soundAndHaptics.playExplosion()
            "BOSS_PHASE" -> soundAndHaptics.playBossPhaseAlert()
            "REVIVE" -> soundAndHaptics.playDropOpen()
        }
        _state.update { curr ->
            curr.copy(recentEvents = (listOf(ev) + curr.recentEvents).take(5))
        }
    }
}
