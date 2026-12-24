package com.example.morphy.ui

import android.content.Intent
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.DrawableRes
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.min
import com.example.morphy.R
import com.example.morphy.domain.model.FrameStyle
import com.example.morphy.domain.model.PhotoFilter
import com.example.morphy.domain.model.RefreshInterval
import com.example.morphy.domain.model.RotationInterval
import com.example.morphy.domain.model.TransitionEffect
import com.example.morphy.domain.model.WidgetConfig
import com.example.morphy.ui.components.EffectDial
import com.example.morphy.ui.components.MorphLoader
import com.example.morphy.ui.components.MotionPreview
import com.example.morphy.ui.components.PhotoBackdrop
import com.example.morphy.ui.components.PhotoThumb
import com.example.morphy.ui.components.sourceName
import com.example.morphy.ui.theme.Glass
import kotlin.math.max
import kotlin.math.roundToInt

private enum class Tool(val label: String, @param:DrawableRes val icon: Int) {
    FILTER("Filter", R.drawable.ic_palette),
    FRAME("Frame", R.drawable.ic_filter_frames),
    TIMING("Timing", R.drawable.ic_speed),
    ORDER("Order", R.drawable.ic_photo_library)
}

private enum class WidgetShape(val aspect: Float, @param:DrawableRes val icon: Int) {
    SQUARE(1f, R.drawable.ic_crop_square),
    TALL(0.72f, R.drawable.ic_crop_portrait),
    WIDE(1.8f, R.drawable.ic_crop_landscape)
}

typealias ConfigEdit = ((WidgetConfig) -> WidgetConfig) -> Unit

/** What the big round button does: it places a new widget or saves an existing one. */
class Shutter(val label: String, @param:DrawableRes val icon: Int, val busy: Boolean = false, val onClick: () -> Unit)

/**
 * The whole editor, laid out like a camera: the photo is the screen, tools float along its side,
 * effects sit on a dial and one round button finishes the job.
 */
@Composable
fun Studio(
    config: WidgetConfig?,
    onEdit: ConfigEdit,
    onChooseAlbum: () -> Unit,
    shutter: Shutter,
    corner: @Composable () -> Unit
) {
    var shownPhoto by remember { mutableStateOf<String?>(null) }
    var tool by rememberSaveable { mutableStateOf<Tool?>(null) }
    BackHandler(enabled = tool != null) { tool = null }

    CompositionLocalProvider(LocalContentColor provides MaterialTheme.colorScheme.onBackground) {
        PhotoBackdrop(shownPhoto, config?.photoFilter ?: PhotoFilter.ORIGINAL)
        if (config == null) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { MorphLoader("Loading") }
            return@CompositionLocalProvider
        }
        BoxWithConstraints(Modifier.fillMaxSize().safeDrawingPadding()) {
            val stage: @Composable (Modifier) -> Unit = { modifier ->
                Stage(config, tool, { tool = if (tool == it) null else it }, { shownPhoto = it }, modifier)
            }
            val controls: @Composable () -> Unit = {
                ToolTray(config, tool, onEdit)
                EffectDial(config.effect, { effect -> onEdit { it.copy(effect = effect) } })
                BottomRow(config, onEdit, shutter, corner)
            }
            if (maxWidth > maxHeight) {
                Row(Modifier.fillMaxSize()) {
                    stage(Modifier.weight(1f).fillMaxHeight())
                    Column(
                        Modifier.width(380.dp).fillMaxHeight().verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.Center
                    ) {
                        SourcePill(config, onChooseAlbum, onEdit)
                        controls()
                    }
                }
            } else {
                Column(Modifier.fillMaxSize()) {
                    SourcePill(config, onChooseAlbum, onEdit)
                    stage(Modifier.weight(1f).fillMaxWidth())
                    controls()
                }
            }
        }
    }
}

/** Shows where the photos come from, and is the way to change that. */
@Composable
private fun SourcePill(config: WidgetConfig, onChooseAlbum: () -> Unit, onEdit: ConfigEdit) {
    val context = LocalContext.current
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia()) { uris ->
        if (uris.isEmpty()) return@rememberLauncherForActivityResult
        val added = uris.map { uri ->
            // Without a lasting grant the widget would lose these photos after a restart.
            runCatching {
                context.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            uri.toString()
        }
        onEdit {
            // Picking photos leaves an album behind but adds to an earlier selection.
            val kept = if (it.bucketId == null) it.photoUris else emptyList()
            it.copy(bucketId = null, albumName = "", photoUris = (kept + added).distinct(), currentIndex = 0)
        }
    }
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(
            Modifier
                .weight(1f, fill = false)
                .widthIn(max = 280.dp)
                .clip(CircleShape)
                .background(Glass)
                .clickable(onClickLabel = "Choose an album", onClick = onChooseAlbum)
                .padding(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            PhotoThumb(
                config.displayPhotos().firstOrNull() ?: WidgetConfig.SAMPLE_URIS.first(),
                null,
                Modifier.size(38.dp).clip(CircleShape)
            )
            Column(Modifier.padding(start = 10.dp, end = 16.dp)) {
                Text(
                    sourceName(config),
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    if (config.photoUris.isEmpty()) "Tap to use your photos" else "${config.photoUris.size} photos",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1
                )
            }
        }
        GlassButton(
            R.drawable.ic_add_photo_alternate,
            "Pick single photos",
            Modifier.padding(start = 8.dp)
        ) { picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }
    }
}

