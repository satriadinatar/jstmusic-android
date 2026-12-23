package com.satriadinatar.jstmusic.data

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Upsert

/** When a song was last played. Shuffle and radio use it to push recently heard songs back. */
@Entity(tableName = "recent_plays")
data class RecentPlay(
    @PrimaryKey val videoId: String,
    val playedAtMs: Long,
)

@Dao
abstract class RecentPlayDao {
    /** Video ids, most recently played first. */
    @Query("SELECT videoId FROM recent_plays ORDER BY playedAtMs DESC")
    abstract suspend fun videoIds(): List<String>

    /** Records a play and drops everything but the latest [HISTORY_LIMIT] songs. */
    @Transaction
    open suspend fun record(play: RecentPlay) {
        upsert(play)
        trim(HISTORY_LIMIT)
    }

    @Upsert
    protected abstract suspend fun upsert(play: RecentPlay)

    @Query(
        "DELETE FROM recent_plays WHERE videoId NOT IN " +
            "(SELECT videoId FROM recent_plays ORDER BY playedAtMs DESC LIMIT :keep)",
    )
    protected abstract suspend fun trim(keep: Int)

    companion object {
        const val HISTORY_LIMIT: Int = 200
    }
}
