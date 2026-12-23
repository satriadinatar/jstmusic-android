package com.satriadinatar.jstmusic.feature.player

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.satriadinatar.jstmusic.core.model.PlayerController
import com.satriadinatar.jstmusic.core.ui.TrackRow

/**
 * The current song with play/pause and next, and any playback error. Draws nothing without either.
 * Extends behind the navigation bar.
 */
@Composable
fun MiniPlayer(player: PlayerController, onOpen: () -> Unit, modifier: Modifier = Modifier) {
    val state by player.state.collectAsStateWithLifecycle()
    val track = state.currentTrack
    val error = state.errorMessage
    if (track == null && error == null) return

    val insets = WindowInsets.systemBars.union(WindowInsets.displayCutout)
    Surface(modifier.fillMaxWidth(), color = MaterialTheme.colorScheme.surfaceContainer) {
        Column(Modifier.windowInsetsPadding(insets.only(WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom))) {
            if (error != null) ErrorBanner(error, player::dismissError)
            if (track != null) {
                ProgressLine(player, state.durationMs)
                val openLabel = stringResource(R.string.player_open)
                TrackRow(
                    track.title,
                    track.artist,
                    track.artworkUrl,
                    onClick = onOpen,
                    modifier = Modifier.semantics { onClick(openLabel, null) },
                    trailing = {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            PlayPauseButton(state.isPlaying, state.isLoading, player::togglePlayPause)
                            IconButton(player::next) {
                                Icon(painterResource(R.drawable.ic_next), stringResource(R.string.player_next))
                            }
                        }
                    },
                )
            }
        }
    }
}

@Composable
private fun ProgressLine(player: PlayerController, durationMs: Long) {
    val position = player.positionMs.collectAsStateWithLifecycle()
    LinearProgressIndicator(
        // Read while drawing, so a new position redraws the line and recomposes nothing.
        progress = { if (durationMs > 0) (position.value.toFloat() / durationMs).coerceIn(0f, 1f) else 0f },
        modifier = Modifier.fillMaxWidth().height(2.dp).clearAndSetSemantics {},
        strokeCap = StrokeCap.Butt,
        gapSize = 0.dp,
        drawStopIndicator = {},
    )
}
