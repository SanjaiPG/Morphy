package com.example.morphy.ui.components

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.RenderNode
import android.os.Build
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Replay
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import com.example.morphy.data.ImageProcessor
import com.example.morphy.domain.model.FrameStyle
import com.example.morphy.domain.model.PhotoFilter
import com.example.morphy.domain.model.RefreshInterval
import com.example.morphy.domain.model.TransitionEffect
import com.example.morphy.domain.model.WidgetConfig
import com.example.morphy.render.TransitionRendererFactory
import com.example.morphy.ui.theme.ScoreBorder
import com.example.morphy.ui.theme.ScoreInk
import com.example.morphy.ui.theme.ScoreMuted
import com.example.morphy.ui.theme.ScoreSurface
import com.example.morphy.ui.theme.ScoreWhite
import kotlinx.coroutines.delay
import kotlin.math.roundToInt

@Composable
fun TransitionPreviewCard(
    config: WidgetConfig,
    replayTrigger: Int,
    onEffectChange: (TransitionEffect) -> Unit,
    onFrameStyleChange: (FrameStyle) -> Unit,
    onPhotoFilterChange: (PhotoFilter) -> Unit,
    onIntervalChange: (RefreshInterval) -> Unit,
    onShuffleChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    if (config.bucketId != null && config.photoUris.isEmpty()) {
        Text("No accessible photos in this album.", color = ScoreMuted, modifier = modifier.padding(16.dp))
        return
    }
    val density = LocalDensity.current.density
    val processor = remember(context) { ImageProcessor(context) }

    val uris = remember(config.photoUris, config.shufflePhotos, config.widgetId) {
        config.orderedPhotos().ifEmpty { WidgetConfig.SAMPLE_URIS }
    }

    var pairIndex by remember(uris) { mutableIntStateOf(0) }
    var isPlaying by remember { mutableStateOf(true) }
    var progress by remember { mutableFloatStateOf(0f) }
    var manualReplayCount by remember { mutableIntStateOf(0) }

    var photoA by remember { mutableStateOf<Bitmap?>(null) }
    var photoB by remember { mutableStateOf<Bitmap?>(null) }
    var loadedPairKey by remember { mutableStateOf<String?>(null) }

    // Preload cache for next bitmap so transitions swap with zero hitch
    var preloadedIdx by remember { mutableIntStateOf(-1) }
    var preloadedBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var preloadedConfigKey by remember { mutableStateOf("") }

    val styleKey = "${config.frameStyle}_${config.photoFilter}_${remember(uris) { uris.hashCode() }}"
    val currentIdxA = pairIndex % uris.size
    val currentIdxB = (pairIndex + 1) % uris.size
    val pairKey = "${currentIdxA}_${currentIdxB}_$styleKey"

    LaunchedEffect(pairKey) {
        val uriA = uris[currentIdxA]
        val uriB = uris[currentIdxB]

        val canReusePreloaded =
            preloadedConfigKey == styleKey &&
                preloadedIdx == currentIdxB &&
                preloadedBitmap != null &&
                preloadedBitmap?.isRecycled == false &&
                photoB != null &&
                photoB?.isRecycled == false &&
                loadedPairKey?.endsWith(styleKey) == true

        val loadedA: Bitmap
        val loadedB: Bitmap
        if (canReusePreloaded) {
            loadedA = photoB!!
            loadedB = preloadedBitmap!!
            preloadedBitmap = null
            preloadedIdx = -1
        } else {
            loadedA = processor.loadAndFramePhoto(
                uriString = uriA,
                targetWidth = ImageProcessor.DEFAULT_WIDGET_SIZE,
                targetHeight = ImageProcessor.DEFAULT_WIDGET_SIZE * 3 / 4,
                frameStyle = config.frameStyle,
                photoFilter = config.photoFilter,
            )
            loadedB = if (uriA == uriB) {
                loadedA
            } else {
                processor.loadAndFramePhoto(
                    uriString = uriB,
                    targetWidth = ImageProcessor.DEFAULT_WIDGET_SIZE,
                    targetHeight = ImageProcessor.DEFAULT_WIDGET_SIZE * 3 / 4,
                    frameStyle = config.frameStyle,
                    photoFilter = config.photoFilter,
                )
            }
        }

        val previousA = photoA
        val previousB = photoB
        photoA = loadedA
        photoB = loadedB
        if (previousA !== loadedA && previousA !== loadedB) previousA?.recycle()
        if (previousB !== previousA && previousB !== loadedA && previousB !== loadedB) previousB?.recycle()
        progress = 0f
        loadedPairKey = pairKey

        // Warm next photo in background during transition so next loop step is instant
        if (uris.size > 1) {
            val nextNextIdx = (currentIdxB + 1) % uris.size
            val nextNextUri = uris[nextNextIdx]
            val pre = processor.loadAndFramePhoto(
                uriString = nextNextUri,
                targetWidth = ImageProcessor.DEFAULT_WIDGET_SIZE,
                targetHeight = ImageProcessor.DEFAULT_WIDGET_SIZE * 3 / 4,
                frameStyle = config.frameStyle,
                photoFilter = config.photoFilter,
            )
            val oldPre = preloadedBitmap
            preloadedBitmap = pre
            preloadedIdx = nextNextIdx
            preloadedConfigKey = styleKey
            if (oldPre != null && oldPre !== loadedA && oldPre !== loadedB && oldPre !== pre && !oldPre.isRecycled) {
                oldPre.recycle()
            }
        }
    }

    LaunchedEffect(replayTrigger) {
        if (replayTrigger > 0) {
            progress = 0f
            isPlaying = true
            manualReplayCount++
        }
    }

    // Wait for current pair bitmaps to be ready before ticking so transitions never jump mid-flight
    LaunchedEffect(isPlaying, manualReplayCount, config.effect, uris.size, config.interval, loadedPairKey) {
        if (!isPlaying) return@LaunchedEffect
        if (loadedPairKey != pairKey) return@LaunchedEffect
        if (uris.size == 1) return@LaunchedEffect
        val durationNanos = config.interval.flipIntervalMs * config.interval.transitionFrames * 1_000_000L
        if (config.effect == TransitionEffect.PHOTO) {
            delay(durationNanos / 1_000_000)
        } else {
            val startOffset = (progress.coerceIn(0f, 1f) * durationNanos).toLong()
            val start = withFrameNanos { it } - startOffset
            while (progress < 1f) {
                progress = withFrameNanos { ((it - start).toFloat() / durationNanos).coerceIn(0f, 1f) }
            }
        }
        pairIndex = (pairIndex + 1) % uris.size
    }

    val renderer = remember(config.effect, pairIndex, manualReplayCount, density) {
        TransitionRendererFactory.create(
            effect = config.effect,
            density = density,
            seed = 101L + pairIndex * 37L + manualReplayCount * 13L
        )
    }

    val previewBuffer = remember { SoftwarePreviewBuffer() }
    val renderNodeHolder = remember {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) RenderNode("morphy_preview") else null
    }

    DisposableEffect(Unit) {
        onDispose {
            previewBuffer.release()
            photoA?.recycle()
            if (photoB !== photoA) photoB?.recycle()
            if (preloadedBitmap !== photoA && preloadedBitmap !== photoB) preloadedBitmap?.recycle()
        }
    }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Box(
            modifier = Modifier.fillMaxWidth().aspectRatio(4f / 3f)
                .clip(RoundedCornerShape(16.dp)).background(ScoreSurface),
            contentAlignment = Alignment.Center
        ) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                val bmpA = photoA
                val bmpB = photoB
                if (bmpA != null && bmpB != null && !bmpA.isRecycled && !bmpB.isRecycled) {
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        val w = size.width.roundToInt().coerceAtLeast(1)
                        val h = size.height.roundToInt().coerceAtLeast(1)
                        drawIntoCanvas { composeCanvas ->
                            val native = composeCanvas.nativeCanvas
                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q &&
                                native.isHardwareAccelerated &&
                                renderNodeHolder != null
                            ) {
                                renderNodeHolder.setPosition(0, 0, w, h)
                                val recCanvas = renderNodeHolder.beginRecording(w, h)
                                renderer.renderFrame(recCanvas, bmpA, bmpB, progress)
                                renderNodeHolder.endRecording()
                                native.drawRenderNode(renderNodeHolder)
                            } else {
                                val bufferBmp = previewBuffer.obtain(w, h)
                                bufferBmp.eraseColor(0)
                                val swCanvas = previewBuffer.canvas
                                renderer.renderFrame(swCanvas, bmpA, bmpB, progress)
                                native.drawBitmap(bufferBmp, 0f, 0f, null)
                            }
                        }
                    }
                }
            }
        }

        Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(config.albumName.ifBlank { if (config.photoUris.isEmpty()) "Sample photos" else "Selected photos" },
                    style = MaterialTheme.typography.titleLarge, color = ScoreInk)
                Text("${currentIdxA + 1} of ${uris.size}", style = MaterialTheme.typography.bodySmall, color = ScoreMuted)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Box(
                    modifier = Modifier
                        .size(42.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(ScoreSurface)
                        .border(1.dp, ScoreBorder, RoundedCornerShape(12.dp))
                        .clickable {
                            progress = 0f
                            isPlaying = true
                            manualReplayCount++
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Replay,
                        contentDescription = "Replay transition",
                        tint = ScoreInk,
                        modifier = Modifier.size(20.dp)
                    )
                }

                Box(
                    modifier = Modifier
                        .size(42.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(ScoreInk)
                        .clickable {
                            if (progress >= 0.99f) progress = 0f
                            isPlaying = !isPlaying
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                        contentDescription = if (isPlaying) "Pause preview" else "Play preview",
                        tint = ScoreWhite,
                        modifier = Modifier.size(22.dp)
                    )
                }
            }
        }

        ScorePillSelector(
            label = "Display mode",
            items = TransitionEffect.entries,
            selected = config.effect,
            itemLabel = { it.displayName },
            onSelect = { effect ->
                onEffectChange(effect)
                progress = 0f
                isPlaying = true
                manualReplayCount++
            }
        )

        ScorePillSelector(
            label = "Frame Style",
            items = FrameStyle.entries,
            selected = config.frameStyle,
            itemLabel = { it.displayName },
            onSelect = onFrameStyleChange
        )

        ScorePillSelector(
            label = "Photo Filter",
            items = PhotoFilter.entries,
            selected = config.photoFilter,
            itemLabel = { it.displayName },
            onSelect = onPhotoFilterChange
        )

        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Shuffle photos", style = MaterialTheme.typography.bodyMedium,
                color = ScoreInk, modifier = Modifier.weight(1f))
            androidx.compose.material3.Switch(
                checked = config.shufflePhotos,
                onCheckedChange = onShuffleChange
            )
        }

        if (config.effect == TransitionEffect.PHOTO) {
            Text("Tap the widget edges to browse. Photos also change about every 15 minutes.",
                style = MaterialTheme.typography.bodySmall, color = ScoreMuted)
        } else ScorePillSelector(
            label = "Transition duration",
            items = RefreshInterval.entries,
            selected = config.interval,
            itemLabel = { it.displayName },
            onSelect = onIntervalChange
        )
    }
}

private class SoftwarePreviewBuffer {
    private var bitmap: Bitmap? = null
    lateinit var canvas: Canvas
        private set

    fun obtain(width: Int, height: Int): Bitmap {
        val current = bitmap
        if (current != null && !current.isRecycled &&
            current.width == width && current.height == height
        ) {
            return current
        }
        current?.recycle()
        return Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888).also {
            bitmap = it
            canvas = Canvas(it)
        }
    }

    fun release() {
        bitmap?.recycle()
        bitmap = null
    }
}
