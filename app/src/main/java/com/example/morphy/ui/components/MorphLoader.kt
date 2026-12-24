package com.example.morphy.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import kotlin.math.PI
import kotlin.math.sin

private val STRIP_HEIGHTS = floatArrayOf(0.56f, 0.92f, 0.9f, 0.54f)

/**
 * The four strips of the app icon, rolling like a wave. Waits a moment before appearing so quick
 * loads never flash a loader.
 */
@Composable
fun MorphLoader(label: String, modifier: Modifier = Modifier) {
    var visible by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        delay(180)
        visible = true
    }
    if (!visible) return

    val turn by rememberInfiniteTransition(label = "loader").animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(1100, easing = LinearEasing)),
        label = "turn"
    )
    Canvas(modifier.size(64.dp).semantics { contentDescription = label }) {
        val slot = size.width / 4f
        val stripWidth = slot * 0.76f
        val picture = Brush.verticalGradient(listOf(Color(0xFFFFF3C4), Color(0xFFFF8A5C), Color(0xFFE2456B)))
        STRIP_HEIGHTS.forEachIndexed { i, share ->
            val height = size.height * 0.8f * share
            val sway = sin((turn - i * 0.14f) * 2f * PI.toFloat()) * size.height * 0.1f
            drawRoundRect(
                picture,
                topLeft = Offset(i * slot + (slot - stripWidth) / 2f, (size.height - height) / 2f + sway),
                size = Size(stripWidth, height),
                cornerRadius = CornerRadius(stripWidth / 2f)
            )
        }
    }
}
