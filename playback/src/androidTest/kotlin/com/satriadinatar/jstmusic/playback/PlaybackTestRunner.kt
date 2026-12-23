package com.satriadinatar.jstmusic.playback

import android.app.Application
import android.content.Context
import androidx.test.runner.AndroidJUnitRunner
import com.satriadinatar.jstmusic.core.innertube.newHttpClient
import com.satriadinatar.jstmusic.core.model.ResolvedAudioStream
import com.satriadinatar.jstmusic.core.model.StreamResolver
import com.satriadinatar.jstmusic.core.testing.FakeMusicCatalog
import com.satriadinatar.jstmusic.core.testing.FakePlayHistory
import okhttp3.OkHttpClient

/** Starts tests in [PlaybackTestApplication], which lets each test choose where streams come from. */
class PlaybackTestRunner : AndroidJUnitRunner() {
    override fun newApplication(classLoader: ClassLoader, className: String, context: Context): Application =
        super.newApplication(classLoader, PlaybackTestApplication::class.java.name, context)
}

class PlaybackTestApplication : Application(), PlaybackDependencies {
    @Volatile
    var resolve: suspend (String) -> ResolvedAudioStream = { error("Set resolve first") }

    override val streamResolver = object : StreamResolver {
        override suspend fun resolve(videoId: String) = this@PlaybackTestApplication.resolve(videoId)
    }
    override val httpClient: OkHttpClient by lazy { newHttpClient() }
    override val catalog = FakeMusicCatalog()
    override val playHistory = FakePlayHistory()
}
