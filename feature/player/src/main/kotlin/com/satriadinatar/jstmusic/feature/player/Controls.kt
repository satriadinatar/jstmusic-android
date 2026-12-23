package com.satriadinatar.jstmusic.feature.player

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.satriadinatar.jstmusic.core.model.PlayerController
import com.satriadinatar.jstmusic.core.model.PlayerState
import com.satriadinatar.jstmusic.core.model.RepeatMode
import com.satriadinatar.jstmusic.core.model.ShuffleMode
import com.satriadinatar.jstmusic.core.ui.R as UiR

/** Shows a ring while the song loads. The button keeps working, so loading can be paused. */
@Composable
internal fun PlayPauseButton(isPlaying: Boolean, isLoading: Boolean, onClick: () -> Unit) {
    Box(contentAlignment = Alignment.Center) {
        if (isLoading) CircularProgressIndicator(Modifier.size(40.dp), strokeWidth = 2.dp)
        IconButton(onClick) { PlayPauseIcon(isPlaying) }
    }
}

@Composable
private fun PlayPauseIcon(isPlaying: Boolean, modifier: Modifier = Modifier) = Icon(
    painterResource(if (isPlaying) R.drawable.ic_pause else UiR.drawable.ic_play),
    stringResource(if (isPlaying) R.string.player_pause else R.string.player_play),
    modifier,
)

@Composable
internal fun TransportControls(state: PlayerState, player: PlayerController, modifier: Modifier = Modifier) {
    Column(modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            ModeButton(
                if (state.shuffleMode == ShuffleMode.SMART) R.drawable.ic_sparkles else UiR.drawable.ic_shuffle,
                state.shuffleMode.label,
                isOn = state.shuffleMode != ShuffleMode.OFF,
                player::cycleShuffleMode,
            )
            IconButton(player::previous) {
                Icon(painterResource(R.drawable.ic_previous), stringResource(R.string.player_previous), Modifier.size(32.dp))
            }
            Box(contentAlignment = Alignment.Center) {
                FilledIconButton(player::togglePlayPause, Modifier.size(64.dp)) {
                    PlayPauseIcon(state.isPlaying, Modifier.size(32.dp))
                }
                if (state.isLoading) CircularProgressIndicator(Modifier.size(72.dp), strokeWidth = 3.dp)
            }
            IconButton(player::next) {
                Icon(painterResource(R.drawable.ic_next), stringResource(R.string.player_next), Modifier.size(32.dp))
            }
            ModeButton(
                if (state.repeatMode == RepeatMode.ONE) R.drawable.ic_repeat_one else R.drawable.ic_repeat,
                state.repeatMode.label,
                isOn = state.repeatMode != RepeatMode.OFF,
                player::cycleRepeatMode,
            )
        }
        // Says in words what the two mode buttons are set to.
        val modes = listOfNotNull(
            state.shuffleMode.takeIf { it != ShuffleMode.OFF }?.label,
            state.repeatMode.takeIf { it != RepeatMode.OFF }?.label,
        ).map { stringResource(it) }
        Text(
            modes.joinToString(" • "),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
            style = MaterialTheme.typography.labelMedium,
        )
    }
}

/** A filled background marks a mode that is on, so it does not depend on telling colours apart. */
@Composable
private fun ModeButton(icon: Int, label: Int, isOn: Boolean, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    IconButton(
        onClick,
        colors = IconButtonDefaults.iconButtonColors(
            containerColor = if (isOn) colors.primaryContainer else Color.Transparent,
            contentColor = if (isOn) colors.onPrimaryContainer else colors.onSurfaceVariant,
        ),
    ) {
        Icon(painterResource(icon), stringResource(label))
    }
}

internal val ShuffleMode.label: Int
    get() = when (this) {
        ShuffleMode.OFF -> R.string.player_shuffle_off
        ShuffleMode.SHUFFLE -> R.string.player_shuffle_on
        ShuffleMode.SMART -> R.string.player_shuffle_smart
    }

private val RepeatMode.label: Int
    get() = when (this) {
        RepeatMode.OFF -> R.string.player_repeat_off
        RepeatMode.ALL -> R.string.player_repeat_all
        RepeatMode.ONE -> R.string.player_repeat_one
    }
