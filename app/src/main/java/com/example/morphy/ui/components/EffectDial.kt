package com.example.morphy.ui.components

import androidx.compose.foundation.gestures.snapping.rememberSnapFlingBehavior
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.morphy.domain.model.TransitionEffect
import kotlinx.coroutines.launch
import kotlin.math.abs

private val ItemWidth = 104.dp

/** Picks an effect the way a camera picks a mode: whichever name rests in the middle is active. */
@Composable
fun EffectDial(selected: TransitionEffect, onSelect: (TransitionEffect) -> Unit, modifier: Modifier = Modifier) {
    val effects = TransitionEffect.entries
    val state = rememberLazyListState(selected.ordinal)
    val scope = rememberCoroutineScope()
    val choose by rememberUpdatedState(onSelect)
    val current by rememberUpdatedState(selected)
    val centred by remember {
        derivedStateOf {
            val layout = state.layoutInfo
            val middle = (layout.viewportStartOffset + layout.viewportEndOffset) / 2
            layout.visibleItemsInfo.minByOrNull { abs(it.offset + it.size / 2 - middle) }?.index
        }
    }

    // Follows choices made elsewhere, such as the dice.
    LaunchedEffect(selected) {
        if (centred != selected.ordinal) state.animateScrollToItem(selected.ordinal)
    }
    LaunchedEffect(state) {
        var wasScrolling = false
        snapshotFlow { state.isScrollInProgress }.collect { scrolling ->
            val settled = centred
            if (wasScrolling && !scrolling && settled != null && effects[settled] != current) choose(effects[settled])
            wasScrolling = scrolling
        }
    }

    BoxWithConstraints(modifier.fillMaxWidth()) {
        LazyRow(
            state = state,
            flingBehavior = rememberSnapFlingBehavior(state),
            contentPadding = PaddingValues(horizontal = ((maxWidth - ItemWidth) / 2).coerceAtLeast(0.dp))
        ) {
            itemsIndexed(effects, key = { _, effect -> effect.name }) { i, effect ->
                val active = i == (centred ?: selected.ordinal)
                Box(
                    Modifier
                        .width(ItemWidth)
                        .height(48.dp)
                        .clip(CircleShape)
                        .selectable(effect == selected, role = Role.RadioButton) {
                            choose(effect)
                            scope.launch { state.animateScrollToItem(i) }
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        effect.displayName,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = if (active) FontWeight.Bold else FontWeight.Normal,
                        color = MaterialTheme.colorScheme.onBackground.copy(alpha = if (active) 1f else 0.6f),
                        maxLines = 1
                    )
                }
            }
        }
    }
}
