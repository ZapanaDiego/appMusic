package com.diego.epicmusic.domain.model

data class Track(
    val id: Long,
    val uriString: String,
    val title: String,
    val artist: String,
    val album: String,
    val folderName: String,
    val relativePath: String,
    val durationMs: Long,
    val fileName: String,
    val stars: Int = 0, // 0, 1, 2, 3
    val playCount: Int = 0
)
