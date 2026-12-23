package com.satriadinatar.jstmusic.playback

import com.satriadinatar.jstmusic.core.model.MusicException
import com.satriadinatar.jstmusic.playback.FailurePolicy.Step
import org.junit.Assert.assertEquals
import org.junit.Test
import java.io.IOException
import java.net.ConnectException
import java.net.SocketTimeoutException
import java.net.UnknownHostException

class FailurePolicyTest {
    private val policy = FailurePolicy()

    @Test
    fun `a broken stream is reloaded once, then skipped`() {
        assertEquals(Step.RELOAD, fail("a"))
        assertEquals(Step.SKIP, fail("a"))
    }

    @Test
    fun `a URL that expires again later is reloaded again`() {
        assertEquals(Step.RELOAD, fail("a", positionMs = 30_000))
        assertEquals(Step.RELOAD, fail("a", positionMs = 90_000))
        assertEquals(Step.SKIP, fail("a", positionMs = 91_000))
    }

    @Test
    fun `a refused song is skipped at once`() {
        assertEquals(Step.SKIP, fail("a", FailureKind.UNPLAYABLE))
    }

    @Test
    fun `gives up after skipping three songs in a row`() {
        repeat(3) {
            assertEquals(Step.SKIP, fail("$it", FailureKind.UNPLAYABLE))
            policy.onSongChanged(wasSkipped = true)
        }
        assertEquals(Step.GIVE_UP, fail("last", FailureKind.UNPLAYABLE))
        // Pressing play again starts a new count.
        assertEquals(Step.SKIP, fail("last", FailureKind.UNPLAYABLE))
    }

    @Test
    fun `a song that played ends the row of failures`() {
        repeat(10) {
            assertEquals(Step.SKIP, fail("$it", FailureKind.UNPLAYABLE))
            policy.onSongChanged(wasSkipped = true)
            policy.onSongChanged(wasSkipped = false)
        }
    }

    @Test
    fun `repeat one never moves to another song`() {
        assertEquals(Step.GIVE_UP, fail("a", FailureKind.UNPLAYABLE, repeatsOne = true))
    }

    @Test
    fun `offline waits and never skips`() {
        repeat(10) { assertEquals(Step.WAIT, fail("a", FailureKind.CONNECTION, isOnline = false)) }
    }

    @Test
    fun `an unreachable server is tried again before waiting`() {
        assertEquals(Step.RECONNECT, fail("a", FailureKind.CONNECTION))
        assertEquals(Step.WAIT, fail("a", FailureKind.CONNECTION))
    }

    @Test
    fun `a URL that expired while waiting is still reloaded`() {
        assertEquals(Step.WAIT, fail("a", FailureKind.CONNECTION, isOnline = false))
        assertEquals(Step.RELOAD, fail("a"))
    }

    @Test
    fun `failures are told apart by their cause`() {
        assertEquals(FailureKind.CONNECTION, FailureKind.of(IOException(UnknownHostException())))
        assertEquals(FailureKind.CONNECTION, FailureKind.of(ConnectException()))
        assertEquals(FailureKind.CONNECTION, FailureKind.of(SocketTimeoutException()))
        assertEquals(FailureKind.UNPLAYABLE, FailureKind.of(IOException(MusicException.Unplayable("ERROR", ""))))
        assertEquals(FailureKind.STREAM, FailureKind.of(MusicException.NoPlayableStream()))
        assertEquals(FailureKind.STREAM, FailureKind.of(MusicException.Http(500)))
        assertEquals(FailureKind.STREAM, FailureKind.of(null))
    }

    private fun fail(
        itemId: String,
        kind: FailureKind = FailureKind.STREAM,
        positionMs: Long = 0,
        isOnline: Boolean = true,
        repeatsOne: Boolean = false,
    ) = policy.onFailure(kind, itemId, positionMs, isOnline, repeatsOne)
}
