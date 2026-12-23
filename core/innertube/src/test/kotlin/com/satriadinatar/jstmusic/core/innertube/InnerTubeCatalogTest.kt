package com.satriadinatar.jstmusic.core.innertube

import com.satriadinatar.jstmusic.core.model.MusicException
import com.satriadinatar.jstmusic.core.model.RadioChip
import com.satriadinatar.jstmusic.core.model.SearchFilter
import com.satriadinatar.jstmusic.core.model.SearchHit
import com.satriadinatar.jstmusic.core.model.SearchOverview
import com.satriadinatar.jstmusic.core.model.SearchSuggestion
import com.satriadinatar.jstmusic.core.model.SearchSuggestions
import com.satriadinatar.jstmusic.core.model.Track
import kotlinx.coroutines.test.runTest
import mockwebserver3.Dispatcher
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import mockwebserver3.RecordedRequest
import okhttp3.OkHttpClient
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test

class InnerTubeCatalogTest {
    private val server = MockWebServer()
    private val requests = mutableListOf<Pair<RecordedRequest, String>>()

    /** Answers by a piece of the request body; the first match wins. */
    private val answers = linkedMapOf<String, MockResponse>()
    private lateinit var catalog: InnerTubeCatalog
    private lateinit var lyrics: YouTubeLyricsProvider

