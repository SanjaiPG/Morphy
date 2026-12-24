package com.example.morphy.ui.components

import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.example.morphy.R
import com.example.morphy.domain.model.FrameStyle
import com.example.morphy.domain.model.PhotoFilter
import com.example.morphy.domain.model.RefreshInterval
import com.example.morphy.domain.model.RotationInterval
import com.example.morphy.domain.model.TransitionEffect
import com.example.morphy.domain.model.WidgetConfig

private enum class EditorTab(val label: String) { MOTION("Motion"), LOOK("Look"), PHOTOS("Photos") }

typealias ConfigEdit = ((WidgetConfig) -> WidgetConfig) -> Unit

/** The preview stays in view while its controls change beneath it, or beside it when the window is wide. */
@Composable
fun WidgetEditor(
    config: WidgetConfig,
    onEdit: ConfigEdit,
    onChooseAlbum: () -> Unit,
    modifier: Modifier = Modifier
) {
    BoxWithConstraints(modifier.fillMaxSize()) {
        if (maxWidth > maxHeight) {
            Row(Modifier.fillMaxSize()) {
                PreviewStage(config, Modifier.weight(1f).fillMaxHeight().padding(start = 16.dp, bottom = 12.dp))
                EditorControls(config, onEdit, onChooseAlbum, Modifier.weight(1f).fillMaxHeight())
            }
        } else {
            val controlsHeight = minOf(296.dp, maxHeight * 0.55f)
            Column(Modifier.fillMaxSize()) {
                PreviewStage(config, Modifier.weight(1f).fillMaxWidth().padding(horizontal = 16.dp))
                EditorControls(config, onEdit, onChooseAlbum, Modifier.fillMaxWidth().height(controlsHeight))
            }
        }
    }
}

@Composable
private fun EditorControls(
    config: WidgetConfig,
    onEdit: ConfigEdit,
    onChooseAlbum: () -> Unit,
    modifier: Modifier
) {
    var tab by rememberSaveable { mutableStateOf(EditorTab.MOTION) }
    Column(modifier) {
        PrimaryTabRow(selectedTabIndex = tab.ordinal, containerColor = Color.Transparent) {
            EditorTab.entries.forEach { entry ->
                Tab(selected = entry == tab, onClick = { tab = entry }, text = { Text(entry.label) })
            }
        }
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            when (tab) {
                EditorTab.MOTION -> MotionControls(config, onEdit)
                EditorTab.LOOK -> LookControls(config, onEdit)
                EditorTab.PHOTOS -> PhotoControls(config, onEdit, onChooseAlbum)
            }
        }
    }
}

