package com.satriadinatar.jstmusic.core.innertube

import com.satriadinatar.jstmusic.core.model.MusicCatalog
import com.satriadinatar.jstmusic.core.model.RadioChip
import com.satriadinatar.jstmusic.core.model.RadioPage
import com.satriadinatar.jstmusic.core.model.SearchFilter
import com.satriadinatar.jstmusic.core.model.SearchHit
import com.satriadinatar.jstmusic.core.model.SearchOverview
import com.satriadinatar.jstmusic.core.model.SearchPage
import com.satriadinatar.jstmusic.core.model.SearchSuggestions
import com.satriadinatar.jstmusic.core.model.Track
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import java.io.IOException

/** YouTube Music without an account. */
class InnerTubeCatalog(session: InnerTubeSession) : MusicCatalog {
    private val client = WebRemixClient(session)

    override suspend fun suggestions(input: String): SearchSuggestions {
        if (input.isBlank()) return SearchSuggestions()
        return SearchParser.suggestions(client.post("music/get_search_suggestions", "input" to input))
    }

    override suspend fun searchOverview(query: String): SearchOverview = coroutineScope {
        val trimmed = query.trim()
        if (trimmed.isEmpty()) return@coroutineScope SearchOverview()
        // Without the Songs search, the unrefined overview is still usable.
        val officialSongs = async { orNull { searchSongs(trimmed) }?.hits.orEmpty().songs() }
        val overview = SearchParser.overview(client.post("search", "query" to trimmed))
        SearchRanking.refine(overview, trimmed, officialSongs.await())
    }

    override suspend fun search(query: String, filter: SearchFilter, continuation: String?): SearchPage {
        require(filter != SearchFilter.ALL) { "Use searchOverview for unfiltered searches" }
        val trimmed = query.trim()
        val page = when {
            continuation != null -> SearchParser.page(client.post("search", "continuation" to continuation))
            trimmed.isEmpty() -> SearchPage(emptyList())
            filter == SearchFilter.SONGS -> searchSongs(trimmed)
            filter == SearchFilter.PLAYLISTS -> searchPlaylists(trimmed)
            else -> filtered(trimmed, params(filter))
        }
        return page.copy(hits = page.hits.filter { it.belongsTo(filter) })
    }

    /**
     * The Songs search often lacks the obvious song that the suggestions have for the same words,
     * so those lead the first page.
     */
    private suspend fun searchSongs(query: String): SearchPage = coroutineScope {
        val suggested = async { orNull { suggestions(query) }?.hits.orEmpty().songs() }
        val page = filtered(query, SONGS_PARAMS)
        page.copy(hits = SearchRanking.mergeSongs(page.hits.songs(), suggested.await(), query).map(SearchHit::Song))
    }

    /** YouTube's featured playlists often miss non-English queries, so community ones are mixed in. */
    private suspend fun searchPlaylists(query: String): SearchPage = coroutineScope {
        val community = async { orNull { filtered(query, COMMUNITY_PLAYLISTS_PARAMS) } }
        val featured = filtered(query, FEATURED_PLAYLISTS_PARAMS)
        SearchPage(
            hits = SearchRanking.mergePlaylists(featured.hits, community.await()?.hits.orEmpty(), query),
            continuation = community.await()?.continuation ?: featured.continuation,
        )
    }

    private suspend fun filtered(query: String, params: String): SearchPage =
        SearchParser.page(client.post("search", "query" to query, "params" to params))

    override suspend fun tracks(browseId: String): List<Track> {
        val response = client.post("browse", "browseId" to browseId)
        val allSongs = if (browseId.startsWith(ARTIST_PREFIX)) BrowseParser.allSongsOfArtist(response) else null
        if (allSongs != null) {
            val fields = listOfNotNull("browseId" to allSongs.browseId, allSongs.params?.let { "params" to it })
            return allPages(BrowseParser.firstPage(client.post("browse", *fields.toTypedArray())))
        }
        val tracks = allPages(BrowseParser.firstPage(response))
        return if (browseId.startsWith(ALBUM_PREFIX)) BrowseParser.fillFromAlbumHeader(tracks, response) else tracks
    }

