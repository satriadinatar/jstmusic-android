package com.satriadinatar.jstmusic.feature.player

import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.satriadinatar.jstmusic.core.model.PlayerController
import com.satriadinatar.jstmusic.core.model.PlayerState
import com.satriadinatar.jstmusic.core.model.QueueItem
import com.satriadinatar.jstmusic.core.ui.TrackRow
import kotlinx.coroutines.delay
import com.satriadinatar.jstmusic.core.ui.R as UiR

/** Longer than the player needs to answer; only matters when it refuses a move. */
private const val MOVE_TIMEOUT_MS = 1_500L

@Composable
internal fun QueuePane(state: PlayerState, player: PlayerController, modifier: Modifier = Modifier) {
    val queue by rememberUpdatedState(state.queue)
    val list = rememberLazyListState(initialFirstVisibleItemIndex = ((state.currentIndex ?: 0) - 1).coerceAtLeast(0))
    val reorder = remember(list) { QueueReorder(list) }

    // A changed queue wins over a drag in progress: the indices it was based on are gone.
    LaunchedEffect(state.queue) { reorder.reset() }
    LaunchedEffect(reorder.draggedId) {
        if (reorder.draggedId != null) {
            reorder.scrollAtEdges()
        } else if (reorder.order != null) {
            delay(MOVE_TIMEOUT_MS)
            reorder.reset()
        }
    }

    Column(modifier.fillMaxSize()) {
        QueueHeader(state, player::reshuffleUpcoming)
        LazyColumn(Modifier.fillMaxSize(), list) {
            items(reorder.order ?: state.queue, key = QueueItem::id) { item ->
                val isDragged = item.id == reorder.draggedId
                // Rows outlive the queue they were drawn for, so indices are looked up when needed.
                fun withIndex(action: (Int) -> Unit) {
                    val index = queue.indexOfFirst { it.id == item.id }
                    if (index >= 0) action(index)
                }

                fun moveBy(step: Int): Boolean {
                    withIndex { if (it + step in queue.indices) player.move(it, it + step) }
                    return true
                }

                Surface(
                    Modifier
                        .then(if (isDragged) Modifier.zIndex(1f) else Modifier.animateItem())
                        .graphicsLayer { translationY = reorder.translation(item.id) },
                    color = if (isDragged) MaterialTheme.colorScheme.surfaceContainerHighest else Color.Transparent,
                    contentColor = MaterialTheme.colorScheme.onSurface,
                ) {
                    TrackRow(
                        item.track.title,
                        item.track.artist,
                        item.track.artworkUrl,
                        onClick = { withIndex(player::skipTo) },
                        isExplicit = item.track.isExplicit,
                        isCurrent = item.id == state.currentItem?.id,
                        trailing = {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                if (item.isMarked) RecommendedIcon(stringResource(R.string.queue_recommended))
                                IconButton(onClick = { withIndex(player::removeAt) }) {
                                    Icon(
                                        painterResource(UiR.drawable.ic_close),
                                        stringResource(R.string.queue_remove, item.track.title),
                                    )
                                }
                                DragHandle(
                                    item.track.title,
                                    ::moveBy,
                                    Modifier.pointerInput(reorder, item.id) {
                                        detectVerticalDragGestures(
                                            onDragStart = { reorder.start(queue, item.id) },
                                            onDragEnd = {
                                                reorder.drop(queue)?.let { (from, to) -> player.move(from, to) }
                                            },
                                            onDragCancel = reorder::reset,
                                        ) { change, pixels ->
                                            change.consume()
                                            reorder.dragBy(pixels)
                                        }
                                    },
                                )
                            }
                        },
                    )
                }
            }
        }
    }
}

/** Screen readers cannot drag, so they get [moveBy] as actions. */
@Composable
private fun DragHandle(title: String, moveBy: (Int) -> Boolean, modifier: Modifier = Modifier) {
    val label = stringResource(R.string.queue_move, title)
    val up = stringResource(R.string.queue_move_up)
    val down = stringResource(R.string.queue_move_down)
    Box(
        modifier.size(48.dp).semantics(mergeDescendants = true) {
            contentDescription = label
            customActions = listOf(
                CustomAccessibilityAction(up) { moveBy(-1) },
                CustomAccessibilityAction(down) { moveBy(1) },
            )
        },
        contentAlignment = Alignment.Center,
    ) {
        Icon(painterResource(R.drawable.ic_drag_handle), null)
    }
}

private val QueueItem.isMarked get() = isRecommended || isSmart

@Composable
private fun RecommendedIcon(description: String?) = Icon(
    painterResource(R.drawable.ic_sparkles),
    description,
    Modifier.size(16.dp),
    tint = MaterialTheme.colorScheme.primary,
)

@Composable
private fun QueueHeader(state: PlayerState, onReshuffle: () -> Unit) {
    val size = state.queue.size
    Row(
        Modifier.fillMaxWidth().heightIn(min = 48.dp).padding(start = 16.dp, end = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(pluralStringResource(R.plurals.queue_songs, size, size), style = MaterialTheme.typography.labelLarge)
            if (state.queue.any { it.isMarked }) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    RecommendedIcon(null)
                    Text(
                        stringResource(R.string.queue_recommended),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        style = MaterialTheme.typography.labelMedium,
                    )
                }
            }
        }
        // With fewer than two songs to come there is nothing to shuffle.
        if (size - (state.currentIndex ?: -1) > 2) {
            TextButton(onReshuffle) {
                Icon(painterResource(UiR.drawable.ic_shuffle), null, Modifier.padding(end = 8.dp).size(18.dp))
                Text(stringResource(R.string.queue_reshuffle))
            }
        }
    }
}
