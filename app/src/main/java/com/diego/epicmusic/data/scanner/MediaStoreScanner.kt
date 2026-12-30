package com.diego.epicmusic.data.scanner

import android.content.ContentUris
import android.content.Context
import android.os.Build
import android.provider.MediaStore
import com.diego.epicmusic.domain.model.Track
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class MediaStoreScanner(private val context: Context) {

    private val supportedExtensions = setOf("mp3", "m4a", "flac", "ogg", "wav")

    suspend fun scanAudioFiles(folderFilter: String? = "EpicMusic"): List<Track> =
        withContext(Dispatchers.IO) {
            val tracks = mutableListOf<Track>()
            val projection = buildList {
                add(MediaStore.Audio.Media._ID)
                add(MediaStore.Audio.Media.TITLE)
                add(MediaStore.Audio.Media.ARTIST)
                add(MediaStore.Audio.Media.ALBUM)
                add(MediaStore.Audio.Media.DURATION)
                add(MediaStore.Audio.Media.DISPLAY_NAME)
                add(MediaStore.Audio.Media.IS_MUSIC)
                @Suppress("DEPRECATION")
                add(MediaStore.Audio.Media.DATA)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    add(MediaStore.Audio.Media.RELATIVE_PATH)
                }
            }.toTypedArray()

            val collection = MediaStore.Audio.Media.EXTERNAL_CONTENT_URI
            val normalizedFilter = folderFilter?.trim()?.takeIf { it.isNotEmpty() }

            // Filtrado SQL directo en MediaStore para carga casi instantánea
            val (selection, selectionArgs) = if (normalizedFilter != null) {
                val pattern = "%$normalizedFilter%"
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    "${MediaStore.Audio.Media.RELATIVE_PATH} LIKE ? OR ${MediaStore.Audio.Media.DATA} LIKE ?" to arrayOf(pattern, pattern)
                } else {
                    "${MediaStore.Audio.Media.DATA} LIKE ?" to arrayOf(pattern)
                }
            } else {
                "${MediaStore.Audio.Media.IS_MUSIC} != 0" to null
            }

            context.contentResolver.query(
                collection,
                projection,
                selection,
                selectionArgs,
                "${MediaStore.Audio.Media.TITLE} COLLATE NOCASE ASC"
            )?.use { cursor ->
                val idCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media._ID)
                val titleCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.TITLE)
                val artistCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.ARTIST)
                val albumCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.ALBUM)
                val durationCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.DURATION)
                val displayNameCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.DISPLAY_NAME)
                val isMusicCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.IS_MUSIC)
                @Suppress("DEPRECATION")
                val dataCol = cursor.getColumnIndex(MediaStore.Audio.Media.DATA)
                val relPathCol = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    cursor.getColumnIndex(MediaStore.Audio.Media.RELATIVE_PATH)
                } else {
                    -1
                }

                while (cursor.moveToNext()) {
                    val fileName = cursor.getString(displayNameCol)?.takeIf { it.isNotBlank() } ?: continue
                    val isMusic = cursor.getInt(isMusicCol) != 0
                    val ext = fileName.substringAfterLast('.', "").lowercase()
                    if (!isMusic && ext !in supportedExtensions) continue
                    if (ext.isNotEmpty() && ext !in supportedExtensions && !isMusic) continue

                    val dataPath = if (dataCol >= 0) cursor.getString(dataCol).orEmpty() else ""
                    val rawRelPath = if (relPathCol >= 0) cursor.getString(relPathCol).orEmpty() else ""
                    val relativePath = normalizeRelativePath(rawRelPath, dataPath)
                    val folderName = extractFolderName(relativePath, dataPath)

                    if (normalizedFilter != null) {
                        val matches = relativePath.contains(normalizedFilter, ignoreCase = true) ||
                            dataPath.contains(normalizedFilter, ignoreCase = true) ||
                            folderName.equals(normalizedFilter, ignoreCase = true)
                        if (!matches) continue
                    }

                    val id = cursor.getLong(idCol)
                    val contentUri = ContentUris.withAppendedId(collection, id)
                    val rawTitle = cursor.getString(titleCol).orEmpty().trim()
                    val title = rawTitle.ifEmpty { fileName.substringBeforeLast('.') }
                    val rawArtist = cursor.getString(artistCol).orEmpty().trim()
                    val artist = if (rawArtist.isEmpty() || rawArtist.equals("<unknown>", ignoreCase = true)) {
                        "Artista local"
                    } else {
                        rawArtist
                    }
                    val album = cursor.getString(albumCol).orEmpty().trim().ifEmpty { folderName }
                    val durationMs = cursor.getLong(durationCol).coerceAtLeast(0L)

                    tracks.add(
                        Track(
                            id = id,
                            uriString = contentUri.toString(),
                            title = title,
                            artist = artist,
                            album = album,
                            folderName = folderName,
                            relativePath = relativePath,
                            durationMs = durationMs,
                            fileName = fileName
                        )
                    )
                }
            }

            tracks.sortedBy { it.title.lowercase() }
        }

    suspend fun listFolders(): List<String> = withContext(Dispatchers.IO) {
        val allTracks = scanAudioFiles(folderFilter = null)
        val folders = allTracks
            .map { it.folderName }
            .filter { it.isNotBlank() }
            .distinctBy { it.lowercase() }
            .sortedWith(
                compareBy<String>(
                    { !it.equals("EpicMusic", ignoreCase = true) },
                    { it.lowercase() }
                )
            )
        folders
    }

    private fun normalizeRelativePath(rawRelPath: String, dataPath: String): String {
        if (rawRelPath.isNotBlank()) return rawRelPath
        val lastSlash = dataPath.lastIndexOf('/')
        return if (lastSlash > 0) dataPath.substring(0, lastSlash + 1) else ""
    }

    private fun extractFolderName(relativePath: String, dataPath: String): String {
        val source = relativePath.ifBlank { dataPath }.trimEnd('/')
        val segment = source.substringAfterLast('/', "").trim()
        return segment.ifEmpty { "Música" }
    }
}
