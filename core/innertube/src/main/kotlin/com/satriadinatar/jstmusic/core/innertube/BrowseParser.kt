package com.satriadinatar.jstmusic.core.innertube

import com.satriadinatar.jstmusic.core.model.MusicException
import com.satriadinatar.jstmusic.core.model.Track
import kotlinx.serialization.json.JsonElement

internal data class TrackPage(val tracks: List<Track>, val continuation: String?)

/** A browse page to open; [params] selects a part of it. */
internal data class BrowseTarget(val browseId: String, val params: String?)

/** Reads playlist, album and artist pages. */
internal object BrowseParser {
    fun firstPage(response: JsonElement): TrackPage = page(shelves(response))

    fun nextPage(response: JsonElement): TrackPage {
        val continued = response.at("continuationContents")
        val shelf = continued.at("musicPlaylistShelfContinuation") ?: continued.at("musicShelfContinuation")
        return page(appendedItems(response) + listOfNotNull(shelf))
    }

    /** Where the "Top songs" of an artist page lead: the playlist with all of them. */
    fun allSongsOfArtist(response: JsonElement): BrowseTarget? = shelves(response).firstNotNullOfOrNull { shelf ->
        val browse = shelf.at("bottomEndpoint", "browseEndpoint")
            ?: shelf.at("title", "runs", 0, "navigationEndpoint", "browseEndpoint")
        browse.at("browseId").string
            ?.takeIf { it.startsWith("VL") }
            ?.let { BrowseTarget(it, browse.at("params").string) }
    }

    /** Album pages name the album, its artist and its cover once, in the header, not on every row. */
    fun fillFromAlbumHeader(tracks: List<Track>, response: JsonElement): List<Track> {
        val header = twoColumns(response)
            .at("tabs", 0, "tabRenderer", "content", "sectionListRenderer", "contents").items
            .firstNotNullOfOrNull { it.at("musicResponsiveHeaderRenderer") }
            ?: return tracks
        val album = Renderers.text(header.at("title")).ifEmpty { null }
        val artist = Renderers.text(header.at("straplineTextOne")).ifEmpty { UNKNOWN_ARTIST }
        val cover = Renderers.artwork(header)
        return tracks.map {
            it.copy(
                artist = if (it.artist == UNKNOWN_ARTIST) artist else it.artist,
                album = it.album ?: album,
                artworkUrl = it.artworkUrl ?: cover,
            )
        }
    }

    private fun page(shelves: List<JsonElement>) = TrackPage(
        tracks = shelves.flatMap { it.at("contents").items }
            .mapNotNull { Renderers.track(it.at("musicResponsiveListItemRenderer")) },
        continuation = shelves.firstNotNullOfOrNull(::continuationToken),
    )

    private fun shelves(response: JsonElement): List<JsonElement> {
        val contents = response.at("contents") ?: throw MusicException.InvalidResponse()
        val tabs = contents.at("singleColumnBrowseResultsRenderer", "tabs")
        val tab = tabs.items.firstOrNull { it.at("tabRenderer", "selected").isTrue } ?: tabs.at(0)
        val sections = twoColumns(response).at("secondaryContents", "sectionListRenderer", "contents").items +
            tab.at("tabRenderer", "content", "sectionListRenderer", "contents").items
        return sections.mapNotNull { it.at("musicPlaylistShelfRenderer") ?: it.at("musicShelfRenderer") }
    }

    private fun twoColumns(response: JsonElement) = response.at("contents", "twoColumnBrowseResultsRenderer")
}
