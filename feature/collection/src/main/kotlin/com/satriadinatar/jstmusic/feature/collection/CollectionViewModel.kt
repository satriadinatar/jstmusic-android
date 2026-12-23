package com.satriadinatar.jstmusic.feature.collection

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.satriadinatar.jstmusic.core.model.MusicCatalog
import com.satriadinatar.jstmusic.core.model.SearchHit
import com.satriadinatar.jstmusic.core.model.Track
import kotlinx.coroutines.Job
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import java.io.IOException

data class CollectionUiState(
    val tracks: List<Track> = emptyList(),
    val isLoading: Boolean = false,
    val hasFailed: Boolean = false,
)

/** Loads the songs of [collection] right away. */
class CollectionViewModel(
    private val catalog: MusicCatalog,
    val collection: SearchHit.Card,
) : ViewModel() {
    private val mutableState = MutableStateFlow(CollectionUiState())
    val state: StateFlow<CollectionUiState> = mutableState
    private var request: Job? = null

    init {
        load()
    }

    fun load() {
        request?.cancel()
        mutableState.value = CollectionUiState(isLoading = true)
        request = viewModelScope.launch {
            mutableState.value = try {
                val tracks = catalog.tracks(collection.browseId)
                ensureActive()
                CollectionUiState(tracks)
            } catch (_: IOException) {
                ensureActive()
                CollectionUiState(hasFailed = true)
            }
        }
    }
}
