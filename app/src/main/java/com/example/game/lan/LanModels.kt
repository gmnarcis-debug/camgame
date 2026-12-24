package com.example.game.lan

import com.example.game.EntityKind
import com.example.game.ar.Vec3
import com.example.model.DifficultyLevel

object LanConstants {
    const val PROTOCOL_VERSION = 1
    const val LAN_TCP_PORT = 47820
    const val LAN_DISCOVERY_PORT = 47821
    const val LAN_UDP_GAME_PORT = 47822
    const val LAN_MIN_PLAYERS = 2
    const val LAN_MAX_PLAYERS = 4
    const val MAX_TCP_LINE_BYTES = 16_384
    const val MAX_UDP_SAFE_BYTES = 1_200
    const val MAX_UDP_BYTES = 2_048
    const val MAX_FIRE_ORIGIN_OFFSET_METERS = 1.6f
    const val HEARTBEAT_INTERVAL_MS = 1_000L
    const val CLIENT_TIMEOUT_MS = 8_000L
    const val DISCOVERY_TIMEOUT_MS = 7_000L
    const val NSD_SERVICE_TYPE = "_redlinecam._tcp."
    const val NSD_SERVICE_PREFIX = "RedlineAR_"
}

enum class LanMatchMode(
    val id: String,
    val titleFa: String,
    val descFa: String
) {
    COOP(
        id = "coop",
        titleFa = "همکاری (Co-op)",
        descFa = "تیم ۲ تا ۴ نفره علیه امواج پهپادها و باس‌های مشترک"
    ),
    PVP(
        id = "pvp",
        titleFa = "رقابت (PvP)",
        descFa = "نبرد مستقیم بازیکنان با یکدیگر و جدول امتیاز زنده"
    ),
    TEAM(
        id = "team",
        titleFa = "نبرد تیمی",
        descFa = "تیم آبی در برابر تیم قرمز، بدون آسیب به هم‌تیمی"
    );

    companion object {
        fun fromId(id: String?): LanMatchMode = entries.firstOrNull { it.id == id } ?: COOP
    }
}

enum class PvpWinCondition(
    val id: String,
    val titleFa: String
) {
    MOST_KILLS("most_kills", "بیشترین حذف"),
    LAST_STANDING("last_standing", "آخرین بازمانده");

    companion object {
        fun fromId(id: String?): PvpWinCondition = entries.firstOrNull { it.id == id } ?: MOST_KILLS
    }
}

enum class LanConnectionState(val titleFa: String) {
    DISCONNECTED("قطع شده"),
    CONNECTING("در حال اتصال..."),
    CONNECTED("متصل"),
    RECONNECTING("تلاش مجدد اتصال..."),
    KICKED("اخراج از اتاق"),
    HOST_LEFT("میزبان اتاق را ترک کرد")
}

enum class LanRole {
    NONE,
    HOST,
    CLIENT
}

enum class LanScreenPhase {
    HUB,
    ROOM_LOBBY,
    BATTLE
}

data class LanPlayerInfo(
    val playerId: String,
    val callsign: String,
    val isHost: Boolean = false,
    val isReady: Boolean = false,
    val isConnected: Boolean = true,
    val weaponCode: String = "AR-47",
    val pos: Vec3 = Vec3.ZERO,
    val yawDeg: Float = 0f,
    val pitchDeg: Float = 0f,
    val hp: Int = 100,
    val maxHp: Int = 100,
    val shield: Int = 50,
    val maxShield: Int = 50,
    val score: Int = 0,
    val kills: Int = 0,
    val deaths: Int = 0,
    val isDowned: Boolean = false,
    val isEliminated: Boolean = false,
    val respawnInSec: Int = 0,
    val lastPingMs: Int = 0,
    val team: Int = 0 // 0 = blue, 1 = red (TEAM mode only)
)

data class LanEnemySnapshot(
    val id: Long,
    val kind: EntityKind,
    val pos: Vec3,
    val yawDeg: Float,
    val pitchDeg: Float,
    val hp: Int,
    val maxHp: Int,
    val shield: Int,
    val maxShield: Int,
    val bossPhase: Int = 1,
    val hitFlashMs: Long = 0L,
    val stunned: Boolean = false
)

data class LanCombatEvent(
    val id: Long,
    val type: String, // FIRE_BEAM, HIT, KILL, EXPLOSION, BOSS_PHASE, REVIVE
    val actorId: String,
    val targetId: String,
    val startPos: Vec3 = Vec3.ZERO,
    val endPos: Vec3 = Vec3.ZERO,
    val value: Int = 0,
    val labelFa: String = "",
    val createdAtMs: Long = System.currentTimeMillis()
)

data class LanRoomSnapshot(
    val roomId: String = "",
    val roomCode: String = "",
    val hostIp: String = "",
    val hostPort: Int = LanConstants.LAN_TCP_PORT,
    val hostId: String = "",
    val matchId: String = "",
    val matchMode: LanMatchMode = LanMatchMode.COOP,
    val winCondition: PvpWinCondition = PvpWinCondition.MOST_KILLS,
    val difficulty: DifficultyLevel = DifficultyLevel.NORMAL,
    val matchDurationSec: Int = 180,
    val maxPlayers: Int = LanConstants.LAN_MAX_PLAYERS,
    val inMatch: Boolean = false,
    val players: List<LanPlayerInfo> = emptyList()
)

