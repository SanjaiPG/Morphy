package com.example.morphy.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

private val LightColors = lightColorScheme(
    primary = Ultramarine,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFDDE1FF),
    onPrimaryContainer = Color(0xFF101C7A),
    secondary = Marigold,
    onSecondary = Color(0xFF2A1B00),
    secondaryContainer = Color(0xFFDDE1FF),
    onSecondaryContainer = Color(0xFF101C7A),
    background = Paper,
    onBackground = Ink,
    surface = Paper,
    onSurface = Ink,
    surfaceVariant = Mist,
    onSurfaceVariant = Slate,
    surfaceContainerLowest = Color.White,
    surfaceContainerLow = Color.White,
    surfaceContainer = Color.White,
    surfaceContainerHigh = Mist,
    surfaceContainerHighest = Mist,
    outline = Color(0xFF8B90AA),
    outlineVariant = Line
)

private val DarkColors = darkColorScheme(
    primary = Periwinkle,
    onPrimary = Color(0xFF0F1A78),
    primaryContainer = Color(0xFF2B3A9E),
    onPrimaryContainer = Color(0xFFE1E4FF),
    secondary = Marigold,
    onSecondary = Color(0xFF2A1B00),
    secondaryContainer = Color(0xFF2B3A9E),
    onSecondaryContainer = Color(0xFFE1E4FF),
    background = Night,
    onBackground = NightInk,
    surface = Night,
    onSurface = NightInk,
    surfaceVariant = NightMist,
    onSurfaceVariant = NightSlate,
    surfaceContainerLowest = Night,
    surfaceContainerLow = NightRaised,
    surfaceContainer = NightRaised,
    surfaceContainerHigh = NightMist,
    surfaceContainerHighest = NightMist,
    outline = Color(0xFF7A80A0),
    outlineVariant = NightLine
)

private val MorphyShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(14.dp),
    large = RoundedCornerShape(20.dp)
)

@Composable
fun MorphyTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = if (darkTheme) DarkColors else LightColors,
        typography = MorphyTypography,
        shapes = MorphyShapes,
        content = content
    )
}
