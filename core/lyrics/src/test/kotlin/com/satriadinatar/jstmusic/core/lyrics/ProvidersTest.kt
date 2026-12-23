package com.satriadinatar.jstmusic.core.lyrics

import com.satriadinatar.jstmusic.core.model.LyricLine
import com.satriadinatar.jstmusic.core.model.LyricsProvider
import com.satriadinatar.jstmusic.core.model.Track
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
import java.io.IOException

class ProvidersTest {
    private val server = MockWebServer()
    private val requests = mutableListOf<RecordedRequest>()

    /** Answers by path; anything else is unknown. */
    private val answers = mutableMapOf<String, MockResponse>()
    private lateinit var lrcLib: LyricsProvider
    private lateinit var unison: LyricsProvider

    private val song = Track("video1", "Get Lucky (Official Audio)", "Daft Punk, Pharrell Williams", durationMs = 248_400)

    @Before
    fun setUp() {
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                synchronized(requests) { requests += request }
                return answers[request.url.encodedPath] ?: MockResponse(code = 404, body = """{"code":"NOT_FOUND"}""")
            }
        }
        server.start()
        lrcLib = LrcLibLyricsProvider(OkHttpClient(), server.url("/"))
        unison = UnisonLyricsProvider(OkHttpClient(), server.url("/"))
    }

    @After
    fun tearDown() = server.close()

    @Test
    fun `LRCLIB looks up the exact song`() = runTest {
        answer("/api/get", """{"syncedLyrics":"[00:05.00]Up all night","plainLyrics":"Up all night"}""")

        val lyrics = lrcLib.find(song)!!

        assertEquals(listOf(LyricLine(5_000, "Up all night")), lyrics.lines)
        assertEquals("LRCLib", lyrics.source)
        val request = requests.single()
        assertEquals("Get Lucky", request.url.queryParameter("track_name"))
        assertEquals("Daft Punk", request.url.queryParameter("artist_name"))
        assertEquals("248", request.url.queryParameter("duration"))
        assertEquals("JstMusic-Android", request.headers["User-Agent"])
    }

    @Test
    fun `LRCLIB search prefers synced lyrics, then the closest length`() = runTest {
        answer(
            "/api/search",
            """[{"duration":248,"syncedLyrics":null,"plainLyrics":"plain"},
                {"duration":400,"syncedLyrics":"[00:01.00]long"},
                {"duration":250.5,"syncedLyrics":"[00:01.00]close"}]""",
        )
        assertEquals("close", lrcLib.find(song)?.lines?.single()?.text)
    }

    @Test
    fun `LRCLIB returns plain lyrics when there is nothing better`() = runTest {
        answer("/api/get", """{"syncedLyrics":"","plainLyrics":"One\nTwo"}""")
        assertFalse(lrcLib.find(song)!!.isSynced)
    }

    @Test
    fun `LRCLIB tells unknown songs from failures`() = runTest {
        assertNull(lrcLib.find(song))
        answer("/api/search", "[]")
        assertNull(lrcLib.find(song))

        answers["/api/get"] = MockResponse(code = 503)
        assertFails("HTTP 503") { lrcLib.find(song) }

        answer("/api/search", """[{"plainLyrics":"found"}]""")
        assertEquals("found", lrcLib.find(song)?.lines?.single()?.text)
    }

    @Test
    fun `Unison reads every format`() = runTest {
        answer("/lyrics", """{"success":true,"data":{"format":"lrc","lyrics":"[00:01.00]a"}}""")
        assertTrue(unison.find(song)!!.isSynced)
        assertEquals("video1", requests.last().url.queryParameter("v"))
        assertEquals("Get Lucky", requests.last().url.queryParameter("song"))

        answer("/lyrics", """{"data":{"format":"ttml","lyrics":"<p begin=\"2.5\">b</p>"}}""")
        assertEquals(listOf(LyricLine(2_500, "b")), unison.find(song)?.lines)

        answer("/lyrics", """{"data":{"format":"plain","lyrics":"c"}}""")
        assertFalse(unison.find(song)!!.isSynced)

        answer("/lyrics", """{"data":{"format":"new","lyrics":"d"}}""")
        assertNull(unison.find(song))
    }

    @Test
    fun `failures do not reveal the request or the response`() = runTest {
        assertNull(unison.find(song))
        answers["/lyrics"] = MockResponse(code = 500)
        assertFails("HTTP 500") { unison.find(song) }
        answer("/lyrics", "<html>secret")
        assertFails("Unexpected response") { unison.find(song) }
    }

    private fun answer(path: String, json: String) {
        answers[path] = MockResponse(body = json)
    }

    private suspend fun assertFails(message: String, block: suspend () -> Unit) {
        try {
            block()
        } catch (e: IOException) {
            val trace = e.stackTraceToString()
            assertTrue(message in e.message.orEmpty())
            assertFalse("Lucky" in trace || "secret" in trace)
            return
        }
        fail("Expected an exception")
    }
}
