package com.diego.epicmusic.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

val BgAbyssal = Color(0xFF0A0A0F)
val BgSurface = Color(0xFF13131F)
val BgSurfaceElevated = Color(0xFF1B1B2B)
val NeonCyan = Color(0xFF00D4FF)
val NeonViolet = Color(0xFF7B2FFF)
val NeonPink = Color(0xFFFF2D78)
val PeakAmber = Color(0xFFFFB700)
val TextPrimary = Color(0xFFF2F2FA)
val TextSecondary = Color(0xFF9898B5)

private val EpicDarkColorScheme = darkColorScheme(
    primary = NeonViolet,
    onPrimary = TextPrimary,
    primaryContainer = BgSurfaceElevated,
    onPrimaryContainer = NeonCyan,
    secondary = NeonCyan,
    onSecondary = BgAbyssal,
    secondaryContainer = BgSurfaceElevated,
    onSecondaryContainer = TextPrimary,
    tertiary = NeonPink,
    onTertiary = TextPrimary,
    background = BgAbyssal,
    onBackground = TextPrimary,
    surface = BgSurface,
    onSurface = TextPrimary,
    surfaceVariant = BgSurfaceElevated,
    onSurfaceVariant = TextSecondary,
    outline = Color(0xFF2B2B42),
    outlineVariant = Color(0xFF1F1F33),
    error = NeonPink,
    onError = TextPrimary
)

@Composable
fun EpicMusicTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = EpicDarkColorScheme,
        content = content
    )
}
