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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.onSizeChanged
import com.example.game.BattleEntity
import com.example.game.BattleUiState
import com.example.game.EntityKind
import com.example.game.ar.SpatialRay
import com.example.game.ar.SpatialTrackingStatus
import com.example.game.ar.Vec3
import com.example.model.GameMode
import com.example.ui.theme.ElectricBlue
import com.example.ui.theme.NeonAmber
import com.example.ui.theme.NeonCyan
import com.example.ui.theme.NeonGreen
import com.example.ui.theme.TacticalRed
import com.example.util.PersianUtils.fa
import com.google.ar.core.Anchor
import com.google.ar.core.Config
import com.google.ar.core.Frame
import com.google.ar.core.Plane
import com.google.ar.core.Session
import com.google.ar.core.TrackingState
import dev.romainguy.kotlin.math.Float3
import io.github.sceneview.ar.ARSceneView
import io.github.sceneview.rememberEngine
import io.github.sceneview.rememberMaterialLoader
import kotlin.math.PI
import kotlin.math.atan2

/**
 * Controller handle connecting the HUD Fire / Recenter buttons to the live ARCore 3D camera ray.
 */
class ArCoreController {
    var latestCameraRay: SpatialRay? = null
    var latestMuzzleStart: Vec3? = null
    var arenaOriginWorld: Vec3 = Vec3(0f, 0f, -2.6f)
    var bombAnchorWorld: Vec3? = null
    var requestResetAnchors: (() -> Unit)? = null
    var requestPlaceBombHere: (() -> Unit)? = null
}

