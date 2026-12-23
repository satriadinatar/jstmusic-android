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

/** One place to look for lyrics. */
fun interface LyricsProvider {
    /** Null when this provider has no lyrics for [track]. Throws [java.io.IOException] when it cannot be asked. */
    suspend fun find(track: Track): Lyrics?
}

interface LyricsRepository {
    /**
     * Lyrics for [track], or null when no provider has any. Throws [java.io.IOException] only when
     * nothing was found and at least one provider could not be asked, so retrying makes sense.
     */
    suspend fun lyricsFor(track: Track): Lyrics?
}
