package com.diego.epicmusic.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface TrackRatingDao {

    @Query("SELECT * FROM track_ratings")
    fun observeAllRatings(): Flow<List<TrackRatingEntity>>

    @Query("SELECT * FROM track_ratings")
    suspend fun getAllRatings(): List<TrackRatingEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertRating(entity: TrackRatingEntity)

    @Query("SELECT * FROM track_ratings WHERE uriString = :uriString LIMIT 1")
    suspend fun getRating(uriString: String): TrackRatingEntity?

    @Query("DELETE FROM track_ratings WHERE uriString = :uriString")
    suspend fun deleteRating(uriString: String)

    @Query("SELECT value FROM app_prefs WHERE `key` = :key LIMIT 1")
    suspend fun getPref(key: String): String?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun setPref(pref: AppPrefEntity)
}
