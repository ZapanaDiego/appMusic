package com.diego.epicmusic.ui.library

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowDropDown
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.StarOutline
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.diego.epicmusic.domain.model.Track
import com.diego.epicmusic.ui.player.MiniEqualizer
import com.diego.epicmusic.ui.player.PlayerUiState
import com.diego.epicmusic.ui.player.formatDuration
import com.diego.epicmusic.ui.theme.BgAbyssal
import com.diego.epicmusic.ui.theme.BgSurface
import com.diego.epicmusic.ui.theme.BgSurfaceElevated
import com.diego.epicmusic.ui.theme.NeonCyan
import com.diego.epicmusic.ui.theme.NeonPink
import com.diego.epicmusic.ui.theme.NeonViolet
import com.diego.epicmusic.ui.theme.PeakAmber
import com.diego.epicmusic.ui.theme.TextPrimary
import com.diego.epicmusic.ui.theme.TextSecondary

@Composable
fun LibraryScreen(
    uiState: PlayerUiState,
    onRequestPermission: () -> Unit,
    onSelectFolder: (String) -> Unit,
    onSearchQueryChange: (String) -> Unit,
    onMinStarsFilterChange: (Int) -> Unit,
    onToggleRandomMode: () -> Unit,
    onTrackClick: (Track) -> Unit,
    onRateTrack: (Track, Int) -> Unit,
    onRequestDelete: (Track) -> Unit = {},
    modifier: Modifier = Modifier
) {
    if (!uiState.hasPermission) {
        PermissionEmptyState(
            onRequestPermission = onRequestPermission,
            modifier = modifier
        )
        return
    }

    var folderMenuExpanded by remember { mutableStateOf(false) }

    val folderOptions = remember(uiState.folders, uiState.selectedFolder) {
        buildList<String> {
            if (uiState.folders.any { it.equals("EpicMusic", ignoreCase = true) }) {
                add(uiState.folders.first { it.equals("EpicMusic", ignoreCase = true) })
            } else {
                add("EpicMusic")
            }
            uiState.folders.forEach { folder ->
                if (none { it.equals(folder, ignoreCase = true) }) {
                    add(folder)
                }
            }
            if (none { it.equals("Todas", ignoreCase = true) }) {
                add("Todas")
            }
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(BgAbyssal)
    ) {
        // Header with selectable folder dropdown, count, and quick RND ★ button
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Box {
                Column(
                    modifier = Modifier
                        .clip(RoundedCornerShape(12.dp))
                        .clickable { folderMenuExpanded = true }
                        .padding(horizontal = 4.dp, vertical = 2.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = uiState.selectedFolder,
                            color = TextPrimary,
                            fontSize = 24.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Icon(
                            imageVector = Icons.Rounded.ArrowDropDown,
                            contentDescription = "Cambiar carpeta",
                            tint = NeonCyan,
                            modifier = Modifier.size(28.dp)
                        )
                    }
                    val count = uiState.filteredTracks.size
                    Text(
                        text = if (count == 1) "1 pista" else "$count pistas",
                        color = TextSecondary,
                        fontSize = 13.sp
                    )
                }

                DropdownMenu(
                    expanded = folderMenuExpanded,
                    onDismissRequest = { folderMenuExpanded = false },
                    modifier = Modifier.background(BgSurfaceElevated)
                ) {
                    folderOptions.forEach { folder ->
                        val selected = folder.equals(uiState.selectedFolder, ignoreCase = true)
                        DropdownMenuItem(
                            text = {
                                Text(
                                    text = folder,
                                    color = if (selected) NeonCyan else TextPrimary,
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal
                                )
                            },
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Rounded.FolderOpen,
                                    contentDescription = null,
                                    tint = if (selected) NeonCyan else TextSecondary,
                                    modifier = Modifier.size(18.dp)
                                )
                            },
                            onClick = {
                                folderMenuExpanded = false
                                onSelectFolder(folder)
                            }
                        )
                    }
                }
            }

            Surface(
                shape = RoundedCornerShape(14.dp),
                color = if (uiState.randomMode) NeonPink.copy(alpha = 0.22f) else BgSurfaceElevated,
                modifier = Modifier
                    .border(
                        width = 1.dp,
                        color = if (uiState.randomMode) NeonPink else Color(0xFF2B2B42),
                        shape = RoundedCornerShape(14.dp)
                    )
                    .clip(RoundedCornerShape(14.dp))
                    .clickable { onToggleRandomMode() }
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Shuffle,
                        contentDescription = "Modo aleatorio ponderado",
                        tint = if (uiState.randomMode) NeonPink else NeonCyan,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = "RND ★",
                        color = if (uiState.randomMode) TextPrimary else TextSecondary,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }

        // Clean search bar
        OutlinedTextField(
            value = uiState.searchQuery,
            onValueChange = onSearchQueryChange,
            singleLine = true,
            placeholder = {
                Text(
                    text = "Buscar título, artista o álbum",
                    color = TextSecondary,
                    fontSize = 14.sp
                )
            },
            leadingIcon = {
                Icon(
                    imageVector = Icons.Rounded.Search,
                    contentDescription = null,
                    tint = TextSecondary
                )
            },
            trailingIcon = {
                if (uiState.searchQuery.isNotEmpty()) {
                    IconButton(onClick = { onSearchQueryChange("") }) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = "Limpiar búsqueda",
                            tint = TextSecondary
                        )
                    }
                }
            },
            shape = RoundedCornerShape(14.dp),
            colors = OutlinedTextFieldDefaults.colors(
                focusedContainerColor = BgSurface,
                unfocusedContainerColor = BgSurface,
                focusedBorderColor = NeonCyan,
                unfocusedBorderColor = Color(0xFF25253A),
                focusedTextColor = TextPrimary,
                unfocusedTextColor = TextPrimary,
                cursorColor = NeonCyan
            ),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
        )

        Spacer(modifier = Modifier.height(10.dp))

        // Filter chips: Todas, 2★+, 3★
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            FilterPill(
                label = "Todas",
                selected = uiState.minStarsFilter == 0,
                accentColor = NeonCyan,
                onClick = { onMinStarsFilterChange(0) }
            )
            FilterPill(
                label = "2★+",
                selected = uiState.minStarsFilter == 2,
                accentColor = PeakAmber,
                onClick = { onMinStarsFilterChange(2) }
            )
            FilterPill(
                label = "3★",
                selected = uiState.minStarsFilter == 3,
                accentColor = NeonPink,
                onClick = { onMinStarsFilterChange(3) }
            )
        }

        Spacer(modifier = Modifier.height(10.dp))

        when {
            uiState.isLoading -> {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center
                ) {
                    CircularProgressIndicator(color = NeonCyan)
                }
            }
            uiState.filteredTracks.isEmpty() -> {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(32.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(
                            imageVector = Icons.Rounded.MusicNote,
                            contentDescription = null,
                            tint = TextSecondary,
                            modifier = Modifier.size(44.dp)
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        Text(
                            text = if (uiState.allTracks.isEmpty()) {
                                "No se encontraron canciones en ${uiState.selectedFolder}"
                            } else {
                                "Sin resultados para este filtro"
                            },
                            color = TextSecondary,
                            textAlign = TextAlign.Center,
                            fontSize = 14.sp
                        )
                    }
                }
            }
            else -> {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(start = 12.dp, end = 12.dp, bottom = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    items(
                        items = uiState.filteredTracks,
                        key = { it.uriString }
                    ) { track ->
                        val isCurrent = uiState.currentTrack?.uriString == track.uriString
                        TrackRow(
                            track = track,
                            isCurrent = isCurrent,
                            isPlaying = isCurrent && uiState.isPlaying,
                            onClick = { onTrackClick(track) },
                            onRate = { stars -> onRateTrack(track, stars) },
                            onDeleteClick = { onRequestDelete(track) }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun FilterPill(
    label: String,
    selected: Boolean,
    accentColor: Color,
    onClick: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = if (selected) accentColor.copy(alpha = 0.20f) else BgSurface,
        modifier = Modifier
            .border(
                width = 1.dp,
                color = if (selected) accentColor else Color(0xFF25253A),
                shape = RoundedCornerShape(20.dp)
            )
            .clip(RoundedCornerShape(20.dp))
            .clickable(onClick = onClick)
    ) {
        Text(
            text = label,
            color = if (selected) accentColor else TextSecondary,
            fontSize = 13.sp,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp)
        )
    }
}

@Composable
private fun TrackRow(
    track: Track,
    isCurrent: Boolean,
    isPlaying: Boolean,
    onClick: () -> Unit,
    onRate: (Int) -> Unit,
    onDeleteClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(if (isCurrent) BgSurfaceElevated else Color.Transparent)
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(40.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(if (isCurrent) NeonViolet.copy(alpha = 0.25f) else BgSurface),
            contentAlignment = Alignment.Center
        ) {
            if (isCurrent) {
                MiniEqualizer(
                    isPlaying = isPlaying,
                    modifier = Modifier.size(width = 20.dp, height = 18.dp)
                )
            } else {
                Icon(
                    imageVector = Icons.Rounded.MusicNote,
                    contentDescription = null,
                    tint = TextSecondary,
                    modifier = Modifier.size(20.dp)
                )
            }
        }

        Spacer(modifier = Modifier.width(12.dp))

        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = track.title,
                color = if (isCurrent) NeonCyan else TextPrimary,
                fontSize = 15.sp,
                fontWeight = if (isCurrent) FontWeight.SemiBold else FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = "${track.artist.ifBlank { track.folderName }} · ${formatDuration(track.durationMs)}",
                color = TextSecondary,
                fontSize = 12.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        Spacer(modifier = Modifier.width(8.dp))

        // Direct touchable 1-3 stars
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            for (star in 1..3) {
                val filled = track.stars >= star
                val tint = when {
                    !filled -> TextSecondary.copy(alpha = 0.45f)
                    track.stars == 3 -> NeonPink
                    else -> PeakAmber
                }
                Icon(
                    imageVector = if (filled) Icons.Rounded.Star else Icons.Rounded.StarOutline,
                    contentDescription = "Calificar $star estrellas",
                    tint = tint,
                    modifier = Modifier
                        .size(24.dp)
                        .clip(CircleShape)
                        .clickable { onRate(star) }
                        .padding(2.dp)
                )
            }
            Spacer(modifier = Modifier.width(2.dp))
            Icon(
                imageVector = Icons.Rounded.DeleteOutline,
                contentDescription = "Eliminar canción",
                tint = TextSecondary.copy(alpha = 0.55f),
                modifier = Modifier
                    .size(24.dp)
                    .clip(CircleShape)
                    .clickable(onClick = onDeleteClick)
                    .padding(3.dp)
            )
        }
    }
}

@Composable
private fun PermissionEmptyState(
    onRequestPermission: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .background(BgAbyssal)
            .padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Box(
            modifier = Modifier
                .size(84.dp)
                .clip(CircleShape)
                .background(BgSurfaceElevated)
                .border(1.5.dp, NeonViolet, CircleShape),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Rounded.MusicNote,
                contentDescription = null,
                tint = NeonCyan,
                modifier = Modifier.size(40.dp)
            )
        }
        Spacer(modifier = Modifier.height(20.dp))
        Text(
            text = "Tu música local, con estilo neón",
            color = TextPrimary,
            fontSize = 20.sp,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center
        )
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = "Necesitamos permiso de lectura de audio para cargar tu carpeta EpicMusic y mostrar tus pistas.",
            color = TextSecondary,
            fontSize = 14.sp,
            textAlign = TextAlign.Center
        )
        Spacer(modifier = Modifier.height(24.dp))
        Button(
            onClick = onRequestPermission,
            shape = RoundedCornerShape(14.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = NeonViolet,
                contentColor = TextPrimary
            )
        ) {
            Text(
                text = "Permitir acceso a música local",
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
            )
        }
    }
}