    /** Fails when a later page does, because a list that is silently cut short looks complete. */
    private suspend fun allPages(first: TrackPage): List<Track> {
        val tracks = first.tracks.toMutableList()
        var token = first.continuation
        val followed = mutableSetOf<String>()
        while (token != null && followed.size < MAX_TRACK_PAGES && followed.add(token)) {
            val page = BrowseParser.nextPage(client.post("browse", "continuation" to token))
            tracks += page.tracks
            token = page.continuation
        }
        return tracks.distinctBy { it.id }
    }

    override suspend fun radio(videoId: String, chip: RadioChip?, limit: Int): RadioPage {
        val first = RadioParser.page(
            client.post(
                "next",
                "playlistId" to (chip?.playlistId ?: "RDAMVM$videoId"),
                "params" to (chip?.params ?: RADIO_PARAMS),
                "enablePersistentPlaylistPanel" to true,
                "isAudioOnly" to true,
                "tunerSettingValue" to "AUTOMIX_SETTING_NORMAL",
            ),
        )
        val songs = LinkedHashMap<String, Track>()
        val uploads = LinkedHashMap<String, Track>()
        fun collect(page: RadioParser.Page) {
            page.songs.forEach { if (it.id != videoId) songs.putIfAbsent(it.id, it) }
            page.userUploads.forEach { if (it.id != videoId) uploads.putIfAbsent(it.id, it) }
        }
        // Uploads only count when the station has nothing else.
        fun station() = songs.ifEmpty { uploads }.values
        collect(first)

        var token = first.continuation
        var pages = 1
        while (token != null && pages < MAX_RADIO_PAGES && station().size < limit) {
            // A shorter station is better than none.
            val page = orNull { RadioParser.page(nextRadioPage(token)) } ?: break
            collect(page)
            token = page.continuation
            pages++
        }
        return RadioPage(station().take(limit.coerceAtLeast(0)), first.chips)
    }

    private suspend fun nextRadioPage(token: String) = client.post(
        "next",
        "continuation" to token,
        "enablePersistentPlaylistPanel" to true,
        "isAudioOnly" to true,
    )

    private inline fun <T> orNull(request: () -> T): T? = try {
        request()
    } catch (_: IOException) {
        null
    }

    private fun List<SearchHit>.songs(): List<Track> = filterIsInstance<SearchHit.Song>().map { it.track }

    private fun SearchHit.belongsTo(filter: SearchFilter): Boolean = when (this) {
        is SearchHit.Song -> filter == SearchFilter.SONGS || filter == SearchFilter.VIDEOS
        is SearchHit.Card -> when (kind) {
            SearchHit.Kind.ARTIST -> filter == SearchFilter.ARTISTS
            SearchHit.Kind.ALBUM -> filter == SearchFilter.ALBUMS
            SearchHit.Kind.PLAYLIST -> filter == SearchFilter.PLAYLISTS
        }
    }

    private fun params(filter: SearchFilter): String = when (filter) {
        SearchFilter.SONGS -> SONGS_PARAMS
        SearchFilter.VIDEOS -> "EgWKAQIQAWoQEAMQBBAJEAoQBRAREBAQFQ%3D%3D"
        SearchFilter.ALBUMS -> "EgWKAQIYAWoQEAMQBBAJEAoQBRAREBAQFQ%3D%3D"
        SearchFilter.ARTISTS -> "EgWKAQIgAWoQEAMQBBAJEAoQBRAREBAQFQ%3D%3D"
        SearchFilter.PLAYLISTS -> FEATURED_PLAYLISTS_PARAMS
        SearchFilter.ALL -> throw IllegalArgumentException("Unfiltered searches have no params")
    }

    private companion object {
        const val ARTIST_PREFIX = "UC"
        const val ALBUM_PREFIX = "MPREb_"

        // Opaque values the web app sends with its filter chips and "Start radio".
        const val SONGS_PARAMS = "EgWKAQIIAWoQEAMQBBAJEAoQBRAREBAQFQ%3D%3D"
        const val FEATURED_PLAYLISTS_PARAMS = "EgeKAQQoADgBahIQAxAEEAkQDhAKEAUQERAQEBU%3D"
        const val COMMUNITY_PLAYLISTS_PARAMS = "EgeKAQQoAEABagwQDhAKEAMQBBAJEAU%3D"
        const val RADIO_PARAMS = "wAEB8gECeAE%3D"

        /** About 100 songs each; YouTube playlists end at 5000. */
        const val MAX_TRACK_PAGES = 50
        const val MAX_RADIO_PAGES = 4
    }
}
