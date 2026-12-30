package com.diego.epicmusic.ui.player

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import com.diego.epicmusic.ui.theme.NeonCyan
import com.diego.epicmusic.ui.theme.NeonPink
import com.diego.epicmusic.ui.theme.NeonViolet
import com.diego.epicmusic.ui.theme.PeakAmber
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

private val NeonMint = Color(0xFF00FFA3)

enum class VisualizerMode(val label: String) {
    MIRROR("Espejo"),
    NEON("Neón"),
    RADAR("Radar")
}

@Composable
fun CavaVisualizerCanvas(
    bars: FloatArray,
    peaks: FloatArray,
    modifier: Modifier = Modifier,
    mirrored: Boolean = true,
    beatPulse: Float = 0f,
    melodyPulse: Float = 0f,
    mode: VisualizerMode = if (mirrored) VisualizerMode.MIRROR else VisualizerMode.NEON
) {
    Canvas(modifier = modifier) {
        if (bars.isEmpty()) return@Canvas

        when (mode) {
            VisualizerMode.RADAR -> drawRadialSpectrum(bars, peaks, beatPulse, melodyPulse)
            VisualizerMode.MIRROR -> drawSymmetricBarSpectrum(bars, peaks, beatPulse, melodyPulse, mirrored = true)
            VisualizerMode.NEON -> drawSymmetricBarSpectrum(bars, peaks, beatPulse, melodyPulse, mirrored = false)
        }
    }
}

/**
 * Dibuja las 40 barras simétricas desde el centro:
 *   [Agudos ← Melodía ← Bajos | Bajos → Melodía → Agudos]
 * con color y brillo diferenciados entre BAJOS (centro) y MELODÍA/AGUDOS (laterales).
 */
