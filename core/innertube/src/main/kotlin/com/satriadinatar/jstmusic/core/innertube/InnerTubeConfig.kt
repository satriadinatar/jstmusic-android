package com.satriadinatar.jstmusic.core.innertube

import okhttp3.ConnectionSpec
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import java.time.Duration

/** Endpoints and locale. The URLs only change in tests. */
data class InnerTubeConfig(
    val musicOrigin: HttpUrl = "https://music.youtube.com/".toHttpUrl(),
    val playerOrigin: HttpUrl = "https://www.youtube.com/".toHttpUrl(),
    /** Two-letter country (`gl`) used for charts, search and radio. */
    val regionCode: String = "ID",
)

/** Safari on macOS; YouTube Music serves its web client and `VISIONOS` streams to it. */
const val WEB_USER_AGENT: String =
    "Mozilla/5.0 (Macintosh; Intel Mac OS X 15_7_3) AppleWebKit/605.1.15 (KHTML, like Gecko) Version/26.0 Safari/605.1.15"

/** The app's base HTTP client: TLS 1.2+ only, and deliberately without any logging interceptor. */
fun newHttpClient(): OkHttpClient = OkHttpClient.Builder()
    .connectionSpecs(listOf(ConnectionSpec.MODERN_TLS))
    .connectTimeout(Duration.ofSeconds(10))
    .readTimeout(Duration.ofSeconds(15))
    // Finds connections that died with their network. Otherwise every request on one waits for its timeout.
    .pingInterval(Duration.ofSeconds(10))
    .build()
