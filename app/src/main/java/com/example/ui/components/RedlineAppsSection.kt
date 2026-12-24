package com.example.ui.components

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Verified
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
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.model.RedlineAppItem
import com.example.model.RedlineApps
import com.example.ui.theme.CyberVoid
import com.example.ui.theme.NeonCyan
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import kotlinx.coroutines.delay

/**
 * Resolves a drawable resource name placed in `app/src/main/res/drawable/`.
 * Returns 0 when the real image asset has not been supplied yet.
 */
@Composable
private fun rememberDrawableResId(resourceName: String): Int {
    val context = LocalContext.current
    return remember(context, resourceName) {
        context.resources.getIdentifier(resourceName, "drawable", context.packageName)
    }
}

/**
 * Renders the product's real icon from `res/drawable/` when bundled
 * (`ic_app_simyar`, `ic_app_studentsuite`, `ic_app_vebino`, `ic_app_kiseh`).
 * Until those PNGs are supplied, shows a clean accent-matched category symbol.
 */
@Composable
fun RedlineAppIconBadge(
    app: RedlineAppItem,
    size: Dp = 44.dp,
    cornerRadius: Dp = 13.dp,
    modifier: Modifier = Modifier
) {
    val realResId = rememberDrawableResId(app.iconDrawableName)
    val shape = RoundedCornerShape(cornerRadius)

    Box(
        modifier = modifier
            .size(size)
            .shadow(
                elevation = 6.dp,
                shape = shape,
                ambientColor = app.accentColor.copy(alpha = 0.4f),
                spotColor = app.accentColor.copy(alpha = 0.45f)
            )
            .clip(shape)
            .background(
                Brush.linearGradient(
                    colors = listOf(
                        app.accentColor.copy(alpha = 0.30f),
                        Color(0xF008162B)
                    )
                )
            )
            .border(1.2.dp, app.accentColor.copy(alpha = 0.8f), shape),
        contentAlignment = Alignment.Center
    ) {
        if (realResId != 0) {
            Image(
                painter = painterResource(id = realResId),
                contentDescription = app.titleFa,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxSize()
                    .clip(shape)
            )
        } else {
            Icon(
                imageVector = app.fallbackIcon,
                contentDescription = app.titleFa,
                tint = app.accentColor,
                modifier = Modifier.size(size * 0.56f)
            )
        }
    }
}

/**
 * Permanent full-width visual showcase of all four Redline Soft products on the main lobby screen.
 * 100% offline-ready, zero ad SDKs, zero tracking, zero fabricated screenshots or icons.
 * Real assets plug in automatically once dropped into `app/src/main/res/drawable/`.
 */
