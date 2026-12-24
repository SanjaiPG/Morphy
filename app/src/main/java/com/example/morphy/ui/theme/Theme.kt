package com.example.morphy.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

// Black, white and glass. The only colour in the app comes from the user's own photos.
val Ink = Color(0xFF0E0E10)
private val Raised = Color(0xFF1B1B1F)
private val Edge = Color(0xFF2A2A30)
private val Dim = Color(0xFFB8B8BE)

/** Controls that float over a photo. */
val Glass = Color.White.copy(alpha = 0.14f)

private val Colors = darkColorScheme(
    primary = Color.White,
    onPrimary = Ink,
    primaryContainer = Edge,
    onPrimaryContainer = Color.White,
    secondary = Color.White,
    onSecondary = Ink,
    secondaryContainer = Color.White,
    onSecondaryContainer = Ink,
    background = Ink,
    onBackground = Color.White,
    surface = Raised,
    onSurface = Color.White,
    surfaceVariant = Edge,
    onSurfaceVariant = Dim,
    surfaceContainerLowest = Ink,
    surfaceContainerLow = Raised,
    surfaceContainer = Raised,
    surfaceContainerHigh = Edge,
    surfaceContainerHighest = Edge,
    inverseSurface = Color.White,
    inverseOnSurface = Ink,
    outline = Color(0xFF7C7C84),
    outlineVariant = Color(0xFF3A3A42)
)

private val MorphyShapes = Shapes(
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(18.dp),
    large = RoundedCornerShape(28.dp)
)

@Composable
fun MorphyTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = Colors, shapes = MorphyShapes, content = content)
}
