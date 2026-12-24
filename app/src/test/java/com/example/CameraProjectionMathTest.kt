package com.example

import com.example.game.BattleEngine
import com.example.game.SensorTracker
import com.example.game.SoundAndHaptics
import com.example.game.ar.CameraProjectionMath
import com.example.game.ar.Vec3
import com.example.model.DifficultyLevel
import com.example.model.GameMode
import com.example.model.WeaponComputedStats
import com.example.model.WeaponId
import com.example.model.WeaponLoadout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import kotlin.math.abs
import kotlin.math.atan
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.tan

@RunWith(RobolectricTestRunner::class)
class CameraProjectionMathTest {

    /**
     * Builds synthetic optical fixture specs (NOT a claimed measurement of the user's phone!)
     * representing a typical 4:3 smartphone main sensor on a 20:9 Landscape viewport.
     */
    private fun syntheticPhoneSpecs(
        previewW: Int = 1920,
        previewH: Int = 1440,
        viewW: Int = 2400,
        viewH: Int = 1080,
        zoom: Float = 1.0f,
        maxZoom: Float = 4.0f,
        scoped: Boolean = false
    ) = CameraProjectionMath.computeCameraOpticalSpecs(
        cameraId = "fixture-0",
        sensorWidthMm = 6.40f,
        sensorHeightMm = 4.80f,
        focalLengthMm = 4.80f,
        sensorOrientationDeg = 90,
        previewWidthPx = previewW,
        previewHeightPx = previewH,
        viewWidthPx = viewW,
        viewHeightPx = viewH,
        zoomRatio = zoom,
        minZoomRatio = 1.0f,
        maxZoomRatio = maxZoom,
        scopeActive = scoped
    )

    @Test
    fun fovFromSensorAndFocal_matchesExactPinholeFormula() {
        val hFov = CameraProjectionMath.fovDegFromSensorAndFocal(6.40f, 4.80f)
        val vFov = CameraProjectionMath.fovDegFromSensorAndFocal(4.80f, 4.80f)
        val expectedH = Math.toDegrees(2.0 * atan(6.40 / (2.0 * 4.80))).toFloat()
        val expectedV = Math.toDegrees(2.0 * atan(4.80 / (2.0 * 4.80))).toFloat()
        assertEquals(expectedH, hFov, 1e-4f)
        assertEquals(expectedV, vFov, 1e-4f)
    }

    @Test
    fun fillCenterLandscapeCrop_preservesHFovAndNarrowsVFov() {
        val specs4by3 = syntheticPhoneSpecs(previewW = 1920, previewH = 1440, viewW = 2400, viewH = 1080)
        assertTrue(specs4by3.isMeasuredFromHardware)
        // 4:3 sensor on 20:9 view -> FILL_CENTER keeps width (HFOV unchanged) and crops top/bottom
        assertEquals(specs4by3.nativeSensorHFovDeg, specs4by3.effectiveViewHFovDeg, 0.05f)
        assertTrue(
            "Expected Landscape FILL_CENTER VFOV (${specs4by3.effectiveViewVFovDeg}) < native (${specs4by3.nativeSensorVFovDeg})",
            specs4by3.effectiveViewVFovDeg < specs4by3.nativeSensorVFovDeg - 15f
        )
        // Aspect check: tan(vFov/2) / tan(hFov/2) must equal viewH / viewW
        val tanRatio = tan(Math.toRadians(specs4by3.effectiveViewVFovDeg * 0.5)) /
            tan(Math.toRadians(specs4by3.effectiveViewHFovDeg * 0.5))
        assertEquals(1080.0 / 2400.0, tanRatio, 1e-3)
    }

    @Test
    fun zoomRatio_scalesProjectionTangentExactlyByInverseZoom() {
        val base = syntheticPhoneSpecs(zoom = 1.0f, scoped = false)
        val zoomed = syntheticPhoneSpecs(zoom = 1.6f, scoped = true)

        val baseTanH = tan(Math.toRadians(base.effectiveViewHFovDeg * 0.5))
        val zoomedTanH = tan(Math.toRadians(zoomed.effectiveViewHFovDeg * 0.5))
        assertEquals(baseTanH / 1.6, zoomedTanH, 1e-4)

        val baseTanV = tan(Math.toRadians(base.effectiveViewVFovDeg * 0.5))
        val zoomedTanV = tan(Math.toRadians(zoomed.effectiveViewVFovDeg * 0.5))
        assertEquals(baseTanV / 1.6, zoomedTanV, 1e-4)

        // Clamping when hardware camera does not support zoom > 1.0
        assertEquals(1.0f, CameraProjectionMath.computeTargetScopeZoom(isScoped = true, minZoomRatio = 1.0f, maxZoomRatio = 1.0f), 1e-4f)
        assertEquals(1.6f, CameraProjectionMath.computeTargetScopeZoom(isScoped = true, minZoomRatio = 1.0f, maxZoomRatio = 4.0f), 1e-4f)
        assertEquals(1.0f, CameraProjectionMath.computeTargetScopeZoom(isScoped = false, minZoomRatio = 1.0f, maxZoomRatio = 4.0f), 1e-4f)
    }

