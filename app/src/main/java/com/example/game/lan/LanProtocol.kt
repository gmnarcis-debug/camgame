package com.example.game.lan

import com.example.game.EntityKind
import com.example.game.ar.Vec3
import com.example.model.DifficultyLevel
import org.json.JSONArray
import org.json.JSONObject
import java.security.SecureRandom
import java.util.Locale

/**
 * Versioned JSON wire protocol and strict input sanitizer for 100% offline LAN multiplayer.
 * Uses built-in org.json so zero external dependencies are needed.
 */
object LanProtocol {
    private const val CODE_ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"
    private val ROOM_CODE_REGEX = Regex("^[A-Z2-9]{4}$")
    private val IPV4_REGEX = Regex("^(\\d{1,3})\\.(\\d{1,3})\\.(\\d{1,3})\\.(\\d{1,3})$")
    private val random = SecureRandom()

    object Type {
        const val JOIN_REQ = "JOIN_REQ"
        const val JOIN_OK = "JOIN_OK"
        const val JOIN_ERR = "JOIN_ERR"
        const val READY = "READY"
        const val ROOM_CONFIG = "ROOM_CONFIG"
        const val ROOM_SNAPSHOT = "ROOM_SNAPSHOT"
        const val KICK = "KICK"
        const val LEAVE = "LEAVE"
        const val HOST_CLOSING = "HOST_CLOSING"
        const val START_MATCH = "START_MATCH"
        const val PING = "PING"
        const val PONG = "PONG"
        const val POSE = "POSE"
        const val FIRE = "FIRE"
        const val REVIVE_REQ = "REVIVE_REQ"
        const val BATTLE_SNAPSHOT = "BATTLE_SNAPSHOT"
        const val COMBAT_EVENT = "COMBAT_EVENT"
        const val REMATCH = "REMATCH"
        const val DISCOVER_PING = "DISCOVER_PING"
        const val DISCOVER_PONG = "DISCOVER_PONG"
    }

    fun generateRoomCode(): String = buildString(4) {
        repeat(4) {
            append(CODE_ALPHABET[random.nextInt(CODE_ALPHABET.length)])
        }
    }

    fun generateToken(bytes: Int = 12): String {
        val buf = ByteArray(bytes)
        random.nextBytes(buf)
        return buf.joinToString("") { "%02x".format(it) }
    }

    fun normalizeRoomCode(raw: String): String =
        raw.trim().uppercase(Locale.US).filter { it in CODE_ALPHABET }.take(4)

    fun isValidRoomCode(code: String): Boolean = ROOM_CODE_REGEX.matches(code.trim().uppercase(Locale.US))

    fun sanitizeCallsign(raw: String): String {
        val cleaned = raw.replace(Regex("[\\p{Cntrl}]"), "").trim().take(18)
        return cleaned.ifEmpty { "بازیکن" }
    }

    fun isValidIpv4(ip: String): Boolean {
        val match = IPV4_REGEX.matchEntire(ip.trim()) ?: return false
        return match.groupValues.drop(1).all { seg ->
            val v = seg.toIntOrNull() ?: return false
            v in 0..255
        }
    }

    fun isPrivateLanIpv4(ip: String): Boolean {
        if (!isValidIpv4(ip)) return false
        val p = ip.trim().split(".").map { it.toInt() }
        return p[0] == 10 ||
            (p[0] == 172 && p[1] in 16..31) ||
            (p[0] == 192 && p[1] == 168) ||
            (p[0] == 169 && p[1] == 254)
    }

    fun isFiniteVec3(v: Vec3): Boolean =
        v.x.isFinite() && v.y.isFinite() && v.z.isFinite()

    fun isWithinUdpMtu(byteCount: Int): Boolean =
        byteCount in 1..LanConstants.MAX_UDP_SAFE_BYTES

    fun parseSafe(line: String, maxBytes: Int = LanConstants.MAX_TCP_LINE_BYTES): JSONObject? {
        if (line.isBlank() || line.toByteArray(Charsets.UTF_8).size > maxBytes) return null
        return try {
            JSONObject(line)
        } catch (_: Exception) {
            null
        }
    }

