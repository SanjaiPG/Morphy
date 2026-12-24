package com.example.morphy.ui

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.example.morphy.R
import com.example.morphy.data.WidgetPreferencesRepository
import com.example.morphy.domain.model.PhotoFilter
import com.example.morphy.domain.model.WidgetConfig
import com.example.morphy.ui.components.AlbumPickerSheet
import com.example.morphy.ui.components.PhotoThumb
import com.example.morphy.ui.components.photoCount
import com.example.morphy.ui.components.rememberAlbumsState
import com.example.morphy.ui.components.sourceName
import com.example.morphy.widget.MorphyWidgetProvider
import com.example.morphy.widget.WidgetUpdater
import kotlinx.coroutines.launch

private enum class Sheet { ALBUMS, WIDGETS }

@Composable
fun HomeScreen(repo: WidgetPreferencesRepository) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }
    val studio = rememberStudioState(repo)
    val albums = rememberAlbumsState()
    val saved by remember(repo) { repo.observeAllWidgetConfigs() }.collectAsState(emptyList())
    var sheet by rememberSaveable { mutableStateOf<Sheet?>(null) }

    // The launcher owns this list; saved settings alone can include widgets that are already gone.
    var placed by remember { mutableStateOf(placedWidgetIds(context)) }
    LifecycleResumeEffect(saved) {
        placed = placedWidgetIds(context)
        onPauseOrDispose { }
    }

    Box {
        Studio(
            config = studio.config,
            onEdit = studio::edit,
            onChooseAlbum = { sheet = Sheet.ALBUMS },
            shutter = Shutter("Add to home", R.drawable.ic_add) {
                if (!requestPinWidget(context)) {
                    scope.launch {
                        snackbar.showSnackbar("Your launcher can't add it from here. Add Morphy from its widget list instead.")
                    }
                }
            },
            corner = {
                BadgedBox(badge = { if (placed.isNotEmpty()) Badge { Text("${placed.size}") } }) {
                    GlassButton(R.drawable.ic_widgets, "Your widgets", Modifier.size(52.dp)) { sheet = Sheet.WIDGETS }
                }
            }
        )
        SnackbarHost(snackbar, Modifier.align(Alignment.TopCenter).safeDrawingPadding())
    }

    when (sheet) {
        Sheet.ALBUMS -> AlbumPickerSheet(
            albums,
            studio.config?.bucketId,
            onDismiss = { sheet = null },
            onAlbumSelected = { album ->
                sheet = null
                studio.edit {
                    it.copy(
                        bucketId = album.bucketId,
                        // Enough to preview straight away; the full list follows from the gallery.
                        photoUris = listOf(album.coverUri),
                        albumName = album.name,
                        currentIndex = 0
                    )
                }
            }
        )

        Sheet.WIDGETS -> WidgetsSheet(placed, saved.associateBy { it.widgetId }, onDismiss = { sheet = null })
        null -> Unit
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun WidgetsSheet(ids: List<Int>, configs: Map<Int, WidgetConfig>, onDismiss: () -> Unit) {
    val context = LocalContext.current
    ModalBottomSheet(onDismissRequest = onDismiss) {
        LazyColumn(contentPadding = PaddingValues(bottom = 24.dp)) {
            item {
                Column(
                    Modifier.padding(start = 24.dp, end = 24.dp, bottom = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text("On your home screen", style = MaterialTheme.typography.headlineSmall)
                    Text(
                        if (ids.isEmpty()) {
                            "Nothing here yet. Close this and use the round button to add your first widget."
                        } else {
                            "Tap a widget's left or right edge to change its photo, or its middle to edit it."
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            items(ids, key = { it }) { id ->
                WidgetRow(
                    configs[id],
                    onEdit = { context.startActivity(WidgetConfigActivity.intent(context, id)) },
                    onStep = { forward -> WidgetUpdater.stepSoon(context, id, forward) }
                )
            }
        }
    }
}

@Composable
private fun WidgetRow(config: WidgetConfig?, onEdit: () -> Unit, onStep: (Boolean) -> Unit) {
    val photos = config?.displayPhotos().orEmpty()
    Row(
        Modifier
            .fillMaxWidth()
            .clickable(onClickLabel = "Edit widget", onClick = onEdit)
            .padding(start = 24.dp, end = 12.dp, top = 10.dp, bottom = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        PhotoThumb(
            photos.getOrNull(Math.floorMod(config?.currentIndex ?: 0, photos.size.coerceAtLeast(1)))
                ?: WidgetConfig.SAMPLE_URIS.first(),
            null,
            Modifier.size(64.dp).clip(MaterialTheme.shapes.medium),
            config?.photoFilter ?: PhotoFilter.ORIGINAL
        )
        Column(Modifier.weight(1f).padding(horizontal = 16.dp)) {
            Text(
                config?.let(::sourceName) ?: "New widget",
                style = MaterialTheme.typography.titleMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                when {
                    config == null -> "Tap to set it up"
                    config.isAlbumUnreadable -> "Can't read this album"
                    else -> "${config.effect.displayName}, ${photoCount(photos.size)}"
                },
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        if (photos.size > 1) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                GlassButton(R.drawable.ic_skip_previous, "Previous photo") { onStep(false) }
                GlassButton(R.drawable.ic_skip_next, "Next photo") { onStep(true) }
            }
        }
    }
}

private fun placedWidgetIds(context: Context): List<Int> =
    AppWidgetManager.getInstance(context)
        .getAppWidgetIds(ComponentName(context, MorphyWidgetProvider::class.java))
        .sorted()

private fun requestPinWidget(context: Context): Boolean {
    val manager = AppWidgetManager.getInstance(context)
    if (!manager.isRequestPinAppWidgetSupported) return false
    val onPinned = PendingIntent.getBroadcast(
        context,
        9001,
        Intent(context, MorphyWidgetProvider::class.java).setAction(MorphyWidgetProvider.ACTION_WIDGET_PINNED),
        // Mutable because the system fills in the new widget's id.
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE
    )
    val provider = ComponentName(context, MorphyWidgetProvider::class.java)
    return runCatching { manager.requestPinAppWidget(provider, null, onPinned) }.getOrDefault(false)
}