    @Before
    fun setUp() {
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                if (request.url.encodedPath == "/") {
                    return MockResponse(body = """{"INNERTUBE_CLIENT_VERSION":"9.9","VISITOR_DATA":"visitor"}""")
                }
                val body = request.body?.utf8().orEmpty()
                synchronized(requests) { requests += request to body }
                return answers.entries.firstOrNull { it.key in body }?.value ?: MockResponse(code = 500)
            }
        }
        server.start()
        val config = InnerTubeConfig(musicOrigin = server.url("/"), playerOrigin = server.url("/"))
        val session = InnerTubeSession(OkHttpClient(), config)
        catalog = InnerTubeCatalog(session)
        lyrics = YouTubeLyricsProvider(session)
    }

    @After
    fun tearDown() = server.close()

    @Test
    fun `sends anonymous web requests`() = runTest {
        answer(""""input":"tulus"""", suggestionsResponse())

        catalog.suggestions("tulus")

        val (request, body) = requests.single()
        assertEquals("/youtubei/v1/music/get_search_suggestions", request.url.encodedPath)
        assertEquals("67", request.headers["X-YouTube-Client-Name"])
        assertEquals("9.9", request.headers["X-YouTube-Client-Version"])
        assertEquals("visitor", request.headers["X-Goog-Visitor-Id"])
        assertEquals(InnerTubeSession.CONSENT_COOKIE, request.headers["Cookie"])
        assertNull(request.headers["Authorization"])
        assertTrue(""""clientName":"WEB_REMIX"""" in body)
        assertTrue(""""gl":"ID"""" in body)
    }

    @Test
    fun `reads suggested queries and hits`() = runTest {
        answer(
            """"input":"""",
            suggestionsResponse(
                """{"historySuggestionRenderer":{"suggestion":${runs(plain("reality club"))}}}""",
                """{"searchSuggestionRenderer":{"suggestion":${runs(plain("reality "), plain("show"))}}}""",
                songRow("v1", "Love Epiphany", runs(plain("Song"), dot, artist("Reality Club"))),
                cardRow("UC1", "ARTIST", "Reality Club", "Artist"),
            ),
        )

        val result = catalog.suggestions("reality")

        assertEquals(
            listOf(SearchSuggestion("reality club", isHistory = true), SearchSuggestion("reality show")),
            result.queries,
        )
        assertEquals(listOf("v1", "UC1"), result.hits.map { it.id })
    }

    @Test
    fun `blank input asks nothing`() = runTest {
        assertEquals(SearchSuggestions(), catalog.suggestions(" "))
        assertEquals(SearchOverview(), catalog.searchOverview(" "))
        assertTrue(catalog.search(" ", SearchFilter.SONGS).hits.isEmpty())
        assertTrue(requests.isEmpty())
    }

    @Test
    fun `overview combines the page with the Songs search and suggestions`() = runTest {
        answer(SONGS, searchResponse(shelf(songRow("o1", "Yellow Submarine", runs(artist("Beatles"))))))
        answer(""""input":"""", suggestionsResponse(songRow("s1", "Yellow", runs(artist("Coldplay")))))
        answer(""""query":"colpday yelow"""", overviewPage())

        val overview = catalog.searchOverview(" colpday yelow ")

        assertEquals("coldplay yellow", overview.showingFor)
        assertNull(overview.didYouMean)
        // The card is a re-upload, but no suggestion contains the misspelled words either.
        assertEquals("upload", overview.topResult?.id)
        assertEquals(listOf("o1"), overview.songs.map { it.id })
        assertEquals(listOf("UC1"), overview.artists.map { it.id })
        assertEquals(listOf("MPREb_1"), overview.albums.map { it.id })
        assertEquals(listOf("VL1"), overview.playlists.map { it.id })
    }

    @Test
    fun `overview promotes the official song`() = runTest {
        answer(SONGS, searchResponse(shelf(songRow("o1", "Clocks", runs(artist("Coldplay"))))))
        answer(""""input":"""", suggestionsResponse(songRow("s1", "Yellow", runs(artist("Coldplay")))))
        answer(""""query":"coldplay yellow"""", overviewPage())

        val overview = catalog.searchOverview("coldplay yellow")

        assertEquals("s1", overview.topResult?.id)
        assertEquals(listOf("o1"), overview.songs.map { it.id })
    }

    @Test
    fun `overview survives a failing Songs search`() = runTest {
        answers[SONGS] = MockResponse(code = 500)
        answer(""""query":"""", overviewPage())

        val overview = catalog.searchOverview("coldplay yellow")

        val top = (overview.topResult as SearchHit.Song).track
        assertEquals(Track("upload", "Yellow", "Someone", durationMs = 273_000), top)
        assertEquals(listOf("cover"), overview.songs.map { it.id })
    }

    @Test
    fun `reads an unapplied correction`() = runTest {
        val hint = """{"itemSectionRenderer":{"contents":[{"didYouMeanRenderer":{"correctedQuery":${runs(plain("daft punk"))}}}]}}"""
        answer(""""query":"daf punk"}""", searchResponse(hint))

        assertEquals("daft punk", catalog.searchOverview("daf punk").didYouMean)
    }

    @Test
    fun `follows filtered search pages in every shape`() = runTest {
        answer(""""query":"tulus"""", searchResponse(shelf(cardRow("MPREb_1", "ALBUM", "A", ""), extra = nextShelfPage("t1"))))
        answer(
            """"continuation":"t1"""",
            """{"continuationContents":{"musicShelfContinuation":{${nextShelfPage("t2")}"contents":[
                ${cardRow("MPREb_2", "ALBUM", "B", "")},${cardRow("UC1", "ARTIST", "C", "")}]}}}""",
        )
        answer(""""continuation":"t2"""", appendedResponse(cardRow("MPREb_3", "ALBUM", "D", ""), nextRow("t3")))
        answer(
            """"continuation":"t3"""",
            """{"continuationContents":{"sectionListContinuation":{"contents":[
                ${shelf(cardRow("MPREb_4", "ALBUM", "E", ""))}]}}}""",
        )

        val ids = mutableListOf<String>()
        var token: String? = null
        do {
            val page = catalog.search("tulus", SearchFilter.ALBUMS, token)
            ids += page.hits.map { it.id }
            token = page.continuation
        } while (token != null)

        assertEquals(listOf("MPREb_1", "MPREb_2", "MPREb_3", "MPREb_4"), ids)
    }

    @Test
    fun `song search leads with a matching suggestion`() = runTest {
        answer(""""input":"""", suggestionsResponse(songRow("s1", "Pelangi", runs(artist("Hivi!")))))
        answer(SONGS, searchResponse(shelf(songRow("a", "Rahasia", runs(artist("Nidji"))), extra = nextShelfPage("t"))))

        val page = catalog.search("pelangi hivi", SearchFilter.SONGS)

        assertEquals(listOf("s1", "a"), page.hits.map { it.id })
        assertEquals("t", page.continuation)
    }

    @Test
    fun `playlist search mixes in community lists and survives without them`() = runTest {
        answer("EgeKAQQoADgB", searchResponse(shelf(cardRow("VL1", "PLAYLIST", "Phonk", ""), extra = nextShelfPage("f"))))
        val community = searchResponse(shelf(cardRow("VL2", "PLAYLIST", "Lagu Santai", ""), extra = nextShelfPage("c")))
        answer("EgeKAQQoAEAB", community)

        val page = catalog.search("lagu santai", SearchFilter.PLAYLISTS)
        assertEquals(listOf("VL2", "VL1"), page.hits.map { it.id })
        assertEquals("c", page.continuation)

        answers["EgeKAQQoAEAB"] = MockResponse(code = 500)
        val featuredOnly = catalog.search("lagu santai", SearchFilter.PLAYLISTS)
        assertEquals(listOf("VL1"), featuredOnly.hits.map { it.id })
        assertEquals("f", featuredOnly.continuation)
    }

    @Test
    fun `unfiltered search is refused`() = runTest {
        try {
            catalog.search("x", SearchFilter.ALL)
            fail("Expected an exception")
        } catch (_: IllegalArgumentException) {
            assertTrue(requests.isEmpty())
        }
    }

    @Test
    fun `follows a playlist past pages without playable songs`() = runTest {
        val header = """{"title":${runs(plain("Mix"))},"subtitle":${runs(plain("Playlist"))},"straplineTextOne":${runs(plain("Owner"))}}"""
        answer("VLx", collectionResponse(header, songRow("a", "A", "{}"), nextRow("t1")))
        answer("t1", appendedResponse(songRow("gone", "Gone", "{}", extra = GREYED_OUT), nextRow("t2")))
        answer("t2", appendedResponse(songRow("a", "A", "{}"), songRow("b", "B", "{}")))

        val tracks = catalog.tracks("VLx")

        assertEquals(listOf("a", "b"), tracks.map { it.id })
        // The owner of a playlist is not the artist of its songs.
        assertEquals(UNKNOWN_ARTIST, tracks.first().artist)
        assertNull(tracks.first().album)
    }

    @Test
    fun `stops when a playlist repeats its token`() = runTest {
        answer("VLx", collectionResponse("{}", songRow("a", "A", "{}"), nextRow("t1")))
        answer("t1", appendedResponse(songRow("b", "B", "{}"), nextRow("t1")))

        assertEquals(listOf("a", "b"), catalog.tracks("VLx").map { it.id })
        assertEquals(2, requests.size)
    }

    @Test
    fun `reports a playlist page that fails instead of cutting the list`() = runTest {
        answer("VLx", collectionResponse("{}", songRow("a", "A", "{}"), nextRow("t1")))
        try {
            catalog.tracks("VLx")
            fail("Expected an exception")
        } catch (e: MusicException.Http) {
            assertEquals(500, e.code)
        }
    }

    @Test
    fun `album songs take artist, album and cover from the header`() = runTest {
        val header = """{"title":${runs(plain("Manusia"))},"subtitle":${runs(plain("Album"), dot, plain("2022"))},
            ${thumbnail("https://img.example.com/cover")}"straplineTextOne":${runs(artist("Tulus"))}}"""
        answer(
            "MPREb_x",
            collectionResponse(
                header,
                songRow("a", "Kelana", "{}", runs(plain("9.4M plays")), extra = fixedColumn("3:12")),
                songRow("b", "Duet", runs(artist("Tulus"), plain(" & "), artist("Guest"))),
            ),
        )

        val tracks = catalog.tracks("MPREb_x")

        assertEquals(Track("a", "Kelana", "Tulus", "Manusia", 192_000, "https://img.example.com/cover"), tracks[0])
        assertEquals("Tulus & Guest", tracks[1].artist)
    }

    @Test
    fun `artist opens the playlist with all songs`() = runTest {
        val showAll = """"bottomEndpoint":{"browseEndpoint":{"browseId":"VLall","params":"p"}},"""
        answer("UCx", artistResponse(shelf(songRow("a", "A", "{}"), extra = showAll)))
        answer("VLall", collectionResponse("{}", songRow("a", "A", "{}"), songRow("b", "B", "{}")))

        assertEquals(listOf("a", "b"), catalog.tracks("UCx").map { it.id })
        assertTrue(""""params":"p"""" in requests.last().second)
    }

    @Test
    fun `artist without a full list keeps the top songs`() = runTest {
        answer("UCx", artistResponse(shelf(songRow("a", "A", "{}"))))
        assertEquals(listOf("a"), catalog.tracks("UCx").map { it.id })
    }

    @Test
    fun `reports pages that are not what they should be`() = runTest {
        answer("VLx", "{}")
        answer(""""query":"""", "{}")
        for (call in listOf<suspend () -> Unit>({ catalog.tracks("VLx") }, { catalog.searchOverview("x") })) {
            try {
                call()
                fail("Expected an exception")
            } catch (_: MusicException.InvalidResponse) {
                // Expected.
            }
        }
    }

    @Test
    fun `radio leaves out the seed and uploads and follows pages up to the limit`() = runTest {
        val wrapped = """{"playlistPanelVideoWrapperRenderer":{"primaryRenderer":${panelItem("b", "B", artist("X"), type = "OMV")}}}"""
        answer(
            """"RDAMVMseed"""",
            radioResponse("", listOf(panelItem("seed", "S"), panelItem("a", "A"), panelItem("u", "U", type = "UGC"), wrapped), "t1"),
        )
        answer("t1", radioContinuation(listOf(panelItem("a", "A"), panelItem("c", "C"), panelItem("d", "D")), "t2"))

        assertEquals(listOf("a", "b", "c"), catalog.radio("seed", limit = 3).tracks.map { it.id })
        assertEquals(2, requests.size)

        // The third page fails, which only makes the station shorter.
        assertEquals(listOf("a", "b", "c", "d"), catalog.radio("seed").tracks.map { it.id })
    }

    @Test
    fun `radio falls back to uploads`() = runTest {
        answer("RDAMVMseed", radioResponse("", listOf(panelItem("seed", "S"), panelItem("u", "U", type = "UGC"))))
        assertEquals(listOf("u"), catalog.radio("seed").tracks.map { it.id })
    }

    @Test
    fun `radio reads chips and tunes to one`() = runTest {
        fun chip(title: String, rest: String) = """{"chipCloudChipRenderer":{"text":${runs(plain(title))}$rest}}"""
        val watch = """"watchEndpoint":{"playlistId":"RDATx","params":"familiar"}"""
        val chips = listOf(
            chip("Save", ""","navigationEndpoint":{"modalEndpoint":{}}"""),
            chip("All", ""","isSelected":true"""),
            chip("Familiar", ""","navigationEndpoint":{"queueUpdateCommand":{"fetchContentsCommand":{$watch}}}"""),
            chip("Discover", ""","navigationEndpoint":{$watch}"""),
        ).joinToString(",")
        answer("RDAMVMseed", radioResponse(chips, listOf(panelItem("a", "A"))))
        answer(""""playlistId":"RDATx"""", radioResponse(chips, listOf(panelItem("b", "B"))))

        val station = catalog.radio("seed")
        assertEquals(
            listOf(
                RadioChip("All", isSelected = true),
                RadioChip("Familiar", "familiar", "RDATx"),
                RadioChip("Discover", "familiar", "RDATx"),
            ),
            station.chips,
        )

        assertEquals(listOf("b"), catalog.radio("seed", station.chips[1]).tracks.map { it.id })
        assertTrue(""""params":"familiar"""" in requests.last().second)
    }

    @Test
    fun `reads the Lyrics tab`() = runTest {
        answer(""""videoId":"v"""", lyricsTab("""{"browseEndpoint":{"browseId":"MPLYt_1"}}"""))
        answer(
            "MPLYt_1",
            """{"contents":{"sectionListRenderer":{"contents":[{"musicDescriptionShelfRenderer":
                {"description":${runs(plain("First line\\r\\n\\r\\nSecond line"))}}}]}}}""",
        )

        val found = lyrics.find(Track("v", "Song", "Someone"))!!

        assertEquals(listOf("First line", "", "Second line"), found.lines.map { it.text })
        assertEquals(false, found.isSynced)
        assertEquals("YouTube Music", found.source)
    }

    @Test
    fun `finds no lyrics without a tab or text`() = runTest {
        answer(""""videoId":"none"""", lyricsTab("null"))
        answer(""""videoId":"empty"""", lyricsTab("""{"browseEndpoint":{"browseId":"MPLYt_1"}}"""))
        answer("MPLYt_1", """{"contents":{"messageRenderer":{}}}""")

        assertNull(lyrics.find(Track("none", "Song", "Someone")))
        assertNull(lyrics.find(Track("empty", "Song", "Someone")))
    }

    private fun answer(bodyPart: String, json: String) {
        answers[bodyPart] = MockResponse(body = json)
    }

    private fun lyricsTab(endpoint: String) =
        """{"contents":{"singleColumnMusicWatchNextResultsRenderer":{"tabbedRenderer":{"watchNextTabbedResultsRenderer":
           {"tabs":[{"tabRenderer":{}},{"tabRenderer":{"endpoint":$endpoint}}]}}}}}"""

    /** A re-upload as Top result, a cover as only song, and one card of each kind. */
    private fun overviewPage() = searchResponse(
        """{"itemSectionRenderer":{"contents":[{"showingResultsForRenderer":{"correctedQuery":${runs(plain("coldplay yellow"))}}}]}}""",
        """{"musicCardShelfRenderer":{
            "title":{"runs":[{"text":"Yellow","navigationEndpoint":{"watchEndpoint":{"videoId":"upload"}}}]},
            "subtitle":${runs(plain("Video"), dot, artist("Someone"), dot, plain("1.4B views"), dot, plain("4:33"))},
            "contents":[${songRow("cover", "Yellow (cover)", runs(plain("Fan"), dot, plain("49M views")))}]}}""",
        shelf(cardRow("UC1", "ARTIST", "Coldplay", "Artist"), cardRow("MPREb_1", "ALBUM", "Parachutes", "Album")),
        shelf(cardRow("VL1", "PLAYLIST", "Best of", "Playlist"), cardRow("UC2", "USER_CHANNEL", "Fan", "Profile")),
    )

    private companion object {
        /** Start of the `params` of the Songs filter. */
        const val SONGS = "EgWKAQIIAWoQ"
    }
}
