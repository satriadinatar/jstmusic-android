package com.satriadinatar.jstmusic.playback

import android.net.Uri
import androidx.core.net.toUri
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.ResolvingDataSource
import com.satriadinatar.jstmusic.core.model.MusicException
import com.satriadinatar.jstmusic.core.model.ResolvedAudioStream
import com.satriadinatar.jstmusic.core.model.StreamResolver
import kotlinx.coroutines.runBlocking
import java.io.InterruptedIOException
import java.time.Duration
import java.util.concurrent.ConcurrentHashMap

/** Turns track addresses into real stream URLs on ExoPlayer's loader threads, caching them briefly. */
@UnstableApi
internal class ResolvingStreams(
    private val resolver: StreamResolver,
    private val nanoTime: () -> Long = System::nanoTime,
) : ResolvingDataSource.Resolver {
    private class Entry(val stream: ResolvedAudioStream, val fetchedAt: Long)

    private val cache = ConcurrentHashMap<String, Entry>()

    override fun resolveDataSpec(dataSpec: DataSpec): DataSpec {
        val address = TrackAddress.of(dataSpec.uri) ?: return dataSpec
        val stream = streamFor(address.videoId)
        return dataSpec.buildUpon()
            .setUri(stream.uriFor(address.format))
            .setHttpRequestHeaders(dataSpec.httpRequestHeaders + ("User-Agent" to stream.userAgent))
            .build()
    }

    /** Forces a new URL, after the server refused the cached one. */
    fun forget(videoId: String) {
        cache.remove(videoId)
    }

    private fun streamFor(videoId: String): ResolvedAudioStream {
        val now = nanoTime()
        cache.values.removeIf { now - it.fetchedAt >= MAX_AGE.toNanos() }
        cache[videoId]?.let { return it.stream }
        val stream = try {
            runBlocking { resolver.resolve(videoId) }
        } catch (e: InterruptedException) {
            // ExoPlayer cancelled the load.
            Thread.currentThread().interrupt()
            throw InterruptedIOException().apply { initCause(e) }
        }
        cache[videoId] = Entry(stream, nanoTime())
        return stream
    }

    private fun ResolvedAudioStream.uriFor(format: StreamFormat): Uri = when (format) {
        StreamFormat.HLS -> hlsUrl
        StreamFormat.PROGRESSIVE -> progressiveUrl
    }?.toUri() ?: throw MusicException.NoPlayableStream()

    private companion object {
        val MAX_AGE: Duration = Duration.ofMinutes(20)
    }
}
