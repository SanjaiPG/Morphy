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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.AddToHomeScreen
import androidx.compose.material.icons.rounded.AutoAwesomeMotion
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.Home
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
import com.example.morphy.ui.components.ScoreLimeBadge
import com.example.morphy.ui.components.ScoreNavTab
import com.example.morphy.ui.components.TransitionPreviewCard
import com.example.morphy.ui.theme.MorphyTheme
import com.example.morphy.ui.theme.ScoreBorder
import com.example.morphy.ui.theme.ScoreCrimson
import com.example.morphy.ui.theme.ScoreInk
import com.example.morphy.ui.theme.ScoreMuted
import com.example.morphy.ui.theme.ScoreSurface
import com.example.morphy.ui.theme.ScoreWhite
import com.example.morphy.widget.MorphyWidgetProvider
import com.example.morphy.widget.WidgetScheduler
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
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

    var selectedTab by remember { mutableIntStateOf(0) }
    var replayTrigger by remember { mutableIntStateOf(0) }

    fun updateStudio(transform: (WidgetConfig) -> WidgetConfig) {
        val updated = transform(studioConfig)
        scope.launch {
            repo.saveStudioConfig(updated)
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
            // Score Screen 1-inspired Top Bar: Search/Status pill + Widget Basket badge button
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .clip(CircleShape)
                        .background(ScoreSurface)
                        .border(1.dp, ScoreBorder, CircleShape)
                        .clickable {
                            selectedTab = if (selectedTab == 1) 0 else 1
                        }
                        .padding(horizontal = 16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.AutoAwesomeMotion,
                            contentDescription = null,
                            tint = ScoreInk,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = when {
                                studioConfig.albumName.isNotBlank() ->
                                    "MORPHY • ${studioConfig.albumName}"
                                studioConfig.photoUris.isNotEmpty() ->
                                    "MORPHY • ${studioConfig.photoUris.size} Photos"
                                else ->
                                    "MORPHY STUDIO"
                            },
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Black,
                            color = ScoreInk,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Text(
                        text = if (selectedTab == 1) "STUDIO" else "ALBUMS",
                        style = MaterialTheme.typography.labelMedium,
                        color = ScoreMuted
                    )
                }

                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(ScoreSurface)
                        .border(1.dp, ScoreBorder, RoundedCornerShape(14.dp))
                        .clickable { selectedTab = 2 },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Widgets,
                        contentDescription = "Placed widgets",
                        tint = ScoreInk,
                        modifier = Modifier.size(21.dp)
                    )
                    if (activeProviderIds.isNotEmpty()) {
                        Box(
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .padding(6.dp)
                                .size(16.dp)
                                .clip(CircleShape)
                                .background(ScoreCrimson),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "${activeProviderIds.size}",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Black,
                                color = ScoreWhite
                            )
                        }
                    }
                }
            }

            when (selectedTab) {
                0 -> {
                    // STUDIO TAB (Screen 3 Hero + Queue + Pin Split Bar)
                    TransitionPreviewCard(
                        config = studioConfig,
                        replayTrigger = replayTrigger,
                        onEffectChange = { effect -> updateStudio { it.copy(effect = effect) } },
                        onFrameStyleChange = { frame -> updateStudio { it.copy(frameStyle = frame) } },
                        onPhotoFilterChange = { filter -> updateStudio { it.copy(photoFilter = filter) } },
                        onIntervalChange = { interval -> updateStudio { it.copy(interval = interval) } }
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
                                    photoUris = uris,
                                    albumName = albumName,
                                    currentIndex = 0
                                )
                            }
                        },
                        onCaptionChanged = { caption -> updateStudio { it.copy(captionText = caption) } },
                        onShowExifDateChanged = { showDate -> updateStudio { it.copy(showExifDate = showDate) } }
                    )

                    // Screen 3 Split Bottom Action Row (REPLAY + PIN TO HOME)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .weight(0.38f)
                                .height(52.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .background(ScoreWhite)
                                .border(1.dp, ScoreBorder, RoundedCornerShape(14.dp))
                                .clickable {
                                    replayTrigger++
                                    scope.launch { scrollState.animateScrollTo(0) }
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    imageVector = Icons.Rounded.PlayCircle,
                                    contentDescription = null,
                                    tint = ScoreInk,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    text = "REPLAY",
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.Black,
                                    color = ScoreInk
                                )
                            }
                        }

                        Box(
                            modifier = Modifier
                                .weight(0.62f)
                                .height(52.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .background(ScoreInk)
                                .clickable { requestPinWidget() },
                            contentAlignment = Alignment.Center
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.AddToHomeScreen,
                                    contentDescription = null,
                                    tint = ScoreWhite,
                                    modifier = Modifier.size(19.dp)
                                )
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    text = "PIN WIDGET",
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.Black,
                                    color = ScoreWhite
                                )
                            }
                        }
                    }
                }

                1 -> {
                    // ALBUMS TAB (Screen 2 "CATEGORY" style whole-album picker)
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            text = "GALLERY ALBUMS",
                            style = MaterialTheme.typography.headlineMedium,
                            color = ScoreInk
                        )
                        Text(
                            text = "Tap any album to load every photo from that folder into your widget.",
                            style = MaterialTheme.typography.bodySmall,
                            color = ScoreMuted
                        )
                    }

                    GalleryAlbumBrowserContent(
                        selectedAlbumName = studioConfig.albumName,
                        onAlbumSelected = { album ->
                            updateStudio {
                                it.copy(
                                    photoUris = album.photoUris,
                                    albumName = album.name,
                                    currentIndex = 0
                                )
                            }
                            selectedTab = 0
                            scope.launch {
                                scrollState.animateScrollTo(0)
                                snackbarHostState.showSnackbar(
                                    "Loaded \"${album.name}\" (${album.photoUris.size} photos)"
                                )
                            }
                        }
                    )
                }

                2 -> {
                    // WIDGETS TAB (Screen 4 "BASKET" style placed widgets + summary)
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            text = "HOME WIDGETS",
                            style = MaterialTheme.typography.headlineMedium,
                            color = ScoreInk
                        )
                        Text(
                            text = "Manage active widgets cycling continuously on your home screen.",
                            style = MaterialTheme.typography.bodySmall,
                            color = ScoreMuted
                        )
                    }

                    if (activeProviderIds.isEmpty()) {
                        ScoreCard {
                            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                Text(
                                    text = "NO ACTIVE WIDGETS YET",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Black,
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
                                        text = "PIN WIDGET TO HOME SCREEN",
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.Black,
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
                                                text = "WIDGET #$widgetId",
                                                style = MaterialTheme.typography.titleMedium,
                                                fontWeight = FontWeight.Black,
                                                color = ScoreInk
                                            )
                                            ScoreLimeBadge(text = widgetCfg?.interval?.shortLabel ?: "3S")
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

                        // Screen 4 Summary Breakdown + CTA
                        ScoreCard(backgroundColor = ScoreSurface) {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text("Active Widgets", style = MaterialTheme.typography.bodySmall, color = ScoreMuted)
                                    Text("${activeProviderIds.size}", style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Bold, color = ScoreInk)
                                }
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text("Default Studio Effect", style = MaterialTheme.typography.bodySmall, color = ScoreMuted)
                                    Text(studioConfig.effect.displayName, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Bold, color = ScoreInk)
                                }
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text("Continuous Mode", style = MaterialTheme.typography.bodySmall, color = ScoreMuted)
                                    Text("ENABLED", style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Black, color = com.example.morphy.ui.theme.ScoreLimeDark)
                                }
                                HorizontalDivider(thickness = 1.dp, color = ScoreBorder)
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
                                        text = "ADD ANOTHER WIDGET",
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.Black,
                                        color = ScoreWhite
                                    )
                                }
                            }
                        }
                    }
                }
            }

            Spacer(Modifier.height(18.dp))
        }
    }
}
