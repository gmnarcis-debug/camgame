package com.example.ui.screens

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Balance
import androidx.compose.material.icons.filled.CrisisAlert
import androidx.compose.material.icons.filled.GpsFixed
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.TrackChanges
import androidx.compose.material.icons.filled.Vibration
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.PlayerState
import com.example.model.GameMode
import com.example.model.RankInfo
import com.example.model.WeaponComputedStats
import com.example.ui.CareerStats
import com.example.ui.components.GlassCard
import com.example.ui.components.NeonGradientButton
import com.example.ui.components.TopResourceBar
import com.example.ui.theme.CyberGlassStrong
import com.example.ui.theme.CyberVoid
import com.example.ui.theme.ElectricBlue
import com.example.ui.theme.NeonAmber
import com.example.ui.theme.NeonCyan
import com.example.ui.theme.NeonGreen
import com.example.ui.theme.TacticalRed
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.util.PersianUtils.fa
import com.example.util.PersianUtils.toPersianDigits

@Composable
fun LobbyScreen(
    playerState: PlayerState,
    careerStats: CareerStats,
    selectedMode: GameMode,
    onSelectMode: (GameMode) -> Unit,
    onToggleEvenFooting: (Boolean) -> Unit,
    onToggleSound: (Boolean) -> Unit,
    onToggleHaptics: (Boolean) -> Unit,
    onSensitivityChange: (Float) -> Unit,
    onAcceptSafety: () -> Unit,
    onOpenArmory: () -> Unit,
    onOpenAbout: () -> Unit,
    onStartBattle: () -> Unit,
    modifier: Modifier = Modifier
) {
    var showSafetyDialog by remember { mutableStateOf(false) }
    var showSettingsDialog by remember { mutableStateOf(false) }
    val rank = remember(playerState.xp) { RankInfo.fromXp(playerState.xp) }
    val primaryStats = remember(playerState.primaryWeapon, playerState.weaponLoadouts, playerState.evenFooting) {
        WeaponComputedStats.compute(
            playerState.primaryWeapon,
            playerState.loadoutFor(playerState.primaryWeapon),
            playerState.evenFooting
        )
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Box(modifier = Modifier.weight(1f)) {
                    TopResourceBar(coins = playerState.coins, level = rank.level)
                }
                IconButton(
                    onClick = { showSettingsDialog = true },
                    modifier = Modifier.testTag("settings_button")
                ) {
                    Icon(
                        imageVector = Icons.Default.Settings,
                        contentDescription = "تنظیمات",
                        tint = NeonCyan
                    )
                }
                IconButton(
                    onClick = onOpenAbout,
                    modifier = Modifier.testTag("about_quick_button")
                ) {
                    Icon(
                        imageVector = Icons.Default.Info,
                        contentDescription = "درباره ما",
                        tint = ElectricBlue
                    )
                }
            }
        }

        // Hero Banner
        item {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(190.dp)
                    .clip(RoundedCornerShape(24.dp))
                    .border(1.2.dp, NeonCyan.copy(alpha = 0.55f), RoundedCornerShape(24.dp))
            ) {
                Image(
                    painter = painterResource(id = R.drawable.img_hero_arena),
                    contentDescription = stringResource(R.string.app_name),
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                colors = listOf(
                                    Color.Transparent,
                                    CyberVoid.copy(alpha = 0.45f),
                                    CyberVoid.copy(alpha = 0.92f)
                                )
                            )
                        )
                )
                Column(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .fillMaxWidth()
                        .padding(16.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .size(8.dp)
                                .clip(CircleShape)
                                .background(TacticalRed)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "نسخه تاکتیکی واقعیت افزوده",
                            style = MaterialTheme.typography.labelMedium,
                            color = NeonCyan
                        )
                    }
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = stringResource(R.string.app_name),
                        style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.Bold),
                        color = TextPrimary
                    )
                    Text(
                        text = "رده: ${rank.titleFa}  |  بهترین موج: ${careerStats.bestWave.fa()}  |  مجموع حذف: ${careerStats.totalEliminations.fa()}",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary
                    )
                }
            }
        }

        // Mode Selection Header
        item {
            Text(
                text = "انتخاب حالت نبرد",
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                color = TextPrimary
            )
        }

        // Three Game Mode Cards
        item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                GameMode.entries.forEach { mode ->
                    val isSelected = mode == selectedMode
                    val bestScore = when (mode) {
                        GameMode.DRONE_WAVES -> careerStats.droneHighScore
                        GameMode.BOMB_DEFUSAL -> careerStats.bombHighScore
                        GameMode.PRACTICE_RANGE -> careerStats.practiceHighScore
                    }
                    val icon = when (mode) {
                        GameMode.DRONE_WAVES -> Icons.Default.CrisisAlert
                        GameMode.BOMB_DEFUSAL -> Icons.Default.Warning
                        GameMode.PRACTICE_RANGE -> Icons.Default.TrackChanges
                    }
                    GlassCard(
                        borderColor = if (isSelected) mode.accentColor else Color(0x332979FF),
                        containerColor = if (isSelected) mode.accentColor.copy(alpha = 0.16f) else Color(0xAA0C1D36),
                        cornerRadius = 18.dp,
                        onClick = { onSelectMode(mode) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("mode_card_${mode.id}")
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(48.dp)
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(mode.accentColor.copy(alpha = 0.18f))
                                    .border(1.dp, mode.accentColor.copy(alpha = 0.6f), RoundedCornerShape(14.dp)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = icon,
                                    contentDescription = mode.titleFa,
                                    tint = mode.accentColor,
                                    modifier = Modifier.size(26.dp)
                                )
                            }
                            Spacer(modifier = Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = mode.titleFa,
                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                    color = TextPrimary
                                )
                                Text(
                                    text = mode.subtitleFa,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = TextSecondary
                                )
                            }
                            Column(horizontalAlignment = Alignment.End) {
                                Text(
                                    text = "رکورد",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = TextSecondary
                                )
                                Text(
                                    text = bestScore.fa(),
                                    style = MaterialTheme.typography.labelLarge,
                                    color = if (isSelected) mode.accentColor else TextPrimary
                                )
                            }
                        }
                    }
                }
            }
        }

        // Even Footing Toggle (Light Wars AR feature)
        item {
            GlassCard(
                borderColor = if (playerState.evenFooting) NeonGreen.copy(alpha = 0.65f) else Color(0x382979FF),
                cornerRadius = 18.dp
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Default.Balance,
                        contentDescription = null,
                        tint = if (playerState.evenFooting) NeonGreen else NeonCyan,
                        modifier = Modifier.size(24.dp)
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "حالت شرایط برابر",
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                            color = TextPrimary
                        )
                        Text(
                            text = "همه سلاح‌ها با مشخصات پایه کارخانه برای رقابت منصفانه",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary
                        )
                    }
                    Switch(
                        checked = playerState.evenFooting,
                        onCheckedChange = onToggleEvenFooting,
                        modifier = Modifier.testTag("even_footing_switch"),
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = CyberVoid,
                            checkedTrackColor = NeonGreen
                        )
                    )
                }
            }
        }

        // Equipped Loadout Summary
        item {
            GlassCard(
                borderColor = primaryStats.beamColor.copy(alpha = 0.55f),
                cornerRadius = 18.dp,
                onClick = onOpenArmory,
                modifier = Modifier.testTag("lobby_loadout_card")
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(primaryStats.beamColor.copy(alpha = 0.18f))
                            .border(1.dp, primaryStats.beamColor, RoundedCornerShape(12.dp)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.GpsFixed,
                            contentDescription = null,
                            tint = primaryStats.beamColor,
                            modifier = Modifier.size(24.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "اصلی: ${playerState.primaryWeapon.titleFa} (${playerState.primaryWeapon.code})",
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                            color = TextPrimary
                        )
                        Text(
                            text = "فرعی: ${playerState.secondaryWeapon.titleFa}  •  آسیب: ${primaryStats.damage.fa()}  •  خشاب: ${primaryStats.magSize.fa()}",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary
                        )
                    }
                    Text(
                        text = "ویرایش",
                        style = MaterialTheme.typography.labelLarge,
                        color = NeonCyan
                    )
                }
            }
        }

        // Primary Launch Battle Button
        item {
            NeonGradientButton(
                text = "شروع نبرد دوربین (${selectedMode.titleFa})",
                icon = Icons.Default.PlayArrow,
                colors = listOf(NeonCyan, ElectricBlue),
                onClick = {
                    if (!playerState.safetyAccepted) {
                        showSafetyDialog = true
                    } else {
                        onStartBattle()
                    }
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(60.dp)
                    .testTag("start_battle_button")
            )
        }
    }

    if (showSafetyDialog) {
        AlertDialog(
            onDismissRequest = { showSafetyDialog = false },
            containerColor = CyberGlassStrong,
            icon = {
                Icon(
                    imageVector = Icons.Default.Security,
                    contentDescription = null,
                    tint = NeonAmber,
                    modifier = Modifier.size(32.dp)
                )
            },
            title = {
                Text(
                    text = stringResource(R.string.safety_title),
                    color = TextPrimary,
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                Text(
                    text = stringResource(R.string.safety_body),
                    color = TextSecondary,
                    style = MaterialTheme.typography.bodyMedium
                )
            },
            confirmButton = {
                NeonGradientButton(
                    text = stringResource(R.string.safety_confirm),
                    onClick = {
                        onAcceptSafety()
                        showSafetyDialog = false
                        onStartBattle()
                    },
                    modifier = Modifier.testTag("safety_confirm_button")
                )
            },
            dismissButton = {
                TextButton(onClick = { showSafetyDialog = false }) {
                    Text("انصراف", color = TextSecondary)
                }
            }
        )
    }

    if (showSettingsDialog) {
        AlertDialog(
            onDismissRequest = { showSettingsDialog = false },
            containerColor = CyberGlassStrong,
            title = {
                Text("تنظیمات بازی", color = TextPrimary, fontWeight = FontWeight.Bold)
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.VolumeUp, null, tint = NeonCyan, modifier = Modifier.size(20.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("افکت‌های صوتی", color = TextPrimary)
                        }
                        Switch(
                            checked = playerState.soundEnabled,
                            onCheckedChange = onToggleSound,
                            colors = SwitchDefaults.colors(checkedThumbColor = CyberVoid, checkedTrackColor = NeonCyan)
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.Vibration, null, tint = NeonCyan, modifier = Modifier.size(20.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("لرزش لمسی (Haptic)", color = TextPrimary)
                        }
                        Switch(
                            checked = playerState.hapticsEnabled,
                            onCheckedChange = onToggleHaptics,
                            colors = SwitchDefaults.colors(checkedThumbColor = CyberVoid, checkedTrackColor = NeonCyan)
                        )
                    }
                    Column {
                        Text(
                            text = "حساسیت نشانه‌گیری لمسی: ${toPersianDigits("%.1f".format(playerState.aimSensitivity))}",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary
                        )
                        Slider(
                            value = playerState.aimSensitivity,
                            onValueChange = onSensitivityChange,
                            valueRange = 0.6f..1.8f,
                            colors = SliderDefaults.colors(
                                thumbColor = NeonCyan,
                                activeTrackColor = NeonCyan
                            )
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showSettingsDialog = false }) {
                    Text("بستن", color = NeonCyan, fontWeight = FontWeight.Bold)
                }
            }
        )
    }
}
