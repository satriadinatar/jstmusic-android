package com.satriadinatar.jstmusic.feature.player

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.satriadinatar.jstmusic.core.model.Lyrics
import com.satriadinatar.jstmusic.core.model.LyricsRepository
import com.satriadinatar.jstmusic.core.model.PlayerController
import com.satriadinatar.jstmusic.core.model.Track
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChangedBy
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.transformLatest
import kotlinx.coroutines.flow.update
import java.io.IOException

sealed interface LyricsUiState {
    data object Loading : LyricsUiState

    data object NotFound : LyricsUiState

    data object Failed : LyricsUiState

    data class Found(val lyrics: Lyrics) : LyricsUiState
}

/** Lyrics of the current song. Nothing is requested until [state] is collected. */
@OptIn(ExperimentalCoroutinesApi::class)
class LyricsViewModel(player: PlayerController, private val repository: LyricsRepository) : ViewModel() {
    private val attempt = MutableStateFlow(0)

    /** The last answer by video id, so reopening the lyrics does not ask again. */
    private var answer: Pair<String, LyricsUiState>? = null

    val state: StateFlow<LyricsUiState> =
        combine(player.state.map { it.currentTrack }.distinctUntilChangedBy { it?.id }, attempt) { track, _ -> track }
            .transformLatest { track ->
                val known = answer?.takeIf { it.first == track?.id }?.second
                when {
                    track == null -> emit(LyricsUiState.NotFound)
                    known != null -> emit(known)
                    else -> {
                        emit(LyricsUiState.Loading)
                        emit(load(track))
                    }
                }
            }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(KEEP_ALIVE_MS), LyricsUiState.Loading)

    fun retry() = attempt.update { it + 1 }

    private suspend fun load(track: Track): LyricsUiState {
        val lyrics = try {
            repository.lyricsFor(track)
        } catch (_: IOException) {
            return LyricsUiState.Failed
        }
        val result = if (lyrics == null || lyrics.lines.isEmpty()) LyricsUiState.NotFound else LyricsUiState.Found(lyrics)
        answer = track.id to result
        return result
    }

    private companion object {
        /** Long enough to survive a rotation. */
        const val KEEP_ALIVE_MS = 5_000L
    }
}
