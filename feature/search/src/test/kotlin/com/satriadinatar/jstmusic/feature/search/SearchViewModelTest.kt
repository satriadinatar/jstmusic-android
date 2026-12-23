package com.satriadinatar.jstmusic.feature.search

import com.satriadinatar.jstmusic.core.testing.FakeMusicCatalog
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.IOException

@OptIn(ExperimentalCoroutinesApi::class)
class SearchViewModelTest {
    private val catalog = FakeMusicCatalog()
    private val viewModel by lazy { SearchViewModel(catalog) }

    @Before
    fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @After
    fun tearDown() = Dispatchers.resetMain()

    @Test
    fun `shows the songs that match`() {
        viewModel.setQuery(" queen ")
        viewModel.search()

        assertEquals(listOf("Bohemian Rhapsody"), viewModel.state.value.overview.songs.map { it.title })
        assertFalse(viewModel.state.value.isLoading)
    }

    @Test
    fun `reports a failure and recovers`() {
        catalog.failure = IOException("offline")
        viewModel.setQuery("queen")
        viewModel.search()
        assertTrue(viewModel.state.value.hasFailed)

        catalog.failure = null
        viewModel.search()
        assertFalse(viewModel.state.value.hasFailed)
        assertEquals(1, viewModel.state.value.overview.songs.size)
    }
}
