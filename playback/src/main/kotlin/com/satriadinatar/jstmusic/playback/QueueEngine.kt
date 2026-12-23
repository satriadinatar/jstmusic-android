package com.satriadinatar.jstmusic.playback

import com.satriadinatar.jstmusic.core.model.MusicCatalog
import com.satriadinatar.jstmusic.core.model.PlayHistory
import com.satriadinatar.jstmusic.core.model.QueueItem
import com.satriadinatar.jstmusic.core.model.RadioChip
import com.satriadinatar.jstmusic.core.model.RepeatMode
import com.satriadinatar.jstmusic.core.model.ShuffleMode
import com.satriadinatar.jstmusic.core.model.Track
import com.satriadinatar.jstmusic.core.queue.notIn
import com.satriadinatar.jstmusic.core.queue.restored
import com.satriadinatar.jstmusic.core.queue.shuffledAround
import com.satriadinatar.jstmusic.core.queue.unheardFirst
import com.satriadinatar.jstmusic.core.queue.withSmartSongs
import com.satriadinatar.jstmusic.core.queue.withUpcoming
import com.satriadinatar.jstmusic.core.queue.withUpcomingShuffled
import com.satriadinatar.jstmusic.core.queue.withoutSmartSongs
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import java.io.IOException
import java.util.UUID
import kotlin.random.Random

/** What the player itself does not know and the UI wants to show. */
internal data class EngineState(
    val shuffleMode: ShuffleMode = ShuffleMode.OFF,
    val radioChips: List<RadioChip> = emptyList(),
    val notice: Notice? = null,
)

/** A message for the user. [id] tells two of the same kind apart, so each is shown once. */
internal data class Notice(val kind: Kind, val id: String = UUID.randomUUID().toString()) {
    enum class Kind {
        NO_CONNECTION,
        SONG_FAILED,
        SONG_SKIPPED,
        RADIO_FAILED,
        NO_MORE_SONGS,
        SMART_FAILED,
        NO_SUGGESTIONS,
    }
}

/**
 * Decides what plays next: radio, shuffle and endless playback. It lives in the service, so it
 * keeps working while no UI is connected.
 *
 * Runs on the main thread, like the player. [scope] must dispatch rather than run in place, or a
 * request could finish before its job is remembered.
 */