@Composable
fun RedlineAppsSection(
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val apps = RedlineApps.all

    Column(
        modifier = modifier
            .fillMaxWidth()
            .testTag("redline_apps_section"),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // Section Header
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 6.dp, bottom = 2.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(NeonCyan.copy(alpha = 0.16f))
                            .border(1.dp, NeonCyan.copy(alpha = 0.5f), RoundedCornerShape(10.dp)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.Apps,
                            contentDescription = null,
                            tint = NeonCyan,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(10.dp))
                    Column {
                        Text(
                            text = "اپلیکیشن‌های رسمی ردلاین سافت",
                            style = MaterialTheme.typography.titleMedium.copy(
                                fontWeight = FontWeight.Bold,
                                fontSize = 15.5.sp
                            ),
                            color = TextPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "محصولات واقعی تیم توسعه‌دهنده • کافه‌بازار",
                            style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.sp),
                            color = TextSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .background(NeonCyan.copy(alpha = 0.12f))
                        .border(0.9.dp, NeonCyan.copy(alpha = 0.45f), RoundedCornerShape(10.dp))
                        .padding(horizontal = 9.dp, vertical = 4.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Default.Verified,
                            contentDescription = null,
                            tint = NeonCyan,
                            modifier = Modifier.size(13.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = "۴ محصول",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontWeight = FontWeight.Bold,
                                fontSize = 10.5.sp
                            ),
                            color = NeonCyan
                        )
                    }
                }
            }
        }

        // Adaptive visual showcase cards: 2 columns on wide screens (>= 560.dp), 1 column on narrow phones
        BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
            val useTwoColumns = maxWidth >= 560.dp
            if (useTwoColumns) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    apps.chunked(2).forEachIndexed { rowIdx, rowApps ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            rowApps.forEachIndexed { colIdx, app ->
                                RedlineShowcaseCard(
                                    app = app,
                                    index = rowIdx * 2 + colIdx,
                                    onOpen = { RedlineApps.openInCafeBazaar(context, app) },
                                    compactBanner = true,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                            if (rowApps.size == 1) {
                                Spacer(modifier = Modifier.weight(1f))
                            }
                        }
                    }
                }
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    apps.forEachIndexed { index, app ->
                        RedlineShowcaseCard(
                            app = app,
                            index = index,
                            onOpen = { RedlineApps.openInCafeBazaar(context, app) }
                        )
                    }
                }
            }
        }

        // Honest offline footer note
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .background(Color(0x88181B28))
                .border(0.8.dp, NeonCyan.copy(alpha = 0.25f), RoundedCornerShape(14.dp))
                .padding(horizontal = 12.dp, vertical = 10.dp)
        ) {
            Text(
                text = "لینک‌های بالا به‌صورت مستقیم و آفلاین به صفحه رسمی محصولات در کافه‌بازار متصل هستند؛ بدون SDK تبلیغاتی و بدون ردیابی.",
                style = MaterialTheme.typography.bodySmall.copy(
                    fontSize = 10.5.sp,
                    lineHeight = 16.sp
                ),
                color = TextSecondary,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun RedlineShowcaseCard(
    app: RedlineAppItem,
    index: Int,
    onOpen: () -> Unit,
    compactBanner: Boolean = false,
    modifier: Modifier = Modifier
) {
    // Staggered entrance animation
    var entered by remember { mutableStateOf(false) }
    LaunchedEffect(app.id) {
        delay(index * 90L)
        entered = true
    }

    val entranceAlpha by animateFloatAsState(
        targetValue = if (entered) 1f else 0f,
        animationSpec = tween(durationMillis = 420, easing = FastOutSlowInEasing),
        label = "card_alpha_${app.id}"
    )
    val entranceOffsetY by animateFloatAsState(
        targetValue = if (entered) 0f else 34f,
        animationSpec = tween(durationMillis = 460, easing = FastOutSlowInEasing),
        label = "card_offset_${app.id}"
    )

    // Interactive press animation
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val pressScale by animateFloatAsState(
        targetValue = if (isPressed) 0.976f else 1f,
        animationSpec = spring(dampingRatio = 0.65f, stiffness = 500f),
        label = "card_press_${app.id}"
    )

    val cardShape = RoundedCornerShape(22.dp)

    Column(
        modifier = modifier
            .fillMaxWidth()
            .graphicsLayer {
                alpha = entranceAlpha
                translationY = entranceOffsetY
                scaleX = pressScale
                scaleY = pressScale
            }
            .shadow(
                elevation = 12.dp,
                shape = cardShape,
                ambientColor = app.accentColor.copy(alpha = 0.30f),
                spotColor = app.accentColor.copy(alpha = 0.40f)
            )
            .clip(cardShape)
            .background(
                Brush.verticalGradient(
                    colors = listOf(
                        Color(0xF50B1C36),
                        Color(0xF8071225)
                    )
                )
            )
            .border(
                width = 1.25.dp,
                brush = Brush.linearGradient(
                    colors = listOf(
                        app.accentColor.copy(alpha = 0.78f),
                        app.secondaryColor.copy(alpha = 0.42f),
                        app.accentColor.copy(alpha = 0.25f)
                    )
                ),
                shape = cardShape
            )
            .clickable(
                interactionSource = interactionSource,
                indication = androidx.compose.material3.ripple(
                    color = app.accentColor.copy(alpha = 0.28f)
                ),
                onClick = onOpen
            )
            .testTag("redline_app_card_${app.id}")
    ) {
        // 1) Rich Promo Banner + Real In-App Screenshot Phone Preview
        RedlineHeroBannerArea(app = app, compact = compactBanner)

        // 2) Headline, Real Description, Verified Feature Chips & Compact CTA Button
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            // Catchy exclusive headline with accent bar
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .width(3.dp)
                        .height(18.dp)
                        .clip(RoundedCornerShape(4.dp))
                        .background(
                            Brush.verticalGradient(
                                colors = listOf(app.accentColor, app.secondaryColor)
                            )
                        )
                )
                Spacer(modifier = Modifier.width(7.dp))
                Text(
                    text = app.headlineFa,
                    style = MaterialTheme.typography.titleSmall.copy(
                        fontWeight = FontWeight.Bold,
                        fontSize = 12.5.sp,
                        lineHeight = 18.sp
                    ),
                    color = TextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            // Realistic product description
            Text(
                text = app.descriptionFa,
                style = MaterialTheme.typography.bodySmall.copy(
                    fontSize = 11.2.sp,
                    lineHeight = 16.5.sp
                ),
                color = TextSecondary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )

            // Verified features shown as compact visual chips
            if (app.featuresFa.isNotEmpty()) {
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    app.featuresFa.take(3).forEach { feature ->
                        RedlineFeaturePill(
                            text = feature,
                            accentColor = app.accentColor
                        )
                    }
                }
            }

            // Compact accessible download button (48.dp min touch target)
            RedlineDownloadCtaButton(
                app = app,
                onClick = onOpen
            )
        }
    }
}

