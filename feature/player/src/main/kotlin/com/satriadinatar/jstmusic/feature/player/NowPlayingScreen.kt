package com.satriadinatar.jstmusic.feature.player

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.satriadinatar.jstmusic.core.model.PlayerController
import com.satriadinatar.jstmusic.core.model.PlayerState
import com.satriadinatar.jstmusic.core.model.RadioChip
import com.satriadinatar.jstmusic.core.model.Track
import com.satriadinatar.jstmusic.core.ui.Artwork
import com.satriadinatar.jstmusic.core.ui.ExplicitBadge
import com.satriadinatar.jstmusic.core.ui.StatusMessage
import com.satriadinatar.jstmusic.core.ui.screenPadding
import com.satriadinatar.jstmusic.core.ui.R as UiR

private enum class PlayerTab(val label: Int) {
    SONG(R.string.player_tab_song),
    QUEUE(R.string.player_tab_queue),
    LYRICS(R.string.player_tab_lyrics),
}

/** The full-screen player. Handles the system bars itself, so [contentPadding] is optional. */
@Composable
fun NowPlayingScreen(
    player: PlayerController,
    lyrics: LyricsViewModel,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
    contentPadding: PaddingValues = PaddingValues(),
) {
    val state by player.state.collectAsStateWithLifecycle()
    var tab by rememberSaveable { mutableStateOf(PlayerTab.SONG) }
    Surface(modifier.fillMaxSize(), color = MaterialTheme.colorScheme.surface) {
        Column(Modifier.screenPadding(contentPadding)) {
            TopBar(tab, onSelect = { tab = it }, onClose)
            state.errorMessage?.let { ErrorBanner(it, player::dismissError) }
            val item = state.currentItem
            if (item == null) {
                StatusMessage(stringResource(R.string.player_nothing_playing), Modifier.weight(1f))
            } else {
                BoxWithConstraints(Modifier.weight(1f)) {
                    val pane: @Composable (Modifier) -> Unit = {
                        when (tab) {
                            PlayerTab.SONG -> LargeArtwork(item.track, it)
                            PlayerTab.QUEUE -> QueuePane(state, player, it)
                            PlayerTab.LYRICS -> LyricsPane(lyrics, player, it)
                        }
                    }
                    if (maxWidth > maxHeight) {
                        Row(Modifier.fillMaxSize()) {
                            pane(Modifier.weight(1f).fillMaxHeight())
                            CenteredScroll(Modifier.weight(1f)) {
                                SongControls(state, item.track, player, item.id)
                                RadioChips(state.radioChips, player::selectRadioChip)
                            }
                        }
                    } else if (tab == PlayerTab.SONG) {
                        ShrinkingArtwork(maxHeight, artwork = { pane(Modifier) }) {
                            SongControls(state, item.track, player, item.id)
                            RadioChips(state.radioChips, player::selectRadioChip)
                        }
                    } else {
                        Column(Modifier.fillMaxSize()) {
                            pane(Modifier.weight(1f))
                            Column(Modifier.padding(horizontal = 24.dp, vertical = 8.dp)) {
                                if (tab == PlayerTab.LYRICS) SeekBarFor(state, player, item.id)
                                TransportControls(state, player)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TopBar(selected: PlayerTab, onSelect: (PlayerTab) -> Unit, onClose: () -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        IconButton(onClose) {
            Icon(painterResource(R.drawable.ic_collapse), stringResource(R.string.player_close))
        }
        PrimaryTabRow(
            selected.ordinal,
            Modifier.weight(1f).padding(end = 16.dp),
            containerColor = Color.Transparent,
            divider = {},
        ) {
            PlayerTab.entries.forEach { tab ->
                Tab(
                    selected = tab == selected,
                    onClick = { onSelect(tab) },
                    selectedContentColor = MaterialTheme.colorScheme.primary,
                    unselectedContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                ) {
                    Text(
                        stringResource(tab.label),
                        Modifier.padding(vertical = 14.dp),
                        autoSize = TextAutoSize.StepBased(minFontSize = 8.sp, maxFontSize = 14.sp),
                        maxLines = 1,
                        style = MaterialTheme.typography.titleSmall,
                    )
                }
            }
        }
    }
}

/** Centres [content] when it fits and scrolls it when it does not. */
@Composable
private fun CenteredScroll(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    BoxWithConstraints(modifier) {
        Column(
            Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).heightIn(min = maxHeight).padding(vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
        ) { content() }
    }
}

/**
 * Gives [artwork] the height that [controls] leave free, so everything fits on one screen. When large
 * text leaves too little, the whole column scrolls.
 */
@Composable
private fun ShrinkingArtwork(viewport: Dp, artwork: @Composable () -> Unit, controls: @Composable () -> Unit) {
    Layout(
        contents = listOf(
            artwork,
            { Column(Modifier.padding(vertical = 8.dp), Arrangement.spacedBy(8.dp)) { controls() } },
        ),
        modifier = Modifier.verticalScroll(rememberScrollState()),
    ) { (artworks, columns), constraints ->
        val column = columns.single().measure(constraints.copy(minHeight = 0))
        val free = (viewport.roundToPx() - column.height).coerceAtLeast(MIN_ARTWORK.roundToPx())
        val cover = artworks.single().measure(Constraints.fixed(constraints.maxWidth, free))
        layout(constraints.maxWidth, free + column.height) {
            cover.place(0, 0)
            column.place(0, free)
        }
    }
}

private val MIN_ARTWORK = 160.dp

@Composable
private fun LargeArtwork(track: Track, modifier: Modifier = Modifier) {
    BoxWithConstraints(modifier.padding(horizontal = 24.dp, vertical = 8.dp), contentAlignment = Alignment.Center) {
        Artwork(track.artworkUrl, minOf(maxWidth, maxHeight, 480.dp))
    }
}

@Composable
private fun SongControls(state: PlayerState, track: Track, player: PlayerController, itemId: String) {
    Column(Modifier.fillMaxWidth().padding(horizontal = 24.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            track.title,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            style = MaterialTheme.typography.titleLarge,
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            if (track.isExplicit) ExplicitBadge()
            Text(
                listOfNotNull(track.artist, track.album).joinToString(" • "),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                style = MaterialTheme.typography.bodyLarge,
            )
        }
        SeekBarFor(state, player, itemId)
        TransportControls(state, player)
    }
}

@Composable
private fun SeekBarFor(state: PlayerState, player: PlayerController, itemId: String) =
    key(itemId) { SeekBar(player, state.durationMs) }

@Composable
private fun RadioChips(chips: List<RadioChip>, onSelect: (RadioChip) -> Unit) {
    if (chips.isEmpty()) return
    Row(
        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 24.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        chips.forEach { chip ->
            FilterChip(
                selected = chip.isSelected,
                onClick = { onSelect(chip) },
                label = { Text(chip.title) },
                leadingIcon = if (chip.isSelected) {
                    { Icon(painterResource(UiR.drawable.ic_check), null, Modifier.size(18.dp)) }
                } else {
                    null
                },
            )
        }
    }
}
