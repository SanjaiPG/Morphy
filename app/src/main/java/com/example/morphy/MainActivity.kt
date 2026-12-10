package com.example.morphy

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.content.ComponentName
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.AddToHomeScreen
import androidx.compose.material.icons.rounded.PlayCircle
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.Widgets
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.morphy.data.WidgetPreferencesRepository
import com.example.morphy.domain.model.WidgetConfig
import com.example.morphy.ui.WidgetConfigActivity
import com.example.morphy.ui.components.AlbumConfigSection
import com.example.morphy.ui.components.AppleMusicCard
import com.example.morphy.ui.components.TransitionPreviewCard
import com.example.morphy.ui.theme.AppleMusicPink
import com.example.morphy.ui.theme.AppleMusicRed
import com.example.morphy.ui.theme.ElevatedCardBgHigh
import com.example.morphy.ui.theme.HairlineBorder
import com.example.morphy.ui.theme.HairlineDivider
import com.example.morphy.ui.theme.LabelSecondary
import com.example.morphy.ui.theme.MorphyTheme
import com.example.morphy.ui.theme.ObsidianBg
import com.example.morphy.widget.MorphyWidgetProvider
import com.example.morphy.widget.WidgetScheduler
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(AndroidColor.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(AndroidColor.TRANSPARENT)
        )
        val repo = WidgetPreferencesRepository.getInstance(applicationContext)

        setContent {
            MorphyTheme {
                MorphyStudioScreen(repo = repo)
            }
        }
    }
}

