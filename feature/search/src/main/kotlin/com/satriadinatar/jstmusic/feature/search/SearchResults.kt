package com.satriadinatar.jstmusic.feature.search

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.Card
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.satriadinatar.jstmusic.core.model.PlayerController
import com.satriadinatar.jstmusic.core.model.SearchFilter
import com.satriadinatar.jstmusic.core.model.SearchHit
import com.satriadinatar.jstmusic.core.model.SearchOverview
import com.satriadinatar.jstmusic.core.model.Track
import com.satriadinatar.jstmusic.core.ui.LoadingIndicator
import com.satriadinatar.jstmusic.core.ui.SongActions
import com.satriadinatar.jstmusic.core.ui.StatusMessage
import com.satriadinatar.jstmusic.core.ui.TrackRow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import com.satriadinatar.jstmusic.core.ui.R as UiR

/** Draws result rows the same way in every list. */
@Stable
internal class ResultRows(
    private val player: PlayerController?,
    private val currentId: () -> String?,
    private val onPlay: (Track) -> Unit,
    private val onOpen: (SearchHit.Card) -> Unit,
) {
    @Composable
    fun Row(hit: SearchHit, artworkSize: Dp = 48.dp) = when (hit) {
        is SearchHit.Song -> Song(hit.track, artworkSize)
        is SearchHit.Card -> TrackRow(
            hit.title,
            hit.subtitle,
            hit.artworkUrl,
            onClick = { onOpen(hit) },
            artworkSize = artworkSize,
            isRound = hit.kind == SearchHit.Kind.ARTIST,
            isExplicit = hit.isExplicit,
        )
    }

    @Composable
    fun Song(track: Track, artworkSize: Dp = 48.dp) = TrackRow(
        track.title,
        SearchHit.Song(track).subtitle,
        track.artworkUrl,
        onClick = { onPlay(track) },
        artworkSize = artworkSize,
        isExplicit = track.isExplicit,
        isCurrent = track.id == currentId(),
        menu = remember(player, track) {
            player?.run { SongActions({ playNext(track) }, { addToQueue(track) }, { playWithRadio(track) }) }
        },
    )
}

@Composable
internal fun rememberResultRows(
    player: PlayerController?,
    onPlay: (Track) -> Unit,
    onOpen: (SearchHit.Card) -> Unit,
): ResultRows {
    val currentId = remember(player) {
        player?.state?.map { it.currentTrack?.id }?.distinctUntilChanged() ?: MutableStateFlow(null)
    }.collectAsStateWithLifecycle(null)
    val play by rememberUpdatedState(onPlay)
    val open by rememberUpdatedState(onOpen)
    return remember(player, currentId) { ResultRows(player, { currentId.value }, { play(it) }, { open(it) }) }
}

@Composable
internal fun FilterChips(selected: SearchFilter, onSelect: (SearchFilter) -> Unit) {
    Row(
        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        SearchFilter.entries.forEach { filter ->
            FilterChip(
                selected = filter == selected,
                onClick = { onSelect(filter) },
                label = { Text(stringResource(filter.label)) },
                leadingIcon = if (filter == selected) {
                    { Icon(painterResource(UiR.drawable.ic_check), null, Modifier.size(18.dp)) }
                } else {
                    null
                },
            )
        }
    }
}

private val SearchFilter.label: Int
    get() = when (this) {
        SearchFilter.ALL -> R.string.search_all
        SearchFilter.SONGS -> R.string.search_songs
        SearchFilter.ARTISTS -> R.string.search_artists
        SearchFilter.ALBUMS -> R.string.search_albums
        SearchFilter.PLAYLISTS -> R.string.search_playlists
        SearchFilter.VIDEOS -> R.string.search_videos
    }

@Composable
internal fun Suggestions(
    state: SearchUiState,
    rows: ResultRows,
    onSearch: (String) -> Unit,
    onFillIn: (String) -> Unit,
) {
    LazyColumn(Modifier.fillMaxSize()) {
        if (state.suggestions.queries.isEmpty()) {
            item(key = "typed") {
                val typed = state.query.trim()
                SuggestionRow(stringResource(R.string.search_for, typed), R.drawable.ic_search, { onSearch(typed) })
            }
        }
        items(state.suggestions.queries, key = { "query:${it.text}" }) { suggestion ->
            SuggestionRow(
                suggestion.text,
                if (suggestion.isHistory) R.drawable.ic_history else R.drawable.ic_search,
                onClick = { onSearch(suggestion.text) },
                trailing = {
                    IconButton(onClick = { onFillIn(suggestion.text) }) {
                        Icon(
                            painterResource(R.drawable.ic_fill_in),
                            stringResource(R.string.search_fill_in, suggestion.text),
                        )
                    }
                },
            )
        }
        items(state.suggestions.hits, key = { "hit:${it.id}" }) { rows.Row(it) }
    }
}

