package com.example.ui.screens

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.ui.theme.CyberVoid
import com.example.ui.theme.ElectricBlue
import com.example.ui.theme.NeonCyan
import com.example.ui.theme.TacticalRed
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.util.PersianUtils.toPersianDigits
import kotlinx.coroutines.delay

@Composable
fun SplashScreen(onFinished: () -> Unit) {
    val progress = remember { Animatable(0f) }
    val logoAlpha = remember { Animatable(0f) }
    val logoScale = remember { Animatable(0.75f) }

    val infinite = rememberInfiniteTransition(label = "splash_anim")
    val radarRotation by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(2200, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "radar_rot"
    )
    val scanLineY by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(1800, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "scan_line"
    )
    val pulse by infinite.animateFloat(
        initialValue = 0.88f,
        targetValue = 1.08f,
        animationSpec = infiniteRepeatable(
            animation = tween(900, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "pulse"
    )

    LaunchedEffect(Unit) {
        logoAlpha.animateTo(1f, tween(650))
    }
    LaunchedEffect(Unit) {
        logoScale.animateTo(1f, tween(750, easing = FastOutSlowInEasing))
    }
    LaunchedEffect(Unit) {
        progress.animateTo(1f, tween(durationMillis = 3000, easing = LinearEasing))
        delay(40L)
        onFinished()
    }

    Box(modifier = Modifier.fillMaxSize().background(CyberVoid)) {
        Image(
            painter = painterResource(id = R.drawable.img_splash_bg),
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize().alpha(0.72f)
        )

        // Vertical gradient vignette for crystal-clear typography
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        colors = listOf(
                            CyberVoid.copy(alpha = 0.55f),
                            CyberVoid.copy(alpha = 0.35f),
                            CyberVoid.copy(alpha = 0.88f)
                        )
                    )
                )
        )

        // Full-screen animated holographic laser scan line
        Canvas(modifier = Modifier.fillMaxSize()) {
            val y = size.height * scanLineY
            drawRect(
                brush = Brush.verticalGradient(
                    colors = listOf(
                        Color.Transparent,
                        NeonCyan.copy(alpha = 0.25f),
                        Color.Transparent
                    ),
                    startY = y - 80f,
                    endY = y + 80f
                ),
                topLeft = Offset(0f, y - 80f),
                size = Size(size.width, 160f)
            )
            drawLine(
                color = NeonCyan.copy(alpha = 0.65f),
                start = Offset(0f, y),
                end = Offset(size.width, y),
                strokeWidth = 2.5f
            )
        }

        val pct = (progress.value * 100).toInt().coerceIn(0, 100)

        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .safeDrawingPadding()
        ) {
            val isLandscape = maxWidth > maxHeight
            val radarSize = if (isLandscape) 156.dp else 180.dp
            val emblemSize = if (isLandscape) 92.dp else 106.dp

            val radarEmblem: @Composable () -> Unit = {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(radarSize)
                        .alpha(logoAlpha.value)
                        .scale(logoScale.value)
                ) {
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        val radius = size.minDimension / 2f
                        val center = Offset(size.width / 2f, size.height / 2f)

                        // Outer tactical ring
                        drawCircle(
                            color = ElectricBlue.copy(alpha = 0.45f),
                            radius = radius,
                            style = Stroke(width = 3f)
                        )
                        // Rotating arc brackets
                        rotate(radarRotation, pivot = center) {
                            drawArc(
                                color = NeonCyan,
                                startAngle = 0f,
                                sweepAngle = 68f,
                                useCenter = false,
                                topLeft = Offset(center.x - radius + 6f, center.y - radius + 6f),
                                size = Size((radius - 6f) * 2, (radius - 6f) * 2),
                                style = Stroke(width = 6f, cap = StrokeCap.Round)
                            )
                            drawArc(
                                color = TacticalRed,
                                startAngle = 180f,
                                sweepAngle = 52f,
                                useCenter = false,
                                topLeft = Offset(center.x - radius + 6f, center.y - radius + 6f),
                                size = Size((radius - 6f) * 2, (radius - 6f) * 2),
                                style = Stroke(width = 5f, cap = StrokeCap.Round)
                            )
                        }
                        // Inner counter-rotating dashed ring
                        rotate(-radarRotation * 0.7f, pivot = center) {
                            drawCircle(
                                color = NeonCyan.copy(alpha = 0.35f),
                                radius = radius * 0.74f,
                                style = Stroke(width = 2f)
                            )
                        }
                    }

                    Box(
                        modifier = Modifier
                            .size(emblemSize)
                            .scale(pulse)
                            .clip(CircleShape)
                            .border(2.dp, NeonCyan.copy(alpha = 0.85f), CircleShape)
                    ) {
                        Image(
                            painter = painterResource(id = R.drawable.img_launcher_icon),
                            contentDescription = stringResource(R.string.app_name),
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                }
            }

            val loadingFooter: @Composable (Modifier) -> Unit = { footerMod ->
                Column(
                    modifier = footerMod,
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = "در حال آماده‌سازی سنسورها و سیستم لیزر... ${toPersianDigits(pct.toString())}٪",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary,
                        textAlign = TextAlign.Center
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(8.dp)
                            .clip(CircleShape)
                            .background(Color(0xFF0C2038))
                            .border(1.dp, NeonCyan.copy(alpha = 0.4f), CircleShape)
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(progress.value.coerceIn(0.02f, 1f))
                                .height(8.dp)
                                .clip(CircleShape)
                                .background(
                                    Brush.horizontalGradient(
                                        colors = listOf(ElectricBlue, NeonCyan, TacticalRed)
                                    )
                                )
                        )
                    }
                    Spacer(modifier = Modifier.height(if (isLandscape) 12.dp else 18.dp))
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(12.dp))
                            .background(Color(0x880B1D36))
                            .border(1.dp, ElectricBlue.copy(alpha = 0.4f), RoundedCornerShape(12.dp))
                            .padding(horizontal = 16.dp, vertical = 7.dp)
                    ) {
                        Text(
                            text = stringResource(R.string.developer_name),
                            style = MaterialTheme.typography.labelMedium,
                            color = TextPrimary
                        )
                    }
                }
            }

            if (isLandscape) {
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 36.dp, vertical = 20.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(36.dp, Alignment.CenterHorizontally)
                ) {
                    radarEmblem()
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .widthIn(max = 420.dp)
                            .alpha(logoAlpha.value),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        Text(
                            text = stringResource(R.string.app_name),
                            style = MaterialTheme.typography.headlineLarge.copy(fontWeight = FontWeight.Bold),
                            color = TextPrimary,
                            textAlign = TextAlign.Center
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = stringResource(R.string.app_tagline),
                            style = MaterialTheme.typography.titleSmall,
                            color = NeonCyan,
                            textAlign = TextAlign.Center
                        )
                        Spacer(modifier = Modifier.height(22.dp))
                        loadingFooter(Modifier.fillMaxWidth())
                    }
                }
            } else {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 28.dp, vertical = 32.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.SpaceBetween
                ) {
                    Spacer(modifier = Modifier.height(12.dp))

                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier
                            .alpha(logoAlpha.value)
                            .scale(logoScale.value)
                    ) {
                        radarEmblem()
                        Spacer(modifier = Modifier.height(26.dp))
                        Text(
                            text = stringResource(R.string.app_name),
                            style = MaterialTheme.typography.headlineLarge.copy(fontWeight = FontWeight.Bold),
                            color = TextPrimary,
                            textAlign = TextAlign.Center
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = stringResource(R.string.app_tagline),
                            style = MaterialTheme.typography.titleSmall,
                            color = NeonCyan,
                            textAlign = TextAlign.Center
                        )
                    }

                    loadingFooter(Modifier.fillMaxWidth())
                }
            }
        }
    }
}