@Composable
private fun MotionControls(config: WidgetConfig, onEdit: ConfigEdit) {
    LazyRow(
        contentPadding = PaddingValues(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        items(TransitionEffect.entries, key = { it.name }) { effect ->
            OptionTile(effect.displayName, effect == config.effect, { onEdit { it.copy(effect = effect) } }) {
                EffectGlyph(effect, Modifier.size(64.dp))
            }
        }
    }
    Text(
        config.effect.subtitle,
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(horizontal = 20.dp)
    )
    if (config.isAnimated) {
        ChipGroup("Pace", RefreshInterval.entries, config.interval, { "${it.displayName}, ${it.shortLabel}" }) { pace ->
            onEdit { it.copy(interval = pace) }
        }
    } else {
        ChipGroup("New photo every", RotationInterval.entries, config.rotation, { it.displayName }) { rotation ->
            onEdit { it.copy(rotation = rotation) }
        }
    }
}

@Composable
private fun LookControls(config: WidgetConfig, onEdit: ConfigEdit) {
    val sample = remember(config.photoUris, config.bucketId) {
        config.displayPhotos().firstOrNull() ?: WidgetConfig.SAMPLE_URIS.first()
    }
    LazyRow(
        contentPadding = PaddingValues(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        items(PhotoFilter.entries, key = { it.name }) { filter ->
            OptionTile(filter.displayName, filter == config.photoFilter, { onEdit { it.copy(photoFilter = filter) } }) {
                PhotoThumb(sample, null, Modifier.size(64.dp).clip(MaterialTheme.shapes.small), filter)
            }
        }
    }
    ChipGroup("Frame", FrameStyle.entries, config.frameStyle, { it.displayName }) { frame ->
        onEdit { it.copy(frameStyle = frame) }
    }
}

@Composable
private fun PhotoControls(config: WidgetConfig, onEdit: ConfigEdit, onChooseAlbum: () -> Unit) {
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
    val photos = config.photoUris
    var selected by remember(config.bucketId) { mutableStateOf<String?>(null) }
    val selectedIndex = selected?.let(photos::indexOf) ?: -1

    fun setPhotos(updated: List<String>) = onEdit {
        it.copy(
            bucketId = null,
            photoUris = updated,
            albumName = if (updated.isEmpty()) "" else it.albumName,
            currentIndex = 0
        )
    }

    Row(Modifier.padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Button(onClick = onChooseAlbum, modifier = Modifier.weight(1f)) { Text("Choose album") }
        OutlinedButton(
            onClick = { picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
            modifier = Modifier.weight(1f)
        ) { Text(if (photos.isNotEmpty() && config.bucketId == null) "Add photos" else "Pick photos") }
    }

    if (photos.isNotEmpty()) {
        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            itemsIndexed(photos, key = { _, uri -> uri }) { position, uri ->
                val isSelected = uri == selected
                PhotoThumb(
                    uri,
                    "Photo ${position + 1}",
                    Modifier
                        .animateItem()
                        .size(64.dp)
                        .clip(MaterialTheme.shapes.small)
                        .then(
                            if (isSelected) {
                                Modifier.border(3.dp, MaterialTheme.colorScheme.primary, MaterialTheme.shapes.small)
                            } else {
                                Modifier
                            }
                        )
                        .selectable(isSelected, role = Role.Button) { selected = if (isSelected) null else uri }
                )
            }
        }
        Row(
            Modifier.fillMaxWidth().padding(start = 20.dp, end = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (selectedIndex < 0) {
                Text(
                    "Tap a photo to move or remove it",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f)
                )
                TextButton(onClick = { setPhotos(emptyList()) }) { Text("Clear") }
            } else {
                Text(
                    "Photo ${selectedIndex + 1} of ${photos.size}",
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.weight(1f)
                )
                IconButton(onClick = { setPhotos(photos.moved(selectedIndex, -1)) }, enabled = selectedIndex > 0) {
                    Icon(painterResource(R.drawable.ic_arrow_back), "Move earlier")
                }
                IconButton(
                    onClick = { setPhotos(photos.moved(selectedIndex, 1)) },
                    enabled = selectedIndex < photos.lastIndex
                ) { Icon(painterResource(R.drawable.ic_arrow_forward), "Move later") }
                IconButton(onClick = {
                    setPhotos(photos - photos[selectedIndex])
                    selected = null
                }) { Icon(painterResource(R.drawable.ic_delete_outline), "Remove from widget") }
            }
        }
    }

    Row(
        Modifier
            .fillMaxWidth()
            .toggleable(config.shufflePhotos, role = Role.Switch) { on ->
                onEdit { it.copy(shufflePhotos = on, currentIndex = 0) }
            }
            .padding(horizontal = 20.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text("Shuffle", style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
        Switch(checked = config.shufflePhotos, onCheckedChange = null)
    }
}

internal fun <T> List<T>.moved(index: Int, by: Int): List<T> =
    toMutableList().apply { add(index + by, removeAt(index)) }

@Composable
private fun <T> ChipGroup(
    label: String,
    options: List<T>,
    selected: T,
    text: (T) -> String,
    onSelect: (T) -> Unit
) {
    Column {
        Text(
            label,
            style = MaterialTheme.typography.titleMedium,
            modifier = Modifier.padding(horizontal = 20.dp)
        )
        Row(
            Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            options.forEach { option ->
                FilterChip(
                    selected = option == selected,
                    onClick = { onSelect(option) },
                    label = { Text(text(option)) }
                )
            }
        }
    }
}

@Composable
private fun OptionTile(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    picture: @Composable () -> Unit
) {
    val shape = MaterialTheme.shapes.medium
    Column(
        Modifier
            .clip(shape)
            .selectable(selected, role = Role.RadioButton, onClick = onClick)
            .border(2.dp, if (selected) MaterialTheme.colorScheme.primary else Color.Transparent, shape)
            .padding(6.dp)
            .width(68.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        picture()
        Text(
            label,
            style = MaterialTheme.typography.labelLarge,
            maxLines = 1,
            color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
        )
    }
}

/** A small diagram of each effect: blue is the current photo, yellow the next one arriving. */
@Composable
private fun EffectGlyph(effect: TransitionEffect, modifier: Modifier) {
    val from = MaterialTheme.colorScheme.primary
    val to = MaterialTheme.colorScheme.secondary
    Canvas(modifier.clip(MaterialTheme.shapes.small)) { drawEffect(effect, from, to) }
}

private fun DrawScope.drawEffect(effect: TransitionEffect, from: Color, to: Color) {
    drawRect(from)
    val w = size.width
    val h = size.height
    when (effect) {
        TransitionEffect.PHOTO -> drawCircle(to, w * 0.13f, Offset(w * 0.68f, h * 0.32f))

        TransitionEffect.DISSOLVE -> for (i in 0 until 6) {
            drawRect(to.copy(alpha = i / 5f), Offset(w * i / 6f, 0f), Size(w / 6f + 1f, h))
        }

        TransitionEffect.GRID_REVEAL -> {
            val cell = w / 5f
            listOf(0 to 4, 0 to 3, 1 to 4, 1 to 3, 2 to 4, 1 to 2, 2 to 3, 3 to 4, 4 to 1, 4 to 0, 3 to 0)
                .forEach { (x, y) -> drawRect(to, Offset(x * cell, y * cell), Size(cell + 0.5f, cell + 0.5f)) }
        }

        TransitionEffect.JIGSAW_DUOTONE -> {
            drawRect(to, Offset(w / 2f, 0f), Size(w / 2f, h))
            drawCircle(from, w * 0.14f, Offset(w * 0.6f, h * 0.3f))
            drawCircle(to, w * 0.14f, Offset(w * 0.4f, h * 0.7f))
        }

        TransitionEffect.NESTED_ZOOM_BLUR -> {
            for (i in 0 until 3) {
                val inset = w * (0.12f + 0.12f * i)
                drawRoundRect(
                    if (i % 2 == 0) to else from,
                    Offset(inset, inset),
                    Size(w - inset * 2, h - inset * 2),
                    CornerRadius(w * 0.06f)
                )
            }
        }

        TransitionEffect.IRIS -> drawCircle(to, w * 0.3f, center)

        TransitionEffect.BLINDS -> for (i in 0 until 4) {
            drawRect(to, Offset(w * i / 4f, 0f), Size(w / 4f * (0.85f - 0.2f * i), h))
        }
    }
}
