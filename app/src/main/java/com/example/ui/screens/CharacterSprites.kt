package com.example.ui.screens

import androidx.annotation.DrawableRes
import com.example.R
import com.example.game.BattleEntity
import com.example.game.EntityKind

/**
 * Shared deterministic mapping between combat entities and the user-provided
 * transparent character sprites extracted into `app/src/main/res/drawable/`.
 *
 * Ensures ARCORE_3D, CAMERAX_3DOF, and VIRTUAL_ARENA all display the exact
 * same character lineup consistently without altering BattleEngine rules.
 */
enum class CharacterSpriteKey(
    @DrawableRes val resId: Int,
    val aspectRatio: Float, // width / height
    val worldHeightMeters: Float
) {
    SCOUT_DRONE(
        resId = R.drawable.char_scout_drone,
        aspectRatio = 440f / 201f,
        worldHeightMeters = 0.44f
    ),
    MINE_ORB(
        resId = R.drawable.char_mine_orb,
        aspectRatio = 357f / 250f,
        worldHeightMeters = 0.46f
    ),
    ROBO_DOG(
        resId = R.drawable.char_robo_dog,
        aspectRatio = 376f / 381f,
        worldHeightMeters = 0.56f
    ),
    HEAVY_DRONE(
        resId = R.drawable.char_heavy_drone,
        aspectRatio = 384f / 290f,
        worldHeightMeters = 0.62f
    ),
    SHIELD_SOLDIER(
        resId = R.drawable.char_shield_soldier,
        aspectRatio = 356f / 442f,
        worldHeightMeters = 0.78f
    ),
    TURRET(
        resId = R.drawable.char_turret,
        aspectRatio = 384f / 397f,
        worldHeightMeters = 0.72f
    ),
    BOSS_MECH(
        resId = R.drawable.char_boss_mech,
        aspectRatio = 493f / 453f,
        worldHeightMeters = 1.18f
    );

    companion object {
        fun forEntity(entity: BattleEntity): CharacterSpriteKey {
            val slot = ((entity.id % 3L) + 3L) % 3L
            return when (entity.kind) {
                EntityKind.SCOUT_DRONE -> when (slot) {
                    0L -> SCOUT_DRONE
                    1L -> MINE_ORB
                    else -> ROBO_DOG
                }
                EntityKind.HEAVY_DRONE -> when (slot) {
                    0L -> HEAVY_DRONE
                    1L -> SHIELD_SOLDIER
                    else -> TURRET
                }
                EntityKind.BOSS_OVERLORD -> BOSS_MECH
                else -> SCOUT_DRONE
            }
        }
    }
}
