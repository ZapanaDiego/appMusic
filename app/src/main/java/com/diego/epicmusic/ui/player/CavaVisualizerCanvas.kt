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
private val NeonOrange = Color(0xFFFF6B00)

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
    flashPulse: Float = 0f,
    mode: VisualizerMode = if (mirrored) VisualizerMode.MIRROR else VisualizerMode.NEON
) {
    Canvas(modifier = modifier) {
        val count = bars.size
        if (count == 0) return@Canvas

        when (mode) {
            VisualizerMode.RADAR -> drawRadialSpectrum(bars, peaks, beatPulse, flashPulse)
            VisualizerMode.MIRROR -> drawBarSpectrum(bars, peaks, beatPulse, flashPulse, mirrored = true)
            VisualizerMode.NEON -> drawBarSpectrum(bars, peaks, beatPulse, flashPulse, mirrored = false)
        }
    }
}

private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawBarSpectrum(
    bars: FloatArray,
    peaks: FloatArray,
    beatPulse: Float,
    flashPulse: Float,
    mirrored: Boolean
) {
    val count = bars.size
    val totalWidth = size.width
    val totalHeight = size.height
    val slotWidth = totalWidth / count
    val gap = (slotWidth * 0.24f).coerceAtLeast(2f)
    val barWidth = (slotWidth - gap).coerceAtLeast(2.5f)
    val cornerRadius = CornerRadius(barWidth * 0.45f, barWidth * 0.45f)

    val baselineY = if (mirrored) totalHeight * 0.68f else totalHeight * 0.94f
    val maxBarHeight = baselineY - totalHeight * 0.08f
    val mirrorMaxHeight = totalHeight - baselineY - totalHeight * 0.04f

    val pulse = beatPulse.coerceIn(0f, 1f)
    val flash = flashPulse.coerceIn(0f, 1f)
    val peakTopColor = lerp(NeonPink, PeakAmber, (pulse * 0.65f + flash * 0.35f).coerceIn(0f, 1f))
    val midColor = lerp(NeonViolet, NeonPink, (pulse * 0.45f + flash * 0.25f).coerceIn(0f, 1f))
    val baseColor = lerp(NeonCyan, NeonMint, (pulse * 0.45f + flash * 0.35f).coerceIn(0f, 1f))

    // Destello rápido en todo el fondo del panel en golpes muy fuertes
    if (pulse > 0.18f || flash > 0.25f) {
        drawRect(
            color = lerp(NeonPink, Color.White, flash * 0.5f)
                .copy(alpha = (pulse * 0.14f + flash * 0.12f).coerceAtMost(0.24f))
        )
    }

    // Shockwave horizontal en la línea base cuando hay un golpe fuerte ("pa pa pam")
    if (pulse > 0.05f || flash > 0.1f) {
        drawLine(
            color = lerp(NeonCyan, Color.White, (pulse * 0.5f + flash * 0.5f).coerceIn(0f, 1f))
                .copy(alpha = 0.35f + pulse * 0.55f),
            start = Offset(0f, baselineY),
            end = Offset(totalWidth, baselineY),
            strokeWidth = 2f + pulse * 6f + flash * 3f
        )
    } else {
        drawLine(
            color = NeonCyan.copy(alpha = 0.22f),
            start = Offset(0f, baselineY),
            end = Offset(totalWidth, baselineY),
            strokeWidth = 1.5f
        )
    }

    val reflectionBrush = Brush.verticalGradient(
        colors = listOf(
            baseColor.copy(alpha = 0.30f + pulse * 0.14f),
            midColor.copy(alpha = 0.12f),
            Color.Transparent
        ),
        startY = baselineY,
        endY = totalHeight
    )

    for (i in 0 until count) {
        val rawLevel = bars[i].coerceIn(0f, 1f)
        // Ligera expansión visual en drops para que se sienta la pegada
        val boosted = (rawLevel * (1f + pulse * 0.16f)).coerceIn(0f, 1f)
        val barHeight = (boosted * maxBarHeight).coerceAtLeast(4f)
        val x = i * slotWidth + gap * 0.5f
        val topY = baselineY - barHeight

        // Color de acento horizontal (cian -> menta -> violeta -> rosa -> naranja/ámbar)
        val t = if (count > 1) i.toFloat() / (count - 1) else 0f
        val bandTopColor = when {
            t < 0.33f -> lerp(baseColor, midColor, t / 0.33f)
            t < 0.66f -> lerp(midColor, peakTopColor, (t - 0.33f) / 0.33f)
            else -> lerp(peakTopColor, NeonOrange, ((t - 0.66f) / 0.34f) * (0.45f + pulse * 0.55f))
        }

        // Glow neón suave detrás de las barras con energía media/alta
        if (boosted > 0.28f) {
            drawRoundRect(
                color = bandTopColor.copy(alpha = (0.12f + boosted * 0.14f + pulse * 0.08f).coerceAtMost(0.32f)),
                topLeft = Offset(x - 3f, topY - 4f),
                size = Size(barWidth + 6f, barHeight + 6f),
                cornerRadius = CornerRadius(barWidth * 0.6f, barWidth * 0.6f)
            )
        }

        val barBrush = Brush.verticalGradient(
            colors = listOf(bandTopColor, midColor, baseColor),
            startY = topY,
            endY = baselineY
        )

        drawRoundRect(
            brush = barBrush,
            topLeft = Offset(x, topY),
            size = Size(barWidth, barHeight),
            cornerRadius = cornerRadius
        )

        // Pico flotante brillante en ámbar/blanco en el drop
        val peakValue = if (i < peaks.size) peaks[i].coerceIn(0f, 1f) else boosted
        if (peakValue > 0.03f) {
            val peakY = (baselineY - (peakValue * (1f + pulse * 0.14f)).coerceAtMost(1f) * maxBarHeight - 6f)
                .coerceAtLeast(2f)
            drawRoundRect(
                color = lerp(PeakAmber, Color.White, (pulse * 0.4f + flash * 0.6f).coerceIn(0f, 1f)),
                topLeft = Offset(x, peakY),
                size = Size(barWidth, 4f + flash * 2.5f),
                cornerRadius = CornerRadius(2f, 2f)
            )
        }

        // Reflejo espejo vibrante
        if (mirrored && mirrorMaxHeight > 4f) {
            val reflectionHeight = (boosted * mirrorMaxHeight).coerceAtLeast(2f)
            drawRoundRect(
                brush = reflectionBrush,
                topLeft = Offset(x, baselineY + 3f),
                size = Size(barWidth, reflectionHeight),
                cornerRadius = cornerRadius
            )
        }
    }
}