    fun base(type: String, roomId: String = "", matchId: String = "", seq: Long = 0L): JSONObject {
        return JSONObject().apply {
            put("v", LanConstants.PROTOCOL_VERSION)
            put("t", type)
            put("ts", System.currentTimeMillis())
            if (roomId.isNotEmpty()) put("rid", roomId)
            if (matchId.isNotEmpty()) put("mid", matchId)
            if (seq > 0L) put("seq", seq)
        }
    }

    fun encodeJoinReq(
        roomCode: String,
        callsign: String,
        weaponCode: String,
        reconnectToken: String = ""
    ): JSONObject = base(Type.JOIN_REQ).apply {
        put("code", normalizeRoomCode(roomCode))
        put("name", sanitizeCallsign(callsign))
        put("wpn", weaponCode.take(12))
        if (reconnectToken.isNotBlank()) put("rtok", reconnectToken.take(40))
    }

    fun encodeJoinOk(playerId: String, sessionToken: String, room: LanRoomSnapshot): JSONObject =
        base(Type.JOIN_OK, room.roomId, room.matchId).apply {
            put("pid", playerId)
            put("tok", sessionToken)
            put("room", encodeRoomSnapshot(room))
        }

    fun encodeJoinErr(reasonFa: String): JSONObject = base(Type.JOIN_ERR).apply {
        put("msg", reasonFa.take(120))
    }

    fun encodeReady(roomId: String, token: String, ready: Boolean, seq: Long): JSONObject =
        base(Type.READY, roomId, seq = seq).apply {
            put("tok", token)
            put("rdy", ready)
        }

    fun encodeRoomConfig(
        roomId: String,
        mode: LanMatchMode,
        winCondition: PvpWinCondition,
        durationSec: Int,
        difficulty: DifficultyLevel
    ): JSONObject = base(Type.ROOM_CONFIG, roomId).apply {
        put("mode", mode.id)
        put("win", winCondition.id)
        put("dur", durationSec.coerceIn(60, 420))
        put("diff", difficulty.id)
    }

    fun encodePose(
        roomId: String,
        matchId: String,
        playerId: String,
        token: String,
        seq: Long,
        pos: Vec3,
        yawDeg: Float,
        pitchDeg: Float,
        weaponCode: String,
        hasPos: Boolean = true
    ): JSONObject = base(Type.POSE, roomId, matchId, seq).apply {
        put("pid", playerId)
        put("tok", token)
        put("hp", hasPos)
        put("px", pos.x.toDouble())
        put("py", pos.y.toDouble())
        put("pz", pos.z.toDouble())
        put("yaw", yawDeg.toDouble())
        put("pit", pitchDeg.toDouble())
        put("wpn", weaponCode.take(12))
    }

    fun encodeFire(
        roomId: String,
        matchId: String,
        playerId: String,
        token: String,
        seq: Long,
        origin: Vec3,
        dir: Vec3,
        weaponCode: String,
        hasOrigin: Boolean = true
    ): JSONObject = base(Type.FIRE, roomId, matchId, seq).apply {
        put("pid", playerId)
        put("tok", token)
        put("ho", hasOrigin)
        put("ox", origin.x.toDouble())
        put("oy", origin.y.toDouble())
        put("oz", origin.z.toDouble())
        put("dx", dir.x.toDouble())
        put("dy", dir.y.toDouble())
        put("dz", dir.z.toDouble())
        put("wpn", weaponCode.take(12))
    }

    fun encodeReviveReq(roomId: String, matchId: String, playerId: String, token: String, targetPlayerId: String, seq: Long): JSONObject =
        base(Type.REVIVE_REQ, roomId, matchId, seq).apply {
            put("pid", playerId)
            put("tok", token)
            put("tid", targetPlayerId.take(32))
        }

    fun encodePlayer(p: LanPlayerInfo): JSONObject = JSONObject().apply {
        put("pid", p.playerId)
        put("name", p.callsign)
        put("host", p.isHost)
        put("rdy", p.isReady)
        put("con", p.isConnected)
        put("wpn", p.weaponCode)
        put("px", p.pos.x.toDouble())
        put("py", p.pos.y.toDouble())
        put("pz", p.pos.z.toDouble())
        put("yaw", p.yawDeg.toDouble())
        put("pit", p.pitchDeg.toDouble())
        put("hp", p.hp)
        put("mhp", p.maxHp)
        put("sh", p.shield)
        put("msh", p.maxShield)
        put("sc", p.score)
        put("kl", p.kills)
        put("dt", p.deaths)
        put("dn", p.isDowned)
        put("el", p.isEliminated)
        put("rs", p.respawnInSec)
        put("pg", p.lastPingMs)
        put("tm", p.team)
    }

