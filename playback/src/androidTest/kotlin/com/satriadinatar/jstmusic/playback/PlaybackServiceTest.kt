package com.satriadinatar.jstmusic.playback

import android.os.PowerManager
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.satriadinatar.jstmusic.core.model.MusicException
import com.satriadinatar.jstmusic.core.model.PlayerState
import com.satriadinatar.jstmusic.core.model.RepeatMode
import com.satriadinatar.jstmusic.core.model.ResolvedAudioStream
import com.satriadinatar.jstmusic.core.model.ShuffleMode
import com.satriadinatar.jstmusic.core.model.Track
import com.satriadinatar.jstmusic.core.testing.SampleTracks
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.withTimeoutOrNull
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.net.UnknownHostException
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.atomic.AtomicBoolean

/** Plays real audio through the real service, from files bundled with the test. */
@RunWith(AndroidJUnit4::class)
class PlaybackServiceTest {
    private val application = ApplicationProvider.getApplicationContext<PlaybackTestApplication>()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private val controller = MediaPlayerController(application, scope)

    @Before
    fun connect() {
        application.catalog.songs = SampleTracks
        onMain { controller.connect() }
    }

    @After
    fun disconnect() {
        shell("input keyevent KEYCODE_WAKEUP")
        application.catalog.songs = emptyList()
        if (controller.state.value.isPlaying) onMain { controller.togglePlayPause() }
        await { !it.isPlaying }
        // The next test may get the same service.
        while (controller.state.value.repeatMode != RepeatMode.OFF) {
            val old = controller.state.value.repeatMode
            onMain { controller.cycleRepeatMode() }
            await { it.repeatMode != old }
        }
        // Radio songs requested earlier may still arrive.
        awaitTrue {
            onMain { controller.state.value.queue.indices.reversed().forEach(controller::removeAt) }
            controller.state.value.queue.isEmpty()
        }
        onMain { controller.disconnect() }
        scope.cancel()
    }

    @Test
    fun movesToTheNextSongWithTheScreenOff() {
        application.resolve = { id -> stream(id, hls = "asset:///tone-$id/index.m3u8") }
        onMain { controller.play(listOf(track("a"), track("b"))) }
        await { it.isPlaying && !it.isLoading }

        shell("input keyevent KEYCODE_SLEEP")
        val power = application.getSystemService(PowerManager::class.java)
        awaitTrue { !power.isInteractive }

        await { it.currentTrack?.id == "b" && it.isPlaying && !it.isLoading }
        awaitPosition { it > 2_000 }
        assertFalse(power.isInteractive)
    }

    // Each test uses its own song ids, because the service may outlive a test and caches streams by id.

    @Test
    fun fallsBackToTheProgressiveStream() {
        application.resolve = { id -> stream(id, hls = "asset:///missing.m3u8", progressive = "asset:///tone.m4a") }
        onMain { controller.play(listOf(track("fallback"))) }

        await { it.isPlaying && !it.isLoading && it.errorMessage == null }
        assertEquals("fallback", controller.state.value.currentTrack?.id)
    }

    @Test
    fun givesUpWhenNothingCanBePlayed() {
        application.resolve = { throw MusicException.Unplayable("ERROR", "Gone") }
        onMain { controller.play(listOf(track("broken"))) }

        await { it.errorMessage == application.getString(R.string.playback_error_song) && !it.isPlaying }
    }

    @Test
    fun skipsABrokenSong() {
        application.resolve = { id ->
            if (id == "gone") throw MusicException.Unplayable("ERROR", "Gone") else tone(id)
        }
        onMain { controller.play(listOf(track("gone"), track("fine"))) }

        val state = await { it.currentTrack?.id == "fine" && it.isPlaying && !it.isLoading }
        assertEquals(application.getString(R.string.playback_error_skipped), state.errorMessage)
    }

    @Test
    fun waitsForTheNetworkInsteadOfSkipping() {
        val isReachable = AtomicBoolean(false)
        application.resolve = { id -> if (isReachable.get()) tone(id) else throw UnknownHostException() }
        onMain { controller.play(listOf(track("unreachable"), track("other"))) }
        await { it.errorMessage == application.getString(R.string.playback_error_connection) && !it.isPlaying }
        assertEquals("unreachable", controller.state.value.currentTrack?.id)

        isReachable.set(true)
        val state = await { it.isPlaying && !it.isLoading && it.errorMessage == null }
        assertEquals("unreachable", state.currentTrack?.id)
    }

