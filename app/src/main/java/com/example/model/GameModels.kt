package com.example.model

import androidx.compose.ui.graphics.Color
import com.example.ui.theme.ElectricBlue
import com.example.ui.theme.NeonAmber
import com.example.ui.theme.NeonCyan
import com.example.ui.theme.NeonGreen
import com.example.ui.theme.NeonPurple
import com.example.ui.theme.TacticalRed

enum class GameMode(
    val id: String,
    val titleFa: String,
    val subtitleFa: String,
    val accentColor: Color
) {
    DRONE_WAVES(
        id = "drone_waves",
        titleFa = "امواج پهپاد و باس",
        subtitleFa = "نبرد بقا با پهپادهای هوشمند و فرمانده زرهی",
        accentColor = NeonCyan
    ),
    BOMB_DEFUSAL(
        id = "bomb_defusal",
        titleFa = "خنثی‌سازی بمب",
        subtitleFa = "ردیابی بمب سایبری، حذف نگهبانان و خنثی‌سازی",
        accentColor = TacticalRed
    ),
    PRACTICE_RANGE(
        id = "practice_range",
        titleFa = "تمرین هدف‌گیری",
        subtitleFa = "ارتقای سرعت واکنش، دقت و هدشات در ۶۰ ثانیه",
        accentColor = ElectricBlue
    );

    companion object {
        fun fromId(id: String): GameMode = entries.firstOrNull { it.id == id } ?: DRONE_WAVES
    }
}

/**
 * Single centralized configuration for all three game difficulty tiers.
 * Controls real enemy HP, shield, movement speed, attack frequency, damage,
 * mission timers, boss reinforcement, and XP/coin reward multipliers.
 */
enum class DifficultyLevel(
    val id: String,
    val titleFa: String,
    val descFa: String,
    val rewardLabelFa: String,
    val accentColor: Color,
    val enemyHpMult: Float,
    val enemyShieldMult: Float,
    val enemySpeedMult: Float,
    val enemyDamageMult: Float,
    val attackCooldownMult: Float,
    val bombTimerSec: Int,
    val practiceTimeSec: Int,
    val bossPhaseShieldBonus: Int,
    val extraHardScouts: Int,
    val rewardMult: Float
) {
    EASY(
        id = "easy",
        titleFa = "مبتدی",
        descFa = "آرام • مناسب یادگیری",
        rewardLabelFa = "×۰.۸۵ پاداش",
        accentColor = NeonGreen,
        enemyHpMult = 0.72f,
        enemyShieldMult = 0.55f,
        enemySpeedMult = 0.72f,
        enemyDamageMult = 0.65f,
        attackCooldownMult = 1.45f,
        bombTimerSec = 75,
        practiceTimeSec = 75,
        bossPhaseShieldBonus = 30,
        extraHardScouts = 0,
        rewardMult = 0.85f
    ),
    NORMAL(
        id = "normal",
        titleFa = "معمولی",
        descFa = "متعادل و استاندارد",
        rewardLabelFa = "×۱ پاداش",
        accentColor = NeonCyan,
        enemyHpMult = 1.0f,
        enemyShieldMult = 1.0f,
        enemySpeedMult = 1.0f,
        enemyDamageMult = 1.0f,
        attackCooldownMult = 1.0f,
        bombTimerSec = 55,
        practiceTimeSec = 60,
        bossPhaseShieldBonus = 70,
        extraHardScouts = 0,
        rewardMult = 1.0f
    ),
    HARD(
        id = "hard",
        titleFa = "حرفه‌ای",
        descFa = "سریع • باس سنگین‌تر",
        rewardLabelFa = "×۱.۴۵ پاداش",
        accentColor = TacticalRed,
        enemyHpMult = 1.40f,
        enemyShieldMult = 1.45f,
        enemySpeedMult = 1.32f,
        enemyDamageMult = 1.40f,
        attackCooldownMult = 0.72f,
        bombTimerSec = 42,
        practiceTimeSec = 50,
        bossPhaseShieldBonus = 115,
        extraHardScouts = 1,
        rewardMult = 1.45f
    );

    companion object {
        fun fromId(id: String?): DifficultyLevel =
            entries.firstOrNull { it.id == id } ?: NORMAL
    }
}

