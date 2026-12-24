package com.example.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.model.ArmoryCatalog
import com.example.model.AttachmentSlot
import com.example.model.DifficultyLevel
import com.example.model.WeaponId
import com.example.model.WeaponLoadout
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.playerDataStore: DataStore<Preferences> by preferencesDataStore(name = "redline_player_prefs")

data class PlayerState(
    val callsign: String = "تکاور خط قرمز",
    val xp: Int = 120,
    val coins: Int = 350,
    val primaryWeapon: WeaponId = WeaponId.AR47_WAVE,
    val secondaryWeapon: WeaponId = WeaponId.PX1_PISTOL,
    val unlockedWeapons: Set<String> = setOf(WeaponId.PX1_PISTOL.id, WeaponId.AR47_WAVE.id),
    val unlockedParts: Set<String> = ArmoryCatalog.starterPartIds,
    val weaponLoadouts: Map<WeaponId, WeaponLoadout> = emptyMap(),
    val unlockedBadges: Set<String> = setOf("badge_rookie"),
    val activeBadgeId: String = "badge_rookie",
    val tagCardAccentHex: Long = 0xFF00E5FF,
    val soundEnabled: Boolean = true,
    val hapticsEnabled: Boolean = true,
    val aimSensitivity: Float = 1.0f,
    val evenFooting: Boolean = false,
    val safetyAccepted: Boolean = false,
    val supplyDropsOpened: Int = 0,
    val difficulty: DifficultyLevel = DifficultyLevel.NORMAL,
    val lowEffectsMode: Boolean = false
) {
    fun loadoutFor(weapon: WeaponId): WeaponLoadout = weaponLoadouts[weapon] ?: WeaponLoadout()
}

class PlayerPreferencesRepository(private val context: Context) {

    private object Keys {
        val CALLSIGN = stringPreferencesKey("callsign")
        val XP = intPreferencesKey("xp")
        val COINS = intPreferencesKey("coins")
        val PRIMARY_WEAPON = stringPreferencesKey("primary_weapon")
        val SECONDARY_WEAPON = stringPreferencesKey("secondary_weapon")
        val UNLOCKED_WEAPONS = stringSetPreferencesKey("unlocked_weapons")
        val UNLOCKED_PARTS = stringSetPreferencesKey("unlocked_parts")
        val UNLOCKED_BADGES = stringSetPreferencesKey("unlocked_badges")
        val ACTIVE_BADGE = stringPreferencesKey("active_badge")
        val TAG_CARD_COLOR = stringPreferencesKey("tag_card_color")
        val SOUND_ENABLED = booleanPreferencesKey("sound_enabled")
        val HAPTICS_ENABLED = booleanPreferencesKey("haptics_enabled")
        val AIM_SENSITIVITY = floatPreferencesKey("aim_sensitivity")
        val EVEN_FOOTING = booleanPreferencesKey("even_footing")
        val SAFETY_ACCEPTED = booleanPreferencesKey("safety_accepted")
        val DROPS_OPENED = intPreferencesKey("drops_opened")
        val DIFFICULTY = stringPreferencesKey("difficulty_level")
        val LOW_EFFECTS = booleanPreferencesKey("low_effects_mode")
        fun weaponLoadoutKey(weapon: WeaponId) = stringPreferencesKey("loadout_${weapon.id}")
    }

    val playerState: Flow<PlayerState> = context.playerDataStore.data.map { prefs ->
        val loadouts = WeaponId.entries.associateWith { weapon ->
            WeaponLoadout.decode(prefs[Keys.weaponLoadoutKey(weapon)])
        }
        val primary = WeaponId.fromId(prefs[Keys.PRIMARY_WEAPON] ?: WeaponId.AR47_WAVE.id)
        val secondary = WeaponId.fromId(prefs[Keys.SECONDARY_WEAPON] ?: WeaponId.PX1_PISTOL.id)
        val accentHex = prefs[Keys.TAG_CARD_COLOR]?.toLongOrNull(16) ?: 0xFF00E5FF
        PlayerState(
            callsign = prefs[Keys.CALLSIGN] ?: "تکاور خط قرمز",
            xp = prefs[Keys.XP] ?: 120,
            coins = prefs[Keys.COINS] ?: 350,
            primaryWeapon = primary,
            secondaryWeapon = secondary,
            unlockedWeapons = prefs[Keys.UNLOCKED_WEAPONS] ?: setOf(WeaponId.PX1_PISTOL.id, WeaponId.AR47_WAVE.id),
            unlockedParts = (prefs[Keys.UNLOCKED_PARTS] ?: emptySet()) + ArmoryCatalog.starterPartIds,
            weaponLoadouts = loadouts,
            unlockedBadges = (prefs[Keys.UNLOCKED_BADGES] ?: emptySet()) + "badge_rookie",
            activeBadgeId = prefs[Keys.ACTIVE_BADGE] ?: "badge_rookie",
            tagCardAccentHex = accentHex,
            soundEnabled = prefs[Keys.SOUND_ENABLED] ?: true,
            hapticsEnabled = prefs[Keys.HAPTICS_ENABLED] ?: true,
            aimSensitivity = prefs[Keys.AIM_SENSITIVITY] ?: 1.0f,
            evenFooting = prefs[Keys.EVEN_FOOTING] ?: false,
            safetyAccepted = prefs[Keys.SAFETY_ACCEPTED] ?: false,
            supplyDropsOpened = prefs[Keys.DROPS_OPENED] ?: 0,
            difficulty = DifficultyLevel.fromId(prefs[Keys.DIFFICULTY]),
            lowEffectsMode = prefs[Keys.LOW_EFFECTS] ?: false
        )
    }

