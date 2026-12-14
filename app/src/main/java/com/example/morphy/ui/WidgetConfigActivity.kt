package com.example.morphy.ui

import android.appwidget.AppWidgetManager
import android.content.Intent
import android.graphics.Color as AndroidColor
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.morphy.data.WidgetPreferencesRepository
import com.example.morphy.domain.model.WidgetConfig
import com.example.morphy.ui.components.AlbumConfigSection
import com.example.morphy.ui.components.GalleryAlbumPickerSheet
import com.example.morphy.ui.components.TransitionPreviewCard
import com.example.morphy.ui.theme.MorphyTheme
import com.example.morphy.ui.theme.ScoreBorder
import com.example.morphy.ui.theme.ScoreInk
import com.example.morphy.ui.theme.ScoreMuted
import com.example.morphy.ui.theme.ScoreSurfaceDeep
import com.example.morphy.ui.theme.ScoreWhite
import com.example.morphy.widget.MorphyWidgetProvider
import com.example.morphy.widget.WidgetScheduler
import kotlinx.coroutines.launch

class WidgetConfigActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.light(AndroidColor.TRANSPARENT, AndroidColor.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.light(AndroidColor.TRANSPARENT, AndroidColor.TRANSPARENT)
        )

        setResult(RESULT_CANCELED)

        val appWidgetId = intent?.extras?.getInt(
            AppWidgetManager.EXTRA_APPWIDGET_ID,
            AppWidgetManager.INVALID_APPWIDGET_ID
        ) ?: AppWidgetManager.INVALID_APPWIDGET_ID

        if (appWidgetId == AppWidgetManager.INVALID_APPWIDGET_ID) {
            finish()
            return
        }

        val repo = WidgetPreferencesRepository.getInstance(applicationContext)

        setContent {
            MorphyTheme {
                WidgetConfigScreen(
                    appWidgetId = appWidgetId,
                    repo = repo,
                    onSaveComplete = { savedConfig ->
                        val appWidgetManager = AppWidgetManager.getInstance(applicationContext)
                        appWidgetManager.updateAppWidget(
                            appWidgetId,
                            MorphyWidgetProvider.buildStaticRemoteViews(
                                context = applicationContext,
                                widgetId = appWidgetId,
                                bitmap = null
                            )
                        )

                        val photoCount = savedConfig.photoUris.ifEmpty { WidgetConfig.SAMPLE_URIS }.size
                        WidgetScheduler.triggerTransitionNow(
                            context = applicationContext,
                            widgetId = appWidgetId,
                            direction = WidgetScheduler.DIRECTION_NONE,
                            staticOnly = false
                        )
                        WidgetScheduler.schedulePeriodic(
                            context = applicationContext,
                            widgetId = appWidgetId,
                            interval = savedConfig.interval,
                            photoCount = if (savedConfig.effect == com.example.morphy.domain.model.TransitionEffect.PHOTO) photoCount else 1
                        )
                        val resultValue = Intent().apply {
                            putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, appWidgetId)
                        }
                        setResult(RESULT_OK, resultValue)
                        finish()
                    }
                )
            }
        }
    }
}

