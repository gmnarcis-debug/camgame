package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Badge
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.MilitaryTech
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.MatchRecord
import com.example.data.PlayerState
import com.example.model.BadgeCatalog
import com.example.model.GameMode
import com.example.model.RankInfo
import com.example.ui.CareerStats
import com.example.ui.components.CyberStatBar
import com.example.ui.components.GlassCard
import com.example.ui.components.NeonGradientButton
import com.example.ui.components.TopResourceBar
import com.example.ui.theme.CyberGlassStrong
import com.example.ui.theme.ElectricBlue
import com.example.ui.theme.NeonAmber
import com.example.ui.theme.NeonCyan
import com.example.ui.theme.NeonGreen
import com.example.ui.theme.NeonPurple
import com.example.ui.theme.TacticalRed
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.util.PersianUtils.fa
import com.example.util.PersianUtils.formatJalaliDate
import com.example.util.PersianUtils.formatPercent

private val tagCardColorOptions = listOf(
    0xFF00E5FF, // Cyan
    0xFF2979FF, // Electric Blue
    0xFFFF2E54, // Red Line
    0xFF00E676, // Green
    0xFFB388FF, // Purple
    0xFFFFC400  // Amber
)

@Composable
fun TagCardScreen(
    playerState: PlayerState,
    careerStats: CareerStats,
    recentMatches: List<MatchRecord>,
    onCallsignChange: (String) -> Unit,
    onSelectBadge: (String) -> Unit,
    onSelectAccentColor: (Long) -> Unit,
    modifier: Modifier = Modifier
) {
    var showRenameDialog by remember { mutableStateOf(false) }
    var draftName by remember(playerState.callsign) { mutableStateOf(playerState.callsign) }

    val rank = remember(playerState.xp) { RankInfo.fromXp(playerState.xp) }
    val activeBadge = remember(playerState.activeBadgeId) { BadgeCatalog.find(playerState.activeBadgeId) }
    val cardAccent = Color(playerState.tagCardAccentHex)

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item { TopResourceBar(coins = playerState.coins, level = rank.level) }

        // Holographic Tag Card
        item {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(24.dp))
                    .background(
                        Brush.linearGradient(
                            colors = listOf(
                                cardAccent.copy(alpha = 0.28f),
                                Color(0xFF091B36),
                                ElectricBlue.copy(alpha = 0.18f)
                            )
                        )
                    )
                    .border(1.5.dp, cardAccent.copy(alpha = 0.85f), RoundedCornerShape(24.dp))
                    .padding(18.dp)
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(58.dp)
                                .clip(RoundedCornerShape(16.dp))
                                .background(activeBadge.color.copy(alpha = 0.2f))
                                .border(1.5.dp, activeBadge.color, RoundedCornerShape(16.dp)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Default.MilitaryTech, null, tint = activeBadge.color, modifier = Modifier.size(34.dp))
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = playerState.callsign,
                                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                                color = TextPrimary
                            )
                            Text(
                                text = "${rank.titleFa}  •  نشان: ${activeBadge.titleFa}",
                                style = MaterialTheme.typography.bodySmall,
                                color = cardAccent
                            )
                        }
                        IconButton(
                            onClick = {
                                draftName = playerState.callsign
                                showRenameDialog = true
                            },
                            modifier = Modifier.testTag("edit_callsign_button")
                        ) {
                            Icon(Icons.Default.Edit, "ویرایش نام", tint = TextPrimary)
                        }
                    }

                    CyberStatBar(
                        label = "پیشرفت سطح ${rank.level.fa()}",
                        valueText = "${playerState.xp.fa()} / ${rank.nextLevelXp.fa()} XP",
                        progress = rank.progress,
                        color = cardAccent
                    )

                    // Tag Card Accent Color Swatches
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("رنگ نئونی کارت:", style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            tagCardColorOptions.forEach { hex ->
                                val swatchColor = Color(hex)
                                val selected = playerState.tagCardAccentHex == hex
                                Box(
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .size(28.dp)
                                        .clip(CircleShape)
                                        .background(swatchColor)
                                        .border(
                                            width = if (selected) 2.5.dp else 1.dp,
                                            color = if (selected) Color.White else Color.Transparent,
                                            shape = CircleShape
                                        )
                                        .clickable { onSelectAccentColor(hex) }
                                )
                            }
                        }
                    }
                }
            }
        }

        // Badges Selector
        item {
            Text(
                text = "نشان‌های افتخار",
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                color = TextPrimary
            )
            Spacer(modifier = Modifier.height(8.dp))
            LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                items(BadgeCatalog.all) { badge ->
                    val unlocked = badge.id in playerState.unlockedBadges
                    val selected = badge.id == playerState.activeBadgeId
                    GlassCard(
                        borderColor = if (selected) badge.color else Color(0x30FFFFFF),
                        cornerRadius = 14.dp,
                        onClick = if (unlocked) { { onSelectBadge(badge.id) } } else null,
                        modifier = Modifier.width(138.dp)
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Icon(
                                imageVector = if (unlocked) Icons.Default.Badge else Icons.Default.Lock,
                                contentDescription = badge.titleFa,
                                tint = if (unlocked) badge.color else TextSecondary,
                                modifier = Modifier.size(24.dp)
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = badge.titleFa,
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                color = if (unlocked) TextPrimary else TextSecondary
                            )
                            Text(
                                text = if (selected) "فعال" else if (unlocked) "انتخاب" else "قفل",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (unlocked) badge.color else TextSecondary
                            )
                        }
                    }
                }
            }
        }

        // Career Stats Grid
        item {
            Text(
                text = "آمار عملکرد",
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                color = TextPrimary
            )
            Spacer(modifier = Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                StatTile("مجموع حذف", careerStats.totalEliminations.fa(), NeonCyan, Modifier.weight(1f))
                StatTile("هدشات", careerStats.totalHeadshots.fa(), TacticalRed, Modifier.weight(1f))
                StatTile("میانگین دقت", formatPercent(careerStats.avgAccuracy), ElectricBlue, Modifier.weight(1f))
            }
            Spacer(modifier = Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                StatTile("بهترین موج", careerStats.bestWave.fa(), NeonPurple, Modifier.weight(1f))
                StatTile("بمب خنثی‌شده", careerStats.bombsDefused.fa(), NeonGreen, Modifier.weight(1f))
                StatTile("رکورد تمرین", careerStats.practiceHighScore.fa(), NeonAmber, Modifier.weight(1f))
            }
        }

        // Persian Calendar Match History
        item {
            Text(
                text = "تاریخچه نبردها (تقویم شمسی)",
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                color = TextPrimary
            )
        }

        if (recentMatches.isEmpty()) {
            item {
                GlassCard(cornerRadius = 16.dp) {
                    Text(
                        text = "هنوز نبردی ثبت نشده است. اولین مأموریت خود را از بخش «نبرد» شروع کنید!",
                        style = MaterialTheme.typography.bodyMedium,
                        color = TextSecondary,
                        modifier = Modifier.padding(18.dp)
                    )
                }
            }
        } else {
            items(recentMatches, key = { it.id }) { rec ->
                val mode = GameMode.fromId(rec.modeId)
                GlassCard(
                    borderColor = if (rec.victory) NeonGreen.copy(alpha = 0.45f) else TacticalRed.copy(alpha = 0.35f),
                    cornerRadius = 16.dp
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "${mode.titleFa}  •  ${rec.weaponCode}",
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                color = TextPrimary
                            )
                            Text(
                                text = formatJalaliDate(rec.playedAtMillis),
                                style = MaterialTheme.typography.labelSmall,
                                color = TextSecondary
                            )
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            Text(
                                text = "${rec.score.fa()} امتیاز",
                                style = MaterialTheme.typography.labelLarge,
                                color = mode.accentColor
                            )
                            Text(
                                text = "دقت ${formatPercent(rec.accuracyPercent)} • ${if (rec.victory) "پیروزی" else "پایان"}",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (rec.victory) NeonGreen else TacticalRed
                            )
                        }
                    }
                }
            }
        }
    }

    if (showRenameDialog) {
        AlertDialog(
            onDismissRequest = { showRenameDialog = false },
            containerColor = CyberGlassStrong,
            title = { Text("ویرایش نام کارت تگ", color = TextPrimary, fontWeight = FontWeight.Bold) },
            text = {
                OutlinedTextField(
                    value = draftName,
                    onValueChange = { draftName = it.take(20) },
                    singleLine = true,
                    label = { Text("نام نمایشی") },
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = NeonCyan,
                        focusedTextColor = TextPrimary,
                        unfocusedTextColor = TextPrimary,
                        focusedLabelColor = NeonCyan
                    )
                )
            },
            confirmButton = {
                NeonGradientButton(
                    text = "ذخیره",
                    onClick = {
                        onCallsignChange(draftName)
                        showRenameDialog = false
                    }
                )
            },
            dismissButton = {
                TextButton(onClick = { showRenameDialog = false }) {
                    Text("انصراف", color = TextSecondary)
                }
            }
        )
    }
}

@Composable
private fun StatTile(
    label: String,
    value: String,
    color: Color,
    modifier: Modifier = Modifier
) {
    GlassCard(
        borderColor = color.copy(alpha = 0.4f),
        cornerRadius = 14.dp,
        modifier = modifier
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 12.dp, horizontal = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = value,
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                color = color
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = TextSecondary
            )
        }
    }
}
