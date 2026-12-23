package com.satriadinatar.jstmusic.feature.collection

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.satriadinatar.jstmusic.core.model.PlayerController
import com.satriadinatar.jstmusic.core.model.SearchHit
import com.satriadinatar.jstmusic.core.model.Track
import com.satriadinatar.jstmusic.core.ui.Artwork
import com.satriadinatar.jstmusic.core.ui.LoadingIndicator
import com.satriadinatar.jstmusic.core.ui.SongActions
import com.satriadinatar.jstmusic.core.ui.StatusMessage
import com.satriadinatar.jstmusic.core.ui.TrackRow
import com.satriadinatar.jstmusic.core.ui.screenPadding
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import com.satriadinatar.jstmusic.core.ui.R as UiR

/** The songs of a playlist, album or artist. */
@Composable
fun CollectionScreen(
    viewModel: CollectionViewModel,
    player: PlayerController,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    contentPadding: PaddingValues = PaddingValues(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val currentId by remember(player) { player.state.map { it.currentTrack?.id }.distinctUntilChanged() }
        .collectAsStateWithLifecycle(null)
    val list = rememberLazyListState()
    val isHeaderGone by remember { derivedStateOf { list.firstVisibleItemIndex > 0 } }
    val collection = viewModel.collection
    val tracks = state.tracks

    Column(modifier.fillMaxSize().screenPadding(contentPadding)) {
        Row(Modifier.fillMaxWidth().padding(end = 16.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onBack) {
                Icon(painterResource(R.drawable.ic_back), stringResource(R.string.collection_back))
            }
            if (isHeaderGone) {
                Text(
                    collection.title,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    style = MaterialTheme.typography.titleMedium,
                )
            }
        }
        LazyColumn(Modifier.fillMaxSize(), list) {
            item(key = "header") {
                Header(
                    collection,
                    songCount = tracks.size,
                    onPlay = { player.play(tracks) },
                    onShuffle = { player.playShuffled(tracks) },
                )
            }
            if (state.isLoading) {
                item(key = "loading") { LoadingIndicator() }
            } else if (state.hasFailed) {
                item(key = "failed") { StatusMessage(stringResource(R.string.collection_failed), onRetry = viewModel::load) }
            } else if (tracks.isEmpty()) {
                item(key = "empty") { StatusMessage(stringResource(R.string.collection_empty)) }
            }
            // No keys: a playlist may contain the same song twice.
            itemsIndexed(tracks) { index, track ->
                Song(track, track.id == currentId, collection.artworkUrl, player, onPlay = { player.play(tracks, index) })
            }
        }
    }
}

@Composable
private fun Song(
    track: Track,
    isCurrent: Boolean,
    fallbackArtworkUrl: String?,
    player: PlayerController,
    onPlay: () -> Unit,
) = TrackRow(
    track.title,
    track.artist,
    track.artworkUrl ?: fallbackArtworkUrl,
    onPlay,
    isExplicit = track.isExplicit,
    isCurrent = isCurrent,
    menu = remember(player, track) {
        SongActions({ player.playNext(track) }, { player.addToQueue(track) }, { player.playWithRadio(track) })
    },
)

@Composable
private fun Header(collection: SearchHit.Card, songCount: Int, onPlay: () -> Unit, onShuffle: () -> Unit) {
    Column(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Artwork(collection.artworkUrl, 120.dp, isRound = collection.kind == SearchHit.Kind.ARTIST)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    collection.title,
                    Modifier.semantics { heading() },
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis,
                    style = MaterialTheme.typography.titleLarge,
                )
                val color = MaterialTheme.colorScheme.onSurfaceVariant
                if (collection.subtitle.isNotBlank()) {
                    Text(collection.subtitle, color = color, maxLines = 2, overflow = TextOverflow.Ellipsis)
                }
                if (songCount > 0) {
                    Text(pluralStringResource(R.plurals.collection_songs, songCount, songCount), color = color)
                }
            }
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Button(onPlay, enabled = songCount > 0) {
                ButtonLabel(UiR.drawable.ic_play, R.string.collection_play)
            }
            FilledTonalButton(onShuffle, enabled = songCount > 0) {
                ButtonLabel(UiR.drawable.ic_shuffle, R.string.collection_shuffle)
            }
        }
    }
}

@Composable
private fun ButtonLabel(icon: Int, text: Int) {
    Icon(painterResource(icon), null, Modifier.padding(end = ButtonDefaults.IconSpacing).size(ButtonDefaults.IconSize))
    Text(stringResource(text))
}