private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawRadialSpectrum(
    bars: FloatArray,
    peaks: FloatArray,
    beatPulse: Float,
    flashPulse: Float
) {
    val count = bars.size
    val center = Offset(size.width * 0.5f, size.height * 0.5f)
    val minDim = size.minDimension
    val pulse = beatPulse.coerceIn(0f, 1f)
    val flash = flashPulse.coerceIn(0f, 1f)
    val innerRadius = minDim * (0.19f + pulse * 0.065f)
    val maxRayLength = minDim * (0.28f + flash * 0.04f)

    // Onda expansiva doble en golpes fuertes ("pa pa pam")
    if (pulse > 0.08f) {
        drawCircle(
            color = lerp(NeonPink, Color.White, flash * 0.5f).copy(alpha = (pulse * 0.55f).coerceAtMost(0.6f)),
            radius = minDim * (0.24f + (1f - pulse) * 0.28f),
            center = center,
            style = Stroke(width = 3f + pulse * 5f)
        )
    }

    // Anillo shockwave reactivo al golpe del bajo
    drawCircle(
        brush = Brush.radialGradient(
            colors = listOf(
                lerp(NeonViolet, NeonPink, pulse).copy(alpha = 0.25f + pulse * 0.30f),
                NeonCyan.copy(alpha = 0.08f + pulse * 0.12f),
                Color.Transparent
            ),
            center = center,
            radius = innerRadius * (1.8f + pulse * 0.7f)
        ),
        radius = innerRadius * (1.8f + pulse * 0.7f),
        center = center
    )

    drawCircle(
        color = lerp(NeonCyan, PeakAmber, pulse).copy(alpha = 0.55f + pulse * 0.4f),
        radius = innerRadius,
        center = center,
        style = Stroke(width = 3f + pulse * 4f)
    )

    val angleStep = (2.0 * PI) / count
    for (i in 0 until count) {
        val level = (bars[i].coerceIn(0f, 1f) * (1f + pulse * 0.18f)).coerceIn(0f, 1f)
        val angle = i * angleStep - PI / 2.0
        val cosA = cos(angle).toFloat()
        val sinA = sin(angle).toFloat()
        val len = (level * maxRayLength).coerceAtLeast(8f)

        val t = i.toFloat() / count
        val rayColor = when {
            t < 0.25f -> lerp(NeonCyan, NeonMint, t / 0.25f)
            t < 0.5f -> lerp(NeonMint, NeonViolet, (t - 0.25f) / 0.25f)
            t < 0.75f -> lerp(NeonViolet, NeonPink, (t - 0.5f) / 0.25f)
            else -> lerp(NeonPink, PeakAmber, (t - 0.75f) / 0.25f)
        }

        val start = Offset(center.x + cosA * (innerRadius + 4f), center.y + sinA * (innerRadius + 4f))
        val end = Offset(center.x + cosA * (innerRadius + 4f + len), center.y + sinA * (innerRadius + 4f + len))

        drawLine(
            color = rayColor,
            start = start,
            end = end,
            strokeWidth = (minDim * 0.022f).coerceAtLeast(4f),
            cap = StrokeCap.Round
        )

        val peak = if (i < peaks.size) peaks[i].coerceIn(0f, 1f) else level
        if (peak > 0.08f) {
            val peakDist = innerRadius + 12f + (peak * maxRayLength)
            drawCircle(
                color = lerp(PeakAmber, Color.White, pulse * 0.35f),
                radius = 3.5f,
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
