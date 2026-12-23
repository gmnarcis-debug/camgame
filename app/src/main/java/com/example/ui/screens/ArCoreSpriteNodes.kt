package com.example.ui.screens

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import com.example.game.BattleEntity
import com.example.game.EntityKind
import com.google.android.filament.Engine
import com.google.android.filament.MaterialInstance
import com.google.android.filament.Texture
import dev.romainguy.kotlin.math.Float3
import io.github.sceneview.NodeScope
import io.github.sceneview.loaders.MaterialLoader
import io.github.sceneview.texture.ImageTexture
import kotlin.math.sin

/**
 * Cached Filament RGBA transparent textures + MaterialInstances for the user's
 * real cutout character sprites in ARCORE_3D mode.
 */
class ArCharacterSprites(
    val materials: Map<CharacterSpriteKey, MaterialInstance>,
    private val textures: List<Texture>
) {
    fun materialFor(key: CharacterSpriteKey): MaterialInstance? = materials[key]

    fun release(engine: Engine, materialLoader: MaterialLoader) {
        materials.values.forEach { mat ->
            try {
                materialLoader.destroyMaterialInstance(mat)
            } catch (_: Exception) {
            }
        }
        textures.forEach { tex ->
            try {
                engine.destroyTexture(tex)
            } catch (_: Exception) {
            }
        }
    }
}

@Composable
fun rememberArCharacterSprites(
    engine: Engine,
    materialLoader: MaterialLoader
): ArCharacterSprites {
    val context = LocalContext.current
    val bundle = remember(context, engine, materialLoader) {
        val matMap = mutableMapOf<CharacterSpriteKey, MaterialInstance>()
        val texList = mutableListOf<Texture>()
        for (key in CharacterSpriteKey.entries) {
            try {
                val texture = ImageTexture.Builder()
                    .bitmap(context, key.resId)
                    .build(engine)
                val mat = materialLoader.createTextureInstance(
                    texture = texture,
                    isOpaque = false,
                    metallic = 0.05f,
                    roughness = 0.85f,
                    reflectance = 0.12f
                )
                texList.add(texture)
                matMap[key] = mat
            } catch (_: Exception) {
                // Safe fallback to procedural 3D meshes if texture creation fails
            }
        }
        ArCharacterSprites(matMap, texList)
    }

    DisposableEffect(bundle, engine, materialLoader) {
        onDispose {
            bundle.release(engine, materialLoader)
        }
    }
    return bundle
}

/**
 * Renders the user's real cutout character sprite in 3D AR space as a transparent
 * textured billboard facing the camera, framed by tactical combat VFX (lock ring,
 * hit flash pulse, stun wobble, shield aura, boss phase rings, and 3D HP bar).
 */
@Composable
fun NodeScope.renderEnemySprite3D(
    entity: BattleEntity,
    pos: Float3,
    faceYawDeg: Float,
    isLocked: Boolean,
    mats: ArMaterials,
    sprites: ArCharacterSprites,
    animSec: Float
) {
    val key = CharacterSpriteKey.forEntity(entity)
    val spriteMat = sprites.materialFor(key)
    if (spriteMat == null) {
        // Guaranteed fallback to existing procedural 3D geometry
        when (entity.kind) {
            EntityKind.SCOUT_DRONE -> renderScoutDrone3D(entity, pos, faceYawDeg, isLocked, mats, animSec)
            EntityKind.HEAVY_DRONE -> renderHeavyDrone3D(entity, pos, faceYawDeg, isLocked, mats, animSec)
            EntityKind.BOSS_OVERLORD -> renderBossOverlord3D(entity, pos, faceYawDeg, isLocked, mats, animSec)
            else -> Unit
        }
        return
    }

    val flash = entity.hitFlashMs > 0L
    val stunned = entity.stunRemainingMs > 0L
    val isFlying = key == CharacterSpriteKey.SCOUT_DRONE ||
        key == CharacterSpriteKey.MINE_ORB ||
        key == CharacterSpriteKey.HEAVY_DRONE
    val isBoss = entity.kind == EntityKind.BOSS_OVERLORD

    val hoverY = if (isFlying) sin(animSec * 3.2f + entity.bobPhase) * 0.055f else 0f
    val worldPos = pos + Float3(0f, hoverY, 0f)
    val worldH = key.worldHeightMeters
    val worldW = worldH * key.aspectRatio

    val wobbleRoll = if (stunned) sin(animSec * 24f) * 9f else if (isFlying) sin(animSec * 2.4f + entity.bobPhase) * 4.5f else 0f
    val hitScale = if (flash) 1.07f else 1.0f
    val rot = Float3(entity.damageTiltDeg * 0.4f, faceYawDeg, wobbleRoll)

    // Real transparent RGBA sprite plane facing the player
    PlaneNode(
        size = Float3(worldW * hitScale, worldH * hitScale, 0f),
        normal = Float3(0f, 0f, 1f),
        materialInstance = spriteMat,
        position = worldPos,
        rotation = rot
    )

    // Hit-flash glow ring when struck by laser/grenade
    if (flash) {
        TorusNode(
            majorRadius = (worldH * 0.56f),
            minorRadius = 0.022f,
            majorSegments = 20,
            minorSegments = 8,
            materialInstance = mats.whiteHot,
            position = worldPos,
            rotation = Float3(90f, faceYawDeg, 0f)
        )
    }

    // Lock-on tactical ring around targeted enemy
    if (isLocked) {
        TorusNode(
            majorRadius = (maxOf(worldW, worldH) * 0.54f),
            minorRadius = 0.016f,
            majorSegments = 24,
            minorSegments = 8,
            materialInstance = mats.redGlow,
            position = worldPos,
            rotation = Float3(90f, faceYawDeg, animSec * 60f)
        )
    }

    // Energy shield ring for shielded heavy enemies
    if (!isBoss && entity.shield > 0) {
        TorusNode(
            majorRadius = maxOf(worldW, worldH) * 0.58f,
            minorRadius = 0.014f,
            majorSegments = 24,
            minorSegments = 8,
            materialInstance = mats.cyanGlow,
            position = worldPos,
            rotation = Float3(90f, faceYawDeg, -animSec * 40f)
        )
    }

    // Multi-phase boss ground & orbital rings
    if (isBoss) {
        val phaseMat = when {
            stunned -> mats.amberGlow
            entity.bossPhase >= 3 -> mats.redGlow
            entity.bossPhase == 2 -> mats.orangeFire
            else -> mats.cyanGlow
        }
        TorusNode(
            majorRadius = worldW * 0.62f,
            minorRadius = 0.024f,
            majorSegments = 28,
            minorSegments = 8,
            materialInstance = phaseMat,
            position = worldPos + Float3(0f, -worldH * 0.46f, 0f),
            rotation = Float3(0f, animSec * 55f, 0f)
        )
        if (entity.bossPhase >= 2) {
            TorusNode(
                majorRadius = worldW * 0.56f,
                minorRadius = 0.018f,
                majorSegments = 28,
                minorSegments = 8,
                materialInstance = mats.orangeFire,
                position = worldPos,
                rotation = Float3(72f, animSec * -85f, 20f)
            )
        }
    }

    // Floating 3D HP & Shield bar above sprite head
    val barWidth = when {
        isBoss -> 1.15f
        entity.kind == EntityKind.HEAVY_DRONE -> 0.72f
        else -> 0.56f
    }
    renderHealthBar3D(
        pos = worldPos + Float3(0f, worldH * 0.58f + 0.08f, 0f),
        faceYawDeg = faceYawDeg,
        width = barWidth,
        entity = entity,
        mats = mats
    )
}
