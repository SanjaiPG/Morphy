package com.example.morphy.ui.components

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.RenderNode
import android.os.Build
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.morphy.data.ImageProcessor
import com.example.morphy.domain.model.FrameStyle
import com.example.morphy.domain.model.PhotoFilter
import com.example.morphy.domain.model.TransitionEffect
import com.example.morphy.domain.model.WidgetConfig
import com.example.morphy.render.TransitionRendererFactory
import com.example.morphy.ui.theme.AppleMusicPink
import com.example.morphy.ui.theme.AppleMusicRed
import com.example.morphy.ui.theme.ElevatedCardBg
import com.example.morphy.ui.theme.ElevatedCardBgHigh
import com.example.morphy.ui.theme.HairlineBorder
import com.example.morphy.ui.theme.LabelSecondary
import kotlinx.coroutines.delay
import kotlin.math.roundToInt

@Composable
fun TransitionPreviewCard(
    config: WidgetConfig,
    replayTrigger: Int,
    onEffectChange: (TransitionEffect) -> Unit,
    onFrameStyleChange: (FrameStyle) -> Unit,
    onPhotoFilterChange: (PhotoFilter) -> Unit,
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

    val uriA = uris[pairIndex % uris.size]
    val uriB = uris[(pairIndex + 1) % uris.size]

    LaunchedEffect(
        uriA,
        uriB,
        config.frameStyle,
        config.photoFilter,
        config.captionText,
        config.showExifDate
    ) {
        val loadedA = processor.loadAndFramePhoto(
            uriString = uriA,
            targetWidth = ImageProcessor.DEFAULT_WIDGET_SIZE,
            targetHeight = ImageProcessor.DEFAULT_WIDGET_SIZE,
            frameStyle = config.frameStyle,
            photoFilter = config.photoFilter,
            captionText = config.captionText,
            showExifDate = config.showExifDate
        )
        val loadedB = if (uriA == uriB) {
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
        val oldA = photoA
        val oldB = photoB
        photoA = loadedA
        photoB = loadedB
        if (oldA != null && oldA !== loadedA && oldA !== loadedB && !oldA.isRecycled) {
            oldA.recycle()
        }
        if (oldB != null && oldB !== oldA && oldB !== loadedA && oldB !== loadedB && !oldB.isRecycled) {
            oldB.recycle()
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            val a = photoA
            val b = photoB
            photoA = null
            photoB = null
            if (a != null && !a.isRecycled) a.recycle()
            if (b != null && b !== a && !b.isRecycled) b.recycle()
        }
    }

    LaunchedEffect(replayTrigger) {
        if (replayTrigger > 0) {
            progress = 0f
            isPlaying = true
            manualReplayCount++
        }
    }

    LaunchedEffect(isPlaying, manualReplayCount, config.effect, uris.size) {
        if (!isPlaying) return@LaunchedEffect
        val durationNanos = 1_150_000_000L
        while (isPlaying) {
            val startProgress = if (progress >= 0.995f) 0f else progress
            val startOffsetNanos = (startProgress * durationNanos).toLong()
            val startTimeNanos = withFrameNanos { it } - startOffsetNanos
            var current = startProgress
            while (isPlaying && current < 1f) {
                val frameNanos = withFrameNanos { it }
                current = ((frameNanos - startTimeNanos).toFloat() / durationNanos.toFloat())
                    .coerceIn(0f, 1f)
                progress = current
            }
            if (!isPlaying) break
            delay(550L)
            if (uris.size > 1) {
                pairIndex = (pairIndex + 1) % uris.size
            }
            progress = 0f
        }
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

    val rawGlowA = remember(photoA) { extractAmbientAccentColor(photoA, Color(0xFF4A1830)) }
    val rawGlowB = remember(photoB) { extractAmbientAccentColor(photoB, Color(0xFF1D3354)) }
    val glowA by animateColorAsState(targetValue = rawGlowA, animationSpec = tween(700), label = "glowA")
    val glowB by animateColorAsState(targetValue = rawGlowB, animationSpec = tween(700), label = "glowB")

    val cardShape = RoundedCornerShape(28.dp)
    Box(
        modifier = modifier
            .fillMaxWidth()
            .clip(cardShape)
            .background(ElevatedCardBg)
            .border(width = 0.8.dp, color = HairlineBorder, shape = cardShape)
    ) {
        // Apple Music dynamic blurred artwork backdrop glow
        Canvas(modifier = Modifier.matchParentSize()) {
            drawRect(
                brush = Brush.radialGradient(
                    colors = listOf(
                        glowA.copy(alpha = 0.52f),
                        glowA.copy(alpha = 0.16f),
                        Color.Transparent
                    ),
                    center = Offset(size.width * 0.25f, size.height * 0.18f),
                    radius = size.width * 0.95f
                )
            )
            drawRect(
                brush = Brush.radialGradient(
                    colors = listOf(
                        glowB.copy(alpha = 0.45f),
                        glowB.copy(alpha = 0.12f),
                        Color.Transparent
                    ),
                    center = Offset(size.width * 0.82f, size.height * 0.42f),
                    radius = size.width * 0.85f
                )
            )
            drawRect(
                brush = Brush.verticalGradient(
                    colors = listOf(
                        Color.Transparent,
                        Color(0xCC161618),
                        ElevatedCardBg
                    ),
                    startY = size.height * 0.42f,
                    endY = size.height
                )
            )
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Album-art square stage
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp)
                    .aspectRatio(1f)
                    .shadow(
                        elevation = 24.dp,
                        shape = RoundedCornerShape(22.dp),
                        ambientColor = glowA,
                        spotColor = glowB
                    )
                    .clip(RoundedCornerShape(22.dp))
                    .background(Color(0xFF121216)),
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

            // Now-Playing title row + Apple Music transport buttons
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = config.effect.displayName,
                        style = MaterialTheme.typography.titleLarge,
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "Photo ${(pairIndex % uris.size) + 1} of ${uris.size} • ${config.effect.subtitle}",
                        style = MaterialTheme.typography.bodySmall,
                        color = Color.White.copy(alpha = 0.68f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .background(ElevatedCardBgHigh.copy(alpha = 0.85f))
                            .border(0.8.dp, HairlineBorder, CircleShape)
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
                            tint = Color.White,
                            modifier = Modifier.size(19.dp)
                        )
                    }

                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .clip(CircleShape)
                            .background(
                                Brush.linearGradient(listOf(AppleMusicRed, AppleMusicPink))
                            )
                            .clickable {
                                if (progress >= 0.99f) progress = 0f
                                isPlaying = !isPlaying
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                            contentDescription = if (isPlaying) "Pause preview" else "Play preview",
                            tint = Color.White,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                }
            }

            // Scrubber bar
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Slider(
                    value = progress,
                    onValueChange = { newProgress ->
                        isPlaying = false
                        progress = newProgress
                    },
                    valueRange = 0f..1f,
                    colors = SliderDefaults.colors(
                        thumbColor = Color.White,
                        activeTrackColor = Color.White.copy(alpha = 0.92f),
                        inactiveTrackColor = Color.White.copy(alpha = 0.20f)
                    ),
                    modifier = Modifier.fillMaxWidth()
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "LIVE PREVIEW",
                        style = MaterialTheme.typography.labelMedium,
                        color = LabelSecondary
                    )
                    Text(
                        text = "${(progress * 100).roundToInt()}%",
                        style = MaterialTheme.typography.labelMedium,
                        color = Color.White.copy(alpha = 0.78f),
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }

            // Capsule pill selectors
            AppleMusicPillSelector(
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

            AppleMusicPillSelector(
                label = "Frame Style",
                items = FrameStyle.entries,
                selected = config.frameStyle,
                itemLabel = { it.displayName },
                onSelect = onFrameStyleChange
            )

            AppleMusicPillSelector(
                label = "Photo Filter",
                items = PhotoFilter.entries,
                selected = config.photoFilter,
                itemLabel = { it.displayName },
                onSelect = onPhotoFilterChange
            )
        }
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
