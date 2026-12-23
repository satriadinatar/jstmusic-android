package com.satriadinatar.jstmusic.core.innertube

import com.satriadinatar.jstmusic.core.model.MusicException
import com.satriadinatar.jstmusic.core.model.ResolvedAudioStream
import com.satriadinatar.jstmusic.core.model.StreamResolver
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonObject
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.IOException

/**
 * Resolves AAC streams through `/player` as `VISIONOS`, whose URLs need no signature or PO token.
 * Songs it refuses (Made for Kids) are retried as `IOS_PRODUCER`.
 */
class InnerTubeStreamResolver(private val session: InnerTubeSession) : StreamResolver {
    override suspend fun resolve(videoId: String): ResolvedAudioStream = try {
        resolveAs(VISION_OS, videoId)
    } catch (_: MusicException.Unplayable) {
        resolveAs(IOS_PRODUCER, videoId)
    }

    private suspend fun resolveAs(client: PlayerClient, videoId: String): ResolvedAudioStream {
        val response = fetchPlayer(client, videoId)
        val status = response.at("playabilityStatus", "status").string
        if (status != null && status != "OK") {
            throw MusicException.Unplayable(status, response.at("playabilityStatus", "reason").string.orEmpty())
        }

        val streamingData = response.at("streamingData")
        val aac = StreamFormats.bestAac(streamingData.at("adaptiveFormats").items)
        val hls = streamingData.at("hlsManifestUrl").string?.let { master ->
            audioOnlyPlaylist(master, aac.at("audioTrack", "id").string, client) ?: master
        }
        val progressive = aac.at("url").string
        if (hls == null && progressive == null) throw MusicException.NoPlayableStream()

        return ResolvedAudioStream(
            videoId = videoId,
            hlsUrl = hls,
            progressiveUrl = progressive,
            userAgent = client.userAgent,
            durationMs = aac.at("approxDurationMs").double?.toLong()
                ?: response.at("videoDetails", "lengthSeconds").double?.let { (it * 1000).toLong() }
                ?: 0,
            loudnessDb = StreamFormats.loudnessDb(response, aac),
            bitrate = aac.at("averageBitrate").int ?: aac.at("bitrate").int,
        )
    }

    private suspend fun fetchPlayer(client: PlayerClient, videoId: String): JsonObject {
        val visitorData = session.webClient().visitorData
        val body = buildJsonObject {
            putJsonObject("context") {
                putJsonObject("client") {
                    put("clientName", client.name)
                    put("clientVersion", client.version)
                    put("deviceMake", "Apple")
                    put("deviceModel", client.deviceModel)
                    put("userAgent", client.userAgent)
                    put("osName", client.osName)
                    put("osVersion", client.osVersion)
                    put("hl", "en")
                    put("gl", session.config.regionCode)
                    put("visitorData", visitorData)
                }
            }
            put("videoId", videoId)
            put("contentCheckOk", true)
            put("racyCheckOk", true)
        }
        val origin = session.config.playerOrigin
        val request = Request.Builder()
            .url(origin.newBuilder("youtubei/v1/player?prettyPrint=false")!!.build())
            .header("User-Agent", client.userAgent)
            .header("X-YouTube-Client-Name", client.id)
            .header("X-YouTube-Client-Version", client.version)
            .header("Origin", origin.toString().trimEnd('/'))
            .apply { if (visitorData.isNotEmpty()) header("X-Goog-Visitor-Id", visitorData) }
            .post(body.toString().toRequestBody(JSON))
            .build()
        return session.sendForJson(request)
    }

    /** Null when the master playlist cannot be read; the player can still use the master itself. */
    private suspend fun audioOnlyPlaylist(master: String, audioTrackId: String?, client: PlayerClient): String? = try {
        val playlist = session.send(Request.Builder().url(master).header("User-Agent", client.userAgent).build())
        StreamFormats.hlsAudioPlaylist(playlist, audioTrackId)
    } catch (_: IOException) {
        null
    }

    private data class PlayerClient(
        val name: String,
        val id: String,
        val version: String,
        val userAgent: String,
        val deviceModel: String,
        val osName: String,
        val osVersion: String,
    )

    private companion object {
        val JSON = "application/json".toMediaType()

        val VISION_OS = PlayerClient(
            name = "VISIONOS",
            id = "101",
            version = "1.02",
            userAgent = WEB_USER_AGENT,
            deviceModel = "RealityDevice17,1",
            osName = "visionOS",
            osVersion = "26.5.23O471",
        )

        val IOS_PRODUCER = PlayerClient(
            name = "IOS_PRODUCER",
            id = "92",
            version = "0.147.945",
            userAgent = "com.google.ios.youtubeproducer/0.147.945 (iPhone16,2; U; CPU iOS 18_3_2 like Mac OS X;)",
            deviceModel = "iPhone16,2",
            osName = "iPhone",
            osVersion = "18.3.2.22D82",
        )
    }
}
