package com.satriadinatar.jstmusic.data

import com.satriadinatar.jstmusic.core.model.PlayHistory

class RoomPlayHistory(
    private val dao: RecentPlayDao,
    private val currentTimeMs: () -> Long = System::currentTimeMillis,
) : PlayHistory {
    override suspend fun recentVideoIds(): List<String> = dao.videoIds()

    override suspend fun record(videoId: String) = dao.record(RecentPlay(videoId, currentTimeMs()))
}
