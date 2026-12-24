package com.example.game.lan

import com.example.game.EntityKind
import com.example.game.ar.SpatialRay
import com.example.game.ar.Vec3
import com.example.model.DifficultyLevel
import com.example.model.WeaponId
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import org.json.JSONObject
import java.io.BufferedReader
import java.io.BufferedWriter
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.net.Socket
import java.util.ArrayDeque
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicLong
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

/**
 * Pure-Kotlin authoritative LAN Host server running TCP (reliable room/combat actions)
 * and UDP (fast pose & battle snapshot streaming) over local Wi-Fi or Hotspot.
 *
 * Security & fairness invariants:
 * - Room code + protocol version + max 4 players enforced on JOIN_REQ.
 * - Per-player random sessionToken required on every authenticated message.
 * - Client NEVER sends damage, kills, or score; host validates cooldown, ray intersection,
 *   weapon damage, and match outcomes authoritatively.
 */
class LanHostServer(
    private val scope: CoroutineScope,
    private val onRoomUpdated: (LanRoomSnapshot) -> Unit,
    private val onBattleUpdated: (LanBattleSnapshot) -> Unit,
    private val onCombatEvent: (LanCombatEvent) -> Unit,
    private val onError: (String) -> Unit,
    private val tcpPort: Int = LanConstants.LAN_TCP_PORT,
    private val udpPort: Int = LanConstants.LAN_UDP_GAME_PORT
) {
    private class HostSlot(
        val playerId: String,
        val lockedWeaponCode: String,
        @Volatile var info: LanPlayerInfo,
        val sessionToken: String,
        val isHost: Boolean,
        @Volatile var clientIp: String = "",
        @Volatile var tcpSocket: Socket? = null,
        @Volatile var serialWriter: SerialTcpWriter? = null,
        @Volatile var udpAddress: InetSocketAddress? = null,
        @Volatile var lastSeenMs: Long = System.currentTimeMillis(),
        @Volatile var lastFireMs: Long = 0L,
        @Volatile var lastPoseMs: Long = 0L,
        @Volatile var lastReadyMs: Long = 0L,
        @Volatile var lastPingReceivedMs: Long = 0L,
        @Volatile var lastReviveMs: Long = 0L,
        @Volatile var respawnTimerMs: Long = 0L,
        val channelSeq: ChannelSequenceFilter = ChannelSequenceFilter(64L)
    )

    private class SimEnemy(
        val id: Long,
        val kind: EntityKind,
        var orbitYawDeg: Float,
        var orbitPitchDeg: Float,
        var distanceMeters: Float,
        var driftSpeedDeg: Float,
        var bobPhase: Float,
        var hp: Int,
        val maxHp: Int,
        var shield: Int,
        val maxShield: Int,
        var bossPhase: Int = 1,
        var attackCooldownMs: Long = 2200L,
        var hitFlashMs: Long = 0L,
        var pos: Vec3 = Vec3.fromSpherical(orbitYawDeg, orbitPitchDeg, distanceMeters),
        val hitRadiusMeters: Float = 0.45f
    ) {
        fun toSnapshot(): LanEnemySnapshot = LanEnemySnapshot(
            id = id,
            kind = kind,
            pos = pos,
            yawDeg = orbitYawDeg,
            pitchDeg = orbitPitchDeg,
            hp = hp,
            maxHp = maxHp,
            shield = shield,
            maxShield = maxShield,
            bossPhase = bossPhase,
            hitFlashMs = hitFlashMs
        )
    }

    private val lock = Any()
    private val slots = LinkedHashMap<String, HostSlot>()
    private val enemies = mutableListOf<SimEnemy>()
    private val joinAttemptsByIp = ConcurrentHashMap<String, ArrayDeque<Long>>()
    private val nextEntityId = AtomicLong(1L)
    private val nextEventId = AtomicLong(1L)
    private val snapshotSeq = AtomicLong(1L)
    private val playerCounter = AtomicLong(2L)

    private var serverSocket: ServerSocket? = null
    private var udpSocket: DatagramSocket? = null
    private var acceptJob: Job? = null
    private var udpJob: Job? = null
    private var simJob: Job? = null
    private var heartbeatJob: Job? = null

    @Volatile
    private var running = false

    @Volatile
    private var roomSnapshot = LanRoomSnapshot()

    @Volatile
    private var battleSnapshot: LanBattleSnapshot? = null

    @Volatile
    private var battleTimerMs: Long = 180_000L

    @Volatile
    private var matchFinished: Boolean = false

    @Volatile
    private var matchVictory: Boolean = false

    @Volatile
    private var matchWinnerId: String = ""

    @Volatile
    private var matchWinnerReasonFa: String = ""

    @Volatile
    private var currentWave: Int = 1

    @Volatile
    private var teamScore: Int = 0

    @Volatile
    private var lastSnapshotPushMs: Long = 0L

    @Volatile
    var lastRemotePoseReceivedMs: Long = 0L
        private set

    fun hasRemoteUdpPeer(): Boolean = synchronized(lock) {
        slots.values.any { !it.isHost && it.udpAddress != null }
    }

    fun hasConnectedRemoteTcp(): Boolean = synchronized(lock) {
        slots.values.any { !it.isHost && it.info.isConnected && it.tcpSocket != null }
    }

    fun currentRoom(): LanRoomSnapshot? = if (running) roomSnapshot else null

    fun hostCallsign(): String = synchronized(lock) {
        slots.values.firstOrNull { it.isHost }?.info?.callsign ?: "میزبان"
    }

    fun start(hostIp: String, hostCallsign: String, weaponCode: String): LanRoomSnapshot? {
        stop()
        return try {
            val roomId = "r_${LanProtocol.generateToken(4)}"
            val roomCode = LanProtocol.generateRoomCode()
            val tcp = ServerSocket().apply {
                reuseAddress = true
                bind(InetSocketAddress(tcpPort))
            }
            val udp = DatagramSocket(null).apply {
                reuseAddress = true
                bind(InetSocketAddress(udpPort))
            }
            serverSocket = tcp
            udpSocket = udp
            running = true
            joinAttemptsByIp.clear()

            val normalizedHostWpn = normalizeWeaponCode(weaponCode)
            val hostInfo = LanPlayerInfo(
                playerId = "host_1",
                callsign = LanProtocol.sanitizeCallsign(hostCallsign),
                isHost = true,
                isReady = true,
                isConnected = true,
                weaponCode = normalizedHostWpn
            )
            val hostSlot = HostSlot(
                playerId = hostInfo.playerId,
                lockedWeaponCode = normalizedHostWpn,
                info = hostInfo,
                sessionToken = LanProtocol.generateToken(12),
                isHost = true,
                clientIp = hostIp
            )

            synchronized(lock) {
                slots.clear()
                enemies.clear()
                slots[hostInfo.playerId] = hostSlot
                roomSnapshot = LanRoomSnapshot(
                    roomId = roomId,
                    roomCode = roomCode,
                    hostIp = hostIp,
                    hostPort = tcpPort,
                    hostId = hostInfo.playerId,
                    matchId = "",
                    matchMode = LanMatchMode.COOP,
                    winCondition = PvpWinCondition.MOST_KILLS,
                    difficulty = DifficultyLevel.NORMAL,
                    matchDurationSec = 180,
                    maxPlayers = LanConstants.LAN_MAX_PLAYERS,
                    inMatch = false,
                    players = listOf(hostInfo)
                )
            }

            acceptJob = scope.launch(Dispatchers.IO) { runTcpAcceptLoop(tcp) }
            udpJob = scope.launch(Dispatchers.IO) { runUdpReceiveLoop(udp) }
            heartbeatJob = scope.launch(Dispatchers.IO) { runHeartbeatLoop() }

            onRoomUpdated(roomSnapshot)
            roomSnapshot
        } catch (e: Exception) {
            stop()
            onError("ساخت اتاق ممکن نشد: پورت محلی مشغول است یا شبکه در دسترس نیست")
            null
        }
    }

    fun updateHostIp(newIp: String) {
        if (!running || !LanProtocol.isValidIpv4(newIp)) return
        synchronized(lock) {
            if (roomSnapshot.hostIp == newIp) return
            roomSnapshot = roomSnapshot.copy(hostIp = newIp)
        }
        broadcastRoomSnapshot()
    }

    fun hostSetReady(ready: Boolean) {
        synchronized(lock) {
            val slot = slots["host_1"] ?: return
            slot.info = slot.info.copy(isReady = ready)
        }
        broadcastRoomSnapshot()
    }

    fun hostConfigureRoom(
        mode: LanMatchMode,
        winCondition: PvpWinCondition,
        durationSec: Int,
        difficulty: DifficultyLevel
    ) {
        synchronized(lock) {
            if (roomSnapshot.inMatch) return
            roomSnapshot = roomSnapshot.copy(
                matchMode = mode,
                winCondition = winCondition,
                matchDurationSec = durationSec.coerceIn(60, 420),
                difficulty = difficulty
            )
        }
        broadcastRoomSnapshot()
    }

    fun hostKickPlayer(targetPlayerId: String) {
        val (kicked, roomId) = synchronized(lock) {
            val slot = slots[targetPlayerId] ?: return
            if (slot.isHost) return
            slots.remove(targetPlayerId)
            slot to roomSnapshot.roomId
        }
        val kickMsg = LanProtocol.base(LanProtocol.Type.KICK, roomId).toString()
        val writer = kicked.serialWriter
        if (writer != null) {
            writer.closeWithFinalMessage(kickMsg, waitTimeoutMs = 0L)
        } else {
            runCatching { kicked.tcpSocket?.close() }
        }
        broadcastRoomSnapshot()
    }

    fun hostStartMatch(): Boolean {
        val canStart = synchronized(lock) {
            val active = slots.values.filter { it.info.isConnected }
            active.size >= LanConstants.LAN_MIN_PLAYERS && active.all { it.info.isReady || it.isHost }
        }
        if (!canStart) {
            onError("برای شروع نبرد حداقل ۲ بازیکن متصل و آماده لازم است")
            return false
        }
        startMatchInternal()
        return true
    }

    fun hostRematch() {
        if (!running) return
        val hasEnough = synchronized(lock) {
            slots.values.count { it.info.isConnected } >= LanConstants.LAN_MIN_PLAYERS
        }
        if (!hasEnough) {
            returnToLobby()
            return
        }
        startMatchInternal()
    }

    fun returnToLobby() {
        simJob?.cancel()
        simJob = null
        synchronized(lock) {
            enemies.clear()
            battleSnapshot = null
            matchFinished = false
            roomSnapshot = roomSnapshot.copy(inMatch = false, matchId = "")
            slots.values.forEach { slot ->
                slot.info = slot.info.copy(
                    isReady = slot.isHost,
                    hp = 100,
                    maxHp = 100,
                    shield = 50,
                    maxShield = 50,
                    score = 0,
                    kills = 0,
                    deaths = 0,
                    isDowned = false,
                    isEliminated = false,
                    respawnInSec = 0
                )
                slot.respawnTimerMs = 0L
            }
        }
        broadcastRoomSnapshot()
    }

    fun hostUpdatePose(
        pos: Vec3,
        yawDeg: Float,
        pitchDeg: Float,
        weaponCode: String,
        hasPos: Boolean = true
    ) {
        if (!LanProtocol.isFiniteVec3(pos) || !yawDeg.isFinite() || !pitchDeg.isFinite()) return
        synchronized(lock) {
            val slot = slots["host_1"] ?: return
            val nextPos = if (hasPos) {
                Vec3(
                    pos.x.coerceIn(-30f, 30f),
                    pos.y.coerceIn(-10f, 10f),
                    pos.z.coerceIn(-30f, 30f)
                )
            } else {
                // Keep authoritative spawn position when device has no 6DoF translation feed.
                slot.info.pos
            }
            slot.info = slot.info.copy(
                pos = nextPos,
                yawDeg = yawDeg,
                pitchDeg = pitchDeg.coerceIn(-89f, 89f),
                weaponCode = slot.lockedWeaponCode
            )
            slot.lastSeenMs = System.currentTimeMillis()
        }
    }

    fun hostFire(origin: Vec3, dir: Vec3, weaponCode: String, hasOrigin: Boolean = true) {
        val hostLocked = synchronized(lock) { slots["host_1"]?.lockedWeaponCode ?: normalizeWeaponCode(weaponCode) }
        handleAuthoritativeFire("host_1", origin, dir, hostLocked, hasOrigin)
    }

    fun hostRevive(targetPlayerId: String) {
        handleRevive("host_1", targetPlayerId)
    }

    fun stop() {
        stopInternal(waitFlushMs = 0L)
    }

    /** Variant for background threads & unit tests that waits for HOST_CLOSING flush completion. */
    fun stopAndWait(timeoutMs: Long = 800L) {
        stopInternal(waitFlushMs = timeoutMs)
    }

    private fun stopInternal(waitFlushMs: Long) {
        val wasRunning = running
        running = false
        simJob?.cancel()
        simJob = null
        heartbeatJob?.cancel()
        heartbeatJob = null
        acceptJob?.cancel()
        acceptJob = null
        udpJob?.cancel()
        udpJob = null

        val (closingMsg, copySlots) = synchronized(lock) {
            val msg = LanProtocol.base(LanProtocol.Type.HOST_CLOSING, roomSnapshot.roomId).toString()
            val list = slots.values.toList()
            slots.clear()
            enemies.clear()
            battleSnapshot = null
            msg to list
        }
        joinAttemptsByIp.clear()

        if (wasRunning) {
            for (slot in copySlots) {
                if (!slot.isHost) {
                    val writer = slot.serialWriter
                    if (writer != null) {
                        writer.closeWithFinalMessage(closingMsg, waitTimeoutMs = waitFlushMs)
                    } else {
                        runCatching { slot.tcpSocket?.close() }
                    }
                }
            }
        }
        runCatching { serverSocket?.close() }
        serverSocket = null
        runCatching { udpSocket?.close() }
        udpSocket = null
    }

    private fun startMatchInternal() {
        val matchId = "m_${LanProtocol.generateToken(4)}"
        synchronized(lock) {
            val mode = roomSnapshot.matchMode
            val durSec = roomSnapshot.matchDurationSec.coerceIn(60, 420)
            battleTimerMs = durSec * 1000L
            matchFinished = false
            matchVictory = false
            matchWinnerId = ""
            matchWinnerReasonFa = ""
            currentWave = 1
            teamScore = 0
            enemies.clear()

            val ordered = slots.values.toList()
            ordered.forEachIndexed { idx, slot ->
                val spawnAngle = (idx * (360f / ordered.size.coerceAtLeast(1)))
                val spawnPos = if (mode != LanMatchMode.COOP) {
                    Vec3.fromSpherical(spawnAngle, 0f, 3.2f)
                } else {
                    Vec3(idx * 0.8f - 0.8f, 0f, 0f)
                }
                slot.respawnTimerMs = 0L
                slot.lastFireMs = 0L
                slot.info = slot.info.copy(
                    hp = 100,
                    maxHp = 100,
                    shield = 50,
                    maxShield = 50,
                    score = 0,
                    kills = 0,
                    deaths = 0,
                    isDowned = false,
                    isEliminated = false,
                    respawnInSec = 0,
                    pos = spawnPos,
                    team = idx % 2
                )
            }

            if (mode == LanMatchMode.COOP) {
                spawnCoopWave(1, roomSnapshot.difficulty)
            }

            roomSnapshot = roomSnapshot.copy(
                inMatch = true,
                matchId = matchId,
                players = slots.values.map { it.info }
            )
            battleSnapshot = buildBattleSnapshotLocked()
        }

        val startMsg = LanProtocol.base(
            LanProtocol.Type.START_MATCH,
            roomSnapshot.roomId,
            matchId
        ).apply {
            put("room", LanProtocol.encodeRoomSnapshot(roomSnapshot))
        }.toString()
        broadcastTcp(startMsg)
        onRoomUpdated(roomSnapshot)
        battleSnapshot?.let(onBattleUpdated)

        simJob?.cancel()
        simJob = scope.launch(Dispatchers.Default) {
            runSimulationLoop()
        }
    }

    private suspend fun runTcpAcceptLoop(tcp: ServerSocket) {
        while (running && !tcp.isClosed) {
            val client = try {
                tcp.accept()
            } catch (_: Exception) {
                break
            }
            scope.launch(Dispatchers.IO) {
                handleTcpClient(client)
            }
        }
    }

    private fun handleTcpClient(socket: Socket) {
        var attachedSlot: HostSlot? = null
        try {
            socket.tcpNoDelay = true
            socket.soTimeout = 15_000
            val reader = BufferedReader(InputStreamReader(socket.getInputStream(), Charsets.UTF_8))
            val writer = BufferedWriter(OutputStreamWriter(socket.getOutputStream(), Charsets.UTF_8))
            val remoteIp = socket.inetAddress?.hostAddress ?: ""
            if (!allowJoinAttempt(remoteIp)) {
                writeRaw(writer, LanProtocol.encodeJoinErr("تعداد تلاش اتصال بیش از حد مجاز است"))
                return
            }

            // First message must be JOIN_REQ
            val firstLine = readBoundedLine(reader) ?: return
            val joinJson = LanProtocol.parseSafe(firstLine) ?: return
            if (joinJson.optString("t") != LanProtocol.Type.JOIN_REQ) {
                writeRaw(writer, LanProtocol.encodeJoinErr("درخواست اتصال نامعتبر است"))
                return
            }
            val version = joinJson.optInt("v", 0)
            if (version != LanConstants.PROTOCOL_VERSION) {
                writeRaw(writer, LanProtocol.encodeJoinErr("نسخه بازی با میزبان هماهنگ نیست"))
                return
            }
            val expectedCode = synchronized(lock) { roomSnapshot.roomCode }
            val code = LanProtocol.normalizeRoomCode(joinJson.optString("code"))
            if (code != expectedCode) {
                writeRaw(writer, LanProtocol.encodeJoinErr("کد اتاق اشتباه است"))
                return
            }
            val callsign = LanProtocol.sanitizeCallsign(joinJson.optString("name", "بازیکن"))
            val lockedWpn = normalizeWeaponCode(joinJson.optString("wpn", WeaponId.AR47_WAVE.code))
            val rtok = joinJson.optString("rtok", "")

            val serialWriter = SerialTcpWriter(
                writer = writer,
                onCloseSocket = { runCatching { socket.close() } },
                threadName = "host-tcp-$remoteIp"
            )
            var previousWriterToClose: SerialTcpWriter? = null
            var inMatchDenied = false

            val slot = synchronized(lock) {
                // Reconnect existing slot if matching token
                val existing = if (rtok.isNotBlank()) {
                    slots.values.firstOrNull { !it.isHost && it.sessionToken == rtok }
                } else null

                if (existing != null) {
                    previousWriterToClose = existing.serialWriter
                    existing.clientIp = remoteIp
                    existing.tcpSocket = socket
                    existing.serialWriter = serialWriter
                    existing.lastSeenMs = System.currentTimeMillis()
                    existing.info = existing.info.copy(
                        isConnected = true,
                        callsign = callsign
                    )
                    existing
                } else {
                    if (slots.size >= roomSnapshot.maxPlayers) {
                        null
                    } else if (roomSnapshot.inMatch) {
                        inMatchDenied = true
                        null
                    } else {
                        val pid = "p_${playerCounter.getAndIncrement()}"
                        val tok = LanProtocol.generateToken(12)
                        val info = LanPlayerInfo(
                            playerId = pid,
                            callsign = callsign,
                            isHost = false,
                            isReady = false,
                            isConnected = true,
                            weaponCode = lockedWpn
                        )
                        val created = HostSlot(
                            playerId = pid,
                            lockedWeaponCode = lockedWpn,
                            info = info,
                            sessionToken = tok,
                            isHost = false,
                            clientIp = remoteIp,
                            tcpSocket = socket,
                            serialWriter = serialWriter
                        )
                        slots[pid] = created
                        created
                    }
                }
            }
            previousWriterToClose?.closeNow()

            if (slot == null) {
                val msg = if (inMatchDenied) "نبرد در حال اجرا است و ورود جدید ممکن نیست"
                else "ظرفیت اتاق تکمیل است"
                serialWriter.closeWithFinalMessage(LanProtocol.encodeJoinErr(msg).toString(), waitTimeoutMs = 300L)
                return
            }

            attachedSlot = slot
            val snapCopy = synchronized(lock) {
                roomSnapshot = roomSnapshot.copy(players = slots.values.map { it.info })
                roomSnapshot
            }
            sendTcpReliable(slot, LanProtocol.encodeJoinOk(slot.playerId, slot.sessionToken, snapCopy).toString())
            broadcastRoomSnapshot()

            // Main client TCP message loop
            while (running && !socket.isClosed) {
                val line = readBoundedLine(reader) ?: break
                val msg = LanProtocol.parseSafe(line) ?: continue
                synchronized(lock) {
                    if (slot.tcpSocket === socket && slot.info.isConnected) {
                        slot.lastSeenMs = System.currentTimeMillis()
                    }
                }
                handleAuthenticatedMessage(slot, msg)
            }
        } catch (_: Exception) {
            // Connection dropped; handled in finally.
        } finally {
            val slot = attachedSlot
            if (slot != null) {
                var writerToClose: SerialTcpWriter? = null
                val changed = synchronized(lock) {
                    if (slot.tcpSocket === socket && slots.containsKey(slot.playerId)) {
                        writerToClose = slot.serialWriter
                        slot.tcpSocket = null
                        slot.serialWriter = null
                        slot.info = slot.info.copy(isConnected = false)
                        if (!roomSnapshot.inMatch) {
                            slots.remove(slot.playerId)
                        }
                        true
                    } else false
                }
                writerToClose?.closeNow()
                runCatching { socket.close() }
                if (changed && running) {
                    broadcastRoomSnapshot()
                }
            } else {
                runCatching { socket.close() }
            }
        }
    }

    private fun handleAuthenticatedMessage(slot: HostSlot, msg: JSONObject) {
        val type = msg.optString("t")
        val now = System.currentTimeMillis()
        if (type == LanProtocol.Type.PING) {
            if (now - slot.lastPingReceivedMs < 300L) return
            slot.lastPingReceivedMs = now
            val clientTs = msg.optLong("ts", now)
            val rtt = (now - clientTs).coerceIn(0L, 9999L).toInt()
            val roomId = synchronized(lock) {
                if (!slots.containsKey(slot.playerId)) return
                slot.info = slot.info.copy(lastPingMs = rtt)
                roomSnapshot.roomId
            }
            val pong = LanProtocol.base(LanProtocol.Type.PONG, roomId).apply {
                put("cts", clientTs)
            }
            sendTcpReliable(slot, pong.toString())
            return
        }

        val token = msg.optString("tok")
        if (token.isBlank() || token != slot.sessionToken) return

        // Use dedicated TCP sequence filter so high-rate UDP POSE packets never drop TCP actions.
        val seq = msg.optLong("seq", 0L)
        if (seq > 0L && !slot.channelSeq.acceptTcp(seq)) return

        when (type) {
            LanProtocol.Type.READY -> {
                if (now - slot.lastReadyMs < 250L) return
                slot.lastReadyMs = now
                val rdy = msg.optBoolean("rdy", false)
                val updated = synchronized(lock) {
                    if (!slots.containsKey(slot.playerId)) return@synchronized false
                    slot.info = slot.info.copy(isReady = rdy)
                    true
                }
                if (updated) broadcastRoomSnapshot()
            }

            LanProtocol.Type.LEAVE -> {
                val (writerToClose, sockToClose) = synchronized(lock) {
                    slots.remove(slot.playerId)
                    val w = slot.serialWriter
                    val s = slot.tcpSocket
                    slot.serialWriter = null
                    slot.tcpSocket = null
                    w to s
                }
                writerToClose?.closeNow()
                runCatching { sockToClose?.close() }
                broadcastRoomSnapshot()
            }

            LanProtocol.Type.FIRE -> {
                val hasOrigin = msg.optBoolean("ho", true)
                val origin = if (hasOrigin) {
                    Vec3(
                        msg.optDouble("ox", Double.NaN).toFloat(),
                        msg.optDouble("oy", Double.NaN).toFloat(),
                        msg.optDouble("oz", Double.NaN).toFloat()
                    )
                } else {
                    Vec3.ZERO
                }
                val rawDir = Vec3(
                    msg.optDouble("dx", Double.NaN).toFloat(),
                    msg.optDouble("dy", Double.NaN).toFloat(),
                    msg.optDouble("dz", Double.NaN).toFloat()
                )
                if ((hasOrigin && !LanProtocol.isFiniteVec3(origin)) || !LanProtocol.isFiniteVec3(rawDir)) return
                if (rawDir.length() < 0.01f) return
                // Always enforce the server-locked weapon assigned on JOIN_REQ; ignore spoofed wpn values.
                handleAuthoritativeFire(slot.playerId, origin, rawDir.normalized(), slot.lockedWeaponCode, hasOrigin)
            }

            LanProtocol.Type.REVIVE_REQ -> {
                if (now - slot.lastReviveMs < 400L) return
                slot.lastReviveMs = now
                val tid = msg.optString("tid", "")
                if (tid.isNotBlank() && tid != slot.playerId) handleRevive(slot.playerId, tid)
            }
        }
    }

    private fun socketCloseQuietly(slot: HostSlot) {
        runCatching { slot.tcpSocket?.close() }
    }

    private suspend fun runUdpReceiveLoop(udp: DatagramSocket) {
        val buf = ByteArray(LanConstants.MAX_UDP_BYTES)
        while (running && !udp.isClosed) {
            try {
                val packet = DatagramPacket(buf, buf.size)
                udp.receive(packet)
                if (packet.length > LanConstants.MAX_UDP_BYTES) continue
                val text = String(packet.data, 0, packet.length, Charsets.UTF_8)
                val msg = LanProtocol.parseSafe(text, LanConstants.MAX_UDP_BYTES) ?: continue
                if (msg.optString("t") != LanProtocol.Type.POSE) continue
                val pid = msg.optString("pid")
                val token = msg.optString("tok")
                val seq = msg.optLong("seq", 0L)
                val now = System.currentTimeMillis()
                synchronized(lock) {
                    val slot = slots[pid] ?: return@synchronized
                    if (slot.isHost || token != slot.sessionToken) return@synchronized
                    // Never resurrect isConnected from UDP after TCP has dropped.
                    if (!slot.info.isConnected || slot.tcpSocket == null) return@synchronized
                    // Per-slot POSE rate limit (~33 Hz max).
                    if (now - slot.lastPoseMs < 30L) return@synchronized
                    // Independent UDP sequence filter.
                    if (seq > 0L && !slot.channelSeq.acceptUdp(seq)) return@synchronized

                    val hasPos = msg.optBoolean("hp", true)
                    val px = msg.optDouble("px", slot.info.pos.x.toDouble()).toFloat()
                    val py = msg.optDouble("py", slot.info.pos.y.toDouble()).toFloat()
                    val pz = msg.optDouble("pz", slot.info.pos.z.toDouble()).toFloat()
                    val yaw = msg.optDouble("yaw", slot.info.yawDeg.toDouble()).toFloat()
                    val pit = msg.optDouble("pit", slot.info.pitchDeg.toDouble()).toFloat()
                    val pos = Vec3(px, py, pz)
                    if ((hasPos && !LanProtocol.isFiniteVec3(pos)) || !yaw.isFinite() || !pit.isFinite()) return@synchronized

                    slot.lastPoseMs = now
                    lastRemotePoseReceivedMs = now
                    slot.udpAddress = InetSocketAddress(packet.address, packet.port)
                    slot.lastSeenMs = now
                    val nextPos = if (hasPos) {
                        Vec3(
                            px.coerceIn(-30f, 30f),
                            py.coerceIn(-10f, 10f),
                            pz.coerceIn(-30f, 30f)
                        )
                    } else {
                        // Preserve server-assigned virtual spawn separation when client sends orientation only.
                        slot.info.pos
                    }
                    slot.info = slot.info.copy(
                        pos = nextPos,
                        yawDeg = yaw,
                        pitchDeg = pit.coerceIn(-89f, 89f),
                        weaponCode = slot.lockedWeaponCode
                    )
                }
            } catch (_: Exception) {
                if (!running || udp.isClosed) break
            }
        }
    }

    private suspend fun runHeartbeatLoop() {
        while (running) {
            delay(1000L)
            val now = System.currentTimeMillis()
            var changed = false
            val writersToClose = mutableListOf<SerialTcpWriter?>()
            val socketsToClose = mutableListOf<Socket?>()
            synchronized(lock) {
                val iter = slots.entries.iterator()
                while (iter.hasNext()) {
                    val slot = iter.next().value
                    if (slot.isHost) continue
                    val silentMs = now - slot.lastSeenMs
                    if (silentMs > 3500L && slot.info.isConnected) {
                        slot.info = slot.info.copy(isConnected = false)
                        changed = true
                    }
                    if (!roomSnapshot.inMatch && silentMs > LanConstants.CLIENT_TIMEOUT_MS) {
                        writersToClose.add(slot.serialWriter)
                        socketsToClose.add(slot.tcpSocket)
                        slot.serialWriter = null
                        slot.tcpSocket = null
                        iter.remove()
                        changed = true
                    }
                }
            }
            writersToClose.forEach { it?.closeNow() }
            socketsToClose.forEach { s -> runCatching { s?.close() } }
            if (changed) broadcastRoomSnapshot()
        }
    }

    private suspend fun runSimulationLoop() {
        val tickMs = 50L // 20 Hz authoritative simulation
        while (running && roomSnapshot.inMatch) {
            delay(tickMs)
            val eventsToEmit = mutableListOf<LanCombatEvent>()
            var snapshotToSend: LanBattleSnapshot? = null

            synchronized(lock) {
                if (matchFinished) return@synchronized
                battleTimerMs = (battleTimerMs - tickMs).coerceAtLeast(0L)

                if (roomSnapshot.matchMode == LanMatchMode.COOP) {
                    tickCoopLocked(tickMs, eventsToEmit)
                } else {
                    tickPvpLocked(tickMs, eventsToEmit)
                }

                val now = System.currentTimeMillis()
                if (now - lastSnapshotPushMs >= 65L || matchFinished) {
                    lastSnapshotPushMs = now
                    snapshotToSend = buildBattleSnapshotLocked()
                    battleSnapshot = snapshotToSend
                }
            }

            eventsToEmit.forEach { ev ->
                onCombatEvent(ev)
                broadcastCombatEvent(ev)
            }
            snapshotToSend?.let { snap ->
                onBattleUpdated(snap)
                broadcastBattleSnapshot(snap)
            }
            if (matchFinished) break
        }
    }

    private fun tickCoopLocked(dtMs: Long, events: MutableList<LanCombatEvent>) {
        val diff = roomSnapshot.difficulty
        val dtSec = dtMs / 1000f
        val alivePlayers = slots.values.filter { it.info.isConnected && !it.info.isDowned }

        // Passive shield regen slightly slower during heavy fights
        for (slot in alivePlayers) {
            if (slot.info.shield < slot.info.maxShield && Random.nextFloat() < 0.015f) {
                slot.info = slot.info.copy(shield = (slot.info.shield + 2).coerceAtMost(slot.info.maxShield))
            }
        }

        // Update enemies
        for (enemy in enemies) {
            if (enemy.hitFlashMs > 0L) enemy.hitFlashMs = (enemy.hitFlashMs - dtMs).coerceAtLeast(0L)
            enemy.bobPhase += dtSec * (if (enemy.kind == EntityKind.BOSS_OVERLORD) 1.5f else 2.4f)
            enemy.orbitYawDeg += enemy.driftSpeedDeg * diff.enemySpeedMult * dtSec
            if (enemy.orbitYawDeg > 180f) enemy.orbitYawDeg -= 360f
            if (enemy.orbitYawDeg < -180f) enemy.orbitYawDeg += 360f
            val pitchBob = enemy.orbitPitchDeg + sin(enemy.bobPhase) * 4.5f
            enemy.pos = Vec3.fromSpherical(enemy.orbitYawDeg, pitchBob, enemy.distanceMeters)

            enemy.attackCooldownMs -= dtMs
            if (enemy.attackCooldownMs <= 0L && alivePlayers.isNotEmpty()) {
                val baseCd = when (enemy.kind) {
                    EntityKind.BOSS_OVERLORD -> if (enemy.bossPhase >= 3) 1400L else 1900L
                    EntityKind.HEAVY_DRONE -> 2600L
                    else -> 3000L
                }
                enemy.attackCooldownMs = (baseCd * diff.attackCooldownMult).toLong().coerceAtLeast(750L)
                val target = alivePlayers[Random.nextInt(alivePlayers.size)]
                val baseDmg = when (enemy.kind) {
                    EntityKind.BOSS_OVERLORD -> 15
                    EntityKind.HEAVY_DRONE -> 10
                    else -> 6
                }
                val dmg = (baseDmg * diff.enemyDamageMult).toInt().coerceAtLeast(3)
                applyDamageToPlayerLocked(target, dmg, null, events)
            }
        }

        // Advance waves or finish
        if (enemies.isEmpty()) {
            if (currentWave < 3) {
                currentWave += 1
                spawnCoopWave(currentWave, diff)
                events.add(
                    LanCombatEvent(
                        id = nextEventId.getAndIncrement(),
                        type = "BOSS_PHASE",
                        actorId = "host_1",
                        targetId = "",
                        labelFa = if (currentWave == 3) "هشدار: باس مشترک وارد شد!" else "موج $currentWave آغاز شد"
                    )
                )
            } else {
                matchFinished = true
                matchVictory = true
                matchWinnerReasonFa = "تمام امواج و باس مشترک با موفقیت نابود شدند!"
            }
        } else if (alivePlayers.isEmpty() && slots.values.any { it.info.isConnected }) {
            matchFinished = true
            matchVictory = false
            matchWinnerReasonFa = "تمام اعضای تیم زمین‌گیر شدند"
        } else if (battleTimerMs <= 0L) {
            matchFinished = true
            matchVictory = false
            matchWinnerReasonFa = "زمان عملیات همکاری به پایان رسید"
        }
    }

    private fun tickPvpLocked(dtMs: Long, events: MutableList<LanCombatEvent>) {
        // Handle respawn timers for MOST_KILLS
        for (slot in slots.values) {
            if (slot.info.isDowned && !slot.info.isEliminated && slot.respawnTimerMs > 0L) {
                slot.respawnTimerMs = (slot.respawnTimerMs - dtMs).coerceAtLeast(0L)
                val sec = ((slot.respawnTimerMs + 999L) / 1000L).toInt()
                slot.info = slot.info.copy(respawnInSec = sec)
                if (slot.respawnTimerMs <= 0L) {
                    slot.info = slot.info.copy(
                        isDowned = false,
                        hp = slot.info.maxHp,
                        shield = slot.info.maxShield,
                        respawnInSec = 0
                    )
                    events.add(
                        LanCombatEvent(
                            id = nextEventId.getAndIncrement(),
                            type = "REVIVE",
                            actorId = slot.info.playerId,
                            targetId = slot.info.playerId,
                            labelFa = "${slot.info.callsign} دوباره وارد میدان شد"
                        )
                    )
                }
            }
        }

        val connected = slots.values.filter { it.info.isConnected }
        if (roomSnapshot.winCondition == PvpWinCondition.LAST_STANDING) {
            val standing = connected.filter { !it.info.isEliminated }
            val teamMode = roomSnapshot.matchMode == LanMatchMode.TEAM
            val sidesLeft = if (teamMode) standing.map { it.info.team }.distinct().size else standing.size
            if (connected.size >= 2 && sidesLeft <= 1) {
                val winner = standing.firstOrNull()
                matchFinished = true
                matchVictory = true
                matchWinnerId = winner?.info?.playerId.orEmpty()
                matchWinnerReasonFa = if (teamMode && winner != null) {
                    "برنده: تیم ${if (winner.info.team == 0) "آبی" else "قرمز"}"
                } else if (winner != null) {
                    "آخرین بازمانده: ${winner.info.callsign}"
                } else {
                    "نبرد بدون بازمانده به پایان رسید"
                }
                return
            }
        }

        if (battleTimerMs <= 0L) {
            val ranked = slots.values.sortedWith(
                compareByDescending<HostSlot> { it.info.kills }
                    .thenByDescending { it.info.score }
                    .thenByDescending { it.info.hp + it.info.shield }
            )
            var winner = ranked.firstOrNull()
            var teamResult: String? = null
            if (roomSnapshot.matchMode == LanMatchMode.TEAM) {
                val kills = IntArray(2)
                slots.values.forEach { kills[it.info.team] += it.info.kills }
                if (kills[0] == kills[1]) {
                    winner = null
                    teamResult = "مساوی: ${kills[0]} - ${kills[1]}"
                } else {
                    val best = if (kills[0] > kills[1]) 0 else 1
                    winner = ranked.firstOrNull { it.info.team == best }
                    teamResult = "برنده: تیم ${if (best == 0) "آبی" else "قرمز"} (${kills[best]} - ${kills[1 - best]})"
                }
            }
            matchFinished = true
            matchVictory = true
            matchWinnerId = winner?.info?.playerId.orEmpty()
            matchWinnerReasonFa = teamResult ?: if (winner != null) {
                "برنده رقابت: ${winner.info.callsign}"
            } else {
                "پایان زمان مسابقه"
            }
        }
    }

    private fun handleAuthoritativeFire(
        shooterId: String,
        origin: Vec3,
        dir: Vec3,
        weaponCode: String,
        hasOrigin: Boolean = true
    ) {
        val events = mutableListOf<LanCombatEvent>()
        val now = System.currentTimeMillis()
        synchronized(lock) {
            if (!roomSnapshot.inMatch || matchFinished) return
            val shooter = slots[shooterId] ?: return
            if (!shooter.info.isConnected || shooter.info.isDowned || shooter.info.isEliminated) return

            // Validate origin is finite and within plausible tolerance of player's authoritative position.
            if (!LanProtocol.isFiniteVec3(dir)) return
            val effectiveOrigin = if (hasOrigin) {
                if (!LanProtocol.isFiniteVec3(origin)) return
                val originOffset = (origin - shooter.info.pos).length()
                if (originOffset > LanConstants.MAX_FIRE_ORIGIN_OFFSET_METERS) return
                origin
            } else {
                // Orientation-only clients fire strictly from their server-authoritative position.
                shooter.info.pos
            }

            // Authoritative locked weapon lookup — never trust client-supplied damage or weapon!
            val weapon = WeaponId.entries.firstOrNull { it.code == shooter.lockedWeaponCode } ?: WeaponId.AR47_WAVE
            val minIntervalMs = (weapon.baseFireRateMs * 0.8f).toLong().coerceAtLeast(80L)
            if (now - shooter.lastFireMs < minIntervalMs) return
            shooter.lastFireMs = now

            val ray = SpatialRay(effectiveOrigin, dir.normalized())
            val beamEnd = ray.pointAt(5.5f)

            events.add(
                LanCombatEvent(
                    id = nextEventId.getAndIncrement(),
                    type = "FIRE_BEAM",
                    actorId = shooterId,
                    targetId = "",
                    startPos = effectiveOrigin,
                    endPos = beamEnd,
                    value = weapon.baseDamage
                )
            )

            if (roomSnapshot.matchMode == LanMatchMode.COOP) {
                resolveCoopHitLocked(shooter, ray, weapon.baseDamage, events)
            } else {
                resolvePvpHitLocked(shooter, ray, weapon.baseDamage, events)
            }
        }

        events.forEach { ev ->
            onCombatEvent(ev)
            broadcastCombatEvent(ev)
        }
    }

    private fun resolveCoopHitLocked(
        shooter: HostSlot,
        ray: SpatialRay,
        baseDamage: Int,
        events: MutableList<LanCombatEvent>
    ) {
        var bestEnemy: SimEnemy? = null
        var bestDist = Float.MAX_VALUE
        var isHeadshot = false

        for (enemy in enemies) {
            val t = ray.intersectSphere(enemy.pos, enemy.hitRadiusMeters)
            if (t != null && t < bestDist) {
                bestDist = t
                bestEnemy = enemy
                val hitPoint = ray.pointAt(t)
                isHeadshot = (hitPoint.y - enemy.pos.y) > enemy.hitRadiusMeters * 0.32f
            }
        }

        val enemy = bestEnemy ?: return
        val damage = if (isHeadshot) (baseDamage * 1.45f).toInt() else baseDamage
        enemy.hitFlashMs = 150L
        if (enemy.shield > 0) {
            val absorbed = damage.coerceAtMost(enemy.shield)
            enemy.shield -= absorbed
            val spill = damage - absorbed
            enemy.hp = (enemy.hp - spill).coerceAtLeast(0)
        } else {
            enemy.hp = (enemy.hp - damage).coerceAtLeast(0)
        }

        // Boss phase transitions
        if (enemy.kind == EntityKind.BOSS_OVERLORD) {
            val ratio = enemy.hp.toFloat() / enemy.maxHp.toFloat()
            val newPhase = when {
                ratio <= 0.33f -> 3
                ratio <= 0.66f -> 2
                else -> 1
            }
            if (newPhase > enemy.bossPhase) {
                enemy.bossPhase = newPhase
                enemy.shield += roomSnapshot.difficulty.bossPhaseShieldBonus
                events.add(
                    LanCombatEvent(
                        id = nextEventId.getAndIncrement(),
                        type = "BOSS_PHASE",
                        actorId = "host_1",
                        targetId = enemy.id.toString(),
                        labelFa = "فاز $newPhase باس فعال شد!"
                    )
                )
            }
        }

        val hitPts = if (isHeadshot) 30 else 15
        teamScore += hitPts
        shooter.info = shooter.info.copy(score = shooter.info.score + hitPts)
        events.add(
            LanCombatEvent(
                id = nextEventId.getAndIncrement(),
                type = "HIT",
                actorId = shooter.info.playerId,
                targetId = enemy.id.toString(),
                endPos = enemy.pos,
                value = damage,
                labelFa = if (isHeadshot) "هدشات -$damage" else "-$damage"
            )
        )

        if (enemy.hp <= 0) {
            enemies.remove(enemy)
            val killBonus = when (enemy.kind) {
                EntityKind.BOSS_OVERLORD -> 450
                EntityKind.HEAVY_DRONE -> 180
                else -> 100
            }
            teamScore += killBonus
            shooter.info = shooter.info.copy(
                score = shooter.info.score + killBonus,
                kills = shooter.info.kills + 1
            )
            events.add(
                LanCombatEvent(
                    id = nextEventId.getAndIncrement(),
                    type = "KILL",
                    actorId = shooter.info.playerId,
                    targetId = enemy.id.toString(),
                    endPos = enemy.pos,
                    value = killBonus,
                    labelFa = "${shooter.info.callsign} هدف را نابود کرد!"
                )
            )
        }
    }

    private fun resolvePvpHitLocked(
        shooter: HostSlot,
        ray: SpatialRay,
        baseDamage: Int,
        events: MutableList<LanCombatEvent>
    ) {
        var bestTarget: HostSlot? = null
        var bestDist = Float.MAX_VALUE
        var isHeadshot = false

        for (candidate in slots.values) {
            if (candidate.info.playerId == shooter.info.playerId) continue
            if (roomSnapshot.matchMode == LanMatchMode.TEAM && candidate.info.team == shooter.info.team) continue
            if (!candidate.info.isConnected || candidate.info.isDowned || candidate.info.isEliminated) continue
            val bodyCenter = candidate.info.pos
            val headCenter = Vec3(bodyCenter.x, bodyCenter.y + 0.35f, bodyCenter.z)
            val headHit = ray.intersectSphere(headCenter, 0.24f)
            val bodyHit = ray.intersectSphere(bodyCenter, 0.52f)
            val hitDist = when {
                headHit != null -> headHit
                bodyHit != null -> bodyHit
                else -> null
            }
            if (hitDist != null && hitDist < bestDist) {
                bestDist = hitDist
                bestTarget = candidate
                isHeadshot = headHit != null
            }
        }

        val target = bestTarget ?: return
        val dmg = if (isHeadshot) (baseDamage * 1.4f).toInt() else baseDamage
        applyDamageToPlayerLocked(target, dmg, shooter, events, isHeadshot)
    }

    private fun applyDamageToPlayerLocked(
        target: HostSlot,
        damage: Int,
        attacker: HostSlot?,
        events: MutableList<LanCombatEvent>,
        headshot: Boolean = false
    ) {
        var sh = target.info.shield
        var hp = target.info.hp
        if (sh > 0) {
            val absorbed = damage.coerceAtMost(sh)
            sh -= absorbed
            hp = (hp - (damage - absorbed)).coerceAtLeast(0)
        } else {
            hp = (hp - damage).coerceAtLeast(0)
        }

        target.info = target.info.copy(hp = hp, shield = sh)
        events.add(
            LanCombatEvent(
                id = nextEventId.getAndIncrement(),
                type = "HIT",
                actorId = attacker?.info?.playerId ?: "enemy",
                targetId = target.info.playerId,
                endPos = target.info.pos,
                value = damage,
                labelFa = if (headshot) "هدشات -$damage" else "-$damage"
            )
        )

        if (hp <= 0 && !target.info.isDowned) {
            val newDeaths = target.info.deaths + 1
            if (roomSnapshot.matchMode != LanMatchMode.COOP) {
                val eliminated = roomSnapshot.winCondition == PvpWinCondition.LAST_STANDING
                target.respawnTimerMs = if (eliminated) 0L else 3000L
                target.info = target.info.copy(
                    isDowned = true,
                    isEliminated = eliminated,
                    deaths = newDeaths,
                    respawnInSec = if (eliminated) 0 else 3
                )
                if (attacker != null) {
                    attacker.info = attacker.info.copy(
                        kills = attacker.info.kills + 1,
                        score = attacker.info.score + if (headshot) 150 else 100
                    )
                }
                events.add(
                    LanCombatEvent(
                        id = nextEventId.getAndIncrement(),
                        type = "KILL",
                        actorId = attacker?.info?.playerId ?: "",
                        targetId = target.info.playerId,
                        labelFa = "${attacker?.info?.callsign ?: "حریف"} بازیکن ${target.info.callsign} را حذف کرد"
                    )
                )
            } else {
                target.info = target.info.copy(isDowned = true, deaths = newDeaths)
                events.add(
                    LanCombatEvent(
                        id = nextEventId.getAndIncrement(),
                        type = "KILL",
                        actorId = "enemy",
                        targetId = target.info.playerId,
                        labelFa = "${target.info.callsign} زمین‌گیر شد! احیا کنید"
                    )
                )
            }
        }
    }

    private fun handleRevive(reviverId: String, targetId: String) {
        val ev: LanCombatEvent? = synchronized(lock) {
            if (roomSnapshot.matchMode != LanMatchMode.COOP || !roomSnapshot.inMatch || matchFinished) return
            val reviver = slots[reviverId] ?: return
            val target = slots[targetId] ?: return
            if (!reviver.info.isConnected || reviver.info.isDowned || !target.info.isDowned) return
            target.info = target.info.copy(isDowned = false, hp = 55, shield = 25)
            reviver.info = reviver.info.copy(score = reviver.info.score + 75)
            teamScore += 75
            LanCombatEvent(
                id = nextEventId.getAndIncrement(),
                type = "REVIVE",
                actorId = reviverId,
                targetId = targetId,
                labelFa = "${reviver.info.callsign} بازیکن ${target.info.callsign} را احیا کرد"
            )
        }
        if (ev != null) {
            onCombatEvent(ev)
            broadcastCombatEvent(ev)
        }
    }

    private fun spawnCoopWave(wave: Int, diff: DifficultyLevel) {
        enemies.clear()
        val scoutCount = when (wave) {
            1 -> 3 + diff.extraHardScouts
            2 -> 3 + diff.extraHardScouts
            else -> 2 + diff.extraHardScouts
        }
        repeat(scoutCount) { idx ->
            val yaw = -50f + idx * (100f / scoutCount.coerceAtLeast(1))
            val hp = (65 * diff.enemyHpMult).toInt().coerceAtLeast(35)
            val sh = (20 * diff.enemyShieldMult).toInt()
            enemies.add(
                SimEnemy(
                    id = nextEntityId.getAndIncrement(),
                    kind = EntityKind.SCOUT_DRONE,
                    orbitYawDeg = yaw,
                    orbitPitchDeg = 8f + (idx % 2) * 8f,
                    distanceMeters = 3.2f + (idx % 2) * 0.6f,
                    driftSpeedDeg = if (idx % 2 == 0) 14f else -14f,
                    bobPhase = idx * 1.1f,
                    hp = hp,
                    maxHp = hp,
                    shield = sh,
                    maxShield = sh,
                    hitRadiusMeters = 0.44f
                )
            )
        }
        if (wave >= 2) {
            val hp = (120 * diff.enemyHpMult).toInt().coerceAtLeast(65)
            val sh = (45 * diff.enemyShieldMult).toInt()
            enemies.add(
                SimEnemy(
                    id = nextEntityId.getAndIncrement(),
                    kind = EntityKind.HEAVY_DRONE,
                    orbitYawDeg = 25f,
                    orbitPitchDeg = 12f,
                    distanceMeters = 3.9f,
                    driftSpeedDeg = -10f,
                    bobPhase = 0.5f,
                    hp = hp,
                    maxHp = hp,
                    shield = sh,
                    maxShield = sh,
                    hitRadiusMeters = 0.54f
                )
            )
        }
        if (wave >= 3) {
            val hp = (360 * diff.enemyHpMult).toInt().coerceAtLeast(180)
            val sh = (110 * diff.enemyShieldMult).toInt()
            enemies.add(
                SimEnemy(
                    id = nextEntityId.getAndIncrement(),
                    kind = EntityKind.BOSS_OVERLORD,
                    orbitYawDeg = 0f,
                    orbitPitchDeg = 10f,
                    distanceMeters = 4.6f,
                    driftSpeedDeg = 8f,
                    bobPhase = 0f,
                    hp = hp,
                    maxHp = hp,
                    shield = sh,
                    maxShield = sh,
                    bossPhase = 1,
                    hitRadiusMeters = 0.85f
                )
            )
        }
    }

    private fun buildBattleSnapshotLocked(): LanBattleSnapshot {
        val boss = enemies.firstOrNull { it.kind == EntityKind.BOSS_OVERLORD }
        return LanBattleSnapshot(
            matchId = roomSnapshot.matchId,
            seq = snapshotSeq.getAndIncrement(),
            matchMode = roomSnapshot.matchMode,
            winCondition = roomSnapshot.winCondition,
            timerSec = ((battleTimerMs + 999L) / 1000L).toInt().coerceAtLeast(0),
            wave = currentWave,
            teamScore = teamScore,
            bossActive = boss != null,
            bossPhase = boss?.bossPhase ?: 1,
            isFinished = matchFinished,
            victory = matchVictory,
            winnerId = matchWinnerId,
            winnerReasonFa = matchWinnerReasonFa,
            players = slots.values.map { it.info },
            enemies = enemies.map { it.toSnapshot() }
        )
    }

    private fun broadcastRoomSnapshot() {
        val snap = synchronized(lock) {
            roomSnapshot = roomSnapshot.copy(players = slots.values.map { it.info })
            roomSnapshot
        }
        onRoomUpdated(snap)
        val json = LanProtocol.base(LanProtocol.Type.ROOM_SNAPSHOT, snap.roomId, snap.matchId).apply {
            put("room", LanProtocol.encodeRoomSnapshot(snap))
        }.toString()
        broadcastTcp(json)
    }

    private fun broadcastCombatEvent(ev: LanCombatEvent) {
        val (roomId, matchId) = synchronized(lock) { roomSnapshot.roomId to roomSnapshot.matchId }
        val json = LanProtocol.encodeCombatEvent(roomId, matchId, ev).toString()
        broadcastTcp(json)
    }

    private fun broadcastBattleSnapshot(snap: LanBattleSnapshot) {
        val (roomId, targets) = synchronized(lock) {
            roomSnapshot.roomId to slots.values.filter { !it.isHost && it.info.isConnected }
        }
        val raw = LanProtocol.encodeBattleSnapshot(roomId, snap).toString()
        val bytes = raw.toByteArray(Charsets.UTF_8)
        val udp = udpSocket
        val fitsMtu = LanProtocol.isWithinUdpMtu(bytes.size)
        for (slot in targets) {
            val addr = slot.udpAddress
            if (udp != null && addr != null && fitsMtu && !snap.isFinished) {
                runCatching { udp.send(DatagramPacket(bytes, bytes.size, addr)) }
            } else {
                // Lossless TCP fallback when UDP port is not ready, snapshot exceeds safe MTU, or match ends.
                slot.serialWriter?.tryEnqueue(raw)
            }
        }
    }

    private fun broadcastTcp(line: String) {
        val targets = synchronized(lock) { slots.values.filter { !it.isHost } }
        targets.forEach { sendTcpReliable(it, line) }
    }

    private fun sendTcpReliable(slot: HostSlot, line: String) {
        slot.serialWriter?.enqueueReliable(line)
    }

    private fun normalizeWeaponCode(raw: String): String {
        val cleaned = raw.trim().take(12)
        return WeaponId.entries.firstOrNull { it.code == cleaned }?.code ?: WeaponId.AR47_WAVE.code
    }

    private fun allowJoinAttempt(ip: String): Boolean {
        if (ip.isBlank()) return true
        val now = System.currentTimeMillis()
        val windowMs = 5_000L
        val maxAttempts = 6
        val deque = joinAttemptsByIp.computeIfAbsent(ip) { ArrayDeque() }
        synchronized(deque) {
            while (deque.isNotEmpty() && now - deque.peekFirst()!! > windowMs) {
                deque.removeFirst()
            }
            if (deque.size >= maxAttempts) return false
            deque.addLast(now)
            return true
        }
    }

    private fun writeRaw(writer: BufferedWriter, obj: JSONObject) {
        runCatching {
            writer.write(obj.toString())
            writer.write("\n")
            writer.flush()
        }
    }

    private fun readBoundedLine(reader: BufferedReader): String? {
        val sb = StringBuilder(256)
        while (true) {
            val ch = reader.read()
            if (ch == -1) return if (sb.isEmpty()) null else sb.toString()
            if (ch == '\n'.code) return sb.toString()
            if (ch != '\r'.code) {
                sb.append(ch.toChar())
                if (sb.length > LanConstants.MAX_TCP_LINE_BYTES) return null
            }
        }
    }
}
