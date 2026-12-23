package com.satriadinatar.jstmusic.core.innertube

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonObject
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody

/** Anonymous requests as the YouTube Music web app. */
internal class WebRemixClient(private val session: InnerTubeSession) {
    /** Posts [fields] to an InnerTube [endpoint] such as `browse`. */
    suspend fun post(endpoint: String, vararg fields: Pair<String, Any>): JsonObject {
        val client = session.webClient()
        val origin = session.config.musicOrigin
        val originHeader = origin.toString().trimEnd('/')
        val body = buildJsonObject {
            putJsonObject("context") {
                putJsonObject("client") {
                    put("clientName", "WEB_REMIX")
                    put("clientVersion", client.version)
                    put("platform", "DESKTOP")
                    put("visitorData", client.visitorData)
                    // The parsers read English labels and counts.
                    put("hl", "en")
                    put("gl", session.config.regionCode)
                }
            }
            for ((name, value) in fields) put(name, value.toJson())
        }
        val request = Request.Builder()
            .url(origin.newBuilder("youtubei/v1/$endpoint?prettyPrint=false")!!.build())
            .header("User-Agent", WEB_USER_AGENT)
            .header("X-YouTube-Client-Name", "67")
            .header("X-YouTube-Client-Version", client.version)
            .header("Origin", originHeader)
            .header("Referer", originHeader)
            .header("Cookie", InnerTubeSession.CONSENT_COOKIE)
            .apply { if (client.visitorData.isNotEmpty()) header("X-Goog-Visitor-Id", client.visitorData) }
            .post(body.toString().toRequestBody(JSON))
            .build()
        // Responses reach half a megabyte; callers may be on the main thread.
        return withContext(Dispatchers.Default) { session.sendForJson(request) }
    }

    private fun Any.toJson(): JsonElement = when (this) {
        is Boolean -> JsonPrimitive(this)
        is String -> JsonPrimitive(this)
        else -> throw IllegalArgumentException("Fields are String or Boolean")
    }

    private companion object {
        val JSON = "application/json".toMediaType()
    }
}
