package com.satriadinatar.jstmusic

import android.app.Application
import com.satriadinatar.jstmusic.core.innertube.InnerTubeSession
import com.satriadinatar.jstmusic.core.innertube.InnerTubeStreamResolver
import com.satriadinatar.jstmusic.core.innertube.newHttpClient
import com.satriadinatar.jstmusic.core.model.MusicCatalog
import com.satriadinatar.jstmusic.core.model.PlayHistory
import com.satriadinatar.jstmusic.core.model.StreamResolver
import com.satriadinatar.jstmusic.core.testing.FakeMusicCatalog
import com.satriadinatar.jstmusic.data.JstMusicDatabase
import com.satriadinatar.jstmusic.data.RoomPlayHistory
import com.satriadinatar.jstmusic.playback.MediaPlayerController
import com.satriadinatar.jstmusic.playback.PlaybackDependencies
import kotlinx.coroutines.MainScope

/** Builds and holds the app's long-lived objects. */
class JstMusicApplication : Application(), PlaybackDependencies {
    override val httpClient by lazy { newHttpClient() }
    override val streamResolver: StreamResolver by lazy { InnerTubeStreamResolver(InnerTubeSession(httpClient)) }

    /** Three sample songs until the real catalog lands in phase 1. */
    override val catalog: MusicCatalog by lazy { FakeMusicCatalog() }

    override val playHistory: PlayHistory by lazy { RoomPlayHistory(JstMusicDatabase.open(this).recentPlays()) }

    val player by lazy { MediaPlayerController(this, MainScope()) }
}