@Composable
private fun WidgetConfigScreen(
    appWidgetId: Int,
    repo: WidgetPreferencesRepository,
    onSaveComplete: (WidgetConfig) -> Unit
) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val scope = rememberCoroutineScope()
    var config by remember { mutableStateOf<WidgetConfig?>(null) }
    var isEditingExisting by remember { mutableStateOf(false) }
    var replayTrigger by remember { mutableIntStateOf(0) }
    var isSaving by remember { mutableStateOf(false) }
    var showAlbumSheet by remember { mutableStateOf(false) }

    LaunchedEffect(appWidgetId) {
        val existing = repo.getWidgetConfig(appWidgetId)
        if (existing != null) {
            isEditingExisting = true
            config = existing
        } else {
            isEditingExisting = false
            config = repo.getStudioConfig().copy(widgetId = appWidgetId, currentIndex = 0)
        }
    }

    if (showAlbumSheet && config != null) {
        GalleryAlbumPickerSheet(
            selectedBucketId = config?.bucketId,
            onDismiss = { showAlbumSheet = false },
            onAlbumSelected = { album ->
                config = config?.copy(bucketId = album.bucketId, albumName = album.name,
                    photoUris = emptyList(), currentIndex = 0)
                scope.launch {
                    val photos = com.example.morphy.data.GalleryAlbumRepository.albumPhotos(context, album.bucketId)
                    if (config?.bucketId == album.bucketId) config = config?.copy(photoUris = photos)
                }
            }
        )
    }

    Scaffold(
        containerColor = ScoreWhite,
        bottomBar = {
            val activeConfig = config
            val enabled = activeConfig != null && !isSaving
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(ScoreWhite)
                    .border(1.dp, ScoreBorder)
                    .navigationBarsPadding()
                    .padding(horizontal = 16.dp, vertical = 12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .weight(0.36f)
                            .height(52.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(ScoreWhite)
                            .border(1.dp, ScoreBorder, RoundedCornerShape(14.dp))
                            .clickable(enabled = activeConfig != null) { showAlbumSheet = true },
                        contentAlignment = Alignment.Center
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Rounded.FolderOpen,
                                contentDescription = null,
                                tint = ScoreInk,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = "Albums",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Medium,
                                color = ScoreInk
                            )
                        }
                    }

                    Box(
                        modifier = Modifier
                            .weight(0.64f)
                            .height(52.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(if (enabled) ScoreInk else ScoreSurfaceDeep)
                            .clickable(enabled = enabled) {
                                if (activeConfig != null && !isSaving) {
                                    isSaving = true
                                    scope.launch {
                                        val normalized = activeConfig.copy(
                                            widgetId = appWidgetId,
                                            currentIndex = if (activeConfig.photoUris.isEmpty()) 0
                                            else activeConfig.currentIndex.coerceIn(0, activeConfig.photoUris.lastIndex)
                                        )
                                        repo.saveWidgetConfig(normalized)
                                        onSaveComplete(normalized)
                                    }
                                }
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Rounded.Check,
                                contentDescription = null,
                                tint = ScoreWhite,
                                modifier = Modifier.size(19.dp)
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = if (isEditingExisting) "Save changes" else "Add widget",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Medium,
                                color = ScoreWhite
                            )
                        }
                    }
                }
            }
        }
    ) { innerPadding ->
        val current = config ?: return@Scaffold
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(ScoreWhite)
                .statusBarsPadding()
                .padding(bottom = innerPadding.calculateBottomPadding())
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = if (isEditingExisting) "Edit widget" else "Customize widget",
                    style = MaterialTheme.typography.headlineMedium,
                    color = ScoreInk
                )
                Text(
                    text = "Choose the photos and appearance for your home screen.",
                    style = MaterialTheme.typography.bodySmall,
                    color = ScoreMuted
                )
            }

            TransitionPreviewCard(
                config = current,
                replayTrigger = replayTrigger,
                onEffectChange = { effect -> config = current.copy(effect = effect) },
                onFrameStyleChange = { frame -> config = current.copy(frameStyle = frame) },
                onPhotoFilterChange = { filter -> config = current.copy(photoFilter = filter) },
                onIntervalChange = { interval -> config = current.copy(interval = interval) },
                onShuffleChange = { shuffled -> config = current.copy(shufflePhotos = shuffled, currentIndex = 0) }
            )

            AlbumConfigSection(
                config = current,
                onOpenAlbumPicker = { showAlbumSheet = true },
                onPhotosChanged = { uris, albumName ->
                    config = current.copy(bucketId = null, photoUris = uris, albumName = albumName, currentIndex = 0)
                }
            )

            Spacer(Modifier.height(12.dp))
        }
    }
}
