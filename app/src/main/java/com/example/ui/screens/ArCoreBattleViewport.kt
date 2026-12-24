package com.example.ui.screens

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.onSizeChanged
import com.example.game.BattleUiState
import com.example.game.EntityKind
import com.example.game.ar.SpatialRay
import com.example.game.ar.SpatialTrackingStatus
import com.example.game.ar.Vec3
import com.example.model.GameMode
import com.example.util.PersianUtils.fa
import com.google.android.filament.LightManager
import com.google.ar.core.Anchor
import com.google.ar.core.Config
import com.google.ar.core.Frame
import com.google.ar.core.Plane
import com.google.ar.core.Session
import com.google.ar.core.TrackingState
import dev.romainguy.kotlin.math.Float3
import dev.romainguy.kotlin.math.Float4
import io.github.sceneview.ar.ARSceneView
import io.github.sceneview.rememberEngine
import io.github.sceneview.rememberMaterialLoader
import kotlin.math.asin
import kotlin.math.atan2

/**
 * Mutable bridge so BattleScreen controls (Fire / Throw / Reset / Place Bomb)
 * can access the latest ARCore 3D camera ray, detected floor height, and Anchor coordinates.
 */
class ArCoreController {
    @Volatile
    var latestCameraRay: SpatialRay? = null

    @Volatile
    var latestMuzzleStart: Vec3? = null

    @Volatile
    var arenaOriginWorld: Vec3 = Vec3.ZERO

    @Volatile
    var bombAnchorWorld: Vec3? = null

    @Volatile
    var detectedFloorWorldY: Float? = null

    var requestResetAnchors: (() -> Unit)? = null
    var requestPlaceBombHere: (() -> Unit)? = null
}

/**
 * Real ARCore + SceneView 4.x 3D viewport featuring:
 * - Horizontal & vertical plane detection + real-world Anchor placement
 * - Detailed procedural PBR + unlit emissive models (drones, heavy gunships, 3-phase boss, targets, bomb)
 * - Real 3D thrown grenades with spinning canisters, trails, and floor bounces
 * - Multi-layered 3D explosions, falling wrecks, laser beams, and impact spark bursts
 * - Dynamic Filament LightNodes for tactical flash beam, flashbang surge, explosions, and muzzle flash
 */
