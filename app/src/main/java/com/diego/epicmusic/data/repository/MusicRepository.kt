package com.diego.epicmusic.data.repository

import com.diego.epicmusic.data.local.AppPrefEntity
import com.diego.epicmusic.data.local.TrackRatingDao
import com.diego.epicmusic.data.local.TrackRatingEntity
import com.diego.epicmusic.data.scanner.MediaStoreScanner
import com.diego.epicmusic.domain.model.Track

class MusicRepository(
    private val scanner: MediaStoreScanner,
    private val dao: TrackRatingDao
) {
    suspend fun loadTracks(folderFilter: String? = DEFAULT_FOLDER): List<Track> {
        val scanned = scanner.scanAudioFiles(folderFilter)
        val ratings = dao.getAllRatings()
        val byUri = ratings.associateBy { it.uriString }
        val byFileName = ratings.associateBy { it.fileName.lowercase() }

        return scanned.map { track ->
            val rating = byUri[track.uriString] ?: byFileName[track.fileName.lowercase()]
            if (rating != null) {
                track.copy(
                    stars = rating.stars.coerceIn(0, 3),
                    playCount = rating.playCount.coerceAtLeast(0)
                )
            } else {
                track
            }
        }
    }

    suspend fun listFolders(): List<String> = scanner.listFolders()

    suspend fun setRating(track: Track, stars: Int) {
        val clamped = stars.coerceIn(0, 3)
        val existing = dao.getRating(track.uriString)
        dao.upsertRating(
            TrackRatingEntity(
                uriString = track.uriString,
                fileName = track.fileName,
                stars = clamped,
                playCount = existing?.playCount ?: track.playCount,
                lastPlayedAt = existing?.lastPlayedAt ?: 0L
            )
        )
    }

    suspend fun recordPlay(track: Track) {
        val existing = dao.getRating(track.uriString)
        val nextPlayCount = (existing?.playCount ?: track.playCount) + 1
        dao.upsertRating(
            TrackRatingEntity(
                uriString = track.uriString,
                fileName = track.fileName,
                stars = existing?.stars ?: track.stars.coerceIn(0, 3),
                playCount = nextPlayCount,
                lastPlayedAt = System.currentTimeMillis()
            )
        )
    }

    suspend fun deleteRating(track: Track) {
        dao.deleteRating(track.uriString)
    }

    suspend fun getDefaultFolder(): String =
        dao.getPref(KEY_DEFAULT_FOLDER) ?: DEFAULT_FOLDER

    suspend fun setDefaultFolder(folder: String) {
        dao.setPref(AppPrefEntity(KEY_DEFAULT_FOLDER, folder))
    }

    suspend fun getRandomMode(): Boolean =
        dao.getPref(KEY_RANDOM_MODE)?.toBooleanStrictOrNull() ?: true

    suspend fun setRandomMode(enabled: Boolean) {
        dao.setPref(AppPrefEntity(KEY_RANDOM_MODE, enabled.toString()))
    }

    suspend fun getRepeatOne(): Boolean =
        dao.getPref(KEY_REPEAT_ONE)?.toBooleanStrictOrNull() ?: false

    suspend fun setRepeatOne(enabled: Boolean) {
        dao.setPref(AppPrefEntity(KEY_REPEAT_ONE, enabled.toString()))
    }

    companion object {
        const val DEFAULT_FOLDER = "EpicMusic"
        private const val KEY_DEFAULT_FOLDER = "default_folder"
        private const val KEY_RANDOM_MODE = "random_mode"
        private const val KEY_REPEAT_ONE = "repeat_one"
    }
}
