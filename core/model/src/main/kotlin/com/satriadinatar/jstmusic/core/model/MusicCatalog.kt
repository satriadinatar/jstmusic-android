package com.satriadinatar.jstmusic.core.model

/** Browsing YouTube Music. Every function throws [MusicException] or [java.io.IOException] on failure. */
interface MusicCatalog {
    suspend fun suggestions(input: String): SearchSuggestions

    suspend fun searchOverview(query: String): SearchOverview

    /** Filtered search. [filter] must not be [SearchFilter.ALL]; use [searchOverview] for that. */
    suspend fun search(query: String, filter: SearchFilter, continuation: String? = null): SearchPage

    /** All songs of a playlist (`VL...`) or album (`MPREb_...`), following every page. */
    suspend fun tracks(browseId: String): List<Track>

    /** Songs similar to [videoId], without that song itself. [chip] tunes the station. */
    suspend fun radio(videoId: String, chip: RadioChip? = null, limit: Int = 25): RadioPage
}
