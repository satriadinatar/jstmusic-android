package com.satriadinatar.jstmusic.core.innertube

import com.satriadinatar.jstmusic.core.model.SearchHit
import com.satriadinatar.jstmusic.core.model.SearchOverview
import com.satriadinatar.jstmusic.core.model.Track
import org.junit.Assert.assertEquals
import org.junit.Test

class SearchRankingTest {
    private val pelangi = Track("o1", "Pelangi (Live)", "Hivi!")
    private val tehHijau = Track("o2", "Teh Hijau", "Tulus")
    private val official = listOf(pelangi, tehHijau)

    private fun refine(top: SearchHit?, query: String, songs: List<Track> = official) =
        SearchRanking.refine(SearchOverview(topResult = top), query, songs)

    @Test
    fun `replaces an unrelated or re-uploaded top result with the official song`() {
        val reupload = Track("v1", "Pelangi - Hivi! (slowed+reverb)", "boo")
        for (weak in listOf(tehHijau, reupload)) {
            val result = refine(SearchHit.Song(weak), "pelangi hivi")
            assertEquals("o1", result.topResult?.id)
            assertEquals(listOf("o2"), result.songs.map { it.id })
        }
    }

    @Test
    fun `keeps a matching card and a top result nothing beats`() {
        val artist = SearchHit.Card("UC1", SearchHit.Kind.ARTIST, "HIVI!", "Artist")
        assertEquals(artist, refine(artist, "hivi").topResult)
        assertEquals("o2", refine(SearchHit.Song(tehHijau), "some lyric line").topResult?.id)
    }

    @Test
    fun `changes nothing without official songs`() {
        val overview = SearchOverview(topResult = SearchHit.Song(tehHijau), songs = official)
        assertEquals(overview, SearchRanking.refine(overview, "pelangi", emptyList()))
    }

    @Test
    fun `ranks by the corrected query`() {
        val overview = SearchOverview(showingFor = "pelangi hivi")
        assertEquals("o1", SearchRanking.refine(overview, "plangi hvi", official).topResult?.id)
    }

    @Test
    fun `puts songs matching more words first`() {
        val songs = listOf(
            Track("a", "Jatuh Suka", "Tulus"),
            Track("b", "Main", "HIVI!"),
            Track("c", "Pelangi (Live)", "Hivi!"),
            Track("d", "Pelangi", "Khareez"),
        )
        val result = refine(null, "pelangi hivi", songs)
        assertEquals("c", result.topResult?.id)
        assertEquals(listOf("b", "d", "a"), result.songs.map { it.id })
    }

    @Test
    fun `leads with matching suggestions`() {
        val suggested = listOf(
            Track("s1", "Pelangi (Live)", "Hivi!"),
            Track("s2", "Pelangi", "Hivi!"),
            Track("s3", "Mata Ke Hati", "Hivi!"),
            Track("s4", "Pelangi Hivi", UNKNOWN_ARTIST),
        )
        val search = listOf(Track("a", "Jatuh Suka", "Tulus"), suggested[0].copy(durationMs = 266_000))
        val merged = SearchRanking.mergeSongs(search, suggested, "pelangi hivi")
        assertEquals(listOf("s1", "s2", "a"), merged.map { it.id })
        assertEquals("the search result knows the duration", 266_000, merged[0].durationMs)
    }

    @Test
    fun `ignores accents and case`() {
        val songs = listOf(Track("a", "Other", "Someone"), Track("b", "Halo", "Beyoncé"))
        assertEquals("b", refine(null, "BEYONCE halo", songs).topResult?.id)
    }

    @Test
    fun `mixes playlists by matching title`() {
        fun playlist(id: String, title: String) = SearchHit.Card(id, SearchHit.Kind.PLAYLIST, title, "")
        val merged = SearchRanking.mergePlaylists(
            listOf(playlist("f1", "Beast Mode Phonk"), playlist("f2", "Santai Sore")),
            listOf(playlist("c1", "Lagu Santai 2026"), playlist("f2", "Santai Sore")),
            "lagu santai",
        )
        assertEquals(listOf("c1", "f2", "f1"), merged.map { it.id })
    }
}
