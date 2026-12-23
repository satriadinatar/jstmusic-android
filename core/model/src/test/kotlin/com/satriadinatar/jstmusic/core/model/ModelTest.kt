package com.satriadinatar.jstmusic.core.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Test

class ModelTest {
    private val lyrics = Lyrics(
        lines = listOf(LyricLine(1_000, "a"), LyricLine(2_000, "b"), LyricLine(2_000, "c"), LyricLine(5_000, "d")),
        isSynced = true,
        source = "test",
    )

    @Test
    fun `active line follows the position`() {
        assertNull(lyrics.activeLineIndex(999))
        assertEquals(0, lyrics.activeLineIndex(1_000))
        assertEquals(0, lyrics.activeLineIndex(1_999))
        assertEquals(2, lyrics.activeLineIndex(2_000))
        assertEquals(2, lyrics.activeLineIndex(4_999))
        assertEquals(3, lyrics.activeLineIndex(60_000))
    }

    @Test
    fun `plain lyrics have no active line`() {
        assertNull(lyrics.copy(isSynced = false).activeLineIndex(3_000))
        assertNull(lyrics.copy(lines = emptyList()).activeLineIndex(3_000))
    }

    @Test
    fun `stream description hides its URLs`() {
        val stream = ResolvedAudioStream(
            videoId = "id",
            hlsUrl = "https://media.example.com/signed",
            progressiveUrl = null,
            userAgent = "agent",
        )
        assertFalse(stream.toString().contains("example.com"))
    }

    @Test
    fun `repeat cycles through every mode`() {
        assertEquals(RepeatMode.ALL, RepeatMode.OFF.next)
        assertEquals(RepeatMode.ONE, RepeatMode.ALL.next)
        assertEquals(RepeatMode.OFF, RepeatMode.ONE.next)
    }
}
