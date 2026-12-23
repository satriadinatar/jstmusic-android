package com.satriadinatar.jstmusic.feature.player

import com.satriadinatar.jstmusic.core.model.QueueItem
import com.satriadinatar.jstmusic.core.testing.FakePlayerController
import com.satriadinatar.jstmusic.core.testing.SampleTracks
import com.satriadinatar.jstmusic.core.ui.artworkUrl
import com.satriadinatar.jstmusic.core.ui.formatDuration
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class PlayerLogicTest {
    @Test
    fun `the seek target stays until playback arrives`() = runTest {
        val playback = MutableStateFlow(10_000L)
        val target = SeekTarget()
        target.dragTo(80_000)
        target.dragTo(90_000)
        assertEquals(90_000L, target.release())

        launch { target.awaitArrival(playback) }
        playback.value = 10_250
        runCurrent()
        assertEquals(90_000L, target.positionMs)

        playback.value = 90_200
        runCurrent()
        assertNull(target.positionMs)
    }

    @Test
    fun `the seek target gives up when playback never arrives`() = runTest {
        val target = SeekTarget()
        target.dragTo(90_000)
        target.release()
        launch { target.awaitArrival(MutableStateFlow(0L)) }
        advanceTimeBy(5_000)

        assertNull(target.positionMs)
    }

    @Test
    fun `a dropped row gives the move that makes the player match`() {
        val queue = SampleTracks.map { QueueItem(it) }
        for (from in queue.indices) for (to in queue.indices) {
            val order = queue.withMoved(from, to)
            val player = FakePlayerController().apply { state.value = state.value.copy(queue = queue, currentIndex = 0) }
            moveOf(queue[from].id, queue, order)?.let { player.move(it.first, it.second) }
            assertEquals(order, player.state.value.queue)
        }
    }

    @Test
    fun `no move for a row that stayed or was removed`() {
        val queue = SampleTracks.map { QueueItem(it) }
        assertNull(moveOf(queue[1].id, queue, queue))
        assertNull(moveOf(queue[1].id, queue - queue[1], queue))
    }

    @Test
    fun `formats durations`() {
        assertEquals("0:00", formatDuration(-1))
        assertEquals("3:05", formatDuration(185_999))
        assertEquals("1:02:03", formatDuration(3_723_000))
    }

    @Test
    fun `asks image servers for the size it needs`() {
        assertEquals("https://host/a=w226-h226-l90-rj", artworkUrl("https://host/a=w60-h60-l90-rj", 226))
        assertEquals("https://host/b.jpg", artworkUrl("https://host/b.jpg", 226))
    }
}