@Composable
private fun RedlineHeroBannerArea(
    app: RedlineAppItem,
    compact: Boolean = false
) {
    val bannerResId = rememberDrawableResId(app.bannerDrawableName)
    val iconResId = rememberDrawableResId(app.iconDrawableName)

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(if (compact) 106.dp else 124.dp)
            .clip(RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp))
            .background(
                Brush.linearGradient(
                    colors = listOf(
                        app.accentColor.copy(alpha = 0.28f),
                        app.secondaryColor.copy(alpha = 0.34f),
                        Color(0xFF061121)
                    )
                )
            )
    ) {
        if (bannerResId != 0) {
            Image(
                painter = painterResource(id = bannerResId),
                contentDescription = "بنر تبلیغاتی ${app.titleFa}",
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        } else if (iconResId != 0) {
            // Fill the hero banner richly with the product's real official artwork (zero empty frames)
            Image(
                painter = painterResource(id = iconResId),
                contentDescription = "تصویر اصلی محصول ${app.titleFa}",
                contentScale = ContentScale.Crop,
                alpha = 0.42f,
                modifier = Modifier.fillMaxSize()
            )
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.radialGradient(
                            colors = listOf(
                                app.accentColor.copy(alpha = 0.22f),
                                Color(0x88061224)
                            )
                        )
                    )
            )
        }

        // Readability scrim over banner for crisp Persian text contrast
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        colors = listOf(
                            Color(0x40050E1C),
                            Color(0x8A061326),
                            Color(0xEE071429)
                        )
                    )
                )
        )

        // Category pill at top-start
        Row(
            modifier = Modifier
                .align(Alignment.TopStart)
                .padding(start = 12.dp, top = 10.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(Color(0xB8051123))
                .border(0.9.dp, app.accentColor.copy(alpha = 0.6f), RoundedCornerShape(8.dp))
                .padding(horizontal = 8.dp, vertical = 3.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(5.dp)
                    .clip(CircleShape)
                    .background(app.accentColor)
            )
            Spacer(modifier = Modifier.width(5.dp))
            Text(
                text = app.tagFa,
                style = MaterialTheme.typography.labelSmall.copy(
                    fontWeight = FontWeight.Bold,
                    fontSize = 9.5.sp
                ),
                color = app.accentColor,
                maxLines = 1
            )
        }

        // Official App Icon + Full Name anchored at bottom-start (safe end clearance for compact preview frame)
        Row(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .padding(start = 12.dp, bottom = 10.dp, end = 86.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            RedlineAppIconBadge(
                app = app,
                size = 42.dp,
                cornerRadius = 12.dp
            )
            Spacer(modifier = Modifier.width(9.dp))
            Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
                Text(
                    text = app.titleFa,
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 14.5.sp
                    ),
                    color = TextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "کافه‌بازار • رایگان",
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontSize = 9.5.sp,
                        fontWeight = FontWeight.Medium
                    ),
                    color = app.accentColor.copy(alpha = 0.92f),
                    maxLines = 1
                )
            }
        }

        // Real In-App Screenshot Phone Frame Preview anchored on the end side
        RedlineScreenshotFrame(
            app = app,
            modifier = Modifier
                .align(Alignment.CenterEnd)
                .padding(end = 12.dp, top = 10.dp, bottom = 10.dp)
        )

        // Subtle accent divider line along bottom of banner
        Box(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .height(1.dp)
                .background(
                    Brush.horizontalGradient(
                        colors = listOf(
                            Color.Transparent,
                            app.accentColor.copy(alpha = 0.55f),
                            Color.Transparent
                        )
                    )
                )
        )
    }
}

