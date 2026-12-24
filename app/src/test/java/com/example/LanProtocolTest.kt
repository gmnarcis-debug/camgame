package com.example

import com.example.game.EntityKind
import com.example.game.ar.Vec3
import com.example.game.lan.LanBattleSnapshot
import com.example.game.lan.LanCalibrationState
import com.example.game.lan.LanCombatEvent
import com.example.game.lan.LanConstants
import com.example.game.lan.LanEnemySnapshot
import com.example.game.lan.LanMatchMode
import com.example.game.lan.LanPlayerInfo
import com.example.game.lan.LanProtocol
import com.example.game.lan.LanRoomSnapshot
import com.example.game.lan.PvpWinCondition
import com.example.game.lan.SequenceFilter
import com.example.game.lan.SimpleQrEncoder
import com.example.model.DifficultyLevel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.math.abs

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class LanProtocolTest {

    @Test
    fun roomCodeGenerationAndValidation() {
        repeat(25) {
            val code = LanProtocol.generateRoomCode()
            assertEquals(4, code.length)
            assertTrue("Generated code should be valid: $code", LanProtocol.isValidRoomCode(code))
        }
        assertEquals("AB34", LanProtocol.normalizeRoomCode("ab-34!"))
        assertFalse(LanProtocol.isValidRoomCode("IO01")) // ambiguous chars excluded
        assertFalse(LanProtocol.isValidRoomCode("AB"))
    }

    @Test
    fun ipv4AndPrivateLanValidation() {
        assertTrue(LanProtocol.isPrivateLanIpv4("192.168.43.1"))
        assertTrue(LanProtocol.isPrivateLanIpv4("10.0.0.12"))
        assertTrue(LanProtocol.isPrivateLanIpv4("172.16.5.9"))
        assertFalse(LanProtocol.isPrivateLanIpv4("8.8.8.8"))
        assertFalse(LanProtocol.isValidIpv4("999.168.1.1"))
        assertFalse(LanProtocol.isValidIpv4("not-an-ip"))
    }

    @Test
    fun callsignSanitizationAndQrParsing() {
        assertEquals("فرمانده", LanProtocol.sanitizeCallsign("  فرمانده\n\t "))
        assertEquals("بازیکن", LanProtocol.sanitizeCallsign("   "))

        val parsed = LanProtocol.parseQrPayload("RL1|AB34|192.168.43.1|47820|m_abc")
        assertNotNull(parsed)
        assertEquals("AB34", parsed!!.first)
        assertEquals("192.168.43.1", parsed.second)
        assertEquals(47820, parsed.third)
        assertNull(LanProtocol.parseQrPayload("INVALID|123"))
    }

    @Test
    fun battleSnapshotRoundTripPreservesPersianAndModes() {
        val player = LanPlayerInfo(
            playerId = "p_2",
            callsign = "سرباز سایبر",
            isHost = false,
            isReady = true,
            hp = 85,
            shield = 30,
            score = 420,
            kills = 3,
            deaths = 1
        )
        val enemy = LanEnemySnapshot(
            id = 77L,
            kind = EntityKind.BOSS_OVERLORD,
            pos = Vec3(1.5f, 0.8f, -4.2f),
            yawDeg = 12f,
            pitchDeg = 5f,
            hp = 240,
            maxHp = 360,
            shield = 60,
            maxShield = 110,
            bossPhase = 2
        )
        val snap = LanBattleSnapshot(
            matchId = "m_test",
            seq = 14L,
            matchMode = LanMatchMode.PVP,
            winCondition = PvpWinCondition.LAST_STANDING,
            timerSec = 125,
            wave = 3,
            teamScore = 950,
            bossActive = true,
            bossPhase = 2,
            players = listOf(player),
            enemies = listOf(enemy)
        )

        val encoded = LanProtocol.encodeBattleSnapshot("r_1", snap).toString()
        val parsed = LanProtocol.parseSafe(encoded)
        assertNotNull(parsed)
        val decoded = LanProtocol.decodeBattleSnapshot(parsed!!)

        assertEquals("m_test", decoded.matchId)
        assertEquals(14L, decoded.seq)
        assertEquals(LanMatchMode.PVP, decoded.matchMode)
        assertEquals(PvpWinCondition.LAST_STANDING, decoded.winCondition)
        assertEquals(1, decoded.players.size)
        assertEquals("سرباز سایبر", decoded.players.first().callsign)
        assertEquals(3, decoded.players.first().kills)
        assertEquals(EntityKind.BOSS_OVERLORD, decoded.enemies.first().kind)
        assertEquals(2, decoded.enemies.first().bossPhase)
    }

    @Test
    fun roomSnapshotAndCombatEventRoundTrip() {
        val room = LanRoomSnapshot(
            roomId = "r_9",
            roomCode = "K7M2",
            hostIp = "192.168.43.1",
            hostPort = LanConstants.LAN_TCP_PORT,
            hostId = "host_1",
            matchMode = LanMatchMode.COOP,
            difficulty = DifficultyLevel.HARD
        )
        val decodedRoom = LanProtocol.decodeRoomSnapshot(LanProtocol.encodeRoomSnapshot(room))
        assertEquals("K7M2", decodedRoom.roomCode)
        assertEquals(DifficultyLevel.HARD, decodedRoom.difficulty)

        val ev = LanCombatEvent(
            id = 5L,
            type = "KILL",
            actorId = "host_1",
            targetId = "p_2",
            value = 150,
            labelFa = "هدشات عالی"
        )
        val decodedEv = LanProtocol.decodeCombatEvent(LanProtocol.encodeCombatEvent("r_9", "m_1", ev))
        assertEquals("KILL", decodedEv.type)
        assertEquals("هدشات عالی", decodedEv.labelFa)
        assertEquals(150, decodedEv.value)
    }

    @Test
    fun sequenceFilterRejectsDuplicatesAndStalePackets() {
        val filter = SequenceFilter(windowSize = 10L)
        assertTrue(filter.accept(1L))
        assertFalse(filter.accept(1L)) // duplicate
        assertTrue(filter.accept(20L))
        assertFalse(filter.accept(5L)) // too old
        assertTrue(filter.accept(19L)) // within window
        assertFalse(filter.accept(0L)) // invalid
    }

    @Test
    fun calibrationTransformRoundTripIsAccurate() {
        val cal = LanCalibrationState(
            isCalibrated = true,
            originOffset = Vec3(1.25f, -0.3f, 2.5f),
            yawOffsetDeg = 37f
        )
        val local = Vec3(3.1f, 0.45f, -1.8f)
        val shared = cal.toSharedPos(local)
        val back = cal.toLocalPos(shared)
        assertTrue(abs(local.x - back.x) < 0.001f)
        assertTrue(abs(local.y - back.y) < 0.001f)
        assertTrue(abs(local.z - back.z) < 0.001f)
    }

    @Test
    fun simpleQrEncoderProducesValidSquareMatrix() {
        val payload = "RL1|AB34|192.168.43.1|47820|m12345"
        val matrix = SimpleQrEncoder.encode(payload)
        assertNotNull(matrix)
        val n = matrix!!.size
        assertTrue("QR size should be at least 21 (v1), got $n", n in listOf(21, 25, 29, 33))
        assertEquals(n, matrix[0].size)
        // Top-left finder corner must be dark module
        assertTrue(matrix[0][0])
        assertTrue(matrix[2][2])
        assertFalse(matrix[1][1])
    }

    @Test
    fun difficultyLevelsScaleMonotonically() {
        val easy = DifficultyLevel.EASY
        val normal = DifficultyLevel.NORMAL
        val hard = DifficultyLevel.HARD
        assertTrue(easy.enemyHpMult < normal.enemyHpMult && normal.enemyHpMult < hard.enemyHpMult)
        assertTrue(easy.enemyShieldMult < normal.enemyShieldMult && normal.enemyShieldMult < hard.enemyShieldMult)
        assertTrue(easy.enemySpeedMult < normal.enemySpeedMult && normal.enemySpeedMult < hard.enemySpeedMult)
        assertTrue(easy.enemyDamageMult < normal.enemyDamageMult && normal.enemyDamageMult < hard.enemyDamageMult)
        assertTrue(easy.rewardMult < normal.rewardMult && normal.rewardMult < hard.rewardMult)
    }
}
