package com.example.game.lan

import com.example.game.ar.Vec3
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
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.Socket
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong

/**
 * Pure-Kotlin offline LAN client connecting to a LanHostServer over local Wi-Fi/Hotspot.
 * Uses TCP for reliable room & firing messages and UDP for low-latency pose/snapshot streaming.
 */
class LanClient(
    private val scope: CoroutineScope,
    private val onConnectionChanged: (LanConnectionState) -> Unit,
    private val onRoomUpdated: (LanRoomSnapshot) -> Unit,
    private val onMatchStarted: (LanRoomSnapshot) -> Unit,
    private val onBattleUpdated: (LanBattleSnapshot) -> Unit,
    private val onCombatEvent: (LanCombatEvent) -> Unit,
    private val onError: (String) -> Unit,
    private val udpPort: Int = LanConstants.LAN_UDP_GAME_PORT
) {
    private var tcpSocket: Socket? = null
    private var serialWriter: SerialTcpWriter? = null
    private var udpSocket: DatagramSocket? = null
    private var connectJob: Job? = null
    private var readJob: Job? = null
    private var udpJob: Job? = null
    private var pingJob: Job? = null
    private var reconnectJob: Job? = null
    private val manualDisconnect = AtomicBoolean(false)
    private val tcpSeqCounter = AtomicLong(1L)
    private val udpSeqCounter = AtomicLong(1L)
    private val battleSeqLock = Any()
    private var lastBattleSeq = 0L
    private var lastBattleMatchId = ""

    @Volatile private var hostIp: String = ""
    @Volatile private var hostPort: Int = LanConstants.LAN_TCP_PORT
    @Volatile private var roomCode: String = ""
    @Volatile private var callsign: String = "بازیکن"
    @Volatile private var weaponCode: String = "AR-47"
    @Volatile private var roomId: String = ""
    @Volatile private var matchId: String = ""
    @Volatile var localPlayerId: String = ""
        private set
    @Volatile private var sessionToken: String = ""
    @Volatile var lastPoseSentMs: Long = 0L
        private set
    @Volatile var lastSnapshotReceivedMs: Long = 0L
        private set
    @Volatile var udpSnapshotReceived: Boolean = false
        private set
    val isTcpConnected: Boolean
        get() = tcpSocket?.let { !it.isClosed && it.isConnected } == true

    fun connect(ip: String, port: Int, code: String, playerName: String, weapon: String) {
        disconnect(sendLeave = false)
        manualDisconnect.set(false)
        hostIp = ip.trim()
        hostPort = port.coerceIn(1024, 65535)
        roomCode = LanProtocol.normalizeRoomCode(code)
        callsign = LanProtocol.sanitizeCallsign(playerName)
        weaponCode = weapon.take(12)
        sessionToken = ""
        localPlayerId = ""
        tcpSeqCounter.set(1L)
        udpSeqCounter.set(1L)
        resetBattleSeq()

        onConnectionChanged(LanConnectionState.CONNECTING)
        connectJob = scope.launch(Dispatchers.IO) {
            establishConnection(attempt = 0)
        }
    }

    private suspend fun establishConnection(attempt: Int) {
        if (manualDisconnect.get()) return
        try {
            val sock = Socket()
            sock.tcpNoDelay = true
            sock.connect(InetSocketAddress(hostIp, hostPort), 4000)
            sock.soTimeout = 15_000
            val reader = BufferedReader(InputStreamReader(sock.getInputStream(), Charsets.UTF_8))
            val out = BufferedWriter(OutputStreamWriter(sock.getOutputStream(), Charsets.UTF_8))
            val sw = SerialTcpWriter(
                writer = out,
                onCloseSocket = { runCatching { sock.close() } },
                threadName = "client-tcp-writer"
            )
            tcpSocket = sock
            serialWriter = sw

            // Send JOIN_REQ (with reconnect token if retrying)
            val req = LanProtocol.encodeJoinReq(
                roomCode = roomCode,
                callsign = callsign,
                weaponCode = weaponCode,
                reconnectToken = sessionToken
            )
            sw.enqueueReliable(req.toString())

            val replyLine = readBoundedLine(reader)
                ?: throw IllegalStateException("پاسخی از میزبان دریافت نشد")
            val reply = LanProtocol.parseSafe(replyLine)
                ?: throw IllegalStateException("پاسخ میزبان نامعتبر است")

            when (reply.optString("t")) {
                LanProtocol.Type.JOIN_OK -> {
                    localPlayerId = reply.optString("pid")
                    sessionToken = reply.optString("tok")
                    val roomObj = reply.optJSONObject("room")
                        ?: throw IllegalStateException("اطلاعات اتاق ناقص است")
                    val room = LanProtocol.decodeRoomSnapshot(roomObj)
                    roomId = room.roomId
                    matchId = room.matchId
                    onConnectionChanged(LanConnectionState.CONNECTED)
                    onRoomUpdated(room)
                    if (room.inMatch) onMatchStarted(room)
                    startUdpAndHeartbeat()
                    readLoop(reader)
                }

                LanProtocol.Type.JOIN_ERR -> {
                    val msg = reply.optString("msg", "ورود به اتاق رد شد")
                    manualDisconnect.set(true)
                    sessionToken = ""
                    onError(msg)
                    onConnectionChanged(LanConnectionState.DISCONNECTED)
                    closeSockets()
                }

                else -> throw IllegalStateException("پیام ناشناخته از میزبان")
            }
        } catch (e: Exception) {
            closeSockets()
            if (manualDisconnect.get()) return
            if (sessionToken.isNotBlank() && attempt < 4) {
                onConnectionChanged(LanConnectionState.RECONNECTING)
                delay(1500L)
                establishConnection(attempt + 1)
            } else {
                onError(e.message ?: "اتصال به میزبان برقرار نشد")
                onConnectionChanged(LanConnectionState.DISCONNECTED)
            }
        }
    }

    private fun startUdpAndHeartbeat() {
        udpJob?.cancel()
        pingJob?.cancel()
        udpJob = scope.launch(Dispatchers.IO) {
            try {
                val udp = DatagramSocket()
                udpSocket = udp
                val buf = ByteArray(LanConstants.MAX_UDP_BYTES)
                while (isActive && !udp.isClosed && !manualDisconnect.get()) {
                    try {
                        val packet = DatagramPacket(buf, buf.size)
                        udp.receive(packet)
                        val text = String(packet.data, 0, packet.length, Charsets.UTF_8)
                        val msg = LanProtocol.parseSafe(text, LanConstants.MAX_UDP_BYTES) ?: continue
                        if (msg.optString("t") == LanProtocol.Type.BATTLE_SNAPSHOT) {
                            udpSnapshotReceived = true
                            handleBattleSnapshot(msg)
                        }
                    } catch (_: Exception) {
                        if (manualDisconnect.get() || udp.isClosed) break
                    }
                }
            } catch (_: Exception) {
                // TCP fallback still delivers snapshots if UDP fails.
            }
        }

        pingJob = scope.launch(Dispatchers.IO) {
            while (isActive && !manualDisconnect.get()) {
                delay(LanConstants.HEARTBEAT_INTERVAL_MS)
                val ping = LanProtocol.base(LanProtocol.Type.PING, roomId, matchId).toString()
                sendTcp(ping)
            }
        }
    }

    private fun readLoop(reader: BufferedReader) {
        readJob = scope.launch(Dispatchers.IO) {
            var disconnectState = LanConnectionState.DISCONNECTED
            try {
                while (isActive && !manualDisconnect.get()) {
                    val line = readBoundedLine(reader) ?: break
                    val msg = LanProtocol.parseSafe(line) ?: continue
                    when (msg.optString("t")) {
                        LanProtocol.Type.ROOM_SNAPSHOT -> {
                            msg.optJSONObject("room")?.let { obj ->
                                val room = LanProtocol.decodeRoomSnapshot(obj)
                                roomId = room.roomId
                                matchId = room.matchId
                                onRoomUpdated(room)
                            }
                        }

                        LanProtocol.Type.START_MATCH -> {
                            msg.optJSONObject("room")?.let { obj ->
                                val room = LanProtocol.decodeRoomSnapshot(obj)
                                roomId = room.roomId
                                matchId = room.matchId
                                resetBattleSeq(room.matchId)
                                onMatchStarted(room)
                            }
                        }

                        LanProtocol.Type.BATTLE_SNAPSHOT -> handleBattleSnapshot(msg)

                        LanProtocol.Type.COMBAT_EVENT -> {
                            onCombatEvent(LanProtocol.decodeCombatEvent(msg))
                        }

                        LanProtocol.Type.KICK -> {
                            manualDisconnect.set(true)
                            sessionToken = ""
                            disconnectState = LanConnectionState.KICKED
                            onError("میزبان شما را از اتاق خارج کرد")
                            break
                        }

                        LanProtocol.Type.HOST_CLOSING -> {
                            manualDisconnect.set(true)
                            sessionToken = ""
                            disconnectState = LanConnectionState.HOST_LEFT
                            onError("میزبان اتاق را بست")
                            break
                        }
                    }
                }
            } catch (_: Exception) {
                // Handled below.
            } finally {
                pingJob?.cancel()
                pingJob = null
                udpJob?.cancel()
                udpJob = null
                closeSockets()
                if (manualDisconnect.get()) {
                    onConnectionChanged(disconnectState)
                } else if (sessionToken.isNotBlank()) {
                    onConnectionChanged(LanConnectionState.RECONNECTING)
                    reconnectJob = scope.launch(Dispatchers.IO) {
                        delay(1500L)
                        establishConnection(attempt = 1)
                    }
                } else {
                    onConnectionChanged(LanConnectionState.DISCONNECTED)
                }
            }
        }
    }

    private fun handleBattleSnapshot(msg: JSONObject) {
        val snap = LanProtocol.decodeBattleSnapshot(msg)
        val accept = synchronized(battleSeqLock) {
            if (snap.matchId.isNotBlank() && snap.matchId != lastBattleMatchId) {
                lastBattleMatchId = snap.matchId
                lastBattleSeq = 0L
            }
            if (snap.isFinished) {
                if (snap.seq > lastBattleSeq) lastBattleSeq = snap.seq
                true
            } else if (snap.seq <= 0L || snap.seq > lastBattleSeq) {
                if (snap.seq > 0L) lastBattleSeq = snap.seq
                true
            } else {
                false
            }
        }
        if (accept) {
            lastSnapshotReceivedMs = System.currentTimeMillis()
            onBattleUpdated(snap)
        }
    }

    private fun resetBattleSeq(newMatchId: String = "") {
        synchronized(battleSeqLock) {
            lastBattleMatchId = newMatchId
            lastBattleSeq = 0L
        }
    }

    fun sendReady(ready: Boolean) {
        if (sessionToken.isBlank()) return
        val msg = LanProtocol.encodeReady(roomId, sessionToken, ready, tcpSeqCounter.getAndIncrement())
        sendTcp(msg.toString())
    }

    fun sendPose(
        pos: Vec3,
        yawDeg: Float,
        pitchDeg: Float,
        weapon: String,
        hasPos: Boolean = true
    ) {
        if (sessionToken.isBlank() || localPlayerId.isBlank()) return
        if (!LanProtocol.isFiniteVec3(pos) || !yawDeg.isFinite() || !pitchDeg.isFinite()) return
        val now = System.currentTimeMillis()
        if (now - lastPoseSentMs < 65L) return // ~15 Hz cap to keep Wi-Fi/Hotspot light
        lastPoseSentMs = now
        val udp = udpSocket ?: return
        val raw = LanProtocol.encodePose(
            roomId = roomId,
            matchId = matchId,
            playerId = localPlayerId,
            token = sessionToken,
            seq = udpSeqCounter.getAndIncrement(),
            pos = pos,
            yawDeg = yawDeg,
            pitchDeg = pitchDeg,
            weaponCode = weapon,
            hasPos = hasPos
        ).toString().toByteArray(Charsets.UTF_8)
        if (!LanProtocol.isWithinUdpMtu(raw.size)) return
        val targetHost = hostIp
        scope.launch(Dispatchers.IO) {
            runCatching {
                val target = InetAddress.getByName(targetHost)
                udp.send(DatagramPacket(raw, raw.size, target, udpPort))
            }
        }
    }

    fun sendFire(
        origin: Vec3,
        dir: Vec3,
        weapon: String,
        hasOrigin: Boolean = true
    ) {
        if (sessionToken.isBlank() || localPlayerId.isBlank()) return
        if (!LanProtocol.isFiniteVec3(origin) || !LanProtocol.isFiniteVec3(dir)) return
        val msg = LanProtocol.encodeFire(
            roomId = roomId,
            matchId = matchId,
            playerId = localPlayerId,
            token = sessionToken,
            seq = tcpSeqCounter.getAndIncrement(),
            origin = origin,
            dir = dir,
            weaponCode = weapon,
            hasOrigin = hasOrigin
        )
        sendTcp(msg.toString())
    }

    fun sendRevive(targetPlayerId: String) {
        if (sessionToken.isBlank() || localPlayerId.isBlank()) return
        val msg = LanProtocol.encodeReviveReq(
            roomId = roomId,
            matchId = matchId,
            playerId = localPlayerId,
            token = sessionToken,
            targetPlayerId = targetPlayerId,
            seq = tcpSeqCounter.getAndIncrement()
        )
        sendTcp(msg.toString())
    }

    fun disconnect(sendLeave: Boolean = true) {
        manualDisconnect.set(true)
        val tok = sessionToken
        sessionToken = ""
        connectJob?.cancel()
        connectJob = null
        reconnectJob?.cancel()
        reconnectJob = null
        pingJob?.cancel()
        pingJob = null
        udpJob?.cancel()
        udpJob = null
        readJob?.cancel()
        readJob = null

        val sw = serialWriter
        serialWriter = null
        if (sendLeave && tok.isNotBlank() && sw != null) {
            val leave = LanProtocol.base(LanProtocol.Type.LEAVE, roomId, matchId, tcpSeqCounter.getAndIncrement()).apply {
                put("tok", tok)
            }.toString()
            sw.closeWithFinalMessage(leave, waitTimeoutMs = 0L)
            tcpSocket = null
        } else {
            sw?.closeNow()
            runCatching { tcpSocket?.close() }
            tcpSocket = null
        }
        runCatching { udpSocket?.close() }
        udpSocket = null
        onConnectionChanged(LanConnectionState.DISCONNECTED)
    }

    private fun sendTcp(line: String) {
        serialWriter?.enqueueReliable(line)
    }

    private fun closeSockets() {
        val sw = serialWriter
        serialWriter = null
        sw?.closeNow()
        runCatching { tcpSocket?.close() }
        tcpSocket = null
        runCatching { udpSocket?.close() }
        udpSocket = null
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
