package com.diego.epicmusic

import android.app.Activity
import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import com.diego.epicmusic.ui.components.DeleteTrackDialog
import com.diego.epicmusic.ui.components.MiniPlayerBar
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.diego.epicmusic.service.SpectrumHub
import com.diego.epicmusic.ui.library.LibraryScreen
import com.diego.epicmusic.ui.player.MiniEqualizer
import com.diego.epicmusic.ui.player.NowPlayingScreen
import com.diego.epicmusic.ui.player.PlayerUiState
import com.diego.epicmusic.ui.player.PlayerViewModel
import com.diego.epicmusic.ui.queue.QueueScreen
import com.diego.epicmusic.ui.theme.BgAbyssal
import com.diego.epicmusic.ui.theme.BgSurface
import com.diego.epicmusic.ui.theme.BgSurfaceElevated
import com.diego.epicmusic.ui.theme.EpicMusicTheme
import com.diego.epicmusic.ui.theme.NeonCyan
import com.diego.epicmusic.ui.theme.NeonViolet
import com.diego.epicmusic.ui.theme.TextPrimary
import com.diego.epicmusic.ui.theme.TextSecondary

private enum class AppTab(
    val label: String,
    val icon: ImageVector
) {
    LIBRARY("EpicMusic", Icons.Rounded.LibraryMusic),
    PLAYER("Reproductor", Icons.Rounded.GraphicEq),
    QUEUE("Cola", Icons.AutoMirrored.Rounded.QueueMusic)
}

class MainActivity : ComponentActivity() {

    private val viewModel: PlayerViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        setContent {
            EpicMusicTheme {
                val uiState by viewModel.uiState.collectAsState()
                var selectedTabIndex by rememberSaveable { mutableIntStateOf(AppTab.LIBRARY.ordinal) }
                val currentTab = AppTab.entries[selectedTabIndex]
                var isResumed by rememberSaveable { mutableIntStateOf(0) }
                var pendingIntentTrack by remember { mutableStateOf<com.diego.epicmusic.domain.model.Track?>(null) }

                val deleteLauncher = rememberLauncherForActivityResult(
                    contract = ActivityResultContracts.StartIntentSenderForResult()
                ) { result ->
                    val target = pendingIntentTrack
                    pendingIntentTrack = null
                    if (result.resultCode == Activity.RESULT_OK && target != null) {
                        viewModel.onDeleteConfirmed(target)
                    } else {
                        viewModel.cancelDeleteTrack()
                    }
                }

                val lifecycleOwner = this@MainActivity
                DisposableEffect(lifecycleOwner) {
                    val observer = LifecycleEventObserver { _, event ->
                        when (event) {
                            Lifecycle.Event.ON_RESUME -> {
                                isResumed = 1
                                viewModel.setUiVisible(true)
                            }
                            Lifecycle.Event.ON_PAUSE -> {
                                isResumed = 0
                                SpectrumHub.isVisualizerActive = false
                                SpectrumHub.clear()
                                viewModel.setUiVisible(false)
                            }
                            else -> Unit
                        }
                    }
                    lifecycleOwner.lifecycle.addObserver(observer)
                    onDispose {
                        lifecycleOwner.lifecycle.removeObserver(observer)
                        SpectrumHub.isVisualizerActive = false
                        SpectrumHub.clear()
                        viewModel.setUiVisible(false)
                    }
                }

                // Solo ejecutar FFT cuando la app está visible Y en la pestaña Reproductor (0% CPU en Biblioteca/Cola/Segundo plano)
                LaunchedEffect(isResumed, currentTab) {
                    val active = isResumed == 1 && currentTab == AppTab.PLAYER
                    SpectrumHub.isVisualizerActive = active
                    if (!active) {
                        SpectrumHub.clear()
                    }
                }

                val audioPermission = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    Manifest.permission.READ_MEDIA_AUDIO
                } else {
                    Manifest.permission.READ_EXTERNAL_STORAGE
                }

                val permissionsToRequest = buildList {
                    add(audioPermission)
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        add(Manifest.permission.POST_NOTIFICATIONS)
                    }
                }.toTypedArray()

                val permissionLauncher = rememberLauncherForActivityResult(
                    contract = ActivityResultContracts.RequestMultiplePermissions()
                ) { results ->
                    val audioGranted = results[audioPermission] == true ||
                        hasAudioPermission(audioPermission)
                    viewModel.onPermissionResult(audioGranted)
                }

