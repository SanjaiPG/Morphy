package com.example.morphy.ui

import android.appwidget.AppWidgetManager
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import com.example.morphy.data.GalleryAlbumRepository
import com.example.morphy.data.WidgetPreferencesRepository
import com.example.morphy.domain.model.WidgetConfig
import com.example.morphy.ui.components.AlbumPickerSheet
import com.example.morphy.ui.components.MorphLoader
import com.example.morphy.ui.components.WidgetEditor
import com.example.morphy.ui.components.rememberAlbumsState
import com.example.morphy.ui.theme.MorphyTheme
import com.example.morphy.widget.WidgetScheduler
import kotlinx.coroutines.launch

/** Edits one widget. The launcher opens it for a new widget; the app and the widget itself reopen it. */
class WidgetConfigActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        // Leaving without saving must cancel a widget that is still being added.
        setResult(RESULT_CANCELED)

        val widgetId = intent?.getIntExtra(
            AppWidgetManager.EXTRA_APPWIDGET_ID,
            AppWidgetManager.INVALID_APPWIDGET_ID
        ) ?: AppWidgetManager.INVALID_APPWIDGET_ID
        if (widgetId == AppWidgetManager.INVALID_APPWIDGET_ID) {
            finish()
            return
        }

        val repo = WidgetPreferencesRepository.getInstance(applicationContext)
        setContent {
            MorphyTheme {
                WidgetConfigScreen(widgetId, repo, onCancel = ::finish, onSaved = { config ->
                    WidgetScheduler.apply(applicationContext, config)
                    setResult(RESULT_OK, Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, widgetId))
                    finish()
                })
            }
        }
    }
}

@Composable
private fun WidgetConfigScreen(
    widgetId: Int,
    repo: WidgetPreferencesRepository,
    onCancel: () -> Unit,
    onSaved: (WidgetConfig) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val albums = rememberAlbumsState()
    var config by remember { mutableStateOf<WidgetConfig?>(null) }
    var isNew by remember { mutableStateOf(false) }
    var isSaving by remember { mutableStateOf(false) }
    var choosingAlbum by remember { mutableStateOf(false) }

    LaunchedEffect(widgetId) {
        val existing = repo.getWidgetConfig(widgetId)
        isNew = existing == null
        config = existing ?: repo.getStudioConfig().copy(widgetId = widgetId, currentIndex = 0)
    }

    Scaffold { padding ->
        Column(Modifier.fillMaxSize().padding(padding)) {
            ScreenHeader(if (isNew) "New widget" else "Edit widget") {
                TextButton(onClick = onCancel) { Text("Cancel") }
                Button(
                    enabled = config != null && !isSaving,
                    onClick = {
                        val edited = config ?: return@Button
                        isSaving = true
                        scope.launch {
                            repo.saveWidgetConfig(edited)
                            onSaved(edited)
                        }
                    }
                ) { Text(if (isNew) "Add" else "Save") }
            }
            val current = config
            if (current == null) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { MorphLoader("Loading widget") }
            } else {
                WidgetEditor(
                    current,
                    onEdit = { transform -> config = config?.let(transform) },
                    onChooseAlbum = { choosingAlbum = true }
                )
            }
        }
    }

    if (choosingAlbum) {
        AlbumPickerSheet(
            albums,
            config?.bucketId,
            onDismiss = { choosingAlbum = false },
            onAlbumSelected = { album ->
                choosingAlbum = false
                config = config?.copy(
                    bucketId = album.bucketId,
                    albumName = album.name,
                    photoUris = listOf(album.coverUri),
                    currentIndex = 0
                )
                scope.launch {
                    val photos = GalleryAlbumRepository.albumPhotos(context, album.bucketId)
                    if (config?.bucketId == album.bucketId) config = config?.copy(photoUris = photos)
                }
            }
        )
    }
}
