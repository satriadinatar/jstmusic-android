package com.satriadinatar.jstmusic.core.innertube

import com.satriadinatar.jstmusic.core.model.MusicException
import com.satriadinatar.jstmusic.core.model.SearchHit
import com.satriadinatar.jstmusic.core.model.SearchOverview
import com.satriadinatar.jstmusic.core.model.SearchPage
import com.satriadinatar.jstmusic.core.model.SearchSuggestion
import com.satriadinatar.jstmusic.core.model.SearchSuggestions
import com.satriadinatar.jstmusic.core.model.Track
import kotlinx.serialization.json.JsonElement
import java.text.Normalizer

internal object SearchParser {
    fun suggestions(response: JsonElement): SearchSuggestions {
        val items = response.at("contents").items.flatMap { it.at("searchSuggestionsSectionRenderer", "contents").items }
        return SearchSuggestions(
            queries = items.mapNotNull { item ->
                val history = item.at("historySuggestionRenderer")
                val text = Renderers.text((history ?: item.at("searchSuggestionRenderer")).at("suggestion"))
                if (text.isEmpty()) null else SearchSuggestion(text, isHistory = history != null)
            },
            hits = items.mapNotNull { Renderers.hit(it.at("musicResponsiveListItemRenderer")) }.distinctBy { it.id },
        )
    }

    fun overview(response: JsonElement): SearchOverview {
        val sections = sections(response)
        val cardShelf = sections.firstNotNullOfOrNull { it.at("musicCardShelfRenderer") }
        val items = sections.flatMap { section ->
            sequenceOf("musicCardShelfRenderer", "itemSectionRenderer", "musicShelfRenderer")
                .flatMap { section.at(it, "contents").items }
        }
        val hits = items.mapNotNull { Renderers.hit(it.at("musicResponsiveListItemRenderer")) }.distinctBy { it.id }
        val cards = hits.filterIsInstance<SearchHit.Card>()
        return SearchOverview(
            topResult = Renderers.topResult(cardShelf),
            showingFor = correction(items, "showingResultsForRenderer"),
            didYouMean = correction(items, "didYouMeanRenderer"),
            songs = hits.filterIsInstance<SearchHit.Song>().map { it.track },
            artists = cards.filter { it.kind == SearchHit.Kind.ARTIST },
            albums = cards.filter { it.kind == SearchHit.Kind.ALBUM },
            playlists = cards.filter { it.kind == SearchHit.Kind.PLAYLIST },
        )
    }

    /** The first or a later page of a filtered search. */
    fun page(response: JsonElement): SearchPage {
        val continued = response.at("continuationContents")
        val shelves = when {
            response.at("onResponseReceivedActions") != null -> appendedItems(response)
            continued.at("sectionListContinuation") != null ->
                continued.at("sectionListContinuation", "contents").items.mapNotNull { it.at("musicShelfRenderer") }
            continued != null -> listOfNotNull(continued.at("musicShelfContinuation"))
            else -> sections(response).mapNotNull { it.at("musicShelfRenderer") }
        }
        return SearchPage(
            hits = shelves.flatMap { it.at("contents").items }
                .mapNotNull { Renderers.hit(it.at("musicResponsiveListItemRenderer")) }
                .distinctBy { it.id },
            continuation = shelves.firstNotNullOfOrNull(::continuationToken)
                ?: continuationToken(continued.at("sectionListContinuation")),
        )
    }

    private fun correction(items: List<JsonElement>, renderer: String): String? = items
        .firstNotNullOfOrNull { it.at(renderer, "correctedQuery") }
        ?.let(Renderers::text)
        ?.ifEmpty { null }

    private fun sections(response: JsonElement): List<JsonElement> {
        val tabs = response.at("contents", "tabbedSearchResultsRenderer", "tabs")
            ?: throw MusicException.InvalidResponse()
        val tab = tabs.items.firstOrNull { it.at("tabRenderer", "selected").isTrue } ?: tabs.at(0)
        return tab.at("tabRenderer", "content", "sectionListRenderer", "contents").items
    }
}

/** Improves YouTube's loose ranking by how many words of the query a result contains. */
internal object SearchRanking {
    private val combiningMarks = Regex("""\p{Mn}+""")
    private val separators = Regex("""[^\p{L}\p{N}\p{M}]+""")

    /**
     * YouTube's Top result can be an unrelated song or a re-upload, and its songs are often covers.
     * Uses [officialSongs] from the Songs search instead, and replaces a weak Top result with the
     * first of them that contains every word. A lyrics search matches no title and keeps YouTube's.
     */
    fun refine(overview: SearchOverview, query: String, officialSongs: List<Track>): SearchOverview {
        if (officialSongs.isEmpty()) return overview
        val words = words(overview.showingFor ?: query)
        val top = overview.topResult?.takeIf { keeps(it, words, officialSongs) }
            ?: officialSongs.firstOrNull { matchesAll(words, it) }?.let(SearchHit::Song)
            ?: overview.topResult
        return overview.copy(
            topResult = top,
            songs = ranked(officialSongs, words).filter { it.id != top?.id },
        )
    }

    /** [suggested] songs containing every word, then [songs] by how many words they contain. */
    fun mergeSongs(songs: List<Track>, suggested: List<Track>, query: String): List<Track> {
        val words = words(query)
        val leading = suggested.filter { it.artist != UNKNOWN_ARTIST && matchesAll(words, it) }
            // Suggestions carry no duration, search results do.
            .map { suggestion -> songs.firstOrNull { it.id == suggestion.id } ?: suggestion }
        return (leading + ranked(songs, words)).distinctBy { it.id }
    }

    /** Better matching titles first; equally good ones alternate between the two lists. */
    fun mergePlaylists(featured: List<SearchHit>, community: List<SearchHit>, query: String): List<SearchHit> {
        val words = words(query)
        val alternating = (0 until maxOf(featured.size, community.size))
            .flatMap { listOfNotNull(featured.getOrNull(it), community.getOrNull(it)) }
        return alternating.distinctBy { it.id }.sortedByDescending { score(words, it.title) }
    }

    // Sorting is stable, so ties keep YouTube's order.
    private fun ranked(songs: List<Track>, words: List<String>): List<Track> =
        songs.sortedByDescending { score(words, "${it.title} ${it.artist}") }

    private fun keeps(hit: SearchHit, words: List<String>, officialSongs: List<Track>): Boolean = when (hit) {
        is SearchHit.Song -> officialSongs.any { it.id == hit.id } && matchesAll(words, hit.track)
        is SearchHit.Card -> score(words, "${hit.title} ${hit.subtitle}") > 0
    }

    private fun matchesAll(words: List<String>, track: Track): Boolean =
        words.isNotEmpty() && score(words, "${track.title} ${track.artist}") == words.size

    private fun score(words: List<String>, text: String): Int {
        val normalized = words(text).joinToString(" ")
        return words.count { it in normalized }
    }

    /** Lowercase words without accents, so "Beyoncé" and "beyonce" are the same. */
    private fun words(text: String): List<String> =
        Normalizer.normalize(text, Normalizer.Form.NFD)
            .replace(combiningMarks, "")
            .lowercase()
            .split(separators)
            .filter { it.isNotEmpty() }
}
