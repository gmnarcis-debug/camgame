package com.example

import com.example.game.BattleEngine
import com.example.game.BattleEntity
import com.example.game.EntityKind
import com.example.game.SensorTracker
import com.example.game.ar.SpatialRay
import com.example.game.ar.Vec3
import com.example.game.lan.LanPlayerInfo
import com.example.game.lan.MpSpatialMath
import com.example.game.lan.RemotePoseSmoother
import com.example.game.radar.PositionChangeSource
import com.example.game.radar.StabilityDebugTracker
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.cos
import kotlin.math.sin

class PositionStabilityTest {

    /**
     * Builds Android row-major 3x3 rotation matrix mapping device frame to world frame
     * (+X East, +Y North, +Z Up) for a back camera looking along yawDeg CW from North,
     * pitchDeg up from horizon, and device screen roll (0=Portrait, 90=LandscapeLeft,
     * 180=Inverted, 270=LandscapeRight).
     */
    private fun buildDeviceRotationMatrix(
        yawDeg: Double,
        pitchDeg: Double,
        screenRollDeg: Double
    ): FloatArray {
        val y = Math.toRadians(yawDeg)
        val p = Math.toRadians(pitchDeg)
        val r = Math.toRadians(screenRollDeg)

        // Back camera forward (-Z_dev) in world frame
        val fwdX = sin(y) * cos(p)
        val fwdY = cos(y) * cos(p)
        val fwdZ = sin(p)

        // Level right & up basis before screen roll
        val right0X = cos(y)
        val right0Y = -sin(y)
        val right0Z = 0.0

        val up0X = -sin(y) * sin(p)
        val up0Y = -cos(y) * sin(p)
        val up0Z = cos(p)

        // Apply in-plane screen roll around forward axis
        val devXX = right0X * cos(r) + up0X * sin(r)
        val devXY = right0Y * cos(r) + up0Y * sin(r)
        val devXZ = right0Z * cos(r) + up0Z * sin(r)

        val devYX = -right0X * sin(r) + up0X * cos(r)
        val devYY = -right0Y * sin(r) + up0Y * cos(r)
        val devYZ = -right0Z * sin(r) + up0Z * cos(r)

        val devZX = -fwdX
        val devZY = -fwdY
        val devZZ = -fwdZ

        return floatArrayOf(
            devXX.toFloat(), devYX.toFloat(), devZX.toFloat(),
            devXY.toFloat(), devYY.toFloat(), devZY.toFloat(),
            devXZ.toFloat(), devYZ.toFloat(), devZZ.toFloat()
        )
    }

    @Test
    fun singlePlayerSensor_isImmuneToLandscapeGimbalLockAndAll4Rotations() {
        val screenRolls = listOf(0.0, 90.0, 180.0, 270.0)
        val yawTargets = listOf(0.0, 90.0, 180.0, -90.0, 0.0) // 0 -> 90 -> 180 -> 270 -> 360(0)
        val pitchTargets = listOf(0.0, 12.0, -15.0, 28.0)

        for (roll in screenRolls) {
            for (pitch in pitchTargets) {
                for (yaw in yawTargets) {
                    val mat = buildDeviceRotationMatrix(yaw, pitch, roll)
                    val (gotYaw, gotPitch) = SensorTracker.computeBackCameraYawPitchFromRotationMatrix(mat)
                    val yawErr = kotlin.math.abs(SensorTracker.normalizeAngle(gotYaw - yaw.toFloat()))
                    val pitchErr = kotlin.math.abs(gotPitch - pitch.toFloat())
                    assertTrue(
                        "Expected yaw=$yaw for roll=$roll pitch=$pitch, got=$gotYaw (err=$yawErr)",
                        yawErr < 0.1f
                    )
                    assertTrue(
                        "Expected pitch=$pitch for roll=$roll yaw=$yaw, got=$gotPitch (err=$pitchErr)",
                        pitchErr < 0.1f
                    )
                }
            }
        }
    }