@Composable
private fun RedlineScreenshotFrame(
    app: RedlineAppItem,
    modifier: Modifier = Modifier
) {
    val shotResId = rememberDrawableResId(app.screenshotDrawableName)
    val iconResId = rememberDrawableResId(app.iconDrawableName)
    val frameShape = RoundedCornerShape(14.dp)

    Box(
        modifier = modifier
            .width(64.dp)
            .height(100.dp)
            .shadow(
                elevation = 10.dp,
                shape = frameShape,
                ambientColor = Color.Black.copy(alpha = 0.65f),
                spotColor = app.accentColor.copy(alpha = 0.45f)
            )
            .clip(frameShape)
            .background(Color(0xF0050E1C))
            .border(1.4.dp, app.accentColor.copy(alpha = 0.76f), frameShape)
            .padding(3.dp)
    ) {
        val screenShape = RoundedCornerShape(11.dp)
        if (shotResId != 0) {
            Image(
                painter = painterResource(id = shotResId),
                contentDescription = "اسکرین‌شات واقعی ${app.titleFa}",
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxSize()
                    .clip(screenShape)
            )
        } else {
            // Showcase the real official product icon cleanly inside the preview frame (zero empty boxes)
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .clip(screenShape)
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(
                                app.secondaryColor.copy(alpha = 0.34f),
                                Color(0xFF071326),
                                app.accentColor.copy(alpha = 0.18f)
                            )
                        )
                    )
                    .border(0.7.dp, app.accentColor.copy(alpha = 0.32f), screenShape)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 4.dp, vertical = 6.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    if (iconResId != 0) {
                        Image(
                            painter = painterResource(id = iconResId),
                            contentDescription = "آیکون رسمی ${app.titleFa}",
                            contentScale = ContentScale.Fit,
                            modifier = Modifier
                                .size(46.dp)
                                .clip(RoundedCornerShape(11.dp))
                        )
                    } else {
                        Icon(
                            imageVector = app.fallbackIcon,
                            contentDescription = app.titleFa,
                            tint = app.accentColor,
                            modifier = Modifier.size(30.dp)
                        )
                    }
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = app.titleFa,
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontSize = 7.5.sp,
                            fontWeight = FontWeight.Bold,
                            lineHeight = 9.5.sp
                        ),
                        color = TextPrimary,
                        textAlign = TextAlign.Center,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(4.dp))
                            .background(app.accentColor.copy(alpha = 0.20f))
                            .padding(horizontal = 4.dp, vertical = 1.dp)
                    ) {
                        Text(
                            text = "کافه‌بازار",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontSize = 7.5.sp,
                                fontWeight = FontWeight.Bold
                            ),
                            color = app.accentColor
                        )
                    }
                }
            }
        }

        // Tiny subtle top phone speaker/camera pill
        Box(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .padding(top = 4.dp)
                .width(22.dp)
                .height(3.dp)
                .clip(CircleShape)
                .background(Color.Black.copy(alpha = 0.55f))
        )
    }
}

