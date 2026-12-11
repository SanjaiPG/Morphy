package com.example.morphy.ui.components

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.RenderNode
import android.net.Uri
import android.os.Build
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Replay
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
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
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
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
import com.example.morphy.ui.theme.ScoreSurfaceDeep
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
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val density = LocalDensity.current.density
    val processor = remember(context) { ImageProcessor(context) }

    val uris = remember(config.photoUris) {
        config.photoUris.ifEmpty { WidgetConfig.SAMPLE_URIS }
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

    val styleKey = "${config.frameStyle}_${config.photoFilter}_${config.captionText}_${config.showExifDate}_${uris.hashCode()}"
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
                targetHeight = ImageProcessor.DEFAULT_WIDGET_SIZE,
                frameStyle = config.frameStyle,
                photoFilter = config.photoFilter,
                captionText = config.captionText,
                showExifDate = config.showExifDate
            )
            loadedB = if (uriA == uriB) {
                loadedA
            } else {
                processor.loadAndFramePhoto(
                    uriString = uriB,
                    targetWidth = ImageProcessor.DEFAULT_WIDGET_SIZE,
                    targetHeight = ImageProcessor.DEFAULT_WIDGET_SIZE,
                    frameStyle = config.frameStyle,
                    photoFilter = config.photoFilter,
                    captionText = config.captionText,
                    showExifDate = config.showExifDate
                )
            }
        }

        val oldA = photoA
        val oldB = photoB
        photoA = loadedA
        photoB = loadedB
        loadedPairKey = pairKey

        if (oldA != null && oldA !== loadedA && oldA !== loadedB && !oldA.isRecycled) {
            oldA.recycle()
        }
        if (oldB != null && oldB !== oldA && oldB !== loadedA && oldB !== loadedB && !oldB.isRecycled) {
            oldB.recycle()
        }

        // Warm next photo in background during transition so next loop step is instant
        if (uris.size > 1) {
            val nextNextIdx = (currentIdxB + 1) % uris.size
            val nextNextUri = uris[nextNextIdx]
            val pre = processor.loadAndFramePhoto(
                uriString = nextNextUri,
                targetWidth = ImageProcessor.DEFAULT_WIDGET_SIZE,
                targetHeight = ImageProcessor.DEFAULT_WIDGET_SIZE,
                frameStyle = config.frameStyle,
                photoFilter = config.photoFilter,
                captionText = config.captionText,
                showExifDate = config.showExifDate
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

    DisposableEffect(Unit) {
        onDispose {
            val a = photoA
            val b = photoB
            val p = preloadedBitmap
            photoA = null
            photoB = null
            preloadedBitmap = null
            if (a != null && !a.isRecycled) a.recycle()
            if (b != null && b !== a && !b.isRecycled) b.recycle()
            if (p != null && p !== a && p !== b && !p.isRecycled) p.recycle()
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
    LaunchedEffect(isPlaying, manualReplayCount, config.effect, uris.size, loadedPairKey) {
        if (!isPlaying) return@LaunchedEffect
        if (loadedPairKey != pairKey) return@LaunchedEffect
        val durationNanos = 1_100_000_000L
        while (isPlaying) {
            val startProgress = if (progress >= 0.995f) 0f else progress
            val startOffsetNanos = (startProgress * durationNanos).toLong()
            val startTimeNanos = withFrameNanos { it } - startOffsetNanos
            var current = startProgress
            while (isPlaying && current < 1f) {
                val frameNanos = withFrameNanos { it }
                val linear = ((frameNanos - startTimeNanos).toFloat() / durationNanos.toFloat())
                    .coerceIn(0f, 1f)
                current = linear
                progress = linear
            }
            if (!isPlaying) break
            delay(500L)
            if (uris.size > 1) {
                pairIndex = (pairIndex + 1) % uris.size
                progress = 0f
                break // wait for LaunchedEffect(loadedPairKey) on next preloaded pair
            } else {
                progress = 0f
            }
        }
    }

    val easedProgress = remember(progress) {
        val t = progress.coerceIn(0f, 1f)
        if (t < 0.5f) 4f * t * t * t else 1f - ((-2f * t + 2f).let { it * it * it }) / 2f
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
        }
    }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Screen 3 Studio Showcase Stage
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(26.dp))
                .background(ScoreSurface)
                .border(1.dp, ScoreBorder, RoundedCornerShape(26.dp))
                .padding(20.dp),
            contentAlignment = Alignment.Center
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(0.86f)
                    .aspectRatio(1f)
                    .shadow(elevation = 16.dp, shape = RoundedCornerShape(22.dp))
                    .clip(RoundedCornerShape(22.dp))
                    .background(ScoreSurfaceDeep),
                contentAlignment = Alignment.Center
            ) {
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
                                renderer.renderFrame(recCanvas, bmpA, bmpB, easedProgress)
                                renderNodeHolder.endRecording()
                                native.drawRenderNode(renderNodeHolder)
                            } else {
                                val bufferBmp = previewBuffer.obtain(w, h)
                                bufferBmp.eraseColor(0)
                                val swCanvas = previewBuffer.canvas
                                renderer.renderFrame(swCanvas, bmpA, bmpB, easedProgress)
                                native.drawBitmap(bufferBmp, 0f, 0f, null)
                            }
                        }
                    }
                }
            }
        }

        // Screen 3 Colorway-style Photo Strip
        if (config.photoUris.isNotEmpty()) {
            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                contentPadding = PaddingValues(horizontal = 2.dp)
            ) {
                itemsIndexed(
                    items = config.photoUris.take(15),
                    key = { index, uri -> "${index}_$uri" }
                ) { index, uriString ->
                    val isCurrent = index == (pairIndex % uris.size)
                    Box(
                        modifier = Modifier
                            .size(56.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(ScoreSurface)
                            .border(
                                width = if (isCurrent) 2.dp else 1.dp,
                                color = if (isCurrent) ScoreInk else ScoreBorder,
                                shape = RoundedCornerShape(14.dp)
                            )
                            .clickable {
                                pairIndex = index
                                progress = 0f
                                isPlaying = true
                                manualReplayCount++
                            }
                    ) {
                        AsyncImage(
                            model = Uri.parse(uriString),
                            contentDescription = "Photo ${index + 1}",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                }
            }
        }

        // Product-style Header + Transport Buttons
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = config.effect.displayName.uppercase(),
                    style = MaterialTheme.typography.headlineMedium,
                    color = ScoreInk,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    ScoreLimeBadge(text = "${config.interval.shortLabel} LOOP")
                    Text(
                        text = if (config.albumName.isNotBlank()) {
                            "${config.albumName} • ${uris.size} photos"
                        } else {
                            "${uris.size} photos • 60fps"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.SemiBold,
                        color = ScoreMuted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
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

        // Scrubber slider
        Column {
            Slider(
                value = progress,
                onValueChange = { newProgress ->
                    isPlaying = false
                    progress = newProgress
                },
                valueRange = 0f..1f,
                colors = SliderDefaults.colors(
                    thumbColor = ScoreInk,
                    activeTrackColor = ScoreInk,
                    inactiveTrackColor = ScoreBorder
                ),
                modifier = Modifier.fillMaxWidth()
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = config.effect.subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = ScoreMuted
                )
                Text(
                    text = "${(progress * 100).roundToInt()}%",
                    style = MaterialTheme.typography.labelMedium,
                    color = ScoreInk
                )
            }
        }

        // Selectors (Screen 3 Size-chip style)
        ScorePillSelector(
            label = "Transition Effect",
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

        ScorePillSelector(
            label = "Home Loop Pace",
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
