package com.satriadinatar.jstmusic.feature.player

import com.satriadinatar.jstmusic.core.model.LyricLine
import com.satriadinatar.jstmusic.core.model.Lyrics
import com.satriadinatar.jstmusic.core.model.LyricsRepository
import com.satriadinatar.jstmusic.core.model.Track
import com.satriadinatar.jstmusic.core.testing.FakePlayerController
import com.satriadinatar.jstmusic.core.testing.SampleTracks
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.withContext
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import java.io.IOException

@OptIn(ExperimentalCoroutinesApi::class)
class LyricsViewModelTest {
    private val dispatcher = UnconfinedTestDispatcher()
    private val player = FakePlayerController().apply { play(SampleTracks) }
    private val requested = mutableListOf<String>()
    private var answer: suspend (Track) -> Lyrics? = { lyrics(it) }
    private val viewModel by lazy {
        LyricsViewModel(
            player,
            object : LyricsRepository {
                override suspend fun lyricsFor(track: Track): Lyrics? {
                    requested += track.id
                    return answer(track)
                }
            },
        )
    }

    @Before
    fun setUp() = Dispatchers.setMain(dispatcher)

    @After
    fun tearDown() = Dispatchers.resetMain()

    @Test
    fun `asks for lyrics only while they are shown`() = runTest(dispatcher) {
        viewModel
        assertEquals(emptyList<String>(), requested)

        collect()
        assertEquals(LyricsUiState.Found(lyrics(SampleTracks[0])), viewModel.state.value)
    }

    @Test
    fun `follows the song and drops a late answer for the previous one`() = runTest(dispatcher) {
        val slow = CompletableDeferred<Unit>()
        answer = { track ->
            if (track == SampleTracks[0]) withContext(NonCancellable) { slow.await() }
            lyrics(track)
        }
        collect()
        assertEquals(LyricsUiState.Loading, viewModel.state.value)

        player.next()
        slow.complete(Unit)
        assertEquals(LyricsUiState.Found(lyrics(SampleTracks[1])), viewModel.state.value)
    }

    @Test
    fun `other player changes do not ask again`() = runTest(dispatcher) {
        collect()
        player.togglePlayPause()
        player.cycleRepeatMode()
        assertEquals(1, requested.size)
    }

    @Test
    fun `a failure can be retried`() = runTest(dispatcher) {
        answer = { throw IOException("offline") }
        collect()
        assertEquals(LyricsUiState.Failed, viewModel.state.value)

        answer = { null }
        viewModel.retry()
        assertEquals(LyricsUiState.NotFound, viewModel.state.value)
    }

    @Test
    fun `reopening the lyrics uses the earlier answer`() = runTest(dispatcher) {
        val first = backgroundScope.launch(dispatcher) { viewModel.state.collect {} }
        first.cancel()
        advanceTimeBy(60_000)
        collect()

        assertEquals(1, requested.size)
        assertEquals(LyricsUiState.Found(lyrics(SampleTracks[0])), viewModel.state.value)
    }

    private fun TestScope.collect() {
        backgroundScope.launch(dispatcher) { viewModel.state.collect {} }
    }

    private fun lyrics(track: Track) = Lyrics(listOf(LyricLine(0, track.title)), isSynced = true, source = "Test")
}
