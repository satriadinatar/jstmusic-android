package com.satriadinatar.jstmusic

import android.app.Application
import com.satriadinatar.jstmusic.core.innertube.InnerTubeCatalog
import com.satriadinatar.jstmusic.core.innertube.InnerTubeSession
import com.satriadinatar.jstmusic.core.innertube.InnerTubeStreamResolver
import com.satriadinatar.jstmusic.core.innertube.YouTubeLyricsProvider
import com.satriadinatar.jstmusic.core.innertube.newHttpClient
import com.satriadinatar.jstmusic.core.lyrics.CachingLyricsRepository
import com.satriadinatar.jstmusic.core.lyrics.LrcLibLyricsProvider
import com.satriadinatar.jstmusic.core.lyrics.UnisonLyricsProvider
import com.satriadinatar.jstmusic.core.model.LyricsRepository
import com.satriadinatar.jstmusic.core.model.MusicCatalog
import com.satriadinatar.jstmusic.core.model.PlayHistory
import com.satriadinatar.jstmusic.core.model.StreamResolver
import com.satriadinatar.jstmusic.data.JstMusicDatabase
import com.satriadinatar.jstmusic.data.RoomPlayHistory
import com.satriadinatar.jstmusic.playback.MediaPlayerController
import com.satriadinatar.jstmusic.playback.PlaybackDependencies
import kotlinx.coroutines.MainScope
import java.io.File

/** Builds and holds the app's long-lived objects. */
class JstMusicApplication : Application(), PlaybackDependencies {
    override val httpClient by lazy { newHttpClient() }
    private val session by lazy { InnerTubeSession(httpClient) }

    override val streamResolver: StreamResolver by lazy { InnerTubeStreamResolver(session) }
    override val catalog: MusicCatalog by lazy { InnerTubeCatalog(session) }
    override val playHistory: PlayHistory by lazy { RoomPlayHistory(JstMusicDatabase.open(this).recentPlays()) }

    val lyrics: LyricsRepository by lazy {
        CachingLyricsRepository(
            providers = listOf(
                UnisonLyricsProvider(httpClient),
                LrcLibLyricsProvider(httpClient),
                YouTubeLyricsProvider(session),
            ),
            // In the cache directory, so Android can reclaim the space.
            cacheDirectory = File(cacheDir, "lyrics"),
        )
    }

    val player by lazy { MediaPlayerController(this, MainScope()) }
}
