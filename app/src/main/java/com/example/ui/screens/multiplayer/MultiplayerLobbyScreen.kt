package com.example.ui.screens.multiplayer

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ExitToApp
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.QrCode2
import androidx.compose.material.icons.filled.SportsKabaddi
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.game.lan.LanConnectionState
import com.example.game.lan.LanConstants
import com.example.game.lan.LanMatchMode
import com.example.game.lan.LanPlayerInfo
import com.example.game.lan.LanRole
import com.example.game.lan.LanUiState
import com.example.game.lan.PvpWinCondition
import com.example.game.lan.QrCodeCanvas
import com.example.model.DifficultyLevel
import com.example.ui.components.GlassCard
import com.example.ui.components.NeonGradientButton
import com.example.ui.theme.CyberVoid
import com.example.ui.theme.ElectricBlue
import com.example.ui.theme.NeonAmber
import com.example.ui.theme.NeonCyan
import com.example.ui.theme.NeonGreen
import com.example.ui.theme.TacticalRed
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.util.PersianUtils.fa

@Composable
fun MultiplayerLobbyScreen(
    uiState: LanUiState,
    onToggleReady: () -> Unit,
    onSelectMode: (LanMatchMode) -> Unit,
    onSelectWinCondition: (PvpWinCondition) -> Unit,
    onSelectDuration: (Int) -> Unit,
    onSelectDifficulty: (DifficultyLevel) -> Unit,
    onKickPlayer: (String) -> Unit,
    onStartMatch: () -> Unit,
    onLeaveRoom: () -> Unit
) {
    val context = LocalContext.current
    val room = uiState.room
    val isHost = uiState.role == LanRole.HOST
    val me = room.players.firstOrNull { it.playerId == uiState.localPlayerId }
    val connectedCount = room.players.count { it.isConnected }
    val allReady = connectedCount >= LanConstants.LAN_MIN_PLAYERS &&
        room.players.filter { it.isConnected }.all { it.isReady || it.isHost }
    val remainingSlots = (room.maxPlayers - room.players.size).coerceAtLeast(0)

    val headerBlock: @Composable () -> Unit = {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = if (isHost) "اتاق شما (میزبان)" else "اتاق نبرد آفلاین",
                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                    color = TextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "ظرفیت باقی‌مانده: ${remainingSlots.fa()} نفر • ${uiState.connectionState.titleFa}",
                    style = MaterialTheme.typography.bodySmall,
                    color = if (uiState.connectionState == LanConnectionState.CONNECTED) NeonGreen else NeonAmber,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            IconButton(
                onClick = onLeaveRoom,
                modifier = Modifier.testTag("mp_lobby_leave_btn")
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ExitToApp,
                    contentDescription = "خروج از اتاق",
                    tint = TacticalRed
                )
            }
        }
    }

    val bannerBlock: @Composable () -> Unit = {
        if (uiState.statusBannerFa != null || uiState.errorFa != null) {
            val isErr = uiState.errorFa != null
            GlassCard(
                borderColor = if (isErr) TacticalRed else NeonAmber,
                containerColor = if (isErr) TacticalRed.copy(alpha = 0.14f) else NeonAmber.copy(alpha = 0.14f),
                cornerRadius = 12.dp
            ) {
                Text(
                    text = uiState.errorFa ?: uiState.statusBannerFa.orEmpty(),
                    style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Bold),
                    color = TextPrimary,
                    modifier = Modifier.padding(10.dp)
                )
            }
        }
    }

    val qrPairingCard: @Composable (Boolean) -> Unit = { compact ->
        GlassCard(
            borderColor = NeonCyan.copy(alpha = 0.55f),
            cornerRadius = 16.dp
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                QrCodeCanvas(
                    payload = uiState.qrPayload,
                    modifier = Modifier.size(if (compact) 84.dp else 106.dp)
                )
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(Icons.Default.QrCode2, contentDescription = null, tint = NeonCyan, modifier = Modifier.size(16.dp))
                        Text("کد ۴ حرفی اتاق", style = MaterialTheme.typography.labelMedium, color = TextSecondary)
                    }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = room.roomCode,
                            style = MaterialTheme.typography.headlineSmall.copy(
                                fontWeight = FontWeight.ExtraBold,
                                letterSpacing = 3.sp
                            ),
                            color = NeonCyan
                        )
                        IconButton(
                            onClick = {
                                val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                                cm?.setPrimaryClip(ClipData.newPlainText("RedlineRoom", uiState.qrPayload))
                                Toast.makeText(context, "کد و اطلاعات اتاق کپی شد", Toast.LENGTH_SHORT).show()
                            }
                        ) {
                            Icon(Icons.Default.ContentCopy, contentDescription = "کپی اطلاعات اتاق", tint = NeonAmber)
                        }
                    }
                    Text(
                        text = "IP میزبان: ${room.hostIp}:${room.hostPort}",
                        style = MaterialTheme.typography.labelSmall,
                        color = TextSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "برای اتصال دستی از کد یا IP بالا استفاده کنید.",
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.5.sp),
                        color = NeonAmber.copy(alpha = 0.85f),
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }

    val modeSelectorBlock: @Composable () -> Unit = {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(
                text = "حالت بازی چندنفره",
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                color = TextPrimary
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                LanMatchMode.entries.forEach { mode ->
                    val selected = room.matchMode == mode
                    val accent = if (mode == LanMatchMode.COOP) NeonGreen else TacticalRed
                    GlassCard(
                        borderColor = if (selected) accent else Color(0x332979FF),
                        containerColor = if (selected) accent.copy(alpha = 0.16f) else Color(0xAA0C1D36),
                        cornerRadius = 14.dp,
                        onClick = if (isHost) { { onSelectMode(mode) } } else null,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("mp_mode_${mode.id}")
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 8.dp, vertical = 8.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(3.dp)
                        ) {
                            Icon(
                                imageVector = if (mode == LanMatchMode.COOP) Icons.Default.Groups else Icons.Default.SportsKabaddi,
                                contentDescription = mode.titleFa,
                                tint = if (selected) accent else TextSecondary,
                                modifier = Modifier.size(20.dp)
                            )
                            Text(
                                text = mode.titleFa,
                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                color = if (selected) TextPrimary else TextSecondary,
                                maxLines = 1
                            )
                            Text(
                                text = mode.descFa,
                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.5.sp),
                                color = TextSecondary,
                                textAlign = TextAlign.Center,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }
    }

    val modeConfigBlock: @Composable () -> Unit = {
        GlassCard(borderColor = Color(0x442979FF), cornerRadius = 14.dp) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(10.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (room.matchMode == LanMatchMode.COOP) {
                    Text("درجه سختی همکاری (Co-op)", style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold), color = TextPrimary)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        DifficultyLevel.entries.forEach { d ->
                            val sel = room.difficulty == d
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(if (sel) d.accentColor.copy(alpha = 0.24f) else Color(0xFF0A1A30))
                                    .border(1.dp, if (sel) d.accentColor else Color(0x332979FF), RoundedCornerShape(10.dp))
                                    .clickable(enabled = isHost) { onSelectDifficulty(d) },
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = d.titleFa,
                                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                    color = if (sel) d.accentColor else TextSecondary
                                )
                            }
                        }
                    }
                } else {
                    Text("شرط برد و زمان رقابت (PvP)", style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold), color = TextPrimary)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        PvpWinCondition.entries.forEach { cond ->
                            val sel = room.winCondition == cond
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(if (sel) TacticalRed.copy(alpha = 0.24f) else Color(0xFF0A1A30))
                                    .border(1.dp, if (sel) TacticalRed else Color(0x332979FF), RoundedCornerShape(10.dp))
                                    .clickable(enabled = isHost) { onSelectWinCondition(cond) },
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = cond.titleFa,
                                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                    color = if (sel) TacticalRed else TextSecondary
                                )
                            }
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(90, 180, 240).forEach { sec ->
                            val sel = room.matchDurationSec == sec
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(if (sel) NeonCyan.copy(alpha = 0.20f) else Color(0xFF0A1A30))
                                    .border(1.dp, if (sel) NeonCyan else Color(0x332979FF), RoundedCornerShape(10.dp))
                                    .clickable(enabled = isHost) { onSelectDuration(sec) },
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = "${sec.fa()} ثانیه",
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                    color = if (sel) NeonCyan else TextSecondary
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    val bottomActionsBlock: @Composable () -> Unit = {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            NeonGradientButton(
                text = if (me?.isReady == true) "آماده هستم (لغو آمادگی)" else "اعلام آمادگی",
                icon = Icons.Default.CheckCircle,
                colors = if (me?.isReady == true) listOf(NeonGreen, Color(0xFF00B248)) else listOf(ElectricBlue, NeonCyan),
                contentColor = CyberVoid,
                onClick = onToggleReady,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("mp_ready_btn")
            )

            if (isHost) {
                NeonGradientButton(
                    text = if (allReady) "شروع نبرد (${room.matchMode.titleFa})" else "در انتظار آمادگی حداقل ۲ بازیکن...",
                    icon = Icons.Default.PlayArrow,
                    colors = listOf(NeonCyan, ElectricBlue),
                    enabled = allReady,
                    onClick = onStartMatch,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("mp_start_match_btn")
                )
            }
        }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val isLandscape = maxWidth >= 560.dp && maxWidth > maxHeight
        if (isLandscape) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 14.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                headerBlock()
                bannerBlock()
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Column(
                        modifier = Modifier
                            .weight(1.02f)
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        qrPairingCard(true)
                        modeSelectorBlock()
                        modeConfigBlock()
                    }
                    Column(
                        modifier = Modifier.weight(0.98f),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = "بازیکنان اتاق (${room.players.size.fa()}/${room.maxPlayers.fa()})",
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                            color = TextPrimary
                        )
                        LazyColumn(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            items(room.players, key = { it.playerId }) { player ->
                                LobbyPlayerCard(
                                    player = player,
                                    isLocal = player.playerId == uiState.localPlayerId,
                                    canKick = isHost && !player.isHost,
                                    onKick = { onKickPlayer(player.playerId) }
                                )
                            }
                        }
                        bottomActionsBlock()
                    }
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                item { headerBlock() }
                if (uiState.statusBannerFa != null || uiState.errorFa != null) {
                    item { bannerBlock() }
                }
                item { qrPairingCard(false) }
                item { modeSelectorBlock() }
                item { modeConfigBlock() }
                item {
                    Text(
                        text = "بازیکنان اتاق (${room.players.size.fa()}/${room.maxPlayers.fa()})",
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                        color = TextPrimary
                    )
                }
                items(room.players, key = { it.playerId }) { player ->
                    LobbyPlayerCard(
                        player = player,
                        isLocal = player.playerId == uiState.localPlayerId,
                        canKick = isHost && !player.isHost,
                        onKick = { onKickPlayer(player.playerId) }
                    )
                }
                item { bottomActionsBlock() }
            }
        }
    }
}