enum class WeaponCategory(val labelFa: String) {
    PISTOL("کلت تاکتیکی"),
    SMG("مسلسل سبک"),
    ASSAULT("رایفل تهاجمی"),
    SHOTGUN("شاتگان پالس"),
    LMG("تیربار سنگین"),
    LAUNCHER("لانچر انرژی")
}

enum class WeaponId(
    val id: String,
    val titleFa: String,
    val code: String,
    val category: WeaponCategory,
    val isSecondaryEligible: Boolean,
    val baseDamage: Int,
    val baseFireRateMs: Long,
    val baseMagSize: Int,
    val baseReloadMs: Long,
    val baseAccuracy: Int,
    val baseMobility: Int,
    val splashRadiusDeg: Float = 0f,
    val pelletCount: Int = 1,
    val unlockCost: Int = 0
) {
    PX1_PISTOL(
        id = "px1",
        titleFa = "کلت نئون",
        code = "P-X1",
        category = WeaponCategory.PISTOL,
        isSecondaryEligible = true,
        baseDamage = 26,
        baseFireRateMs = 240L,
        baseMagSize = 15,
        baseReloadMs = 1100L,
        baseAccuracy = 84,
        baseMobility = 95,
        unlockCost = 0
    ),
    SMG9_CYBER(
        id = "smg9",
        titleFa = "سایبر ۹",
        code = "SMG-9",
        category = WeaponCategory.SMG,
        isSecondaryEligible = true,
        baseDamage = 19,
        baseFireRateMs = 110L,
        baseMagSize = 32,
        baseReloadMs = 1450L,
        baseAccuracy = 72,
        baseMobility = 88,
        unlockCost = 180
    ),
    AR47_WAVE(
        id = "ar47",
        titleFa = "موج‌شکن",
        code = "AR-47",
        category = WeaponCategory.ASSAULT,
        isSecondaryEligible = false,
        baseDamage = 34,
        baseFireRateMs = 165L,
        baseMagSize = 28,
        baseReloadMs = 1700L,
        baseAccuracy = 82,
        baseMobility = 76,
        unlockCost = 0
    ),
    SG12_PULSE(
        id = "sg12",
        titleFa = "پالس ۱۲",
        code = "SG-12",
        category = WeaponCategory.SHOTGUN,
        isSecondaryEligible = false,
        baseDamage = 62,
        baseFireRateMs = 640L,
        baseMagSize = 8,
        baseReloadMs = 1900L,
        baseAccuracy = 64,
        baseMobility = 78,
        splashRadiusDeg = 5.5f,
        pelletCount = 5,
        unlockCost = 260
    ),
    LMG_MAMMOTH(
        id = "mammoth",
        titleFa = "ماموت",
        code = "LMG-X",
        category = WeaponCategory.LMG,
        isSecondaryEligible = false,
        baseDamage = 30,
        baseFireRateMs = 140L,
        baseMagSize = 65,
        baseReloadMs = 2600L,
        baseAccuracy = 68,
        baseMobility = 54,
        unlockCost = 420
    ),
    LAUNCHER_HAVOC(
        id = "havoc",
        titleFa = "هووک پلاسما",
        code = "RL-99",
        category = WeaponCategory.LAUNCHER,
        isSecondaryEligible = false,
        baseDamage = 135,
        baseFireRateMs = 1050L,
        baseMagSize = 4,
        baseReloadMs = 2500L,
        baseAccuracy = 78,
        baseMobility = 48,
        splashRadiusDeg = 16f,
        unlockCost = 600
    );

    companion object {
        fun fromId(id: String): WeaponId = entries.firstOrNull { it.id == id } ?: AR47_WAVE
    }
}

enum class AttachmentSlot(val labelFa: String) {
    OPTIC("دوربین"),
    EMITTER("دهانه"),
    GRIP("قبضه"),
    LASER("لیزر"),
    CELL("باتری")
}

data class GunPart(
    val id: String,
    val slot: AttachmentSlot,
    val nameFa: String,
    val descFa: String,
    val damageBonus: Int = 0,
    val accuracyBonus: Int = 0,
    val magBonus: Int = 0,
    val fireRateBonusMs: Long = 0L,
    val reloadBonusMs: Long = 0L,
    val mobilityBonus: Int = 0,
    val scopeZoom: Float = 1.0f,
    val beamColor: Color? = null,
    val isStarter: Boolean = false,
    val rarity: Rarity = Rarity.COMMON
)

