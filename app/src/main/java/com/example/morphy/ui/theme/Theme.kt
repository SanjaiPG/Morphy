package com.example.morphy.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val AppleMusicDarkColorScheme = darkColorScheme(
    primary = AppleMusicRed,
    onPrimary = Color.White,
    primaryContainer = Color(0xFF3D131D),
    onPrimaryContainer = Color(0xFFFFD9DF),
    secondary = AppleMusicCoral,
    onSecondary = Color.White,
    secondaryContainer = ElevatedCardBgHigh,
    onSecondaryContainer = LabelPrimary,
    tertiary = AppleMusicPink,
    background = ObsidianBg,
    onBackground = LabelPrimary,
    surface = ObsidianBg,
    onSurface = LabelPrimary,
    surfaceVariant = ElevatedCardBg,
    onSurfaceVariant = LabelSecondary,
    surfaceContainerLow = ElevatedCardBg,
    surfaceContainer = ElevatedCardBg,
    surfaceContainerHigh = ElevatedCardBgHigh,
    outline = HairlineDivider,
    outlineVariant = HairlineBorder
)

@Composable
fun MorphyTheme(
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = AppleMusicDarkColorScheme,
        typography = Typography,
        content = content
    )
}
