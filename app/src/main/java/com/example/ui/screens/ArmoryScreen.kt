package com.example.ui.screens

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.GpsFixed
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.MonetizationOn
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.PlayerState
import com.example.model.ArmoryCatalog
import com.example.model.AttachmentSlot
import com.example.model.GunPart
import com.example.model.RankInfo
import com.example.model.WeaponComputedStats
import com.example.model.WeaponId
import com.example.ui.components.CyberStatBar
import com.example.ui.components.GlassCard
import com.example.ui.components.NeonGradientButton
import com.example.ui.components.TopResourceBar
import com.example.ui.theme.CyberVoid
import com.example.ui.theme.ElectricBlue
import com.example.ui.theme.NeonAmber
import com.example.ui.theme.NeonCyan
import com.example.ui.theme.NeonGreen
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.util.PersianUtils.fa

@Composable
fun ArmoryScreen(
    playerState: PlayerState,
    onEquipPrimary: (WeaponId) -> Unit,
    onEquipSecondary: (WeaponId) -> Unit,
    onUnlockWeapon: (WeaponId) -> Unit,
    onEquipPart: (WeaponId, AttachmentSlot, String) -> Unit,
    modifier: Modifier = Modifier
) {
    var selectedWeapon by remember { mutableStateOf(playerState.primaryWeapon) }
    var selectedSlot by remember { mutableStateOf(AttachmentSlot.LASER) }

    val isUnlocked = selectedWeapon.id in playerState.unlockedWeapons
    val isPrimary = playerState.primaryWeapon == selectedWeapon
    val isSecondary = playerState.secondaryWeapon == selectedWeapon
    val loadout = playerState.loadoutFor(selectedWeapon)
    val stats = remember(selectedWeapon, loadout) {
        WeaponComputedStats.compute(selectedWeapon, loadout, evenFooting = false)
    }
    val rank = remember(playerState.xp) { RankInfo.fromXp(playerState.xp) }
    val slotParts = remember(selectedSlot) { ArmoryCatalog.bySlot(selectedSlot) }

    val weaponCarousel: @Composable () -> Unit = {
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(WeaponId.entries) { weapon ->
                val unlocked = weapon.id in playerState.unlockedWeapons
                val selected = weapon == selectedWeapon
                val badgeText = when {
                    playerState.primaryWeapon == weapon -> "اصلی"
                    playerState.secondaryWeapon == weapon -> "فرعی"
                    !unlocked -> "قفل"
                    else -> weapon.category.labelFa
                }
                val cardScale by animateFloatAsState(
                    targetValue = if (selected) 1.02f else 0.96f,
                    animationSpec = spring(dampingRatio = 0.6f, stiffness = 420f),
                    label = "weapon_card_scale_${weapon.id}"
                )
                GlassCard(
                    borderColor = if (selected) NeonCyan else Color(0x382979FF),
                    containerColor = if (selected) NeonCyan.copy(alpha = 0.16f) else Color(0xAA0C1D36),
                    cornerRadius = 14.dp,
                    onClick = { selectedWeapon = weapon },
                    modifier = Modifier
                        .width(126.dp)
                        .scale(cardScale)
                        .testTag("weapon_card_${weapon.id}")
                ) {
                    Column(modifier = Modifier.padding(10.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = weapon.code,
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                color = if (selected) NeonCyan else TextSecondary
                            )
                            if (!unlocked) {
                                Icon(Icons.Default.Lock, "قفل", tint = NeonAmber, modifier = Modifier.size(14.dp))
                            } else if (playerState.primaryWeapon == weapon || playerState.secondaryWeapon == weapon) {
                                Icon(Icons.Default.CheckCircle, "تجهیز شده", tint = NeonGreen, modifier = Modifier.size(14.dp))
                            }
                        }
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = weapon.titleFa,
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                            color = TextPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = badgeText,
                            style = MaterialTheme.typography.labelSmall,
                            color = if (!unlocked) NeonAmber else NeonCyan,
                            maxLines = 1
                        )
                    }
                }
            }
        }
    }

    val weaponPreviewCard: @Composable () -> Unit = {
        GlassCard(
            borderColor = stats.beamColor.copy(alpha = 0.7f),
            cornerRadius = 18.dp
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "${selectedWeapon.titleFa}  •  ${selectedWeapon.code}",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            color = TextPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = selectedWeapon.category.labelFa,
                            style = MaterialTheme.typography.bodySmall,
                            color = stats.beamColor
                        )
                    }
                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .clip(CircleShape)
                            .background(stats.beamColor.copy(alpha = 0.16f))
                            .border(1.5.dp, stats.beamColor, CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Default.GpsFixed, null, tint = stats.beamColor, modifier = Modifier.size(22.dp))
                    }
                }

                // Live Laser Beam Preview Strip
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(8.dp)
                        .clip(CircleShape)
                        .background(Color(0xFF071324))
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(8.dp)
                            .clip(CircleShape)
                            .background(
                                Brush.horizontalGradient(
                                    colors = listOf(Color.Transparent, stats.beamColor, Color.White, stats.beamColor)
                                )
                            )
                    )
                }

                CyberStatBar("آسیب", stats.damage.fa(), stats.damage / 155f, stats.beamColor)
                CyberStatBar("دقت", "${stats.accuracy.fa()}٪", stats.accuracy / 100f, NeonCyan)
                CyberStatBar("ظرفیت خشاب", "${stats.magSize.fa()} تیر", stats.magSize / 80f, ElectricBlue)
                CyberStatBar("تحرک", "${stats.mobility.fa()}٪", stats.mobility / 100f, NeonGreen)

                Spacer(modifier = Modifier.height(2.dp))

                if (!isUnlocked) {
                    NeonGradientButton(
                        text = "آزادسازی با ${selectedWeapon.unlockCost.fa()} سکه",
                        icon = Icons.Default.MonetizationOn,
                        colors = listOf(NeonAmber, Color(0xFFFF8F00)),
                        onClick = { onUnlockWeapon(selectedWeapon) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("unlock_weapon_button")
                    )
                } else {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        NeonGradientButton(
                            text = if (isPrimary) "سلاح اصلی فعال" else "انتخاب اصلی",
                            enabled = !isPrimary,
                            onClick = { onEquipPrimary(selectedWeapon) },
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("equip_primary_button")
                        )
                        if (selectedWeapon.isSecondaryEligible) {
                            NeonGradientButton(
                                text = if (isSecondary) "فرعی فعال" else "انتخاب فرعی",
                                enabled = !isSecondary,
                                colors = listOf(ElectricBlue, Color(0xFF0052CC)),
                                contentColor = TextPrimary,
                                onClick = { onEquipSecondary(selectedWeapon) },
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("equip_secondary_button")
                            )
                        }
                    }
                }
            }
        }
    }

    val slotTabsSection: @Composable () -> Unit = {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(
                text = "شخصی‌سازی قطعات (۵ بخش)",
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                color = TextPrimary
            )
            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                items(AttachmentSlot.entries) { slot ->
                    val active = slot == selectedSlot
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(12.dp))
                            .background(if (active) NeonCyan else Color(0x990D2240))
                            .border(1.dp, if (active) NeonCyan else Color(0x4400E5FF), RoundedCornerShape(12.dp))
                            .clickable { selectedSlot = slot }
                            .padding(horizontal = 14.dp, vertical = 10.dp)
                            .testTag("slot_tab_${slot.name.lowercase()}")
                    ) {
                        Text(
                            text = slot.labelFa,
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                            color = if (active) CyberVoid else TextPrimary
                        )
                    }
                }
            }
        }
    }

    val partRow: @Composable (GunPart) -> Unit = { part ->
        val partUnlocked = part.id in playerState.unlockedParts
        val partEquipped = loadout.getPartId(selectedSlot) == part.id
        GlassCard(
            borderColor = when {
                partEquipped -> NeonGreen
                partUnlocked -> part.rarity.color.copy(alpha = 0.5f)
                else -> Color(0x28FFFFFF)
            },
            containerColor = if (partEquipped) NeonGreen.copy(alpha = 0.14f) else Color(0x990C1E38),
            cornerRadius = 14.dp,
            onClick = if (partUnlocked && isUnlocked) {
                { onEquipPart(selectedWeapon, selectedSlot, part.id) }
            } else null,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("part_item_${part.id}")
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .clip(CircleShape)
                        .background((part.beamColor ?: part.rarity.color).copy(alpha = 0.25f))
                        .border(1.5.dp, part.beamColor ?: part.rarity.color, CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    if (!partUnlocked) {
                        Icon(Icons.Default.Lock, "قفل", tint = TextSecondary, modifier = Modifier.size(16.dp))
                    } else if (partEquipped) {
                        Icon(Icons.Default.CheckCircle, "فعال", tint = NeonGreen, modifier = Modifier.size(18.dp))
                    } else {
                        Box(
                            modifier = Modifier
                                .size(13.dp)
                                .clip(CircleShape)
                                .background(part.beamColor ?: part.rarity.color)
                        )
                    }
                }
                Spacer(modifier = Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = part.nameFa,
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                            color = if (partUnlocked) TextPrimary else TextSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = part.rarity.labelFa,
                            style = MaterialTheme.typography.labelSmall,
                            color = part.rarity.color
                        )
                    }
                    Text(
                        text = part.descFa,
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Text(
                    text = when {
                        partEquipped -> "فعال"
                        !partUnlocked -> "صندوق"
                        else -> "نصب"
                    },
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                    color = when {
                        partEquipped -> NeonGreen
                        !partUnlocked -> NeonAmber
                        else -> NeonCyan
                    }
                )
            }
        }
    }

    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val isLandscape = maxWidth >= 560.dp && maxWidth > maxHeight
        if (isLandscape) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 14.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                        Icon(Icons.Default.Build, null, tint = NeonCyan, modifier = Modifier.size(20.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "اسلحه‌خانه و شخصی‌سازی",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            color = TextPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Box(modifier = Modifier.weight(1f)) {
                        TopResourceBar(coins = playerState.coins, level = rank.level)
                    }
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Column(
                        modifier = Modifier
                            .weight(1.05f)
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        weaponCarousel()
                        weaponPreviewCard()
                    }
                    Column(
                        modifier = Modifier.weight(0.95f),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        slotTabsSection()
                        LazyColumn(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                            contentPadding = PaddingValues(bottom = 12.dp)
                        ) {
                            items(slotParts, key = { it.id }) { part ->
                                partRow(part)
                            }
                        }
                    }
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                item { TopResourceBar(coins = playerState.coins, level = rank.level) }
                item {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.Build, null, tint = NeonCyan, modifier = Modifier.size(22.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "اسلحه‌خانه و شخصی‌سازی سلاح",
                            style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                            color = TextPrimary
                        )
                    }
                }
                item { weaponCarousel() }
                item { weaponPreviewCard() }
                item { slotTabsSection() }
                items(slotParts, key = { it.id }) { part ->
                    partRow(part)
                }
            }
        }
    }
}