@Composable
private fun Stage(
    config: WidgetConfig,
    openTool: Tool?,
    onTool: (Tool) -> Unit,
    onPhotoShown: (String) -> Unit,
    modifier: Modifier
) {
    var shape by rememberSaveable { mutableStateOf(WidgetShape.SQUARE) }
    val photos = remember(config.photoUris, config.shufflePhotos, config.widgetId, config.bucketId) {
        config.displayPhotos()
    }
    Row(modifier.padding(start = 16.dp, end = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        BoxWithConstraints(Modifier.weight(1f).fillMaxHeight(), contentAlignment = Alignment.Center) {
            if (photos.isEmpty()) {
                Text(
                    "Morphy can't see any photos in this album. Tap its name above to pick another or change photo access.",
                    style = MaterialTheme.typography.bodyLarge,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(horizontal = 16.dp)
                )
                return@BoxWithConstraints
            }
            val targetWidth = min(maxWidth, maxHeight * shape.aspect)
            val targetHeight = targetWidth / shape.aspect
            val width by animateDpAsState(targetWidth, label = "previewWidth")
            val height by animateDpAsState(targetHeight, label = "previewHeight")
            val (pixelWidth, pixelHeight) = with(LocalDensity.current) {
                val w = targetWidth.toPx()
                val h = targetHeight.toPx()
                val scale = minOf(1f, 1080f / max(w, h).coerceAtLeast(1f))
                (w * scale).roundToInt().coerceAtLeast(1) to (h * scale).roundToInt().coerceAtLeast(1)
            }
            MotionPreview(
                config, photos, pixelWidth, pixelHeight, onPhotoShown,
                Modifier.size(width, height).clip(
                    // Launchers round every widget; the frames that bring their own outline are left alone.
                    when (config.frameStyle) {
                        FrameStyle.FULL_BLEED, FrameStyle.ROUNDED_SQUIRCLE -> MaterialTheme.shapes.large
                        FrameStyle.CIRCLE, FrameStyle.PRINT -> MaterialTheme.shapes.small
                    }
                )
            )
        }
        Column(
            Modifier.padding(start = 8.dp).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Tool.entries.forEach { tool ->
                if (tool != Tool.ORDER || config.photoUris.size > 1) {
                    RailButton(tool.icon, tool.label, tool == openTool) { onTool(tool) }
                }
            }
            RailButton(shape.icon, "Shape", false) {
                shape = WidgetShape.entries[(shape.ordinal + 1) % WidgetShape.entries.size]
            }
        }
    }
}

@Composable
private fun RailButton(@DrawableRes icon: Int, label: String, active: Boolean, onClick: () -> Unit) {
    Column(
        Modifier
            .clip(MaterialTheme.shapes.medium)
            .background(if (active) Color.White else Color.Transparent)
            .selectable(active, role = Role.Button, onClick = onClick)
            .width(60.dp)
            .heightIn(min = 56.dp)
            .padding(vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterVertically)
    ) {
        val tint = if (active) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onBackground
        Icon(painterResource(icon), null, tint = tint)
        Text(label, style = MaterialTheme.typography.labelMedium, color = tint, maxLines = 1)
    }
}

/** One slim strip that belongs to whichever tool is open, or describes the effect when none is. */
@Composable
private fun ToolTray(config: WidgetConfig, tool: Tool?, onEdit: ConfigEdit) {
    AnimatedContent(tool, label = "tray", modifier = Modifier.fillMaxWidth()) { open ->
        Box(
            Modifier.fillMaxWidth().heightIn(min = 96.dp).padding(vertical = 8.dp),
            contentAlignment = Alignment.Center
        ) {
            when (open) {
                null -> Text(
                    config.effect.subtitle,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(horizontal = 32.dp)
                )
                Tool.FILTER -> FilterStrip(config, onEdit)
                Tool.FRAME -> Pills(FrameStyle.entries, config.frameStyle, { it.displayName }) { frame ->
                    onEdit { it.copy(frameStyle = frame) }
                }
                Tool.TIMING -> if (config.isAnimated) {
                    Pills(RefreshInterval.entries, config.interval, { it.displayName }) { hold ->
                        onEdit { it.copy(interval = hold) }
                    }
                } else {
                    Pills(RotationInterval.entries, config.rotation, { it.displayName }) { rotation ->
                        onEdit { it.copy(rotation = rotation) }
                    }
                }
                Tool.ORDER -> OrderStrip(config, onEdit)
            }
        }
    }
}

@Composable
private fun FilterStrip(config: WidgetConfig, onEdit: ConfigEdit) {
    val sample = config.displayPhotos().firstOrNull() ?: WidgetConfig.SAMPLE_URIS.first()
    LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        items(PhotoFilter.entries, key = { it.name }) { filter ->
            val active = filter == config.photoFilter
            Column(
                Modifier.selectable(active, role = Role.RadioButton) { onEdit { it.copy(photoFilter = filter) } },
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                PhotoThumb(sample, null, Modifier.size(58.dp).ringed(active).clip(CircleShape), filter)
                Text(
                    filter.displayName,
                    style = MaterialTheme.typography.labelMedium,
                    color = if (active) MaterialTheme.colorScheme.onBackground else MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

private fun Modifier.ringed(active: Boolean): Modifier =
    if (active) border(2.dp, Color.White, CircleShape).padding(4.dp) else this

@Composable
private fun <T> Pills(options: List<T>, selected: T, label: (T) -> String, onSelect: (T) -> Unit) {
    Row(
        Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        options.forEach { option ->
            val active = option == selected
            Box(
                Modifier
                    .clip(CircleShape)
                    .background(if (active) Color.White else Glass)
                    .selectable(active, role = Role.RadioButton) { onSelect(option) }
                    .heightIn(min = 48.dp)
                    .padding(horizontal = 20.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    label(option),
                    style = MaterialTheme.typography.labelLarge,
                    color = if (active) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onBackground
                )
            }
        }
    }
}

@Composable
private fun OrderStrip(config: WidgetConfig, onEdit: ConfigEdit) {
    val photos = config.photoUris
    var selected by remember(config.bucketId) { mutableStateOf<String?>(null) }
    val index = selected?.let(photos::indexOf) ?: -1

    fun arrange(updated: List<String>) = onEdit {
        it.copy(
            bucketId = null,
            photoUris = updated,
            albumName = if (updated.isEmpty()) "" else it.albumName,
            currentIndex = 0
        )
    }

    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            itemsIndexed(photos, key = { _, uri -> uri }) { position, uri ->
                val active = uri == selected
                PhotoThumb(
                    uri,
                    "Photo ${position + 1}",
                    Modifier
                        .animateItem()
                        .size(56.dp)
                        .selectable(active, role = Role.Button) { selected = if (active) null else uri }
                        .ringed(active)
                        .clip(CircleShape)
                )
            }
        }
        if (index < 0) {
            Row(Modifier.padding(top = 8.dp)) {
                Pills(listOf(false, true), config.shufflePhotos, { if (it) "Shuffled" else "In order" }) { shuffle ->
                    onEdit { it.copy(shufflePhotos = shuffle, currentIndex = 0) }
                }
            }
        } else {
            Row(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                GlassButton(R.drawable.ic_arrow_back, "Move earlier", enabled = index > 0) {
                    arrange(photos.moved(index, -1))
                }
                GlassButton(R.drawable.ic_delete_outline, "Remove from widget") {
                    arrange(photos - photos[index])
                    selected = null
                }
                GlassButton(R.drawable.ic_arrow_forward, "Move later", enabled = index < photos.lastIndex) {
                    arrange(photos.moved(index, 1))
                }
            }
        }
    }
}

@Composable
private fun BottomRow(config: WidgetConfig, onEdit: ConfigEdit, shutter: Shutter, corner: @Composable () -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 36.dp, vertical = 16.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        corner()
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Box(
                Modifier
                    .size(76.dp)
                    .border(3.dp, Color.White, CircleShape)
                    .padding(7.dp)
                    .clip(CircleShape)
                    .background(Color.White)
                    .clickable(enabled = !shutter.busy, role = Role.Button, onClick = shutter.onClick)
                    .semantics { contentDescription = shutter.label },
                contentAlignment = Alignment.Center
            ) {
                if (shutter.busy) {
                    CircularProgressIndicator(Modifier.size(28.dp), color = MaterialTheme.colorScheme.onPrimary)
                } else {
                    Icon(
                        painterResource(shutter.icon), null,
                        tint = MaterialTheme.colorScheme.onPrimary,
                        modifier = Modifier.size(30.dp)
                    )
                }
            }
            Text(shutter.label, style = MaterialTheme.typography.labelMedium, modifier = Modifier.padding(top = 6.dp))
        }
        GlassButton(R.drawable.ic_casino, "Surprise me with a random look", Modifier.size(52.dp)) {
            onEdit(surpriseLook(config))
        }
    }
}

@Composable
fun GlassButton(
    @DrawableRes icon: Int,
    description: String,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    onClick: () -> Unit
) {
    IconButton(onClick, modifier.size(48.dp).clip(CircleShape).background(Glass), enabled = enabled) {
        Icon(painterResource(icon), description)
    }
}

internal fun <T> List<T>.moved(index: Int, by: Int): List<T> =
    toMutableList().apply { add(index + by, removeAt(index)) }

/**
 * Picks a random look whose motion always differs from the current one. The picks are made here, not
 * in the returned edit, because an edit runs twice: once for the screen and once when saving.
 */
internal fun surpriseLook(current: WidgetConfig): (WidgetConfig) -> WidgetConfig {
    val effect = TransitionEffect.entries.filter { it != current.effect && it != TransitionEffect.PHOTO }.random()
    val frame = FrameStyle.entries.random()
    val filter = PhotoFilter.entries.random()
    return { it.copy(effect = effect, frameStyle = frame, photoFilter = filter) }
}