    @Test
    fun singlePlayerSensor_smallHandTiltInLandscapeNeverJumpsYaw() {
        val baseMat = buildDeviceRotationMatrix(yawDeg = 35.0, pitchDeg = 0.0, screenRollDeg = 90.0)
        val (baseYaw, _) = SensorTracker.computeBackCameraYawPitchFromRotationMatrix(baseMat)

        for (deltaRoll in listOf(-6.0, -3.0, -1.0, 1.0, 3.0, 6.0)) {
            val tilted = buildDeviceRotationMatrix(yawDeg = 35.0, pitchDeg = 2.0, screenRollDeg = 90.0 + deltaRoll)
            val (yaw, _) = SensorTracker.computeBackCameraYawPitchFromRotationMatrix(tilted)
            val jump = kotlin.math.abs(SensorTracker.normalizeAngle(yaw - baseYaw))
            assertTrue("Landscape tilt caused unexpected yaw jump=$jump deg at roll delta=$deltaRoll", jump < 0.1f)
        }
    }

    @Test
    fun singlePlayerProjection_full360SweepReturnsExactSameScreenOffset() {
        val enemy = BattleEntity(
            id = 42L,
            kind = EntityKind.BOMB_UNIT,
            yawDeg = 18f,
            pitchDeg = -6f,
            hp = 9999,
            maxHp = 9999,
            distanceMeters = 2.8f,
            localPos = Vec3.fromSpherical(18f, -6f, 2.8f)
        )
        val initialWorldPos = enemy.localPos
        val initialOffset = BattleEngine.entityScreenOffset(enemy.yawDeg, enemy.pitchDeg, 0f, 0f, 66f)

        // Simulate rotating camera through 0 -> 90 -> 180 -> 270 -> 360 (0)
        val sweep = listOf(0f, 90f, 180f, 270f, 360f)
        var finalOffset = 0f to 0f
        for (camYaw in sweep) {
            val normYaw = SensorTracker.normalizeAngle(camYaw)
            finalOffset = BattleEngine.entityScreenOffset(enemy.yawDeg, enemy.pitchDeg, normYaw, 0f, 66f)
            // Entity world coordinates remain strictly untouched by camera rotation
            assertEquals(initialWorldPos.x, enemy.localPos.x, 1e-6f)
            assertEquals(initialWorldPos.y, enemy.localPos.y, 1e-6f)
            assertEquals(initialWorldPos.z, enemy.localPos.z, 1e-6f)
        }

        assertEquals(initialOffset.first, finalOffset.first, 1e-4f)
        assertEquals(initialOffset.second, finalOffset.second, 1e-4f)
    }

    @Test
    fun stationaryTarget_spatialRayLockHoldsSteadyAcrossRepeatedFrames() {
        val anchorOrigin = Vec3(1.2f, 0.5f, -0.8f)
        val targetLocal = Vec3.fromSpherical(yawDeg = 0f, pitchDeg = 0f, radiusMeters = 3.0f)
        val targetWorld = anchorOrigin + targetLocal
        val ray = SpatialRay(origin = anchorOrigin, direction = Vec3(0f, 0f, -1f))

        repeat(60) {
            val hit = ray.intersectSphere(targetWorld, 0.38f)
            assertNotNull("Stationary target must stay locked on frame $it", hit)
            assertEquals(2.62f, hit!!, 0.01f)
        }
    }

    @Test
    fun multiplayerProjection_full360SweepReturnsExactSameScreenPosition() {
        val viewerPos = Vec3(0f, 0f, 0f)
        val targetPos = Vec3.fromSpherical(yawDeg = 22f, pitchDeg = 4f, radiusMeters = 4.0f)
        val p0 = MpSpatialMath.projectToScreen(targetPos, viewerPos, 0f, 0f, 1920f, 1080f)
        val p90 = MpSpatialMath.projectToScreen(targetPos, viewerPos, 90f, 0f, 1920f, 1080f)
        val p180 = MpSpatialMath.projectToScreen(targetPos, viewerPos, 180f, 0f, 1920f, 1080f)
        val p270 = MpSpatialMath.projectToScreen(targetPos, viewerPos, 270f, 0f, 1920f, 1080f)
        val p360 = MpSpatialMath.projectToScreen(targetPos, viewerPos, 360f, 0f, 1920f, 1080f)

        assertTrue(p0.inFov)
        assertTrue(!p90.inFov)
        assertTrue(!p180.inFov)
        assertTrue(!p270.inFov)
        assertEquals(p0.screenX, p360.screenX, 1e-3f)
        assertEquals(p0.screenY, p360.screenY, 1e-3f)
        assertEquals(p0.distanceMeters, p360.distanceMeters, 1e-5f)
    }

