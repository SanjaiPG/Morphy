package com.example.morphy.ui.components

import android.graphics.Bitmap
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.morphy.ui.theme.AppleMusicPink
import com.example.morphy.ui.theme.AppleMusicRed
import com.example.morphy.ui.theme.ElevatedCardBg
import com.example.morphy.ui.theme.ElevatedCardBgHigh
import com.example.morphy.ui.theme.HairlineBorder
import com.example.morphy.ui.theme.LabelSecondary
import kotlin.math.max
import kotlin.math.min

@Composable
fun AppleMusicCard(
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit
) {
    val shape = RoundedCornerShape(24.dp)
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(shape)
            .background(
                Brush.verticalGradient(
                    colors = listOf(
                        Color(0xFF222226),
                        ElevatedCardBg
                    )
                )
            )
            .border(width = 0.8.dp, color = HairlineBorder, shape = shape)
            .padding(18.dp),
        content = content
    )
}

@Composable
fun AppleMusicSectionLabel(
    text: String,
    modifier: Modifier = Modifier
) {
    Text(
        text = text.uppercase(),
        style = MaterialTheme.typography.labelMedium,
        color = LabelSecondary,
        modifier = modifier
    )
}

@Composable
fun <T> AppleMusicPillSelector(
    label: String,
    items: List<T>,
    selected: T,
    itemLabel: (T) -> String,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        AppleMusicSectionLabel(text = label)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items.forEach { item ->
                val isSelected = item == selected
                val bgColor by animateColorAsState(
                    targetValue = if (isSelected) AppleMusicRed else ElevatedCardBgHigh,
                    animationSpec = tween(220),
                    label = "pillBg"
                )
                val borderColor by animateColorAsState(
                    targetValue = if (isSelected) AppleMusicPink.copy(alpha = 0.65f) else HairlineBorder,
                    animationSpec = tween(220),
                    label = "pillBorder"
                )
                val textColor by animateColorAsState(
                    targetValue = if (isSelected) Color.White else Color(0xFFDADAE0),
                    animationSpec = tween(220),
                    label = "pillText"
                )

                Box(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(bgColor)
                        .border(width = 0.8.dp, color = borderColor, shape = CircleShape)
                        .clickable { onSelect(item) }
                        .padding(horizontal = 15.dp, vertical = 8.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = itemLabel(item),
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                        color = textColor
                    )
                }
            }
        }
    }
}

fun extractAmbientAccentColor(bitmap: Bitmap?, fallback: Color): Color {
    if (bitmap == null || bitmap.isRecycled || bitmap.width <= 0 || bitmap.height <= 0) {
        return fallback
    }
    return runCatching {
        var rSum = 0L
        var gSum = 0L
        var bSum = 0L
        var weightSum = 0L
        val steps = 5
        for (iy in 1..steps) {
            val y = (bitmap.height * iy) / (steps + 1)
            for (ix in 1..steps) {
                val x = (bitmap.width * ix) / (steps + 1)
                val px = bitmap.getPixel(x, y)
                val a = (px ushr 24) and 0xFF
                if (a < 128) continue
                val r = (px ushr 16) and 0xFF
                val g = (px ushr 8) and 0xFF
                val b = px and 0xFF
                val maxC = max(r, max(g, b))
                val minC = min(r, min(g, b))
                val satWeight = 1 + (maxC - minC) / 16
                rSum += r * satWeight
                gSum += g * satWeight
                bSum += b * satWeight
                weightSum += satWeight
            }
        }
        if (weightSum == 0L) {
            fallback
        } else {
            val r = (rSum / weightSum).toInt().coerceIn(28, 235)
            val g = (gSum / weightSum).toInt().coerceIn(24, 215)
            val b = (bSum / weightSum).toInt().coerceIn(32, 235)
            Color(r, g, b)
        }
    }.getOrDefault(fallback)
}