@Composable
fun ArCoreBattleViewport(
    uiState: BattleUiState,
    controller: ArCoreController,
    onTrackingStatusChanged: (SpatialTrackingStatus) -> Unit,
    onAimUpdate: (ray: SpatialRay, origin: Vec3, bombPos: Vec3?) -> Unit,
    onSessionFailed: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val engine = rememberEngine()
    val materialLoader = rememberMaterialLoader(engine)
    val mats = rememberArMaterials(materialLoader)
    val charSprites = rememberArCharacterSprites(engine, materialLoader)

    var arenaAnchor by remember { mutableStateOf<Anchor?>(null) }
    var bombAnchor by remember { mutableStateOf<Anchor?>(null) }
    var trackingFrames by remember { mutableIntStateOf(0) }
    var lastFrameTimeSec by remember { mutableFloatStateOf(0f) }
    var lastStatusPushMs by remember { mutableStateOf(0L) }
    var pendingReset by remember { mutableStateOf(false) }
    var pendingBombPlace by remember { mutableStateOf(false) }
    var viewWidthPx by remember { mutableIntStateOf(1920) }
    var viewHeightPx by remember { mutableIntStateOf(1080) }

    val beamMat = remember(materialLoader, uiState.tracerColor) {
        materialLoader.createUnlitColorInstance(uiState.tracerColor)
    }

    LaunchedEffect(controller) {
        controller.requestResetAnchors = { pendingReset = true }
        controller.requestPlaceBombHere = { pendingBombPlace = true }
    }

    DisposableEffect(Unit) {
        onDispose {
            try { arenaAnchor?.detach() } catch (_: Exception) {}
            try { bombAnchor?.detach() } catch (_: Exception) {}
            controller.requestResetAnchors = null
            controller.requestPlaceBombHere = null
        }
    }

    ARSceneView(
        modifier = modifier
            .fillMaxSize()
            .onSizeChanged { sz ->
                if (sz.width > 0 && sz.height > 0) {
                    viewWidthPx = sz.width
                    viewHeightPx = sz.height
                }
            },
        engine = engine,
        materialLoader = materialLoader,
        planeFindingMode = Config.PlaneFindingMode.HORIZONTAL_AND_VERTICAL,
        planeRenderer = true,
        onSessionCreated = { _ -> },
        onSessionFailed = { ex ->
            onSessionFailed(ex.message ?: "ARCore session error")
        },
        onTrackingFailureChanged = { reason ->
            if (reason != null) {
                val msg = when (reason.name) {
                    "INSUFFICIENT_LIGHT" -> "نور محیط کم است؛ چراغ تاکتیکی را روشن کنید"
                    "EXCESSIVE_MOTION" -> "گوشی را آرام‌تر حرکت دهید"
                    "INSUFFICIENT_FEATURES" -> "دوربین را به سمت بافت‌های واضح‌تر محیط بگیرید"
                    else -> "در حال تثبیت ردیابی AR..."
                }
                onTrackingStatusChanged(
                    SpatialTrackingStatus(
                        isTracking = false,
                        planesDetected = 0,
                        hasArenaAnchor = arenaAnchor != null,
                        hasBombAnchor = bombAnchor != null,
                        statusMessageFa = msg
                    )
                )
            }
        },
        onSessionUpdated = { session, frame ->
            val isTracking = frame.camera.trackingState == TrackingState.TRACKING
            val nowMs = System.currentTimeMillis()
            lastFrameTimeSec = (frame.timestamp / 1_000_000_000.0).toFloat()

            val trackedPlaneList = try {
                session.getAllTrackables(Plane::class.java).filter { it.trackingState == TrackingState.TRACKING }
            } catch (_: Exception) {
                emptyList()
            }
            val trackedPlanes = trackedPlaneList.size

            // Track lowest horizontal floor plane for realistic grenade bounces
            val lowestFloorY = trackedPlaneList
                .filter { it.type == Plane.Type.HORIZONTAL_UPWARD_FACING }
                .minOfOrNull { it.centerPose.ty() }
            if (lowestFloorY != null) {
                controller.detectedFloorWorldY = lowestFloorY
            }

            if (pendingReset && isTracking) {
                pendingReset = false
                try { arenaAnchor?.detach() } catch (_: Exception) {}
                arenaAnchor = null
                if (uiState.mode == GameMode.BOMB_DEFUSAL) {
                    try { bombAnchor?.detach() } catch (_: Exception) {}
                    bombAnchor = null
                }
            }

            if (isTracking) {
                trackingFrames++
                val camPose = frame.camera.pose
                val ray = SpatialRay.fromCameraPose(camPose)
                val right = Vec3.rightFromPose(camPose)
                val up = Vec3.upFromPose(camPose)
                val muzzleStart = ray.origin + ray.direction * 0.28f + right * 0.11f - up * 0.14f

                controller.latestCameraRay = ray
                controller.latestMuzzleStart = muzzleStart

                if (arenaAnchor == null && trackingFrames >= 12) {
                    try {
                        arenaAnchor = session.createAnchor(camPose)
                    } catch (_: Exception) {
                        // Safe retry on next tracked frame
                    }
                }

                if (uiState.mode == GameMode.BOMB_DEFUSAL && bombAnchor == null) {
                    val created = tryCreateBombAnchorFromPlane(
                        session = session,
                        frame = frame,
                        centerX = viewWidthPx / 2f,
                        centerY = viewHeightPx / 2f,
                        trackedPlanes = trackedPlanes,
                        forceNearCamera = pendingBombPlace
                    )
                    if (created != null) {
                        bombAnchor = created
                        pendingBombPlace = false
                    }
                }

                val originPos = safePoseVec3(arenaAnchor) ?: ray.origin
                val bombWorldPos = safePoseVec3(bombAnchor)
                    ?: uiState.entities.firstOrNull { it.kind == EntityKind.BOMB_UNIT }?.let { originPos + it.localPos }

                controller.arenaOriginWorld = originPos
                controller.bombAnchorWorld = bombWorldPos

                onAimUpdate(ray, originPos, bombWorldPos)
            }

            if (nowMs - lastStatusPushMs >= 350L) {
                lastStatusPushMs = nowMs
                val statusMsg = when {
                    !isTracking -> "دوربین را به آرامی حرکت دهید تا محیط شناسایی شود"
                    uiState.mode == GameMode.BOMB_DEFUSAL && bombAnchor == null ->
                        if (trackedPlanes > 0) "سطح شناسایی شد! در حال تثبیت بمب روی زمین..." else "دوربین را به سمت زمین یا میز بگیرید"
                    arenaAnchor == null -> "در حال تثبیت لنگر فضایی میدان نبرد..."
                    else -> "AR سه‌بعدی فعال • ${trackedPlanes.fa()} سطح شناسایی‌شده"
                }
                onTrackingStatusChanged(
                    SpatialTrackingStatus(
                        isTracking = isTracking,
                        planesDetected = trackedPlanes,
                        hasArenaAnchor = arenaAnchor != null,
                        hasBombAnchor = bombAnchor != null,
                        statusMessageFa = statusMsg
                    )
                )
            }
        }
    ) {
        // Key directional rim light so PBR armored hulls show crisp metallic highlights in all rooms
        LightNode(
            type = LightManager.Type.DIRECTIONAL,
            intensity = 42_000f,
            direction = Float3(0.35f, -0.78f, -0.52f),
            color = Float4(0.88f, 0.95f, 1.0f, 1.0f)
        )

        val currentArenaAnchor = arenaAnchor
        val currentOriginPos = safePoseVec3(currentArenaAnchor)
        if (currentArenaAnchor != null && currentOriginPos != null) {
            val originPos = currentOriginPos
            AnchorNode(anchor = currentArenaAnchor) {
                // High-intensity tactical flashlight SPOT light + visible volumetric light cone
                val camRay = controller.latestCameraRay
                val camMuzzle = controller.latestMuzzleStart
                val combinedFlash = (uiState.flashLightIntensity + uiState.flashbangLightIntensity * 1.4f).coerceIn(0f, 1.8f)
                if (combinedFlash > 0.03f && camRay != null && camMuzzle != null) {
                    val mLocal = camMuzzle - originPos
                    val dir = camRay.direction.normalized()
                    val fDir = Float3(dir.x, dir.y, dir.z)
                    val fPos = Float3(mLocal.x, mLocal.y, mLocal.z)

                    LightNode(
                        type = LightManager.Type.SPOT,
                        intensity = 380_000f * combinedFlash,
                        position = fPos,
                        direction = fDir,
                        color = Float4(1.0f, 0.97f, 0.88f, 1.0f),
                        apply = {
                            falloff(13.5f)
                            spotLightCone(0.28f, 0.68f)
                        }
                    )

                    // Visible volumetric flashlight beam cone aligned with camera aim ray
                    val yawDeg = Math.toDegrees(atan2(dir.x.toDouble(), dir.z.toDouble())).toFloat()
                    val pitchDeg = -Math.toDegrees(asin(dir.y.coerceIn(-1f, 1f).toDouble())).toFloat()
                    val coneLen = 2.6f * combinedFlash.coerceAtMost(1.25f)
                    val coneCenter = fPos + fDir * (coneLen * 0.52f)
                    SphereNode(
                        radius = 0.048f * combinedFlash.coerceAtMost(1.3f),
                        stacks = 6,
                        slices = 8,
                        materialInstance = mats.whiteHot,
                        position = fPos + fDir * 0.06f
                    )
                    ConeNode(
                        radius = 0.58f * combinedFlash.coerceAtMost(1.2f),
                        height = coneLen,
                        sideCount = 14,
                        materialInstance = if (uiState.flashbangLightIntensity > 0.25f) mats.flashConeInner else mats.flashConeOuter,
                        position = coneCenter,
                        rotation = Float3(pitchDeg + 90f, yawDeg, 0f)
                    )
                }

                // Dynamic explosion / flashbang illumination affecting nearby 3D targets
                val expLightPos = uiState.explosionLightPos
                if (expLightPos != null && uiState.explosionLightIntensity > 0.03f) {
                    val c = uiState.explosionLightColor
                    LightNode(
                        type = LightManager.Type.POINT,
                        intensity = 520_000f * uiState.explosionLightIntensity,
                        position = Float3(expLightPos.x, expLightPos.y, expLightPos.z),
                        color = Float4(c.red, c.green, c.blue, 1.0f),
                        apply = { falloff(10.5f) }
                    )
                }

                // Short bright weapon muzzle flash point light
                if (uiState.muzzleFlashAlpha > 0.12f && camMuzzle != null) {
                    val mLocal = camMuzzle - originPos
                    val tc = uiState.tracerColor
                    LightNode(
                        type = LightManager.Type.POINT,
                        intensity = 180_000f * uiState.muzzleFlashAlpha,
                        position = Float3(mLocal.x, mLocal.y, mLocal.z),
                        color = Float4(tc.red, tc.green, tc.blue, 1.0f),
                        apply = { falloff(5.0f) }
                    )
                }

                // Detailed procedural 3D combat entities
                for (entity in uiState.entities) {
                    if (entity.kind == EntityKind.BOMB_UNIT && bombAnchor != null) {
                        continue
                    }
                    val pos = Float3(entity.localPos.x, entity.localPos.y, entity.localPos.z)
                    val isLocked = entity.id == uiState.lockedEntityId
                    val faceYawDeg = Math.toDegrees(
                        atan2(-entity.localPos.x.toDouble(), -entity.localPos.z.toDouble())
                    ).toFloat()

                    when (entity.kind) {
                        EntityKind.SCOUT_DRONE,
                        EntityKind.HEAVY_DRONE,
                        EntityKind.BOSS_OVERLORD -> renderEnemySprite3D(
                            entity = entity,
                            pos = pos,
                            faceYawDeg = faceYawDeg,
                            isLocked = isLocked,
                            mats = mats,
                            sprites = charSprites,
                            animSec = lastFrameTimeSec,
                            lowEffectsMode = uiState.lowEffectsMode
                        )
                        EntityKind.PRACTICE_TARGET -> renderPracticeTarget3D(entity, pos, faceYawDeg, isLocked, mats, lastFrameTimeSec)
                        EntityKind.BOMB_UNIT -> renderBombGeometry3D(pos, mats, uiState.isBombTargeted, uiState.bombDefuseProgress, lastFrameTimeSec)
                    }
                }

                // Falling & smoking destroyed wrecks
                for (dying in uiState.dyingEntities) {
                    renderDyingEntity3D(dying, mats)
                }

                // Real spinning 3D grenades & arc trajectory trails
                for (grenade in uiState.thrownGrenades) {
                    renderThrownGrenade3D(grenade, mats, lastFrameTimeSec)
                }

                // Multi-layered explosions, shockwave rings, smoke puffs & sparks
                for (exp in uiState.explosions) {
                    renderExplosion3D(exp, mats)
                }

                // Crisp laser impact spark bursts
                for (imp in uiState.laserImpacts) {
                    renderLaserImpact3D(imp, mats)
                }

                // Limited-TTL 3D sparks, smoke puffs, debris, shield pulse & headshot stars
                if (uiState.particles.isNotEmpty()) {
                    renderParticles3D(
                        particles = uiState.particles,
                        mats = mats,
                        lowEffectsMode = uiState.lowEffectsMode
                    )
                }

                // Dual-layer glowing 3D laser tracer (colored halo + white-hot core)
                val beam = uiState.lastSpatialBeam
                if (beam != null && uiState.tracerAlpha > 0.05f) {
                    val startLocal = beam.startWorld - originPos
                    val endLocal = beam.endWorld - originPos
                    val s3 = Float3(startLocal.x, startLocal.y, startLocal.z)
                    val e3 = Float3(endLocal.x, endLocal.y, endLocal.z)
                    LineNode(start = s3, end = e3, materialInstance = beamMat)
                    LineNode(start = s3 + Float3(0.008f, 0.006f, 0f), end = e3, materialInstance = mats.whiteHot)
                }
            }
        }

        // Dedicated real-surface AnchorNode for Bomb Defusal mode
        val currentBombAnchor = bombAnchor
        if (uiState.mode == GameMode.BOMB_DEFUSAL && currentBombAnchor != null) {
            AnchorNode(anchor = currentBombAnchor) {
                renderBombGeometry3D(
                    pos = Float3(0f, 0.12f, 0f),
                    mats = mats,
                    isTargeted = uiState.isBombTargeted,
                    defuseProgress = uiState.bombDefuseProgress,
                    animSec = lastFrameTimeSec
                )
            }
        }
    }
}

