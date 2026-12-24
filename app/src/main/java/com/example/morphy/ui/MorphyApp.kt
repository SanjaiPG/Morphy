package com.example.morphy.ui

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import androidx.annotation.DrawableRes
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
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
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.example.morphy.R
import com.example.morphy.data.WidgetPreferencesRepository
import com.example.morphy.domain.model.FrameStyle
import com.example.morphy.domain.model.PhotoFilter
import com.example.morphy.domain.model.TransitionEffect
import com.example.morphy.domain.model.WidgetConfig
import com.example.morphy.ui.components.AlbumGrid
import com.example.morphy.ui.components.MorphLoader
import com.example.morphy.ui.components.WidgetEditor
import com.example.morphy.ui.components.photoCount
import com.example.morphy.ui.components.rememberAlbumsState
import com.example.morphy.widget.MorphyWidgetProvider
import com.example.morphy.widget.WidgetScheduler
import kotlinx.coroutines.launch

private enum class Destination(val label: String, @param:DrawableRes val icon: Int) {
    STUDIO("Studio", R.drawable.ic_tune),
    ALBUMS("Albums", R.drawable.ic_collections),
    WIDGETS("Widgets", R.drawable.ic_widgets)
}

@Composable
fun MorphyApp(repo: WidgetPreferencesRepository) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }
    val studio = rememberStudioState(repo)
    val albums = rememberAlbumsState()
    val savedWidgets by remember(repo) { repo.observeAllWidgetConfigs() }.collectAsState(emptyList())
    val screens = rememberSaveableStateHolder()
    var destination by rememberSaveable { mutableStateOf(Destination.STUDIO) }

    // The launcher owns this list; saved settings alone can include widgets that are already gone.
    var placedIds by remember { mutableStateOf(placedWidgetIds(context)) }
    LifecycleResumeEffect(savedWidgets) {
        placedIds = placedWidgetIds(context)
        onPauseOrDispose { }
    }

    val addWidget: () -> Unit = {
        if (!requestPinWidget(context)) {
            scope.launch {
                snackbar.showSnackbar("Your launcher can't add it from here. Add Morphy from its widget list instead.")
            }
        }
    }

    BoxWithConstraints {
        val wide = maxWidth > maxHeight
        Scaffold(
            snackbarHost = { SnackbarHost(snackbar) },
            bottomBar = {
                if (!wide) {
                    NavigationBar(containerColor = MaterialTheme.colorScheme.surfaceContainer) {
                        Destination.entries.forEach { entry ->
                            NavigationBarItem(
                                selected = entry == destination,
                                onClick = { destination = entry },
                                icon = { Icon(painterResource(entry.icon), contentDescription = null) },
                                label = { Text(entry.label) }
                            )
                        }
                    }
                }
            }
        ) { padding ->
            Row(Modifier.fillMaxSize().padding(padding)) {
                if (wide) {
                    NavigationRail(containerColor = MaterialTheme.colorScheme.background) {
                        Destination.entries.forEach { entry ->
                            NavigationRailItem(
                                selected = entry == destination,
                                onClick = { destination = entry },
                                icon = { Icon(painterResource(entry.icon), contentDescription = null) },
                                label = { Text(entry.label) }
                            )
                        }
                    }
                }
                screens.SaveableStateProvider(destination) {
                    when (destination) {
                        Destination.STUDIO -> Column {
                            ScreenHeader("Morphy") {
                                IconButton(
                                    onClick = { studio.config?.let { studio.edit(surpriseLook(it)) } },
                                    enabled = studio.config != null
                                ) { Icon(painterResource(R.drawable.ic_casino), "Surprise me with a random look") }
                                Button(onClick = addWidget) { Text("Add to home") }
                            }
                            val config = studio.config
                            if (config == null) {
                                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                    MorphLoader("Opening your studio")
                                }
                            } else {
                                WidgetEditor(
                                    config,
                                    onEdit = studio::edit,
                                    onChooseAlbum = { destination = Destination.ALBUMS }
                                )
                            }
                        }

                        Destination.ALBUMS -> Column {
                            ScreenHeader("Albums")
                            AlbumGrid(albums, studio.config?.bucketId, onAlbumSelected = { album ->
                                studio.edit {
                                    it.copy(
                                        bucketId = album.bucketId,
                                        // Enough to preview straight away; the full list follows from the gallery.
                                        photoUris = listOf(album.coverUri),
                                        albumName = album.name,
                                        currentIndex = 0
                                    )
                                }
                                destination = Destination.STUDIO
                                scope.launch {
                                    snackbar.showSnackbar("Using ${album.name}, ${photoCount(album.photoCount)}")
                                }
                            })
                        }

                        Destination.WIDGETS -> Column {
                            ScreenHeader("Widgets")
                            WidgetsScreen(
                                widgetIds = placedIds,
                                configs = remember(savedWidgets) { savedWidgets.associateBy { it.widgetId } },
                                onEdit = { id -> context.startActivity(editIntent(context, id)) },
                                onStep = { id, forward ->
                                    WidgetScheduler.triggerTransitionNow(
                                        context,
                                        id,
                                        if (forward) WidgetScheduler.DIRECTION_NEXT else WidgetScheduler.DIRECTION_PREV
                                    )
                                },
                                onAddWidget = addWidget
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun ScreenHeader(title: String, actions: @Composable RowScope.() -> Unit = {}) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 64.dp).padding(start = 20.dp, end = 16.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(title, style = MaterialTheme.typography.headlineMedium, modifier = Modifier.weight(1f))
        actions()
    }
}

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

private fun placedWidgetIds(context: Context): List<Int> =
    AppWidgetManager.getInstance(context)
        .getAppWidgetIds(ComponentName(context, MorphyWidgetProvider::class.java))
        .sorted()

private fun editIntent(context: Context, widgetId: Int) =
    Intent(context, WidgetConfigActivity::class.java)
        .setAction(AppWidgetManager.ACTION_APPWIDGET_CONFIGURE)
        .putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, widgetId)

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