    fun decodePlayer(obj: JSONObject): LanPlayerInfo = LanPlayerInfo(
        team = obj.optInt("tm", 0),
        playerId = obj.optString("pid"),
        callsign = sanitizeCallsign(obj.optString("name", "بازیکن")),
        isHost = obj.optBoolean("host", false),
        isReady = obj.optBoolean("rdy", false),
        isConnected = obj.optBoolean("con", true),
        weaponCode = obj.optString("wpn", "AR-47").take(12),
        pos = Vec3(
            obj.optDouble("px", 0.0).toFloat().coerceIn(-30f, 30f),
            obj.optDouble("py", 0.0).toFloat().coerceIn(-10f, 10f),
            obj.optDouble("pz", 0.0).toFloat().coerceIn(-30f, 30f)
        ),
        yawDeg = obj.optDouble("yaw", 0.0).toFloat(),
        pitchDeg = obj.optDouble("pit", 0.0).toFloat().coerceIn(-89f, 89f),
        hp = obj.optInt("hp", 100).coerceIn(0, 500),
        maxHp = obj.optInt("mhp", 100).coerceIn(1, 500),
        shield = obj.optInt("sh", 50).coerceIn(0, 500),
        maxShield = obj.optInt("msh", 50).coerceIn(0, 500),
        score = obj.optInt("sc", 0).coerceAtLeast(0),
        kills = obj.optInt("kl", 0).coerceAtLeast(0),
        deaths = obj.optInt("dt", 0).coerceAtLeast(0),
        isDowned = obj.optBoolean("dn", false),
        isEliminated = obj.optBoolean("el", false),
        respawnInSec = obj.optInt("rs", 0).coerceAtLeast(0),
        lastPingMs = obj.optInt("pg", 0).coerceIn(0, 9999)
    )

    fun encodeEnemy(e: LanEnemySnapshot): JSONObject = JSONObject().apply {
        put("id", e.id)
        put("k", e.kind.name)
        put("px", e.pos.x.toDouble())
        put("py", e.pos.y.toDouble())
        put("pz", e.pos.z.toDouble())
        put("yaw", e.yawDeg.toDouble())
        put("pit", e.pitchDeg.toDouble())
        put("hp", e.hp)
        put("mhp", e.maxHp)
        put("sh", e.shield)
        put("msh", e.maxShield)
        put("bp", e.bossPhase)
        put("hf", e.hitFlashMs)
        put("st", e.stunned)
    }

    fun decodeEnemy(obj: JSONObject): LanEnemySnapshot {
        val kind = try {
            EntityKind.valueOf(obj.optString("k", EntityKind.SCOUT_DRONE.name))
        } catch (_: Exception) {
            EntityKind.SCOUT_DRONE
        }
        return LanEnemySnapshot(
            id = obj.optLong("id", 0L),
            kind = kind,
            pos = Vec3(
                obj.optDouble("px", 0.0).toFloat(),
                obj.optDouble("py", 0.0).toFloat(),
                obj.optDouble("pz", -2.5).toFloat()
            ),
            yawDeg = obj.optDouble("yaw", 0.0).toFloat(),
            pitchDeg = obj.optDouble("pit", 0.0).toFloat(),
            hp = obj.optInt("hp", 50).coerceAtLeast(0),
            maxHp = obj.optInt("mhp", 50).coerceAtLeast(1),
            shield = obj.optInt("sh", 0).coerceAtLeast(0),
            maxShield = obj.optInt("msh", 0).coerceAtLeast(0),
            bossPhase = obj.optInt("bp", 1).coerceIn(1, 3),
            hitFlashMs = obj.optLong("hf", 0L).coerceAtLeast(0L),
            stunned = obj.optBoolean("st", false)
        )
    }

    fun encodeRoomSnapshot(room: LanRoomSnapshot): JSONObject = JSONObject().apply {
        put("rid", room.roomId)
        put("code", room.roomCode)
        put("hip", room.hostIp)
        put("hport", room.hostPort)
        put("hid", room.hostId)
        put("mid", room.matchId)
        put("mode", room.matchMode.id)
        put("win", room.winCondition.id)
        put("diff", room.difficulty.id)
        put("dur", room.matchDurationSec)
        put("maxp", room.maxPlayers)
        put("inm", room.inMatch)
        put("pls", JSONArray().apply { room.players.forEach { put(encodePlayer(it)) } })
    }

