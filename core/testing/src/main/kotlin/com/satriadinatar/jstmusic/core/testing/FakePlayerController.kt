package com.satriadinatar.jstmusic.core.testing

import com.satriadinatar.jstmusic.core.model.PlayerController
import com.satriadinatar.jstmusic.core.model.PlayerState
import com.satriadinatar.jstmusic.core.model.QueueItem
import com.satriadinatar.jstmusic.core.model.RadioChip
import com.satriadinatar.jstmusic.core.model.ShuffleMode
import com.satriadinatar.jstmusic.core.model.Track
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update

/** Keeps queue state in memory and plays nothing. Tests may write to [state] directly. */
class FakePlayerController(initial: PlayerState = PlayerState()) : PlayerController {
    override val state = MutableStateFlow(initial)
    override val positionMs = MutableStateFlow(0L)

    override fun play(tracks: List<Track>, startIndex: Int) {
        if (tracks.isEmpty()) return
        positionMs.value = 0
        state.update { old ->
            old.copy(queue = tracks.map { QueueItem(it) }, isPlaying = true, shuffleMode = ShuffleMode.OFF).at(startIndex)
        }
    }

    override fun playWithRadio(track: Track) = play(listOf(track) + SampleTracks.filter { it.id != track.id })

    override fun selectRadioChip(chip: RadioChip) = state.update { old ->
        old.copy(radioChips = old.radioChips.map { it.copy(isSelected = it.title == chip.title) })
    }

    override fun togglePlayPause() = state.update { it.copy(isPlaying = !it.isPlaying) }

    override fun next() = step(1)

    override fun previous() = step(-1)

    override fun seekTo(positionMs: Long) {
        this.positionMs.value = positionMs.coerceIn(0, state.value.durationMs)
    }

    override fun skipTo(index: Int) {
        if (index !in state.value.queue.indices) return
        positionMs.value = 0
        state.update { it.copy(isPlaying = true).at(index) }
    }

    override fun playNext(track: Track) = insert(track, (state.value.currentIndex ?: -1) + 1)

    override fun addToQueue(track: Track) = insert(track, state.value.queue.size)

    override fun removeAt(index: Int) = editQueue { if (index in indices) removeAt(index) }

    override fun move(from: Int, to: Int) = editQueue { if (from in indices && to in indices) add(to, removeAt(from)) }

    override fun cycleRepeatMode() = state.update { it.copy(repeatMode = it.repeatMode.next) }

    override fun cycleShuffleMode() = state.update {
        it.copy(shuffleMode = ShuffleMode.entries[(it.shuffleMode.ordinal + 1) % ShuffleMode.entries.size])
    }

    override fun reshuffleUpcoming() = editQueue {
        val upcoming = subList((state.value.currentIndex ?: -1) + 1, size)
        upcoming.shuffle()
    }

    override fun dismissError() = state.update { it.copy(errorMessage = null) }

    private fun step(by: Int) {
        val index = state.value.currentIndex ?: return
        skipTo(index + by)
    }

    private fun insert(track: Track, index: Int) {
        if (state.value.queue.isEmpty()) play(listOf(track)) else editQueue { add(index, QueueItem(track)) }
    }

    private fun editQueue(edit: MutableList<QueueItem>.() -> Unit) = state.update { old ->
        val queue = old.queue.toMutableList().apply(edit)
        val index = queue.indexOfFirst { it.id == old.currentItem?.id }
        old.copy(queue = queue).at(if (index >= 0) index else (old.currentIndex ?: 0).coerceAtMost(queue.lastIndex))
    }

    private fun PlayerState.at(index: Int): PlayerState {
        val valid = index.takeIf { it in queue.indices }
        return copy(currentIndex = valid, durationMs = valid?.let { queue[it].track.durationMs } ?: 0)
    }
}
