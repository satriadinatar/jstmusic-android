package com.satriadinatar.jstmusic.core.testing

import com.satriadinatar.jstmusic.core.model.MusicCatalog
import com.satriadinatar.jstmusic.core.model.RadioChip
import com.satriadinatar.jstmusic.core.model.RadioPage
import com.satriadinatar.jstmusic.core.model.SearchFilter
import com.satriadinatar.jstmusic.core.model.SearchHit
import com.satriadinatar.jstmusic.core.model.SearchOverview
import com.satriadinatar.jstmusic.core.model.SearchPage
import com.satriadinatar.jstmusic.core.model.SearchSuggestion
import com.satriadinatar.jstmusic.core.model.SearchSuggestions
import com.satriadinatar.jstmusic.core.model.Track
import java.io.IOException

/** An offline catalog. Every search matches [songs] by substring; set [failure] to make calls throw. */
class FakeMusicCatalog(
    var songs: List<Track> = SampleTracks,
    var failure: IOException? = null,
) : MusicCatalog {
    override suspend fun suggestions(input: String): SearchSuggestions = answer {
        SearchSuggestions(queries = matching(input).map { SearchSuggestion(it.title) })
    }

    override suspend fun searchOverview(query: String): SearchOverview = answer {
        val found = matching(query)
        SearchOverview(topResult = found.firstOrNull()?.let(SearchHit::Song), songs = found)
    }

    override suspend fun search(query: String, filter: SearchFilter, continuation: String?): SearchPage = answer {
        require(filter != SearchFilter.ALL)
        SearchPage(if (filter == SearchFilter.SONGS) matching(query).map(SearchHit::Song) else emptyList())
    }

    override suspend fun tracks(browseId: String): List<Track> = answer { songs }

    override suspend fun radio(videoId: String, chip: RadioChip?, limit: Int): RadioPage = answer {
        RadioPage(songs.filter { it.id != videoId }.take(limit))
    }

    private fun matching(query: String): List<Track> =
        songs.filter { "${it.title} ${it.artist}".contains(query.trim(), ignoreCase = true) }

    private inline fun <T> answer(block: () -> T): T {
        failure?.let { throw it }
        return block()
    }
}

val SampleTracks: List<Track> = listOf(
    Track(id = "dQw4w9WgXcQ", title = "Never Gonna Give You Up", artist = "Rick Astley", durationMs = 213_000),
    Track(id = "fJ9rUzIMcZQ", title = "Bohemian Rhapsody", artist = "Queen", durationMs = 355_000),
    Track(id = "djV11Xbc914", title = "Take On Me", artist = "a-ha", durationMs = 225_000),
)
