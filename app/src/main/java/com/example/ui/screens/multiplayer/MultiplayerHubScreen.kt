package com.example.ui.screens.multiplayer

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
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AddCircle
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.QrCode2
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material.icons.filled.WifiOff
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.game.lan.LanConstants
import com.example.game.lan.LanDiscoveredHost
import com.example.game.lan.LanProtocol
import com.example.game.lan.LanUiState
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
fun MultiplayerHubScreen(
    uiState: LanUiState,
    defaultCallsign: String,
    onCreateRoom: (callsign: String) -> Unit,
    onJoinRoom: (ip: String, port: Int, code: String, callsign: String) -> Unit,
    onJoinQrPayload: (raw: String, callsign: String) -> Unit,
    onRefreshScan: () -> Unit,
    onDismissError: () -> Unit,
    onBack: () -> Unit
) {
    var callsign by remember(defaultCallsign) { mutableStateOf(defaultCallsign.ifBlank { "بازیکن" }) }
    var roomCodeInput by remember { mutableStateOf("") }
    var manualIpInput by remember { mutableStateOf(uiState.localIpAddresses.firstOrNull()?.substringBeforeLast(".")?.plus(".1") ?: "192.168.43.1") }
    var qrPayloadInput by remember { mutableStateOf("") }
    var showQrPaste by remember { mutableStateOf(false) }

    val headerBlock: @Composable () -> Unit = {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            IconButton(
                onClick = onBack,
                modifier = Modifier.testTag("mp_hub_back")
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = "بازگشت",
                    tint = NeonCyan
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "نبرد چندنفره آفلاین",
                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                    color = TextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "بدون اینترنت • از طریق وای‌فای یا هات‌اسپات مشترک",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Box(
                modifier = Modifier
                    .size(38.dp)
                    .clip(CircleShape)
                    .background(NeonCyan.copy(alpha = 0.14f))
                    .border(1.dp, NeonCyan.copy(alpha = 0.45f), CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Default.Groups,
                    contentDescription = null,
                    tint = NeonCyan,
                    modifier = Modifier.size(20.dp)
                )
            }
        }
    }

    val networkBanner: @Composable () -> Unit = {
        val active = uiState.isLanAvailable
        GlassCard(
            borderColor = if (active) NeonGreen.copy(alpha = 0.55f) else NeonAmber.copy(alpha = 0.55f),
            containerColor = if (active) NeonGreen.copy(alpha = 0.08f) else NeonAmber.copy(alpha = 0.08f),
            cornerRadius = 14.dp
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = if (active) Icons.Default.Wifi else Icons.Default.WifiOff,
                    contentDescription = null,
                    tint = if (active) NeonGreen else NeonAmber,
                    modifier = Modifier.size(22.dp)
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (active) "شبکه محلی آماده است" else "اتصال وای‌فای یا هات‌اسپات شناسایی نشد",
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                        color = if (active) NeonGreen else NeonAmber,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = if (uiState.localIpAddresses.isNotEmpty()) {
                            "آدرس IP شما: ${uiState.localIpAddresses.first()}"
                        } else {
                            "هر دو گوشی را به یک وای‌فای یا هات‌اسپات میزبان وصل کنید"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                IconButton(onClick = onRefreshScan) {
                    Icon(
                        imageVector = Icons.Default.Refresh,
                        contentDescription = "به‌روزرسانی شبکه",
                        tint = NeonCyan
                    )
                }
            }
        }
    }

    val errorBanner: @Composable () -> Unit = {
        uiState.errorFa?.let { err ->
            GlassCard(
                borderColor = TacticalRed.copy(alpha = 0.65f),
                containerColor = TacticalRed.copy(alpha = 0.14f),
                cornerRadius = 12.dp,
                onClick = onDismissError
            ) {
                Text(
                    text = "$err  (برای بستن لمس کنید)",
                    style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Bold),
                    color = TextPrimary,
                    modifier = Modifier.padding(10.dp)
                )
            }
        }
    }

    val createRoomCard: @Composable () -> Unit = {
        GlassCard(
            borderColor = NeonCyan.copy(alpha = 0.45f),
            cornerRadius = 16.dp
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = "نام نمایشی در اتاق",
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                    color = TextPrimary
                )
                OutlinedTextField(
                    value = callsign,
                    onValueChange = { callsign = it.take(18) },
                    singleLine = true,
                    placeholder = { Text("نام شما", color = TextSecondary) },
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = NeonCyan,
                        unfocusedBorderColor = Color(0x552979FF),
                        focusedTextColor = TextPrimary,
                        unfocusedTextColor = TextPrimary
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("mp_callsign_input")
                )
                NeonGradientButton(
                    text = "ساخت اتاق جدید (میزبان)",
                    icon = Icons.Default.AddCircle,
                    colors = listOf(NeonCyan, ElectricBlue),
                    onClick = { onCreateRoom(callsign) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("mp_create_room_btn")
                )
                Text(
                    text = "ظرفیت اتاق ۲ تا ۴ بازیکن (Co-op / PvP) بدون نیاز به اینترنت.",
                    style = MaterialTheme.typography.labelSmall,
                    color = TextSecondary
                )
            }
        }
    }

    val manualJoinCard: @Composable () -> Unit = {
        GlassCard(
            borderColor = ElectricBlue.copy(alpha = 0.45f),
            cornerRadius = 16.dp
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "پیوستن با کد اتاق یا IP",
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                        color = TextPrimary
                    )
                    Row(
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .clip(RoundedCornerShape(10.dp))
                            .background(NeonCyan.copy(alpha = 0.14f))
                            .clickable { showQrPaste = !showQrPaste }
                            .padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.QrCode2,
                            contentDescription = "کد QR",
                            tint = NeonCyan,
                            modifier = Modifier.size(16.dp)
                        )
                        Text("QR متنی", style = MaterialTheme.typography.labelSmall, color = NeonCyan)
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = roomCodeInput,
                        onValueChange = { roomCodeInput = LanProtocol.normalizeRoomCode(it) },
                        label = { Text("کد ۴ حرفی") },
                        singleLine = true,
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = NeonCyan,
                            unfocusedBorderColor = Color(0x552979FF),
                            focusedTextColor = TextPrimary,
                            unfocusedTextColor = TextPrimary
                        ),
                        modifier = Modifier
                            .weight(0.9f)
                            .testTag("mp_join_code_input")
                    )
                    OutlinedTextField(
                        value = manualIpInput,
                        onValueChange = { manualIpInput = it.take(15) },
                        label = { Text("IP میزبان") },
                        singleLine = true,
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = NeonCyan,
                            unfocusedBorderColor = Color(0x552979FF),
                            focusedTextColor = TextPrimary,
                            unfocusedTextColor = TextPrimary
                        ),
                        modifier = Modifier
                            .weight(1.3f)
                            .testTag("mp_join_ip_input")
                    )
                }

                if (showQrPaste) {
                    OutlinedTextField(
                        value = qrPayloadInput,
                        onValueChange = { qrPayloadInput = it.take(90) },
                        label = { Text("متن اسکن‌شده QR") },
                        singleLine = true,
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = NeonAmber,
                            unfocusedBorderColor = Color(0x55FFC400),
                            focusedTextColor = TextPrimary,
                            unfocusedTextColor = TextPrimary
                        ),
                        modifier = Modifier.fillMaxWidth()
                    )
                    NeonGradientButton(
                        text = "پیوستن با متن QR",
                        icon = Icons.Default.QrCode2,
                        colors = listOf(NeonAmber, Color(0xFFFF8F00)),
                        contentColor = CyberVoid,
                        onClick = { onJoinQrPayload(qrPayloadInput, callsign) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                    )
                } else {
                    NeonGradientButton(
                        text = "پیوستن به اتاق",
                        colors = listOf(ElectricBlue, NeonCyan),
                        onClick = {
                            onJoinRoom(
                                manualIpInput,
                                LanConstants.LAN_TCP_PORT,
                                roomCodeInput,
                                callsign
                            )
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("mp_join_room_btn")
                    )
                }
            }
        }
    }

    val discoveredHeader: @Composable () -> Unit = {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = "اتاق‌های کشف‌شده (${uiState.discoveredHosts.size.fa()})",
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                color = TextPrimary
            )
            if (uiState.isDiscovering) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(14.dp),
                        strokeWidth = 2.dp,
                        color = NeonCyan
                    )
                    Text("در حال جستجو...", style = MaterialTheme.typography.labelSmall, color = NeonCyan)
                }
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
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(modifier = Modifier.weight(1.05f)) { headerBlock() }
                    Box(modifier = Modifier.weight(0.95f)) { networkBanner() }
                }
                errorBanner()
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        createRoomCard()
                        manualJoinCard()
                    }
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        discoveredHeader()
                        if (uiState.discoveredHosts.isEmpty()) {
                            GlassCard(
                                borderColor = Color(0x332979FF),
                                cornerRadius = 14.dp
                            ) {
                                Text(
                                    text = "هنوز اتاقی پیدا نشد. اگر روی هات‌اسپات هستید و نام اتاق ظاهر نشد، از کادر «پیوستن با کد اتاق یا IP» استفاده کنید.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = TextSecondary,
                                    modifier = Modifier.padding(14.dp)
                                )
                            }
                        } else {
                            LazyColumn(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                                contentPadding = PaddingValues(bottom = 10.dp)
                            ) {
                                items(uiState.discoveredHosts, key = { "${it.hostIp}:${it.roomCode}" }) { host ->
                                    DiscoveredHostCard(
                                        host = host,
                                        onClick = { onJoinRoom(host.hostIp, host.tcpPort, host.roomCode, callsign) }
                                    )
                                }
                            }
                        }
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
                item { networkBanner() }
                if (uiState.errorFa != null) {
                    item { errorBanner() }
                }
                item { createRoomCard() }
                item { discoveredHeader() }
                if (uiState.discoveredHosts.isEmpty()) {
                    item {
                        GlassCard(
                            borderColor = Color(0x332979FF),
                            cornerRadius = 14.dp
                        ) {
                            Text(
                                text = "هنوز اتاقی پیدا نشد. اگر روی هات‌اسپات هستید و نام اتاق ظاهر نشد، از کادر «پیوستن با کد اتاق یا IP» پایین استفاده کنید.",
                                style = MaterialTheme.typography.bodySmall,
                                color = TextSecondary,
                                modifier = Modifier.padding(14.dp)
                            )
                        }
                    }
                } else {
                    items(uiState.discoveredHosts, key = { "${it.hostIp}:${it.roomCode}" }) { host ->
                        DiscoveredHostCard(
                            host = host,
                            onClick = { onJoinRoom(host.hostIp, host.tcpPort, host.roomCode, callsign) }
                        )
                    }
                }
                item { manualJoinCard() }
            }
        }
    }
}

@Composable
private fun DiscoveredHostCard(
    host: LanDiscoveredHost,
    onClick: () -> Unit
) {
    GlassCard(
        borderColor = NeonGreen.copy(alpha = 0.55f),
        cornerRadius = 16.dp,
        onClick = onClick
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(10.dp))
                    .background(NeonCyan.copy(alpha = 0.16f))
                    .padding(horizontal = 10.dp, vertical = 8.dp)
            ) {
                Text(
                    text = host.roomCode,
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontWeight = FontWeight.ExtraBold,
                        letterSpacing = 1.sp
                    ),
                    color = NeonCyan
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = host.hostName,
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                    color = TextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "${host.matchMode.titleFa} • ${host.hostIp}",
                    style = MaterialTheme.typography.labelSmall,
                    color = TextSecondary
                )
            }
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .background(NeonGreen.copy(alpha = 0.16f))
                    .padding(horizontal = 8.dp, vertical = 4.dp)
            ) {
                Text(
                    text = "${host.playerCount.fa()}/${host.maxPlayers.fa()}",
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                    color = NeonGreen
                )
            }
        }
    }
}