@Composable
private fun LobbyPlayerCard(
    player: LanPlayerInfo,
    isLocal: Boolean,
    canKick: Boolean,
    onKick: () -> Unit
) {
    GlassCard(
        borderColor = when {
            !player.isConnected -> NeonAmber.copy(alpha = 0.55f)
            player.isReady -> NeonGreen.copy(alpha = 0.55f)
            else -> Color(0x332979FF)
        },
        cornerRadius = 14.dp
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(10.dp)
                    .clip(CircleShape)
                    .background(if (player.isConnected) NeonGreen else NeonAmber)
            )
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = player.callsign + if (isLocal) " (شما)" else "",
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                        color = TextPrimary
                    )
                    if (player.isHost) {
                        Icon(Icons.Default.Star, contentDescription = "میزبان", tint = NeonAmber, modifier = Modifier.size(16.dp))
                    }
                }
                Text(
                    text = "سلاح: ${player.weaponCode} • ${if (player.isConnected) "متصل" else "در انتظار اتصال مجدد"}",
                    style = MaterialTheme.typography.labelSmall,
                    color = TextSecondary
                )
            }
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .background(if (player.isReady) NeonGreen.copy(alpha = 0.18f) else NeonAmber.copy(alpha = 0.14f))
                    .padding(horizontal = 8.dp, vertical = 4.dp)
            ) {
                Text(
                    text = if (player.isReady) "آماده" else "منتظر",
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                    color = if (player.isReady) NeonGreen else NeonAmber
                )
            }
            if (canKick) {
                IconButton(onClick = onKick) {
                    Icon(Icons.Default.Close, contentDescription = "اخراج بازیکن", tint = TacticalRed)
                }
            }
        }
    }
}
