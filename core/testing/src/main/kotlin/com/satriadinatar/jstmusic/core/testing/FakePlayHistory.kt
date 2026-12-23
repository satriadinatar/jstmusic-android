package com.satriadinatar.jstmusic.core.testing

import com.satriadinatar.jstmusic.core.model.PlayHistory

class FakePlayHistory(vararg recent: String) : PlayHistory {
    private val ids = recent.toMutableList()

    override suspend fun recentVideoIds(): List<String> = ids.toList()

    override suspend fun record(videoId: String) {
        ids.remove(videoId)
        ids.add(0, videoId)
    }
}