    suspend fun setCallsign(name: String) {
        val cleaned = name.trim().take(20).ifEmpty { "تکاور خط قرمز" }
        context.playerDataStore.edit { it[Keys.CALLSIGN] = cleaned }
    }

    suspend fun setEvenFooting(enabled: Boolean) {
        context.playerDataStore.edit { it[Keys.EVEN_FOOTING] = enabled }
    }

    suspend fun setSoundEnabled(enabled: Boolean) {
        context.playerDataStore.edit { it[Keys.SOUND_ENABLED] = enabled }
    }

    suspend fun setHapticsEnabled(enabled: Boolean) {
        context.playerDataStore.edit { it[Keys.HAPTICS_ENABLED] = enabled }
    }

    suspend fun setAimSensitivity(value: Float) {
        context.playerDataStore.edit { it[Keys.AIM_SENSITIVITY] = value.coerceIn(0.6f, 1.8f) }
    }

    suspend fun acceptSafety() {
        context.playerDataStore.edit { it[Keys.SAFETY_ACCEPTED] = true }
    }

    suspend fun setDifficulty(level: DifficultyLevel) {
        context.playerDataStore.edit { it[Keys.DIFFICULTY] = level.id }
    }

    suspend fun setLowEffectsMode(enabled: Boolean) {
        context.playerDataStore.edit { it[Keys.LOW_EFFECTS] = enabled }
    }

    suspend fun setActiveBadge(badgeId: String) {
        context.playerDataStore.edit { it[Keys.ACTIVE_BADGE] = badgeId }
    }

    suspend fun setTagCardAccent(colorHex: Long) {
        context.playerDataStore.edit { it[Keys.TAG_CARD_COLOR] = colorHex.toString(16) }
    }

    suspend fun equipPrimaryWeapon(weapon: WeaponId) {
        context.playerDataStore.edit { it[Keys.PRIMARY_WEAPON] = weapon.id }
    }

    suspend fun equipSecondaryWeapon(weapon: WeaponId) {
        context.playerDataStore.edit { it[Keys.SECONDARY_WEAPON] = weapon.id }
    }

    suspend fun unlockWeapon(weapon: WeaponId): Boolean {
        var success = false
        context.playerDataStore.edit { prefs ->
            val currentCoins = prefs[Keys.COINS] ?: 350
            val unlocked = prefs[Keys.UNLOCKED_WEAPONS] ?: setOf(WeaponId.PX1_PISTOL.id, WeaponId.AR47_WAVE.id)
            if (weapon.id in unlocked) {
                success = true
            } else if (currentCoins >= weapon.unlockCost) {
                prefs[Keys.COINS] = currentCoins - weapon.unlockCost
                prefs[Keys.UNLOCKED_WEAPONS] = unlocked + weapon.id
                success = true
            }
        }
        return success
    }

    suspend fun equipPart(weapon: WeaponId, slot: AttachmentSlot, partId: String) {
        context.playerDataStore.edit { prefs ->
            val current = WeaponLoadout.decode(prefs[Keys.weaponLoadoutKey(weapon)])
            prefs[Keys.weaponLoadoutKey(weapon)] = current.withPart(slot, partId).encode()
        }
    }

    suspend fun addRewards(xpEarned: Int, coinsEarned: Int, unlockBadgeId: String? = null) {
        context.playerDataStore.edit { prefs ->
            prefs[Keys.XP] = (prefs[Keys.XP] ?: 120) + xpEarned.coerceAtLeast(0)
            prefs[Keys.COINS] = (prefs[Keys.COINS] ?: 350) + coinsEarned.coerceAtLeast(0)
            if (unlockBadgeId != null) {
                val badges = (prefs[Keys.UNLOCKED_BADGES] ?: emptySet()) + "badge_rookie"
                prefs[Keys.UNLOCKED_BADGES] = badges + unlockBadgeId
            }
        }
    }

    suspend fun spendCoinsForDrop(
        cost: Int,
        unlockedPartId: String? = null,
        unlockedBadgeId: String? = null,
        bonusCoins: Int = 0
    ): Boolean {
        var ok = false
        context.playerDataStore.edit { prefs ->
            val currentCoins = prefs[Keys.COINS] ?: 350
            if (currentCoins >= cost) {
                prefs[Keys.COINS] = currentCoins - cost + bonusCoins
                prefs[Keys.DROPS_OPENED] = (prefs[Keys.DROPS_OPENED] ?: 0) + 1
                if (unlockedPartId != null) {
                    val existing = (prefs[Keys.UNLOCKED_PARTS] ?: emptySet()) + ArmoryCatalog.starterPartIds
                    prefs[Keys.UNLOCKED_PARTS] = existing + unlockedPartId
                }
                if (unlockedBadgeId != null) {
                    val existing = (prefs[Keys.UNLOCKED_BADGES] ?: emptySet()) + "badge_rookie"
                    prefs[Keys.UNLOCKED_BADGES] = existing + unlockedBadgeId
                }
                ok = true
            }
        }
        return ok
    }
}
