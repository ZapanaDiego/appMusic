package com.diego.epicmusic.ui.player

import android.app.Application
import android.app.RecoverableSecurityException
import android.content.ComponentName
import android.content.IntentSender
import android.os.Build
import android.provider.MediaStore
import androidx.core.net.toUri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.diego.epicmusic.EpicMusicApp
import com.diego.epicmusic.domain.model.Track
import com.diego.epicmusic.domain.queue.WeightedQueueEngine
import com.diego.epicmusic.service.PlaybackService
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.guava.await
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

data class PlayerUiState(
    val folders: List<String> = emptyList(),
    val selectedFolder: String = "EpicMusic",
    val allTracks: List<Track> = emptyList(),
    val filteredTracks: List<Track> = emptyList(),
    val queue: List<Track> = emptyList(),
    val searchQuery: String = "",
    val minStarsFilter: Int = 0,
    val currentTrack: Track? = null,
    val currentQueueIndex: Int = -1,
    val isPlaying: Boolean = false,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val randomMode: Boolean = false,
    val repeatOne: Boolean = false,
    val isLoading: Boolean = false,
    val hasPermission: Boolean = false,
    val pendingDeleteTrack: Track? = null
)

class PlayerViewModel(application: Application) : AndroidViewModel(application) {

    private val repository = (application as EpicMusicApp).repository

    private val _uiState = MutableStateFlow(PlayerUiState())
    val uiState: StateFlow<PlayerUiState> = _uiState.asStateFlow()

    private var controller: MediaController? = null
    private var controllerJob: Job? = null
    private var positionJob: Job? = null
    private var isUiVisible: Boolean = true
    private var lastRecordedUri: String? = null

    private val playerListener = object : Player.Listener {
        override fun onIsPlayingChanged(isPlaying: Boolean) {
            _uiState.update { it.copy(isPlaying = isPlaying) }
            updatePositionPolling()
        }

        override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
            val activeController = controller ?: return
            val index = activeController.currentMediaItemIndex
            val mediaId = mediaItem?.mediaId
            val currentState = _uiState.value
            val matchedTrack = currentState.queue.getOrNull(index)
                ?: mediaId?.let { id ->
                    currentState.queue.firstOrNull { it.uriString == id }
                        ?: currentState.allTracks.firstOrNull { it.uriString == id }
                }

            val resolvedDuration = when {
                activeController.duration > 0L -> activeController.duration
                matchedTrack != null && matchedTrack.durationMs > 0L -> matchedTrack.durationMs
                else -> 0L
            }

            _uiState.update { state ->
                state.copy(
                    currentTrack = matchedTrack,
                    currentQueueIndex = if (index in state.queue.indices) index else state.queue.indexOfFirst { it.uriString == mediaId },
                    positionMs = activeController.currentPosition.coerceAtLeast(0L),
                    durationMs = resolvedDuration
                )
            }

            if (matchedTrack != null && matchedTrack.uriString != lastRecordedUri) {
                lastRecordedUri = matchedTrack.uriString
                viewModelScope.launch {
                    repository.recordPlay(matchedTrack)
                    incrementLocalPlayCount(matchedTrack.uriString)
                }
            }
        }

        override fun onRepeatModeChanged(repeatMode: Int) {
            _uiState.update { it.copy(repeatOne = repeatMode == Player.REPEAT_MODE_ONE) }
        }

