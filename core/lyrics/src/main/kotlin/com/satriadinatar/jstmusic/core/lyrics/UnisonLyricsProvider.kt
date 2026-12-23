package com.satriadinatar.jstmusic.core.lyrics

import com.satriadinatar.jstmusic.core.model.Lyrics
import com.satriadinatar.jstmusic.core.model.LyricsProvider
import com.satriadinatar.jstmusic.core.model.Track
import kotlinx.serialization.json.JsonObject
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient

/** Unison, the community lyrics of Better Lyrics, looked up by YouTube video id first. */
class UnisonLyricsProvider(
    client: OkHttpClient,
    private val baseUrl: HttpUrl = "https://unison.betterlyrics.org/".toHttpUrl(),
) : LyricsProvider {
    private val http = LyricsHttp(client)

    override suspend fun find(track: Track): Lyrics? {
        val query = LyricsQuery(track)
        val url = baseUrl.newBuilder()
            .addPathSegment("lyrics")
            .addQueryParameter("v", track.id)
            .addQueryParameter("song", query.title)
            .addQueryParameter("artist", query.artist)
            .addQueryParameter("duration", "${query.durationSeconds}")
            .build()
        val entry = (http.getJson(url) as? JsonObject)?.get("data")
        val text = entry.text("lyrics") ?: return null
        return when (entry.text("format")?.lowercase()) {
            "lrc", "plain" -> LrcParser.parse(text, SOURCE)
            "ttml" -> TtmlParser.parse(text, SOURCE)
            else -> null
        }
    }

    private companion object {
        const val SOURCE = "Unison"
    }
}
