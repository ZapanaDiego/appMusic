package com.diego.epicmusic.service

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import java.io.ByteArrayOutputStream
import kotlin.math.abs
import kotlin.math.sin

/**
 * Genera carátulas neón ligeras (256x256 PNG) para la notificación y pantalla de bloqueo.
 * Rotan entre paletas vibrantes de forma eficiente (solo cuando la pista cambia o cada ~2s).
 */
object DynamicArtworkGenerator {

    private val palettes = arrayOf(
        intArrayOf(0xFF00D4FF.toInt(), 0xFF7B2FFF.toInt(), 0xFFFF2D78.toInt(), 0xFFFFB700.toInt()),
        intArrayOf(0xFFFF2D78.toInt(), 0xFFFF6B00.toInt(), 0xFFFFB700.toInt(), 0xFF00D4FF.toInt()),
        intArrayOf(0xFF00FFA3.toInt(), 0xFF00D4FF.toInt(), 0xFF7B2FFF.toInt(), 0xFFFF2D78.toInt()),
        intArrayOf(0xFF7B2FFF.toInt(), 0xFFFF2D78.toInt(), 0xFF00D4FF.toInt(), 0xFFFFB700.toInt()),
        intArrayOf(0xFFFFB700.toInt(), 0xFFFF2D78.toInt(), 0xFF7B2FFF.toInt(), 0xFF00FFA3.toInt())
    )

    private val cachedFrames: List<ByteArray> by lazy {
        List(palettes.size) { index -> renderFrame(index) }
    }

    fun frameCount(): Int = cachedFrames.size

    fun getArtworkBytes(frameIndex: Int): ByteArray {
        val safeIdx = ((frameIndex % cachedFrames.size) + cachedFrames.size) % cachedFrames.size
        return cachedFrames[safeIdx]
    }

    fun getAccentColor(frameIndex: Int): Int {
        val safeIdx = ((frameIndex % palettes.size) + palettes.size) % palettes.size
        return palettes[safeIdx][0]
    }

    private fun renderFrame(index: Int): ByteArray {
        val size = 256
        val bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val palette = palettes[index % palettes.size]

        // Fondo oscuro abisal
        canvas.drawColor(Color.parseColor("#0A0A0F"))

        // Aura radial neón vibrante
        val glowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = RadialGradient(
                size * 0.5f,
                size * 0.48f,
                size * 0.55f,
                intArrayOf(
                    (palette[1] and 0x00FFFFFF) or (0x99 shl 24),
                    (palette[0] and 0x00FFFFFF) or (0x44 shl 24),
                    Color.TRANSPARENT
                ),
                floatArrayOf(0f, 0.55f, 1f),
                Shader.TileMode.CLAMP
            )
        }
        canvas.drawCircle(size * 0.5f, size * 0.48f, size * 0.55f, glowPaint)

        // Barras espectrales estilizadas dentro de la notificación
        val barCount = 11
        val paddingX = 28f
        val usableW = size - paddingX * 2f
        val slotW = usableW / barCount
        val barW = slotW * 0.62f
        val baselineY = size * 0.78f
        val maxBarH = size * 0.52f

        val barPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(
                0f, baselineY - maxBarH,
                0f, baselineY,
                intArrayOf(palette[2], palette[1], palette[0]),
                floatArrayOf(0f, 0.5f, 1f),
                Shader.TileMode.CLAMP
            )
        }
        val peakPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = palette[3]
        }

        val phase = index * 0.9f
        val rect = RectF()
        for (i in 0 until barCount) {
            val env = 1f - abs((i - (barCount - 1) / 2f) / (barCount / 2f)) * 0.45f
            val hFrac = (0.28f + 0.70f * abs(sin(phase + i * 0.62f))) * env
            val h = (hFrac * maxBarH).coerceAtLeast(14f)
            val left = paddingX + i * slotW + (slotW - barW) * 0.5f
            val top = baselineY - h
            rect.set(left, top, left + barW, baselineY)
            canvas.drawRoundRect(rect, barW * 0.45f, barW * 0.45f, barPaint)

            // Pico flotante
            rect.set(left, (top - 10f).coerceAtLeast(14f), left + barW, (top - 4f).coerceAtLeast(20f))
            canvas.drawRoundRect(rect, 3f, 3f, peakPaint)
        }

        // Borde circular neón sutil
        val ringPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 5f
            color = (palette[0] and 0x00FFFFFF) or (0xAA shl 24)
        }
        canvas.drawRoundRect(RectF(8f, 8f, size - 8f, size - 8f), 32f, 32f, ringPaint)

        val out = ByteArrayOutputStream()
        bitmap.compress(Bitmap.CompressFormat.PNG, 90, out)
        bitmap.recycle()
        return out.toByteArray()
    }
}
