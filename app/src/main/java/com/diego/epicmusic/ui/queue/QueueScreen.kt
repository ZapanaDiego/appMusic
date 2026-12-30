package com.diego.epicmusic.ui.queue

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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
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
fun QueueScreen(
    uiState: PlayerUiState,
    onQueueIndexClick: (Int) -> Unit,
    onToggleRandomMode: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .background(BgAbyssal)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column {
                Text(
                    text = "Cola de reproducción",
                    color = TextPrimary,
                    fontSize = 22.sp,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = if (uiState.randomMode) {
                        "Aleatoria ponderada · ${uiState.queue.size} pistas"
                    } else {
                        "Orden de biblioteca · ${uiState.queue.size} pistas"
                    },
                    color = TextSecondary,
                    fontSize = 13.sp
                )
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
                        contentDescription = "Alternar cola ponderada",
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

        if (uiState.queue.isEmpty()) {
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.QueueMusic,
                        contentDescription = null,
                        tint = TextSecondary,
                        modifier = Modifier.size(44.dp)
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    Text(
                        text = "La cola está vacía",
                        color = TextSecondary,
                        fontSize = 14.sp
                    )
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(start = 12.dp, end = 12.dp, bottom = 16.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                itemsIndexed(
                    items = uiState.queue,
                    key = { index, track -> "${index}_${track.uriString}" }
                ) { index, track ->
                    val isCurrent = index == uiState.currentQueueIndex ||
                        (uiState.currentQueueIndex < 0 && uiState.currentTrack?.uriString == track.uriString)
                    QueueTrackRow(
                        index = index,
                        track = track,
                        isCurrent = isCurrent,
                        isPlaying = isCurrent && uiState.isPlaying,
                        onClick = { onQueueIndexClick(index) }
                    )
                }
            }
        }
    }
}

@Composable
private fun QueueTrackRow(
    index: Int,
    track: Track,
    isCurrent: Boolean,
    isPlaying: Boolean,
    onClick: () -> Unit
) {
    val weightLabel = when (track.stars) {
        3 -> "10x"
        2 -> "4x"
        1 -> "2x"
        else -> "1x"
    }
    val weightColor = when (track.stars) {
        3 -> NeonPink
        2 -> PeakAmber
        1 -> NeonCyan
        else -> TextSecondary
    }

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
                .size(34.dp)
                .clip(RoundedCornerShape(9.dp))
                .background(if (isCurrent) NeonViolet.copy(alpha = 0.25f) else BgSurface),
            contentAlignment = Alignment.Center
        ) {
            if (isCurrent) {
                MiniEqualizer(
                    isPlaying = isPlaying,
                    modifier = Modifier.size(width = 18.dp, height = 16.dp)
                )
            } else {
                Text(
                    text = "${index + 1}",
                    color = TextSecondary,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium
                )
            }
        }

        Spacer(modifier = Modifier.width(12.dp))

        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = track.title,
                color = if (isCurrent) NeonCyan else TextPrimary,
                fontSize = 14.sp,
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

        if (track.stars > 0) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.padding(end = 6.dp)
            ) {
                Text(
                    text = "${track.stars}",
                    color = weightColor,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold
                )
                Icon(
                    imageVector = Icons.Rounded.Star,
                    contentDescription = null,
                    tint = weightColor,
                    modifier = Modifier.size(13.dp)
                )
            }
        }

        Surface(
            shape = RoundedCornerShape(8.dp),
            color = weightColor.copy(alpha = 0.14f)
        ) {
            Text(
                text = weightLabel,
                color = weightColor,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
            )
        }
    }
}
