package com.example.morphy.ui.components

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.keyframes
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay

// The two pieces of the app icon, on its 108-unit grid (see ic_launcher_foreground.xml).
private const val LEFT_PIECE =
    "M36,31H53V50.2A6.7,6.7 0 1 1 53,57.8V77H36A5,5 0 0 1 31,72V36A5,5 0 0 1 36,31Z"
private const val RIGHT_PIECE =
    "M55,31H72A5,5 0 0 1 77,36V72A5,5 0 0 1 72,77H55V61.96A8.7,8.7 0 1 0 55,46.04Z"

/**
 * The launch animation carried into the app: two photo pieces part and lock together again.
 * Waits a moment before appearing so quick loads never flash a loader.
 */
@Composable
fun MorphLoader(label: String, modifier: Modifier = Modifier, size: Dp = 88.dp) {
    var visible by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        delay(180)
        visible = true
    }
    if (!visible) return

    val left = remember { PathParser().parsePathString(LEFT_PIECE).toPath() }
    val right = remember { PathParser().parsePathString(RIGHT_PIECE).toPath() }
    val leftColor = MaterialTheme.colorScheme.primary
    val rightColor = MaterialTheme.colorScheme.secondary
    val snap = remember { CubicBezierEasing(0.3f, 1.5f, 0.5f, 1f) }
    val apart by rememberInfiniteTransition(label = "loader").animateFloat(
        initialValue = 0f,
        targetValue = 0f,
        animationSpec = infiniteRepeatable(
            animation = keyframes {
                durationMillis = 1300
                0f at 0
                1f at 520
                1f at 640 using snap
                0f at 1040
            },
            repeatMode = RepeatMode.Restart
        ),
        label = "apart"
    )

    Canvas(modifier.size(size).semantics { contentDescription = label }) {
        val unit = this.size.minDimension / 62f
        withTransform({
            scale(unit, unit, Offset.Zero)
            translate(-23f, -23f)
        }) {
            val center = Offset(54f, 54f)
            withTransform({
                translate(left = -7f * apart)
                rotate(-9f * apart, center)
            }) { drawPath(left, leftColor) }
            withTransform({
                translate(left = 7f * apart)
                rotate(9f * apart, center)
            }) { drawPath(right, rightColor) }
        }
    }
}