enum class Rarity(val labelFa: String, val color: Color) {
    COMMON("معمولی", Color(0xFF90CAF9)),
    RARE("کمیاب", NeonCyan),
    EPIC("حماسی", NeonPurple),
    LEGENDARY("افسانه‌ای", NeonAmber)
}

object ArmoryCatalog {
    val allParts: List<GunPart> = listOf(
        // Optics
        GunPart("opt_iron", AttachmentSlot.OPTIC, "نشانه پایه", "دید باز و سریع", isStarter = true),
        GunPart("opt_reddot", AttachmentSlot.OPTIC, "رد‌دات سایبری", "دقت بهتر و بزرگ‌نمایی ۱.۳ برابر", accuracyBonus = 7, scopeZoom = 1.3f, rarity = Rarity.COMMON),
        GunPart("opt_holo", AttachmentSlot.OPTIC, "هولوگرافیک آبی", "قفل هدف پایدارتر ۱.۵ برابر", accuracyBonus = 11, mobilityBonus = -2, scopeZoom = 1.5f, rarity = Rarity.RARE),
        GunPart("opt_scope", AttachmentSlot.OPTIC, "اسکوپ خط قرمز", "بزرگ‌نمایی تاکتیکی ۲.۱ برابر", damageBonus = 6, accuracyBonus = 16, mobilityBonus = -6, scopeZoom = 2.1f, rarity = Rarity.EPIC),

        // Emitters
        GunPart("emit_std", AttachmentSlot.EMITTER, "نازل استاندارد", "پرتو متعادل کارخانه‌ای", isStarter = true),
        GunPart("emit_focus", AttachmentSlot.EMITTER, "متمرکزکننده یون", "آسیب و دقت بیشتر در فاصله دور", damageBonus = 8, accuracyBonus = 5, rarity = Rarity.RARE),
        GunPart("emit_twin", AttachmentSlot.EMITTER, "پالس دوگانه", "آهنگ آتش سریع‌تر", fireRateBonusMs = -25L, damageBonus = 5, rarity = Rarity.EPIC),
        GunPart("emit_overcharge", AttachmentSlot.EMITTER, "شارژ فوق‌سنگین", "حداکثر تخریب لیزری", damageBonus = 16, fireRateBonusMs = 20L, rarity = Rarity.LEGENDARY),

        // Grips
        GunPart("grip_std", AttachmentSlot.GRIP, "قبضه استاندارد", "کنترل معمولی سلاح", isStarter = true),
        GunPart("grip_angled", AttachmentSlot.GRIP, "قبضه زاویه‌دار", "تحرک و نشانه‌گیری چابک‌تر", mobilityBonus = 8, accuracyBonus = 3, rarity = Rarity.COMMON),
        GunPart("grip_tac", AttachmentSlot.GRIP, "قبضه ضدلگد", "پایداری بالا هنگام شلیک پیوسته", accuracyBonus = 10, reloadBonusMs = -120L, rarity = Rarity.RARE),
        GunPart("grip_carbon", AttachmentSlot.GRIP, "فیبر کربن نئون", "تعادل حرفه‌ای سرعت و دقت", accuracyBonus = 12, mobilityBonus = 10, reloadBonusMs = -200L, rarity = Rarity.EPIC),

        // Lasers (also controls visible beam & tracer color in AR!)
        GunPart("las_cyan", AttachmentSlot.LASER, "لیزر فیروزه‌ای", "پرتو نئونی استاندارد", beamColor = NeonCyan, isStarter = true),
        GunPart("las_blue", AttachmentSlot.LASER, "لیزر آبی الکتریک", "دقت بیشتر با پرتو آبی", accuracyBonus = 4, beamColor = ElectricBlue, rarity = Rarity.COMMON),
        GunPart("las_red", AttachmentSlot.LASER, "لیزر خط قرمز", "پرتو تهاجمی و آسیب بیشتر", damageBonus = 5, beamColor = TacticalRed, rarity = Rarity.RARE),
        GunPart("las_green", AttachmentSlot.LASER, "لیزر سبز تاکتیکی", "ردیابی سریع‌تر هدف", mobilityBonus = 6, beamColor = NeonGreen, rarity = Rarity.RARE),
        GunPart("las_purple", AttachmentSlot.LASER, "لیزر پلاسما بنفش", "پرتو کمیاب سایبرپانک", damageBonus = 7, accuracyBonus = 6, beamColor = NeonPurple, rarity = Rarity.LEGENDARY),

        // Power Cells
        GunPart("cell_std", AttachmentSlot.CELL, "سلول انرژی پایه", "ظرفیت استاندارد کارخانه", isStarter = true),
        GunPart("cell_fast", AttachmentSlot.CELL, "شارژ فوق‌سریع", "تعویض خشاب بسیار سریع‌تر", reloadBonusMs = -380L, rarity = Rarity.RARE),
        GunPart("cell_ext", AttachmentSlot.CELL, "باتری ظرفیت بالا", "افزایش قابل توجه مهمات خشاب", magBonus = 10, mobilityBonus = -3, rarity = Rarity.EPIC),
        GunPart("cell_quantum", AttachmentSlot.CELL, "هسته کوانتومی", "مهمات بیشتر و شارژ سریع‌تر", magBonus = 14, reloadBonusMs = -280L, damageBonus = 4, rarity = Rarity.LEGENDARY)
    )

