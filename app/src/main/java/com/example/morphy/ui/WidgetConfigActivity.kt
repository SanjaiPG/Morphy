package com.example.morphy.ui

import android.appwidget.AppWidgetManager
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import android.util.Log
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.example.morphy.R
import com.example.morphy.data.GalleryAlbumRepository
import com.example.morphy.data.WidgetPreferencesRepository
import com.example.morphy.domain.model.WidgetConfig
import com.example.morphy.ui.components.AlbumPickerSheet
import com.example.morphy.ui.components.rememberAlbumsState
import com.example.morphy.ui.theme.MorphyTheme
import com.example.morphy.widget.WidgetUpdater
import kotlinx.coroutines.launch

/** Edits one widget. The launcher opens it for a new widget; the app and the widget itself reopen it. */
class WidgetConfigActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            SystemBarStyle.dark(Color.TRANSPARENT),
            SystemBarStyle.dark(Color.TRANSPARENT)
        )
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
                WidgetConfigScreen(widgetId, repo, onCancel = ::finish, onSaved = {
                    // Drawn before leaving, so the home screen already shows the finished widget.
                    runCatching { WidgetUpdater.apply(applicationContext, widgetId) }
                        .onFailure { Log.w("MorphyWidget", "Widget $widgetId not drawn", it) }
                    setResult(RESULT_OK, Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, widgetId))
                    finish()
                })
            }
        }
    }

    companion object {
        fun intent(context: Context, widgetId: Int): Intent =
            Intent(context, WidgetConfigActivity::class.java)
                .setAction(AppWidgetManager.ACTION_APPWIDGET_CONFIGURE)
                .putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, widgetId)
    }
}

@Composable
private fun WidgetConfigScreen(
    widgetId: Int,
    repo: WidgetPreferencesRepository,
    onCancel: () -> Unit,
    onSaved: suspend () -> Unit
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

    Studio(
        config = config,
        onEdit = { transform -> config = config?.let(transform) },
        onChooseAlbum = { choosingAlbum = true },
        shutter = Shutter(if (isNew) "Add widget" else "Save", R.drawable.ic_check, busy = isSaving) {
            config?.let { edited ->
                isSaving = true
                scope.launch {
                    repo.saveWidgetConfig(edited)
                    onSaved()
                }
            }
        },
        corner = { GlassButton(R.drawable.ic_close, "Cancel", Modifier.size(52.dp), onClick = onCancel) }
    )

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
