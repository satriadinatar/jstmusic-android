package com.satriadinatar.jstmusic.core.model

/**
 * Playable audio URLs for one song. The URLs are signed for this device and expire, so they
 * must never be logged or persisted; [toString] leaves them out.
 */
data class ResolvedAudioStream(
    val videoId: String,
    /** Audio-only HLS playlist (itag 234). Preferred for playback. */
    val hlsUrl: String?,
    /** Progressive AAC (itag 140/139). Downloads must send a `Range` header. */
    val progressiveUrl: String?,
    /** User-Agent of the client the URLs were issued to. */
    val userAgent: String,
    val durationMs: Long = 0,
    /** Loudness relative to YouTube's -14 LUFS target; positive is louder. */
    val loudnessDb: Double? = null,
    val bitrate: Int? = null,
) {
    init {
        require(hlsUrl != null || progressiveUrl != null) { "A stream needs at least one URL" }
    }

    override fun toString(): String =
        "ResolvedAudioStream(videoId=$videoId, hls=${hlsUrl != null}, progressive=${progressiveUrl != null}, " +
            "durationMs=$durationMs, bitrate=$bitrate)"
}

interface StreamResolver {
    /** @throws MusicException when no stream can be obtained. */
    suspend fun resolve(videoId: String): ResolvedAudioStream
}
