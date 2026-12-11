package com.example.morphy.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val ScoreLightColorScheme = lightColorScheme(
    primary = ScoreInk,
    onPrimary = ScoreWhite,
    primaryContainer = ScoreSurfaceDeep,
    onPrimaryContainer = ScoreInk,
    secondary = ScoreLime,
    onSecondary = ScoreInk,
    secondaryContainer = ScoreSurface,
    onSecondaryContainer = ScoreInk,
    tertiary = ScoreCrimson,
    onTertiary = Color.White,
    background = ScoreWhite,
    onBackground = ScoreInk,
    surface = ScoreWhite,
    onSurface = ScoreInk,
    surfaceVariant = ScoreSurface,
    onSurfaceVariant = ScoreMuted,
    surfaceContainerLow = ScoreSurface,
    surfaceContainer = ScoreSurface,
    surfaceContainerHigh = ScoreSurfaceDeep,
    outline = ScoreBorder,
    outlineVariant = ScoreBorder
)

@Composable
fun MorphyTheme(
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = ScoreLightColorScheme,
        typography = Typography,
        content = content
    )
}
