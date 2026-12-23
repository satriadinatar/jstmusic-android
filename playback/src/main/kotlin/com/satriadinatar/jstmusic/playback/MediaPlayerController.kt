package com.satriadinatar.jstmusic.playback

import android.content.ComponentName
import android.content.Context
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import androidx.annotation.OptIn
import androidx.annotation.StringRes
import androidx.media3.common.Player
import androidx.media3.common.Timeline
import androidx.media3.common.util.UnstableApi
import androidx.media3.common.util.Util
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.google.common.util.concurrent.ListenableFuture
import com.google.common.util.concurrent.MoreExecutors
import com.satriadinatar.jstmusic.core.model.PlayerController
import com.satriadinatar.jstmusic.core.model.PlayerState
import com.satriadinatar.jstmusic.core.model.QueueItem
import com.satriadinatar.jstmusic.core.model.RadioChip
import com.satriadinatar.jstmusic.core.model.Track
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import java.util.concurrent.ExecutionException
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/**
 * The UI's side of [PlaybackService]. Holds a connection only between [connect] and [disconnect],
 * so the service can stop once the app is closed and nothing plays.
 *
 * [scope] must run on the main thread.
 */
@OptIn(UnstableApi::class)
class MediaPlayerController(private val context: Context, private val scope: CoroutineScope) : PlayerController {
    private class Connection(
        val future: ListenableFuture<MediaController>,
        val commands: Channel<suspend (MediaController) -> Unit>,
        val job: Job,
    )

    private var isWanted = false
    private var connection: Connection? = null
    private var player: MediaController? = null
    private var noticeId: String? = null
    private val mutableState = MutableStateFlow(PlayerState())

    override val state: StateFlow<PlayerState> = mutableState

    override val positionMs: StateFlow<Long> = flow {
        while (true) {
            emit(player?.currentPosition ?: 0)
            delay(POSITION_INTERVAL_MS)
        }
    }.stateIn(scope, SharingStarted.WhileSubscribed(), 0)

    fun connect() {
        isWanted = true
        if (connection == null) connection = openConnection()
    }

    fun disconnect() {
        isWanted = false
        closeConnection()
    }

    private fun openConnection(): Connection {
        val token = SessionToken(context, ComponentName(context, PlaybackService::class.java))
        val future = MediaController.Builder(context, token).setListener(SessionListener()).buildAsync()
        // Commands wait here for the connection, and keep their order.
        val commands = Channel<suspend (MediaController) -> Unit>(Channel.UNLIMITED)
        val job = scope.launch {
            val connected = try {
                future.await()
            } catch (_: ExecutionException) {
                closeConnection()
                showError(R.string.playback_error_service)
                return@launch
            }
            player = connected
            connected.addListener(StateListener(connected))
            refresh(connected, queueChanged = true)
            refresh(connected.sessionExtras.toEngineState())
            for (command in commands) command(connected)
        }
        return Connection(future, commands, job)
    }

    private fun closeConnection() {
        val closing = connection ?: return
        connection = null
        player = null
        closing.job.cancel()
        MediaController.releaseFuture(closing.future)
    }

    override fun play(tracks: List<Track>, startIndex: Int) {
        if (tracks.isEmpty()) return
        send {
            val items = tracks.map { track -> QueueItem(track).toMediaItem() }
            it.setMediaItems(items, startIndex.coerceIn(items.indices), 0)
            it.prepare()
            it.play()
        }
    }

    override fun playWithRadio(track: Track) = request(SessionAction.PLAY_WITH_RADIO, track.toBundle())

    override fun selectRadioChip(chip: RadioChip) = request(SessionAction.SELECT_RADIO_CHIP, chip.toBundle())

    override fun cycleShuffleMode() = request(SessionAction.CYCLE_SHUFFLE_MODE)

    override fun reshuffleUpcoming() = request(SessionAction.RESHUFFLE_UPCOMING)

    override fun togglePlayPause() = send { Util.handlePlayPauseButtonAction(it) }

    override fun next() = send { it.seekToNextMediaItem() }

    override fun previous() = send { it.seekToPrevious() }

    override fun seekTo(positionMs: Long) = send { it.seekTo(positionMs) }

    override fun skipTo(index: Int) = send {
        if (index !in 0 until it.mediaItemCount) return@send
        it.seekToDefaultPosition(index)
        it.prepare()
        it.play()
    }