    @Test
    fun legacyFormula_exhibitsSevereVerticalErrorInLandscapeAndEdgeStretch() {
        val specs = syntheticPhoneSpecs(viewW = 2400, viewH = 1080, zoom = 1.0f)
        val sample = CameraProjectionMath.compareLegacyVsPinhole(
            offsetYawDeg = 15f,
            offsetPitchDeg = 10f,
            specs = specs,
            legacyFovDeg = 66f
        )
        assertNotNull(sample)
        // Legacy formula uses hardcoded portrait fov*0.72f (~95°) + 0.44f factor,
        // causing huge vertical error on a real Landscape viewport.
        println(
            "LEGACY ERROR @(15°,10°) on 2400x1080 (fixture eff=${"%.1f".format(specs.effectiveViewHFovDeg)}°x${"%.1f".format(specs.effectiveViewVFovDeg)}°): " +
                "pin=(${"%.1f".format(sample!!.pinholeX)},${"%.1f".format(sample.pinholeY)}) " +
                "legacy=(${"%.1f".format(sample.legacyX)},${"%.1f".format(sample.legacyY)}) " +
                "dx=${"%.1f".format(sample.errorXPx)}px dy=${"%.1f".format(sample.errorYPx)}px"
        )
        assertTrue("Expected large vertical error from hardcoded portrait 0.72 factor, got ${sample.errorYPx}px", sample.errorYPx > 120f)
    }

    @Test
    fun pinholeProjection_isCenteredAndRejectsTargetsBehindCamera() {
        val specs = syntheticPhoneSpecs()
        val center = CameraProjectionMath.projectToScreen(
            entityYawDeg = 12f,
            entityPitchDeg = -8f,
            camYawDeg = 12f,
            camPitchDeg = -8f,
            viewHFovDeg = specs.effectiveViewHFovDeg,
            viewVFovDeg = specs.effectiveViewVFovDeg,
            widthPx = 2400f,
            heightPx = 1080f
        )
        assertNotNull(center)
        assertEquals(1200f, center!!.screenX, 0.05f)
        assertEquals(540f, center.screenY, 0.05f)

        val behind = CameraProjectionMath.projectToScreen(
            entityYawDeg = 180f,
            entityPitchDeg = 0f,
            camYawDeg = 0f,
            camPitchDeg = 0f,
            viewHFovDeg = specs.effectiveViewHFovDeg,
            viewVFovDeg = specs.effectiveViewVFovDeg,
            widthPx = 2400f,
            heightPx = 1080f
        )
        assertNull(behind)

        // Full 360° sweep returns exact same screen position
        val p0 = CameraProjectionMath.projectToScreen(18f, 6f, 0f, 0f, specs.effectiveViewHFovDeg, specs.effectiveViewVFovDeg, 2400f, 1080f)!!
        val p360 = CameraProjectionMath.projectToScreen(18f, 6f, 360f, 0f, specs.effectiveViewHFovDeg, specs.effectiveViewVFovDeg, 2400f, 1080f)!!
        assertEquals(p0.screenX, p360.screenX, 0.05f)
        assertEquals(p0.screenY, p360.screenY, 0.05f)
    }

    @Test
    fun debugFreezeEnemies_holdsYawPitchDistanceBobAndLocalPosCompletelyConstant() {
        val context = RuntimeEnvironment.getApplication()
        val sound = SoundAndHaptics(context)
        val engine = BattleEngine(sound)
        val primary = WeaponComputedStats.compute(WeaponId.AR47_WAVE, WeaponLoadout(), false)
        val secondary = WeaponComputedStats.compute(WeaponId.PX1_PISTOL, WeaponLoadout(), false)

        engine.startMatch(
            mode = GameMode.DRONE_WAVES,
            primaryStats = primary,
            secondaryStats = secondary,
            evenFooting = false,
            difficulty = DifficultyLevel.NORMAL,
            lowEffectsMode = false
        )

        // Default must be false (normal gameplay preserved)
        assertTrue(!engine.state.value.debugFreezeEnemies)

        // Freeze enemies for isolated sensor/projection test
        engine.setDebugFreezeEnemies(true)
        val initialEntities = engine.state.value.entities
        assertTrue(initialEntities.isNotEmpty())
        val initialHp = engine.state.value.playerHp
        val initialShield = engine.state.value.playerShield

        repeat(120) {
            engine.step(deltaMsRaw = 32L, useSpatialAim = false) {}
        }

        val afterFrozen = engine.state.value.entities
        assertEquals(initialEntities.size, afterFrozen.size)
        for (i in initialEntities.indices) {
            val a = initialEntities[i]
            val b = afterFrozen[i]
            assertEquals(a.yawDeg, b.yawDeg, 0f)
            assertEquals(a.pitchDeg, b.pitchDeg, 0f)
            assertEquals(a.distanceMeters, b.distanceMeters, 0f)
            assertEquals(a.bobPhase, b.bobPhase, 0f)
            assertEquals(a.localPos.x, b.localPos.x, 0f)
            assertEquals(a.localPos.y, b.localPos.y, 0f)
            assertEquals(a.localPos.z, b.localPos.z, 0f)
        }
        assertEquals(initialHp, engine.state.value.playerHp)
        assertEquals(initialShield, engine.state.value.playerShield)

        // Unfreezing restores normal AI movement immediately
        engine.setDebugFreezeEnemies(false)
        repeat(20) {
            engine.step(deltaMsRaw = 32L, useSpatialAim = false) {}
        }
        val afterUnfrozen = engine.state.value.entities
        val anyMoved = afterUnfrozen.indices.any { i ->
            val a = initialEntities[i]
            val b = afterUnfrozen[i]
            abs(a.yawDeg - b.yawDeg) > 0.1f || abs(a.pitchDeg - b.pitchDeg) > 0.1f
        }
        assertTrue("Expected normal AI movement once debugFreezeEnemies is disabled", anyMoved)
    }

