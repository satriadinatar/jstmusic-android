package com.satriadinatar.jstmusic.playback

import android.net.Uri
import android.os.Bundle
import androidx.core.net.toUri
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.MimeTypes
import com.satriadinatar.jstmusic.core.model.QueueItem
import com.satriadinatar.jstmusic.core.model.Track

/*
 * A queued song carries a `jstmusic://track/<videoId>` address instead of a stream URL, which
 * would expire long before the song's turn. ResolvingStreams swaps it when loading starts.
 */

internal const val TRACK_SCHEME = "jstmusic"
private const val TRACK_AUTHORITY = "track"
private const val FORMAT_PARAMETER = "format"

/** Which of a song's two streams to load. */
internal enum class StreamFormat(val mimeType: String) {
    HLS(MimeTypes.APPLICATION_M3U8),
    PROGRESSIVE(MimeTypes.AUDIO_MP4),
}

internal data class TrackAddress(val videoId: String, val format: StreamFormat) {
    fun toUri(): Uri = Uri.Builder()
        .scheme(TRACK_SCHEME)
        .authority(TRACK_AUTHORITY)
        .appendPath(videoId)
        .appendQueryParameter(FORMAT_PARAMETER, format.name)
        .build()

    companion object {
        /** Null when [uri] is not a track address, such as an HLS segment. */
        fun of(uri: Uri): TrackAddress? {
            if (uri.scheme != TRACK_SCHEME || uri.authority != TRACK_AUTHORITY) return null
            val videoId = uri.lastPathSegment ?: return null
            val format = StreamFormat.entries.firstOrNull { it.name == uri.getQueryParameter(FORMAT_PARAMETER) }
            return TrackAddress(videoId, format ?: return null)
        }
    }
}

private const val EXTRA_VIDEO_ID = "videoId"
private const val EXTRA_DURATION_MS = "durationMs"
private const val EXTRA_EXPLICIT = "explicit"
private const val EXTRA_RECOMMENDED = "recommended"
private const val EXTRA_SMART = "smart"

internal fun QueueItem.toMediaItem(format: StreamFormat = StreamFormat.HLS): MediaItem {
    val metadata = MediaMetadata.Builder()
        .setTitle(track.title)
        .setArtist(track.artist)
        .setAlbumTitle(track.album)
        .setArtworkUri(track.artworkUrl?.toUri())
        .setMediaType(MediaMetadata.MEDIA_TYPE_MUSIC)
        .setIsPlayable(true)
        .setIsBrowsable(false)
        .setExtras(
            Bundle().apply {
                putString(EXTRA_VIDEO_ID, track.id)
                putLong(EXTRA_DURATION_MS, track.durationMs)
                putBoolean(EXTRA_EXPLICIT, track.isExplicit)
                putBoolean(EXTRA_RECOMMENDED, isRecommended)
                putBoolean(EXTRA_SMART, isSmart)
            },
        )
        .build()
    return MediaItem.Builder().setMediaId(id).setMediaMetadata(metadata).withStream(track.id, format).build()
}

internal fun MediaItem.withFormat(format: StreamFormat): MediaItem =
    buildUpon().withStream(toQueueItem().track.id, format).build()

/**
 * The address is also stored as the request URI: a controller's `MediaItem` crosses processes
 * without its `localConfiguration`, and the service rebuilds the item from it.
 */
private fun MediaItem.Builder.withStream(videoId: String, format: StreamFormat): MediaItem.Builder {
    val uri = TrackAddress(videoId, format).toUri()
    return setUri(uri)
        .setMimeType(format.mimeType)
        .setRequestMetadata(MediaItem.RequestMetadata.Builder().setMediaUri(uri).build())
}

/** Restores the playable item from one sent by a controller, or null when it is not one of ours. */
internal fun MediaItem.restoreStream(): MediaItem? {
    val address = requestMetadata.mediaUri?.let(TrackAddress::of) ?: return null
    return buildUpon().withStream(address.videoId, address.format).build()
}

internal fun MediaItem.toQueueItem(): QueueItem {
    val extras = mediaMetadata.extras ?: Bundle.EMPTY
    return QueueItem(
        id = mediaId,
        track = Track(
            id = extras.getString(EXTRA_VIDEO_ID).orEmpty(),
            title = mediaMetadata.title?.toString().orEmpty(),
            artist = mediaMetadata.artist?.toString().orEmpty(),
            album = mediaMetadata.albumTitle?.toString(),
            durationMs = extras.getLong(EXTRA_DURATION_MS),
            artworkUrl = mediaMetadata.artworkUri?.toString(),
            isExplicit = extras.getBoolean(EXTRA_EXPLICIT),
        ),
        isRecommended = extras.getBoolean(EXTRA_RECOMMENDED),
        isSmart = extras.getBoolean(EXTRA_SMART),
    )
}
