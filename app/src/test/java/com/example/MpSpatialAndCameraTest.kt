package com.example

import com.example.game.ar.Vec3
import com.example.game.lan.LanBattleSnapshot
import com.example.game.lan.LanCalibrationState
import com.example.game.lan.LanClient
import com.example.game.lan.LanCombatEvent
import com.example.game.lan.LanHostServer
import com.example.game.lan.LanMatchMode
import com.example.game.lan.LanPlayerInfo
import com.example.game.lan.MpSpatialMath
import com.example.game.lan.RemotePoseSmoother
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicReference
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class MpSpatialAndCameraTest {

    @Test
    fun coordinateAndDirectionTransformsMatchSphericalConvention() {
        val cal = LanCalibrationState(
            isCalibrated = true,
            originOffset = Vec3(0.5f, 0.0f, -1.0f),
            yawOffsetDeg = 35f
        )

        // Direction consistency: toSharedDir(fromSpherical(yaw, 0)) == fromSpherical(toSharedYaw(yaw), 0)
        for (yaw in listOf(-170f, -90f, -15f, 0f, 35f, 90f, 145f, 180f)) {
            val localDir = Vec3.fromSpherical(yaw, 0f, 1f)
            val sharedDirFromVec = cal.toSharedDir(localDir)
            val sharedDirFromYaw = Vec3.fromSpherical(cal.toSharedYaw(yaw), 0f, 1f)
            assertEquals("X mismatch at yaw=$yaw", sharedDirFromYaw.x, sharedDirFromVec.x, 0.002f)
            assertEquals("Y mismatch at yaw=$yaw", sharedDirFromYaw.y, sharedDirFromVec.y, 0.002f)
            assertEquals("Z mismatch at yaw=$yaw", sharedDirFromYaw.z, sharedDirFromVec.z, 0.002f)
            assertEquals(1f, sharedDirFromVec.length(), 0.002f)
        }

        // Exact round-trip between local and shared position.
        val sample = Vec3(-2.3f, 0.45f, 4.1f)
        val back = cal.toLocalPos(cal.toSharedPos(sample))
        assertEquals(sample.x, back.x, 0.001f)
        assertEquals(sample.y, back.y, 0.001f)
        assertEquals(sample.z, back.z, 0.001f)
    }

    @Test
    fun backCameraRotationMatrixExtractionIsContinuousAcross360AndZenith() {
        fun buildMatrixForWorldForward(fx: Float, fy: Float, fz: Float): FloatArray {
            // Back camera looks along device -Z, so matrix column 2 = (-fx, -fy, -fz).
            return floatArrayOf(
                1f, 0f, -fx,
                0f, 1f, -fy,
                0f, 0f, -fz
            )
        }

        // North -> 0 deg
        val north = MpSpatialMath.computeBackCameraYawPitchFromRotationMatrix(buildMatrixForWorldForward(0f, 1f, 0f))
        assertEquals(0f, north.first, 0.1f)
        assertEquals(0f, north.second, 0.1f)

        // East (turning right 90 deg) -> +90 deg
        val east = MpSpatialMath.computeBackCameraYawPitchFromRotationMatrix(buildMatrixForWorldForward(1f, 0f, 0f))
        assertEquals(90f, east.first, 0.1f)

        // West (turning left 90 deg) -> -90 deg
        val west = MpSpatialMath.computeBackCameraYawPitchFromRotationMatrix(buildMatrixForWorldForward(-1f, 0f, 0f))
        assertEquals(-90f, west.first, 0.1f)

        // South -> ±180 deg
        val south = MpSpatialMath.computeBackCameraYawPitchFromRotationMatrix(buildMatrixForWorldForward(0f, -1f, 0f))
        assertEquals(180f, abs(south.first), 0.1f)

        // Looking straight up (zenith) must hold fallback yaw instead of spinning wildly.
        val zenith = MpSpatialMath.computeBackCameraYawPitchFromRotationMatrix(
            r = buildMatrixForWorldForward(0f, 0f, 1f),
            fallbackYawDeg = 42f
        )
        assertEquals(42f, zenith.first, 0.1f)
        assertEquals(65f, zenith.second, 0.1f)

        // Full 360-degree pitch-neutral sweep must remain strictly finite & monotonic.
        for (deg in -175..175 step 10) {
            val rad = Math.toRadians(deg.toDouble())
            val fx = sin(rad).toFloat()
            val fy = cos(rad).toFloat()
            val (yaw, pitch) = MpSpatialMath.computeBackCameraYawPitchFromRotationMatrix(
                buildMatrixForWorldForward(fx, fy, 0f)
            )
            assertEquals(deg.toFloat(), yaw, 0.2f)
            assertEquals(0f, pitch, 0.2f)
        }
    }

    @Test
    fun full360RotationSweepAndFovProjectionAreAccurateAndWrapCleanly() {
        val viewerPos = Vec3(0f, 0f, 3.2f)
        val opponentPos = Vec3(0f, 0f, -3.2f) // Straight ahead (-Z), distance = 6.4m

        var inFovCount = 0
        for (yawDeg in -180..179) {
            val proj = MpSpatialMath.projectToScreen(
                targetSharedPos = opponentPos,
                viewerSharedPos = viewerPos,
                viewerYawDeg = yawDeg.toFloat(),
                viewerPitchDeg = 0f,
                widthPx = 1920f,
                heightPx = 1080f,
                halfFovXDeg = 36f,
                halfFovYDeg = 26f
            )
            assertFalse(proj.isDegenerate)
            assertEquals(6.4f, proj.distanceMeters, 0.01f)
            assertTrue(proj.screenX.isFinite() && proj.screenY.isFinite())
            if (proj.inFov) inFovCount++
        }
        // Exactly -36..+36 inclusive -> 73 integer degree samples.
        assertEquals(73, inFovCount)

        // Target directly behind (-180/+180 wrap boundary) must stay centered when viewer looks at +180 or -180.
        val behindViewer = Vec3(0f, 0f, -3.2f)
        val behindTarget = Vec3(0f, 0f, 3.2f)
        val pPos180 = MpSpatialMath.projectToScreen(behindTarget, behindViewer, 180f, 0f, 1920f, 1080f)
        val pNeg180 = MpSpatialMath.projectToScreen(behindTarget, behindViewer, -180f, 0f, 1920f, 1080f)
        assertTrue(pPos180.inFov && pNeg180.inFov)
        assertEquals(960f, pPos180.screenX, 1f)
        assertEquals(960f, pNeg180.screenX, 1f)

        // Collapsed overlapping positions MUST be flagged degenerate instead of random flicker angle.
        val overlap = MpSpatialMath.projectToScreen(Vec3.ZERO, Vec3.ZERO, 0f, 0f, 1920f, 1080f)
        assertTrue(overlap.isDegenerate)
        assertFalse(overlap.inFov)
        assertFalse(overlap.inRenderMargin)
    }

    @Test
    fun temporaryPoseLossPreservesLastValidPositionAndMarksStale() {
        val smoother = RemotePoseSmoother(
            posLerpAlpha = 0.5f,
            angleLerpAlpha = 0.5f,
            staleAfterMs = 2_000L,
            expireAfterMs = 8_000L
        )
        val initial = LanPlayerInfo(
            playerId = "p_2",
            callsign = "حریف",
            isConnected = true,
            pos = Vec3(0f, 0f, 3.2f),
            yawDeg = 175f,
            pitchDeg = 2f
        )

        val t0 = smoother.update(listOf(initial), nowMs = 1_000L)
        assertEquals(1, t0.size)
        assertFalse(t0[0].isStale)
        assertEquals(3.2f, t0[0].smoothedPos.z, 0.01f)

        // Brief disconnect 1s later: opponent stays visible at last valid position (no blink/vanish).
        val dropped = initial.copy(isConnected = false)
        val t1 = smoother.update(listOf(dropped), nowMs = 2_000L)
        assertEquals(1, t1.size)
        assertFalse(t1[0].isStale)
        assertEquals(3.2f, t1[0].smoothedPos.z, 0.01f)

        // After staleAfterMs (2s) without packets: still visible, marked stale.
        val t2 = smoother.update(listOf(dropped), nowMs = 3_500L)
        assertEquals(1, t2.size)
        assertTrue(t2[0].isStale)

        // Packet resumes with wrapped yaw across +180/-180: smoothly interpolates shortest path.
        val resumed = initial.copy(isConnected = true, yawDeg = -175f)
        val t3 = smoother.update(listOf(resumed), nowMs = 3_800L)
        assertEquals(1, t3.size)
        assertFalse(t3[0].isStale)
        assertEquals(180f, abs(t3[0].smoothedYawDeg), 0.5f)

        // After expireAfterMs: finally cleaned up.
        val t4 = smoother.update(listOf(dropped), nowMs = 12_500L)
        assertTrue(t4.isEmpty())
    }

    @Test
    fun repeatedPoseAndCalibrationCyclesHaveZeroCoordinateDrift() {
        val cal = LanCalibrationState(
            isCalibrated = true,
            originOffset = Vec3(1.25f, -0.3f, 2.75f),
            yawOffsetDeg = 127.5f
        )
        val raw = Vec3(-0.8f, 0.2f, 1.4f)
        val expected = cal.toSharedPos(raw)

        repeat(1000) {
            val shared = cal.toSharedPos(raw)
            assertEquals(expected.x, shared.x, 1e-5f)
            assertEquals(expected.y, shared.y, 1e-5f)
            assertEquals(expected.z, shared.z, 1e-5f)
        }
    }

    @Test
    fun orientationOnlyPoseUpdatesPreservePvpSpawnSeparationAndAllowFiring() {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        val testTcpPort = 48920
        val testUdpPort = 48922
        val latestHostSnap = AtomicReference<LanBattleSnapshot?>(null)
        val fireEventLatch = CountDownLatch(1)
        val joinedLatch = CountDownLatch(1)
        val battleLatch = CountDownLatch(1)

        val host = LanHostServer(
            scope = scope,
            onRoomUpdated = {},
            onBattleUpdated = { snap ->
                latestHostSnap.set(snap)
                battleLatch.countDown()
            },
            onCombatEvent = { ev ->
                if (ev.type == "FIRE_BEAM" && ev.actorId != "host_1") {
                    fireEventLatch.countDown()
                }
            },
            onError = {},
            tcpPort = testTcpPort,
            udpPort = testUdpPort
        )

        val client = LanClient(
            scope = scope,
            onConnectionChanged = {},
            onRoomUpdated = { room ->
                if (room.players.size >= 2) joinedLatch.countDown()
            },
            onMatchStarted = {},
            onBattleUpdated = {},
            onCombatEvent = {},
            onError = {},
            udpPort = testUdpPort
        )

        try {
            val room = host.start("127.0.0.1", "میزبان", "AR-47")
            assertTrue(room != null)
            host.hostConfigureRoom(LanMatchMode.PVP, com.example.game.lan.PvpWinCondition.MOST_KILLS, 120, com.example.model.DifficultyLevel.NORMAL)

            client.connect("127.0.0.1", testTcpPort, room!!.roomCode, "مهمان", "AR-47")
            assertTrue("Client should join host", joinedLatch.await(3, TimeUnit.SECONDS))
            client.sendReady(true)
            Thread.sleep(200)
            assertTrue("Host should start PvP match", host.hostStartMatch())
            assertTrue("First battle snapshot should arrive", battleLatch.await(3, TimeUnit.SECONDS))

            // Both devices send orientation-only POSE updates with Vec3.ZERO and hasPos = false!
            host.hostUpdatePose(Vec3.ZERO, 0f, 0f, "AR-47", hasPos = false)
            client.sendPose(Vec3.ZERO, 180f, 0f, "AR-47", hasPos = false)
            Thread.sleep(350)

            val snap = latestHostSnap.get()
            assertTrue(snap != null && snap.players.size == 2)
            val pHost = snap!!.players.first { it.isHost }
            val pClient = snap.players.first { !it.isHost }

            // Critical invariant: players MUST stay separated by ~6.4m (2 * 3.2m), NOT collapse to 0.0m!
            val dist = pHost.pos.distanceTo(pClient.pos)
            assertEquals("PvP spawn separation must be preserved", 6.4f, dist, 0.05f)
            assertEquals(180f, pClient.yawDeg, 0.5f)

            // Critical invariant: orientation-only client FIRE (hasOrigin = false) MUST succeed from authoritative pos!
            client.sendFire(Vec3.ZERO, Vec3(0f, 0f, 1f), "AR-47", hasOrigin = false)
            assertTrue("Client orientation-only shot must be accepted by host", fireEventLatch.await(3, TimeUnit.SECONDS))
        } finally {
            client.disconnect(sendLeave = false)
            host.stopAndWait(400L)
            scope.cancel()
        }
    }
}
