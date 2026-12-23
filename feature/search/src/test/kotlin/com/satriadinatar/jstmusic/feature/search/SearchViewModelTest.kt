package com.satriadinatar.jstmusic.feature.search

import com.satriadinatar.jstmusic.core.model.MusicCatalog
import com.satriadinatar.jstmusic.core.model.SearchFilter
import com.satriadinatar.jstmusic.core.model.SearchHit
import com.satriadinatar.jstmusic.core.model.SearchOverview
import com.satriadinatar.jstmusic.core.model.SearchPage
import com.satriadinatar.jstmusic.core.model.SearchSuggestion
import com.satriadinatar.jstmusic.core.model.SearchSuggestions
import com.satriadinatar.jstmusic.core.model.Track
import com.satriadinatar.jstmusic.core.testing.FakeMusicCatalog
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.withContext
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.IOException

@OptIn(ExperimentalCoroutinesApi::class)
class SearchViewModelTest {
    private val dispatcher = UnconfinedTestDispatcher()
    private val offline = FakeMusicCatalog()
    private val catalog = ScriptedCatalog(offline)
    private val viewModel by lazy { SearchViewModel(catalog) }
    private val state get() = viewModel.state.value

    @Before
    fun setUp() = Dispatchers.setMain(dispatcher)

    @After
    fun tearDown() = Dispatchers.resetMain()

    @Test
    fun `shows the songs that match`() {
        viewModel.setQuery(" queen ")
        viewModel.search()

        assertEquals(listOf("Bohemian Rhapsody"), state.overview.songs.map { it.title })
        assertFalse(state.isLoading)
        assertFalse(state.isSuggesting)
    }

    @Test
    fun `reports a failure and recovers`() {
        offline.failure = IOException("offline")
        viewModel.search("queen")
        assertTrue(state.hasFailed)

        offline.failure = null
        viewModel.retry()
        assertFalse(state.hasFailed)
        assertEquals(1, state.overview.songs.size)
    }

    @Test
    fun `asks for suggestions only after typing pauses`() = runTest(dispatcher) {
        viewModel.setQuery("q")
        advanceTimeBy(200)
        viewModel.setQuery("qu")
        advanceTimeBy(249)
        assertEquals(emptyList<String>(), catalog.suggested)

        advanceTimeBy(2)
        assertEquals(listOf("qu"), catalog.suggested)
        assertEquals(listOf("qu"), state.suggestions.queries.map { it.text })
    }

    @Test
    fun `ignores suggestions that arrive after newer ones`() = runTest(dispatcher) {
        val slow = CompletableDeferred<Unit>()
        catalog.beforeSuggestions = { if (it == "old") withContext(NonCancellable) { slow.await() } }
        viewModel.setQuery("old")
        advanceTimeBy(300)
        viewModel.setQuery("new")
        advanceTimeBy(300)
        slow.complete(Unit)

        assertEquals(listOf("new"), state.suggestions.queries.map { it.text })
    }

    @Test
    fun `searching cancels pending suggestions`() = runTest(dispatcher) {
        viewModel.setQuery("queen")
        viewModel.search()
        advanceTimeBy(1_000)

        assertEquals(emptyList<String>(), catalog.suggested)
    }

    @Test
    fun `a slow old search does not replace a newer one`() {
        val slow = CompletableDeferred<Unit>()
        catalog.beforeOverview = { if (it == "queen") withContext(NonCancellable) { slow.await() } }
        viewModel.search("queen")
        viewModel.search("a-ha")
        slow.complete(Unit)

        assertEquals(listOf("Take On Me"), state.overview.songs.map { it.title })
    }

    @Test
    fun `an old search that fails late shows no error`() {
        val slow = CompletableDeferred<Unit>()
        catalog.beforeOverview = {
            if (it == "queen") {
                withContext(NonCancellable) { slow.await() }
                throw IOException("Canceled")
            }
        }
        viewModel.search("queen")
        viewModel.search("a-ha")
        slow.complete(Unit)

        assertFalse(state.hasFailed)
    }