@Composable
private fun SuggestionRow(
    text: String,
    icon: Int,
    onClick: () -> Unit,
    trailing: @Composable (() -> Unit)? = null,
) {
    ListItem(
        onClick = onClick,
        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
        leadingContent = { Icon(painterResource(icon), null) },
        trailingContent = trailing,
    ) {
        Text(text, maxLines = 2, overflow = TextOverflow.Ellipsis)
    }
}

private const val SONGS_SHOWN = 6
private const val CARDS_SHOWN = 4

@Composable
internal fun Overview(
    overview: SearchOverview,
    rows: ResultRows,
    onSearch: (String) -> Unit,
    onSeeAll: (SearchFilter) -> Unit,
) {
    LazyColumn(Modifier.fillMaxSize()) {
        overview.showingFor?.let { corrected ->
            item(key = "showing for") {
                Text(
                    stringResource(R.string.search_showing_for, corrected),
                    Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        overview.didYouMean?.let { correction ->
            item(key = "did you mean") {
                TextButton(onClick = { onSearch(correction) }, Modifier.padding(horizontal = 4.dp)) {
                    Text(stringResource(R.string.search_did_you_mean, correction))
                }
            }
        }
        overview.topResult?.let { hit ->
            item(key = "top") {
                SectionTitle(R.string.search_top_result)
                Card(Modifier.fillMaxWidth().padding(horizontal = 16.dp)) { rows.Row(hit, artworkSize = 72.dp) }
            }
        }
        section(SearchFilter.SONGS, overview.songs.take(SONGS_SHOWN), Track::id, onSeeAll) { rows.Song(it) }
        section(SearchFilter.ARTISTS, overview.artists.take(CARDS_SHOWN), SearchHit::id, onSeeAll) { rows.Row(it) }
        section(SearchFilter.ALBUMS, overview.albums.take(CARDS_SHOWN), SearchHit::id, onSeeAll) { rows.Row(it) }
        section(SearchFilter.PLAYLISTS, overview.playlists.take(CARDS_SHOWN), SearchHit::id, onSeeAll) { rows.Row(it) }
    }
}

private fun <T> LazyListScope.section(
    filter: SearchFilter,
    entries: List<T>,
    id: (T) -> String,
    onSeeAll: (SearchFilter) -> Unit,
    row: @Composable (T) -> Unit,
) {
    if (entries.isEmpty()) return
    item(key = filter.name) { SectionTitle(filter.label, onSeeAll = { onSeeAll(filter) }) }
    items(entries, key = { "${filter.name}:${id(it)}" }) { row(it) }
}

@Composable
private fun SectionTitle(text: Int, onSeeAll: (() -> Unit)? = null) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 48.dp).padding(start = 16.dp, end = 4.dp, top = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            stringResource(text),
            Modifier.weight(1f).semantics { heading() },
            style = MaterialTheme.typography.titleMedium,
        )
        if (onSeeAll != null) TextButton(onSeeAll) { Text(stringResource(R.string.search_see_all)) }
    }
}

private const val LOAD_AHEAD_ROWS = 8

@Composable
internal fun Hits(state: SearchUiState, rows: ResultRows, onLoadMore: () -> Unit) {
    val list = rememberLazyListState()
    val shown = state.hits.size
    if (state.continuation != null && !state.hasMoreFailed) {
        LaunchedEffect(list, state.continuation) {
            snapshotFlow { list.layoutInfo }.first { layout ->
                val last = layout.visibleItemsInfo.lastOrNull()?.index ?: 0
                // The count tells whether the list was laid out since the last page arrived.
                layout.totalItemsCount >= shown && last >= shown - LOAD_AHEAD_ROWS
            }
            onLoadMore()
        }
    }
    LazyColumn(Modifier.fillMaxSize(), list) {
        items(state.hits, key = SearchHit::id) { rows.Row(it) }
        if (state.hasMoreFailed) {
            item(key = "failed") { StatusMessage(stringResource(R.string.search_more_failed), onRetry = onLoadMore) }
        } else if (state.continuation != null) {
            item(key = "loading") { LoadingIndicator() }
        }
    }
}
