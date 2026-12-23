package com.satriadinatar.jstmusic.core.lyrics

import com.satriadinatar.jstmusic.core.model.LyricLine
import com.satriadinatar.jstmusic.core.model.Lyrics

/** Reads LRC (`[mm:ss.xx]text`), including several times per line and word-by-word tags. */
object LrcParser {
    private const val TIME = """(\d{1,3}):(\d{1,2})(?:[.:](\d{1,3}))?"""
    private val leadingTimes = Regex("""^(?:\[$TIME\]\s*)+""")
    private val lineTime = Regex("""\[$TIME\]""")
    private val wordTime = Regex("""<$TIME>""")
    private val metadata = Regex("""^\[(?:ar|al|ti|au|by|la|length|offset|re|tool|ve|#):.*\]$""", RegexOption.IGNORE_CASE)
    private val offset = Regex("""^\[offset:\s*([+-]?\d{1,9})\s*\]$""", RegexOption.IGNORE_CASE)
    private val spaces = Regex("""\s+""")

    /** Text without any times becomes unsynced lyrics. Null when there are no words at all. */
    fun parse(raw: String, source: String): Lyrics? {
        val rows = raw.removePrefix("\uFEFF").trim().lines().map(String::trim)
        // A positive offset means the lyrics should appear sooner.
        val offsetMs = rows.firstNotNullOfOrNull { offset.find(it) }?.groupValues?.get(1)?.toLong() ?: 0
        val synced = rows.flatMap { row ->
            val times = leadingTimes.find(row) ?: return@flatMap emptyList()
            val text = withoutWordTimes(row.substring(times.range.last + 1))
            lineTime.findAll(times.value).map { LyricLine((milliseconds(it) - offsetMs).coerceAtLeast(0), text) }.toList()
        }.sortedBy { it.startMs }
        val lines = synced.ifEmpty { rows.filterNot(metadata::matches).map { LyricLine(0, it) } }
        return if (lines.all { it.text.isBlank() }) null else Lyrics(lines, isSynced = synced.isNotEmpty(), source)
    }

    private fun milliseconds(time: MatchResult): Long {
        val (minutes, seconds, fraction) = time.destructured
        return (minutes.toLong() * 60 + seconds.toLong()) * 1000 + fraction.padEnd(3, '0').toLong()
    }

    private fun withoutWordTimes(text: String): String =
        if (wordTime.containsMatchIn(text)) text.replace(wordTime, "").replace(spaces, " ").trim() else text.trim()
}
