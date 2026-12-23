package com.satriadinatar.jstmusic.playback

import android.os.SystemClock
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.HttpDataSource
import androidx.media3.exoplayer.upstream.DefaultLoadErrorHandlingPolicy
import androidx.media3.exoplayer.upstream.LoadErrorHandlingPolicy.LoadErrorInfo
import com.satriadinatar.jstmusic.core.model.MusicException
import com.satriadinatar.jstmusic.playback.FailurePolicy.Step
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** Keeps music going when a song fails to load, following [FailurePolicy]. */
@OptIn(UnstableApi::class)
internal class PlaybackRecovery(
    private val player: Player,
    private val streams: ResolvingStreams,
    private val engine: QueueEngine,
    private val scope: CoroutineScope,
    private val isOnline: () -> Boolean,
    private val isOtherAudioPlaying: () -> Boolean,
) : Player.Listener {
    private val policy = FailurePolicy()
    private var isSkipping = false
    private var reloadedId: String? = null
    private var retryJob: Job? = null
    private var retries = 0
    private var waitingSince = 0L

    /** Stopped only for lack of a network, and going on by itself if there soon is one. */
    var isWaiting = false
        private set

    override fun onPlayerError(error: PlaybackException) {
        val item = player.currentMediaItem ?: return
        val step = policy.onFailure(
            kind = error.kind(),
            itemId = item.mediaId,
            positionMs = player.currentPosition,
            isOnline = isOnline(),
            repeatsOne = player.repeatMode == Player.REPEAT_MODE_ONE,
        )
        when (step) {
            Step.RECONNECT -> player.prepare()
            Step.RELOAD -> reload(item)
            Step.WAIT -> waitForNetwork()
            Step.SKIP -> {
                isSkipping = true
                engine.show(Notice.Kind.SONG_SKIPPED)
                engine.next(otherwise = Notice.Kind.SONG_FAILED, onNothing = { isSkipping = false })
            }
            Step.GIVE_UP -> engine.show(Notice.Kind.SONG_FAILED)
        }
    }

    override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
        // reload() replaces the row by itself.
        if (reason == Player.MEDIA_ITEM_TRANSITION_REASON_PLAYLIST_CHANGED && mediaItem?.mediaId == reloadedId) return
        reloadedId = null
        policy.onSongChanged(wasSkipped = isSkipping)
        isSkipping = false
    }

    override fun onPlaybackStateChanged(playbackState: Int) {
        if (playbackState == Player.STATE_IDLE) return
        isWaiting = false
        retryJob?.cancel()
    }

    override fun onIsPlayingChanged(isPlaying: Boolean) {
        if (isPlaying) retries = 0
    }

    fun onNetworkAvailable() {
        retries = 0
        // Both the wait and an empty queue that wants radio songs would start music now.
        if (player.playbackState == Player.STATE_IDLE || player.playbackState == Player.STATE_ENDED) goOnOrGiveUp()
    }

    /** Without audio focus the player is not told that the user has moved on to another app. */
    private fun goOnOrGiveUp() {
        val isTooLate = isWaiting && SystemClock.elapsedRealtime() - waitingSince > MAX_WAIT_MS
        if (isTooLate || isOtherAudioPlaying()) {
            isWaiting = false
            player.pause()
        } else if (isWaiting) {
            player.recoverFromIdle()
        }
    }

    private fun reload(item: MediaItem) {
        streams.forget(item.toQueueItem().track.id)
        reloadedId = item.mediaId
        val index = player.currentMediaItemIndex
        val position = player.currentPosition
        player.replaceMediaItem(index, item.withFormat(StreamFormat.PROGRESSIVE))
        // Replacing the current item starts it over.
        player.seekTo(index, position)
        player.prepare()
    }

    private fun waitForNetwork() {
        if (retries == 0) waitingSince = SystemClock.elapsedRealtime()
        isWaiting = true
        // Automatic retries must not bring back a message the user has dismissed.
        if (retries == 0) engine.show(Notice.Kind.NO_CONNECTION)
        // The system may take a while to notice a dead network, or never report a change.
        if (!isOnline() || retries >= MAX_RETRIES) return
        retries++
        retryJob = scope.launch {
            delay(RETRY_DELAY_MS * retries)
            goOnOrGiveUp()
        }
    }

    private fun PlaybackException.kind(): FailureKind = when (errorCode) {
        PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED,
        PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_TIMEOUT,
        -> FailureKind.CONNECTION
        else -> FailureKind.of(cause)
    }

    private companion object {
        const val RETRY_DELAY_MS = 5_000L
        const val MAX_RETRIES = 5

        /** Music that starts by itself later than this is a surprise. */
        const val MAX_WAIT_MS = 10 * 60_000L
    }
}

/** Hands failures that another request to the same URL cannot fix to [PlaybackRecovery] at once. */
@OptIn(UnstableApi::class)
internal class StreamErrorPolicy : DefaultLoadErrorHandlingPolicy() {
    override fun getRetryDelayMsFor(loadErrorInfo: LoadErrorInfo): Long {
        val error = loadErrorInfo.exception
        val isFinal = FailureKind.of(error) == FailureKind.UNPLAYABLE ||
            error is MusicException.NoPlayableStream ||
            (error as? HttpDataSource.InvalidResponseCodeException)?.responseCode in REFUSED
        return if (isFinal) C.TIME_UNSET else super.getRetryDelayMsFor(loadErrorInfo)
    }

    private companion object {
        /** What YouTube answers to an expired or revoked URL. */
        val REFUSED = setOf(403, 404, 410)
    }
}
