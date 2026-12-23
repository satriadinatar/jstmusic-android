package com.satriadinatar.jstmusic.playback

import com.satriadinatar.jstmusic.core.model.StreamResolver
import okhttp3.OkHttpClient

/** Implemented by the [android.app.Application], because Android creates [PlaybackService] itself. */
interface PlaybackDependencies {
    val streamResolver: StreamResolver
    val httpClient: OkHttpClient
}