    fun decodeRoomSnapshot(obj: JSONObject): LanRoomSnapshot {
        val arr = obj.optJSONArray("pls") ?: JSONArray()
        val players = (0 until arr.length()).mapNotNull { i -> arr.optJSONObject(i)?.let(::decodePlayer) }
        return LanRoomSnapshot(
            roomId = obj.optString("rid"),
            roomCode = obj.optString("code"),
            hostIp = obj.optString("hip"),
            hostPort = obj.optInt("hport", LanConstants.LAN_TCP_PORT),
            hostId = obj.optString("hid"),
            matchId = obj.optString("mid"),
            matchMode = LanMatchMode.fromId(obj.optString("mode")),
            winCondition = PvpWinCondition.fromId(obj.optString("win")),
            difficulty = DifficultyLevel.fromId(obj.optString("diff")),
            matchDurationSec = obj.optInt("dur", 180).coerceIn(60, 420),
            maxPlayers = obj.optInt("maxp", LanConstants.LAN_MAX_PLAYERS).coerceIn(2, 4),
            inMatch = obj.optBoolean("inm", false),
            players = players
        )
    }

    fun encodeBattleSnapshot(roomId: String, snap: LanBattleSnapshot): JSONObject =
        base(Type.BATTLE_SNAPSHOT, roomId, snap.matchId, snap.seq).apply {
            put("mode", snap.matchMode.id)
            put("win", snap.winCondition.id)
            put("tmr", snap.timerSec)
            put("wv", snap.wave)
            put("tsc", snap.teamScore)
            put("ba", snap.bossActive)
            put("bp", snap.bossPhase)
            put("fin", snap.isFinished)
            put("vic", snap.victory)
            put("wid", snap.winnerId)
            put("wrs", snap.winnerReasonFa)
            put("pls", JSONArray().apply { snap.players.forEach { put(encodePlayer(it)) } })
            put("ens", JSONArray().apply { snap.enemies.forEach { put(encodeEnemy(it)) } })
        }

    fun decodeBattleSnapshot(obj: JSONObject): LanBattleSnapshot {
        val pArr = obj.optJSONArray("pls") ?: JSONArray()
        val eArr = obj.optJSONArray("ens") ?: JSONArray()
        return LanBattleSnapshot(
            matchId = obj.optString("mid"),
            seq = obj.optLong("seq", 0L),
            matchMode = LanMatchMode.fromId(obj.optString("mode")),
            winCondition = PvpWinCondition.fromId(obj.optString("win")),
            timerSec = obj.optInt("tmr", 0).coerceAtLeast(0),
            wave = obj.optInt("wv", 1).coerceAtLeast(1),
            teamScore = obj.optInt("tsc", 0).coerceAtLeast(0),
            bossActive = obj.optBoolean("ba", false),
            bossPhase = obj.optInt("bp", 1).coerceIn(1, 3),
            isFinished = obj.optBoolean("fin", false),
            victory = obj.optBoolean("vic", false),
            winnerId = obj.optString("wid"),
            winnerReasonFa = obj.optString("wrs"),
            players = (0 until pArr.length()).mapNotNull { i -> pArr.optJSONObject(i)?.let(::decodePlayer) },
            enemies = (0 until eArr.length()).mapNotNull { i -> eArr.optJSONObject(i)?.let(::decodeEnemy) }
        )
    }

    fun encodeCombatEvent(roomId: String, matchId: String, ev: LanCombatEvent): JSONObject =
        base(Type.COMBAT_EVENT, roomId, matchId).apply {
            put("eid", ev.id)
            put("et", ev.type)
            put("aid", ev.actorId)
            put("tid", ev.targetId)
            put("sx", ev.startPos.x.toDouble())
            put("sy", ev.startPos.y.toDouble())
            put("sz", ev.startPos.z.toDouble())
            put("ex", ev.endPos.x.toDouble())
            put("ey", ev.endPos.y.toDouble())
            put("ez", ev.endPos.z.toDouble())
            put("val", ev.value)
            put("lbl", ev.labelFa.take(64))
        }