        override fun onPlaybackStateChanged(playbackState: Int) {
            val activeController = controller ?: return
            val duration = activeController.duration
            if (duration > 0L) {
                _uiState.update { it.copy(durationMs = duration) }
            }
            if (playbackState == Player.STATE_READY || playbackState == Player.STATE_ENDED) {
                _uiState.update { it.copy(positionMs = activeController.currentPosition.coerceAtLeast(0L)) }
            }
        }
    }

    init {
        connectMediaController()
        loadInitialPreferences()
    }

    private fun loadInitialPreferences() {
        viewModelScope.launch {
            val defaultFolder = repository.getDefaultFolder().ifBlank { "EpicMusic" }
            val randomMode = repository.getRandomMode()
            val repeatOne = repository.getRepeatOne()
            _uiState.update {
                it.copy(
                    selectedFolder = defaultFolder,
                    randomMode = randomMode,
                    repeatOne = repeatOne
                )
            }
            controller?.repeatMode = if (repeatOne) Player.REPEAT_MODE_ONE else Player.REPEAT_MODE_ALL
        }
    }

    private fun connectMediaController() {
        controllerJob = viewModelScope.launch {
            val app = getApplication<Application>()
            val token = SessionToken(app, ComponentName(app, PlaybackService::class.java))
            val mediaController = MediaController.Builder(app, token).buildAsync().await()
            controller = mediaController
            mediaController.addListener(playerListener)
            mediaController.repeatMode = if (_uiState.value.repeatOne) {
                Player.REPEAT_MODE_ONE
            } else {
                Player.REPEAT_MODE_ALL
            }
            syncFromController(mediaController)
            updatePositionPolling()
        }
    }

    private fun syncFromController(mediaController: MediaController) {
        val currentMediaId = mediaController.currentMediaItem?.mediaId
        val currentIndex = mediaController.currentMediaItemIndex
        val duration = mediaController.duration.takeIf { it > 0L } ?: 0L
        _uiState.update { state ->
            val currentTrack = state.queue.getOrNull(currentIndex)
                ?: currentMediaId?.let { id ->
                    state.queue.firstOrNull { it.uriString == id }
                        ?: state.allTracks.firstOrNull { it.uriString == id }
                }
                ?: state.currentTrack
            state.copy(
                currentTrack = currentTrack,
                currentQueueIndex = if (currentIndex in state.queue.indices) currentIndex else state.currentQueueIndex,
                isPlaying = mediaController.isPlaying,
                positionMs = mediaController.currentPosition.coerceAtLeast(0L),
                durationMs = if (duration > 0L) duration else (currentTrack?.durationMs ?: 0L),
                repeatOne = mediaController.repeatMode == Player.REPEAT_MODE_ONE
            )
        }
    }

    fun setUiVisible(visible: Boolean) {
        isUiVisible = visible
        updatePositionPolling()
    }

    private fun updatePositionPolling() {
        positionJob?.cancel()
        positionJob = null
        if (!isUiVisible || !_uiState.value.isPlaying) return

        positionJob = viewModelScope.launch {
            while (isActive) {
                val activeController = controller
                if (activeController != null && activeController.isPlaying) {
                    val pos = activeController.currentPosition.coerceAtLeast(0L)
                    val dur = activeController.duration
                    _uiState.update { state ->
                        state.copy(
                            positionMs = pos,
                            durationMs = if (dur > 0L) dur else state.durationMs
                        )
                    }
                }
                delay(250L)
            }
        }
    }

    fun onPermissionResult(granted: Boolean) {
        _uiState.update { it.copy(hasPermission = granted) }
        if (!granted) return
        viewModelScope.launch {
            val defaultFolder = repository.getDefaultFolder().ifBlank { "EpicMusic" }
            _uiState.update { it.copy(selectedFolder = defaultFolder) }
            // Carga inmediata de la carpeta por defecto (1 sola consulta MediaStore)
            loadTracksForFolder(defaultFolder, refreshFolders = false)
            // Luego lista el resto de carpetas sin bloquear la pantalla inicial
            val folders = repository.listFolders()
            if (folders.isNotEmpty()) {
                _uiState.update { it.copy(folders = folders) }
            }
        }
    }

    fun selectFolder(folder: String) {
        viewModelScope.launch {
            repository.setDefaultFolder(folder)
            _uiState.update { it.copy(selectedFolder = folder) }
            loadTracksForFolder(folder, refreshFolders = false)
        }
    }

    private suspend fun loadTracksForFolder(folder: String, refreshFolders: Boolean = false) {
        _uiState.update { it.copy(isLoading = true) }
        val folderFilter = if (folder.equals("Todas", ignoreCase = true)) null else folder
        val tracks = repository.loadTracks(folderFilter)
        val folders = if (refreshFolders) repository.listFolders() else _uiState.value.folders
        val activeMediaId = controller?.currentMediaItem?.mediaId
        val activeIndex = controller?.currentMediaItemIndex ?: -1
        _uiState.update { state ->
            val updatedCurrent = (state.currentTrack ?: activeMediaId?.let { id ->
                tracks.firstOrNull { it.uriString == id }
            })?.let { current ->
                tracks.firstOrNull { it.uriString == current.uriString } ?: current
            }
            val updatedFiltered = applyFilters(tracks, state.searchQuery, state.minStarsFilter)
            val updatedQueue = if (state.queue.isEmpty() && tracks.isNotEmpty()) {
                WeightedQueueEngine.buildQueue(
                    tracks = tracks,
                    randomMode = state.randomMode,
                    currentTrackUri = updatedCurrent?.uriString
                )
            } else {
                state.queue
            }
            val resolvedIndex = if (activeIndex in updatedQueue.indices) {
                activeIndex
            } else if (updatedCurrent != null) {
                updatedQueue.indexOfFirst { it.uriString == updatedCurrent.uriString }
            } else {
                state.currentQueueIndex
            }
            state.copy(
                folders = folders,
                allTracks = tracks,
                filteredTracks = updatedFiltered,
                queue = updatedQueue,
                currentTrack = updatedCurrent,
                currentQueueIndex = resolvedIndex,
                isLoading = false
            )
        }
    }

    fun setSearchQuery(query: String) {
        _uiState.update { state ->
            state.copy(
                searchQuery = query,
                filteredTracks = applyFilters(state.allTracks, query, state.minStarsFilter)
            )
        }
    }

    fun setMinStarsFilter(minStars: Int) {
        _uiState.update { state ->
            state.copy(
                minStarsFilter = minStars,
                filteredTracks = applyFilters(state.allTracks, state.searchQuery, minStars)
            )
        }
    }

    private fun applyFilters(tracks: List<Track>, query: String, minStars: Int): List<Track> {
        val trimmed = query.trim()
        return tracks.filter { track ->
            val matchesStars = minStars == 0 || track.stars >= minStars
            val matchesQuery = trimmed.isEmpty() ||
                track.title.contains(trimmed, ignoreCase = true) ||
                track.artist.contains(trimmed, ignoreCase = true) ||
                track.album.contains(trimmed, ignoreCase = true) ||
                track.fileName.contains(trimmed, ignoreCase = true)
            matchesStars && matchesQuery
        }
    }

    fun playTrackFromLibrary(track: Track) {
        val state = _uiState.value
        val sourceTracks = if (state.filteredTracks.isNotEmpty() && state.filteredTracks.any { it.uriString == track.uriString }) {
            state.filteredTracks
        } else {
            state.allTracks
        }
        val newQueue = WeightedQueueEngine.buildQueue(
            tracks = sourceTracks,
            randomMode = state.randomMode,
            currentTrackUri = track.uriString
        )
        val targetIndex = newQueue.indexOfFirst { it.uriString == track.uriString }.coerceAtLeast(0)
        val resolvedTrack = newQueue.getOrNull(targetIndex) ?: track

        _uiState.update {
            it.copy(
                queue = newQueue,
                currentTrack = resolvedTrack,
                currentQueueIndex = targetIndex,
                positionMs = 0L,
                durationMs = resolvedTrack.durationMs
            )
        }

        val activeController = controller ?: return
        val mediaItems = newQueue.map(::toMediaItem)
        activeController.setMediaItems(mediaItems, targetIndex, 0L)
        activeController.repeatMode = if (state.repeatOne) Player.REPEAT_MODE_ONE else Player.REPEAT_MODE_ALL
        activeController.prepare()
        activeController.play()
    }

    fun playQueueIndex(index: Int) {
        val state = _uiState.value
        val target = state.queue.getOrNull(index) ?: return
        _uiState.update {
            it.copy(
                currentTrack = target,
                currentQueueIndex = index,
                positionMs = 0L,
                durationMs = target.durationMs
            )
        }
        val activeController = controller ?: return
        if (activeController.mediaItemCount != state.queue.size) {
            activeController.setMediaItems(state.queue.map(::toMediaItem), index, 0L)
            activeController.prepare()
        } else {
            activeController.seekTo(index, 0L)
        }
        activeController.play()
    }

    fun togglePlayPause() {
        val activeController = controller ?: return
        if (activeController.isPlaying) {
            activeController.pause()
        } else if (activeController.mediaItemCount > 0) {
            activeController.play()
        } else {
            val first = _uiState.value.filteredTracks.firstOrNull()
                ?: _uiState.value.allTracks.firstOrNull()
            if (first != null) {
                playTrackFromLibrary(first)
            }
        }
    }

    fun skipNext() {
        val activeController = controller ?: return
        if (activeController.hasNextMediaItem()) {
            activeController.seekToNextMediaItem()
            activeController.play()
        } else if (activeController.mediaItemCount > 0) {
            activeController.seekTo(0, 0L)
            activeController.play()
        }
    }

    fun skipPrev() {
        val activeController = controller ?: return
        if (activeController.currentPosition > 3000L) {
            activeController.seekTo(0L)
        } else if (activeController.hasPreviousMediaItem()) {
            activeController.seekToPreviousMediaItem()
            activeController.play()
        } else if (activeController.mediaItemCount > 0) {
            activeController.seekTo(activeController.mediaItemCount - 1, 0L)
            activeController.play()
        }
    }

    fun seekTo(ms: Long) {
        val clamped = ms.coerceAtLeast(0L)
        _uiState.update { it.copy(positionMs = clamped) }
        controller?.seekTo(clamped)
    }

    fun toggleRandomMode() {
        val state = _uiState.value
        val newRandom = !state.randomMode
        viewModelScope.launch {
            repository.setRandomMode(newRandom)
        }

        val currentUri = state.currentTrack?.uriString
        val sourceTracks = state.allTracks.ifEmpty { state.queue }
        val rebuiltQueue = if (sourceTracks.isNotEmpty()) {
            WeightedQueueEngine.buildQueue(
                tracks = sourceTracks,
                randomMode = newRandom,
                currentTrackUri = currentUri
            )
        } else {
            emptyList()
        }
        val newCurrentIndex = if (currentUri != null) {
            rebuiltQueue.indexOfFirst { it.uriString == currentUri }.coerceAtLeast(0)
        } else {
            -1
        }

        _uiState.update {
            it.copy(
                randomMode = newRandom,
                queue = rebuiltQueue,
                currentQueueIndex = newCurrentIndex
            )
        }

        val activeController = controller ?: return
        if (rebuiltQueue.isNotEmpty() && newCurrentIndex >= 0) {
            val currentPos = activeController.currentPosition.coerceAtLeast(0L)
            val wasPlaying = activeController.isPlaying
            activeController.setMediaItems(rebuiltQueue.map(::toMediaItem), newCurrentIndex, currentPos)
            activeController.prepare()
            if (wasPlaying) {
                activeController.play()
            }
        }
    }

    fun toggleRepeatOne() {
        val newRepeat = !_uiState.value.repeatOne
        viewModelScope.launch {
            repository.setRepeatOne(newRepeat)
        }
        _uiState.update { it.copy(repeatOne = newRepeat) }
        controller?.repeatMode = if (newRepeat) Player.REPEAT_MODE_ONE else Player.REPEAT_MODE_ALL
    }

    fun rateTrack(track: Track, stars: Int) {
        val clamped = stars.coerceIn(1, 3)
        val newStars = if (track.stars == clamped) 0 else clamped
        viewModelScope.launch {
            repository.setRating(track, newStars)
        }
        _uiState.update { state ->
            val updatedAll = state.allTracks.map {
                if (it.uriString == track.uriString) it.copy(stars = newStars) else it
            }
            val updatedFiltered = applyFilters(updatedAll, state.searchQuery, state.minStarsFilter)
            val updatedQueue = state.queue.map {
                if (it.uriString == track.uriString) it.copy(stars = newStars) else it
            }
            val updatedCurrent = state.currentTrack?.let {
                if (it.uriString == track.uriString) it.copy(stars = newStars) else it
            }
            state.copy(
                allTracks = updatedAll,
                filteredTracks = updatedFiltered,
                queue = updatedQueue,
                currentTrack = updatedCurrent
            )
        }
    }

    fun requestDeleteTrack(track: Track) {
        _uiState.update { it.copy(pendingDeleteTrack = track) }
    }

    fun cancelDeleteTrack() {
        _uiState.update { it.copy(pendingDeleteTrack = null) }
    }

    fun confirmDeleteTrack(onRequestIntentSender: (IntentSender, Track) -> Unit) {
        val track = _uiState.value.pendingDeleteTrack ?: return
        val app = getApplication<Application>()
        val uri = track.uriString.toUri()

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            try {
                val pendingIntent = MediaStore.createDeleteRequest(app.contentResolver, listOf(uri))
                onRequestIntentSender(pendingIntent.intentSender, track)
            } catch (_: Throwable) {
                cancelDeleteTrack()
            }
        } else {
            viewModelScope.launch {
                try {
                    val rows = app.contentResolver.delete(uri, null, null)
                    if (rows > 0) {
                        onDeleteConfirmed(track)
                    } else {
                        cancelDeleteTrack()
                    }
                } catch (sec: SecurityException) {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && sec is RecoverableSecurityException) {
                        onRequestIntentSender(sec.userAction.actionIntent.intentSender, track)
                    } else {
                        cancelDeleteTrack()
                    }
                }
            }
        }
    }

    fun onDeleteConfirmed(track: Track) {
        viewModelScope.launch {
            repository.deleteRating(track)
        }
        val state = _uiState.value
        val wasCurrent = state.currentTrack?.uriString == track.uriString
        val updatedAll = state.allTracks.filterNot { it.uriString == track.uriString }
        val updatedFiltered = applyFilters(updatedAll, state.searchQuery, state.minStarsFilter)
        val updatedQueue = state.queue.filterNot { it.uriString == track.uriString }

        val activeController = controller
        if (activeController != null) {
            for (i in activeController.mediaItemCount - 1 downTo 0) {
                if (activeController.getMediaItemAt(i).mediaId == track.uriString) {
                    activeController.removeMediaItem(i)
                }
            }
        }

        val nextIndex = if (wasCurrent && updatedQueue.isNotEmpty()) {
            state.currentQueueIndex.coerceIn(0, updatedQueue.lastIndex)
        } else if (state.currentTrack != null) {
            updatedQueue.indexOfFirst { it.uriString == state.currentTrack.uriString }
        } else {
            -1
        }
        val nextTrack = if (wasCurrent) updatedQueue.getOrNull(nextIndex) else state.currentTrack

        _uiState.update {
            it.copy(
                pendingDeleteTrack = null,
                allTracks = updatedAll,
                filteredTracks = updatedFiltered,
                queue = updatedQueue,
                currentTrack = nextTrack,
                currentQueueIndex = nextIndex,
                durationMs = if (wasCurrent) (nextTrack?.durationMs ?: 0L) else it.durationMs,
                positionMs = if (wasCurrent) 0L else it.positionMs
            )
        }
    }

    private fun incrementLocalPlayCount(uriString: String) {
        _uiState.update { state ->
            val updatedAll = state.allTracks.map {
                if (it.uriString == uriString) it.copy(playCount = it.playCount + 1) else it
            }
            val updatedQueue = state.queue.map {
                if (it.uriString == uriString) it.copy(playCount = it.playCount + 1) else it
            }
            val updatedCurrent = state.currentTrack?.let {
                if (it.uriString == uriString) it.copy(playCount = it.playCount + 1) else it
            }
            state.copy(
                allTracks = updatedAll,
                filteredTracks = applyFilters(updatedAll, state.searchQuery, state.minStarsFilter),
                queue = updatedQueue,
                currentTrack = updatedCurrent
            )
        }
    }

    private fun toMediaItem(track: Track): MediaItem {
        val metadata = MediaMetadata.Builder()
            .setTitle(track.title)
            .setArtist(track.artist.ifBlank { track.folderName })
            .setAlbumTitle(track.album.ifBlank { track.folderName })
            .setDurationMs(track.durationMs.takeIf { it > 0L })
            .build()

        return MediaItem.Builder()
            .setMediaId(track.uriString)
            .setUri(track.uriString.toUri())
            .setMediaMetadata(metadata)
            .build()
    }

    override fun onCleared() {
        positionJob?.cancel()
        controllerJob?.cancel()
        controller?.removeListener(playerListener)
        controller?.release()
        controller = null
        super.onCleared()
    }
}
