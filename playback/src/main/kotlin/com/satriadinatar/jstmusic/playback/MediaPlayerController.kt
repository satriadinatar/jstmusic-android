package com.satriadinatar.jstmusic.playback

import android.content.ComponentName
import android.content.Context
import androidx.annotation.OptIn
import androidx.core.content.ContextCompat
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.Timeline
import androidx.media3.common.util.UnstableApi
import androidx.media3.common.util.Util
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.google.common.util.concurrent.ListenableFuture
import com.satriadinatar.jstmusic.core.model.PlayerController
import com.satriadinatar.jstmusic.core.model.PlayerState
import com.satriadinatar.jstmusic.core.model.QueueItem
import com.satriadinatar.jstmusic.core.model.RadioChip
import com.satriadinatar.jstmusic.core.model.RepeatMode
import com.satriadinatar.jstmusic.core.model.Track
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import java.util.concurrent.ExecutionException

/**
 * The UI's side of [PlaybackService]. Holds a connection only between [connect] and [disconnect],
 * so the service can stop once the app is closed and nothing plays.
 *
 * [scope] must run on the main thread.
 */
@OptIn(UnstableApi::class)
class MediaPlayerController(private val context: Context, scope: CoroutineScope) : PlayerController {
    private var connection: ListenableFuture<MediaController>? = null
    private var player: MediaController? = null
    private val mutableState = MutableStateFlow(PlayerState())

    override val state: StateFlow<PlayerState> = mutableState

    override val positionMs: StateFlow<Long> = flow {
        while (true) {
            emit(player?.currentPosition ?: 0)
            delay(POSITION_INTERVAL_MS)
        }
    }.stateIn(scope, SharingStarted.WhileSubscribed(), 0)

    fun connect() {
        if (connection != null) return
        val token = SessionToken(context, ComponentName(context, PlaybackService::class.java))
        connection = MediaController.Builder(context, token).buildAsync()
        withPlayer { connected ->
            player = connected
            connected.addListener(StateListener(connected))
            refresh(connected, queueChanged = true)
        }
    }

    fun disconnect() {
        connection?.let(MediaController::releaseFuture)
        connection = null
        player = null
    }

    override fun play(tracks: List<Track>, startIndex: Int) {
        if (tracks.isEmpty()) return
        withPlayer {
            it.setMediaItems(tracks.map { track -> QueueItem(track).toMediaItem() }, startIndex, 0)
            it.prepare()
            it.play()
        }
    }

    // Radio, shuffle and the end-of-queue behaviour arrive with the queue engine (phase 2).
    override fun playWithRadio(track: Track) = play(listOf(track))

    override fun selectRadioChip(chip: RadioChip) = notAvailable()

    override fun cycleShuffleMode() = notAvailable()

    override fun reshuffleUpcoming() = notAvailable()

    override fun togglePlayPause() = withPlayer { Util.handlePlayPauseButtonAction(it) }

    override fun next() = withPlayer { it.seekToNextMediaItem() }

    override fun previous() = withPlayer { it.seekToPrevious() }

    override fun seekTo(positionMs: Long) = withPlayer { it.seekTo(positionMs) }

    override fun skipTo(index: Int) = withPlayer {
        if (index !in 0 until it.mediaItemCount) return@withPlayer
        it.seekToDefaultPosition(index)
        it.prepare()
        it.play()
    }

    override fun playNext(track: Track) = insert(track) { it.currentMediaItemIndex + 1 }

    override fun addToQueue(track: Track) = insert(track) { it.mediaItemCount }

    override fun removeAt(index: Int) = withPlayer {
        if (index in 0 until it.mediaItemCount) it.removeMediaItem(index)
    }

    override fun move(from: Int, to: Int) = withPlayer {
        val indices = 0 until it.mediaItemCount
        if (from in indices && to in indices) it.moveMediaItem(from, to)
    }

    override fun cycleRepeatMode() = withPlayer {
        it.repeatMode = when (mutableState.value.repeatMode.next) {
            RepeatMode.OFF -> Player.REPEAT_MODE_OFF
            RepeatMode.ALL -> Player.REPEAT_MODE_ALL
            RepeatMode.ONE -> Player.REPEAT_MODE_ONE
        }
    }

    override fun dismissError() = mutableState.update { it.copy(errorMessage = null) }

    private fun insert(track: Track, index: (Player) -> Int) = withPlayer {
        if (it.mediaItemCount == 0) {
            play(listOf(track))
        } else {
            it.addMediaItem(index(it), QueueItem(track).toMediaItem())
        }
    }

    private fun notAvailable() = showError(R.string.playback_error_not_available)

    private fun showError(message: Int) = mutableState.update { it.copy(errorMessage = context.getString(message)) }

    /** Runs [command] once connected; commands keep their order. */
    private fun withPlayer(command: (MediaController) -> Unit) {
        val pending = connection ?: return showError(R.string.playback_error_service)
        pending.addListener(
            {
                // Disconnected while waiting.
                if (pending !== connection) return@addListener
                val connected = try {
                    pending.get()
                } catch (_: ExecutionException) {
                    connection = null
                    showError(R.string.playback_error_service)
                    return@addListener
                }
                command(connected)
            },
            ContextCompat.getMainExecutor(context),
        )
    }

    private fun refresh(player: Player, queueChanged: Boolean) = mutableState.update { old ->
        val index = player.currentMediaItemIndex.takeIf { player.mediaItemCount > 0 }
        val active = player.playbackState == Player.STATE_BUFFERING || player.playbackState == Player.STATE_READY
        val queue = if (queueChanged) player.queue() else old.queue
        old.copy(
            queue = queue,
            currentIndex = index,
            isPlaying = player.playWhenReady && active,
            isLoading = player.playWhenReady && player.playbackState == Player.STATE_BUFFERING,
            durationMs = player.duration.takeIf { it > 0 } ?: index?.let(queue::getOrNull)?.track?.durationMs ?: 0,
            repeatMode = when (player.repeatMode) {
                Player.REPEAT_MODE_ALL -> RepeatMode.ALL
                Player.REPEAT_MODE_ONE -> RepeatMode.ONE
                else -> RepeatMode.OFF
            },
        )
    }

    private fun Player.queue(): List<QueueItem> = List(mediaItemCount) { getMediaItemAt(it).toQueueItem() }

    private inner class StateListener(private val player: Player) : Player.Listener {
        private var queueChanged = false

        override fun onTimelineChanged(timeline: Timeline, reason: Int) {
            if (reason == Player.TIMELINE_CHANGE_REASON_PLAYLIST_CHANGED) queueChanged = true
        }

        override fun onPlayerErrorChanged(error: PlaybackException?) = when (error?.errorCode) {
            null -> dismissError()
            PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED,
            PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_TIMEOUT,
            -> showError(R.string.playback_error_connection)
            else -> showError(R.string.playback_error_song)
        }

        override fun onEvents(player: Player, events: Player.Events) {
            refresh(this.player, queueChanged)
            queueChanged = false
        }
    }

    private companion object {
        const val POSITION_INTERVAL_MS = 250L
    }
}