data class LanBattleSnapshot(
    val matchId: String = "",
    val seq: Long = 0L,
    val matchMode: LanMatchMode = LanMatchMode.COOP,
    val winCondition: PvpWinCondition = PvpWinCondition.MOST_KILLS,
    val timerSec: Int = 180,
    val wave: Int = 1,
    val teamScore: Int = 0,
    val bossActive: Boolean = false,
    val bossPhase: Int = 1,
    val isFinished: Boolean = false,
    val victory: Boolean = false,
    val winnerId: String = "",
    val winnerReasonFa: String = "",
    val players: List<LanPlayerInfo> = emptyList(),
    val enemies: List<LanEnemySnapshot> = emptyList()
)

data class LanDiscoveredHost(
    val roomCode: String,
    val hostName: String,
    val hostIp: String,
    val tcpPort: Int,
    val matchMode: LanMatchMode,
    val playerCount: Int,
    val maxPlayers: Int,
    val lastSeenMs: Long
)

data class LanCalibrationState(
    val isCalibrated: Boolean = false,
    val originOffset: Vec3 = Vec3.ZERO,
    val yawOffsetDeg: Float = 0f,
    val statusFa: String = "مبدأ مشترک هنوز کالیبره نشده است"
) {
    /** Transforms a raw device-local coordinate into the shared room coordinate frame. */
    fun toSharedPos(localPos: Vec3): Vec3 {
        val dx = localPos.x - originOffset.x
        val dy = localPos.y - originOffset.y
        val dz = localPos.z - originOffset.z
        val rad = Math.toRadians((-yawOffsetDeg).toDouble())
        val c = kotlin.math.cos(rad).toFloat()
        val s = kotlin.math.sin(rad).toFloat()
        return Vec3(dx * c - dz * s, dy, dx * s + dz * c)
    }

    /** Transforms a raw device-local direction vector into the shared room coordinate frame. */
    fun toSharedDir(localDir: Vec3): Vec3 {
        val rad = Math.toRadians((-yawOffsetDeg).toDouble())
        val c = kotlin.math.cos(rad).toFloat()
        val s = kotlin.math.sin(rad).toFloat()
        return Vec3(localDir.x * c - localDir.z * s, localDir.y, localDir.x * s + localDir.z * c).normalized()
    }

    /** Transforms a raw device-local yaw angle (degrees) into the shared room frame. */
    fun toSharedYaw(localYawDeg: Float): Float = localYawDeg - yawOffsetDeg

    /** Transforms a shared room coordinate back into this device's local AR frame. */
    fun toLocalPos(sharedPos: Vec3): Vec3 {
        val rad = Math.toRadians(yawOffsetDeg.toDouble())
        val c = kotlin.math.cos(rad).toFloat()
        val s = kotlin.math.sin(rad).toFloat()
        return Vec3(
            sharedPos.x * c - sharedPos.z * s + originOffset.x,
            sharedPos.y + originOffset.y,
            sharedPos.x * s + sharedPos.z * c + originOffset.z
        )
    }
}

data class LanUiState(
    val phase: LanScreenPhase = LanScreenPhase.HUB,
    val role: LanRole = LanRole.NONE,
    val connectionState: LanConnectionState = LanConnectionState.DISCONNECTED,
    val localPlayerId: String = "",
    val localIpAddresses: List<String> = emptyList(),
    val isLanAvailable: Boolean = false,
    val isDiscovering: Boolean = false,
    val discoveredHosts: List<LanDiscoveredHost> = emptyList(),
    val room: LanRoomSnapshot = LanRoomSnapshot(),
    val battle: LanBattleSnapshot? = null,
    val recentEvents: List<LanCombatEvent> = emptyList(),
    val calibration: LanCalibrationState = LanCalibrationState(),
    val statusBannerFa: String? = null,
    val errorFa: String? = null,
    val localAmmo: Int = 28,
    val localMagSize: Int = 28,
    val isReloading: Boolean = false,
    val tracerAlpha: Float = 0f,
    val hitMarkerAlpha: Float = 0f,
    val damageFlashAlpha: Float = 0f,
    // Temporary Multiplayer debug diagnostics (defaulted so existing callers stay unchanged)
    val rawLocalPos: Vec3 = Vec3.ZERO,
    val rawLocalYawDeg: Float = 0f,
    val hasLocalTranslation: Boolean = false,
    val lastPoseSentMs: Long = 0L,
    val lastPoseReceivedMs: Long = 0L,
    val lastSnapshotReceivedMs: Long = 0L,
    val tcpConnected: Boolean = false,
    val udpActive: Boolean = false
) {
    val qrPayload: String
        get() = if (room.roomCode.isBlank()) ""
        else "RL1|${room.roomCode}|${room.hostIp}|${room.hostPort}|${room.matchId.ifBlank { "LOBBY" }}"
}
