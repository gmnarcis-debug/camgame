package com.example

import com.example.game.ar.Vec3
import com.example.game.lan.ChannelSequenceFilter
import com.example.game.lan.LanCalibrationState
import com.example.game.lan.LanClient
import com.example.game.lan.LanCombatEvent
import com.example.game.lan.LanConnectionState
import com.example.game.lan.LanConstants
import com.example.game.lan.LanHostServer
import com.example.game.lan.LanProtocol
import com.example.game.lan.LanRoomSnapshot
import com.example.game.lan.SerialTcpWriter
import com.example.model.WeaponId
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.BufferedWriter
import java.io.StringWriter
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress
import java.util.Collections
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.abs

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class LanStabilityTest {

    @Test
    fun channelSequenceFilterIsolatesTcpAndUdp() {
        val filter = ChannelSequenceFilter(windowSize = 10L)

        // High-rate UDP POSE advances UDP seq far ahead.
        assertTrue(filter.acceptUdp(1L))
        assertTrue(filter.acceptUdp(500L))
        assertFalse(filter.acceptUdp(500L)) // UDP duplicate
        assertFalse(filter.acceptUdp(400L)) // UDP stale

        // Reliable TCP FIRE / REVIVE_REQ with low seq MUST still be accepted!
        assertTrue(filter.acceptTcp(1L))
        assertTrue(filter.acceptTcp(2L))
        assertFalse(filter.acceptTcp(1L)) // TCP duplicate
        assertTrue(filter.acceptTcp(20L))
        assertFalse(filter.acceptTcp(5L)) // TCP stale

        filter.reset()
        assertTrue(filter.acceptTcp(1L))
        assertTrue(filter.acceptUdp(1L))
    }

    @Test
    fun serialTcpWriterPreservesFifoOrderAndFlushesFinalMessage() {
        val outBuffer = StringWriter()
        val buffered = BufferedWriter(outBuffer)
        val socketClosed = AtomicBoolean(false)
        val closedLatch = CountDownLatch(1)

        val writer = SerialTcpWriter(
            writer = buffered,
            onCloseSocket = {
                socketClosed.set(true)
                closedLatch.countDown()
            },
            capacity = 512,
            threadName = "test-tcp-writer"
        )

        // Enqueue 100 messages strictly sequentially from the caller side; single worker must preserve FIFO.
        for (i in 1..100) {
            assertTrue(writer.enqueueReliable("MSG_$i"))
        }
        writer.closeWithFinalMessage("HOST_CLOSING", waitTimeoutMs = 2000L)

        assertTrue("Socket close callback should fire after flush", closedLatch.await(2, TimeUnit.SECONDS))
        assertTrue(socketClosed.get())

        val lines = outBuffer.toString().trim().split("\n")
        assertEquals(101, lines.size)
        for (i in 1..100) {
            assertEquals("MSG_$i", lines[i - 1])
        }
        assertEquals("HOST_CLOSING", lines.last())
    }

    @Test
    fun calibrationSingleTransformPreventsSpiralDrift() {
        val cal = LanCalibrationState(
            isCalibrated = true,
            originOffset = Vec3(1.5f, 0.2f, -2.0f),
            yawOffsetDeg = 45f
        )
        val rawLocal = Vec3(0.4f, 0.1f, 0.9f)

        // Calling toSharedPos repeatedly on the RAW local pose must stay strictly constant (no spiral).
        val firstShared = cal.toSharedPos(rawLocal)
        val secondShared = cal.toSharedPos(rawLocal)
        assertEquals(firstShared.x, secondShared.x, 0.0001f)
        assertEquals(firstShared.y, secondShared.y, 0.0001f)
        assertEquals(firstShared.z, secondShared.z, 0.0001f)

        // Confirm inverse returns rawLocal cleanly.
        val roundTrip = cal.toLocalPos(firstShared)
        assertTrue(abs(roundTrip.x - rawLocal.x) < 0.001f)
        assertTrue(abs(roundTrip.y - rawLocal.y) < 0.001f)
        assertTrue(abs(roundTrip.z - rawLocal.z) < 0.001f)

        // Direction transform preserves unit length.
        val dir = cal.toSharedDir(Vec3(0f, 0f, -1f))
        assertTrue(abs(dir.length() - 1f) < 0.001f)
        assertEquals(90f - 45f, cal.toSharedYaw(90f), 0.001f)

        // Demonstrate why double-transforming shared pos causes drift (the bug we fixed!).
        val drifted = cal.toSharedPos(firstShared)
        val delta = (drifted - firstShared).length()
        assertTrue("Re-transforming shared pos drifts by $delta m", delta > 1.0f)
    }

    @Test
    fun mtuAndFiniteVectorValidationWork() {
        assertTrue(LanProtocol.isWithinUdpMtu(120))
        assertTrue(LanProtocol.isWithinUdpMtu(LanConstants.MAX_UDP_SAFE_BYTES))
        assertFalse(LanProtocol.isWithinUdpMtu(0))
        assertFalse(LanProtocol.isWithinUdpMtu(LanConstants.MAX_UDP_SAFE_BYTES + 1))

        assertTrue(LanProtocol.isFiniteVec3(Vec3(1f, -2f, 3.5f)))
        assertFalse(LanProtocol.isFiniteVec3(Vec3(Float.NaN, 0f, 0f)))
        assertFalse(LanProtocol.isFiniteVec3(Vec3(0f, Float.POSITIVE_INFINITY, 0f)))
    }

    @Test
    fun hostClosingReachesClientWithoutReconnectLoop() {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        val tcpPort = 48920
        val udpPort = 48922
        try {
            val connStates = Collections.synchronizedList(mutableListOf<LanConnectionState>())
            val connectedLatch = CountDownLatch(1)
            val hostLeftLatch = CountDownLatch(1)

            val host = LanHostServer(
                scope = scope,
                onRoomUpdated = {},
                onBattleUpdated = {},
                onCombatEvent = {},
                onError = {},
                tcpPort = tcpPort,
                udpPort = udpPort
            )
            val room = host.start("127.0.0.1", "میزبان", WeaponId.AR47_WAVE.code)
            assertNotNull("Host should start on test ports", room)

            val client = LanClient(
                scope = scope,
                onConnectionChanged = { st ->
                    connStates.add(st)
                    if (st == LanConnectionState.CONNECTED) connectedLatch.countDown()
                    if (st == LanConnectionState.HOST_LEFT) hostLeftLatch.countDown()
                },
                onRoomUpdated = {},
                onMatchStarted = {},
                onBattleUpdated = {},
                onCombatEvent = {},
                onError = {},
                udpPort = udpPort
            )
            client.connect("127.0.0.1", tcpPort, room!!.roomCode, "مهمان", WeaponId.PX1_PISTOL.code)
            assertTrue("Client should connect to host", connectedLatch.await(4, TimeUnit.SECONDS))

            // Give TCP reader loop a moment to settle before closing host.
            Thread.sleep(150L)
            host.stopAndWait(1500L)

            assertTrue(
                "Client must receive HOST_LEFT instead of dropping silently; saw $connStates",
                hostLeftLatch.await(3, TimeUnit.SECONDS)
            )
            assertFalse(
                "Client must NOT enter RECONNECTING after HOST_CLOSING; saw $connStates",
                connStates.contains(LanConnectionState.RECONNECTING)
            )
            client.disconnect(sendLeave = false)
        } finally {
            scope.cancel()
        }
    }

    @Test
    fun hostEnforcesLockedWeaponAndRejectsDistantFireOriginAndUdpResurrection() {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        val tcpPort = 48930
        val udpPort = 48932
        try {
            val events = Collections.synchronizedList(mutableListOf<LanCombatEvent>())
            val latestRoom = arrayOf<LanRoomSnapshot?>(null)
            val joinedLatch = CountDownLatch(1)
            val connectedLatch = CountDownLatch(1)
            val matchStartedLatch = CountDownLatch(1)
            val fireEventLatch = CountDownLatch(1)
            val disconnectedSeenLatch = CountDownLatch(1)

            val host = LanHostServer(
                scope = scope,
                onRoomUpdated = { r ->
                    latestRoom[0] = r
                    if (r.players.size >= 2 && r.players.any { !it.isHost && it.isConnected }) {
                        joinedLatch.countDown()
                    }
                    if (r.inMatch && r.players.any { !it.isHost && !it.isConnected }) {
                        disconnectedSeenLatch.countDown()
                    }
                },
                onBattleUpdated = {},
                onCombatEvent = { ev ->
                    events.add(ev)
                    if (ev.type == "FIRE_BEAM" && ev.actorId != "host_1") {
                        fireEventLatch.countDown()
                    }
                },
                onError = {},
                tcpPort = tcpPort,
                udpPort = udpPort
            )
            val room = host.start("127.0.0.1", "میزبان", WeaponId.AR47_WAVE.code)
            assertNotNull(room)

            val client = LanClient(
                scope = scope,
                onConnectionChanged = { if (it == LanConnectionState.CONNECTED) connectedLatch.countDown() },
                onRoomUpdated = {},
                onMatchStarted = { matchStartedLatch.countDown() },
                onBattleUpdated = {},
                onCombatEvent = {},
                onError = {},
                udpPort = udpPort
            )
            // Client joins with P-X1 (baseDamage = 26).
            client.connect("127.0.0.1", tcpPort, room!!.roomCode, "تستر", WeaponId.PX1_PISTOL.code)
            assertTrue(connectedLatch.await(4, TimeUnit.SECONDS))
            assertTrue(joinedLatch.await(4, TimeUnit.SECONDS))

            // Mark client ready and start match.
            client.sendReady(true)
            Thread.sleep(200L)
            assertTrue("Host should start match once both players ready", host.hostStartMatch())
            assertTrue(matchStartedLatch.await(4, TimeUnit.SECONDS))
            Thread.sleep(150L)

            // 1) Spoofed distant origin must be rejected (no FIRE_BEAM emitted).
            client.sendFire(Vec3(12f, 0f, 12f), Vec3(0f, 0f, -1f), "RL-X")
            Thread.sleep(250L)
            assertTrue("Distant origin fire must be rejected", events.none { it.type == "FIRE_BEAM" && it.actorId != "host_1" })

            // 2) Valid origin but spoofed weapon code ("SG-12" dmg 62) must use locked P-X1 damage (26).
            val clientPlayer = latestRoom[0]?.players?.firstOrNull { !it.isHost }
            assertNotNull(clientPlayer)
            client.sendFire(clientPlayer!!.pos, Vec3(0f, 0f, -1f), "SG-12")
            assertTrue("Valid shot should emit FIRE_BEAM", fireEventLatch.await(3, TimeUnit.SECONDS))
            val fireEv = events.first { it.type == "FIRE_BEAM" && it.actorId != "host_1" }
            assertEquals(WeaponId.PX1_PISTOL.baseDamage, fireEv.value)

            // 3) After TCP drops during match, stray UDP POSE must NOT flip isConnected back to true.
            val clientId = client.localPlayerId
            client.disconnect(sendLeave = false)
            assertTrue("Host should observe TCP disconnect", disconnectedSeenLatch.await(4, TimeUnit.SECONDS))

            DatagramSocket().use { stray ->
                val fakePose = LanProtocol.encodePose(
                    roomId = room.roomId,
                    matchId = latestRoom[0]?.matchId.orEmpty(),
                    playerId = clientId,
                    token = "invalid_or_any",
                    seq = 999L,
                    pos = Vec3(0f, 0f, 0f),
                    yawDeg = 10f,
                    pitchDeg = 0f,
                    weaponCode = WeaponId.PX1_PISTOL.code
                ).toString().toByteArray(Charsets.UTF_8)
                stray.send(DatagramPacket(fakePose, fakePose.size, InetAddress.getByName("127.0.0.1"), udpPort))
            }
            Thread.sleep(200L)
            val afterUdp = latestRoom[0]?.players?.firstOrNull { it.playerId == clientId }
            assertFalse("Disconnected player must stay isConnected=false after stray UDP", afterUdp?.isConnected == true)

            host.stopAndWait(1000L)
        } finally {
            scope.cancel()
        }
    }

    @Test
    fun realTokenUdpPoseCannotResurrectDisconnectedSlot() {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        val tcpPort = 48940
        val udpPort = 48942
        try {
            val latestRoom = arrayOf<LanRoomSnapshot?>(null)
            val matchStarted = CountDownLatch(1)
            val disconnectedSeen = CountDownLatch(1)

            val host = LanHostServer(
                scope = scope,
                onRoomUpdated = { r ->
                    latestRoom[0] = r
                    if (r.inMatch && r.players.any { !it.isHost && !it.isConnected }) {
                        disconnectedSeen.countDown()
                    }
                },
                onBattleUpdated = {},
                onCombatEvent = {},
                onError = {},
                tcpPort = tcpPort,
                udpPort = udpPort
            )
            val room = host.start("127.0.0.1", "میزبان", WeaponId.AR47_WAVE.code)
            assertNotNull(room)

            val sock = java.net.Socket("127.0.0.1", tcpPort)
            val reader = java.io.BufferedReader(java.io.InputStreamReader(sock.getInputStream(), Charsets.UTF_8))
            val writer = BufferedWriter(java.io.OutputStreamWriter(sock.getOutputStream(), Charsets.UTF_8))

            writer.write(LanProtocol.encodeJoinReq(room!!.roomCode, "مهمان", WeaponId.PX1_PISTOL.code).toString())
            writer.write("\n")
            writer.flush()

            val joinReplyLine = reader.readLine()
            val joinReply = LanProtocol.parseSafe(joinReplyLine ?: "")
            assertNotNull(joinReply)
            assertEquals(LanProtocol.Type.JOIN_OK, joinReply!!.optString("t"))
            val pid = joinReply.optString("pid")
            val realToken = joinReply.optString("tok")
            assertTrue(realToken.isNotBlank())

            // Mark ready and start match.
            writer.write(LanProtocol.encodeReady(room.roomId, realToken, true, 1L).toString())
            writer.write("\n")
            writer.flush()
            Thread.sleep(200L)
            assertTrue(host.hostStartMatch())
            matchStarted.countDown()
            assertTrue(matchStarted.await(1, TimeUnit.SECONDS))
            Thread.sleep(100L)

            // Drop TCP connection without sending LEAVE.
            sock.close()
            assertTrue("Host must mark slot disconnected", disconnectedSeen.await(4, TimeUnit.SECONDS))

            // Send UDP POSE with the REAL sessionToken — must NOT resurrect isConnected!
            DatagramSocket().use { udp ->
                val poseBytes = LanProtocol.encodePose(
                    roomId = room.roomId,
                    matchId = latestRoom[0]?.matchId.orEmpty(),
                    playerId = pid,
                    token = realToken,
                    seq = 777L,
                    pos = Vec3(0.5f, 0f, -0.5f),
                    yawDeg = 12f,
                    pitchDeg = 0f,
                    weaponCode = WeaponId.PX1_PISTOL.code
                ).toString().toByteArray(Charsets.UTF_8)
                udp.send(DatagramPacket(poseBytes, poseBytes.size, InetAddress.getByName("127.0.0.1"), udpPort))
            }
            Thread.sleep(200L)

            val slotAfter = latestRoom[0]?.players?.firstOrNull { it.playerId == pid }
            assertNotNull(slotAfter)
            assertFalse("Slot must remain isConnected=false after real-token UDP", slotAfter!!.isConnected)

            // Also verify reconnect succeeds only when TCP re-attaches.
            val reconnect = java.net.Socket("127.0.0.1", tcpPort)
            val reReader = java.io.BufferedReader(java.io.InputStreamReader(reconnect.getInputStream(), Charsets.UTF_8))
            val reWriter = BufferedWriter(java.io.OutputStreamWriter(reconnect.getOutputStream(), Charsets.UTF_8))
            reWriter.write(LanProtocol.encodeJoinReq(room.roomCode, "مهمان", WeaponId.PX1_PISTOL.code, realToken).toString())
            reWriter.write("\n")
            reWriter.flush()
            val reReply = LanProtocol.parseSafe(reReader.readLine() ?: "")
            assertEquals(LanProtocol.Type.JOIN_OK, reReply?.optString("t"))
            reconnect.close()

            host.stopAndWait(1000L)
        } finally {
            scope.cancel()
        }
    }
}
