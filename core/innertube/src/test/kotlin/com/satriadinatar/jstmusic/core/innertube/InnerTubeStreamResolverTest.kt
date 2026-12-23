package com.satriadinatar.jstmusic.core.innertube

import com.satriadinatar.jstmusic.core.model.MusicException
import kotlinx.coroutines.test.runTest
import mockwebserver3.Dispatcher
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import mockwebserver3.RecordedRequest
import okhttp3.OkHttpClient
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test

class InnerTubeStreamResolverTest {
    private val server = MockWebServer()
    private val requests = mutableListOf<Pair<RecordedRequest, String>>()

    /** `/player` answers by client name. */
    private val players = mutableMapOf<String, MockResponse>()
    private lateinit var resolver: InnerTubeStreamResolver

    @Before
    fun setUp() {
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                val body = request.body?.utf8().orEmpty()
                synchronized(requests) { requests += request to body }
                return when (request.url.encodedPath) {
                    "/" -> ok("""{"INNERTUBE_CLIENT_VERSION":"9.9","VISITOR_DATA":"visitor"}""")
                    "/master" -> ok(MASTER)
                    "/youtubei/v1/player" -> players.entries.first { it.key in body }.value
                    else -> MockResponse(code = 404)
                }
            }
        }
        server.start()
        val config = InnerTubeConfig(musicOrigin = server.url("/"), playerOrigin = server.url("/"))
        resolver = InnerTubeStreamResolver(InnerTubeSession(OkHttpClient(), config))
    }

    @After
    fun tearDown() = server.close()

    @Test
    fun `prefers the audio-only playlist and keeps the progressive URL`() = runTest {
        players["VISIONOS"] = ok(playable(hls = true))

        val stream = resolver.resolve("video")

        assertEquals("https://media.example.com/audio-en", stream.hlsUrl)
        assertEquals("https://media.example.com/140", stream.progressiveUrl)
        assertEquals(213_000, stream.durationMs)
        assertEquals(-2.5, stream.loudnessDb!!, 0.001)
        assertEquals(WEB_USER_AGENT, stream.userAgent)
    }

    @Test
    fun `sends the visitor id and never asks for the home page twice`() = runTest {
        players["VISIONOS"] = ok(playable(hls = false))

        assertNull(resolver.resolve("video").hlsUrl)
        resolver.resolve("video")

        assertEquals(1, requests.count { it.first.url.encodedPath == "/" })
        val (request, body) = requests.last()
        assertEquals("visitor", request.headers["X-Goog-Visitor-Id"])
        assertEquals("101", request.headers["X-YouTube-Client-Name"])
        assertTrue(""""videoId":"video"""" in body)
    }

    @Test
    fun `retries as the producer app when visionOS is refused`() = runTest {
        players["VISIONOS"] = ok("""{"playabilityStatus":{"status":"UNPLAYABLE","reason":"No"}}""")
        players["IOS_PRODUCER"] = ok(playable(hls = false))

        assertTrue("youtubeproducer" in resolver.resolve("video").userAgent)
    }

    @Test
    fun `reports why a song cannot be played`() = runTest {
        players["VISIONOS"] = ok("""{"playabilityStatus":{"status":"ERROR","reason":"Gone"}}""")
        players["IOS_PRODUCER"] = ok("""{"playabilityStatus":{"status":"ERROR","reason":"Gone"}}""")

        try {
            resolver.resolve("video")
            fail("Expected an exception")
        } catch (e: MusicException.Unplayable) {
            assertEquals("Gone", e.message)
        }
    }

    @Test
    fun `reports HTTP errors and unreadable bodies`() = runTest {
        players["VISIONOS"] = MockResponse(code = 429, body = """{"error":{"message":"Slow down"}}""")
        try {
            resolver.resolve("video")
            fail("Expected an exception")
        } catch (e: MusicException.Http) {
            assertEquals(429, e.code)
            assertEquals("HTTP 429: Slow down", e.message)
        }

        players["VISIONOS"] = ok("<html>")
        try {
            resolver.resolve("video")
            fail("Expected an exception")
        } catch (_: MusicException.InvalidResponse) {
            // Expected.
        }
    }

    @Test
    fun `recognises the original audio track`() {
        assertTrue(StreamFormats.isOriginalAudio("ChEKBWFjb250EghvcmlnaW5hbAoNCgRsYW5nEgVlbi1VUw"))
        assertFalse(StreamFormats.isOriginalAudio("Cg8KBWFjb250EgZkdWJiZWQKCgoEbGFuZxICYXI"))
        assertFalse(StreamFormats.isOriginalAudio("not-valid-base64!!!"))
        assertFalse(StreamFormats.isOriginalAudio(null))
    }

    private fun ok(body: String) = MockResponse(body = body)

    private fun playable(hls: Boolean): String {
        val manifest = if (hls) """"hlsManifestUrl":"${server.url("/master")}",""" else ""
        return """
            {"playabilityStatus":{"status":"OK"},
             "playerConfig":{"audioConfig":{"loudnessTargetLkfs":-14,"trackAbsoluteLoudnessLkfs":-16.5}},
             "streamingData":{$manifest"adaptiveFormats":[
               {"itag":251,"url":"https://media.example.com/251"},
               {"itag":140,"url":"https://media.example.com/dubbed","audioTrack":{"id":"id.3","audioIsDefault":false}},
               {"itag":140,"url":"https://media.example.com/140","approxDurationMs":"213000",
                "audioTrack":{"id":"en.4","audioIsDefault":true}}]}}
        """.trimIndent()
    }

    private companion object {
        val MASTER = """
            #EXTM3U
            #EXT-X-MEDIA:URI="https://media.example.com/low",TYPE=AUDIO,GROUP-ID="233",YT-EXT-AUDIO-CONTENT-ID="en.4"
            #EXT-X-MEDIA:URI="https://media.example.com/audio-id",TYPE=AUDIO,GROUP-ID="234",YT-EXT-AUDIO-CONTENT-ID="id.3"
            #EXT-X-MEDIA:URI="https://media.example.com/audio-en",TYPE=AUDIO,GROUP-ID="234",YT-EXT-AUDIO-CONTENT-ID="en.4"
        """.trimIndent()
    }
}
