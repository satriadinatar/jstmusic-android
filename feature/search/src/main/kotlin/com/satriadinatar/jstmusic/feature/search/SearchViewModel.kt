package com.satriadinatar.jstmusic.feature.search

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.satriadinatar.jstmusic.core.model.MusicCatalog
import com.satriadinatar.jstmusic.core.model.SearchFilter
import com.satriadinatar.jstmusic.core.model.SearchHit
import com.satriadinatar.jstmusic.core.model.SearchOverview
import com.satriadinatar.jstmusic.core.model.SearchSuggestions
import com.satriadinatar.jstmusic.core.model.Track
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.IOException

data class SearchUiState(
    val query: String = "",
    /** The query the results belong to; empty until the first search. */
    val submittedQuery: String = "",
    val filter: SearchFilter = SearchFilter.ALL,
    val isLoading: Boolean = false,
    val hasFailed: Boolean = false,
    /** Results for [SearchFilter.ALL]. */
    val overview: SearchOverview = SearchOverview(),
    /** Results for every other filter. */
    val hits: List<SearchHit> = emptyList(),
    /** Where the next page of [hits] starts, or null at the end. */
    val continuation: String? = null,
    val isLoadingMore: Boolean = false,
    val hasMoreFailed: Boolean = false,
    val suggestions: SearchSuggestions = SearchSuggestions(),
) {
    /** The user is typing something other than what the results are for. */
    val isSuggesting: Boolean get() = query.isNotBlank() && query.trim() != submittedQuery

    val isEmpty: Boolean get() = if (filter == SearchFilter.ALL) overview.isEmpty else hits.isEmpty()
}

class SearchViewModel(private val catalog: MusicCatalog) : ViewModel() {
    private val mutableState = MutableStateFlow(SearchUiState())
    val state: StateFlow<SearchUiState> = mutableState

    private var suggesting: Job? = null
    private var request: Job? = null

    /** Results already loaded for the submitted query, so going back to a filter is instant. */
    private val loaded = mutableMapOf<SearchFilter, SearchUiState>()

    fun setQuery(query: String) {
        if (query == state.value.query) return
        suggesting?.cancel()
        if (query.isBlank()) {
            request?.cancel()
            loaded.clear()
            mutableState.value = SearchUiState(query = query)
            return
        }
        mutableState.update { it.copy(query = query) }
        if (state.value.isSuggesting) suggest(query.trim())
    }

    fun search(query: String = state.value.query) {
        val submitted = query.trim()
        if (submitted.isEmpty()) return
        suggesting?.cancel()
        loaded.clear()
        mutableState.update {
            it.copy(query = query, submittedQuery = submitted, suggestions = SearchSuggestions())
        }
        load(state.value.filter)
    }

    fun selectFilter(filter: SearchFilter) {
        val old = state.value
        if (filter == old.filter) return
        if (!old.isLoading && !old.hasFailed) loaded[old.filter] = old.copy(isLoadingMore = false)
        val known = loaded[filter]
        if (known == null) {
            load(filter)
        } else {
            request?.cancel()
            mutableState.value = known.copy(query = old.query, suggestions = old.suggestions)
        }
    }

    fun retry() = load(state.value.filter)

    fun loadMore() {
        val old = state.value
        val continuation = old.continuation ?: return
        if (old.isLoading || old.isLoadingMore) return
        mutableState.update { it.copy(isLoadingMore = true, hasMoreFailed = false) }
        request = viewModelScope.launch {
            try {
                val page = catalog.search(old.submittedQuery, old.filter, continuation)
                ensureActive()
                mutableState.update {
                    it.copy(
                        hits = (it.hits + page.hits).distinctBy(SearchHit::id),
                        // The same token again would load the same page forever.
                        continuation = page.continuation.takeIf { next -> next != continuation },
                        isLoadingMore = false,
                    )
                }
            } catch (_: IOException) {
                ensureActive()
                mutableState.update { it.copy(isLoadingMore = false, hasMoreFailed = true) }
            }
        }
    }

    private fun load(filter: SearchFilter) {
        request?.cancel()
        val query = state.value.submittedQuery
        mutableState.update {
            SearchUiState(
                query = it.query,
                submittedQuery = query,
                filter = filter,
                isLoading = true,
                suggestions = it.suggestions,
            )
        }
        request = viewModelScope.launch {
            // A cancelled request can still fail or return; ensureActive keeps it away from newer results.
            try {
                if (filter == SearchFilter.ALL) {
                    val overview = catalog.searchOverview(query).withoutDuplicates()
                    ensureActive()
                    mutableState.update { it.copy(isLoading = false, overview = overview) }
                } else {
                    val page = catalog.search(query, filter)
                    ensureActive()
                    mutableState.update {
                        it.copy(
                            isLoading = false,
                            hits = page.hits.distinctBy(SearchHit::id),
                            continuation = page.continuation,
                        )
                    }
                }
            } catch (_: IOException) {
                ensureActive()
                mutableState.update { it.copy(isLoading = false, hasFailed = true) }
            }
        }
    }

    private fun suggest(input: String) {
        suggesting = viewModelScope.launch {
            delay(SUGGESTION_DELAY_MS)
            val found = try {
                catalog.suggestions(input)
            } catch (_: IOException) {
                // Suggestions are a convenience; the screen still offers to search for the typed text.
                SearchSuggestions()
            }
            ensureActive()
            mutableState.update {
                it.copy(
                    suggestions = SearchSuggestions(
                        queries = found.queries.distinctBy { query -> query.text },
                        hits = found.hits.distinctBy(SearchHit::id),
                    ),
                )
            }
        }
    }

    // Lists use the ids as keys, which must be unique.
    private fun SearchOverview.withoutDuplicates() = copy(
        songs = songs.distinctBy(Track::id),
        artists = artists.distinctBy(SearchHit::id),
        albums = albums.distinctBy(SearchHit::id),
        playlists = playlists.distinctBy(SearchHit::id),
    )

    private companion object {
        const val SUGGESTION_DELAY_MS = 250L
    }
}
