package com.diego.epicmusic.ui.player

import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.RepeatOne
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.StarOutline
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.diego.epicmusic.domain.model.Track
import com.diego.epicmusic.service.SpectrumHub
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
fun NowPlayingScreen(
    uiState: PlayerUiState,
    onBack: () -> Unit,
    onTogglePlayPause: () -> Unit,
    onSkipNext: () -> Unit,
    onSkipPrev: () -> Unit,
    onSeekTo: (Long) -> Unit,
    onToggleRandomMode: () -> Unit,
    onToggleRepeatOne: () -> Unit,
    onRateTrack: (Track, Int) -> Unit,
    onRequestDelete: (Track) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val bars by SpectrumHub.bars.collectAsState()
    val peaks by SpectrumHub.peaks.collectAsState()
    val bassEnergy by SpectrumHub.bassEnergy.collectAsState()
    val melodyEnergy by SpectrumHub.melodyEnergy.collectAsState()
    val beatPulse by SpectrumHub.beatPulse.collectAsState()
    val melodyPulse by SpectrumHub.melodyPulse.collectAsState()

    var vizModeName by rememberSaveable { mutableStateOf(VisualizerMode.MIRROR.name) }
    val vizMode = VisualizerMode.entries.firstOrNull { it.name == vizModeName } ?: VisualizerMode.MIRROR

    val track = uiState.currentTrack
    val totalDurationMs = uiState.durationMs.takeIf { it > 0L } ?: (track?.durationMs ?: 0L)

    var isSeeking by remember { mutableStateOf(false) }
    var seekFraction by remember { mutableFloatStateOf(0f) }

    val displayedPositionMs = if (isSeeking && totalDurationMs > 0L) {
        (seekFraction * totalDurationMs).toLong()
    } else {
        uiState.positionMs.coerceIn(0L, totalDurationMs.coerceAtLeast(1L))
    }

    val sliderValue = if (isSeeking) {
        seekFraction
    } else if (totalDurationMs > 0L) {
        (uiState.positionMs.toFloat() / totalDurationMs.toFloat()).coerceIn(0f, 1f)
    } else {
        0f
    }

    val bassColor = lerp(NeonCyan, NeonPink, (beatPulse * 0.85f + bassEnergy * 0.15f).coerceIn(0f, 1f))
    val melodyColor = lerp(NeonViolet, PeakAmber, (melodyPulse * 0.80f + melodyEnergy * 0.20f).coerceIn(0f, 1f))

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(BgAbyssal)
            .drawBehind {
                // Mitad IZQUIERDA: luz exclusiva de BAJOS con degradado suave hacia el centro
                val bassAlpha = (0.12f + bassEnergy * 0.20f + beatPulse * 0.30f).coerceIn(0f, 0.56f)
                drawRect(
                    brush = Brush.horizontalGradient(
                        0.0f to bassColor.copy(alpha = bassAlpha),
                        0.38f to bassColor.copy(alpha = bassAlpha * 0.45f),
                        0.50f to Color.Transparent,
                        startX = 0f,
                        endX = size.width
                    ),
                    size = androidx.compose.ui.geometry.Size(size.width * 0.5f, size.height)
                )

                // Mitad DERECHA: luz exclusiva de MELODÍA con degradado suave desde el centro
                val melAlpha = (0.10f + melodyEnergy * 0.18f + melodyPulse * 0.26f).coerceIn(0f, 0.50f)
                drawRect(
                    brush = Brush.horizontalGradient(
                        0.50f to Color.Transparent,
                        0.62f to melodyColor.copy(alpha = melAlpha * 0.45f),
                        1.0f to melodyColor.copy(alpha = melAlpha),
                        startX = 0f,
                        endX = size.width
                    ),
                    topLeft = Offset(size.width * 0.5f, 0f),
                    size = androidx.compose.ui.geometry.Size(size.width * 0.5f, size.height)
                )
            }
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 24.dp, vertical = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // Minimal header with delete button
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                IconButton(onClick = onBack) {
                    Icon(
                        imageVector = Icons.Rounded.KeyboardArrowDown,
                        contentDescription = "Volver",
                        tint = TextPrimary,
                        modifier = Modifier.size(30.dp)
                    )
                }

                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = "REPRODUCIENDO DESDE",
                        color = TextSecondary,
                        fontSize = 10.sp,
                        letterSpacing = 1.4.sp,
                        fontWeight = FontWeight.Medium
                    )
                    Text(
                        text = track?.folderName ?: uiState.selectedFolder,
                        color = NeonCyan,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                if (track != null) {
                    IconButton(onClick = { onRequestDelete(track) }) {
                        Icon(
                            imageVector = Icons.Rounded.DeleteOutline,
                            contentDescription = "Eliminar canción",
                            tint = NeonPink.copy(alpha = 0.85f),
                            modifier = Modifier.size(22.dp)
                        )
                    }
                } else {
                    Spacer(modifier = Modifier.size(48.dp))
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            // Emblema circular de la musiquita: se mueve SOLO al ritmo de los BAJOS
            val emblemScale = 1f + beatPulse * 0.18f + bassEnergy * 0.05f
            Box(
                modifier = Modifier
                    .size(102.dp)
                    .graphicsLayer {
                        scaleX = emblemScale
                        scaleY = emblemScale
                    }
                    .clip(CircleShape)
                    .background(
                        Brush.radialGradient(
                            colors = listOf(
                                bassColor.copy(alpha = 0.32f + bassEnergy * 0.22f + beatPulse * 0.24f),
                                BgSurfaceElevated
                            )
                        )
                    )
                    .border(
                        width = (2f + beatPulse * 2.8f).dp,
                        brush = Brush.linearGradient(
                            colors = listOf(bassColor, NeonViolet, melodyColor)
                        ),
                        shape = CircleShape
                    ),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.MusicNote,
                    contentDescription = null,
                    tint = TextPrimary,
                    modifier = Modifier.size(44.dp)
                )
            }

            Spacer(modifier = Modifier.height(16.dp))

            // Title & artist
            Text(
                text = track?.title ?: "Sin canción activa",
                color = TextPrimary,
                fontSize = 21.sp,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(horizontal = 8.dp)
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = track?.artist?.ifBlank { track.folderName } ?: "Elige una pista de tu biblioteca",
                color = TextSecondary,
                fontSize = 14.sp,
                textAlign = TextAlign.Center,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )

            Spacer(modifier = Modifier.height(10.dp))

            // Visualizer style selector (sin botón de 180ms) + indicadores duales BAJOS / MELODÍA
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    VisualizerMode.entries.forEach { mode ->
                        val selected = mode == vizMode
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = if (selected) bassColor.copy(alpha = 0.22f) else BgSurface,
                            modifier = Modifier
                                .border(
                                    width = 1.dp,
                                    color = if (selected) NeonCyan else Color(0xFF25253A),
                                    shape = RoundedCornerShape(12.dp)
                                )
                                .clip(RoundedCornerShape(12.dp))
                                .clickable { vizModeName = mode.name }
                        ) {
                            Text(
                                text = mode.label,
                                color = if (selected) TextPrimary else TextSecondary,
                                fontSize = 11.sp,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp)
                            )
                        }
                    }
                }

                // Indicadores de luz independientes: BAJOS y MELODÍA
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .size((7f + beatPulse * 4f).dp)
                                .clip(CircleShape)
                                .background(bassColor.copy(alpha = (0.35f + beatPulse * 0.65f).coerceIn(0f, 1f)))
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = "BAJOS",
                            color = bassColor.copy(alpha = (0.55f + beatPulse * 0.45f).coerceIn(0f, 1f)),
                            fontSize = 9.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .size((7f + melodyPulse * 3.5f).dp)
                                .clip(CircleShape)
                                .background(melodyColor.copy(alpha = (0.35f + melodyPulse * 0.65f).coerceIn(0f, 1f)))
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = "MELODÍA",
                            color = melodyColor.copy(alpha = (0.55f + melodyPulse * 0.45f).coerceIn(0f, 1f)),
                            fontSize = 9.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            // Wide vibrant symmetric visualizer con borde degradado Bajos (izq) -> Melodía (der)
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .clip(RoundedCornerShape(22.dp))
                    .background(BgSurface.copy(alpha = 0.56f))
                    .border(
                        width = (1.2f + maxOf(beatPulse, melodyPulse) * 1.6f).dp,
                        brush = Brush.horizontalGradient(
                            0.0f to bassColor.copy(alpha = (0.25f + beatPulse * 0.70f).coerceAtMost(0.95f)),
                            0.46f to Color(0xFF25253A),
                            0.54f to Color(0xFF25253A),
                            1.0f to melodyColor.copy(alpha = (0.25f + melodyPulse * 0.65f).coerceAtMost(0.92f))
                        ),
                        shape = RoundedCornerShape(22.dp)
                    )
                    .padding(horizontal = 8.dp, vertical = 12.dp)
            ) {
                CavaVisualizerCanvas(
                    bars = bars,
                    peaks = peaks,
                    beatPulse = beatPulse,
                    melodyPulse = melodyPulse,
                    mode = vizMode,
                    modifier = Modifier.fillMaxSize()
                )
            }

            Spacer(modifier = Modifier.height(14.dp))

            // Large comfortable 1★ / 2★★ / 3★★★ selector
            Row(
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                val activeStars = track?.stars ?: 0
                for (starValue in 1..3) {
                    val selected = starValue <= activeStars
                    val accent = when (starValue) {
                        3 -> NeonPink
                        2 -> PeakAmber
                        else -> NeonCyan
                    }
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = if (selected) accent.copy(alpha = 0.22f) else BgSurfaceElevated,
                        modifier = Modifier
                            .border(
                                width = 1.dp,
                                color = if (selected) accent else Color(0xFF28283E),
                                shape = RoundedCornerShape(14.dp)
                            )
                            .clip(RoundedCornerShape(14.dp))
                            .clickable(enabled = track != null) {
                                if (track != null) onRateTrack(track, starValue)
                            }
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 9.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = if (selected) Icons.Rounded.Star else Icons.Rounded.StarOutline,
                                contentDescription = "$starValue estrellas",
                                tint = if (selected) accent else TextSecondary,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = "$starValue",
                                color = if (selected) TextPrimary else TextSecondary,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            // Progress slider
            Slider(
                value = sliderValue,
                onValueChange = { fraction ->
                    isSeeking = true
                    seekFraction = fraction
                },
                onValueChangeFinished = {
                    if (totalDurationMs > 0L) {
                        onSeekTo((seekFraction * totalDurationMs).toLong())
                    }
                    isSeeking = false
                },
                enabled = track != null && totalDurationMs > 0L,
                colors = SliderDefaults.colors(
                    thumbColor = bassColor,
                    activeTrackColor = bassColor,
                    inactiveTrackColor = BgSurfaceElevated
                ),
                modifier = Modifier.fillMaxWidth()
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = formatDuration(displayedPositionMs),
                    color = TextSecondary,
                    fontSize = 12.sp
                )
                Text(
                    text = formatDuration(totalDurationMs),
                    color = TextSecondary,
                    fontSize = 12.sp
                )
            }

            Spacer(modifier = Modifier.height(10.dp))

            // Playback controls
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Weighted Shuffle RND ★
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = if (uiState.randomMode) NeonPink.copy(alpha = 0.22f) else Color.Transparent,
                    modifier = Modifier
                        .clip(RoundedCornerShape(14.dp))
                        .clickable { onToggleRandomMode() }
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Shuffle,
                            contentDescription = "Aleatorio ponderado",
                            tint = if (uiState.randomMode) NeonPink else TextSecondary,
                            modifier = Modifier.size(22.dp)
                        )
                        if (uiState.randomMode) {
                            Spacer(modifier = Modifier.width(2.dp))
                            Text(
                                text = "★",
                                color = PeakAmber,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }

                IconButton(
                    onClick = onSkipPrev,
                    modifier = Modifier.size(54.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.SkipPrevious,
                        contentDescription = "Anterior",
                        tint = TextPrimary,
                        modifier = Modifier.size(36.dp)
                    )
                }

                // Botón Play/Pause: movimiento y color siguen SOLO el ritmo de los BAJOS
                Box(
                    modifier = Modifier
                        .size(72.dp)
                        .graphicsLayer {
                            val s = 1f + beatPulse * 0.14f + bassEnergy * 0.04f
                            scaleX = s
                            scaleY = s
                        }
                        .clip(CircleShape)
                        .background(
                            Brush.linearGradient(
                                colors = listOf(bassColor, NeonViolet)
                            )
                        )
                        .clickable { onTogglePlayPause() },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = if (uiState.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                        contentDescription = if (uiState.isPlaying) "Pausar" else "Reproducir",
                        tint = Color.White,
                        modifier = Modifier.size(40.dp)
                    )
                }

                IconButton(
                    onClick = onSkipNext,
                    modifier = Modifier.size(54.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.SkipNext,
                        contentDescription = "Siguiente",
                        tint = TextPrimary,
                        modifier = Modifier.size(36.dp)
                    )
                }

                IconButton(
                    onClick = onToggleRepeatOne,
                    modifier = Modifier.size(48.dp)
                ) {
                    Icon(
                        imageVector = if (uiState.repeatOne) Icons.Rounded.RepeatOne else Icons.Rounded.Repeat,
                        contentDescription = "Repetir una",
                        tint = if (uiState.repeatOne) NeonCyan else TextSecondary,
                        modifier = Modifier.size(24.dp)
                    )
                }
            }
        }
    }
}

fun formatDuration(ms: Long): String {
    if (ms <= 0L) return "0:00"
    val totalSeconds = ms / 1000L
    val minutes = totalSeconds / 60L
    val seconds = totalSeconds % 60L
    return "$minutes:${seconds.toString().padStart(2, '0')}"
}
