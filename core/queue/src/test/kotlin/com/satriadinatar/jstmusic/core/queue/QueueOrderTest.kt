package com.satriadinatar.jstmusic.core.queue

import com.satriadinatar.jstmusic.core.model.QueueItem
import com.satriadinatar.jstmusic.core.model.Track
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class QueueOrderTest {
    private val songs = queue("a", "b", "c", "d", "e", "f")

    @Test
    fun `shuffle starts with the playing song and keeps every row`() {
        val shuffled = songs.shuffledAround(songs[2], recent = emptyList(), Random(1))

        assertSame(songs[2], shuffled.first())
        assertEquals(songs.toSet(), shuffled.toSet())
        assertEquals(songs.size, shuffled.size)
    }

    @Test
    fun `shuffle pushes recently played songs back`() {
        val many = queue(*Array(12) { "t$it" })

        for (seed in 0..100) {
            assertNotEquals("t1", many.shuffledAround(many[0], recent = listOf("t1"), Random(seed))[1].track.id)
        }
    }

    @Test
    fun `restoring undoes a shuffle`() {
        val shuffled = songs.shuffledAround(songs[1], recent = emptyList(), Random(3))

        assertEquals(songs, shuffled.restored(songs[1], songs.map { it.id }))
    }

    @Test
    fun `restoring keeps rows added later and drops removed ones`() {
        val added = item("x")
        val shuffled = listOf(songs[3], added, songs[1], songs[0])

        assertEquals("a b d x", shuffled.restored(songs[3], songs.map { it.id }).ids())
    }

    @Test
    fun `restoring while an added song plays continues with the songs behind it`() {
        val added = item("x")
        val shuffled = listOf(songs[1], added, songs[3], songs[0], songs[2])

        assertEquals("a b x c d", shuffled.restored(added, songs.map { it.id }).ids())
        assertEquals("x a b c d", (listOf(added) + (shuffled - added)).restored(added, songs.map { it.id }).ids())
    }

    @Test
    fun `restoring leaves a playing radio song at the end`() {
        val radio = QueueItem(track("r"), isRecommended = true)
        val shuffled = listOf(songs[1], songs[0], radio)

        assertEquals("a b r", shuffled.restored(radio, songs.map { it.id }).ids())
    }

    @Test
    fun `reshuffle keeps played songs and the current one`() {
        val shuffled = songs.withUpcomingShuffled(songs[1], recent = emptyList(), Random(5))

        assertEquals(songs.take(2), shuffled.take(2))
        assertEquals(songs.toSet(), shuffled.toSet())
        assertNotEquals(songs, shuffled)
    }

    @Test
    fun `smart songs are mixed in without duplicates`() {
        val mixed = songs.withSmartSongs(songs[0], listOf("b", "r1", "r1", "r2", "r3").map(::track), interval = 2)

        assertEquals("a b c r1 d e r2 f", mixed.ids())
        assertTrue(mixed.filter { it.track.id.startsWith("r") }.all { it.isSmart && it.isRecommended })
    }

    @Test
    fun `a short queue gets smart songs at its end`() {
        val suggestions = List(20) { track("r$it") }

        assertEquals(1 + 10, queue("a").let { it.withSmartSongs(it[0], suggestions) }.size)
        assertEquals("a b r0", queue("a", "b").let { it.withSmartSongs(it[0], suggestions.take(1)) }.ids())
    }

    @Test
    fun `removing smart songs keeps radio songs and the playing one`() {
        val radio = QueueItem(track("radio"), isRecommended = true)
        val mixed = (songs + radio).withSmartSongs(songs[0], listOf("r1", "r2").map(::track))

        assertEquals("a b c d e f radio", mixed.withoutSmartSongs(songs[0]).ids())
        val playing = mixed.first { it.isSmart }
        assertEquals("a b c d r1 e f radio", mixed.withoutSmartSongs(playing).ids())
    }

    @Test
    fun `new upcoming songs keep what has played`() {
        val changed = songs.withUpcoming(songs[1], listOf("a", "b", "c", "x").map(::track))

        assertEquals("a b c x", changed.ids())
        assertEquals(songs.take(2), changed.take(2))
    }

    @Test
    fun `the same song twice stays two rows`() {
        val twice = queue("a", "b", "a")
        val playing = twice[2]

        val shuffled = twice.shuffledAround(playing, recent = emptyList(), Random(1))
        assertSame(playing, shuffled.first())
        assertEquals(3, shuffled.distinctBy { it.id }.size)
        assertEquals(twice, shuffled.restored(playing, twice.map { it.id }))
    }

    @Test
    fun `songs heard recently go last`() {
        val tracks = listOf("a", "b", "c", "d").map(::track)

        assertEquals("b d a c", tracks.unheardFirst(listOf("c", "a")).joinToString(" ") { it.id })
    }

    private fun track(id: String) = Track(id = id, title = id, artist = "artist $id")

    private fun item(id: String) = QueueItem(track(id))

    private fun queue(vararg ids: String) = ids.map(::item)

    private fun List<QueueItem>.ids() = joinToString(" ") { it.track.id }
}
