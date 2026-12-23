package com.satriadinatar.jstmusic.feature.search

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.satriadinatar.jstmusic.core.model.MusicCatalog
import com.satriadinatar.jstmusic.core.model.SearchOverview
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.IOException

data class SearchUiState(
    val query: String = "",
    val isLoading: Boolean = false,
    val hasFailed: Boolean = false,
    val overview: SearchOverview = SearchOverview(),
)

class SearchViewModel(private val catalog: MusicCatalog) : ViewModel() {
    private val mutableState = MutableStateFlow(SearchUiState())
    val state: StateFlow<SearchUiState> = mutableState
    private var request: Job? = null

    fun setQuery(query: String) = mutableState.update { it.copy(query = query) }

    fun search() {
        val query = state.value.query.trim()
        if (query.isEmpty()) return
        request?.cancel()
        mutableState.update { it.copy(isLoading = true, hasFailed = false) }
        request = viewModelScope.launch {
            try {
                val overview = catalog.searchOverview(query)
                mutableState.update { it.copy(isLoading = false, overview = overview) }
            } catch (_: IOException) {
                mutableState.update { it.copy(isLoading = false, hasFailed = true) }
            }
        }
    }
}
