package com.satriadinatar.jstmusic.core.model

import kotlinx.serialization.Serializable

@Serializable
data class LyricLine(val startMs: Long, val text: String)

@Serializable
data class Lyrics(
    val lines: List<LyricLine>,
    val isSynced: Boolean,
    val source: String,
) {
    /** Index of the line being sung at [positionMs], or null before the first line or when not synced. */
    fun activeLineIndex(positionMs: Long): Int? {
        if (!isSynced) return null
        val found = lines.binarySearchBy(positionMs) { it.startMs }
        var index = if (found >= 0) found else -found - 2
        // Lines can share a timestamp; the last of them is the active one.
        while (index in 0 until lines.lastIndex && lines[index + 1].startMs <= positionMs) index++
        return index.takeIf { it >= 0 }
    }
}

interface LyricsRepository {
    /** Lyrics for [track], or null when no provider has any. */
    suspend fun lyricsFor(track: Track): Lyrics?
}
