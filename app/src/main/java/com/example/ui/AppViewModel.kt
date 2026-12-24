package com.example.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.AppDatabase
import com.example.data.MatchRecord
import com.example.data.PlayerPreferencesRepository
import com.example.data.PlayerState
import com.example.game.SoundAndHaptics
import com.example.model.ArmoryCatalog
import com.example.model.AttachmentSlot
import com.example.model.BadgeCatalog
import com.example.model.GameMode
import com.example.model.SupplyDropResult
import com.example.model.WeaponId
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlin.random.Random

data class CareerStats(
    val totalEliminations: Int = 0,
    val totalHeadshots: Int = 0,
    val bestWave: Int = 0,
    val bombsDefused: Int = 0,
    val avgAccuracy: Int = 0,
    val droneHighScore: Int = 0,
    val bombHighScore: Int = 0,
    val practiceHighScore: Int = 0
)

class AppViewModel(application: Application) : AndroidViewModel(application) {
    private val prefsRepo = PlayerPreferencesRepository(application)
    private val dao = AppDatabase.getInstance(application).matchRecordDao()
    val soundAndHaptics = SoundAndHaptics(application)

    val playerState: StateFlow<PlayerState> = prefsRepo.playerState.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = PlayerState()
    )

    val recentMatches: StateFlow<List<MatchRecord>> = dao.observeRecent().stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = emptyList()
    )

    val careerStats: StateFlow<CareerStats> = combine(
        dao.observeTotalEliminations(),
        dao.observeTotalHeadshots(),
        dao.observeBestWave(),
        dao.observeBombsDefused(),
        dao.observeAvgAccuracy(),
        dao.observeHighScore(GameMode.DRONE_WAVES.id),
        dao.observeHighScore(GameMode.BOMB_DEFUSAL.id),
        dao.observeHighScore(GameMode.PRACTICE_RANGE.id)
    ) { values: Array<Int> ->
        CareerStats(
            totalEliminations = values[0],
            totalHeadshots = values[1],
            bestWave = values[2],
            bombsDefused = values[3],
            avgAccuracy = values[4],
            droneHighScore = values[5],
            bombHighScore = values[6],
            practiceHighScore = values[7]
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = CareerStats()
    )

    private val _selectedMode = MutableStateFlow(GameMode.DRONE_WAVES)
    val selectedMode: StateFlow<GameMode> = _selectedMode.asStateFlow()

    private val _lastDropResult = MutableStateFlow<SupplyDropResult?>(null)
    val lastDropResult: StateFlow<SupplyDropResult?> = _lastDropResult.asStateFlow()

    private val _toastMessage = MutableStateFlow<String?>(null)
    val toastMessage: StateFlow<String?> = _toastMessage.asStateFlow()

    init {
        viewModelScope.launch {
            playerState.collect { state ->
                soundAndHaptics.soundEnabled = state.soundEnabled
                soundAndHaptics.hapticsEnabled = state.hapticsEnabled
            }
        }
    }

    fun selectMode(mode: GameMode) {
        _selectedMode.value = mode
    }

    fun consumeToast() {
        _toastMessage.value = null
    }

    fun clearDropResult() {
        _lastDropResult.value = null
    }

    fun setEvenFooting(enabled: Boolean) {
        viewModelScope.launch { prefsRepo.setEvenFooting(enabled) }
    }

    fun setSoundEnabled(enabled: Boolean) {
        viewModelScope.launch { prefsRepo.setSoundEnabled(enabled) }
    }

    fun setHapticsEnabled(enabled: Boolean) {
        viewModelScope.launch { prefsRepo.setHapticsEnabled(enabled) }
    }

    fun setAimSensitivity(value: Float) {
        viewModelScope.launch { prefsRepo.setAimSensitivity(value) }
    }

    fun acceptSafety() {
        viewModelScope.launch { prefsRepo.acceptSafety() }
    }

    fun setCallsign(name: String) {
        viewModelScope.launch {
            prefsRepo.setCallsign(name)
            _toastMessage.value = "نام نمایشی کارت تگ ذخیره شد"
        }
    }

    fun setActiveBadge(badgeId: String) {
        viewModelScope.launch { prefsRepo.setActiveBadge(badgeId) }
    }

    fun setTagCardAccent(colorHex: Long) {
        viewModelScope.launch { prefsRepo.setTagCardAccent(colorHex) }
    }

    fun equipWeaponAsPrimary(weapon: WeaponId) {
        viewModelScope.launch {
            val state = playerState.value
            if (weapon.id in state.unlockedWeapons) {
                prefsRepo.equipPrimaryWeapon(weapon)
                _toastMessage.value = "${weapon.titleFa} به عنوان سلاح اصلی انتخاب شد"
            }
        }
    }

    fun equipWeaponAsSecondary(weapon: WeaponId) {
        if (!weapon.isSecondaryEligible) return
        viewModelScope.launch {
            val state = playerState.value
            if (weapon.id in state.unlockedWeapons) {
                prefsRepo.equipSecondaryWeapon(weapon)
                _toastMessage.value = "${weapon.titleFa} به عنوان سلاح فرعی انتخاب شد"
            }
        }
    }

    fun unlockWeapon(weapon: WeaponId) {
        viewModelScope.launch {
            val ok = prefsRepo.unlockWeapon(weapon)
            if (ok) {
                soundAndHaptics.playDropOpen()
                _toastMessage.value = "سلاح ${weapon.titleFa} آزاد شد!"
            } else {
                _toastMessage.value = "سکه کافی برای آزادسازی این سلاح ندارید"
            }
        }
    }

    fun equipPart(weapon: WeaponId, slot: AttachmentSlot, partId: String) {
        viewModelScope.launch {
            val state = playerState.value
            if (partId in state.unlockedParts) {
                prefsRepo.equipPart(weapon, slot, partId)
            } else {
                _toastMessage.value = "این قطعه را از صندوق تجهیزات آزاد کنید"
            }
        }
    }

    private var dropInFlight = false

    fun openSupplyDrop(cost: Int = 150) {
        if (dropInFlight) return
        dropInFlight = true
        val job = viewModelScope.launch {
            val state = playerState.value
            if (state.coins < cost) {
                _toastMessage.value = "سکه کافی نیست! با بازی کردن سکه جمع‌آوری کنید."
                return@launch
            }
            val lockedParts = ArmoryCatalog.allParts.filter { it.id !in state.unlockedParts }
            val lockedBadges = BadgeCatalog.all.filter { it.id !in state.unlockedBadges }

            val roll = Random.nextFloat()
            when {
                lockedParts.isNotEmpty() && (roll < 0.72f || lockedBadges.isEmpty()) -> {
                    val chosen = lockedParts.random()
                    val ok = prefsRepo.spendCoinsForDrop(cost = cost, unlockedPartId = chosen.id)
                    if (ok) {
                        soundAndHaptics.playDropOpen()
                        _lastDropResult.value = SupplyDropResult.UnlockedPart(chosen)
                    }
                }
                lockedBadges.isNotEmpty() -> {
                    val badge = lockedBadges.random()
                    val ok = prefsRepo.spendCoinsForDrop(cost = cost, unlockedBadgeId = badge.id)
                    if (ok) {
                        soundAndHaptics.playDropOpen()
                        _lastDropResult.value = SupplyDropResult.UnlockedBadge(badge)
                    }
                }
                else -> {
                    val bonus = Random.nextInt(160, 290)
                    val ok = prefsRepo.spendCoinsForDrop(cost = cost, bonusCoins = bonus)
                    if (ok) {
                        soundAndHaptics.playDropOpen()
                        _lastDropResult.value = SupplyDropResult.BonusCoins(
                            amount = bonus,
                            noteFa = "تمام قطعات آزاد هستند! پاداش نقدی جایگزین شد."
                        )
                    }
                }
            }
        }
        job.invokeOnCompletion { dropInFlight = false }
    }

    fun recordBattleResult(
        mode: GameMode,
        score: Int,
        eliminations: Int,
        headshots: Int,
        accuracyPercent: Int,
        waveReached: Int,
        victory: Boolean,
        evenFooting: Boolean,
        weaponCode: String,
        xpEarned: Int,
        coinsEarned: Int
    ) {
        viewModelScope.launch {
            dao.insert(
                MatchRecord(
                    modeId = mode.id,
                    score = score,
                    eliminations = eliminations,
                    headshots = headshots,
                    accuracyPercent = accuracyPercent,
                    waveReached = waveReached,
                    victory = victory,
                    evenFooting = evenFooting,
                    weaponCode = weaponCode,
                    playedAtMillis = System.currentTimeMillis()
                )
            )
            val unlockBadge = when {
                mode == GameMode.BOMB_DEFUSAL && victory -> "badge_defuser"
                headshots >= 6 -> "badge_sniper"
                waveReached >= 3 -> "badge_hunter"
                else -> null
            }
            prefsRepo.addRewards(xpEarned, coinsEarned, unlockBadge)
        }
    }
}
