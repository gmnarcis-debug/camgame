package com.example

import com.example.game.BattleEntity
import com.example.game.EntityKind
import com.example.game.ar.Vec3
import com.example.game.lan.LanBattleSnapshot
import com.example.game.lan.LanClient
import com.example.game.lan.LanEnemySnapshot
import com.example.game.lan.LanHostServer
import com.example.game.lan.LanMatchMode
import com.example.game.lan.LanPlayerInfo
import com.example.game.lan.PvpWinCondition
import com.example.game.lan.RemotePoseSmoother
import com.example.game.radar.RadarMarkerKind
import com.example.game.radar.RadarMath
import com.example.model.DifficultyLevel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicReference
import kotlin.math.hypot

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class RadarSystemTest {

    @Test
    fun singlePlayerRadarShowsAliveEnemiesBossAndGrenadeAndExcludesDead() {
        val entities = listOf(
            BattleEntity(
                id = 1L, kind = EntityKind.SCOUT_DRONE, yawDeg = 0f, pitchDeg = 0f,
                hp = 50, maxHp = 50, distanceMeters = 2.5f, localPos = Vec3(0f, 0f, -2.5f)
            ),
            BattleEntity(
                id = 2L, kind = EntityKind.HEAVY_DRONE, yawDeg = 90f, pitchDeg = 0f,
                hp = 90, maxHp = 90, distanceMeters = 3.5f, localPos = Vec3(3.5f, 0f, 0f)
            ),
            BattleEntity(
                id = 3L, kind = EntityKind.BOSS_OVERLORD, yawDeg = 180f, pitchDeg = 0f,
                hp = 200, maxHp = 300, distanceMeters = 4.0f, localPos = Vec3(0f, 0f, 4.0f)
            ),
            BattleEntity(
                id = 4L, kind = EntityKind.SCOUT_DRONE, yawDeg = -90f, pitchDeg = 0f,
                hp = 0, maxHp = 50, distanceMeters = 2.0f, localPos = Vec3(-2.0f, 0f, 0f)
            )
        )
        val grenadePos = Vec3(-1.5f, 0f, -1.5f)
        val report = RadarMath.buildSinglePlayerRadar(
            viewerPos = Vec3.ZERO,
            viewerYawDeg = 0f,
            entities = entities,
            grenadePositions = listOf(grenadePos),
            maxRangeMeters = 5.0f
        )

        assertEquals(3, report.aliveEnemiesCount)
        assertEquals(4, report.drawnMarkersCount) // 3 alive enemies + 1 grenade
        assertEquals(1, report.exclusions.size)
        assertEquals("E4", report.exclusions[0].id)
        assertTrue(report.exclusions[0].reason.contains("hp<=0"))

        val scout = report.markers.first { it.id == "E1" }
        assertEquals(RadarMarkerKind.ENEMY, scout.kind)
        assertEquals(0f, scout.normX, 0.01f)
        assertEquals(-0.5f, scout.normY, 0.01f) // Ahead = UP (-y)

        val heavy = report.markers.first { it.id == "E2" }
        assertEquals(RadarMarkerKind.HEAVY_ENEMY, heavy.kind)
        assertEquals(0.7f, heavy.normX, 0.01f) // Right = +x

        val boss = report.markers.first { it.id == "E3" }
        assertEquals(RadarMarkerKind.BOSS, boss.kind)
        assertEquals(0.8f, boss.normY, 0.01f) // Behind = DOWN (+y)
    }

    @Test
    fun diagonalOutOfRangeTargetClampsRadiallyOntoCircleRimNotSquareCorner() {
        // Diagonal target at (10, 0, -10) -> distance = 14.14m > 8.5m range.
        val pt = RadarMath.projectWorldToRadar(
            targetPos = Vec3(10f, 0f, -10f),
            viewerPos = Vec3.ZERO,
            viewerYawDeg = 0f,
            maxRangeMeters = 8.5f
        )
        assertNotNull(pt)
        assertTrue(pt!!.clampedToEdge)
        val normLen = hypot(pt.normX.toDouble(), pt.normY.toDouble())
        // Must sit strictly ON the unit circle perimeter (1.0), NOT square corner (~1.414) which CircleShape clips!
        assertEquals(1.0, normLen, 0.001)
        assertEquals(0.7071f, pt.normX, 0.002f)
        assertEquals(-0.7071f, pt.normY, 0.002f)

        // NaN coordinate must return null cleanly.
        assertNull(RadarMath.projectWorldToRadar(Vec3(Float.NaN, 0f, 0f), Vec3.ZERO, 0f, 8.5f))
    }

    @Test
    fun rotationAndMovementUpdateRadarMarkerCoordinatesAccurately() {
        val target = Vec3(4.0f, 0f, 0f) // Directly East (+X)

        // Viewer at origin facing North (0 deg): target is on RIGHT (+x).
        val r0 = RadarMath.projectWorldToRadar(target, Vec3.ZERO, 0f, 8.0f)!!
        assertEquals(0.5f, r0.normX, 0.01f)
        assertEquals(0f, r0.normY, 0.01f)

        // Viewer turns RIGHT 90 deg to face East (+X): target is now AHEAD (UP, -y).
        val r90 = RadarMath.projectWorldToRadar(target, Vec3.ZERO, 90f, 8.0f)!!
        assertEquals(0f, r90.normX, 0.01f)
        assertEquals(-0.5f, r90.normY, 0.01f)

        // Viewer turns to 180 deg (South): target is now on LEFT (-x).
        val r180 = RadarMath.projectWorldToRadar(target, Vec3.ZERO, 180f, 8.0f)!!
        assertEquals(-0.5f, r180.normX, 0.01f)
        assertEquals(0f, r180.normY, 0.01f)

        // Viewer turns to -90 deg (West): target is now BEHIND (DOWN, +y).
        val rNeg90 = RadarMath.projectWorldToRadar(target, Vec3.ZERO, -90f, 8.0f)!!
        assertEquals(0f, rNeg90.normX, 0.01f)
        assertEquals(0.5f, rNeg90.normY, 0.01f)

        // Viewer moves closer to (2, 0, 0) still facing East (+90): distance shrinks from 4m to 2m.
        val rMoved = RadarMath.projectWorldToRadar(target, Vec3(2.0f, 0f, 0f), 90f, 8.0f)!!
        assertEquals(2.0f, rMoved.distanceMeters, 0.01f)
        assertEquals(-0.25f, rMoved.normY, 0.01f)
    }

    @Test
    fun coopRadarShowsTeammateEnemiesBossAndHandlesDisconnectOrElimination() {
        val me = LanPlayerInfo("host_1", "میزبان", isHost = true, isConnected = true, pos = Vec3(-0.8f, 0f, 0f))
        val mate = LanPlayerInfo("p_2", "هم‌تیمی", isConnected = true, pos = Vec3(0.0f, 0f, 0f))
        val dropped = LanPlayerInfo("p_3", "قطع‌شده", isConnected = false, pos = Vec3(1.6f, 0f, -2.0f))
        val eliminated = LanPlayerInfo("p_4", "حذف‌شده", isConnected = true, isEliminated = true, pos = Vec3(2f, 0f, 2f))

        val enemies = listOf(
            LanEnemySnapshot(10L, EntityKind.SCOUT_DRONE, Vec3(0f, 0f, -3.5f), 0f, 0f, 50, 50, 0, 0),
            LanEnemySnapshot(11L, EntityKind.BOSS_OVERLORD, Vec3(1f, 0f, -4.5f), 0f, 0f, 300, 300, 100, 100),
            LanEnemySnapshot(12L, EntityKind.SCOUT_DRONE, Vec3(2f, 0f, -2f), 0f, 0f, 0, 50, 0, 0)
        )

        val smoother = RemotePoseSmoother()
        val smoothed = smoother.update(listOf(mate, dropped, eliminated), nowMs = 5_000L)

        val report = RadarMath.buildMultiplayerRadar(
            localId = "host_1",
            localPos = me.pos,
            localYawDeg = 0f,
            allPlayers = listOf(me, mate, dropped, eliminated),
            smoothedRemotePlayers = smoothed,
            enemies = enemies,
            isPvp = false,
            maxRangeMeters = RadarMath.DEFAULT_MULTIPLAYER_RANGE_METERS
        )

        assertEquals(4, report.receivedPlayersCount)
        assertEquals(2, report.aliveEnemiesCount) // E12 dead
        assertEquals(4, report.drawnMarkersCount) // mate + dropped(marked disconnected) + E10 + E11(boss)
        assertTrue(report.exclusions.any { it.id == "E12" })
        assertTrue(report.exclusions.any { it.id == "p_4" })

        assertEquals(RadarMarkerKind.TEAMMATE, report.markers.first { it.id == "p_2" }.kind)
        assertTrue(report.markers.first { it.id == "p_3" }.isDisconnected)
        assertEquals(RadarMarkerKind.BOSS, report.markers.first { it.id == "E11" }.kind)
    }

    @Test
    fun pvpRealSocketMatchShowsOpponentInside8_5mRadarWithoutClipping() {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        val tcpPort = 49120
        val udpPort = 49122
        val latestSnap = AtomicReference<LanBattleSnapshot?>(null)
        val joined = CountDownLatch(1)
        val started = CountDownLatch(1)

        val host = LanHostServer(
            scope = scope,
            onRoomUpdated = {},
            onBattleUpdated = { snap ->
                latestSnap.set(snap)
                started.countDown()
            },
            onCombatEvent = {},
            onError = {},
            tcpPort = tcpPort,
            udpPort = udpPort
        )
        val client = LanClient(
            scope = scope,
            onConnectionChanged = {},
            onRoomUpdated = { if (it.players.size >= 2) joined.countDown() },
            onMatchStarted = {},
            onBattleUpdated = {},
            onCombatEvent = {},
            onError = {},
            udpPort = udpPort
        )

        try {
            val room = host.start("127.0.0.1", "میزبان", "AR-47")!!
            host.hostConfigureRoom(LanMatchMode.PVP, PvpWinCondition.MOST_KILLS, 120, DifficultyLevel.NORMAL)
            client.connect("127.0.0.1", tcpPort, room.roomCode, "حریف", "AR-47")
            assertTrue(joined.await(3, TimeUnit.SECONDS))
            client.sendReady(true)
            Thread.sleep(200)
            assertTrue(host.hostStartMatch())
            assertTrue(started.await(3, TimeUnit.SECONDS))

            val snap = latestSnap.get()!!
            val me = snap.players.first { it.isHost }
            val other = snap.players.first { !it.isHost }
            val smoother = RemotePoseSmoother()
            val smoothed = smoother.update(listOf(other), nowMs = 1_000L)

            val radar = RadarMath.buildMultiplayerRadar(
                localId = me.playerId,
                localPos = me.pos,
                localYawDeg = 0f,
                allPlayers = snap.players,
                smoothedRemotePlayers = smoothed,
                enemies = snap.enemies,
                isPvp = true,
                maxRangeMeters = RadarMath.DEFAULT_MULTIPLAYER_RANGE_METERS
            )

            assertEquals(2, radar.receivedPlayersCount)
            assertEquals(1, radar.drawnMarkersCount)
            val rivalMarker = radar.markers.first()
            assertEquals(RadarMarkerKind.RIVAL, rivalMarker.kind)
            assertEquals(6.4f, rivalMarker.distanceMeters, 0.05f)
            // Must fit cleanly INSIDE the 8.5m radar circle (NOT clipped or edge-clamped!).
            assertFalse(rivalMarker.clampedToEdge)
            val normLen = hypot(rivalMarker.normX.toDouble(), rivalMarker.normY.toDouble())
            assertTrue("Rival marker must be inside unit circle: $normLen", normLen < 0.85)
        } finally {
            client.disconnect(sendLeave = false)
            host.stopAndWait(400L)
            scope.cancel()
        }
    }
}
