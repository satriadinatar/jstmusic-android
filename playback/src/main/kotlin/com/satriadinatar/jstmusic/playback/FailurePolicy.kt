package com.satriadinatar.jstmusic.playback

import com.satriadinatar.jstmusic.core.model.MusicException
import java.io.InterruptedIOException
import java.net.SocketException
import java.net.UnknownHostException
import javax.net.ssl.SSLException
import kotlin.math.abs

internal enum class FailureKind {
    /** The server could not be reached. The song itself may be fine. */
    CONNECTION,

    /** YouTube Music refuses to play this song, so asking again is pointless. */
    UNPLAYABLE,

    /** The stream failed, for example because its URL expired. */
    STREAM,
    ;

    companion object {
        fun of(error: Throwable?): FailureKind {
            for (cause in generateSequence(error) { it.cause }.take(MAX_CAUSES)) {
                when (cause) {
                    is MusicException.Unplayable, is MusicException.AuthenticationRequired -> return UNPLAYABLE
                    is MusicException -> return STREAM
                    is UnknownHostException, is SocketException, is InterruptedIOException, is SSLException,
                    -> return CONNECTION
                }
            }
            return STREAM
        }

        private const val MAX_CAUSES = 10
    }
}

/** Chooses how to go on after a song failed. */
internal class FailurePolicy {
    enum class Step {
        /** Load the song again, where it stopped. */
        RECONNECT,

        /** Load it from a fresh URL as a progressive stream, where it stopped. */
        RELOAD,

        /** Stay on the song until the network is back. */
        WAIT,
        SKIP,
        GIVE_UP,
    }

    private var triedId: String? = null
    private var triedAtMs = 0L
    private var skips = 0

    fun onFailure(
        kind: FailureKind,
        itemId: String,
        positionMs: Long,
        isOnline: Boolean,
        repeatsOne: Boolean,
    ): Step {
        // A song that got well past the place of its last failure deserves a new attempt.
        val isRepeated = itemId == triedId && abs(positionMs - triedAtMs) < SAME_PLACE_MS
        if (kind == FailureKind.CONNECTION && (!isOnline || isRepeated)) {
            triedId = null
            return Step.WAIT
        }
        if (kind != FailureKind.UNPLAYABLE && !isRepeated) {
            triedId = itemId
            triedAtMs = positionMs
            return if (kind == FailureKind.CONNECTION) Step.RECONNECT else Step.RELOAD
        }
        triedId = null
        // Failing halfway through is not failing right after the previous song did.
        skips = if (positionMs >= SAME_PLACE_MS) 1 else skips + 1
        if (skips <= MAX_SKIPS && !repeatsOne) return Step.SKIP
        skips = 0
        return Step.GIVE_UP
    }

    fun onSongChanged(wasSkipped: Boolean) {
        triedId = null
        if (!wasSkipped) skips = 0
    }

    private companion object {
        const val SAME_PLACE_MS = 10_000L
        const val MAX_SKIPS = 3
    }
}
