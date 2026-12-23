package com.satriadinatar.jstmusic.core.lyrics

import com.satriadinatar.jstmusic.core.model.LyricLine
import com.satriadinatar.jstmusic.core.model.Lyrics
import com.satriadinatar.jstmusic.core.model.LyricsProvider
import com.satriadinatar.jstmusic.core.model.Track
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.io.IOException

class CachingLyricsRepositoryTest {
    @get:Rule
    val folder = TemporaryFolder()

    private val song = Track("video-_1", "Song", "Someone")
    private val synced = Lyrics(listOf(LyricLine(1_000, "a")), isSynced = true, source = "Synced")
    private val plain = Lyrics(listOf(LyricLine(0, "a")), isSynced = false, source = "Plain")
    private val offline = IOException("offline")

    private var calls = 0

    private fun gives(lyrics: Lyrics?) = LyricsProvider { calls++; lyrics }

    private val fails = LyricsProvider { calls++; throw offline }

    private val cache: File get() = File(folder.root, "lyrics")

    private fun repository(vararg providers: LyricsProvider) = CachingLyricsRepository(providers.toList(), cache)

    @Test
    fun `stops at the first synced lyrics`() = runTest {
        assertEquals(synced, repository(gives(null), gives(synced), gives(plain)).lyricsFor(song))
        assertEquals(2, calls)
    }

    @Test
    fun `prefers later synced lyrics over plain ones`() = runTest {
        assertEquals(synced, repository(gives(plain), gives(synced)).lyricsFor(song))
    }

    @Test
    fun `keeps the first plain lyrics when nothing is synced`() = runTest {
        assertEquals(plain, repository(gives(plain), gives(plain.copy(source = "Other"))).lyricsFor(song))
    }

    @Test
    fun `survives a failing provider`() = runTest {
        assertEquals(synced, repository(fails, gives(synced)).lyricsFor(song))
    }

    @Test
    fun `throws only when nothing was found and someone could not be asked`() = runTest {
        assertNull(repository(gives(null)).lyricsFor(song))
        try {
            repository(gives(null), fails, fails).lyricsFor(song)
            fail("Expected an exception")
        } catch (e: IOException) {
            // Not the same object: coroutines may copy an exception that crosses threads.
            assertEquals(offline.message, e.message)
        }
    }

    @Test
    fun `answers from disk the second time`() = runTest {
        for (lyrics in listOf(synced, plain)) {
            val track = song.copy(id = lyrics.source)
            repository(gives(lyrics)).lyricsFor(track)
            assertEquals(lyrics, repository(fails).lyricsFor(track))
        }
        assertEquals(setOf("Synced.json", "Plain.json"), cache.list()!!.toSet())
    }

    @Test
    fun `does not settle for plain lyrics while a provider is down`() = runTest {
        assertEquals(plain, repository(fails, gives(plain)).lyricsFor(song))
        assertEquals(synced, repository(gives(synced)).lyricsFor(song))
    }

    @Test
    fun `strange ids stay inside the cache directory`() = runTest {
        for (id in listOf("../../escape", "", "a/b", "a:b")) {
            repository(gives(synced)).lyricsFor(song.copy(id = id))
            assertEquals(synced, repository(fails).lyricsFor(song.copy(id = id)))
        }
        assertEquals(listOf("lyrics"), folder.root.list()!!.toList())
        assertEquals(4, cache.list()!!.size)
    }

    @Test
    fun `replaces a damaged file`() = runTest {
        cache.mkdirs()
        File(cache, "${song.id}.json").writeText("{")
        assertEquals(synced, repository(gives(synced)).lyricsFor(song))
        assertEquals(synced, repository(fails).lyricsFor(song))
    }

    @Test
    fun `shows lyrics that cannot be cached`() = runTest {
        cache.writeText("a file where the directory should be")
        assertEquals(synced, repository(gives(synced)).lyricsFor(song))
        assertTrue(cache.isFile)
    }
}
