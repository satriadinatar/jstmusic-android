package com.satriadinatar.jstmusic.feature.player

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.satriadinatar.jstmusic.core.model.PlayerController
import com.satriadinatar.jstmusic.core.ui.TrackRow

/** The current song with play/pause and next. Draws nothing while the queue is empty. */
@Composable
fun MiniPlayer(player: PlayerController, onOpen: () -> Unit, modifier: Modifier = Modifier) {
    val state by player.state.collectAsStateWithLifecycle()
    val track = state.currentTrack ?: return
    TrackRow(
        title = track.title,
        subtitle = state.errorMessage ?: track.artist,
        artworkUrl = track.artworkUrl,
        onClick = onOpen,
        modifier = modifier,
        trailing = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (state.isLoading) CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
                IconButton(onClick = player::togglePlayPause) {
                    Icon(
                        painterResource(if (state.isPlaying) R.drawable.ic_pause else R.drawable.ic_play),
                        stringResource(if (state.isPlaying) R.string.player_pause else R.string.player_play),
                    )
                }
                IconButton(onClick = player::next) {
                    Icon(painterResource(R.drawable.ic_next), stringResource(R.string.player_next))
                }
            }
        },
    )
}