@Composable
private fun MorphyStudioScreen(repo: WidgetPreferencesRepository) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val scrollState = rememberScrollState()
    val snackbarHostState = remember { SnackbarHostState() }

    val studioConfig by repo.observeStudioConfig().collectAsState(
        initial = WidgetConfig(widgetId = WidgetConfig.STUDIO_DEFAULT_WIDGET_ID)
    )
    val savedWidgets by repo.observeAllWidgetConfigs().collectAsState(initial = emptyList())

    val appWidgetManager = remember(context) { AppWidgetManager.getInstance(context) }
    var activeProviderIds by remember {
        mutableStateOf(
            appWidgetManager.getAppWidgetIds(
                ComponentName(context, MorphyWidgetProvider::class.java)
            ).toSet()
        )
    }
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner, savedWidgets) {
        activeProviderIds = appWidgetManager.getAppWidgetIds(
            ComponentName(context, MorphyWidgetProvider::class.java)
        ).toSet()
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                activeProviderIds = appWidgetManager.getAppWidgetIds(
                    ComponentName(context, MorphyWidgetProvider::class.java)
                ).toSet()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
    val activeWidgets = remember(savedWidgets, activeProviderIds) {
        savedWidgets.filter { it.widgetId in activeProviderIds }
    }

    var replayTrigger by remember { mutableIntStateOf(0) }

    fun updateStudio(transform: (WidgetConfig) -> WidgetConfig) {
        val updated = transform(studioConfig)
        scope.launch {
            repo.saveStudioConfig(updated)
        }
    }

    Scaffold(
        containerColor = ObsidianBg,
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(ObsidianBg)
                .statusBarsPadding()
                .padding(bottom = innerPadding.calculateBottomPadding())
                .verticalScroll(scrollState)
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Apple Music-style bold studio header
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 4.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = "Morphy",
                        style = MaterialTheme.typography.headlineMedium,
                        color = Color.White
                    )
                    Text(
                        text = "Live Photo Widgets",
                        style = MaterialTheme.typography.bodySmall,
                        color = LabelSecondary
                    )
                }

                Box(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(ElevatedCardBgHigh)
                        .border(0.8.dp, HairlineBorder, CircleShape)
                        .clickable {
                            replayTrigger++
                            scope.launch { scrollState.animateScrollTo(0) }
                        }
                        .padding(horizontal = 13.dp, vertical = 8.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Rounded.PlayCircle,
                            contentDescription = null,
                            tint = AppleMusicRed,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = "Preview",
                            style = MaterialTheme.typography.labelLarge,
                            color = Color.White
                        )
                    }
                }
            }

            TransitionPreviewCard(
                config = studioConfig,
                replayTrigger = replayTrigger,
                onEffectChange = { effect -> updateStudio { it.copy(effect = effect) } },
                onFrameStyleChange = { frame -> updateStudio { it.copy(frameStyle = frame) } },
                onPhotoFilterChange = { filter -> updateStudio { it.copy(photoFilter = filter) } }
            )

            AlbumConfigSection(
                config = studioConfig,
                onPhotosChanged = { uris -> updateStudio { it.copy(photoUris = uris, currentIndex = 0) } },
                onCaptionChanged = { caption -> updateStudio { it.copy(captionText = caption) } },
                onShowExifDateChanged = { showDate -> updateStudio { it.copy(showExifDate = showDate) } },
                onIntervalChanged = { interval -> updateStudio { it.copy(interval = interval) } }
            )

            // Home Screen Pin CTA Card
            AppleMusicCard {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Column {
                        Text(
                            text = "Add to Home Screen",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = Color.White
                        )
                        Text(
                            text = "Places a continuously morphing widget with your current style",
                            style = MaterialTheme.typography.bodySmall,
                            color = LabelSecondary
                        )
                    }

                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(52.dp)
                            .clip(RoundedCornerShape(16.dp))
                            .background(
                                Brush.horizontalGradient(listOf(AppleMusicRed, AppleMusicPink))
                            )
                            .clickable {
                                if (appWidgetManager.isRequestPinAppWidgetSupported) {
                                    val provider = ComponentName(context, MorphyWidgetProvider::class.java)
                                    val pinnedCallbackIntent = Intent(
                                        context,
                                        MorphyWidgetProvider::class.java
                                    ).apply {
                                        action = MorphyWidgetProvider.ACTION_WIDGET_PINNED
                                    }
                                    val successCallback = PendingIntent.getBroadcast(
                                        context,
                                        9001,
                                        pinnedCallbackIntent,
                                        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE
                                    )
                                    val requested = runCatching {
                                        appWidgetManager.requestPinAppWidget(provider, null, successCallback)
                                    }.getOrDefault(false)
                                    if (!requested) {
                                        scope.launch {
                                            snackbarHostState.showSnackbar(
                                                "Launcher declined pinning; add Morphy from your home screen widget picker."
                                            )
                                        }
                                    }
                                } else {
                                    scope.launch {
                                        snackbarHostState.showSnackbar(
                                            "Add Morphy from your home screen widget picker."
                                        )
                                    }
                                }
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.AddToHomeScreen,
                                contentDescription = null,
                                tint = Color.White,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = "Pin Widget to Home Screen",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = Color.White
                            )
                        }
                    }
                }
            }

            // Active home screen widgets dashboard
            if (activeProviderIds.isNotEmpty()) {
                AppleMusicCard {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Widgets,
                                contentDescription = null,
                                tint = AppleMusicRed,
                                modifier = Modifier.size(20.dp)
                            )
                            Text(
                                text = "Active Widgets (${activeProviderIds.size})",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = Color.White
                            )
                        }

                        val sortedIds = activeProviderIds.sorted()
                        sortedIds.forEachIndexed { idx, widgetId ->
                            val widgetCfg = activeWidgets.find { it.widgetId == widgetId }
                            if (idx > 0) {
                                HorizontalDivider(thickness = 0.6.dp, color = HairlineDivider)
                            }
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 4.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "Widget #$widgetId",
                                        style = MaterialTheme.typography.bodyLarge,
                                        fontWeight = FontWeight.SemiBold,
                                        color = Color.White
                                    )
                                    Text(
                                        text = if (widgetCfg != null) {
                                            val count = widgetCfg.photoUris.ifEmpty { WidgetConfig.SAMPLE_URIS }.size
                                            "$count photos • ${widgetCfg.effect.displayName} • ${widgetCfg.interval.shortLabel}"
                                        } else {
                                            "Tap Edit to customize"
                                        },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = LabelSecondary
                                    )
                                }

                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Box(
                                        modifier = Modifier
                                            .clip(CircleShape)
                                            .background(ElevatedCardBgHigh)
                                            .border(0.8.dp, HairlineBorder, CircleShape)
                                            .clickable {
                                                WidgetScheduler.triggerTransitionNow(
                                                    context = context,
                                                    widgetId = widgetId,
                                                    direction = WidgetScheduler.DIRECTION_NEXT,
                                                    staticOnly = false
                                                )
                                            }
                                            .padding(horizontal = 11.dp, vertical = 7.dp)
                                    ) {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Icon(
                                                imageVector = Icons.Rounded.SkipNext,
                                                contentDescription = "Next photo",
                                                tint = Color.White,
                                                modifier = Modifier.size(16.dp)
                                            )
                                            Spacer(Modifier.width(3.dp))
                                            Text(
                                                text = "Next",
                                                style = MaterialTheme.typography.labelLarge,
                                                color = Color.White
                                            )
                                        }
                                    }

                                    Box(
                                        modifier = Modifier
                                            .clip(CircleShape)
                                            .background(AppleMusicRed.copy(alpha = 0.18f))
                                            .border(
                                                0.8.dp,
                                                AppleMusicRed.copy(alpha = 0.5f),
                                                CircleShape
                                            )
                                            .clickable {
                                                val intent = Intent(
                                                    context,
                                                    WidgetConfigActivity::class.java
                                                ).apply {
                                                    action = AppWidgetManager.ACTION_APPWIDGET_CONFIGURE
                                                    putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, widgetId)
                                                }
                                                context.startActivity(intent)
                                            }
                                            .padding(horizontal = 12.dp, vertical = 7.dp)
                                    ) {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Icon(
                                                imageVector = Icons.Rounded.Tune,
                                                contentDescription = null,
                                                tint = AppleMusicPink,
                                                modifier = Modifier.size(15.dp)
                                            )
                                            Spacer(Modifier.width(4.dp))
                                            Text(
                                                text = "Edit",
                                                style = MaterialTheme.typography.labelLarge,
                                                color = AppleMusicPink
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            Spacer(Modifier.height(16.dp))
        }
    }
}
