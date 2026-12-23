package com.satriadinatar.jstmusic.core.model

/** Recently played songs, so shuffle and radio can push them back. */
interface PlayHistory {
    /** Video ids, most recently played first. */
    suspend fun recentVideoIds(): List<String>

    suspend fun record(videoId: String)
}
