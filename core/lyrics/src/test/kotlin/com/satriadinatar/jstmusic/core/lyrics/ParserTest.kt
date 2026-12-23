package com.satriadinatar.jstmusic.core.lyrics

import com.satriadinatar.jstmusic.core.model.LyricLine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ParserTest {
    @Test
    fun `reads times, repeated lines and metadata`() {
        val lyrics = LrcParser.parse(
            """
            [ar:Someone]
            [00:10.00][01:10.5] Chorus
            [00:05.123]Verse

            [00:20]
            [00:30:25][Bridge] Words
            """.trimIndent(),
            "Test",
        )!!

        assertTrue(lyrics.isSynced)
        assertEquals("Test", lyrics.source)
        assertEquals(
            listOf(
                LyricLine(5_123, "Verse"),
                LyricLine(10_000, "Chorus"),
                LyricLine(20_000, ""),
                LyricLine(30_250, "[Bridge] Words"),
                LyricLine(70_500, "Chorus"),
            ),
            lyrics.lines,
        )
    }

    @Test
    fun `removes word times and keeps other angle brackets`() {
        val lines = LrcParser.parse("[00:10.00]<00:10.00>Hello <00:10.50> world\n[00:15.00]I <3 you", "Test")!!.lines
        assertEquals(listOf("Hello world", "I <3 you"), lines.map { it.text })
    }

    @Test
    fun `applies the offset`() {
        val lines = LrcParser.parse("[offset:+500]\n[00:00.20]a\n[00:10.00]b", "Test")!!.lines
        assertEquals(listOf(0L, 9_500L), lines.map { it.startMs })
    }

    @Test
    fun `keeps untimed text as unsynced lyrics`() {
        val lyrics = LrcParser.parse("\uFEFF[ti:Song]\r\nOne\r\n\r\n[Chorus]\r\nTwo\r\n", "Test")!!
        assertFalse(lyrics.isSynced)
        assertEquals(listOf("One", "", "[Chorus]", "Two"), lyrics.lines.map { it.text })
    }

    @Test
    fun `finds nothing without words`() {
        assertNull(LrcParser.parse(" \n", "Test"))
        assertNull(LrcParser.parse("[00:00.00]\n[00:10.00] ", "Test"))
    }

    @Test
    fun `keeps background vocals apart in TTML`() {
        val line = """<p begin="1"><span begin="1">poor boy</span><span ttm:role="x-bg"><span>Poor boy</span></span></p>"""
        assertEquals("poor boy Poor boy", TtmlParser.parse(line, "Test")!!.lines.single().text)
    }

    @Test(timeout = 5_000)
    fun `gives up quickly on broken TTML`() {
        for (piece in listOf("<p begin=\"1\">x", "<p ", "<", "<p begin=\"1\" ", "<span role=\"x-bg\" ")) {
            assertNull(TtmlParser.parse(piece.repeat(2_000_000 / piece.length), "Test"))
        }
        val tags = "<p begin=\"1\">" + "<span ".repeat(300_000) + "</p>"
        assertEquals(1, TtmlParser.parse(tags, "Test")!!.lines.size)
    }

    @Test
    fun `reads TTML lines`() {
        val lyrics = TtmlParser.parse(
            """
            <tt><head><metadata><agent begin="0">x</agent></metadata></head><body><div>
            <p begin="0:05.205" end="0:06.1"><span begin="0:05.205">Rock</span> <span>&amp;</span>
              <span>roll&#39;s</span></p>
            <p end="2" begin="1.64s">First</p>
            <p begin="1:00:00.5">Late</p><p begin="1250ms">Early</p>
            <p begin="soon">Skipped</p><p begin="9"> </p>
            </div></body></tt>
            """.trimIndent(),
            "Test",
        )!!

        assertTrue(lyrics.isSynced)
        assertEquals(
            listOf(
                LyricLine(1_250, "Early"),
                LyricLine(1_640, "First"),
                LyricLine(5_205, "Rock & roll's"),
                LyricLine(3_600_500, "Late"),
            ),
            lyrics.lines,
        )
        assertNull(TtmlParser.parse("<tt/>", "Test"))
    }
}