    @Test
    fun sensorTracker_currentVersionMatchesBackCameraMatrixAcrossLandscapeAngles() {
        val yawAngles = listOf(0.0, 45.0, 90.0, 135.0, 180.0, -90.0, -45.0)
        for (yaw in yawAngles) {
            val y = Math.toRadians(yaw)
            val p = Math.toRadians(10.0)
            val r = Math.toRadians(90.0) // Landscape
            val fwdX = sin(y) * cos(p); val fwdY = cos(y) * cos(p); val fwdZ = sin(p)
            val r0X = cos(y); val r0Y = -sin(y); val r0Z = 0.0
            val u0X = -sin(y) * sin(p); val u0Y = -cos(y) * sin(p); val u0Z = cos(p)
            val mat = floatArrayOf(
                (r0X * cos(r) + u0X * sin(r)).toFloat(), (-r0X * sin(r) + u0X * cos(r)).toFloat(), (-fwdX).toFloat(),
                (r0Y * cos(r) + u0Y * sin(r)).toFloat(), (-r0Y * sin(r) + u0Y * cos(r)).toFloat(), (-fwdY).toFloat(),
                (r0Z * cos(r) + u0Z * sin(r)).toFloat(), (-r0Z * sin(r) + u0Z * cos(r)).toFloat(), (-fwdZ).toFloat()
            )
            val (gotYaw, gotPitch) = SensorTracker.computeBackCameraYawPitchFromRotationMatrix(mat)
            assertEquals(0f, abs(SensorTracker.normalizeAngle(gotYaw - yaw.toFloat())), 0.05f)
            assertEquals(10f, gotPitch, 0.05f)
        }
    }

    @Test
    fun targetLockAndFire_alignExactlyWithPinholeScreenCenter() {
        val context = RuntimeEnvironment.getApplication()
        val engine = BattleEngine(SoundAndHaptics(context))
        val primary = WeaponComputedStats.compute(WeaponId.AR47_WAVE, WeaponLoadout(), false)
        val secondary = WeaponComputedStats.compute(WeaponId.PX1_PISTOL, WeaponLoadout(), false)
        engine.startMatch(GameMode.DRONE_WAVES, primary, secondary, false, DifficultyLevel.NORMAL, false)
        engine.setDebugFreezeEnemies(true)

        val target = engine.state.value.entities.first()
        val specs = syntheticPhoneSpecs()

        // Aim camera exactly at frozen target and advance elapsed time past initial fireRateMs
        engine.updateOrientation(target.yawDeg, target.pitchDeg)
        repeat(8) {
            engine.step(50L, useSpatialAim = false) {}
        }

        val s = engine.state.value
        assertEquals(target.id, s.lockedEntityId)

        val screen = CameraProjectionMath.projectToScreen(
            entityYawDeg = target.yawDeg,
            entityPitchDeg = target.pitchDeg,
            camYawDeg = s.yawDeg,
            camPitchDeg = s.pitchDeg,
            viewHFovDeg = specs.effectiveViewHFovDeg,
            viewVFovDeg = specs.effectiveViewVFovDeg,
            widthPx = 2400f,
            heightPx = 1080f
        )!!
        assertEquals(1200f, screen.screenX, 0.05f)
        assertEquals(540f, screen.screenY, 0.05f)

        val prevShotsHit = s.shotsHit
        engine.fire()
        assertEquals(prevShotsHit + 1, engine.state.value.shotsHit)

        // Verify spherical <-> localPos round-trip matches identically
        val local = Vec3.fromSpherical(target.yawDeg, target.pitchDeg, target.distanceMeters)
        assertEquals(target.localPos.x, local.x, 1e-4f)
        assertEquals(target.localPos.y, local.y, 1e-4f)
        assertEquals(target.localPos.z, local.z, 1e-4f)
    }
}
