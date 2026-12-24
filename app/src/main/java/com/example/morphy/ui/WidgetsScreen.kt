package com.example.morphy.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import com.example.morphy.R
import com.example.morphy.domain.model.FrameStyle
import com.example.morphy.domain.model.PhotoFilter
import com.example.morphy.domain.model.WidgetConfig
import com.example.morphy.ui.components.Notice
import com.example.morphy.ui.components.PhotoThumb
import com.example.morphy.ui.components.photoCount
import com.example.morphy.ui.components.sourceName

@Composable
fun WidgetsScreen(
    widgetIds: List<Int>,
    configs: Map<Int, WidgetConfig>,
    onEdit: (Int) -> Unit,
    onStep: (widgetId: Int, forward: Boolean) -> Unit,
    onAddWidget: () -> Unit,
    modifier: Modifier = Modifier
) {
    if (widgetIds.isEmpty()) {
        Notice(
            title = "No widgets yet",
            body = "Set up a look in Studio, then add it to your home screen.",
            action = "Add to home screen",
            onAction = onAddWidget,
            modifier = modifier
        )
        return
    }
    LazyColumn(
        modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        items(widgetIds, key = { it }) { id ->
            WidgetRow(configs[id], onClick = { onEdit(id) }, onStep = { onStep(id, it) })
        }
        item(key = "footer") {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.padding(top = 4.dp)) {
                Text(
                    "On your home screen, tap a widget's left or right edge to change the photo, or its middle to edit it.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedButton(onClick = onAddWidget) { Text("Add another widget") }
            }
        }
    }
}

@Composable
private fun WidgetRow(config: WidgetConfig?, onClick: () -> Unit, onStep: (Boolean) -> Unit) {
    val photos = config?.displayPhotos().orEmpty()
    Surface(
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surfaceContainer,
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            Modifier
                .clickable(onClickLabel = "Edit widget", onClick = onClick)
                .padding(start = 12.dp, top = 12.dp, bottom = 12.dp, end = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            val shown = if (photos.isEmpty()) {
                WidgetConfig.SAMPLE_URIS.first()
            } else {
                photos[Math.floorMod(config?.currentIndex ?: 0, photos.size)]
            }
            PhotoThumb(
                shown,
                contentDescription = null,
                modifier = Modifier.size(76.dp).clip(
                    when (config?.frameStyle) {
                        FrameStyle.CIRCLE -> CircleShape
                        FrameStyle.PRINT -> RoundedCornerShape(3.dp)
                        else -> RoundedCornerShape(12.dp)
                    }
                ),
                filter = config?.photoFilter ?: PhotoFilter.ORIGINAL
            )
            Column(Modifier.weight(1f).padding(horizontal = 14.dp)) {
                Text(
                    config?.let(::sourceName) ?: "New widget",
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    when {
                        config == null -> "Tap to set it up"
                        config.isAlbumUnreadable -> "Can't read this album"
                        else -> "${config.effect.displayName}, ${photoCount(photos.size)}"
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            if (photos.size > 1) {
                IconButton(onClick = { onStep(false) }) { Icon(painterResource(R.drawable.ic_skip_previous), "Previous photo") }
                IconButton(onClick = { onStep(true) }) { Icon(painterResource(R.drawable.ic_skip_next), "Next photo") }
            }
        }
    }
}
