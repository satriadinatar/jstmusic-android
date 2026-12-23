package com.satriadinatar.jstmusic.core.innertube

import kotlinx.serialization.json.JsonElement
import java.util.Base64

/** Chooses audio formats and HLS renditions from a `/player` response. */
internal object StreamFormats {
    /** AAC-LC 128 kbps, then HE-AAC 48 kbps. */
    private val aacItags = listOf(140, 139)

    /** AAC-LC audio-only rendition in the HLS master playlist. */
    private const val HLS_AUDIO_GROUP = "234"

    /** Protobuf key and value of `acont=original` inside `xtags`. */
    private val originalAudioMarker = "\u0005acont\u0012\u0008original"

    private val hlsUri = Regex("""URI="([^"]+)"""")

    fun bestAac(formats: List<JsonElement>): JsonElement? = aacItags.firstNotNullOfOrNull { itag ->
        originalLanguage(formats.filter { it.at("itag").int == itag })
            ?.takeUnless { it.at("url").string.isNullOrEmpty() }
    }

    /** Skips auto-dubbed tracks: marked original, then marked default, then the first. */
    private fun originalLanguage(formats: List<JsonElement>): JsonElement? =
        formats.firstOrNull { isOriginalAudio(it.at("xtags").string) }
            ?: formats.firstOrNull { it.at("audioTrack", "audioIsDefault").isTrue }
            ?: formats.firstOrNull()

    fun isOriginalAudio(xtags: String?): Boolean {
        if (xtags == null) return false
        val bytes = try {
            Base64.getUrlDecoder().decode(xtags.replace('+', '-').replace('/', '_').trimEnd('='))
        } catch (_: IllegalArgumentException) {
            return false // Not base64, so not a marker either.
        }
        return String(bytes, Charsets.ISO_8859_1).contains(originalAudioMarker)
    }

    /** Loudness in dB relative to YouTube's -14 LUFS target. */
    fun loudnessDb(response: JsonElement, format: JsonElement?): Double? {
        format.at("loudnessDb").double?.let { return it }
        val audioConfig = response.at("playerConfig", "audioConfig")
        val track = audioConfig.at("trackAbsoluteLoudnessLkfs").double
            ?: audioConfig.at("perceptualLoudnessDb").double
            ?: return null
        return track - (audioConfig.at("loudnessTargetLkfs").double ?: -14.0)
    }

    /** The audio-only media playlist in [master], for [audioTrackId] when the video has several languages. */
    fun hlsAudioPlaylist(master: String, audioTrackId: String?): String? {
        val renditions = master.lineSequence().filter {
            it.startsWith("#EXT-X-MEDIA:") && "TYPE=AUDIO" in it && "GROUP-ID=\"$HLS_AUDIO_GROUP\"" in it
        }.toList()
        val chosen = renditions.firstOrNull { "YT-EXT-AUDIO-CONTENT-ID=\"$audioTrackId\"" in it }
            ?: renditions.firstOrNull()
        return chosen?.let { hlsUri.find(it) }?.groupValues?.get(1)
    }
}
