package com.satriadinatar.jstmusic.feature.player

import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.collectIsDraggedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.satriadinatar.jstmusic.core.model.Lyrics
import com.satriadinatar.jstmusic.core.model.PlayerController
import com.satriadinatar.jstmusic.core.ui.LoadingIndicator
import com.satriadinatar.jstmusic.core.ui.StatusMessage
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

@Composable
internal fun LyricsPane(viewModel: LyricsViewModel, player: PlayerController, modifier: Modifier = Modifier) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    Box(modifier.fillMaxSize()) {
        when (val current = state) {
            LyricsUiState.Loading -> LoadingIndicator()
            LyricsUiState.NotFound -> Message(stringResource(R.string.lyrics_not_found))
            LyricsUiState.Failed -> Message(stringResource(R.string.lyrics_failed), viewModel::retry)
            is LyricsUiState.Found -> key(current.lyrics) { LyricLines(current.lyrics, player) }
        }
    }
}

@Composable
private fun Message(text: String, onRetry: (() -> Unit)? = null) =
    StatusMessage(text, Modifier.verticalScroll(rememberScrollState()), onRetry)

/** How long the list stays where the user scrolled it before it follows the song again. */
private const val FOLLOW_AGAIN_MS = 4_000L

@Composable
private fun LyricLines(lyrics: Lyrics, player: PlayerController) {
    val active by remember(player) { player.positionMs.map(lyrics::activeLineIndex).distinctUntilChanged() }
        .collectAsStateWithLifecycle(remember { lyrics.activeLineIndex(player.positionMs.value) })
    val list = rememberLazyListState(initialFirstVisibleItemIndex = ((active ?: 0) - 2).coerceAtLeast(0))
    var isFollowing by remember { mutableStateOf(true) }
    val isDragged by list.interactionSource.collectIsDraggedAsState()

    LaunchedEffect(isDragged) {
        if (isDragged) {
            isFollowing = false
        } else if (!isFollowing) {
            delay(FOLLOW_AGAIN_MS)
            isFollowing = true
        }
    }
    LaunchedEffect(active, isFollowing) {
        val line = active
        if (isFollowing && line != null) {
            // A third from the top leaves room to read ahead.
            list.animateScrollToItem(line, scrollOffset = -list.layoutInfo.viewportSize.height / 3)
        }
    }

    LazyColumn(Modifier.fillMaxSize(), list, contentPadding = PaddingValues(vertical = 16.dp)) {
        itemsIndexed(lyrics.lines) { index, line ->
            val isActive = index == active
            Text(
                line.text.ifBlank { "♪" },
                Modifier
                    .fillMaxWidth()
                    .then(
                        if (lyrics.isSynced) {
                            Modifier
                                .clickable(onClickLabel = stringResource(R.string.lyrics_seek)) {
                                    isFollowing = true
                                    player.seekTo(line.startMs)
                                }
                                .semantics { selected = isActive }
                                .heightIn(min = 48.dp)
                                .wrapContentHeight()
                        } else {
                            Modifier
                        },
                    )
                    .padding(horizontal = 24.dp, vertical = 6.dp),
                color = MaterialTheme.colorScheme.run {
                    if (isActive || !lyrics.isSynced) onSurface else onSurfaceVariant
                },
                fontWeight = if (isActive) FontWeight.Bold else FontWeight.Normal,
                style = MaterialTheme.typography.titleLarge,
            )
        }
        if (lyrics.source.isNotBlank()) {
            item {
                Text(
                    stringResource(R.string.lyrics_source, lyrics.source),
                    Modifier.padding(horizontal = 24.dp, vertical = 16.dp),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.labelMedium,
                )
            }
        }
    }
}