@Composable
private fun RedlineFeaturePill(
    text: String,
    accentColor: Color
) {
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .background(accentColor.copy(alpha = 0.11f))
            .border(0.8.dp, accentColor.copy(alpha = 0.42f), RoundedCornerShape(8.dp))
            .padding(horizontal = 7.dp, vertical = 3.5.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = Icons.Default.CheckCircle,
            contentDescription = null,
            tint = accentColor,
            modifier = Modifier.size(11.dp)
        )
        Spacer(modifier = Modifier.width(4.dp))
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall.copy(
                fontSize = 9.5.sp,
                fontWeight = FontWeight.Medium
            ),
            color = TextPrimary.copy(alpha = 0.94f),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun RedlineDownloadCtaButton(
    app: RedlineAppItem,
    onClick: () -> Unit
) {
    val buttonInteraction = remember { MutableInteractionSource() }
    val pressed by buttonInteraction.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.97f else 1f,
        animationSpec = spring(dampingRatio = 0.65f, stiffness = 520f),
        label = "cta_press_${app.id}"
    )
    val shape = RoundedCornerShape(14.dp)

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(48.dp)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .shadow(
                elevation = 8.dp,
                shape = shape,
                ambientColor = app.accentColor.copy(alpha = 0.45f),
                spotColor = app.accentColor.copy(alpha = 0.55f)
            )
            .clip(shape)
            .background(
                Brush.horizontalGradient(
                    colors = listOf(app.accentColor, app.secondaryColor)
                )
            )
            .border(1.dp, Color.White.copy(alpha = 0.28f), shape)
            .clickable(
                interactionSource = buttonInteraction,
                indication = androidx.compose.material3.ripple(color = Color.White.copy(alpha = 0.35f)),
                onClick = onClick
            )
            .testTag("redline_app_cta_${app.id}"),
        contentAlignment = Alignment.Center
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
            modifier = Modifier.padding(horizontal = 14.dp)
        ) {
            Icon(
                imageVector = Icons.Default.Download,
                contentDescription = null,
                tint = CyberVoid,
                modifier = Modifier.size(20.dp)
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = "دانلود رایگان از کافه‌بازار",
                style = MaterialTheme.typography.labelLarge.copy(
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = 12.5.sp
                ),
                color = CyberVoid,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(modifier = Modifier.width(8.dp))
            Icon(
                imageVector = Icons.AutoMirrored.Filled.OpenInNew,
                contentDescription = "باز کردن صفحه ${app.titleFa} در کافه‌بازار",
                tint = CyberVoid,
                modifier = Modifier.size(16.dp)
            )
        }
    }
}

/**
 * Sleek non-intrusive single-row banner used inside the Battle Results modal.
 * Zero fullscreen overlays. Preserves exact signature for BattleScreen.kt.
 */
@Composable
fun RedlineCompactPromoCard(
    app: RedlineAppItem,
    labelFa: String = "پیشنهاد ردلاین سافت",
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(
                Brush.horizontalGradient(
                    colors = listOf(
                        app.accentColor.copy(alpha = 0.16f),
                        Color(0xD80A1830)
                    )
                )
            )
            .border(1.dp, app.accentColor.copy(alpha = 0.55f), RoundedCornerShape(14.dp))
            .clickable { RedlineApps.openInCafeBazaar(context, app) }
            .padding(horizontal = 10.dp, vertical = 8.dp)
            .testTag("redline_compact_promo_${app.id}"),
        verticalAlignment = Alignment.CenterVertically
    ) {
        RedlineAppIconBadge(app = app, size = 34.dp, cornerRadius = 10.dp)
        Spacer(modifier = Modifier.width(10.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = "$labelFa • ${app.titleFa}",
                style = MaterialTheme.typography.labelMedium.copy(
                    fontWeight = FontWeight.Bold,
                    fontSize = 11.sp
                ),
                color = TextPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = app.headlineFa,
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                color = TextSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Spacer(modifier = Modifier.width(6.dp))
        Box(
            modifier = Modifier
                .clip(RoundedCornerShape(8.dp))
                .background(app.accentColor)
                .padding(horizontal = 8.dp, vertical = 5.dp),
            contentAlignment = Alignment.Center
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.OpenInNew,
                    contentDescription = "باز کردن در بازار",
                    tint = CyberVoid,
                    modifier = Modifier.size(12.dp)
                )
                Spacer(modifier = Modifier.width(3.dp))
                Text(
                    text = "بازار",
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontWeight = FontWeight.Bold,
                        fontSize = 10.sp
                    ),
                    color = CyberVoid
                )
            }
        }
    }
}
