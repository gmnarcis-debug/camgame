package com.example.ui.screens

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.CardGiftcard
import androidx.compose.material.icons.filled.FlashOn
import androidx.compose.material.icons.filled.LocalFireDepartment
import androidx.compose.material.icons.filled.MonetizationOn
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.PlayerState
import com.example.model.ArmoryCatalog
import com.example.model.BadgeCatalog
import com.example.model.RankInfo
import com.example.model.SupplyDropResult
import com.example.model.ThrowableType
import com.example.ui.components.CyberStatBar
import com.example.ui.components.GlassCard
import com.example.ui.components.NeonGradientButton
import com.example.ui.components.TopResourceBar
import com.example.ui.theme.CyberGlassStrong
import com.example.ui.theme.CyberVoid
import com.example.ui.theme.ElectricBlue
import com.example.ui.theme.NeonAmber
import com.example.ui.theme.NeonCyan
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.util.PersianUtils.fa

@Composable
fun SupplyDropsScreen(
    playerState: PlayerState,
    lastDropResult: SupplyDropResult?,
    onOpenSupplyDrop: () -> Unit,
    onDismissDropResult: () -> Unit,
    modifier: Modifier = Modifier
) {
    val rank = remember(playerState.xp) { RankInfo.fromXp(playerState.xp) }
    val dropCost = 150
    val infinite = rememberInfiniteTransition(label = "crate_pulse")
    val crateScale by infinite.animateFloat(
        initialValue = 0.98f,
        targetValue = 1.02f,
        animationSpec = infiniteRepeatable(tween(1500, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "crate_scale"
    )

    val unlockedCount = playerState.unlockedParts.size
    val totalParts = ArmoryCatalog.allParts.size
    val unlockedBadges = playerState.unlockedBadges.size
    val totalBadges = BadgeCatalog.all.size

    val crateShowcaseCard: @Composable (Boolean) -> Unit = { compact ->
        GlassCard(
            borderColor = NeonCyan.copy(alpha = 0.7f),
            cornerRadius = 20.dp
        ) {
            Column(modifier = Modifier.padding(if (compact) 12.dp else 16.dp)) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(if (compact) 114.dp else 170.dp)
                        .scale(crateScale)
                        .clip(RoundedCornerShape(16.dp))
                        .border(1.dp, ElectricBlue.copy(alpha = 0.6f), RoundedCornerShape(16.dp))
                ) {
                    Image(
                        painter = painterResource(id = R.drawable.img_supply_drop),
                        contentDescription = "صندوق تجهیزات سایبرپانک",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(
                                Brush.verticalGradient(
                                    listOf(Color.Transparent, CyberVoid.copy(alpha = 0.7f))
                                )
                            )
                    )
                    Text(
                        text = "بازشده: ${playerState.supplyDropsOpened.fa()} صندوق",
                        style = MaterialTheme.typography.labelMedium,
                        color = NeonCyan,
                        modifier = Modifier
                            .align(Alignment.BottomStart)
                            .padding(10.dp)
                    )
                }

                Spacer(modifier = Modifier.height(if (compact) 8.dp else 14.dp))
                Text(
                    text = "با سکه‌های حاصل از نبردها، قطعات کمیاب اسلحه‌سازی، رنگ‌های پرتو لیزر و نشان‌های کارت تگ را به‌صورت رایگان باز کنید.",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary,
                    maxLines = if (compact) 2 else 4,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(if (compact) 8.dp else 12.dp))
                CyberStatBar(
                    label = "قطعات آزادشده اسلحه‌خانه",
                    valueText = "${unlockedCount.fa()} از ${totalParts.fa()}",
                    progress = unlockedCount.toFloat() / totalParts.coerceAtLeast(1),
                    color = NeonCyan
                )
                Spacer(modifier = Modifier.height(6.dp))
                CyberStatBar(
                    label = "نشان‌های کارت بازیکن",
                    valueText = "${unlockedBadges.fa()} از ${totalBadges.fa()}",
                    progress = unlockedBadges.toFloat() / totalBadges.coerceAtLeast(1),
                    color = NeonAmber
                )
                Spacer(modifier = Modifier.height(if (compact) 10.dp else 14.dp))
                NeonGradientButton(
                    text = "باز کردن صندوق تجهیزات (${dropCost.fa()} سکه)",
                    icon = Icons.Default.MonetizationOn,
                    colors = listOf(NeonCyan, ElectricBlue),
                    onClick = onOpenSupplyDrop,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("open_supply_drop_button")
                )
            }
        }
    }

    val throwableCard: @Composable (ThrowableType) -> Unit = { item ->
        val icon = when (item) {
            ThrowableType.FRAG -> Icons.Default.LocalFireDepartment
            ThrowableType.FLASH -> Icons.Default.FlashOn
            ThrowableType.EMP -> Icons.Default.Bolt
        }
        GlassCard(
            borderColor = item.accentColor.copy(alpha = 0.55f),
            cornerRadius = 16.dp
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(item.accentColor.copy(alpha = 0.18f))
                        .border(1.dp, item.accentColor, RoundedCornerShape(12.dp)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(icon, contentDescription = item.titleFa, tint = item.accentColor, modifier = Modifier.size(24.dp))
                }
                Spacer(modifier = Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = item.titleFa,
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                        color = TextPrimary
                    )
                    Text(
                        text = item.descFa,
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = "${item.cooldownSec.fa()} ثانیه",
                    style = MaterialTheme.typography.labelMedium,
                    color = item.accentColor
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
                        Icon(Icons.Default.CardGiftcard, null, tint = NeonCyan, modifier = Modifier.size(20.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "صندوق تجهیزات و نارنجک‌ها",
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
                    Box(
                        modifier = Modifier
                            .weight(1.05f)
                            .verticalScroll(rememberScrollState())
                    ) {
                        crateShowcaseCard(true)
                    }
                    Column(
                        modifier = Modifier
                            .weight(0.95f)
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = "تجهیزات پرتابی فعال در نبرد",
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                            color = TextPrimary
                        )
                        ThrowableType.entries.forEach { item ->
                            throwableCard(item)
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
                        Icon(Icons.Default.CardGiftcard, null, tint = NeonCyan, modifier = Modifier.size(22.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "صندوق تجهیزات و نارنجک‌های تاکتیکی",
                            style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                            color = TextPrimary
                        )
                    }
                }
                item { crateShowcaseCard(false) }
                item {
                    Text(
                        text = "تجهیزات پرتابی فعال در نبرد",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        color = TextPrimary
                    )
                }
                items(ThrowableType.entries) { item ->
                    throwableCard(item)
                }
            }
        }
    }

    lastDropResult?.let { result ->
        val (title, subtitle, accent) = when (result) {
            is SupplyDropResult.UnlockedPart -> Triple(
                "قطعه جدید آزاد شد!",
                "${result.part.nameFa} (${result.part.slot.labelFa} - ${result.part.rarity.labelFa})\n${result.part.descFa}",
                result.part.rarity.color
            )
            is SupplyDropResult.UnlockedBadge -> Triple(
                "نشان افتخار جدید!",
                "${result.badge.titleFa}\n${result.badge.descFa}",
                result.badge.color
            )
            is SupplyDropResult.BonusCoins -> Triple(
                "پاداش ویژه سکه!",
                "+${result.amount.fa()} سکه\n${result.noteFa}",
                NeonAmber
            )
        }
        var popped by remember(result) { mutableStateOf(false) }
        LaunchedEffect(result) { popped = true }
        val iconScale by animateFloatAsState(
            targetValue = if (popped) 1f else 0.35f,
            animationSpec = spring(dampingRatio = 0.45f, stiffness = 360f),
            label = "drop_icon_pop"
        )
        AlertDialog(
            onDismissRequest = onDismissDropResult,
            containerColor = CyberGlassStrong,
            icon = {
                Icon(
                    Icons.Default.CardGiftcard,
                    null,
                    tint = accent,
                    modifier = Modifier
                        .size(40.dp)
                        .scale(iconScale)
                )
            },
            title = {
                Text(title, color = accent, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
            },
            text = {
                Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                    Text(subtitle, color = TextPrimary, textAlign = TextAlign.Center)
                }
            },
            confirmButton = {
                NeonGradientButton(
                    text = "عالیه!",
                    onClick = onDismissDropResult,
                    modifier = Modifier.testTag("drop_result_ok_button")
                )
            }
        )
    }
}
