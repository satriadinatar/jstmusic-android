package com.satriadinatar.jstmusic.playback

import android.app.PendingIntent
import android.content.Intent
import android.media.AudioManager
import android.os.Bundle
import android.os.Process
import android.util.Log
import androidx.annotation.OptIn
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.ResolvingDataSource
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSession.ConnectionResult.AcceptedResultBuilder
import androidx.media3.session.MediaSessionService
import androidx.media3.session.SessionCommand
import androidx.media3.session.SessionError
import androidx.media3.session.SessionResult
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Owns the player and the queue. Media3 keeps it in the foreground, with a notification, while
 * music plays.
 */
@OptIn(UnstableApi::class)
class PlaybackService : MediaSessionService() {
    private val scope = CoroutineScope(
        SupervisorJob() + Dispatchers.Main + CoroutineExceptionHandler { _, error ->
            // Only the type: messages could carry a URL. Music goes on without the failed extra.
            Log.w(TAG, "Background work failed: ${error.javaClass.name}")
        },
    )
    private lateinit var engine: QueueEngine
    private lateinit var recovery: PlaybackRecovery
    private lateinit var network: NetworkMonitor
    private var session: MediaSession? = null

    override fun onCreate() {
        super.onCreate()
        val dependencies = application as PlaybackDependencies
        val streams = ResolvingStreams(dependencies.streamResolver)
        val player = createPlayer(dependencies, streams)

        engine = QueueEngine(
            playlist = PlayerPlaylist(player),
            catalog = dependencies.catalog,
            history = dependencies.playHistory,
            scope = scope,
            onStateChanged = { session?.setSessionExtras(it.toBundle()) },
        )
        network = NetworkMonitor(this) {
            scope.launch {
                // Idle connections belong to the old network. Closing them is network access too.
                withContext(Dispatchers.IO) { dependencies.httpClient.connectionPool.evictAll() }
                recovery.onNetworkAvailable()
                engine.onNetworkAvailable()
            }
        }
        recovery = PlaybackRecovery(
            player, streams, engine, scope,
            isOnline = network::isOnline,
            isOtherAudioPlaying = getSystemService(AudioManager::class.java)::isMusicActive,
        )
        // Recovery first: it must see a song change before the engine reacts to it.
        player.addListener(recovery)
        player.addListener(EngineEvents(player))

        val builder = MediaSession.Builder(this, EndlessPlayer(player, onNextAtEnd = { engine.next() }))
            .setCallback(SessionCallback())
        packageManager.getLaunchIntentForPackage(packageName)?.let { launch ->
            builder.setSessionActivity(
                PendingIntent.getActivity(this, 0, launch, PendingIntent.FLAG_IMMUTABLE),
            )
        }
        session = builder.build()
        network.start()
    }

    private fun createPlayer(dependencies: PlaybackDependencies, streams: ResolvingStreams): ExoPlayer {
        val dataSource = ResolvingDataSource.Factory(
            DefaultDataSource.Factory(this, OkHttpDataSource.Factory(dependencies.httpClient)),
            streams,
        )
        return ExoPlayer.Builder(this)
            .setMediaSourceFactory(
                DefaultMediaSourceFactory(dataSource).setLoadErrorHandlingPolicy(StreamErrorPolicy()),
            )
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
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? = session

    /** Swiping the app away stops the service, unless music is playing. It also ends a wait for the network. */
    override fun onTaskRemoved(rootIntent: Intent?) {
        val player = session?.player
        val isActive = player != null && player.playWhenReady &&
            (player.playbackState == Player.STATE_READY || player.playbackState == Player.STATE_BUFFERING)
        // Android kills a service that outlives its task without being in the foreground.
        if (!isPlaybackOngoing || !isActive) pauseAllPlayersAndStopSelf()
    }

    override fun onDestroy() {
        network.stop()
        scope.cancel()
        session?.run {
            player.release()
            release()
        }
        session = null
        super.onDestroy()
    }

    private inner class EngineEvents(private val player: Player) : Player.Listener {
        override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) =
            engine.onSongChanged(finished = reason == Player.MEDIA_ITEM_TRANSITION_REASON_AUTO)

        override fun onRepeatModeChanged(repeatMode: Int) = engine.onRepeatModeChanged()

        override fun onPlaybackStateChanged(playbackState: Int) {
            val hasRunOut = playbackState == Player.STATE_ENDED && player.playWhenReady
            if (hasRunOut && player.mediaItemCount > 0) engine.next()
        }

        override fun onEvents(player: Player, events: Player.Events) {
            if (player.isPlaying) engine.onPlaying()
        }
    }

    private inner class SessionCallback : MediaSession.Callback {
        override fun onConnectAsync(
            session: MediaSession,
            controller: MediaSession.ControllerInfo,
        ): ListenableFuture<MediaSession.ConnectionResult> {
            val result = AcceptedResultBuilder(session, controller)
            if (controller.isThisApp()) {
                val commands = MediaSession.ConnectionResult.DEFAULT_SESSION_COMMANDS.buildUpon()
                SessionAction.entries.forEach { commands.add(it.command) }
                result.setAvailableSessionCommands(commands.build())
            }
            return Futures.immediateFuture(result.build())
        }

        override fun onCustomCommand(
            session: MediaSession,
            controller: MediaSession.ControllerInfo,
            customCommand: SessionCommand,
            args: Bundle,
        ): ListenableFuture<SessionResult> {
            val action = SessionAction.of(customCommand)
            if (action == null || !controller.isThisApp()) {
                return Futures.immediateFuture(SessionResult(SessionError.ERROR_PERMISSION_DENIED))
            }
            when (action) {
                SessionAction.PLAY_WITH_RADIO -> engine.playWithRadio(args.toTrack())
                SessionAction.SELECT_RADIO_CHIP -> engine.selectRadioChip(args.toRadioChip())
                SessionAction.CYCLE_SHUFFLE_MODE -> engine.cycleShuffleMode()
                SessionAction.RESHUFFLE_UPCOMING -> engine.reshuffleUpcoming()
            }
            return Futures.immediateFuture(SessionResult(SessionResult.RESULT_SUCCESS))
        }

        override fun onSetMediaItems(
            mediaSession: MediaSession,
            controller: MediaSession.ControllerInfo,
            mediaItems: List<MediaItem>,
            startIndex: Int,
            startPositionMs: Long,
        ): ListenableFuture<MediaSession.MediaItemsWithStartPosition> {
            val restored = restore(mediaItems) ?: return unknownItems()
            engine.onNewQueue()
            return Futures.immediateFuture(
                MediaSession.MediaItemsWithStartPosition(restored, startIndex, startPositionMs),
            )
        }

        override fun onAddMediaItems(
            mediaSession: MediaSession,
            controller: MediaSession.ControllerInfo,
            mediaItems: List<MediaItem>,
        ): ListenableFuture<List<MediaItem>> =
            restore(mediaItems)?.let { Futures.immediateFuture(it) } ?: unknownItems()

        /** Rebuilds items sent by controllers, which arrive without their stream address. */
        private fun restore(items: List<MediaItem>): List<MediaItem>? =
            items.mapNotNull(MediaItem::restoreStream).takeIf { it.size == items.size }

        private fun <T> unknownItems(): ListenableFuture<T> =
            Futures.immediateFailedFuture(UnsupportedOperationException("Unknown media item"))

        /** Other apps can reach the session through the system. The user id cannot be faked. */
        private fun MediaSession.ControllerInfo.isThisApp(): Boolean =
            packageName == this@PlaybackService.packageName && uid == Process.myUid()
    }

    private companion object {
        const val TAG = "PlaybackService"
    }
}