/**
 * Real ARCore + SceneView 4.x 3D viewport featuring:
 * - Horizontal & vertical plane detection
 * - Real-world ARCore Anchor for the Arena origin & Bomb placement
 * - Per-frame 3D camera raycast for target lock & shooting
 * - Procedural 3D cyberpunk geometry (drones, armored heavy drones, boss warship, targets, bomb, laser beams)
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

    var arenaAnchor by remember { mutableStateOf<Anchor?>(null) }
    var bombAnchor by remember { mutableStateOf<Anchor?>(null) }
    var trackingFrames by remember { mutableIntStateOf(0) }
    var lastFrameTimeSec by remember { mutableFloatStateOf(0f) }
    var lastStatusPushMs by remember { mutableStateOf(0L) }
    var pendingReset by remember { mutableStateOf(false) }
    var pendingBombPlace by remember { mutableStateOf(false) }
    var viewWidthPx by remember { mutableIntStateOf(1080) }
    var viewHeightPx by remember { mutableIntStateOf(1920) }

    // Pre-built reusable PBR Filament materials for smooth FPS on mid-range devices
    val hullDarkMat = remember(materialLoader) {
        materialLoader.createColorInstance(Color(0xFF0A1B33), metallic = 0.8f, roughness = 0.32f, reflectance = 0.6f)
    }
    val hullHeavyMat = remember(materialLoader) {
        materialLoader.createColorInstance(Color(0xFF10284A), metallic = 0.85f, roughness = 0.28f, reflectance = 0.65f)
    }
    val cyanGlowMat = remember(materialLoader) {
        materialLoader.createColorInstance(NeonCyan, metallic = 0.1f, roughness = 0.15f, reflectance = 0.9f)
    }
    val blueGlowMat = remember(materialLoader) {
        materialLoader.createColorInstance(ElectricBlue, metallic = 0.2f, roughness = 0.2f, reflectance = 0.85f)
    }
    val redGlowMat = remember(materialLoader) {
        materialLoader.createColorInstance(TacticalRed, metallic = 0.15f, roughness = 0.15f, reflectance = 0.9f)
    }
    val amberGlowMat = remember(materialLoader) {
        materialLoader.createColorInstance(NeonAmber, metallic = 0.2f, roughness = 0.2f, reflectance = 0.85f)
    }
    val greenGlowMat = remember(materialLoader) {
        materialLoader.createColorInstance(NeonGreen, metallic = 0.15f, roughness = 0.18f, reflectance = 0.85f)
    }
    val whiteFlashMat = remember(materialLoader) {
        materialLoader.createColorInstance(Color.White, metallic = 0.0f, roughness = 0.1f, reflectance = 1.0f)
    }
    val beamMat = remember(materialLoader, uiState.tracerColor) {
        materialLoader.createColorInstance(uiState.tracerColor, metallic = 0.0f, roughness = 0.1f, reflectance = 1.0f)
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
                    "INSUFFICIENT_LIGHT" -> "نور محیط کم است؛ فضا را روشن‌تر کنید"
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

            val trackedPlanes = try {
                session.getAllTrackables(Plane::class.java).count { it.trackingState == TrackingState.TRACKING }
            } catch (_: Exception) {
                0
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
                val muzzleStart = ray.origin + ray.direction * 0.25f + right * 0.10f - up * 0.14f

                controller.latestCameraRay = ray
                controller.latestMuzzleStart = muzzleStart

                // Anchor the ArenaOrigin 0.0m relative to player starting position at stable eye height
                // so entities orbit in true world coordinates (ready for future Shared Anchor multiplayer).
                if (arenaAnchor == null && trackingFrames >= 12) {
                    try {
                        arenaAnchor = session.createAnchor(camPose)
                    } catch (_: Exception) {
                        // Safe retry on next tracked frame
                    }
                }

                // Place Bomb Anchor directly onto a real detected horizontal surface via ARCore HitTest.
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
        val currentArenaAnchor = arenaAnchor
        val currentOriginPos = safePoseVec3(currentArenaAnchor)
        if (currentArenaAnchor != null && currentOriginPos != null) {
            val originPos = currentOriginPos
            AnchorNode(anchor = currentArenaAnchor) {
                // Render all combat entities anchored inside real 3D space around ArenaOriginAnchor
                for (entity in uiState.entities) {
                    if (entity.kind == EntityKind.BOMB_UNIT && bombAnchor != null) {
                        continue // Rendered separately on its own floor-surface AnchorNode
                    }
                    val pos = Float3(entity.localPos.x, entity.localPos.y, entity.localPos.z)
                    val isLocked = entity.id == uiState.lockedEntityId
                    val faceYawDeg = Math.toDegrees(
                        atan2(-entity.localPos.x.toDouble(), -entity.localPos.z.toDouble())
                    ).toFloat()
                    val rot = Float3(0f, faceYawDeg, 0f)
                    val flash = entity.hitFlashMs > 0L

                    when (entity.kind) {
                        EntityKind.SCOUT_DRONE -> {
                            val rimMat = when {
                                flash -> whiteFlashMat
                                entity.stunRemainingMs > 0L -> amberGlowMat
                                isLocked -> redGlowMat
                                else -> cyanGlowMat
                            }
                            // Main hexagonal core hull
                            CylinderNode(
                                radius = 0.22f,
                                height = 0.14f,
                                materialInstance = if (flash) whiteFlashMat else hullDarkMat,
                                position = pos,
                                rotation = rot
                            )
                            // Crossbar rotor arms
                            CubeNode(
                                size = Float3(0.76f, 0.04f, 0.08f),
                                materialInstance = rimMat,
                                position = pos + Float3(0f, 0.03f, 0f),
                                rotation = rot
                            )
                            // Left & right glowing rotor rings
                            TorusNode(
                                majorRadius = 0.16f,
                                minorRadius = 0.025f,
                                materialInstance = rimMat,
                                position = pos + Float3(-0.36f * kotlin.math.cos(Math.toRadians(faceYawDeg.toDouble())).toFloat(), 0.04f, 0.36f * kotlin.math.sin(Math.toRadians(faceYawDeg.toDouble())).toFloat()),
                                rotation = Float3(90f, faceYawDeg, 0f)
                            )
                            TorusNode(
                                majorRadius = 0.16f,
                                minorRadius = 0.025f,
                                materialInstance = rimMat,
                                position = pos + Float3(0.36f * kotlin.math.cos(Math.toRadians(faceYawDeg.toDouble())).toFloat(), 0.04f, -0.36f * kotlin.math.sin(Math.toRadians(faceYawDeg.toDouble())).toFloat()),
                                rotation = Float3(90f, faceYawDeg, 0f)
                            )
                            // Weak-spot headshot sensor eye
                            SphereNode(
                                radius = 0.095f,
                                materialInstance = if (isLocked) redGlowMat else cyanGlowMat,
                                position = pos + Float3(0f, 0.04f, 0f)
                            )
                            // 3D floating HP bar
                            val hpFrac = (entity.hp.toFloat() / entity.maxHp.coerceAtLeast(1)).coerceIn(0.05f, 1f)
                            CubeNode(
                                size = Float3(0.48f * hpFrac, 0.035f, 0.02f),
                                materialInstance = redGlowMat,
                                position = pos + Float3(0f, 0.34f, 0f),
                                rotation = rot
                            )
                        }

                        EntityKind.HEAVY_DRONE -> {
                            val rimMat = when {
                                flash -> whiteFlashMat
                                entity.stunRemainingMs > 0L -> amberGlowMat
                                isLocked -> redGlowMat
                                else -> blueGlowMat
                            }
                            CubeNode(
                                size = Float3(0.46f, 0.28f, 0.34f),
                                materialInstance = if (flash) whiteFlashMat else hullHeavyMat,
                                position = pos,
                                rotation = rot
                            )
                            // Outer energy shield ring
                            if (entity.shield > 0) {
                                TorusNode(
                                    majorRadius = 0.44f,
                                    minorRadius = 0.025f,
                                    materialInstance = cyanGlowMat,
                                    position = pos,
                                    rotation = Float3(20f, lastFrameTimeSec * 45f, 0f)
                                )
                            }
                            // Side thruster pods
                            CubeNode(
                                size = Float3(0.92f, 0.08f, 0.12f),
                                materialInstance = rimMat,
                                position = pos,
                                rotation = rot
                            )
                            SphereNode(
                                radius = 0.12f,
                                materialInstance = if (isLocked) redGlowMat else amberGlowMat,
                                position = pos + Float3(0f, 0.05f, 0f)
                            )
                            val hpFrac = (entity.hp.toFloat() / entity.maxHp.coerceAtLeast(1)).coerceIn(0.05f, 1f)
                            CubeNode(
                                size = Float3(0.62f * hpFrac, 0.04f, 0.02f),
                                materialInstance = redGlowMat,
                                position = pos + Float3(0f, 0.42f, 0f),
                                rotation = rot
                            )
                        }

                        EntityKind.BOSS_OVERLORD -> {
                            val rimMat = if (entity.stunRemainingMs > 0L) amberGlowMat else redGlowMat
                            SphereNode(
                                radius = 0.46f,
                                materialInstance = if (flash) whiteFlashMat else hullHeavyMat,
                                position = pos
                            )
                            // Dual intersecting boss defense rings
                            TorusNode(
                                majorRadius = 0.72f,
                                minorRadius = 0.045f,
                                materialInstance = rimMat,
                                position = pos,
                                rotation = Float3(90f, lastFrameTimeSec * 38f, 0f)
                            )
                            TorusNode(
                                majorRadius = 0.62f,
                                minorRadius = 0.032f,
                                materialInstance = cyanGlowMat,
                                position = pos,
                                rotation = Float3(30f, -lastFrameTimeSec * 52f, 25f)
                            )
                            SphereNode(
                                radius = 0.19f,
                                materialInstance = redGlowMat,
                                position = pos + Float3(0f, 0.06f, 0f)
                            )
                            val hpFrac = (entity.hp.toFloat() / entity.maxHp.coerceAtLeast(1)).coerceIn(0.05f, 1f)
                            CubeNode(
                                size = Float3(1.1f * hpFrac, 0.06f, 0.03f),
                                materialInstance = redGlowMat,
                                position = pos + Float3(0f, 0.78f, 0f),
                                rotation = rot
                            )
                        }

                        EntityKind.PRACTICE_TARGET -> {
                            val outerMat = if (isLocked) redGlowMat else cyanGlowMat
                            TorusNode(
                                majorRadius = 0.34f,
                                minorRadius = 0.028f,
                                materialInstance = outerMat,
                                position = pos,
                                rotation = rot
                            )
                            TorusNode(
                                majorRadius = 0.21f,
                                minorRadius = 0.025f,
                                materialInstance = blueGlowMat,
                                position = pos,
                                rotation = rot
                            )
                            SphereNode(
                                radius = 0.10f,
                                materialInstance = redGlowMat,
                                position = pos
                            )
                        }

                        EntityKind.BOMB_UNIT -> {
                            // Temporary floating fallback bomb before a horizontal plane anchor locks in
                            renderBombGeometry(
                                pos = pos,
                                hullMat = hullDarkMat,
                                accentMat = if (uiState.isBombTargeted) greenGlowMat else redGlowMat,
                                defuseProgress = uiState.bombDefuseProgress,
                                animSec = lastFrameTimeSec
                            )
                        }
                    }
                }

                // True 3D Laser Beam Tracer inside world coordinates (local to ArenaOriginAnchor)
                val beam = uiState.lastSpatialBeam
                if (beam != null && uiState.tracerAlpha > 0.05f) {
                    val startLocal = beam.startWorld - originPos
                    val endLocal = beam.endWorld - originPos
                    LineNode(
                        start = Float3(startLocal.x, startLocal.y, startLocal.z),
                        end = Float3(endLocal.x, endLocal.y, endLocal.z),
                        materialInstance = beamMat
                    )
                }
            }
        }

        // Dedicated real-surface AnchorNode for Bomb Defusal mode
        val currentBombAnchor = bombAnchor
        if (uiState.mode == GameMode.BOMB_DEFUSAL && currentBombAnchor != null) {
            AnchorNode(anchor = currentBombAnchor) {
                renderBombGeometry(
                    pos = Float3(0f, 0.12f, 0f),
                    hullMat = hullDarkMat,
                    accentMat = if (uiState.isBombTargeted) greenGlowMat else redGlowMat,
                    defuseProgress = uiState.bombDefuseProgress,
                    animSec = lastFrameTimeSec
                )
            }
        }
    }
}

@Composable
private fun io.github.sceneview.NodeScope.renderBombGeometry(
    pos: Float3,
    hullMat: com.google.android.filament.MaterialInstance,
    accentMat: com.google.android.filament.MaterialInstance,
    defuseProgress: Float,
    animSec: Float
) {
    CubeNode(
        size = Float3(0.42f, 0.22f, 0.30f),
        materialInstance = hullMat,
        position = pos
    )
    CylinderNode(
        radius = 0.025f,
        height = 0.26f,
        materialInstance = accentMat,
        position = pos + Float3(0.12f, 0.20f, 0f)
    )
    SphereNode(
        radius = 0.075f,
        materialInstance = accentMat,
        position = pos + Float3(0f, 0.15f, 0f)
    )
    TorusNode(
        majorRadius = 0.34f + (if (defuseProgress > 0f) 0.04f else kotlin.math.sin(animSec * 4f) * 0.02f),
        minorRadius = 0.02f,
        materialInstance = accentMat,
        position = pos,
        rotation = Float3(90f, 0f, 0f)
    )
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
