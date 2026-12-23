package com.satriadinatar.jstmusic.core.innertube

import com.satriadinatar.jstmusic.core.model.LyricLine
import com.satriadinatar.jstmusic.core.model.Lyrics
import com.satriadinatar.jstmusic.core.model.LyricsProvider
import com.satriadinatar.jstmusic.core.model.Track

/** The Lyrics tab of YouTube Music. Never synced, so it belongs after the other providers. */
class YouTubeLyricsProvider(session: InnerTubeSession) : LyricsProvider {
    private val client = WebRemixClient(session)

    override suspend fun find(track: Track): Lyrics? {
        val next = client.post("next", "videoId" to track.id, "isAudioOnly" to true)
        val browseId = RadioParser.lyricsBrowseId(next) ?: return null
        val text = client.post("browse", "browseId" to browseId)
            .at("contents", "sectionListRenderer", "contents").items
            .map { Renderers.text(it.at("musicDescriptionShelfRenderer", "description")) }
            .firstOrNull { it.isNotEmpty() }
            ?: return null
        return Lyrics(
            lines = text.lines().map { LyricLine(startMs = 0, text = it.trim()) },
            isSynced = false,
            source = "YouTube Music",
        )
    }
}
