package com.satriadinatar.jstmusic.playback

import com.satriadinatar.jstmusic.core.model.MusicCatalog
import com.satriadinatar.jstmusic.core.model.QueueItem
import com.satriadinatar.jstmusic.core.model.RadioChip
import com.satriadinatar.jstmusic.core.model.RadioPage
import com.satriadinatar.jstmusic.core.model.RepeatMode
import com.satriadinatar.jstmusic.core.model.ShuffleMode
import com.satriadinatar.jstmusic.core.model.Track
import com.satriadinatar.jstmusic.core.testing.FakeMusicCatalog
import com.satriadinatar.jstmusic.core.testing.FakePlayHistory
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException
import kotlin.random.Random

@OptIn(ExperimentalCoroutinesApi::class)
class QueueEngineTest {
    private val songs = List(40) { track("r$it") }
    private val offline = FakeMusicCatalog(songs)
    private val catalog = ChipCatalog(offline)
    private val history = FakePlayHistory()
    private val playlist = FakePlaylist()
    private lateinit var engine: QueueEngine

    @Test
    fun `radio starts the song at once and fills the queue later`() = engineTest {
        engine.playWithRadio(track("seed"))
        assertEquals(listOf("seed"), playlist.ids())

        runCurrent()
        assertEquals(1 + 25, playlist.items.size)
        assertTrue(playlist.items.drop(1).all { it.isRecommended })
        assertEquals(listOf("All", "Discover"), engine.state.radioChips.map { it.title })
        assertEquals(1, catalog.requests)
    }

    @Test
    fun `a radio failure keeps the song and tells the user`() = engineTest {
        offline.failure = IOException()
        engine.playWithRadio(track("seed"))
        runCurrent()

        assertEquals(listOf("seed"), playlist.ids())
        assertEquals(Notice.Kind.RADIO_FAILED, engine.state.notice?.kind)
    }

    @Test
    fun `a new queue discards the radio still loading`() = engineTest {
        engine.playWithRadio(track("seed"))
        play(*Array(8) { "a$it" })
        runCurrent()

        assertEquals(8, playlist.items.size)
        assertEquals(EngineState(), engine.state)
    }

    @Test
    fun `radio songs are added before the queue runs out`() = engineTest {
        play(*Array(8) { "a$it" })
        runCurrent()
        assertEquals(8, playlist.items.size)

        playlist.moveTo(3)
        runCurrent()
        assertEquals(8 + 25, playlist.items.size)
    }

    @Test
    fun `songs already queued are not added again`() = engineTest {
        play("r0", "r1", "r2")
        runCurrent()

        assertEquals(playlist.ids().distinct(), playlist.ids())
        assertTrue(playlist.items.size > 3)
    }

    @Test
    fun `songs heard recently are added last`() = engineTest(FakePlayHistory("r1")) {
        play("a")
        runCurrent()

        assertEquals("r1", playlist.ids().last())
    }

    @Test
    fun `a repeating queue is left alone until repeat is turned off`() = engineTest {
        playlist.repeatMode = RepeatMode.ALL
        play("a", "b")
        runCurrent()
        assertEquals(2, playlist.items.size)

        playlist.repeatMode = RepeatMode.OFF
        engine.onRepeatModeChanged()
        runCurrent()
        assertTrue(playlist.items.size > 2)
    }

    @Test
    fun `a background failure is silent and tried again when online`() = engineTest {
        offline.failure = IOException()
        play("a")
        runCurrent()
        assertNull(engine.state.notice)

        offline.failure = null
        engine.onNetworkAvailable()
        runCurrent()
        assertTrue(playlist.items.size > 1)
    }

    @Test
    fun `next at the end waits for the radio`() = engineTest {
        play("a")
        engine.next()
        assertEquals("a", playlist.current?.track?.id)

        runCurrent()
        assertEquals("r0", playlist.current?.track?.id)
        assertEquals(1, playlist.currentIndex)
    }

    @Test
    fun `next at the end explains why it cannot move on`() = engineTest {
        offline.failure = IOException()
        play("a")
        engine.next()
        runCurrent()
        assertEquals(Notice.Kind.RADIO_FAILED, engine.state.notice?.kind)

        offline.failure = null
        offline.songs = emptyList()
        engine.next()
        runCurrent()
        assertEquals(Notice.Kind.NO_MORE_SONGS, engine.state.notice?.kind)

        engine.next(otherwise = Notice.Kind.SONG_FAILED)
        runCurrent()
        assertEquals(Notice.Kind.SONG_FAILED, engine.state.notice?.kind)
    }

    @Test
    fun `a queue that ran out offline goes on when the network is back`() = engineTest {
        offline.failure = IOException()
        play("a")
        engine.next()
        runCurrent()
        playlist.hasRunOut = true

        offline.failure = null
        engine.onNetworkAvailable()
        runCurrent()
        assertEquals("r0", playlist.current?.track?.id)
    }

    @Test
    fun `picking another song cancels a waiting next`() = engineTest {
        play("a", "b")
        playlist.moveTo(1)
        engine.next()
        playlist.moveTo(0)
        runCurrent()

        assertEquals("a", playlist.current?.track?.id)
    }

    @Test
    fun `shuffle cycles through its modes and restores the queue`() = engineTest {
        val ids = Array(12) { "a$it" }
        play(*ids)
        playlist.moveTo(2)
        val playing = playlist.current

        engine.cycleShuffleMode()
        assertEquals(ShuffleMode.SHUFFLE, engine.state.shuffleMode)
        assertEquals(playing, playlist.current)
        assertEquals(ids.toSet(), playlist.ids().toSet())
        assertFalse(playlist.ids() == ids.toList())

        engine.cycleShuffleMode()
        runCurrent()
        assertEquals(ShuffleMode.SMART, engine.state.shuffleMode)
        assertEquals(playing, playlist.current)
        assertEquals(3, playlist.items.count { it.isSmart })

        engine.cycleShuffleMode()
        assertEquals(ShuffleMode.OFF, engine.state.shuffleMode)
        assertEquals(playing, playlist.current)
        assertEquals(ids.toList(), playlist.ids())
    }