                LaunchedEffect(Unit) {
                    if (hasAudioPermission(audioPermission)) {
                        viewModel.onPermissionResult(true)
                    } else {
                        permissionLauncher.launch(permissionsToRequest)
                    }
                }

                // uiState and currentTab moved above for FFT gating

                Scaffold(
                    containerColor = BgAbyssal,
                    bottomBar = {
                        Column(modifier = Modifier.background(BgSurface)) {
                            val currentTrack = uiState.currentTrack
                            if (currentTab != AppTab.PLAYER && currentTrack != null) {
                                MiniPlayerBar(
                                    uiState = uiState,
                                    onOpenPlayer = { selectedTabIndex = AppTab.PLAYER.ordinal },
                                    onTogglePlayPause = viewModel::togglePlayPause,
                                    onSkipNext = viewModel::skipNext
                                )
                            }

                            NavigationBar(
                                containerColor = BgSurface,
                                tonalElevation = 0.dp
                            ) {
                                AppTab.entries.forEach { tab ->
                                    val selected = tab == currentTab
                                    NavigationBarItem(
                                        selected = selected,
                                        onClick = { selectedTabIndex = tab.ordinal },
                                        icon = {
                                            Icon(
                                                imageVector = tab.icon,
                                                contentDescription = tab.label
                                            )
                                        },
                                        label = {
                                            Text(
                                                text = tab.label,
                                                fontSize = 11.sp,
                                                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal
                                            )
                                        },
                                        colors = NavigationBarItemDefaults.colors(
                                            selectedIconColor = NeonCyan,
                                            selectedTextColor = NeonCyan,
                                            unselectedIconColor = TextSecondary,
                                            unselectedTextColor = TextSecondary,
                                            indicatorColor = NeonViolet.copy(alpha = 0.22f)
                                        )
                                    )
                                }
                            }
                        }
                    }
                ) { innerPadding ->
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(innerPadding)
                    ) {
                        when (currentTab) {
                            AppTab.LIBRARY -> LibraryScreen(
                                uiState = uiState,
                                onRequestPermission = { permissionLauncher.launch(permissionsToRequest) },
                                onSelectFolder = viewModel::selectFolder,
                                onSearchQueryChange = viewModel::setSearchQuery,
                                onMinStarsFilterChange = viewModel::setMinStarsFilter,
                                onToggleRandomMode = viewModel::toggleRandomMode,
                                onTrackClick = { track ->
                                    viewModel.playTrackFromLibrary(track)
                                },
                                onRateTrack = viewModel::rateTrack,
                                onRequestDelete = viewModel::requestDeleteTrack
                            )

                            AppTab.PLAYER -> NowPlayingScreen(
                                uiState = uiState,
                                onBack = { selectedTabIndex = AppTab.LIBRARY.ordinal },
                                onTogglePlayPause = viewModel::togglePlayPause,
                                onSkipNext = viewModel::skipNext,
                                onSkipPrev = viewModel::skipPrev,
                                onSeekTo = viewModel::seekTo,
                                onToggleRandomMode = viewModel::toggleRandomMode,
                                onToggleRepeatOne = viewModel::toggleRepeatOne,
                                onRateTrack = viewModel::rateTrack,
                                onRequestDelete = viewModel::requestDeleteTrack
                            )

                            AppTab.QUEUE -> QueueScreen(
                                uiState = uiState,
                                onQueueIndexClick = viewModel::playQueueIndex,
                                onToggleRandomMode = viewModel::toggleRandomMode
                            )
                        }
                    }
                }

                val trackToDelete = uiState.pendingDeleteTrack
                if (trackToDelete != null) {
                    DeleteTrackDialog(
                        track = trackToDelete,
                        onConfirm = {
                            viewModel.confirmDeleteTrack { intentSender, track ->
                                pendingIntentTrack = track
                                deleteLauncher.launch(IntentSenderRequest.Builder(intentSender).build())
                            }
                        },
                        onDismiss = viewModel::cancelDeleteTrack
                    )
                }
            }
        }
    }

    private fun hasAudioPermission(permission: String): Boolean {
        return ContextCompat.checkSelfPermission(this, permission) == PackageManager.PERMISSION_GRANTED
    }
}
