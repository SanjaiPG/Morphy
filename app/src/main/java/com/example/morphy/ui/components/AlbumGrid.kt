package com.example.morphy.ui.components

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.app.ActivityCompat
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.example.morphy.R
import com.example.morphy.data.GalleryAlbumRepository
import com.example.morphy.domain.model.GalleryAlbum
import com.example.morphy.domain.model.WidgetConfig
import kotlinx.coroutines.flow.collectLatest

private enum class PhotoAccess { NONE, PARTIAL, FULL }

private fun photoAccess(context: Context): PhotoAccess = when {
    !GalleryAlbumRepository.hasGalleryReadAccess(context) -> PhotoAccess.NONE
    Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE &&
        context.checkSelfPermission(Manifest.permission.READ_MEDIA_IMAGES) != PackageManager.PERMISSION_GRANTED ->
        PhotoAccess.PARTIAL
    else -> PhotoAccess.FULL
}

/** Album list that outlives the screens showing it, so returning to it is instant. */
@Stable
class AlbumsState(private val context: Context) {
    private var access by mutableStateOf(photoAccess(context))

    /** Null until the first load finishes. */
    var albums by mutableStateOf<List<GalleryAlbum>?>(null)
        private set

    val hasAccess: Boolean get() = access != PhotoAccess.NONE
    val isPartial: Boolean get() = access == PhotoAccess.PARTIAL

    internal suspend fun follow() {
        GalleryAlbumRepository.changes.collectLatest {
            if (hasAccess) albums = GalleryAlbumRepository.loadAlbums(context)
        }
    }

    /** Access can change in system settings while the app is in the background. */
    internal fun checkAccess(force: Boolean = false) {
        val now = photoAccess(context)
        if (now == access && !force) return
        access = now
        GalleryAlbumRepository.invalidate()
    }
}

@Composable
fun rememberAlbumsState(): AlbumsState {
    val context = LocalContext.current.applicationContext
    val state = remember { AlbumsState(context) }
    LaunchedEffect(state) { state.follow() }
    LifecycleResumeEffect(state) {
        state.checkAccess()
        onPauseOrDispose { }
    }
    return state
}

@Composable
fun AlbumGrid(
    state: AlbumsState,
    selectedBucketId: Long?,
    onAlbumSelected: (GalleryAlbum) -> Unit,
    modifier: Modifier = Modifier
) {
    val activity = LocalContext.current as? Activity
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        state.checkAccess(force = true)
        if (!state.hasAccess && activity != null) openSettingsIfBlocked(activity)
    }
    val requestAccess = { launcher.launch(GalleryAlbumRepository.requiredMediaPermissions()) }
    val albums = state.albums

    when {
        !state.hasAccess -> Notice(
            title = "Use an album from your gallery",
            body = "Allow photo access and your widget can follow a whole album. New photos show up on their own.",
            action = "Allow photo access",
            onAction = requestAccess,
            modifier = modifier
        )

        albums == null -> Box(modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            MorphLoader("Loading albums")
        }

        albums.isEmpty() -> Notice(
            title = "No albums yet",
            body = if (state.isPartial) {
                "None of the photos you shared with Morphy are available."
            } else {
                "Photos you take or save will appear here."
            },
            action = if (state.isPartial) "Change photo access" else null,
            onAction = requestAccess,
            modifier = modifier
        )

        else -> LazyVerticalGrid(
            columns = GridCells.Adaptive(148.dp),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 24.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = modifier.fillMaxSize()
        ) {
            if (state.isPartial) {
                item(key = "partial", span = { GridItemSpan(maxLineSpan) }) {
                    Column {
                        Text(
                            "Showing only the photos you shared with Morphy.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        TextButton(onClick = requestAccess, contentPadding = PaddingValues(0.dp)) {
                            Text("Change photo access")
                        }
                    }
                }
            }
            items(albums, key = { it.bucketId }) { album ->
                AlbumTile(album, album.bucketId == selectedBucketId) { onAlbumSelected(album) }
            }
        }
    }
}

/** After repeated refusals the system stops showing its dialog; settings is then the only way back. */
private fun openSettingsIfBlocked(activity: Activity) {
    val canAskAgain = GalleryAlbumRepository.requiredMediaPermissions()
        .any { ActivityCompat.shouldShowRequestPermissionRationale(activity, it) }
    if (canAskAgain) return
    runCatching {
        activity.startActivity(
            Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", activity.packageName, null))
        )
    }
}

@Composable
private fun AlbumTile(album: GalleryAlbum, selected: Boolean, onClick: () -> Unit) {
    val shape = MaterialTheme.shapes.medium
    Box(
        Modifier
            .aspectRatio(0.8f)
            .clip(shape)
            .clickable(role = Role.Button, onClick = onClick)
    ) {
        PhotoThumb(album.coverUri, contentDescription = null, Modifier.fillMaxSize())
        Column(
            Modifier
                .align(Alignment.BottomStart)
                .fillMaxWidth()
                .background(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.8f))))
                .padding(start = 14.dp, end = 14.dp, top = 40.dp, bottom = 12.dp)
        ) {
            Text(
                album.name,
                style = MaterialTheme.typography.titleMedium,
                color = Color.White,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                photoCount(album.photoCount),
                style = MaterialTheme.typography.bodySmall,
                color = Color.White
            )
        }
        if (selected) {
            Box(Modifier.fillMaxSize().border(3.dp, Color.White, shape))
            Icon(
                painterResource(R.drawable.ic_check_circle),
                contentDescription = "Current album",
                tint = Color.White,
                modifier = Modifier.align(Alignment.TopEnd).padding(12.dp).size(26.dp)
            )
        }
    }
}

/** What the widget's photos are called wherever they are listed. */
fun sourceName(config: WidgetConfig): String = when {
    config.albumName.isNotBlank() -> config.albumName
    config.photoUris.isNotEmpty() -> "Selected photos"
    else -> "Sample scenes"
}

fun photoCount(count: Int): String = if (count == 1) "1 photo" else "$count photos"

/** A full-area message with at most one thing to do about it. */
@Composable
fun Notice(
    title: String,
    body: String,
    action: String?,
    onAction: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier.fillMaxSize().padding(horizontal = 40.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterVertically)
    ) {
        Text(title, style = MaterialTheme.typography.titleLarge, textAlign = TextAlign.Center)
        Text(
            body,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center
        )
        if (action != null) {
            Button(onClick = onAction, modifier = Modifier.padding(top = 8.dp)) { Text(action) }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AlbumPickerSheet(
    state: AlbumsState,
    selectedBucketId: Long?,
    onDismiss: () -> Unit,
    onAlbumSelected: (GalleryAlbum) -> Unit
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ) {
        Text(
            "Choose an album",
            style = MaterialTheme.typography.headlineSmall,
            modifier = Modifier.padding(start = 24.dp, end = 24.dp, bottom = 16.dp)
        )
        AlbumGrid(state, selectedBucketId, onAlbumSelected, Modifier.weight(1f, fill = false))
    }
}
