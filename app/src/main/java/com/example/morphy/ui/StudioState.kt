package com.example.morphy.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import com.example.morphy.data.WidgetPreferencesRepository
import com.example.morphy.domain.model.WidgetConfig
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/** The studio's settings. Edits show at once and are saved behind the scenes. */
@Stable
class StudioState(
    private val repo: WidgetPreferencesRepository,
    private val scope: CoroutineScope
) {
    /** Null until the saved settings have been read. */
    var config by mutableStateOf<WidgetConfig?>(null)
        private set

    private var pendingWrites = 0

    /** [transform] runs on the shown and on the saved settings, so it must give the same result each time. */
    fun edit(transform: (WidgetConfig) -> WidgetConfig) {
        config = config?.let(transform)
        pendingWrites++
        scope.launch {
            try {
                repo.updateStudioConfig(transform)
            } finally {
                pendingWrites--
            }
            // Picks up what only the repository knows, such as the photos inside a new album.
            if (pendingWrites == 0) {
                val saved = repo.getStudioConfig()
                if (pendingWrites == 0) config = saved
            }
        }
    }

    internal suspend fun follow() {
        repo.observeStudioConfig().collect { saved ->
            // While writes are queued this would be an older state than the one on screen.
            if (pendingWrites == 0) config = saved
        }
    }
}

@Composable
fun rememberStudioState(repo: WidgetPreferencesRepository): StudioState {
    val scope = rememberCoroutineScope()
    val state = remember(repo) { StudioState(repo, scope) }
    LaunchedEffect(state) { state.follow() }
    return state
}
