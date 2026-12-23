package com.satriadinatar.jstmusic.core.innertube

import com.satriadinatar.jstmusic.core.model.MusicException
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import okhttp3.Call
import okhttp3.Callback
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import java.io.IOException
import java.time.Duration
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/** The live web client version and the anonymous visitor id that requests must carry. */
data class WebClient(val version: String, val visitorData: String)

/** Shared HTTP plumbing for InnerTube endpoints. Safe to use from several coroutines. */
class InnerTubeSession(
    private val http: OkHttpClient,
    val config: InnerTubeConfig = InnerTubeConfig(),
    private val nanoTime: () -> Long = System::nanoTime,
) {
    private val mutex = Mutex()
    private var cached: WebClient? = null
    private var fetchedAt = 0L

    /**
     * Reads version and visitor id from the YouTube Music home page, once a day. Falls back to a
     * known version when the page cannot be read, and tries again on the next call.
     */
    suspend fun webClient(): WebClient = mutex.withLock {
        cached?.takeIf { nanoTime() - fetchedAt < BOOTSTRAP_TTL.toNanos() }?.let { return it }
        val html = try {
            send(
                Request.Builder()
                    .url(config.musicOrigin)
                    .header("User-Agent", WEB_USER_AGENT)
                    .header("Cookie", CONSENT_COOKIE)
                    .build(),
            )
        } catch (_: IOException) {
            // The request that needed this will report the connection problem itself.
            return cached ?: WebClient(FALLBACK_VERSION, visitorData = "")
        }
        val client = WebClient(
            version = quotedValue(html, "INNERTUBE_CLIENT_VERSION") ?: FALLBACK_VERSION,
            visitorData = quotedValue(html, "VISITOR_DATA") ?: quotedValue(html, "visitorData") ?: "",
        )
        cached = client
        fetchedAt = nanoTime()
        client
    }

    /** Runs [request] and returns the body. */
    suspend fun send(request: Request): String = http.newCall(request).await { response ->
        val body = response.body.string()
        if (!response.isSuccessful) {
            throw MusicException.Http(response.code, apiErrorMessage(body))
        }
        body
    }

    suspend fun sendForJson(request: Request): JsonObject = parseObject(send(request))

    private fun apiErrorMessage(body: String): String = try {
        parseObject(body).at("error", "message").string.orEmpty()
    } catch (_: MusicException.InvalidResponse) {
        "" // An HTML error page; the status code says enough.
    }

    private fun parseObject(body: String): JsonObject = try {
        Json.parseToJsonElement(body) as? JsonObject ?: throw MusicException.InvalidResponse()
    } catch (e: SerializationException) {
        throw MusicException.InvalidResponse(e)
    }

    private fun quotedValue(html: String, key: String): String? =
        Regex("\"$key\"\\s*:\\s*\"([^\"]+)\"").find(html)?.groupValues?.get(1)

    companion object {
        /** Declines optional cookies, so EU consent pages do not replace the response. */
        const val CONSENT_COOKIE: String = "SOCS=CAISAiAD"

        private const val FALLBACK_VERSION = "1.20261006.10.00"
        private val BOOTSTRAP_TTL: Duration = Duration.ofHours(24)
    }
}

/** Runs the call without blocking a thread and cancels it with the coroutine. [read] runs on OkHttp's thread. */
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
