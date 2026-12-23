package com.satriadinatar.jstmusic.core.innertube

import com.satriadinatar.jstmusic.core.model.SearchHit
import com.satriadinatar.jstmusic.core.model.Track
import kotlinx.serialization.json.JsonElement

internal const val UNKNOWN_ARTIST = "Unknown Artist"

/** Reads the rows and cards that search, browse and radio responses are made of. */
internal object Renderers {
    private const val BULLET = '•'
    private const val GREYED_OUT = "MUSIC_ITEM_RENDERER_DISPLAY_POLICY_GREY_OUT"

    private val trackLabels = setOf("song", "video", "episode", "single")
    private val cardLabels = setOf("album", "single", "ep")
    private val artistPages = setOf("MUSIC_PAGE_TYPE_ARTIST", "MUSIC_PAGE_TYPE_USER_CHANNEL")

    /** "1.2M views", "35K likes" and the like, which sit in bylines next to real names. */
    private val audienceCount = Regex("""(?:[\d.,]+\s*[KMB]?|No)\s+(?:view|play|like|listener)s?""", RegexOption.IGNORE_CASE)
    private val year = Regex("""\d{4}""")

    fun text(node: JsonElement?): String {
        val runs = node.at("runs").items
        return (if (runs.isEmpty()) node.at("simpleText").string.orEmpty() else runs.joinToString("") { it.at("text").string.orEmpty() })
            .trim()
    }

    /** `m:ss` or `h:mm:ss` in milliseconds. */
    fun durationMs(text: String): Long? {
        val parts = text.trim().split(':')
        if (parts.size !in 2..3) return null
        return parts.fold(0L) { total, part ->
            if (part.isEmpty() || part.length > 4 || !part.all { it in '0'..'9' }) return null
            total * 60 + part.toLong()
        } * 1000
    }

    /** The largest image of a row, card, page header or radio entry. */
    fun artwork(renderer: JsonElement?): String? {
        val container = renderer.at("thumbnail", "musicThumbnailRenderer", "thumbnail") ?: renderer.at("thumbnail")
        return container.at("thumbnails").items
            .maxByOrNull { it.at("width").int ?: 0 }
            .at("url").string
            ?.takeIf { it.startsWith("https://") }
    }

    /** A `musicResponsiveListItemRenderer` as a song; null when it is something else or cannot be played. */
    fun track(row: JsonElement?): Track? {
        if (row.at("musicItemRendererDisplayPolicy").string == GREYED_OUT) return null
        val columns = columns(row)
        val videoId = videoId(row, columns) ?: return null
        val title = text(columns.firstOrNull()).ifEmpty { return null }
        val byline = byline(columns.getOrNull(1))
        // Depending on the page, album and duration are in the byline or in a column of their own.
        val otherColumns = columns.drop(2).map(::byline)
        val fixedColumns = row.at("fixedColumns").items
            .map { text(it.at("musicResponsiveListItemFixedColumnRenderer", "text")) }
        return Track(
            id = videoId,
            title = title,
            artist = byline.artist ?: UNKNOWN_ARTIST,
            album = byline.album ?: otherColumns.firstNotNullOfOrNull { it.linkedAlbum },
            durationMs = byline.durationMs
                ?: otherColumns.firstNotNullOfOrNull { it.durationMs }
                ?: fixedColumns.firstNotNullOfOrNull(::durationMs)
                ?: 0,
            artworkUrl = artwork(row),
            isExplicit = isExplicit(row.at("badges")),
        )
    }

    /** A `playlistPanelVideoRenderer`, the entry of a radio queue. */
    fun panelTrack(renderer: JsonElement?): Track? {
        if (renderer.at("unplayableText") != null) return null
        val videoId = renderer.at("videoId").string?.ifEmpty { null } ?: return null
        val title = text(renderer.at("title")).ifEmpty { return null }
        val byline = byline(renderer.at("longBylineText") ?: renderer.at("shortBylineText"))
        return Track(
            id = videoId,
            title = title,
            artist = byline.artist ?: UNKNOWN_ARTIST,
            album = byline.album,
            durationMs = durationMs(text(renderer.at("lengthText"))) ?: 0,
            artworkUrl = artwork(renderer),
            isExplicit = isExplicit(renderer.at("badges")),
        )
    }

    /** A `musicResponsiveListItemRenderer` as a card or a song. */
    fun hit(row: JsonElement?): SearchHit? {
        val browse = row.at("navigationEndpoint", "browseEndpoint")
        val columns = columns(row)
        return card(browse, text(columns.firstOrNull()), columns.getOrNull(1), artwork(row), row.at("badges"))
            ?: track(row)?.let(SearchHit::Song)
    }

    /** A `musicCardShelfRenderer`: the "Top result" of an unfiltered search. */
    fun topResult(shelf: JsonElement?): SearchHit? {
        val title = text(shelf.at("title")).ifEmpty { return null }
        val endpoint = shelf.at("title", "runs", 0, "navigationEndpoint") ?: shelf.at("onTap")
        val videoId = endpoint.at("watchEndpoint", "videoId").string
        if (videoId.isNullOrEmpty()) {
            return card(endpoint.at("browseEndpoint"), title, shelf.at("subtitle"), artwork(shelf), shelf.at("subtitleBadges"))
        }
        val byline = byline(shelf.at("subtitle"))
        return SearchHit.Song(
            Track(
                id = videoId,
                title = title,
                artist = byline.artist ?: UNKNOWN_ARTIST,
                album = byline.album,
                durationMs = byline.durationMs ?: 0,
                artworkUrl = artwork(shelf),
                isExplicit = isExplicit(shelf.at("subtitleBadges")),
            ),
        )
    }