private fun DrawScope.drawSymmetricBarSpectrum(
    bars: FloatArray,
    peaks: FloatArray,
    beatPulse: Float,
    melodyPulse: Float,
    mirrored: Boolean
) {
    val count = bars.size
    val totalWidth = size.width
    val totalHeight = size.height
    val slotWidth = totalWidth / count
    val gap = (slotWidth * 0.24f).coerceAtLeast(1.8f)
    val barWidth = (slotWidth - gap).coerceAtLeast(2.2f)
    val cornerRadius = CornerRadius(barWidth * 0.45f, barWidth * 0.45f)

    val baselineY = if (mirrored) totalHeight * 0.68f else totalHeight * 0.94f
    val maxBarHeight = baselineY - totalHeight * 0.08f
    val mirrorMaxHeight = totalHeight - baselineY - totalHeight * 0.04f

    val bassP = beatPulse.coerceIn(0f, 1f)
    val melP = melodyPulse.coerceIn(0f, 1f)

    // Resplandor dual en el fondo del panel: magenta/cian al centro (bajos) + violeta/dorado (melodía)
    if (bassP > 0.12f || melP > 0.15f) {
        drawRect(
            brush = Brush.horizontalGradient(
                colors = listOf(
                    lerp(NeonViolet, PeakAmber, melP).copy(alpha = (melP * 0.16f).coerceAtMost(0.22f)),
                    lerp(NeonPink, Color.White, bassP * 0.22f).copy(alpha = (bassP * 0.20f).coerceAtMost(0.28f)),
                    lerp(NeonViolet, PeakAmber, melP).copy(alpha = (melP * 0.16f).coerceAtMost(0.22f))
                )
            )
        )
    }

    // Línea base reactiva al centro (bajos) y extremos (melodía)
    drawLine(
        brush = Brush.horizontalGradient(
            colors = listOf(
                lerp(NeonMint, PeakAmber, melP).copy(alpha = 0.28f + melP * 0.42f),
                lerp(NeonCyan, NeonPink, bassP).copy(alpha = 0.45f + bassP * 0.50f),
                lerp(NeonMint, PeakAmber, melP).copy(alpha = 0.28f + melP * 0.42f)
            )
        ),
        start = Offset(0f, baselineY),
        end = Offset(totalWidth, baselineY),
        strokeWidth = 1.6f + bassP * 4.5f + melP * 1.8f
    )

    val halfCenter = (count - 1) / 2f
    for (i in 0 until count) {
        val rawLevel = bars[i].coerceIn(0f, 1f)
        // 0.0 = centro (bajos 25–250 Hz), 1.0 = extremos (agudos hasta 18 kHz)
        val distFromCenter = (abs(i - halfCenter) / halfCenter).coerceIn(0f, 1f)
        val isBassZone = distFromCenter < 0.36f
        val boost = if (isBassZone) 1f + bassP * 0.15f else 1f + melP * 0.12f
        val level = (rawLevel * boost).coerceIn(0f, 1f)

        val barHeight = (level * maxBarHeight).coerceAtLeast(3.5f)
        val x = i * slotWidth + gap * 0.5f
        val topY = baselineY - barHeight

        // Color orgánico por zona de frecuencia
        val topColor = when {
            distFromCenter < 0.35f -> lerp(NeonPink, Color(0xFFFF6B00), bassP * 0.55f)
            distFromCenter < 0.78f -> lerp(NeonViolet, PeakAmber, melP * 0.65f)
            else -> lerp(NeonCyan, NeonMint, melP * 0.60f)
        }
        val baseColor = when {
            distFromCenter < 0.35f -> lerp(NeonCyan, NeonPink, bassP * 0.45f)
            distFromCenter < 0.78f -> lerp(NeonCyan, NeonViolet, 0.5f)
            else -> lerp(NeonViolet, NeonMint, 0.45f)
        }

        // Glow suave detrás de barras con energía media/alta
        if (level > 0.25f) {
            drawRoundRect(
                color = topColor.copy(alpha = (0.10f + level * 0.14f + (if (isBassZone) bassP else melP) * 0.10f).coerceAtMost(0.32f)),
                topLeft = Offset(x - 2.5f, topY - 3f),
                size = Size(barWidth + 5f, barHeight + 5f),
                cornerRadius = CornerRadius(barWidth * 0.55f, barWidth * 0.55f)
            )
        }

        drawRoundRect(
            brush = Brush.verticalGradient(
                colors = listOf(topColor, baseColor),
                startY = topY,
                endY = baselineY
            ),
            topLeft = Offset(x, topY),
            size = Size(barWidth, barHeight),
            cornerRadius = cornerRadius
        )

        // Pico flotante
        val peakValue = if (i < peaks.size) peaks[i].coerceIn(0f, 1f) else level
        if (peakValue > 0.03f) {
            val peakY = (baselineY - (peakValue * boost).coerceAtMost(1f) * maxBarHeight - 5.5f)
                .coerceAtLeast(2f)
            drawRoundRect(
                color = lerp(PeakAmber, Color.White, if (isBassZone) bassP * 0.45f else melP * 0.40f),
                topLeft = Offset(x, peakY),
                size = Size(barWidth, 3.5f),
                cornerRadius = CornerRadius(2f, 2f)
            )
        }

        // Reflejo espejo inferior
        if (mirrored && mirrorMaxHeight > 4f) {
            val reflectionHeight = (level * mirrorMaxHeight).coerceAtLeast(2f)
            drawRoundRect(
                brush = Brush.verticalGradient(
                    colors = listOf(
                        baseColor.copy(alpha = 0.28f),
                        Color.Transparent
                    ),
                    startY = baselineY,
                    endY = baselineY + reflectionHeight
                ),
                topLeft = Offset(x, baselineY + 3f),
                size = Size(barWidth, reflectionHeight),
                cornerRadius = cornerRadius
            )
        }
    }
}