    fun bySlot(slot: AttachmentSlot): List<GunPart> = allParts.filter { it.slot == slot }

    fun findPart(id: String?): GunPart? = allParts.firstOrNull { it.id == id }

    fun defaultPart(slot: AttachmentSlot): GunPart = allParts.first { it.slot == slot && it.isStarter }

    val starterPartIds: Set<String> = allParts.filter { it.isStarter }.map { it.id }.toSet()
}

data class WeaponLoadout(
    val opticId: String = "opt_iron",
    val emitterId: String = "emit_std",
    val gripId: String = "grip_std",
    val laserId: String = "las_cyan",
    val cellId: String = "cell_std"
) {
    fun getPartId(slot: AttachmentSlot): String = when (slot) {
        AttachmentSlot.OPTIC -> opticId
        AttachmentSlot.EMITTER -> emitterId
        AttachmentSlot.GRIP -> gripId
        AttachmentSlot.LASER -> laserId
        AttachmentSlot.CELL -> cellId
    }

    fun withPart(slot: AttachmentSlot, partId: String): WeaponLoadout = when (slot) {
        AttachmentSlot.OPTIC -> copy(opticId = partId)
        AttachmentSlot.EMITTER -> copy(emitterId = partId)
        AttachmentSlot.GRIP -> copy(gripId = partId)
        AttachmentSlot.LASER -> copy(laserId = partId)
        AttachmentSlot.CELL -> copy(cellId = partId)
    }

    fun encode(): String = "$opticId|$emitterId|$gripId|$laserId|$cellId"

    companion object {
        fun decode(raw: String?): WeaponLoadout {
            if (raw.isNullOrBlank()) return WeaponLoadout()
            val parts = raw.split("|")
            return WeaponLoadout(
                opticId = parts.getOrNull(0)?.takeIf { it.isNotBlank() } ?: "opt_iron",
                emitterId = parts.getOrNull(1)?.takeIf { it.isNotBlank() } ?: "emit_std",
                gripId = parts.getOrNull(2)?.takeIf { it.isNotBlank() } ?: "grip_std",
                laserId = parts.getOrNull(3)?.takeIf { it.isNotBlank() } ?: "las_cyan",
                cellId = parts.getOrNull(4)?.takeIf { it.isNotBlank() } ?: "cell_std"
            )
        }
    }
}

