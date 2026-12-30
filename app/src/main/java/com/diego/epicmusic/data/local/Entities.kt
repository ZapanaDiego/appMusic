package com.diego.epicmusic.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "track_ratings")
data class TrackRatingEntity(
    @PrimaryKey val uriString: String,
    val fileName: String,
    val stars: Int = 0,
    val playCount: Int = 0,
    val lastPlayedAt: Long = 0L
)

@Entity(tableName = "app_prefs")
data class AppPrefEntity(
    @PrimaryKey val key: String,
    val value: String
)
