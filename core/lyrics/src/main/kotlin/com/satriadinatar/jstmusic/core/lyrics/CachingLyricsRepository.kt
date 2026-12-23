package com.satriadinatar.jstmusic.core.lyrics

import com.satriadinatar.jstmusic.core.model.Lyrics
import com.satriadinatar.jstmusic.core.model.LyricsProvider
import com.satriadinatar.jstmusic.core.model.LyricsRepository
import com.satriadinatar.jstmusic.core.model.Track
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import java.io.File
import java.io.IOException
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.security.MessageDigest

/**
 * Asks [providers] in order and returns the first synced lyrics, or else the first unsynced ones.
 * What it finds is kept in [cacheDirectory], one file per song.
 */
class CachingLyricsRepository(
    private val providers: List<LyricsProvider>,
    private val cacheDirectory: File,
) : LyricsRepository {
    override suspend fun lyricsFor(track: Track): Lyrics? {
        val file = File(cacheDirectory, fileName(track.id))
        withContext(Dispatchers.IO) { read(file) }?.let { return it }

        var unsynced: Lyrics? = null
        var failure: IOException? = null
        for (provider in providers) {
            val found = try {
                withContext(Dispatchers.Default) { provider.find(track) }
            } catch (e: IOException) {
                failure = failure ?: e
                null
            }
            if (found?.isSynced == true) {
                withContext(Dispatchers.IO) { write(file, found) }
                return found
            }
            unsynced = unsynced ?: found
        }
        if (unsynced == null) {
            failure?.let { throw it }
            return null
        }
        // After a failure, synced lyrics may still turn up next time, so do not settle for these.
        if (failure == null) withContext(Dispatchers.IO) { write(file, unsynced) }
        return unsynced
    }

    private fun read(file: File): Lyrics? = try {
        if (file.isFile) Json.decodeFromString<Lyrics>(file.readText()) else null
    } catch (_: IOException) {
        null
    } catch (_: SerializationException) {
        null // Damaged or from an older version; it is replaced by a fresh copy.
    }

    /** Lyrics that cannot be cached can still be shown, so a full disk is not an error. */
    private fun write(file: File, lyrics: Lyrics) {
        var temporary: File? = null
        try {
            Files.createDirectories(cacheDirectory.toPath())
            temporary = File.createTempFile("lyrics", ".tmp", cacheDirectory)
            temporary.writeText(Json.encodeToString(lyrics))
            // Replacing in one step never leaves a half-written file.
            Files.move(temporary.toPath(), file.toPath(), StandardCopyOption.REPLACE_EXISTING)
        } catch (_: IOException) {
            temporary?.delete()
        }
    }

    private companion object {
        val videoId = Regex("[A-Za-z0-9_-]{1,64}")

        /** Video ids are used as they are; anything else is hashed so it cannot leave the directory. */
        fun fileName(id: String): String {
            if (videoId.matches(id)) return "$id.json"
            val hash = MessageDigest.getInstance("SHA-256").digest(id.toByteArray())
            return "sha256-" + hash.joinToString("") { "%02x".format(it) } + ".json"
        }
    }
}