private fun DrawScope.drawRadialSpectrum(
    bars: FloatArray,
    peaks: FloatArray,
    beatPulse: Float,
    melodyPulse: Float
) {
    val count = bars.size
    val center = Offset(size.width * 0.5f, size.height * 0.5f)
    val minDim = size.minDimension
    val bassP = beatPulse.coerceIn(0f, 1f)
    val melP = melodyPulse.coerceIn(0f, 1f)
    val innerRadius = minDim * (0.19f + bassP * 0.06f)
    val maxRayLength = minDim * (0.28f + melP * 0.04f)

    if (bassP > 0.08f) {
        drawCircle(
            color = lerp(NeonPink, Color.White, bassP * 0.35f).copy(alpha = (bassP * 0.52f).coerceAtMost(0.6f)),
            radius = minDim * (0.24f + (1f - bassP) * 0.26f),
            center = center,
            style = Stroke(width = 3f + bassP * 4.5f)
        )
    }

    drawCircle(
        brush = Brush.radialGradient(
            colors = listOf(
                lerp(NeonViolet, NeonPink, bassP).copy(alpha = 0.22f + bassP * 0.28f),
                lerp(NeonCyan, PeakAmber, melP).copy(alpha = 0.08f + melP * 0.14f),
                Color.Transparent
            ),
            center = center,
            radius = innerRadius * (1.8f + bassP * 0.6f)
        ),
        radius = innerRadius * (1.8f + bassP * 0.6f),
        center = center
    )

    drawCircle(
        color = lerp(NeonCyan, NeonPink, bassP).copy(alpha = 0.58f + bassP * 0.38f),
        radius = innerRadius,
        center = center,
        style = Stroke(width = 2.8f + bassP * 3.5f)
    )

    val halfCenter = (count - 1) / 2f
    val angleStep = (2.0 * PI) / count
    for (i in 0 until count) {
        val distFromCenter = (abs(i - halfCenter) / halfCenter).coerceIn(0f, 1f)
        val level = (bars[i].coerceIn(0f, 1f) * (1f + if (distFromCenter < 0.36f) bassP * 0.16f else melP * 0.12f)).coerceIn(0f, 1f)
        val angle = i * angleStep - PI / 2.0
        val cosA = cos(angle).toFloat()
        val sinA = sin(angle).toFloat()
        val len = (level * maxRayLength).coerceAtLeast(7f)

        val rayColor = when {
            distFromCenter < 0.35f -> lerp(NeonPink, Color(0xFFFF6B00), bassP * 0.5f)
            distFromCenter < 0.78f -> lerp(NeonViolet, PeakAmber, melP * 0.65f)
            else -> lerp(NeonCyan, NeonMint, melP * 0.55f)
        }

        val start = Offset(center.x + cosA * (innerRadius + 4f), center.y + sinA * (innerRadius + 4f))
        val end = Offset(center.x + cosA * (innerRadius + 4f + len), center.y + sinA * (innerRadius + 4f + len))

        drawLine(
            color = rayColor,
            start = start,
            end = end,
            strokeWidth = (minDim * 0.018f).coerceAtLeast(3.5f),
            cap = StrokeCap.Round
        )

        val peak = if (i < peaks.size) peaks[i].coerceIn(0f, 1f) else level
        if (peak > 0.08f) {
            val peakDist = innerRadius + 10f + (peak * maxRayLength)
            drawCircle(
                color = lerp(PeakAmber, Color.White, bassP * 0.35f),
                radius = 3f,
                center = Offset(center.x + cosA * peakDist, center.y + sinA * peakDist)
            )
        }
    }
}

@Composable
fun MiniEqualizer(
    isPlaying: Boolean,
    modifier: Modifier = Modifier
) {
    val transition = rememberInfiniteTransition(label = "miniEq")
    val phase by transition.animateFloat(
        initialValue = 0f,
        targetValue = (Math.PI * 2).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 900, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "eqPhase"
    )

    Canvas(modifier = modifier) {
        val barCount = 4
        val slotWidth = size.width / barCount
        val gap = (slotWidth * 0.3f).coerceAtLeast(2f)
        val barWidth = (slotWidth - gap).coerceAtLeast(2f)
        val corner = CornerRadius(barWidth * 0.5f, barWidth * 0.5f)
        val offsets = floatArrayOf(0f, 1.3f, 2.6f, 0.7f)
        val resting = floatArrayOf(0.32f, 0.65f, 0.45f, 0.28f)
        val colors = arrayOf(NeonCyan, NeonMint, NeonViolet, NeonPink)

        for (i in 0 until barCount) {
            val fraction = if (isPlaying) {
                0.22f + 0.76f * abs(sin(phase + offsets[i]))
            } else {
                resting[i]
            }
            val barHeight = (size.height * fraction).coerceAtLeast(3f)
            val x = i * slotWidth + gap * 0.5f
            val y = size.height - barHeight
            drawRoundRect(
                color = colors[i],
                topLeft = Offset(x, y),
                size = Size(barWidth, barHeight),
                cornerRadius = corner
            )
        }
    }
}
