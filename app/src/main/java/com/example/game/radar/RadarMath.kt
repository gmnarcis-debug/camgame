package com.example.game.radar

import com.example.game.BattleEntity
import com.example.game.EntityKind
import com.example.game.ar.Vec3
import com.example.game.lan.LanEnemySnapshot
import com.example.game.lan.LanPlayerInfo
import com.example.game.lan.MpSpatialMath
import com.example.game.lan.SmoothedPlayerPose
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

enum class RadarMarkerKind {
    TEAMMATE,
    RIVAL,
    ENEMY,
    HEAVY_ENEMY,
    BOSS,
    BOMB,
    GRENADE
}

data class RadarMarker(
    val id: String,
    val label: String,
    val kind: RadarMarkerKind,
    val worldPos: Vec3,
    val distanceMeters: Float,
    /** Normalized offset relative to radar center in [-1..1] (y negative = ahead/up). */
    val normX: Float,
    val normY: Float,
    val clampedToEdge: Boolean,
    val isStale: Boolean = false,
    val isDisconnected: Boolean = false,
    val isDowned: Boolean = false
)

data class RadarExclusion(
    val id: String,
    val kindLabel: String,
    val reason: String
)

data class RadarDebugReport(
    val receivedPlayersCount: Int = 0,
    val aliveEnemiesCount: Int = 0,
    val localPos: Vec3 = Vec3.ZERO,
    val localYawDeg: Float = 0f,
    val maxRangeMeters: Float = 8.0f,
    val markers: List<RadarMarker> = emptyList(),
    val exclusions: List<RadarExclusion> = emptyList(),
    val otherPlayerCoords: List<String> = emptyList(),
    val enemyCoords: List<String> = emptyList()
) {
    val drawnMarkersCount: Int get() = markers.size
}

/**
 * Shared pure-Kotlin radar projection & diagnostic builder used by BOTH
 * Single-Player TacticalRadar and Multiplayer MpMiniRadar.
 *
 * Right-handed world frame (matches Vec3.fromSpherical & ARCore):
 * - +X: Right
 * - +Y: Up
 * - -Z: Forward (yaw = 0 deg)
 * - +yawDeg: Turning RIGHT (clockwise from above)
 *
 * Radar 2D frame (Compose Canvas):
 * - normX > 0: RIGHT
 * - normY < 0: AHEAD (UP)
 * - Out-of-range targets are radially clamped onto the circle perimeter (normLen = 1.0)
 *   so they are NEVER sliced off by CircleShape clipping.
 */
object RadarMath {
    const val DEFAULT_MULTIPLAYER_RANGE_METERS = 8.5f
    const val DEFAULT_SINGLEPLAYER_RANGE_METERS = 5.0f

    fun isFiniteVec3(v: Vec3): Boolean = v.x.isFinite() && v.y.isFinite() && v.z.isFinite()

    /**
     * Projects a 3D world position onto normalized 2D radar coordinates inside the unit circle.
     * Returns Pair(Triple(normX, normY, distanceMeters), clampedToEdge), or null if non-finite.
     */
    fun projectWorldToRadar(
        targetPos: Vec3,
        viewerPos: Vec3,
        viewerYawDeg: Float,
        maxRangeMeters: Float
    ): ProjectedRadarPoint? {
        if (!isFiniteVec3(targetPos) || !isFiniteVec3(viewerPos) || !viewerYawDeg.isFinite()) return null
        if (!maxRangeMeters.isFinite() || maxRangeMeters <= 0.1f) return null

        val dx = targetPos.x - viewerPos.x
        val dz = targetPos.z - viewerPos.z
        val horizDist = hypot(dx.toDouble(), dz.toDouble()).toFloat()
        if (!horizDist.isFinite()) return null

        val yawRad = Math.toRadians((-viewerYawDeg).toDouble())
        val cosY = cos(yawRad).toFloat()
        val sinY = sin(yawRad).toFloat()
        // Rotate relative world (dx, dz) into viewer's forward-up frame.
        val rx = dx * cosY - dz * sinY
        val rz = dx * sinY + dz * cosY

        val rawLen = hypot(rx.toDouble(), rz.toDouble()).toFloat()
        val clamped = rawLen > maxRangeMeters
        val (nx, ny) = if (rawLen < 1e-4f) {
            0f to 0f
        } else if (clamped) {
            // Radial circular clamp keeps diagonal out-of-range entities visible on the rim.
            (rx / rawLen) to (rz / rawLen)
        } else {
            (rx / maxRangeMeters) to (rz / maxRangeMeters)
        }

        return ProjectedRadarPoint(
            normX = nx,
            normY = ny,
            distanceMeters = horizDist,
            clampedToEdge = clamped
        )
    }

