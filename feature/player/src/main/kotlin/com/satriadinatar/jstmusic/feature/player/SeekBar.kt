package com.satriadinatar.jstmusic.feature.player

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.satriadinatar.jstmusic.core.model.PlayerController
import com.satriadinatar.jstmusic.core.ui.formatDuration
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.math.abs

/** Remembers where the user dragged to, until playback has really arrived there. */
@Stable
internal class SeekTarget {
    /** Shown instead of the playback position while not null. */
    var positionMs by mutableStateOf<Long?>(null)
        private set
    var isDragging by mutableStateOf(false)
        private set

    fun dragTo(positionMs: Long) {
        isDragging = true
        this.positionMs = positionMs
    }

    /** Ends the drag and returns where to seek to. */
    fun release(): Long? {
        isDragging = false
        return positionMs
    }

    /** Without this wait the bar would jump back to the old position right after letting go. */
    suspend fun awaitArrival(playback: Flow<Long>) {
        val target = positionMs ?: return
        withTimeoutOrNull(ARRIVAL_TIMEOUT_MS) { playback.first { abs(it - target) <= ARRIVAL_TOLERANCE_MS } }
        positionMs = null
    }

    private companion object {
        const val ARRIVAL_TIMEOUT_MS = 2_000L
        const val ARRIVAL_TOLERANCE_MS = 1_000L
    }
}

/** Create it anew for every song, so a drag never carries over. */
@Composable
internal fun SeekBar(player: PlayerController, durationMs: Long, modifier: Modifier = Modifier) {
    val target = remember { SeekTarget() }
    val playback by player.positionMs.collectAsStateWithLifecycle()
    LaunchedEffect(target.isDragging, target.positionMs) {
        if (!target.isDragging) target.awaitArrival(player.positionMs)
    }
    val shown = (target.positionMs ?: playback).coerceIn(0, durationMs.coerceAtLeast(0))
    val slider = remember(durationMs) { SliderState(trackRange = 0f..durationMs.coerceAtLeast(1).toFloat()) }
    slider.value = shown.toFloat()
    val label = stringResource(R.string.player_position)
    val spoken = stringResource(R.string.player_position_of, formatDuration(shown), formatDuration(durationMs))
    Column(modifier) {
        Slider(
            slider,
            onValueChange = { target.dragTo(it.toLong()) },
            modifier = Modifier.semantics {
                contentDescription = label
                stateDescription = spoken
            },
            enabled = durationMs > 0,
            onValueChangeFinished = { target.release()?.let(player::seekTo) },
        )
        Row(Modifier.fillMaxWidth().clearAndSetSemantics {}, horizontalArrangement = Arrangement.SpaceBetween) {
            Time(shown)
            Time(durationMs)
        }
    }
}

@Composable
private fun Time(ms: Long) = Text(
    formatDuration(ms),
    color = MaterialTheme.colorScheme.onSurfaceVariant,
    style = MaterialTheme.typography.labelMedium,
)
