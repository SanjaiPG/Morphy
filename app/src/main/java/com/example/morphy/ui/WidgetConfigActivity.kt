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
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.morphy.data.WidgetPreferencesRepository
import com.example.morphy.domain.model.WidgetConfig
import com.example.morphy.ui.components.AlbumConfigSection
import com.example.morphy.ui.components.TransitionPreviewCard
import com.example.morphy.ui.theme.AppleMusicPink
import com.example.morphy.ui.theme.AppleMusicRed
import com.example.morphy.ui.theme.ElevatedCardBg
import com.example.morphy.ui.theme.HairlineBorder
import com.example.morphy.ui.theme.LabelSecondary
import com.example.morphy.ui.theme.MorphyTheme
import com.example.morphy.ui.theme.ObsidianBg
import com.example.morphy.widget.MorphyWidgetProvider
import com.example.morphy.widget.WidgetScheduler
import kotlinx.coroutines.launch

class WidgetConfigActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(AndroidColor.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(AndroidColor.TRANSPARENT)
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
                        // Register valid RemoteViews synchronously before returning RESULT_OK
                        val appWidgetManager = AppWidgetManager.getInstance(applicationContext)
                        appWidgetManager.updateAppWidget(
                            appWidgetId,
                            MorphyWidgetProvider.buildStaticRemoteViews(
                                context = applicationContext,
                                widgetId = appWidgetId,
                                imageUri = null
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
                            photoCount = photoCount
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
    val scope = rememberCoroutineScope()
    var config by remember { mutableStateOf<WidgetConfig?>(null) }
    var isEditingExisting by remember { mutableStateOf(false) }
    var replayTrigger by remember { mutableIntStateOf(0) }
    var isSaving by remember { mutableStateOf(false) }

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

    Scaffold(
        containerColor = ObsidianBg,
        bottomBar = {
            val activeConfig = config
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(ElevatedCardBg.copy(alpha = 0.96f))
                    .border(0.6.dp, HairlineBorder)
                    .navigationBarsPadding()
                    .padding(horizontal = 16.dp, vertical = 12.dp)
            ) {
                val enabled = activeConfig != null && !isSaving
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .background(
                            if (enabled) {
                                Brush.horizontalGradient(listOf(AppleMusicRed, AppleMusicPink))
                            } else {
                                Brush.horizontalGradient(listOf(Color(0xFF3A3A3C), Color(0xFF3A3A3C)))
                            }
                        )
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
                            tint = Color.White
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = if (isEditingExisting) "Save Changes" else "Save & Add Widget",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = Color.White
                        )
                    }
                }
            }
        }
    ) { innerPadding ->
        val current = config ?: return@Scaffold
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(ObsidianBg)
                .statusBarsPadding()
                .padding(bottom = innerPadding.calculateBottomPadding())
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Column(modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp)) {
                Text(
                    text = if (isEditingExisting) "Edit Widget #$appWidgetId" else "Customize Widget",
                    style = MaterialTheme.typography.headlineMedium,
                    color = Color.White
                )
                Text(
                    text = "Style, photo queue, and continuous transition pace",
                    style = MaterialTheme.typography.bodySmall,
                    color = LabelSecondary
                )
            }

            TransitionPreviewCard(
                config = current,
                replayTrigger = replayTrigger,
                onEffectChange = { effect -> config = current.copy(effect = effect) },
                onFrameStyleChange = { frame -> config = current.copy(frameStyle = frame) },
                onPhotoFilterChange = { filter -> config = current.copy(photoFilter = filter) }
            )

            AlbumConfigSection(
                config = current,
                onPhotosChanged = { uris ->
                    config = current.copy(photoUris = uris, currentIndex = 0)
                },
                onCaptionChanged = { caption ->
                    config = current.copy(captionText = caption)
                },
                onShowExifDateChanged = { showDate ->
                    config = current.copy(showExifDate = showDate)
                },
                onIntervalChanged = { interval ->
                    config = current.copy(interval = interval)
                }
            )

            Spacer(Modifier.height(12.dp))
        }
    }
}
