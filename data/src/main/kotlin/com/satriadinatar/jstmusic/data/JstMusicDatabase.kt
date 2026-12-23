package com.satriadinatar.jstmusic.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(entities = [RecentPlay::class], version = 1)
abstract class JstMusicDatabase : RoomDatabase() {
    abstract fun recentPlays(): RecentPlayDao

    companion object {
        fun open(context: Context): JstMusicDatabase =
            Room.databaseBuilder(context, JstMusicDatabase::class.java, "jstmusic.db").build()
    }
}