private fun tryCreateBombAnchorFromPlane(
    session: Session,
    frame: Frame,
    centerX: Float,
    centerY: Float,
    trackedPlanes: Int,
    forceNearCamera: Boolean
): Anchor? {
    if (trackedPlanes > 0) {
        val hits = try {
            frame.hitTest(centerX, centerY)
        } catch (_: Exception) {
            emptyList()
        }
        val planeHit = hits.firstOrNull { hit ->
            val trackable = hit.trackable
            trackable is Plane &&
                trackable.type == Plane.Type.HORIZONTAL_UPWARD_FACING &&
                trackable.isPoseInPolygon(hit.hitPose)
        }
        if (planeHit != null) {
            return try {
                planeHit.createAnchor()
            } catch (_: Exception) {
                null
            }
        }
    }
    if (forceNearCamera) {
        return try {
            val ray = SpatialRay.fromCameraPose(frame.camera.pose)
            val targetPos = ray.pointAt(2.2f)
            val pose = com.google.ar.core.Pose.makeTranslation(targetPos.x, targetPos.y - 0.55f, targetPos.z)
            session.createAnchor(pose)
        } catch (_: Exception) {
            null
        }
    }
    return null
}

private fun safePoseVec3(anchor: Anchor?): Vec3? {
    if (anchor == null) return null
    return try {
        if (anchor.trackingState == TrackingState.STOPPED) null
        else Vec3.fromPose(anchor.pose)
    } catch (_: Exception) {
        null
    }
}
