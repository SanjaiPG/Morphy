package com.example.morphy.ui.components

import android.graphics.Bitmap
import androidx.annotation.DrawableRes
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.min
import com.example.morphy.R
import com.example.morphy.data.ImageProcessor
import com.example.morphy.domain.model.FrameStyle
import com.example.morphy.domain.model.WidgetConfig
import com.example.morphy.render.FrameRenderer
import com.example.morphy.render.MotionTimeline
import com.example.morphy.render.PhotoWindow
import com.example.morphy.render.TransitionRendererFactory
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.first
import kotlin.math.max
import kotlin.math.roundToInt

private enum class WidgetShape(val label: String, val aspect: Float, @param:DrawableRes val icon: Int) {
    SQUARE("Square", 1f, R.drawable.ic_crop_square),
    WIDE("Wide", 1.8f, R.drawable.ic_crop_landscape),
    TALL("Tall", 0.72f, R.drawable.ic_crop_portrait)
}

private class PhotoPair(val from: Bitmap, val to: Bitmap, val index: Int)

/** The live widget preview. Tapping it jumps straight to the next transition. */
@Composable
fun PreviewStage(config: WidgetConfig, modifier: Modifier = Modifier) {
    val photos = remember(config.photoUris, config.shufflePhotos, config.widgetId, config.bucketId) {
        config.displayPhotos()
    }
    var shape by rememberSaveable { mutableStateOf(WidgetShape.SQUARE) }
    var playing by rememberSaveable { mutableStateOf(true) }
    var index by remember(photos) { mutableIntStateOf(0) }

    Column(
        modifier
            .clip(MaterialTheme.shapes.large)
            .background(MaterialTheme.colorScheme.surfaceVariant)
    ) {
        BoxWithConstraints(
            Modifier.weight(1f).fillMaxWidth().padding(start = 20.dp, end = 20.dp, top = 20.dp),
            contentAlignment = Alignment.Center
        ) {
            if (photos.isEmpty()) {
                Text(
                    "No photos to show from this album. Check photo access, or choose another album.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center
                )
            } else {
                val targetWidth = min(maxWidth, maxHeight * shape.aspect)
                val targetHeight = targetWidth / shape.aspect
                val width by animateDpAsState(targetWidth, label = "previewWidth")
                val height by animateDpAsState(targetHeight, label = "previewHeight")
                val density = LocalDensity.current
                // Photos load for the final size, not for every step of the resize animation.
                val window = with(density) {
                    val w = targetWidth.toPx()
                    val h = targetHeight.toPx()
                    val scale = minOf(1f, MAX_PREVIEW_PX / max(w, h).coerceAtLeast(1f))
                    FrameRenderer.windowFor(
                        config.frameStyle,
                        (w * scale).roundToInt().coerceAtLeast(1),
                        (h * scale).roundToInt().coerceAtLeast(1)
                    )
                }
                WidgetPreview(
                    config = config,
                    photos = photos,
                    window = window,
                    playing = playing,
                    index = index,
                    onIndexChange = { index = it },
                    onPlay = { playing = true },
                    modifier = Modifier.size(width, height)
                )
            }
        }

        Row(
            Modifier.fillMaxWidth().padding(start = 20.dp, end = 8.dp, top = 4.dp, bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(Modifier.weight(1f)) {
                Text(
                    sourceName(config),
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (photos.isNotEmpty()) {
                    Text(
                        "${index % photos.size + 1} of ${photos.size}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            Row(horizontalArrangement = Arrangement.End) {
                IconButton(onClick = {
                    shape = WidgetShape.entries[(shape.ordinal + 1) % WidgetShape.entries.size]
                }) {
                    Icon(painterResource(shape.icon), "Preview shape: ${shape.label}. Tap to change")
                }
                IconButton(onClick = { playing = !playing }, enabled = photos.size > 1) {
                    Icon(
                        painterResource(if (playing) R.drawable.ic_pause else R.drawable.ic_play_arrow),
                        if (playing) "Pause preview" else "Play preview"
                    )
                }
            }
        }
    }
}

@Composable
private fun WidgetPreview(
    config: WidgetConfig,
    photos: List<String>,
    window: PhotoWindow,
    playing: Boolean,
    index: Int,
    onIndexChange: (Int) -> Unit,
    onPlay: () -> Unit,
    modifier: Modifier
) {
    val context = LocalContext.current
    val processor = remember(context) { ImageProcessor(context) }
    var pair by remember { mutableStateOf<PhotoPair?>(null) }
    // Read only while drawing: a playing preview redraws every frame but never recomposes.
    var cycle by remember { mutableFloatStateOf(0f) }

    val isPlaying by rememberUpdatedState(playing)
    val cycleNanos by rememberUpdatedState(config.interval.cycleMs * 1_000_000f)
    val startIndex by rememberUpdatedState(index)
    val reportIndex by rememberUpdatedState(onIndexChange)

    LaunchedEffect(photos, config.photoFilter, window.width, window.height) {
        suspend fun load(at: Int) =
            processor.loadPhoto(photos[at % photos.size], window.width, window.height, config.photoFilter)

        var at = startIndex % photos.size
        var from = load(at)
        if (photos.size == 1) {
            pair = PhotoPair(from, from, at)
            return@LaunchedEffect
        }
        var to = load(at + 1)
        // A new filter or size swaps in place; only an actual photo change starts the cycle again.
        if (pair?.index != at) cycle = 0f
        while (true) {
            pair = PhotoPair(from, to, at)
            val upcoming = async { load(at + 2) }
            var last = withFrameNanos { it }
            while (cycle < 1f) {
                if (!isPlaying) {
                    snapshotFlow { isPlaying }.first { it }
                    last = withFrameNanos { it }
                }
                val now = withFrameNanos { it }
                cycle = (cycle + (now - last) / cycleNanos).coerceAtMost(1f)
                last = now
            }
            val next = upcoming.await()
            at = (at + 1) % photos.size
            from = to
            to = next
            pair = PhotoPair(from, to, at)
            cycle = 0f
            reportIndex(at)
        }
    }

    // Choosing an effect shows it right away instead of after the rest of the hold.
    LaunchedEffect(config.effect) { cycle = MotionTimeline.HOLD_FRACTION * 0.7f }

    val current = pair
    if (current == null) {
        Box(modifier, contentAlignment = Alignment.Center) { MorphLoader("Loading photos") }
        return
    }

    val seed = if (TransitionRendererFactory.usesSeed(config.effect)) current.index.toLong() else 0L
    val renderer = remember(config.effect, seed) { TransitionRendererFactory.create(config.effect, seed) }
    val frame = remember(config.frameStyle) { FrameRenderer(config.frameStyle) }

    Canvas(
        modifier
            .then(
                // Home screens round a widget's corners themselves; "Full" would look square without this.
                if (config.frameStyle == FrameStyle.FULL_BLEED) Modifier.clip(MaterialTheme.shapes.large) else Modifier
            )
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClickLabel = "Show next photo",
                enabled = photos.size > 1
            ) {
                cycle = if (config.isAnimated) max(cycle, MotionTimeline.HOLD_FRACTION) else 1f
                onPlay()
            }
            .semantics { contentDescription = "Widget preview, ${config.effect.displayName} effect" }
    ) {
        val w = size.width.roundToInt().coerceAtLeast(1)
        val h = size.height.roundToInt().coerceAtLeast(1)
        val progress = MotionTimeline.progressAt(cycle)
        drawIntoCanvas { canvas ->
            frame.draw(canvas.nativeCanvas, w, h) { target, width, height ->
                renderer.renderFrame(target, current.from, current.to, progress, width, height)
            }
        }
    }
}

fun sourceName(config: WidgetConfig): String = when {
    config.albumName.isNotBlank() -> config.albumName
    config.photoUris.isNotEmpty() -> "Selected photos"
    else -> "Sample scenes"
}

private const val MAX_PREVIEW_PX = 1080f