    @Test
    fun `turning smart shuffle off early discards its songs`() = engineTest {
        play(*Array(12) { "a$it" })
        repeat(3) { engine.cycleShuffleMode() }
        runCurrent()

        assertEquals(ShuffleMode.OFF, engine.state.shuffleMode)
        assertEquals(12, playlist.items.size)
    }

    @Test
    fun `smart shuffle that fails falls back and can be left`() = engineTest {
        play(*Array(12) { "a$it" })
        offline.failure = IOException()
        repeat(2) { engine.cycleShuffleMode() }
        runCurrent()
        assertEquals(ShuffleMode.SHUFFLE, engine.state.shuffleMode)
        assertEquals(Notice.Kind.SMART_FAILED, engine.state.notice?.kind)

        engine.cycleShuffleMode()
        assertEquals(ShuffleMode.OFF, engine.state.shuffleMode)
    }

    @Test
    fun `reshuffling leaves played songs in place`() = engineTest {
        play(*Array(12) { "a$it" })
        playlist.moveTo(3)
        engine.reshuffleUpcoming()

        assertEquals(List(4) { "a$it" }, playlist.ids().take(4))
        assertEquals(ShuffleMode.SHUFFLE, engine.state.shuffleMode)
    }

    @Test
    fun `a chip replaces what comes next`() = engineTest {
        engine.playWithRadio(track("seed"))
        runCurrent()
        playlist.moveTo(1)
        catalog.chipSongs = List(12) { track("c$it") }

        engine.selectRadioChip(RadioChip("Discover"))
        assertEquals("Discover", engine.state.radioChips.single { it.isSelected }.title)
        runCurrent()

        assertEquals(listOf("seed", "r0") + List(12) { "c$it" }, playlist.ids())
        assertEquals("r0", playlist.current?.track?.id)
        assertEquals("Discover", engine.state.radioChips.single { it.isSelected }.title)
    }

    @Test
    fun `a chip that fails changes nothing`() = engineTest {
        engine.playWithRadio(track("seed"))
        runCurrent()
        val before = playlist.items
        val chips = engine.state.radioChips
        offline.failure = IOException()

        engine.selectRadioChip(RadioChip("Discover"))
        runCurrent()

        assertEquals(before, playlist.items)
        assertEquals(chips, engine.state.radioChips)
        assertEquals(Notice.Kind.RADIO_FAILED, engine.state.notice?.kind)
    }

    @Test
    fun `a song is recorded once when it is heard`() = engineTest {
        play("a", "b")
        assertEquals(emptyList<String>(), history.recentVideoIds())

        repeat(3) { engine.onPlaying() }
        playlist.moveTo(1)
        engine.onPlaying()
        runCurrent()
        assertEquals(listOf("b", "a"), history.recentVideoIds())
    }

    @Test
    fun `a failure notice goes away once music plays`() = engineTest {
        play("a")
        engine.show(Notice.Kind.NO_CONNECTION)
        engine.onPlaying()
        assertNull(engine.state.notice)

        engine.show(Notice.Kind.SONG_SKIPPED)
        engine.onPlaying()
        assertEquals(Notice.Kind.SONG_SKIPPED, engine.state.notice?.kind)
        engine.onSongChanged(finished = true)
        assertNull(engine.state.notice)
    }

    private fun engineTest(history: FakePlayHistory = this.history, test: suspend TestScope.() -> Unit) = runTest {
        engine = QueueEngine(playlist, catalog, history, backgroundScope, Random(1)) {}
        playlist.onSongChanged = { engine.onSongChanged(finished = false) }
        runCurrent()
        test()
    }

    private fun play(vararg ids: String) {
        engine.onNewQueue()
        playlist.set(ids.map { QueueItem(track(it)) })
    }

    private fun track(id: String) = Track(id = id, title = id, artist = "artist $id")
}

/** Adds chips to the fake catalog, and counts radio requests. */
private class ChipCatalog(private val catalog: FakeMusicCatalog) : MusicCatalog by catalog {
    var chipSongs = emptyList<Track>()
    var requests = 0

    override suspend fun radio(videoId: String, chip: RadioChip?, limit: Int): RadioPage {
        requests++
        val page = catalog.radio(videoId, chip, limit)
        return page.copy(
            tracks = if (chip != null) chipSongs else page.tracks,
            chips = listOf(RadioChip("All", isSelected = true), RadioChip("Discover")),
        )
    }
}

private class FakePlaylist : Playlist {
    var onSongChanged: () -> Unit = {}
    override var items = emptyList<QueueItem>()
    override var currentIndex = 0
    override var repeatMode = RepeatMode.OFF
    override var hasRunOut = false
    override val current get() = items.getOrNull(currentIndex)

    fun ids() = items.map { it.track.id }

    fun set(queue: List<QueueItem>) {
        items = queue
        moveTo(0)
    }

    fun moveTo(index: Int) {
        currentIndex = index
        onSongChanged()
    }

    override fun start(track: Track) = set(listOf(QueueItem(track)))

    override fun rearrange(items: List<QueueItem>) {
        val playing = items.indexOfFirst { it.id == current?.id }
        check(playing >= 0)
        this.items = items
        currentIndex = playing
    }

    override fun skipToNext(): Boolean {
        if (currentIndex >= items.lastIndex) return false
        moveTo(currentIndex + 1)
        return true
    }
}
