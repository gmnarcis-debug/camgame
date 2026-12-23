package com.example.ui.screens

import androidx.compose.foundation.Image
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.StarRate
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.ui.components.GlassCard
import com.example.ui.components.NeonGradientButton
import com.example.ui.theme.CyberVoid
import com.example.ui.theme.ElectricBlue
import com.example.ui.theme.NeonAmber
import com.example.ui.theme.NeonCyan
import com.example.ui.theme.TacticalRed
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.util.PersianUtils

@Composable
fun AboutScreen(modifier: Modifier = Modifier) {
    val context = LocalContext.current

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 20.dp, bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // Brand emblem header
        item {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Box(
                    modifier = Modifier
                        .size(98.dp)
                        .clip(CircleShape)
                        .border(2.dp, NeonCyan, CircleShape)
                ) {
                    Image(
                        painter = painterResource(id = R.drawable.img_launcher_icon),
                        contentDescription = stringResource(R.string.app_name),
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                }
                Spacer(modifier = Modifier.height(14.dp))
                Text(
                    text = stringResource(R.string.app_name),
                    style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.Bold),
                    color = TextPrimary,
                    textAlign = TextAlign.Center
                )
                Text(
                    text = "نسخه ۱.۰  •  ${stringResource(R.string.app_tagline)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = NeonCyan
                )
            }
        }

        // User-friendly Persian app description
        item {
            GlassCard(
                borderColor = NeonCyan.copy(alpha = 0.55f),
                cornerRadius = 22.dp,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(18.dp)) {
                    Text(
                        text = "درباره بازی",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        color = NeonCyan
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = stringResource(R.string.about_description),
                        style = MaterialTheme.typography.bodyLarge,
                        color = TextPrimary,
                        textAlign = TextAlign.Start
                    )
                }
            }
        }

        // Developer & Manager credits
        item {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                InfoRowCard(
                    icon = Icons.Default.Code,
                    label = "توسعه‌دهنده",
                    value = stringResource(R.string.developer_name),
                    accent = ElectricBlue
                )
                InfoRowCard(
                    icon = Icons.Default.Person,
                    label = "مدیریت",
                    value = stringResource(R.string.manager_name),
                    accent = NeonCyan
                )
            }
        }

        // Action buttons: Hidden support email, Myket review, More apps
        item {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                NeonGradientButton(
                    text = stringResource(R.string.btn_contact_support),
                    icon = Icons.Default.Email,
                    colors = listOf(ElectricBlue, NeonCyan),
                    contentColor = CyberVoid,
                    onClick = { PersianUtils.openHiddenSupportEmail(context) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("about_support_button")
                )
                Text(
                    text = stringResource(R.string.support_hint),
                    style = MaterialTheme.typography.labelSmall,
                    color = TextSecondary,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth()
                )

                Spacer(modifier = Modifier.height(2.dp))

                NeonGradientButton(
                    text = stringResource(R.string.btn_rate_myket),
                    icon = Icons.Default.StarRate,
                    colors = listOf(NeonAmber, Color(0xFFFF8F00)),
                    contentColor = CyberVoid,
                    onClick = { PersianUtils.openMyketComment(context) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("about_rate_myket_button")
                )

                NeonGradientButton(
                    text = stringResource(R.string.btn_more_apps),
                    icon = Icons.Default.Apps,
                    colors = listOf(TacticalRed, Color(0xFFD81B60)),
                    contentColor = TextPrimary,
                    onClick = { PersianUtils.openMoreApps(context) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("about_more_apps_button")
                )
            }
        }
    }
}

@Composable
private fun InfoRowCard(
    icon: ImageVector,
    label: String,
    value: String,
    accent: Color
) {
    GlassCard(
        borderColor = accent.copy(alpha = 0.48f),
        cornerRadius = 18.dp,
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(icon, contentDescription = label, tint = accent, modifier = Modifier.size(26.dp))
            Spacer(modifier = Modifier.width(12.dp))
            Column {
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelMedium,
                    color = TextSecondary
                )
                Text(
                    text = value,
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    color = TextPrimary
                )
            }
        }
    }
}
