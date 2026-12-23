package com.satriadinatar.jstmusic.core.queue

import com.satriadinatar.jstmusic.core.model.QueueItem
import com.satriadinatar.jstmusic.core.model.Track
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test
import kotlin.random.Random

class DitheredShuffleTest {
    @Test
    fun `spreads artists and does not start with the previous one`() {
        val items = listOf("A" to "1", "A" to "1", "A" to "2", "B" to "3", "B" to "3", "C" to "4", "C" to "4", "D" to "5")
            .mapIndexed { index, (artist, album) -> song("$index", artist, album) }

        for (seed in 0..200) {
            val shuffled = ditheredShuffle(items, previousArtist = " a ", Random(seed))

            assertEquals(items.toSet(), shuffled.toSet())
            assertEquals(items.size, shuffled.size)
            assertNotEquals("A", shuffled.first().track.artist)
            shuffled.zipWithNext().forEach { (a, b) ->
                assertNotEquals("seed $seed", a.track.artist, b.track.artist)
            }
        }
    }

    @Test
    fun `alternates the albums of a single artist`() {
        val items = List(6) { song("$it", artist = "A", album = if (it < 3) "first" else "second") }

        for (seed in 0..50) {
            ditheredShuffle(items, previousArtist = null, Random(seed))
                .zipWithNext()
                .forEach { (a, b) -> assertNotEquals(a.track.album, b.track.album) }
        }
    }

    @Test
    fun `an artist with most of the songs keeps them all`() {
        val items = List(9) { song("$it", artist = if (it == 0) "B" else "A") }

        assertEquals(items.toSet(), ditheredShuffle(items, previousArtist = "A", Random(1)).toSet())
    }

    @Test
    fun `the same seed gives the same order`() {
        val items = List(20) { song("$it", artist = "${it % 5}") }

        assertEquals(ditheredShuffle(items, null, Random(7)), ditheredShuffle(items, null, Random(7)))
        assertNotEquals(items, ditheredShuffle(items, null, Random(7)))
    }

    @Test(timeout = 5_000)
    fun `is quick for a huge playlist`() {
        val items = List(20_000) { song("$it", artist = "${it % 8_000}", album = "$it") }

        assertEquals(items.toSet(), ditheredShuffle(items, null, Random(1)).toSet())
    }

    private fun song(id: String, artist: String, album: String? = null) =
        QueueItem(Track(id = id, title = id, artist = artist, album = album), id = id)
}
