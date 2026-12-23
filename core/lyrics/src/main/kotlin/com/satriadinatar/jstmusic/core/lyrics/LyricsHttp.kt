package com.satriadinatar.jstmusic.core.lyrics

import com.satriadinatar.jstmusic.core.model.Track
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import okhttp3.Call
import okhttp3.Callback
import okhttp3.HttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.ResponseBody
import java.io.IOException
import java.time.Duration
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/** GET requests to public lyrics services. Failures never mention the URL, which names the song. */
internal class LyricsHttp(client: OkHttpClient) {
    private val http = client.newBuilder()
        .callTimeout(Duration.ofSeconds(10))
        // Do not let a redirect downgrade HTTPS.
        .followSslRedirects(false)
        .build()

    /** Null when the service does not know the song. */
    suspend fun getJson(url: HttpUrl): JsonElement? {
        val request = Request.Builder().url(url).header("User-Agent", USER_AGENT).build()
        val body = http.newCall(request).await { response ->
            when {
                response.isSuccessful -> response.body.limitedString()
                response.code == 404 -> null
                else -> throw IOException("Lyrics service answered HTTP ${response.code}")
            }
        } ?: return null
        return withContext(Dispatchers.Default) {
            val json = try {
                Json.parseToJsonElement(body)
            } catch (_: SerializationException) {
                null // Not kept as the cause, because it quotes the body.
            }
            // An unquoted word, such as the start of an HTML page, can pass as a primitive.
            if (json == null || json is JsonPrimitive) throw IOException("Unexpected response from the lyrics service")
            json
        }
    }

    private fun ResponseBody.limitedString(): String {
        if (source().request(MAX_BYTES + 1)) throw IOException("The lyrics are too large")
        return string()
    }

    private companion object {
        const val USER_AGENT = "JstMusic-Android"

        /** Word-by-word lyrics of a long song stay far below this. */
        const val MAX_BYTES = 2L * 1024 * 1024
    }
}

/** Runs the call without blocking a thread and cancels it with the coroutine. */
private suspend fun <T> Call.await(read: (Response) -> T): T = suspendCancellableCoroutine { continuation ->
    continuation.invokeOnCancellation { cancel() }
    enqueue(object : Callback {
        override fun onFailure(call: Call, e: IOException) = continuation.resumeWithException(e)

        override fun onResponse(call: Call, response: Response) {
            val result = try {
                response.use(read)
            } catch (e: IOException) {
                continuation.resumeWithException(e)
                return
            }
            continuation.resume(result)
        }
    })
}

internal fun JsonElement?.text(key: String): String? =
    ((this as? JsonObject)?.get(key) as? JsonPrimitive)?.contentOrNull?.takeIf { it.isNotBlank() }

/** Title, artist and length the way lyrics databases index them. */
internal class LyricsQuery(track: Track) {
    val title: String = track.title.replace(videoSuffix, "").trim()
    val artist: String = track.artist.split(',', '&').first().trim().ifEmpty { track.artist }
    val durationSeconds: Long = Math.round(track.durationMs / 1000.0)

    private companion object {
        val videoSuffix = Regex(
            """[(\[](?:official (?:music )?video|official audio|lyric video|audio)[)\]]""",
            RegexOption.IGNORE_CASE,
        )
    }
}