    @Test
    fun `adds pages without repeating songs`() {
        catalog.pages = mapOf(
            null to SearchPage(songs("a", "b", "b"), "2"),
            "2" to SearchPage(songs("b", "c"), "3"),
            "3" to SearchPage(songs("d")),
        )
        viewModel.search("x")
        viewModel.selectFilter(SearchFilter.SONGS)
        assertEquals(listOf("a", "b"), state.hits.map { it.id })

        viewModel.loadMore()
        assertEquals(listOf("a", "b", "c"), state.hits.map { it.id })

        viewModel.loadMore()
        viewModel.loadMore()
        assertEquals(listOf("a", "b", "c", "d"), state.hits.map { it.id })
        assertNull(state.continuation)
        assertEquals(3, catalog.pageRequests)
    }

    @Test
    fun `stops when the server repeats a page token`() {
        catalog.pages = mapOf(null to SearchPage(songs("a"), "2"), "2" to SearchPage(songs("a"), "2"))
        viewModel.search("x")
        viewModel.selectFilter(SearchFilter.SONGS)
        viewModel.loadMore()

        assertNull(state.continuation)
    }

    @Test
    fun `a failed page keeps the results and can be retried`() {
        catalog.pages = mapOf(null to SearchPage(songs("a"), "2"), "2" to SearchPage(songs("b")))
        viewModel.search("x")
        viewModel.selectFilter(SearchFilter.SONGS)

        catalog.pageFailure = IOException("offline")
        viewModel.loadMore()
        assertTrue(state.hasMoreFailed)
        assertEquals(listOf("a"), state.hits.map { it.id })

        catalog.pageFailure = null
        viewModel.loadMore()
        assertFalse(state.hasMoreFailed)
        assertEquals(listOf("a", "b"), state.hits.map { it.id })
    }

    @Test
    fun `going back to a filter does not load it again`() {
        catalog.pages = mapOf(null to SearchPage(songs("a")))
        viewModel.search("queen")
        viewModel.selectFilter(SearchFilter.SONGS)
        viewModel.selectFilter(SearchFilter.ALL)
        viewModel.selectFilter(SearchFilter.SONGS)

        assertEquals(1, catalog.pageRequests)
        assertEquals(listOf("a"), state.hits.map { it.id })
    }

    @Test
    fun `leaving a filter while a page loads allows loading that page later`() {
        val slow = CompletableDeferred<Unit>()
        catalog.pages = mapOf(null to SearchPage(songs("a"), "2"), "2" to SearchPage(songs("b")))
        viewModel.search("queen")
        viewModel.selectFilter(SearchFilter.SONGS)
        catalog.beforePage = { slow.await() }
        viewModel.loadMore()
        viewModel.selectFilter(SearchFilter.ALL)
        viewModel.selectFilter(SearchFilter.SONGS)
        catalog.beforePage = {}
        viewModel.loadMore()

        assertEquals(listOf("a", "b"), state.hits.map { it.id })
    }

    @Test
    fun `clearing the text clears the results`() {
        viewModel.search("queen")
        viewModel.setQuery("")

        assertEquals(SearchUiState(), state)
    }

    private fun songs(vararg ids: String) = ids.map { SearchHit.Song(Track(it, "Song $it", "Artist")) }
}

private class ScriptedCatalog(private val offline: FakeMusicCatalog) : MusicCatalog by offline {
    val suggested = mutableListOf<String>()
    var pageRequests = 0
    var pages = emptyMap<String?, SearchPage>()
    var pageFailure: IOException? = null
    var beforeSuggestions: suspend (String) -> Unit = {}
    var beforeOverview: suspend (String) -> Unit = {}
    var beforePage: suspend () -> Unit = {}

    override suspend fun suggestions(input: String): SearchSuggestions {
        suggested += input
        beforeSuggestions(input)
        return SearchSuggestions(listOf(SearchSuggestion(input), SearchSuggestion(input)))
    }

    override suspend fun searchOverview(query: String): SearchOverview {
        beforeOverview(query)
        return offline.searchOverview(query)
    }

    override suspend fun search(query: String, filter: SearchFilter, continuation: String?): SearchPage {
        pageRequests++
        beforePage()
        pageFailure?.let { throw it }
        return pages.getValue(continuation)
    }
}