    @Test
    fun radioFillsTheQueue() {
        application.resolve = ::tone
        application.catalog.songs = radioSongs("radio")
        onMain { controller.playWithRadio(track("seed")) }

        val state = await { it.queue.size == 1 + RADIO_SIZE && it.isPlaying && !it.isLoading }
        assertEquals("seed", state.currentTrack?.id)
    }

    @Test
    fun continuesIntoRadioAfterTheLastSong() {
        application.resolve = ::tone
        application.catalog.songs = radioSongs("after")
        onMain { controller.play(listOf(track("only"))) }

        await { it.currentTrack?.id == "after0" && it.isPlaying && !it.isLoading }
        val history = runBlocking(Dispatchers.Main) { application.playHistory.recentVideoIds() }
        assertTrue("only" in history)
    }

    @Test
    fun nextAfterTheLastSongPlaysRadio() {
        application.resolve = ::tone
        application.catalog.songs = radioSongs("next")
        onMain {
            controller.play(listOf(track("last")))
            controller.next()
        }

        await { it.currentTrack?.id == "next0" && it.isPlaying && !it.isLoading }
    }

    @Test
    fun shuffleDoesNotInterruptTheSong() {
        application.resolve = ::tone
        application.catalog.songs = radioSongs("smart")
        val songs = List(12) { track("shuffle$it") }
        onMain { controller.play(songs, startIndex = 3) }
        await { it.isPlaying && !it.isLoading }
        val before = awaitPosition { it > 500 }

        val seen = CopyOnWriteArrayList<PlayerState>()
        val watch = scope.launch { controller.state.collect(seen::add) }
        onMain { controller.cycleShuffleMode() }
        val shuffled = await { it.shuffleMode == ShuffleMode.SHUFFLE && it.currentIndex == 0 }
        assertEquals(songs.toSet(), shuffled.queue.map { it.track }.toSet())

        onMain { controller.cycleShuffleMode() }
        await { state -> state.shuffleMode == ShuffleMode.SMART && state.queue.any { it.isSmart } }

        onMain { controller.cycleShuffleMode() }
        await { state -> state.shuffleMode == ShuffleMode.OFF && state.queue.map { it.track } == songs }
        awaitPosition { it > before }
        watch.cancel()

        val interruptions = seen.filterNot { it.isPlaying && !it.isLoading && it.currentTrack == songs[3] }
        assertEquals(emptyList<PlayerState>(), interruptions)
    }

    @Test
    fun runsCommandsSentRightAfterConnectInOrder() {
        application.resolve = ::tone
        val songs = List(8) { track("early$it") }
        onMain {
            controller.disconnect()
            controller.connect()
            controller.play(songs)
            controller.cycleShuffleMode()
            controller.addToQueue(track("late"))
            controller.cycleRepeatMode()
        }

        val state = await { it.queue.size == songs.size + 1 && it.isPlaying && it.repeatMode == RepeatMode.ALL }
        assertEquals("late", state.queue.last().track.id)
        assertEquals("early0", state.currentTrack?.id)
        await { it.shuffleMode == ShuffleMode.SHUFFLE }
    }

    private fun radioSongs(prefix: String) = List(RADIO_SIZE) { track("$prefix$it") }

    private suspend fun tone(id: String) = stream(id, hls = "asset:///tone-a/index.m3u8")

    private fun track(id: String) = Track(id = id, title = "Tone $id", artist = "Test")

    private fun stream(id: String, hls: String? = null, progressive: String? = null) =
        ResolvedAudioStream(id, hlsUrl = hls, progressiveUrl = progressive, userAgent = "test")

    private fun await(condition: (PlayerState) -> Boolean): PlayerState = runBlocking {
        withTimeoutOrNull(TIMEOUT_MS) { controller.state.first(condition) }
            ?: throw AssertionError("Timed out at ${controller.positionMs.value} ms in ${controller.state.value}")
    }

    private fun awaitPosition(condition: (Long) -> Boolean): Long =
        runBlocking { withTimeout(TIMEOUT_MS) { controller.positionMs.first(condition) } }

    private fun awaitTrue(condition: () -> Boolean) {
        val deadline = System.nanoTime() + TIMEOUT_MS * 1_000_000
        while (!condition()) {
            check(System.nanoTime() < deadline) { "Timed out" }
            Thread.sleep(50)
        }
    }

    private fun onMain(block: () -> Unit) = runBlocking { withContext(Dispatchers.Main) { block() } }

    private fun shell(command: String) {
        InstrumentationRegistry.getInstrumentation().uiAutomation.executeShellCommand(command).close()
    }

    private companion object {
        const val TIMEOUT_MS = 30_000L
        const val RADIO_SIZE = 8
    }
}
