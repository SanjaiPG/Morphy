package com.example.morphy

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Intent
import android.graphics.Color as AndroidColor
import android.net.Uri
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.Widgets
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import coil.compose.AsyncImage
import com.example.morphy.data.WidgetPreferencesRepository
import com.example.morphy.domain.model.WidgetConfig
import com.example.morphy.ui.WidgetConfigActivity
import com.example.morphy.ui.components.AlbumConfigSection
import com.example.morphy.ui.components.GalleryAlbumBrowserContent
import com.example.morphy.ui.components.ScoreCard
import com.example.morphy.ui.components.ScoreFloatingNavBar
import com.example.morphy.ui.components.ScoreNavTab
import com.example.morphy.ui.components.TransitionPreviewCard
import com.example.morphy.ui.theme.MorphyTheme
import com.example.morphy.ui.theme.ScoreBorder
import com.example.morphy.ui.theme.ScoreInk
import com.example.morphy.ui.theme.ScoreMuted
import com.example.morphy.ui.theme.ScoreSurface
import com.example.morphy.ui.theme.ScoreWhite
import com.example.morphy.widget.MorphyWidgetProvider
import com.example.morphy.widget.WidgetScheduler
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        setTheme(R.style.Theme_Morphy)
        super.onCreate(savedInstanceState)
        if (android.os.Build.VERSION.SDK_INT >= 31) {
            splashScreen.setOnExitAnimationListener { splash ->
                splash.animate().alpha(0f).scaleX(1.04f).scaleY(1.04f).setDuration(180)
                    .withEndAction { splash.remove() }.start()
            }
        }
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.light(AndroidColor.TRANSPARENT, AndroidColor.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.light(AndroidColor.TRANSPARENT, AndroidColor.TRANSPARENT)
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

    var selectedTab by remember { mutableIntStateOf(0) }
    val scrollState = androidx.compose.runtime.key(selectedTab) { rememberScrollState() }
    var replayTrigger by remember { mutableIntStateOf(0) }

    fun updateStudio(transform: (WidgetConfig) -> WidgetConfig) {
        scope.launch {
            repo.updateStudioConfig(transform)
        }
    }

    fun requestPinWidget() {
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
    }

    val navTabs = remember {
        listOf(
            ScoreNavTab("Studio", Icons.Rounded.Home),
            ScoreNavTab("Albums", Icons.Rounded.GridView),
            ScoreNavTab("Widgets", Icons.Rounded.Widgets)
        )
    }

    Scaffold(
        containerColor = ScoreWhite,
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
        bottomBar = {
            ScoreFloatingNavBar(
                tabs = navTabs,
                selectedIndex = selectedTab,
                onSelect = { selectedTab = it }
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(ScoreWhite)
                .statusBarsPadding()
                .padding(bottom = innerPadding.calculateBottomPadding())
                .verticalScroll(scrollState)
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Text(listOf("Photo studio", "Albums", "Widgets")[selectedTab],
                style = MaterialTheme.typography.headlineLarge,
                modifier = Modifier.padding(top = 12.dp), color = ScoreInk)
            when (selectedTab) {
                0 -> {

                    TransitionPreviewCard(
                        config = studioConfig,
                        replayTrigger = replayTrigger,
                        onEffectChange = { effect -> updateStudio { it.copy(effect = effect) } },
                        onFrameStyleChange = { frame -> updateStudio { it.copy(frameStyle = frame) } },
                        onPhotoFilterChange = { filter -> updateStudio { it.copy(photoFilter = filter) } },
                        onIntervalChange = { interval -> updateStudio { it.copy(interval = interval) } },
                        onShuffleChange = { shuffled -> updateStudio { it.copy(shufflePhotos = shuffled, currentIndex = 0) } }
                    )

                    AlbumConfigSection(
                        config = studioConfig,
                        onOpenAlbumPicker = {
                            selectedTab = 1
                            scope.launch { scrollState.animateScrollTo(0) }
                        },
                        onPhotosChanged = { uris, albumName ->
                            updateStudio {
                                it.copy(
                                    bucketId = null, photoUris = uris,
                                    albumName = albumName,
                                    currentIndex = 0
                                )
                            }
                        }
                    )

                    androidx.compose.material3.Button(onClick = ::requestPinWidget, modifier = Modifier.fillMaxWidth()) {
                        Text("Add to home screen")
                    }
                }
                1 -> {
                    GalleryAlbumBrowserContent(
                        selectedBucketId = studioConfig.bucketId,
                        onAlbumSelected = { album ->
                            updateStudio {
                                it.copy(
                                    bucketId = album.bucketId,
                                    photoUris = emptyList(),
                                    albumName = album.name,
                                    currentIndex = 0
                                )
                            }
                            selectedTab = 0
                            scope.launch {
                                snackbarHostState.showSnackbar(
                                    "Loaded \"${album.name}\" (${album.photoCount} photos)"
                                )
                            }
                        }
                    )
                }

                2 -> {
                    if (activeProviderIds.isEmpty()) {
                        ScoreCard {
                            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                Text(
                                    text = "No active widgets yet",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Medium,
                                    color = ScoreInk
                                )
                                Text(
                                    text = "Configure your album and effect in Studio, then pin your first widget to the home screen.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = ScoreMuted
                                )
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(48.dp)
                                        .clip(RoundedCornerShape(14.dp))
                                        .background(ScoreInk)
                                        .clickable { requestPinWidget() },
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = "Pin widget to home screen",
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.Medium,
                                        color = ScoreWhite
                                    )
                                }
                            }
                        }
                    } else {
                        val sortedIds = activeProviderIds.sorted()
                        sortedIds.forEach { widgetId ->
                            val widgetCfg = activeWidgets.find { it.widgetId == widgetId }
                            val previewUri = widgetCfg?.photoUris?.firstOrNull()
                            ScoreCard(backgroundColor = ScoreWhite) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(64.dp)
                                            .clip(RoundedCornerShape(14.dp))
                                            .background(ScoreSurface)
                                            .border(1.dp, ScoreBorder, RoundedCornerShape(14.dp)),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        if (previewUri != null) {
                                            AsyncImage(
                                                model = Uri.parse(previewUri),
                                                contentDescription = null,
                                                contentScale = ContentScale.Crop,
                                                modifier = Modifier.fillMaxSize()
                                            )
                                        } else {
                                            Icon(
                                                imageVector = Icons.Rounded.Widgets,
                                                contentDescription = null,
                                                tint = ScoreInk
                                            )
                                        }
                                    }

                                    Column(
                                        modifier = Modifier.weight(1f),
                                        verticalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            Text(
                                                text = "Widget $widgetId",
                                                style = MaterialTheme.typography.titleMedium,
                                                fontWeight = FontWeight.Medium,
                                                color = ScoreInk
                                            )

                                        }
                                        Text(
                                            text = if (widgetCfg != null) {
                                                val count = widgetCfg.photoUris.ifEmpty { WidgetConfig.SAMPLE_URIS }.size
                                                val album = widgetCfg.albumName.takeIf { it.isNotBlank() }
                                                if (album != null) {
                                                    "$album ($count) • ${widgetCfg.effect.displayName}"
                                                } else {
                                                    "$count photos • ${widgetCfg.effect.displayName}"
                                                }
                                            } else {
                                                "Tap Edit to customize"
                                            },
                                            style = MaterialTheme.typography.bodySmall,
                                            color = ScoreMuted,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }

                                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        Box(
                                            modifier = Modifier
                                                .size(38.dp)
                                                .clip(RoundedCornerShape(10.dp))
                                                .background(ScoreSurface)
                                                .border(1.dp, ScoreBorder, RoundedCornerShape(10.dp))
                                                .clickable {
                                                    WidgetScheduler.triggerTransitionNow(
                                                        context = context,
                                                        widgetId = widgetId,
                                                        direction = WidgetScheduler.DIRECTION_NEXT,
                                                        staticOnly = false
                                                    )
                                                },
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.SkipNext,
                                                contentDescription = "Next photo",
                                                tint = ScoreInk,
                                                modifier = Modifier.size(18.dp)
                                            )
                                        }

                                        Box(
                                            modifier = Modifier
                                                .size(38.dp)
                                                .clip(RoundedCornerShape(10.dp))
                                                .background(ScoreInk)
                                                .clickable {
                                                    val intent = Intent(
                                                        context,
                                                        WidgetConfigActivity::class.java
                                                    ).apply {
                                                        action = AppWidgetManager.ACTION_APPWIDGET_CONFIGURE
                                                        putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, widgetId)
                                                    }
                                                    context.startActivity(intent)
                                                },
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.Tune,
                                                contentDescription = "Edit widget",
                                                tint = ScoreWhite,
                                                modifier = Modifier.size(17.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        androidx.compose.material3.OutlinedButton(onClick = ::requestPinWidget) { Text("Add widget") }
                    }
                }
            }
            Spacer(Modifier.height(18.dp))
        }
    }
}
