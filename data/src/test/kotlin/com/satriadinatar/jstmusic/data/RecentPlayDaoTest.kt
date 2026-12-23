package com.satriadinatar.jstmusic.data

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class RecentPlayDaoTest {
    private val database = Room.inMemoryDatabaseBuilder(
        ApplicationProvider.getApplicationContext<Context>(),
        JstMusicDatabase::class.java,
    ).build()
    private val dao = database.recentPlays()

    @After
    fun close() = database.close()

    @Test
    fun `lists each song once, latest play first`() = runTest {
        dao.record(RecentPlay("a", playedAtMs = 1))
        dao.record(RecentPlay("b", playedAtMs = 2))
        dao.record(RecentPlay("a", playedAtMs = 3))

        assertEquals(listOf("a", "b"), dao.videoIds())
    }

    @Test
    fun `keeps a bounded history`() = runTest {
        repeat(RecentPlayDao.HISTORY_LIMIT + 1) { dao.record(RecentPlay("$it", playedAtMs = it.toLong())) }

        val ids = dao.videoIds()
        assertEquals(RecentPlayDao.HISTORY_LIMIT, ids.size)
        assertEquals("1", ids.last())
    }
}
