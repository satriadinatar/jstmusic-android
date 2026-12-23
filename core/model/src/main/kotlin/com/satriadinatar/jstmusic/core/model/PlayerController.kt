package com.satriadinatar.jstmusic.core.model

import kotlinx.coroutines.flow.StateFlow

data class PlayerState(
    val queue: List<QueueItem> = emptyList(),
    val currentIndex: Int? = null,
    val isPlaying: Boolean = false,
    /** The current song is being resolved or buffered. */
    val isLoading: Boolean = false,
    val durationMs: Long = 0,
    val repeatMode: RepeatMode = RepeatMode.OFF,
    val shuffleMode: ShuffleMode = ShuffleMode.OFF,
    val radioChips: List<RadioChip> = emptyList(),
    /** Shown once; cleared by [PlayerController.dismissError]. */
    val errorMessage: String? = null,
) {
    val currentItem: QueueItem? get() = currentIndex?.let(queue::getOrNull)
    val currentTrack: Track? get() = currentItem?.track
}

/** What the UI may ask of playback. Call from the main thread; results arrive through [state]. */
interface PlayerController {
    val state: StateFlow<PlayerState>

    /** Separate from [state] because it changes several times a second. Only updated while collected. */
    val positionMs: StateFlow<Long>

    /** Makes [tracks] the queue, in this order: shuffle is turned off. */
    fun play(tracks: List<Track>, startIndex: Int = 0)

    /** Plays [track] and fills the queue with its radio. */
    fun playWithRadio(track: Track)

    fun selectRadioChip(chip: RadioChip)

    fun togglePlayPause()

    /** Past the last song, continues with radio. */
    fun next()

    /** Restarts the song when more than 3 seconds in, otherwise goes back one. */
    fun previous()

    fun seekTo(positionMs: Long)

    fun skipTo(index: Int)

    fun playNext(track: Track)

    fun addToQueue(track: Track)

    fun removeAt(index: Int)

    fun move(from: Int, to: Int)

    fun cycleRepeatMode()

    fun cycleShuffleMode()

    fun reshuffleUpcoming()

    fun dismissError()
}
