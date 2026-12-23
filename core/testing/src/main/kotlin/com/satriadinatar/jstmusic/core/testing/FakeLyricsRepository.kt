package com.satriadinatar.jstmusic.core.testing

import com.satriadinatar.jstmusic.core.model.Lyrics
import com.satriadinatar.jstmusic.core.model.LyricsRepository
import com.satriadinatar.jstmusic.core.model.Track
import java.io.IOException

/** Returns [lyrics] for every song; set [failure] to make calls throw. */
class FakeLyricsRepository(var lyrics: Lyrics? = null, var failure: IOException? = null) : LyricsRepository {
    override suspend fun lyricsFor(track: Track): Lyrics? {
        failure?.let { throw it }
        return lyrics
    }
}