    @Test
    fun remotePoseSmoother_doesNotMutateInputPlayerOrEnemyObjects() {
        val smoother = RemotePoseSmoother(posLerpAlpha = 0.25f)
        val p1 = LanPlayerInfo(playerId = "p2", callsign = "بازیکن ۲", pos = Vec3(0f, 0f, -3f), isConnected = true)
        smoother.update(listOf(p1), nowMs = 1000L)

        val movedRaw = p1.copy(pos = Vec3(1.0f, 0f, -3f))
        val out = smoother.update(listOf(movedRaw), nowMs = 1100L)
        assertEquals(1, out.size)
        // Input object remains intact while smoothed cache interpolates smoothly
        assertEquals(1.0f, movedRaw.pos.x, 1e-6f)
        assertEquals(0.25f, out[0].smoothedPos.x, 1e-4f)
    }

    @Test
    fun stabilityDebugTracker_distinguishesStaticAiArcoreAndNetwork() {
        val tracker = StabilityDebugTracker(epsilonMeters = 0.001f)

        // Initial registration
        val r0 = tracker.record(
            trackedLabel = "BOMB#1",
            enemyWorldPos = Vec3(0f, 0f, -2.5f),
            enemyLocalPos = Vec3(0f, 0f, -2.5f),
            cameraPos = Vec3.ZERO,
            anchorPos = Vec3.ZERO,
            anchorTrackingState = "TRACKING",
            yawDeg = 0f,
            pitchDeg = 0f,
            isNetworkEntity = false
        )
        assertEquals(0, r0.worldPosChangeCount)
        assertEquals(PositionChangeSource.STATIC, r0.lastChangeSource)

        // Rotating camera alone causes ZERO world position change
        val rRot = tracker.record(
            trackedLabel = "BOMB#1",
            enemyWorldPos = Vec3(0f, 0f, -2.5f),
            enemyLocalPos = Vec3(0f, 0f, -2.5f),
            cameraPos = Vec3.ZERO,
            anchorPos = Vec3.ZERO,
            anchorTrackingState = "TRACKING",
            yawDeg = 180f,
            pitchDeg = 15f,
            isNetworkEntity = false
        )
        assertEquals(0, rRot.worldPosChangeCount)
        assertEquals(0f, rRot.lastDeltaMeters, 1e-6f)

        // Deliberate AI local move
        val rAi = tracker.record(
            trackedLabel = "BOMB#1",
            enemyWorldPos = Vec3(0.25f, 0f, -2.5f),
            enemyLocalPos = Vec3(0.25f, 0f, -2.5f),
            cameraPos = Vec3.ZERO,
            anchorPos = Vec3.ZERO,
            anchorTrackingState = "TRACKING",
            yawDeg = 180f,
            pitchDeg = 15f,
            isNetworkEntity = false
        )
        assertEquals(1, rAi.worldPosChangeCount)
        assertEquals(PositionChangeSource.AI, rAi.lastChangeSource)
        assertEquals(0.25f, rAi.lastDeltaMeters, 1e-4f)

        // ARCore anchor drift
        val rAr = tracker.record(
            trackedLabel = "BOMB#1",
            enemyWorldPos = Vec3(0.35f, 0f, -2.5f),
            enemyLocalPos = Vec3(0.25f, 0f, -2.5f),
            cameraPos = Vec3.ZERO,
            anchorPos = Vec3(0.10f, 0f, 0f),
            anchorTrackingState = "TRACKING",
            yawDeg = 180f,
            pitchDeg = 15f,
            isNetworkEntity = false
        )
        assertEquals(2, rAr.worldPosChangeCount)
        assertEquals(PositionChangeSource.ARCORE, rAr.lastChangeSource)

        // Network-sourced update
        val rNet = tracker.record(
            trackedLabel = "BOMB#1",
            enemyWorldPos = Vec3(0.55f, 0f, -2.5f),
            enemyLocalPos = Vec3(0.45f, 0f, -2.5f),
            cameraPos = Vec3.ZERO,
            anchorPos = Vec3(0.10f, 0f, 0f),
            anchorTrackingState = "VIRTUAL_3DOF_NO_AR_ANCHOR",
            yawDeg = 180f,
            pitchDeg = 15f,
            isNetworkEntity = true
        )
        assertEquals(3, rNet.worldPosChangeCount)
        assertEquals(PositionChangeSource.NETWORK, rNet.lastChangeSource)
    }
}