    fun decodeCombatEvent(obj: JSONObject): LanCombatEvent = LanCombatEvent(
        id = obj.optLong("eid", 0L),
        type = obj.optString("et", "HIT"),
        actorId = obj.optString("aid"),
        targetId = obj.optString("tid"),
        startPos = Vec3(
            obj.optDouble("sx", 0.0).toFloat(),
            obj.optDouble("sy", 0.0).toFloat(),
            obj.optDouble("sz", 0.0).toFloat()
        ),
        endPos = Vec3(
            obj.optDouble("ex", 0.0).toFloat(),
            obj.optDouble("ey", 0.0).toFloat(),
            obj.optDouble("ez", 0.0).toFloat()
        ),
        value = obj.optInt("val", 0),
        labelFa = obj.optString("lbl")
    )

    fun encodeDiscoverPong(room: LanRoomSnapshot, hostName: String): JSONObject =
        base(Type.DISCOVER_PONG, room.roomId, room.matchId).apply {
            put("code", room.roomCode)
            put("hname", sanitizeCallsign(hostName))
            put("hip", room.hostIp)
            put("hport", room.hostPort)
            put("mode", room.matchMode.id)
            put("pc", room.players.size)
            put("maxp", room.maxPlayers)
        }

    fun decodeDiscoverPong(obj: JSONObject, fallbackIp: String): LanDiscoveredHost? {
        val code = normalizeRoomCode(obj.optString("code"))
        if (!isValidRoomCode(code)) return null
        val ip = obj.optString("hip").takeIf { isValidIpv4(it) } ?: fallbackIp
        if (!isValidIpv4(ip)) return null
        return LanDiscoveredHost(
            roomCode = code,
            hostName = sanitizeCallsign(obj.optString("hname", "میزبان")),
            hostIp = ip,
            tcpPort = obj.optInt("hport", LanConstants.LAN_TCP_PORT).coerceIn(1024, 65535),
            matchMode = LanMatchMode.fromId(obj.optString("mode")),
            playerCount = obj.optInt("pc", 1).coerceIn(1, LanConstants.LAN_MAX_PLAYERS),
            maxPlayers = obj.optInt("maxp", LanConstants.LAN_MAX_PLAYERS).coerceIn(2, 4),
            lastSeenMs = System.currentTimeMillis()
        )
    }

    /**
     * Parses QR marker string generated by Host: RL1|AB34|192.168.43.1|47820|m123
     */
    fun parseQrPayload(raw: String): Triple<String, String, Int>? {
        val parts = raw.trim().split("|")
        if (parts.size < 4 || parts[0] != "RL1") return null
        val code = normalizeRoomCode(parts[1])
        val ip = parts[2].trim()
        val port = parts[3].toIntOrNull() ?: LanConstants.LAN_TCP_PORT
        if (!isValidRoomCode(code) || !isValidIpv4(ip) || port !in 1024..65535) return null
        return Triple(code, ip, port)
    }
}

/**
 * Tracks recent packet sequence numbers per sender to reject duplicates and very old
 * out-of-order packets while keeping memory strictly bounded.
 */
class SequenceFilter(private val windowSize: Long = 64L) {
    private var maxSeq: Long = 0L
    private val seen = LinkedHashSet<Long>()

    @Synchronized
    fun accept(seq: Long): Boolean {
        if (seq <= 0L) return false
        if (seq in seen) return false
        if (maxSeq > 0L && seq < maxSeq - windowSize) return false
        if (seq > maxSeq) maxSeq = seq
        seen.add(seq)
        while (seen.size > windowSize.toInt() * 2) {
            val it = seen.iterator()
            if (it.hasNext()) {
                it.next()
                it.remove()
            } else break
        }
        return true
    }

    @Synchronized
    fun reset() {
        maxSeq = 0L
        seen.clear()
    }
}

/**
 * Independent sequence filters for reliable TCP messages (READY, FIRE, REVIVE_REQ, LEAVE)
 * and fast UDP datagrams (POSE) so high-rate UDP updates can never cause valid TCP actions
 * to be rejected as stale.
 */
class ChannelSequenceFilter(windowSize: Long = 64L) {
    val tcp = SequenceFilter(windowSize)
    val udp = SequenceFilter(windowSize)

    fun acceptTcp(seq: Long): Boolean = tcp.accept(seq)
    fun acceptUdp(seq: Long): Boolean = udp.accept(seq)

    fun reset() {
        tcp.reset()
        udp.reset()
    }
}
