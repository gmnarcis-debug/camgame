package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp

private val CyberDarkColorScheme = darkColorScheme(
    primary = NeonCyan,
    onPrimary = CyberVoid,
    primaryContainer = CyberGlassStrong,
    onPrimaryContainer = NeonCyanSoft,
    secondary = ElectricBlue,
    onSecondary = TextPrimary,
    secondaryContainer = CyberSurface,
    onSecondaryContainer = TextPrimary,
    tertiary = TacticalRed,
    onTertiary = TextPrimary,
    background = CyberVoid,
    onBackground = TextPrimary,
    surface = CyberNavyDeep,
    onSurface = TextPrimary,
    surfaceVariant = CyberSurface,
    onSurfaceVariant = TextSecondary,
    outline = OutlineCyan,
    outlineVariant = CyberGlassBorderSubtle,
    error = TacticalRed,
    onError = TextPrimary
)

val AppShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun RedLineTheme(
    content: @Composable () -> Unit
) {
    // Enforce RTL Persian layout globally across all screens and dialogs.
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
        MaterialTheme(
            colorScheme = CyberDarkColorScheme,
            typography = AppTypography,
            shapes = AppShapes,
            content = content
        )
    }
}