data class WeaponComputedStats(
    val weapon: WeaponId,
    val damage: Int,
    val fireRateMs: Long,
    val magSize: Int,
    val reloadMs: Long,
    val accuracy: Int,
    val mobility: Int,
    val scopeZoom: Float,
    val beamColor: Color
) {
    companion object {
        fun compute(
            weapon: WeaponId,
            loadout: WeaponLoadout,
            evenFooting: Boolean
        ): WeaponComputedStats {
            if (evenFooting) {
                return WeaponComputedStats(
                    weapon = weapon,
                    damage = weapon.baseDamage,
                    fireRateMs = weapon.baseFireRateMs,
                    magSize = weapon.baseMagSize,
                    reloadMs = weapon.baseReloadMs,
                    accuracy = weapon.baseAccuracy,
                    mobility = weapon.baseMobility,
                    scopeZoom = 1.25f,
                    beamColor = NeonCyan
                )
            }
            val equipped = AttachmentSlot.entries.mapNotNull { slot ->
                ArmoryCatalog.findPart(loadout.getPartId(slot)) ?: ArmoryCatalog.defaultPart(slot)
            }
            val dmg = (weapon.baseDamage + equipped.sumOf { it.damageBonus }).coerceAtLeast(10)
            val rate = (weapon.baseFireRateMs + equipped.sumOf { it.fireRateBonusMs }).coerceAtLeast(75L)
            val mag = (weapon.baseMagSize + equipped.sumOf { it.magBonus }).coerceAtLeast(3)
            val reload = (weapon.baseReloadMs + equipped.sumOf { it.reloadBonusMs }).coerceAtLeast(650L)
            val acc = (weapon.baseAccuracy + equipped.sumOf { it.accuracyBonus }).coerceIn(30, 100)
            val mob = (weapon.baseMobility + equipped.sumOf { it.mobilityBonus }).coerceIn(25, 100)
            val zoom = equipped.maxOfOrNull { it.scopeZoom }?.coerceAtLeast(1.0f) ?: 1.0f
            val laser = equipped.firstOrNull { it.slot == AttachmentSlot.LASER }?.beamColor ?: NeonCyan
            return WeaponComputedStats(
                weapon = weapon,
                damage = dmg,
                fireRateMs = rate,
                magSize = mag,
                reloadMs = reload,
                accuracy = acc,
                mobility = mob,
                scopeZoom = zoom,
                beamColor = laser
            )
        }
    }
}

enum class ThrowableType(
    val id: String,
    val titleFa: String,
    val descFa: String,
    val cooldownSec: Int,
    val accentColor: Color
) {
    FRAG("frag", "نارنجک", "انفجار منطقه‌ای و آسیب سنگین به پهپادها", 10, TacticalRed),
    FLASH("flash", "فلش‌بنگ", "خیره‌کردن و کاهش آسیب دشمنان اطراف", 12, NeonAmber),
    EMP("emp", "پالس EMP", "فلج‌کردن موقت پهپادها و قطع سپر آن‌ها", 14, NeonCyan)
}

data class BadgeDef(
    val id: String,
    val titleFa: String,
    val descFa: String,
    val color: Color,
    val isStarter: Boolean = false
)

object BadgeCatalog {
    val all: List<BadgeDef> = listOf(
        BadgeDef("badge_rookie", "نگهبان خط قرمز", "نشان رسمی شروع مأموریت", NeonCyan, isStarter = true),
        BadgeDef("badge_sniper", "تک‌تیرانداز سایبر", "استاد هدشات و دقت بالا", TacticalRed),
        BadgeDef("badge_defuser", "خنثی‌ساز ماهر", "قهرمان عملیات بمب", NeonGreen),
        BadgeDef("badge_hunter", "شکارچی پهپاد", "درهم‌شکن امواج و باس‌ها", ElectricBlue),
        BadgeDef("badge_ghost", "شبح نئونی", "نشان کمیاب صندوق تجهیزات", NeonPurple),
        BadgeDef("badge_legend", "افسانه البرز", "بالاترین نشان افتخار ردلاین", NeonAmber)
    )

    fun find(id: String): BadgeDef = all.firstOrNull { it.id == id } ?: all.first()
}

data class RankInfo(
    val level: Int,
    val titleFa: String,
    val progress: Float,
    val nextLevelXp: Int
) {
    companion object {
        private val titles = listOf(
            "سرباز سایبر",
            "دیده‌بان نئون",
            "اپراتور لیزر",
            "تکاور خط قرمز",
            "فرمانده تاکتیکی",
            "کاپیتان سایبر",
            "شکارچی ارشد",
            "ژنرال البرز",
            "اسطوره آرنا"
        )

        fun fromXp(xp: Int): RankInfo {
            val safeXp = xp.coerceAtLeast(0)
            val xpPerLevel = 400
            val level = (safeXp / xpPerLevel) + 1
            val currentInLevel = safeXp % xpPerLevel
            val title = titles[((level - 1) / 2).coerceIn(0, titles.lastIndex)]
            return RankInfo(
                level = level,
                titleFa = title,
                progress = currentInLevel / xpPerLevel.toFloat(),
                nextLevelXp = level * xpPerLevel
            )
        }
    }
}

sealed interface SupplyDropResult {
    data class UnlockedPart(val part: GunPart) : SupplyDropResult
    data class UnlockedBadge(val badge: BadgeDef) : SupplyDropResult
    data class BonusCoins(val amount: Int, val noteFa: String) : SupplyDropResult
}
