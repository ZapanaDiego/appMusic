package com.diego.epicmusic.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [TrackRatingEntity::class, AppPrefEntity::class],
    version = 1,
    exportSchema = false
)
abstract class EpicMusicDatabase : RoomDatabase() {

    abstract fun trackRatingDao(): TrackRatingDao

    companion object {
        @Volatile
        private var INSTANCE: EpicMusicDatabase? = null

        fun getInstance(context: Context): EpicMusicDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    EpicMusicDatabase::class.java,
                    "epic_music.db"
                ).build().also { INSTANCE = it }
            }
        }
    }
}
