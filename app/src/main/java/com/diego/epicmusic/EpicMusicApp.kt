package com.diego.epicmusic

import android.app.Application
import com.diego.epicmusic.data.local.EpicMusicDatabase
import com.diego.epicmusic.data.repository.MusicRepository
import com.diego.epicmusic.data.scanner.MediaStoreScanner

class EpicMusicApp : Application() {

    val repository: MusicRepository by lazy {
        val database = EpicMusicDatabase.getInstance(this)
        val scanner = MediaStoreScanner(this)
        MusicRepository(scanner, database.trackRatingDao())
    }
}
