package com.satriadinatar.jstmusic.core.lyrics

import com.satriadinatar.jstmusic.core.model.LyricLine
import com.satriadinatar.jstmusic.core.model.Lyrics

/**
 * Reads the line times of TTML lyrics. Matches text instead of parsing XML: the documents come
 * from users, are not always well-formed, and this way cannot pull in external entities.
 */
internal object TtmlParser {
    private val begin = Regex("""\bbegin="([^"]+)"""", RegexOption.IGNORE_CASE)
    private val tag = Regex("<[^<>]+>")
    private val spaces = Regex("""\s+""")
    private val entity = Regex("""&(#x[0-9a-fA-F]{1,6}|#\d{1,7}|amp|apos|quot|lt|gt);""")

    fun parse(xml: String, source: String): Lyrics? {
        val lines = paragraphs(xml).mapNotNull { (head, content) ->
            val startMs = begin.find(head)?.let { milliseconds(it.groupValues[1]) }
            val text = decodeEntities(content.replace(tag, ::spacing)).replace(spaces, " ").trim()
            if (text.isEmpty() || startMs == null) null else LyricLine(startMs, text)
        }.sortedBy { it.startMs }.toList()
        return if (lines.isEmpty()) null else Lyrics(lines, isSynced = true, source)
    }

    /** The opening tag and content of every `<p>`. Plain searches, because a regex is slow on unclosed tags. */
    private fun paragraphs(xml: String): Sequence<Pair<String, String>> = sequence {
        var start = xml.indexOf("<p", ignoreCase = true)
        while (start >= 0) {
            var next = start + 2
            if (xml.getOrNull(next)?.isWhitespace() == true) {
                val headEnd = xml.indexOf('>', next)
                val end = if (headEnd < 0) -1 else xml.indexOf("</p>", headEnd, ignoreCase = true)
                if (end < 0) return@sequence
                yield(xml.substring(start, headEnd) to xml.substring(headEnd + 1, end))
                next = end
            }
            start = xml.indexOf("<p", next, ignoreCase = true)
        }
    }

    /** Background vocals follow the main ones without a space. */
    private fun spacing(tag: MatchResult): String = if ("role=\"x-bg\"" in tag.value) " " else ""

    /** `h:mm:ss.fff`, `m:ss.fff`, `12.5s`, `1250ms` or plain seconds. */
    private fun milliseconds(raw: String): Long? {
        val time = raw.trim()
        if (time.endsWith("ms")) return time.dropLast(2).toDoubleOrNull()?.toLong()?.takeIf { it >= 0 }
        val parts = time.removeSuffix("s").split(':').map { it.toDoubleOrNull() ?: return null }
        if (parts.size > 3) return null
        return Math.round(parts.fold(0.0) { total, part -> total * 60 + part } * 1000).takeIf { it >= 0 }
    }

    private fun decodeEntities(text: String): String = entity.replace(text) { match ->
        when (val name = match.groupValues[1]) {
            "amp" -> "&"
            "apos" -> "'"
            "quot" -> "\""
            "lt" -> "<"
            "gt" -> ">"
            else -> {
                val code = if (name.startsWith("#x")) name.drop(2).toInt(16) else name.drop(1).toInt()
                if (Character.isValidCodePoint(code)) String(Character.toChars(code)) else ""
            }
        }
    }
}
