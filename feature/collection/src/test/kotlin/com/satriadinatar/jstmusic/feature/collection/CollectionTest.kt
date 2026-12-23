package com.satriadinatar.jstmusic.feature.collection

import com.satriadinatar.jstmusic.core.model.PlayerState
import com.satriadinatar.jstmusic.core.model.SearchHit
import com.satriadinatar.jstmusic.core.model.ShuffleMode
import com.satriadinatar.jstmusic.core.testing.FakeMusicCatalog
import com.satriadinatar.jstmusic.core.testing.FakePlayerController
import com.satriadinatar.jstmusic.core.testing.SampleTracks
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import java.io.IOException
import kotlin.random.Random

@OptIn(ExperimentalCoroutinesApi::class)
class CollectionTest {
    private val catalog = FakeMusicCatalog()
    private val card = SearchHit.Card("VL1", SearchHit.Kind.PLAYLIST, "Mix", "3 songs")

    @Before
    fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @After
    fun tearDown() = Dispatchers.resetMain()

    @Test
    fun `loads the songs when created`() {
        assertEquals(CollectionUiState(SampleTracks), CollectionViewModel(catalog, card).state.value)
    }

    @Test
    fun `reports a failure and recovers`() {
        catalog.failure = IOException("offline")
        val viewModel = CollectionViewModel(catalog, card)
        assertEquals(CollectionUiState(hasFailed = true), viewModel.state.value)

        catalog.failure = null
        viewModel.load()
        assertEquals(CollectionUiState(SampleTracks), viewModel.state.value)
    }

    @Test
    fun `shuffle turns shuffle on and starts on a random song`() {
        val starts = (0 until 50).map { seed ->
            val player = FakePlayerController()
            player.playShuffled(SampleTracks, Random(seed))
            assertEquals(ShuffleMode.SHUFFLE, player.state.value.shuffleMode)
            player.state.value.currentIndex
        }
        assertEquals(SampleTracks.indices.toSet(), starts.toSet())
    }

    @Test
    fun `shuffle works when shuffle was already on`() {
        val player = FakePlayerController(PlayerState(shuffleMode = ShuffleMode.SMART))
        player.playShuffled(SampleTracks)
        assertEquals(ShuffleMode.SHUFFLE, player.state.value.shuffleMode)
    }
}
