package com.satriadinatar.jstmusic.playback

import android.os.PowerManager
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.satriadinatar.jstmusic.core.model.MusicException
import com.satriadinatar.jstmusic.core.model.PlayerState
import com.satriadinatar.jstmusic.core.model.ResolvedAudioStream
import com.satriadinatar.jstmusic.core.model.Track
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/** Plays real audio through the real service, from files bundled with the test. */
@RunWith(AndroidJUnit4::class)
class PlaybackServiceTest {
    private val application = ApplicationProvider.getApplicationContext<PlaybackTestApplication>()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private val controller = MediaPlayerController(application, scope)

    @Before
    fun connect() = onMain { controller.connect() }

    @After
    fun disconnect() {
        shell("input keyevent KEYCODE_WAKEUP")
        onMain {
            controller.state.value.queue.indices.reversed().forEach(controller::removeAt)
        }
        InstrumentationRegistry.getInstrumentation().waitForIdleSync()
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
        runBlocking { withTimeout(TIMEOUT_MS) { controller.positionMs.first { it > 2_000 } } }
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
    fun reportsASongThatCannotBePlayed() {
        application.resolve = { throw MusicException.Unplayable("ERROR", "Gone") }
        onMain { controller.play(listOf(track("broken"))) }

        val state = await { it.errorMessage != null && !it.isPlaying }
        assertEquals(application.getString(R.string.playback_error_song), state.errorMessage)
    }

    private fun track(id: String) = Track(id = id, title = "Tone $id", artist = "Test")

    private fun stream(id: String, hls: String? = null, progressive: String? = null) =
        ResolvedAudioStream(id, hlsUrl = hls, progressiveUrl = progressive, userAgent = "test")

    private fun await(condition: (PlayerState) -> Boolean): PlayerState =
        runBlocking { withTimeout(TIMEOUT_MS) { controller.state.first(condition) } }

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
    }
}