    private fun card(
        browse: JsonElement?,
        title: String,
        subtitle: JsonElement?,
        artworkUrl: String?,
        badges: JsonElement?,
    ): SearchHit.Card? {
        val browseId = browse.at("browseId").string ?: return null
        if (title.isEmpty()) return null
        val kind = when (pageType(browse)) {
            "MUSIC_PAGE_TYPE_ARTIST" -> SearchHit.Kind.ARTIST
            "MUSIC_PAGE_TYPE_ALBUM", "MUSIC_PAGE_TYPE_AUDIOBOOK" -> SearchHit.Kind.ALBUM
            "MUSIC_PAGE_TYPE_PLAYLIST" -> SearchHit.Kind.PLAYLIST
            null -> when {
                browseId.startsWith("MPREb_") -> SearchHit.Kind.ALBUM
                browseId.startsWith("VL") -> SearchHit.Kind.PLAYLIST
                browseId.startsWith("UC") -> SearchHit.Kind.ARTIST
                else -> return null
            }
            // Listener profiles and podcasts have no songs to open.
            else -> return null
        }
        val label = kind.name.lowercase().replaceFirstChar(Char::uppercase)
        return SearchHit.Card(
            browseId = browseId,
            kind = kind,
            title = title,
            subtitle = cardSubtitle(text(subtitle)).ifEmpty { label },
            artworkUrl = artworkUrl,
            isExplicit = isExplicit(badges),
        )
    }

    private fun cardSubtitle(raw: String): String = raw.split(BULLET)
        .map(String::trim)
        .filterIndexed { index, part ->
            part.isNotEmpty() && !audienceCount.matches(part) && !(index == 0 && part.lowercase() in cardLabels)
        }
        .joinToString(" $BULLET ")

    private fun columns(row: JsonElement?): List<JsonElement?> =
        row.at("flexColumns").items.map { it.at("musicResponsiveListItemFlexColumnRenderer", "text") }

    private fun videoId(row: JsonElement?, columns: List<JsonElement?>): String? = sequenceOf(
        row.at("playlistItemData", "videoId"),
        row.at(
            "overlay", "musicItemThumbnailOverlayRenderer", "content", "musicPlayButtonRenderer",
            "playNavigationEndpoint", "watchEndpoint", "videoId",
        ),
        columns.firstOrNull().at("runs", 0, "navigationEndpoint", "watchEndpoint", "videoId"),
    ).firstNotNullOfOrNull { id -> id.string?.ifEmpty { null } }

    private fun isExplicit(badges: JsonElement?): Boolean = badges.items.any {
        it.at("musicInlineBadgeRenderer", "icon", "iconType").string == "MUSIC_EXPLICIT_BADGE"
    }

    private fun pageType(browseEndpoint: JsonElement?): String? = browseEndpoint.at(
        "browseEndpointContextSupportedConfigs", "browseEndpointContextMusicConfig", "pageType",
    ).string

    private class Byline(val artist: String?, val album: String?, val linkedAlbum: String?, val durationMs: Long?)

    /** One part of a byline, between bullets. [pageType] is what it links to. */
    private class Segment(val text: String, val pageType: String?)

    /**
     * Splits "Song • Artist • Album • 3:45" and its many variations. Links say what a part is;
     * parts without one are the artist, then the album, unless they are clearly something else.
     */
    private fun byline(node: JsonElement?): Byline {
        val segments = segments(node)
        val duration = segments.lastOrNull { it.pageType == null }?.let { durationMs(it.text) }
        val names = segments.filterIndexed { index, segment ->
            segment.pageType != null ||
                !(index == 0 && segment.text.lowercase() in trackLabels) &&
                !audienceCount.matches(segment.text) &&
                durationMs(segment.text) == null
        }
        val linkedAlbum = names.firstOrNull { it.pageType == "MUSIC_PAGE_TYPE_ALBUM" }
        val artist = names.firstOrNull { it.pageType in artistPages }
            ?: names.firstOrNull()?.takeIf { it.pageType == null }
        val album = linkedAlbum
            ?: names.drop(names.indexOf(artist) + 1).firstOrNull { it.pageType == null && !year.matches(it.text) }
        return Byline(artist?.text, album?.text, linkedAlbum?.text, duration)
    }

    private fun segments(node: JsonElement?): List<Segment> {
        val segments = mutableListOf<Segment>()
        val text = StringBuilder()
        var pageType: String? = null
        fun finish() {
            if (text.isNotBlank()) segments += Segment(text.toString().trim(), pageType)
            text.clear()
            pageType = null
        }
        for (run in node.at("runs").items) {
            val runText = run.at("text").string.orEmpty()
            val link = pageType(run.at("navigationEndpoint", "browseEndpoint"))
            if (link != null) {
                pageType = pageType ?: link
                text.append(runText)
                continue
            }
            runText.split(BULLET).forEachIndexed { index, part ->
                if (index > 0) finish()
                text.append(part)
            }
        }
        finish()
        return segments
    }
}
