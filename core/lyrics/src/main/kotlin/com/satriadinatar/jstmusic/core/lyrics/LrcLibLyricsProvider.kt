package com.satriadinatar.jstmusic.core.lyrics

import com.satriadinatar.jstmusic.core.model.Lyrics
import com.satriadinatar.jstmusic.core.model.LyricsProvider
import com.satriadinatar.jstmusic.core.model.Track
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import java.io.IOException
import kotlin.math.abs

/** [LRCLIB](https://lrclib.net), looked up by title, artist and length. */
class LrcLibLyricsProvider(
    client: OkHttpClient,
    private val baseUrl: HttpUrl = "https://lrclib.net/".toHttpUrl(),
) : LyricsProvider {
    private val http = LyricsHttp(client)

    override suspend fun find(track: Track): Lyrics? {
        val query = LyricsQuery(track)
        var failure: IOException? = null
        val exact = try {
            http.getJson(url("api/get", query, withDuration = true))
        } catch (e: IOException) {
            // The exact lookup is the slower one, so the search may still answer.
            failure = e
            null
        }
        exact?.let(::lyrics)?.let { return it }
        val found = (http.getJson(url("api/search", query, withDuration = false)) as? JsonArray).orEmpty()
            .sortedWith(
                compareBy(
                    { it.text("syncedLyrics") == null },
                    { abs((it.text("duration")?.toDoubleOrNull() ?: 0.0) - query.durationSeconds) },
                ),
            )
            .firstNotNullOfOrNull(::lyrics)
        if (found == null && failure != null) throw failure
        return found
    }

    private fun url(path: String, query: LyricsQuery, withDuration: Boolean): HttpUrl = baseUrl.newBuilder()
        .addPathSegments(path)
        .addQueryParameter("track_name", query.title)
        .addQueryParameter("artist_name", query.artist)
        .apply {
            if (withDuration && query.durationSeconds > 0) addQueryParameter("duration", "${query.durationSeconds}")
        }
        .build()

    private fun lyrics(entry: JsonElement): Lyrics? =
        (entry.text("syncedLyrics") ?: entry.text("plainLyrics"))?.let { LrcParser.parse(it, "LRCLib") }
}
