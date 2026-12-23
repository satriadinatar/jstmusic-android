package com.satriadinatar.jstmusic.core.innertube

import com.satriadinatar.jstmusic.core.model.SearchHit
import com.satriadinatar.jstmusic.core.model.Track
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RenderersTest {
    @Test
    fun `reads a full song row`() {
        val badge = """"badges":[{"musicInlineBadgeRenderer":{"icon":{"iconType":"MUSIC_EXPLICIT_BADGE"}}}],"""
        val row = songRow(
            "v1", "Pelangi",
            runs(artist("Hivi!"), dot, album("Kereta Kencan"), dot, plain("4:26")),
            runs(plain("311K plays")),
            extra = badge + thumbnail("https://img.example.com/a"),
        )

        assertEquals(
            Track("v1", "Pelangi", "Hivi!", "Kereta Kencan", 266_000, "https://img.example.com/a", isExplicit = true),
            track(row),
        )
    }

    @Test
    fun `keeps every artist of a song together`() {
        val row = songRow(
            "v", "Adu Rayu",
            runs(plain("Song"), dot, artist("Yovie"), plain(", "), artist("Tulus"), plain(" & "), artist("Glenn")),
        )
        assertEquals("Yovie, Tulus & Glenn", track(row)?.artist)
    }

    @Test
    fun `finds album and duration in columns of their own`() {
        val suggestion = songRow(
            "v", "Hati-Hati di Jalan",
            runs(plain("Song"), dot, artist("Tulus"), dot, plain("334M plays")),
            runs(album("Manusia")),
        )
        assertEquals("Tulus" to "Manusia", track(suggestion)?.let { it.artist to it.album })

        val playlistRow = songRow("v", "Rasa Ini", runs(artist("Vierra")), runs(plain("4:36")), "{}")
        assertEquals(276_000L, track(playlistRow)?.durationMs)
        assertNull(track(playlistRow)?.album)

        val albumRow = songRow("v", "Kelana", "{}", runs(plain("9.4M plays")), extra = fixedColumn("1:03:12"))
        assertEquals(3_792_000L, track(albumRow)?.durationMs)
        assertNull(track(albumRow)?.album)
    }

    @Test
    fun `never reads counts as artist or album`() {
        for (count in listOf("35K likes", "1.2M views", "1 view", "334M plays", "No views", "1,204 views")) {
            val afterArtist = track(songRow("v", "Song", runs(plain("Someone"), dot, plain(count))))
            assertEquals(count, "Someone", afterArtist?.artist)
            assertNull(count, afterArtist?.album)

            val alone = track(songRow("v", "Song", runs(plain(count), dot, plain("35K likes"))))
            assertEquals(count, UNKNOWN_ARTIST, alone?.artist)
            assertNull(count, alone?.album)

            val single = track(songRow("v", "Song", runs(plain("Video • Someone • $count • 4:33"))))
            assertEquals(count, Track("v", "Song", "Someone", durationMs = 273_000), single)
        }
    }

    @Test
    fun `years and dates are not albums or artists`() {
        assertNull(track(songRow("v", "Song", runs(artist("Tulus"), dot, plain("2016"))))?.album)

        val episode = track(songRow("v", "Talk", runs(plain("May 18, 2021"), dot, link("Radio", "UC1", "USER_CHANNEL"))))
        assertEquals("Radio", episode?.artist)
        assertNull(episode?.album)
    }

    @Test
    fun `names that look like labels or numbers survive when they are links`() {
        val row = track(songRow("v", "Shake It Off", runs(artist("Single"), dot, album("1989"))))
        assertEquals("Single" to "1989", row?.let { it.artist to it.album })
    }

    @Test
    fun `leaves out songs that cannot be played`() {
        assertNull(track(songRow("v", "Gone", runs(plain("Someone")), extra = GREYED_OUT)))
        assertNull(track(songRow("", "No id", runs(plain("Someone")))))
        assertNull(panelTrack(panelItem("v", "Gone", extra = """"unplayableText":${runs(plain("Unavailable"))},""")))
    }

    @Test
    fun `reads radio entries`() {
        val item = panelItem("v", "Monokrom", artist("Tulus"), dot, album("Monokrom"), dot, plain("2016"))
        assertEquals(Track("v", "Monokrom", "Tulus", "Monokrom", 215_000), panelTrack(item))

        val video = panelItem("v", "Pelangi", artist("Hivi!"), dot, plain("640K views"), dot, plain("3.8K likes"))
        assertEquals("Hivi!" to null, panelTrack(video)?.let { it.artist to it.album })
    }

    @Test
    fun `tells cards apart and skips profiles`() {
        val album = hit(cardRow("MPREb_1", "ALBUM", "Manusia", "Album • Tulus • 2022")) as SearchHit.Card
        assertEquals(SearchHit.Kind.ALBUM, album.kind)
        assertEquals("Tulus • 2022", album.subtitle)

        val artist = hit(cardRow("UC1", "ARTIST", "Tulus", "Artist • 50.6M monthly audience")) as SearchHit.Card
        assertEquals(SearchHit.Kind.ARTIST, artist.kind)
        assertEquals("Artist • 50.6M monthly audience", artist.subtitle)

        val playlist = hit(cardRow("VL1", "PLAYLIST", "Hits", "Playlist • Someone • 1.3M views")) as SearchHit.Card
        assertEquals(SearchHit.Kind.PLAYLIST, playlist.kind)
        assertEquals("Playlist • Someone", playlist.subtitle)

        assertNull(hit(cardRow("UC2", "USER_CHANNEL", "Someone", "Profile • @someone")))
        assertTrue(hit(songRow("v", "Song", runs(plain("Someone")))) is SearchHit.Song)
    }

    @Test
    fun `parses durations strictly`() {
        assertEquals(248_000L, Renderers.durationMs("4:08"))
        assertEquals(3_661_000L, Renderers.durationMs("1:01:01"))
        for (text in listOf("", "4", "4:", ":08", "a:08", "-1:08", "1:2:3:4")) assertNull(text, Renderers.durationMs(text))
    }

    private fun track(row: String) =
        Renderers.track(Json.parseToJsonElement(row).at("musicResponsiveListItemRenderer"))

    private fun hit(row: String) = Renderers.hit(Json.parseToJsonElement(row).at("musicResponsiveListItemRenderer"))

    private fun panelTrack(item: String) =
        Renderers.panelTrack(Json.parseToJsonElement(item).at("playlistPanelVideoRenderer"))
}