    override fun playNext(track: Track) = insert(track) { it.currentMediaItemIndex + 1 }

    override fun addToQueue(track: Track) = insert(track) { it.mediaItemCount }

    override fun removeAt(index: Int) = send {
        if (index in 0 until it.mediaItemCount) it.removeMediaItem(index)
    }

    override fun move(from: Int, to: Int) = send {
        val indices = 0 until it.mediaItemCount
        if (from in indices && to in indices) it.moveMediaItem(from, to)
    }

    override fun cycleRepeatMode() = send { it.repeatMode = it.repeatMode.toRepeatMode().next.toPlayerMode() }

    override fun dismissError() = mutableState.update { it.copy(errorMessage = null) }

    private fun insert(track: Track, index: (Player) -> Int) = send {
        val wasEmpty = it.mediaItemCount == 0
        it.addMediaItem(index(it).coerceAtMost(it.mediaItemCount), QueueItem(track).toMediaItem())
        if (wasEmpty) {
            it.prepare()
            it.play()
        }
    }

    private fun request(action: SessionAction, args: Bundle = Bundle.EMPTY) = send {
        // Media3 sends player commands from a message to the main thread, but custom ones at once.
        // Letting the earlier commands go first keeps the order the user gave them in.
        awaitPostedMessages()
        it.sendCustomCommand(action.command, args)
    }

    private fun send(command: suspend (MediaController) -> Unit) {
        // The service may have gone away in the meantime.
        if (isWanted) connect()
        val open = connection ?: return showError(R.string.playback_error_service)
        open.commands.trySend(command)
    }

    private fun showError(@StringRes message: Int) =
        mutableState.update { it.copy(errorMessage = context.getString(message)) }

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
            repeatMode = player.repeatMode.toRepeatMode(),
        )
    }

    private fun refresh(engine: EngineState) {
        mutableState.update { it.copy(shuffleMode = engine.shuffleMode, radioChips = engine.radioChips) }
        val notice = engine.notice
        when {
            notice?.id == noticeId -> return
            // No longer true, for example because the network is back.
            notice == null -> dismissError()
            else -> showError(notice.kind.text)
        }
        noticeId = notice?.id
    }

    private fun Player.queue(): List<QueueItem> = List(mediaItemCount) { getMediaItemAt(it).toQueueItem() }

    private inner class SessionListener : MediaController.Listener {
        override fun onExtrasChanged(controller: MediaController, extras: Bundle) = refresh(extras.toEngineState())

        override fun onDisconnected(controller: MediaController) {
            if (controller === player) closeConnection()
        }
    }

    private inner class StateListener(private val player: Player) : Player.Listener {
        private var queueChanged = false

        override fun onTimelineChanged(timeline: Timeline, reason: Int) {
            // Whatever the reason: the session merges updates and passes on only the last one's reason.
            queueChanged = true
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

private val Notice.Kind.text: Int
    @StringRes get() = when (this) {
        Notice.Kind.NO_CONNECTION -> R.string.playback_error_connection
        Notice.Kind.SONG_FAILED -> R.string.playback_error_song
        Notice.Kind.SONG_SKIPPED -> R.string.playback_error_skipped
        Notice.Kind.RADIO_FAILED -> R.string.playback_error_radio
        Notice.Kind.NO_MORE_SONGS -> R.string.playback_error_no_more_songs
        Notice.Kind.SMART_FAILED -> R.string.playback_error_smart
        Notice.Kind.NO_SUGGESTIONS -> R.string.playback_error_no_suggestions
    }

/**
 * Returns after the messages already posted to the main thread. `yield()` does not do this: its
 * asynchronous message overtakes the others while a frame is pending.
 */
private suspend fun awaitPostedMessages() = suspendCancellableCoroutine { continuation ->
    Handler(Looper.getMainLooper()).post { continuation.resume(Unit) }
}

private suspend fun <T> ListenableFuture<T>.await(): T = suspendCancellableCoroutine { continuation ->
    addListener(
        {
            try {
                continuation.resume(get())
            } catch (e: ExecutionException) {
                continuation.resumeWithException(e)
            } catch (e: CancellationException) {
                continuation.cancel(e)
            }
        },
        MoreExecutors.directExecutor(),
    )
}