    data class ProjectedRadarPoint(
        val normX: Float,
        val normY: Float,
        val distanceMeters: Float,
        val clampedToEdge: Boolean
    )

    /** Builds Multiplayer radar markers & debug report from real host/LAN snapshots and smoother cache. */
    fun buildMultiplayerRadar(
        localId: String,
        localPos: Vec3,
        localYawDeg: Float,
        allPlayers: List<LanPlayerInfo>,
        smoothedRemotePlayers: List<SmoothedPlayerPose>,
        enemies: List<LanEnemySnapshot>,
        isPvp: Boolean,
        maxRangeMeters: Float = DEFAULT_MULTIPLAYER_RANGE_METERS
    ): RadarDebugReport {
        val markers = mutableListOf<RadarMarker>()
        val exclusions = mutableListOf<RadarExclusion>()
        val otherCoords = mutableListOf<String>()
        val enemyCoords = mutableListOf<String>()

        var aliveEnemiesCount = 0

        // 1) Process live enemies from authoritative LAN snapshot.
        for (e in enemies) {
            val idStr = "E${e.id}"
            enemyCoords.add(
                "$idStr(${e.kind.name},hp=${e.hp},${fmt(e.pos)})"
            )
            if (e.hp <= 0) {
                exclusions.add(RadarExclusion(idStr, "ENEMY", "hp<=0 (مرده)"))
                continue
            }
            aliveEnemiesCount++
            val pt = projectWorldToRadar(e.pos, localPos, localYawDeg, maxRangeMeters)
            if (pt == null) {
                exclusions.add(RadarExclusion(idStr, "ENEMY", "مختصات نامعتبر (NaN/Inf)"))
                continue
            }
            val kind = when (e.kind) {
                EntityKind.BOSS_OVERLORD -> RadarMarkerKind.BOSS
                EntityKind.HEAVY_DRONE -> RadarMarkerKind.HEAVY_ENEMY
                EntityKind.BOMB_UNIT -> RadarMarkerKind.BOMB
                else -> RadarMarkerKind.ENEMY
            }
            markers.add(
                RadarMarker(
                    id = idStr,
                    label = e.kind.name,
                    kind = kind,
                    worldPos = e.pos,
                    distanceMeters = pt.distanceMeters,
                    normX = pt.normX,
                    normY = pt.normY,
                    clampedToEdge = pt.clampedToEdge
                )
            )
        }

        // 2) Process remote players using smoothed cache + raw snapshot tracking for exclusions.
        val smoothedById = smoothedRemotePlayers.associateBy { it.player.playerId }
        val handledIds = HashSet<String>()

        for (p in allPlayers) {
            if (p.playerId == localId) continue
            handledIds.add(p.playerId)
            otherCoords.add(
                "${p.playerId}(con=${p.isConnected},el=${p.isEliminated},${fmt(p.pos)})"
            )
            if (p.isEliminated) {
                exclusions.add(RadarExclusion(p.playerId, "PLAYER", "حذف‌شده (Eliminated)"))
                continue
            }
            val smoothed = smoothedById[p.playerId]
            val usePos = smoothed?.smoothedPos ?: p.pos
            val isDisconnected = !p.isConnected
            val isStale = smoothed?.isStale == true

            val pt = projectWorldToRadar(usePos, localPos, localYawDeg, maxRangeMeters)
            if (pt == null) {
                exclusions.add(RadarExclusion(p.playerId, "PLAYER", "مختصات نامعتبر (NaN/Inf)"))
                continue
            }
            markers.add(
                RadarMarker(
                    id = p.playerId,
                    label = p.callsign,
                    kind = if (isPvp) RadarMarkerKind.RIVAL else RadarMarkerKind.TEAMMATE,
                    worldPos = usePos,
                    distanceMeters = pt.distanceMeters,
                    normX = pt.normX,
                    normY = pt.normY,
                    clampedToEdge = pt.clampedToEdge,
                    isStale = isStale,
                    isDisconnected = isDisconnected,
                    isDowned = p.isDowned
                )
            )
        }

        // Also include any smoothed remote players briefly missing from the latest snapshot.
        for (smoothed in smoothedRemotePlayers) {
            val pid = smoothed.player.playerId
            if (pid == localId || pid in handledIds) continue
            otherCoords.add("$pid(cached,stale=${smoothed.isStale},${fmt(smoothed.smoothedPos)})")
            if (smoothed.player.isEliminated) {
                exclusions.add(RadarExclusion(pid, "PLAYER", "حذف‌شده (Eliminated)"))
                continue
            }
            val pt = projectWorldToRadar(smoothed.smoothedPos, localPos, localYawDeg, maxRangeMeters)
            if (pt == null) {
                exclusions.add(RadarExclusion(pid, "PLAYER", "مختصات نامعتبر (NaN/Inf)"))
                continue
            }
            markers.add(
                RadarMarker(
                    id = pid,
                    label = smoothed.player.callsign,
                    kind = if (isPvp) RadarMarkerKind.RIVAL else RadarMarkerKind.TEAMMATE,
                    worldPos = smoothed.smoothedPos,
                    distanceMeters = pt.distanceMeters,
                    normX = pt.normX,
                    normY = pt.normY,
                    clampedToEdge = pt.clampedToEdge,
                    isStale = true,
                    isDisconnected = !smoothed.player.isConnected,
                    isDowned = smoothed.player.isDowned
                )
            )
        }

        return RadarDebugReport(
            receivedPlayersCount = allPlayers.size,
            aliveEnemiesCount = aliveEnemiesCount,
            localPos = localPos,
            localYawDeg = localYawDeg,
            maxRangeMeters = maxRangeMeters,
            markers = markers,
            exclusions = exclusions,
            otherPlayerCoords = otherCoords,
            enemyCoords = enemyCoords
        )
    }

