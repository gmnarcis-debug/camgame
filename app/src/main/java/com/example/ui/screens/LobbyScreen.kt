package com.example.ui.screens

import androidx.compose.foundation.Image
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
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.Balance
import androidx.compose.material.icons.filled.CrisisAlert
import androidx.compose.material.icons.filled.GpsFixed
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.TrackChanges
import androidx.compose.material.icons.filled.Vibration
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material.icons.filled.Whatshot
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
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.PlayerPreferencesRepository
import com.example.data.PlayerState
import com.example.model.DifficultyLevel
import com.example.model.GameMode
import com.example.model.RankInfo
import com.example.model.RedlineApps
import com.example.model.WeaponComputedStats
import kotlinx.coroutines.launch
import com.example.ui.CareerStats
import com.example.ui.components.GlassCard
import com.example.ui.components.NeonGradientButton
import com.example.ui.components.RedlineAppsSection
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
    onOpenMultiplayer: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val prefsRepo = remember(context) { PlayerPreferencesRepository(context) }
    val coroutineScope = rememberCoroutineScope()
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
    val featuredModeApp = remember(selectedMode) {
        val idx = selectedMode.ordinal % RedlineApps.all.size
        RedlineApps.all[idx]
    }

    val topHeader: @Composable () -> Unit = {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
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

    val heroBanner: @Composable (Dp) -> Unit = { bannerHeight ->
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(bannerHeight)
                .clip(RoundedCornerShape(18.dp))
                .border(1.2.dp, NeonCyan.copy(alpha = 0.55f), RoundedCornerShape(18.dp))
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
            Image(
                painter = painterResource(id = R.drawable.char_hero_soldier),
                contentDescription = "شخصیت اصلی بازی",
                contentScale = ContentScale.Fit,
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .fillMaxHeight()
                    .padding(end = 8.dp, top = 4.dp)
            )
            Column(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .fillMaxWidth()
                    .padding(start = 12.dp, end = 86.dp, top = 8.dp, bottom = 8.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(6.dp)
                            .clip(CircleShape)
                            .background(TacticalRed)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "نسخه تاکتیکی واقعیت افزوده",
                        style = MaterialTheme.typography.labelSmall,
                        color = NeonCyan,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Text(
                    text = stringResource(R.string.app_name),
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    color = TextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "رده: ${rank.titleFa}  |  بهترین موج: ${careerStats.bestWave.fa()}  |  حذف: ${careerStats.totalEliminations.fa()}",
                    style = MaterialTheme.typography.labelSmall,
                    color = TextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }

    val modeHeader: @Composable () -> Unit = {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = "انتخاب حالت نبرد",
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                color = TextPrimary
            )
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .background(featuredModeApp.accentColor.copy(alpha = 0.14f))
                    .border(0.8.dp, featuredModeApp.accentColor.copy(alpha = 0.48f), RoundedCornerShape(8.dp))
                    .clickable { RedlineApps.openInCafeBazaar(context, featuredModeApp) }
                    .padding(horizontal = 8.dp, vertical = 3.dp)
                    .testTag("mode_area_promo_chip"),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.OpenInNew,
                    contentDescription = null,
                    tint = featuredModeApp.accentColor,
                    modifier = Modifier.size(12.dp)
                )
                Spacer(modifier = Modifier.width(4.dp))
                Text(
                    text = "پیشنهاد: ${featuredModeApp.titleFa}",
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp, fontWeight = FontWeight.Bold),
                    color = featuredModeApp.accentColor,
                    maxLines = 1
                )
            }
        }
    }

    val modeCardsRow: @Composable () -> Unit = {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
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
                    borderColor = if (isSelected) mode.accentColor else Color(0x337C8CFF),
                    containerColor = if (isSelected) mode.accentColor.copy(alpha = 0.18f) else Color(0xAA212536),
                    cornerRadius = 14.dp,
                    onClick = { onSelectMode(mode) },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("mode_card_${mode.id}")
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 6.dp, vertical = 8.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(30.dp)
                                .clip(RoundedCornerShape(9.dp))
                                .background(mode.accentColor.copy(alpha = 0.20f))
                                .border(1.dp, mode.accentColor.copy(alpha = 0.65f), RoundedCornerShape(9.dp)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = icon,
                                contentDescription = mode.titleFa,
                                tint = mode.accentColor,
                                modifier = Modifier.size(17.dp)
                            )
                        }
                        Text(
                            text = mode.titleFa,
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontWeight = FontWeight.Bold,
                                fontSize = 11.sp
                            ),
                            color = TextPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            textAlign = TextAlign.Center
                        )
                        Text(
                            text = "رکورد ${bestScore.fa()}",
                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.5.sp),
                            color = if (isSelected) mode.accentColor else TextSecondary,
                            maxLines = 1
                        )
                    }
                }
            }
        }
    }

    val loadoutRow: @Composable () -> Unit = {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            GlassCard(
                borderColor = primaryStats.beamColor.copy(alpha = 0.55f),
                cornerRadius = 14.dp,
                onClick = onOpenArmory,
                modifier = Modifier
                    .weight(1.3f)
                    .testTag("lobby_loadout_card")
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 10.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Default.GpsFixed,
                        contentDescription = null,
                        tint = primaryStats.beamColor,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = playerState.primaryWeapon.titleFa,
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                            color = TextPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "آسیب ${primaryStats.damage.fa()} • خشاب ${primaryStats.magSize.fa()}",
                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.5.sp),
                            color = TextSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Text(
                        text = "ویرایش",
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                        color = NeonCyan
                    )
                }
            }

            GlassCard(
                borderColor = if (playerState.evenFooting) NeonGreen.copy(alpha = 0.65f) else Color(0x387C8CFF),
                cornerRadius = 14.dp,
                modifier = Modifier.weight(1f)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Balance,
                            contentDescription = null,
                            tint = if (playerState.evenFooting) NeonGreen else NeonCyan,
                            modifier = Modifier.size(15.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = "شرایط برابر",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontWeight = FontWeight.Bold,
                                fontSize = 10.sp
                            ),
                            color = TextPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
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
    }

    val difficultySection: @Composable () -> Unit = {
        Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
            Text(
                text = "درجه سختی نبرد",
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                color = TextPrimary
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                DifficultyLevel.entries.forEach { level ->
                    val isSelected = playerState.difficulty == level
                    val icon = when (level) {
                        DifficultyLevel.EASY -> Icons.Default.Shield
                        DifficultyLevel.NORMAL -> Icons.Default.Speed
                        DifficultyLevel.HARD -> Icons.Default.Whatshot
                    }
                    GlassCard(
                        borderColor = if (isSelected) level.accentColor else Color(0x337C8CFF),
                        containerColor = if (isSelected) level.accentColor.copy(alpha = 0.20f) else Color(0xAA212536),
                        cornerRadius = 13.dp,
                        onClick = {
                            coroutineScope.launch { prefsRepo.setDifficulty(level) }
                        },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("difficulty_card_${level.id}")
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 5.dp, vertical = 7.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(3.dp)
                            ) {
                                Icon(
                                    imageVector = icon,
                                    contentDescription = level.titleFa,
                                    tint = if (isSelected) level.accentColor else TextSecondary,
                                    modifier = Modifier.size(15.dp)
                                )
                                Text(
                                    text = level.titleFa,
                                    style = MaterialTheme.typography.labelMedium.copy(
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 11.sp
                                    ),
                                    color = if (isSelected) TextPrimary else TextSecondary,
                                    maxLines = 1
                                )
                            }
                            Text(
                                text = level.descFa,
                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 8.5.sp),
                                color = TextSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                textAlign = TextAlign.Center
                            )
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(level.accentColor.copy(alpha = if (isSelected) 0.25f else 0.12f))
                                    .padding(horizontal = 6.dp, vertical = 1.dp)
                            ) {
                                Text(
                                    text = level.rewardLabelFa,
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontSize = 8.5.sp,
                                        fontWeight = FontWeight.Bold
                                    ),
                                    color = level.accentColor,
                                    maxLines = 1
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    val actionButtons: @Composable (Boolean) -> Unit = { compact ->
        val startButton: @Composable (Modifier) -> Unit = { slot ->
            NeonGradientButton(
                text = if (compact) "شروع نبرد" else "شروع نبرد (${selectedMode.titleFa} • ${playerState.difficulty.titleFa})",
                icon = Icons.Default.PlayArrow,
                colors = listOf(NeonCyan, ElectricBlue),
                onClick = {
                    if (!playerState.safetyAccepted) {
                        showSafetyDialog = true
                    } else {
                        onStartBattle()
                    }
                },
                modifier = slot
                    .height(52.dp)
                    .testTag("start_battle_button")
            )
        }
        val multiplayerButton: @Composable (Modifier) -> Unit = { slot ->
            if (onOpenMultiplayer != null) {
                GlassCard(
                    borderColor = NeonGreen.copy(alpha = 0.55f),
                    containerColor = NeonGreen.copy(alpha = 0.12f),
                    cornerRadius = 14.dp,
                    onClick = onOpenMultiplayer,
                    modifier = slot
                        .height(52.dp)
                        .testTag("open_multiplayer_button")
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.Groups,
                            contentDescription = "نبرد چندنفره آفلاین",
                            tint = NeonGreen,
                            modifier = Modifier.size(19.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = if (compact) "چندنفره" else "نبرد چندنفره آفلاین (Co-op / PvP)",
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                            color = TextPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
        if (compact) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                startButton(Modifier.weight(1.5f))
                multiplayerButton(Modifier.weight(1f))
            }
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                startButton(Modifier.fillMaxWidth())
                multiplayerButton(Modifier.fillMaxWidth())
            }
        }
    }

    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val isLandscape = maxWidth >= 440.dp && maxWidth > maxHeight

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                start = 14.dp,
                end = 14.dp,
                top = if (isLandscape) 6.dp else 8.dp,
                bottom = if (isLandscape) 12.dp else 18.dp
            ),
            verticalArrangement = Arrangement.spacedBy(if (isLandscape) 8.dp else 10.dp)
        ) {
            item { topHeader() }

            if (isLandscape) {
                // Everything needed to start a match fits on the first screen.
                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.Top
                    ) {
                        Column(
                            modifier = Modifier.weight(1.1f),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            modeHeader()
                            modeCardsRow()
                            difficultySection()
                        }
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            loadoutRow()
                            actionButtons(false)
                        }
                    }
                }
                item { heroBanner(96.dp) }
            } else {
                item { heroBanner(118.dp) }
                item { modeHeader() }
                item { modeCardsRow() }
                item { loadoutRow() }
                item { difficultySection() }
                item { actionButtons(false) }
            }

            // Permanent showcase of all four Redline Soft apps on Cafe Bazaar
            item {
                RedlineAppsSection()
            }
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
                    modifier = Modifier.size(30.dp)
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
                Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                    Text(
                        text = stringResource(R.string.safety_body),
                        color = TextSecondary,
                        style = MaterialTheme.typography.bodyMedium
                    )
                }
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
                Column(
                    modifier = Modifier
                        .widthIn(max = 460.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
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
                            Text("لرزش لمسی", color = TextPrimary)
                        }
                        Switch(
                            checked = playerState.hapticsEnabled,
                            onCheckedChange = onToggleHaptics,
                            colors = SwitchDefaults.colors(checkedThumbColor = CyberVoid, checkedTrackColor = NeonCyan)
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Default.Speed, null, tint = NeonAmber, modifier = Modifier.size(20.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Column {
                                Text("حالت افکت‌های سبک", color = TextPrimary, style = MaterialTheme.typography.bodyMedium)
                                Text(
                                    "بهینه‌تر برای گوشی‌های ضعیف‌تر",
                                    color = TextSecondary,
                                    style = MaterialTheme.typography.labelSmall
                                )
                            }
                        }
                        Switch(
                            checked = playerState.lowEffectsMode,
                            onCheckedChange = { enabled ->
                                coroutineScope.launch { prefsRepo.setLowEffectsMode(enabled) }
                            },
                            modifier = Modifier.testTag("low_effects_switch"),
                            colors = SwitchDefaults.colors(checkedThumbColor = CyberVoid, checkedTrackColor = NeonAmber)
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
