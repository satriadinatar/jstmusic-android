package com.satriadinatar.jstmusic.playback

import android.app.PendingIntent
import androidx.annotation.OptIn
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.ResolvingDataSource
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture

/** Owns the player. Media3 keeps it in the foreground, with a notification, while music plays. */
@OptIn(UnstableApi::class)
class PlaybackService : MediaSessionService() {
    private lateinit var streams: ResolvingStreams
    private var session: MediaSession? = null

    override fun onCreate() {
        super.onCreate()
        val dependencies = application as PlaybackDependencies
        streams = ResolvingStreams(dependencies.streamResolver)
        val dataSource = ResolvingDataSource.Factory(
            DefaultDataSource.Factory(this, OkHttpDataSource.Factory(dependencies.httpClient)),
            streams,
        )
        val player = ExoPlayer.Builder(this)
            .setMediaSourceFactory(DefaultMediaSourceFactory(dataSource))
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(C.USAGE_MEDIA)
                    .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
                    .build(),
                /* handleAudioFocus= */ true,
            )
            .setHandleAudioBecomingNoisy(true)
            // Keeps CPU and Wi-Fi awake while playing with the screen off.
            .setWakeMode(C.WAKE_MODE_NETWORK)
            .build()
        player.addListener(FormatFallback(player))

        val builder = MediaSession.Builder(this, player).setCallback(SessionCallback())
        packageManager.getLaunchIntentForPackage(packageName)?.let { launch ->
            builder.setSessionActivity(
                PendingIntent.getActivity(this, 0, launch, PendingIntent.FLAG_IMMUTABLE),
            )
        }
        session = builder.build()
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? = session

    override fun onDestroy() {
        session?.run {
            player.release()
            release()
        }
        session = null
        super.onDestroy()
    }

    /** Rebuilds items sent by controllers, which arrive without their stream address. */
    private inner class SessionCallback : MediaSession.Callback {
        override fun onAddMediaItems(
            mediaSession: MediaSession,
            controller: MediaSession.ControllerInfo,
            mediaItems: List<MediaItem>,
        ): ListenableFuture<List<MediaItem>> {
            val restored = mediaItems.mapNotNull(MediaItem::restoreStream)
            return if (restored.size == mediaItems.size) {
                Futures.immediateFuture(restored)
            } else {
                Futures.immediateFailedFuture(UnsupportedOperationException("Unknown media item"))
            }
        }
    }

    /**
     * When a song fails as HLS, retries it once as a progressive stream with a fresh URL.
     * A second failure is left to the UI.
     */
    private inner class FormatFallback(private val player: ExoPlayer) : Player.Listener {
        override fun onPlayerError(error: PlaybackException) {
            val item = player.currentMediaItem ?: return
            val address = item.localConfiguration?.uri?.let(TrackAddress::of) ?: return
            if (address.format != StreamFormat.HLS) return
            streams.forget(address.videoId)
            val index = player.currentMediaItemIndex
            val position = player.currentPosition
            player.replaceMediaItem(index, item.withFormat(StreamFormat.PROGRESSIVE))
            // Replacing the current item starts it over.
            player.seekTo(index, position)
            player.prepare()
        }
    }
}
