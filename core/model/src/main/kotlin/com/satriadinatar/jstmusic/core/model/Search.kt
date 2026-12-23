package com.satriadinatar.jstmusic.core.model

enum class SearchFilter { ALL, SONGS, ARTISTS, ALBUMS, PLAYLISTS, VIDEOS }

data class SearchSuggestion(
    val text: String,
    val isHistory: Boolean = false,
)

/** A search result row: a playable song, or something that opens a browse page. */
sealed interface SearchHit {
    val id: String
    val title: String
    val subtitle: String
    val artworkUrl: String?

    data class Song(val track: Track) : SearchHit {
        override val id get() = track.id
        override val title get() = track.title
        override val subtitle get() = listOfNotNull(track.artist, track.album).joinToString(" • ")
        override val artworkUrl get() = track.artworkUrl
    }

    data class Card(
        val browseId: String,
        val kind: Kind,
        override val title: String,
        override val subtitle: String,
        override val artworkUrl: String? = null,
        val isExplicit: Boolean = false,
    ) : SearchHit {
        override val id get() = browseId
    }

    enum class Kind { ARTIST, ALBUM, PLAYLIST }
}

data class SearchSuggestions(
    val queries: List<SearchSuggestion> = emptyList(),
    val hits: List<SearchHit> = emptyList(),
)

/** The unfiltered ("All") search page. */
data class SearchOverview(
    val topResult: SearchHit? = null,
    /** The corrected query the results are for, when YouTube replaced the typed one. */
    val showingFor: String? = null,
    /** A suggested correction that was not applied. */
    val didYouMean: String? = null,
    val songs: List<Track> = emptyList(),
    val artists: List<SearchHit.Card> = emptyList(),
    val albums: List<SearchHit.Card> = emptyList(),
    val playlists: List<SearchHit.Card> = emptyList(),
) {
    val isEmpty: Boolean
        get() = topResult == null && songs.isEmpty() && artists.isEmpty() && albums.isEmpty() && playlists.isEmpty()
}

/** One page of a filtered search. Pass [continuation] back to get the next page. */
data class SearchPage(
    val hits: List<SearchHit>,
    val continuation: String? = null,
)