    /** Builds Single-Player radar markers & debug report directly from BattleEngine.state.entities. */
    fun buildSinglePlayerRadar(
        viewerPos: Vec3,
        viewerYawDeg: Float,
        entities: List<BattleEntity>,
        grenadePositions: List<Vec3> = emptyList(),
        maxRangeMeters: Float = DEFAULT_SINGLEPLAYER_RANGE_METERS
    ): RadarDebugReport {
        val markers = mutableListOf<RadarMarker>()
        val exclusions = mutableListOf<RadarExclusion>()
        val enemyCoords = mutableListOf<String>()
        var aliveEnemiesCount = 0

        for (e in entities) {
            val idStr = "E${e.id}"
            // Always derive real 3D coordinate; if localPos is non-finite fall back to spherical.
            val pos = if (isFiniteVec3(e.localPos) && e.localPos.lengthSq() > 0.0001f) {
                e.localPos
            } else {
                Vec3.fromSpherical(e.yawDeg, e.pitchDeg, e.distanceMeters.coerceAtLeast(0.5f))
            }
            enemyCoords.add("$idStr(${e.kind.name},hp=${e.hp},d=%.1f,${fmt(pos)})".format(java.util.Locale.US, e.distanceMeters))

            if (e.hp <= 0) {
                exclusions.add(RadarExclusion(idStr, "ENEMY", "hp<=0 (مرده)"))
                continue
            }
            aliveEnemiesCount++
            val pt = projectWorldToRadar(pos, viewerPos, viewerYawDeg, maxRangeMeters)
            if (pt == null) {
                exclusions.add(RadarExclusion(idStr, "ENEMY", "مختصات نامعتبر (NaN/Inf)"))
                continue
            }
            val kind = when (e.kind) {
                EntityKind.BOSS_OVERLORD -> RadarMarkerKind.BOSS
                EntityKind.HEAVY_DRONE -> RadarMarkerKind.HEAVY_ENEMY
                EntityKind.BOMB_UNIT -> RadarMarkerKind.BOMB
                else -> RadarMarkerKind.ENEMY
            }
            markers.add(
                RadarMarker(
                    id = idStr,
                    label = e.kind.name,
                    kind = kind,
                    worldPos = pos,
                    distanceMeters = pt.distanceMeters,
                    normX = pt.normX,
                    normY = pt.normY,
                    clampedToEdge = pt.clampedToEdge
                )
            )
        }

        grenadePositions.forEachIndexed { idx, gp ->
            val pt = projectWorldToRadar(gp, viewerPos, viewerYawDeg, maxRangeMeters)
            if (pt != null) {
                markers.add(
                    RadarMarker(
                        id = "G$idx",
                        label = "GRENADE",
                        kind = RadarMarkerKind.GRENADE,
                        worldPos = gp,
                        distanceMeters = pt.distanceMeters,
                        normX = pt.normX,
                        normY = pt.normY,
                        clampedToEdge = pt.clampedToEdge
                    )
                )
            }
        }

        return RadarDebugReport(
            receivedPlayersCount = 1,
            aliveEnemiesCount = aliveEnemiesCount,
            localPos = viewerPos,
            localYawDeg = MpSpatialMath.normalizeAngle(viewerYawDeg),
            maxRangeMeters = maxRangeMeters,
            markers = markers,
            exclusions = exclusions,
            otherPlayerCoords = emptyList(),
            enemyCoords = enemyCoords
        )
    }

    private fun fmt(v: Vec3): String =
        String.format(java.util.Locale.US, "%.1f,%.1f,%.1f", v.x, v.y, v.z)
}