internal class QueueEngine(
    private val playlist: Playlist,
    private val catalog: MusicCatalog,
    private val history: PlayHistory,
    private val scope: CoroutineScope,
    private val random: Random = Random.Default,
    private val onStateChanged: (EngineState) -> Unit,
) {
    /** A wish to move on that waits for radio songs. [from] is the row it was made on. */
    private class PendingNext(val from: String, val otherwise: Notice.Kind?, val onNothing: () -> Unit)

    var state = EngineState()
        private set(value) {
            if (value == field) return
            field = value
            onStateChanged(value)
        }

    private var recent: List<String> = emptyList()
    private var startedId: String? = null

    /** The rows as they were before shuffling; null while shuffle is off. */
    private var originalIds: List<String>? = null
    private var smartJob: Job? = null

    /** Suggestions failed, so the shuffle button goes on to off instead of trying them again. */
    private var skipsSmart = false

    /** Whether the queue is one song's radio, which can be tuned with chips. */
    private var isStation = false
    private var stationChips: List<RadioChip> = emptyList()
    private var chipJob: Job? = null

    private var fillJob: Job? = null
    private var reportsFill = false
    private var pendingNext: PendingNext? = null

    init {
        scope.launch { recent = (recent + history.recentVideoIds()).distinct() }
    }

    /** Forgets everything about the previous queue. Call before a new one is set. */
    fun onNewQueue() {
        fillJob?.cancel()
        chipJob?.cancel()
        smartJob?.cancel()
        reportsFill = false
        pendingNext?.onNothing()
        pendingNext = null
        originalIds = null
        skipsSmart = false
        isStation = false
        stationChips = emptyList()
        state = EngineState()
    }

    fun playWithRadio(track: Track) {
        onNewQueue()
        isStation = true
        playlist.start(track)
        reportsFill = true
        fill()
    }

    fun selectRadioChip(chip: RadioChip) {
        val seed = playlist.current?.track?.id ?: return
        chipJob?.cancel()
        state = state.copy(radioChips = stationChips.selecting(chip))
        chipJob = scope.launch {
            try {
                val page = catalog.radio(seed, chip)
                // Some chips give only a handful of songs.
                val more = if (page.tracks.size < MIN_CHIP_SONGS) catalog.radio(seed).tracks else emptyList()
                stationChips = page.chips.ifEmpty { stationChips }.selecting(chip)
                replaceUpcoming(page.tracks + more)
            } catch (_: IOException) {
                show(Notice.Kind.RADIO_FAILED)
            }
            state = state.copy(radioChips = stationChips)
        }
    }

    fun cycleShuffleMode() {
        val playing = playlist.current ?: return
        when (state.shuffleMode) {
            ShuffleMode.OFF -> {
                rememberOrder()
                playlist.rearrange(playlist.items.shuffledAround(playing, recent, random))
                state = state.copy(shuffleMode = ShuffleMode.SHUFFLE)
            }
            ShuffleMode.SHUFFLE -> if (skipsSmart) turnShuffleOff(playing) else mixInSmartSongs(playing)
            ShuffleMode.SMART -> turnShuffleOff(playing)
        }
    }

    fun reshuffleUpcoming() {
        val playing = playlist.current ?: return
        if (upcomingCount() < 2) return
        rememberOrder()
        playlist.rearrange(playlist.items.withUpcomingShuffled(playing, recent, random))
        if (state.shuffleMode == ShuffleMode.OFF) state = state.copy(shuffleMode = ShuffleMode.SHUFFLE)
    }

    /**
     * Moves on, loading radio songs first when the queue has run out. If that brings nothing, the
     * user sees [otherwise], or else why there are no more songs, and [onNothing] is called.
     */
    fun next(otherwise: Notice.Kind? = null, onNothing: () -> Unit = {}) {
        if (playlist.skipToNext()) return
        val playing = playlist.current ?: return
        pendingNext = PendingNext(playing.id, otherwise, onNothing)
        fill()
    }

    /** The current song changed. [finished] is true when the previous one played to its end. */
    fun onSongChanged(finished: Boolean) {
        if (playlist.current == null) {
            onNewQueue()
            return
        }
        if (finished) state = state.copy(notice = null)
        topUp()
    }

    fun onRepeatModeChanged() = topUp()

    fun onNetworkAvailable() {
        if (playlist.hasRunOut) next() else topUp()
    }

    /** The current song can be heard. */
    fun onPlaying() {
        if (state.notice?.kind in FAILURES) state = state.copy(notice = null)
        val playing = playlist.current ?: return
        if (playing.id == startedId) return
        startedId = playing.id
        recent = (listOf(playing.track.id) + recent).distinct()
        scope.launch { history.record(playing.track.id) }
    }

    fun show(kind: Notice.Kind) {
        state = state.copy(notice = Notice(kind))
    }

    private fun topUp() {
        val isRunningOut = playlist.repeatMode == RepeatMode.OFF && upcomingCount() < LOW_QUEUE
        if (playlist.current != null && isRunningOut) fill()
    }

    /** Appends radio songs. A failure is reported only if the user is waiting for them. */
    private fun fill() {
        if (fillJob?.isActive == true) return
        fillJob = scope.launch {
            val problem = try {
                if (addRadioSongs()) null else Notice.Kind.NO_MORE_SONGS
            } catch (_: IOException) {
                Notice.Kind.RADIO_FAILED
            }
            val isReported = reportsFill
            reportsFill = false
            if (problem != null && isReported) show(problem)
            finishNext(problem)
        }
    }

    private suspend fun addRadioSongs(): Boolean {
        // The radio of the current song may hold nothing new once most of it is queued.
        val seeds = listOfNotNull(playlist.current, playlist.items.lastOrNull()).map { it.track.id }.distinct()
        for (seed in seeds) {
            val page = catalog.radio(seed)
            if (isStation && stationChips.isEmpty()) {
                stationChips = page.chips
                state = state.copy(radioChips = stationChips)
            }
            val queue = playlist.items
            val fresh = page.tracks.notIn(queue).unheardFirst(recent)
            if (queue.isNotEmpty() && fresh.isNotEmpty()) {
                playlist.rearrange(queue + fresh.map { QueueItem(it, isRecommended = true) })
                return true
            }
        }
        return false
    }

    private fun finishNext(problem: Notice.Kind?) {
        val pending = pendingNext ?: return
        pendingNext = null
        // Another song was picked while the radio was loading.
        if (pending.from != playlist.current?.id) return
        if (playlist.skipToNext()) return
        pending.onNothing()
        show(pending.otherwise ?: problem ?: Notice.Kind.NO_MORE_SONGS)
    }

    private fun replaceUpcoming(tracks: List<Track>) {
        val playing = playlist.current ?: return
        val queue = playlist.items
        val changed = queue.withUpcoming(playing, tracks.distinctBy { it.id }.unheardFirst(recent))
        if (changed.last().id == playing.id) {
            show(Notice.Kind.NO_MORE_SONGS)
            return
        }
        // Songs requested for the old station must not land in the new one.
        fillJob?.cancel()
        reportsFill = false
        smartJob?.cancel()
        skipsSmart = false
        if (state.shuffleMode == ShuffleMode.SMART) state = state.copy(shuffleMode = ShuffleMode.SHUFFLE)
        playlist.rearrange(changed)
        finishNext(problem = null)
    }

    private fun mixInSmartSongs(seed: QueueItem) {
        state = state.copy(shuffleMode = ShuffleMode.SMART)
        smartJob = scope.launch {
            val problem = try {
                val suggestions = catalog.radio(seed.track.id, limit = SMART_SONGS).tracks.unheardFirst(recent)
                if (addSmartSongs(suggestions)) null else Notice.Kind.NO_SUGGESTIONS
            } catch (_: IOException) {
                Notice.Kind.SMART_FAILED
            }
            if (problem != null) {
                skipsSmart = true
                state = state.copy(shuffleMode = ShuffleMode.SHUFFLE, notice = Notice(problem))
            }
        }
    }

    private fun addSmartSongs(suggestions: List<Track>): Boolean {
        val playing = playlist.current ?: return false
        val queue = playlist.items
        val mixed = queue.withSmartSongs(playing, suggestions)
        if (mixed.size == queue.size) return false
        playlist.rearrange(mixed)
        return true
    }

    private fun turnShuffleOff(playing: QueueItem) {
        smartJob?.cancel()
        skipsSmart = false
        val queue = playlist.items.withoutSmartSongs(playing)
        playlist.rearrange(queue.restored(playing, originalIds.orEmpty()))
        originalIds = null
        state = state.copy(shuffleMode = ShuffleMode.OFF)
        topUp()
    }

    private fun rememberOrder() {
        if (originalIds == null) originalIds = playlist.items.map { it.id }
    }

    private fun upcomingCount(): Int = playlist.items.size - playlist.currentIndex - 1

    private fun List<RadioChip>.selecting(chip: RadioChip) = map { it.copy(isSelected = it.title == chip.title) }

    private companion object {
        /** Radio songs are added when fewer than this many are left. */
        const val LOW_QUEUE = 5
        const val MIN_CHIP_SONGS = 10
        const val SMART_SONGS = 50

        /** Outdated as soon as music is heard again. */
        val FAILURES = setOf(Notice.Kind.NO_CONNECTION, Notice.Kind.SONG_FAILED)
    }
}
