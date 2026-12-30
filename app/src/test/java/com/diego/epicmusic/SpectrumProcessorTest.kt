package com.diego.epicmusic

import com.diego.epicmusic.domain.audio.SpectrumProcessor
import kotlin.math.PI
import kotlin.math.sin
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SpectrumProcessorTest {

    private fun generateSine(freqHz: Double, sampleRate: Int, size: Int, amp: Float = 0.8f): FloatArray =
        FloatArray(size) { i ->
            (amp * sin(2.0 * PI * freqHz * i / sampleRate)).toFloat()
        }

    @Test
    fun silence_producesZeroBarsAndZeroPeaks() {
        val processor = SpectrumProcessor(numBars = 28, fftSize = 512)
        val silence = FloatArray(512) { 0f }

        val bars = processor.processPcm(silence, sampleRate = 44100)
        val peaks = processor.getPeaks()

        assertEquals(28, bars.size)
        assertEquals(28, peaks.size)
        assertTrue(bars.all { it == 0f })
        assertTrue(peaks.all { it == 0f })
    }

    @Test
    fun sine440Hz_concentratesEnergyInMidBandsAndStaysNormalized() {
        val processor = SpectrumProcessor(numBars = 28, fftSize = 512)
        val sine = generateSine(freqHz = 440.0, sampleRate = 44100, size = 512)

        // Procesa varios frames para que EMA alcance estado cercano al real
        var bars = FloatArray(28)
        repeat(8) {
            bars = processor.processPcm(sine, sampleRate = 44100)
        }
        val peaks = processor.getPeaks()

        assertTrue(bars.all { it in 0f..1f })
        assertTrue(peaks.all { it in 0f..1f })

        val maxBarIndex = bars.indices.maxByOrNull { bars[it] } ?: -1
        assertTrue("El pico de 440 Hz debe tener energía significativa", bars[maxBarIndex] > 0.5f)
        assertTrue(
            "El pico de 440 Hz debe caer en bandas medias-bajas (índice actual: $maxBarIndex)",
            maxBarIndex in 6..14
        )
        assertTrue("Las bandas muy altas deben tener mucha menos energía", bars.last() < bars[maxBarIndex] * 0.4f)
    }

    @Test
    fun decayAndReset_reduceLevelsTowardZero() {
        val processor = SpectrumProcessor(numBars = 28, fftSize = 512)
        val sine = generateSine(freqHz = 1000.0, sampleRate = 44100, size = 512)

        val active = processor.processPcm(sine, sampleRate = 44100)
        val activeSum = active.sum()
        assertTrue(activeSum > 0f)

        val decayed = processor.decay()
        assertTrue("decay() debe bajar la energía total", decayed.sum() < activeSum)

        processor.reset()
        assertTrue(processor.getPeaks().all { it == 0f })
        assertTrue(processor.decay().all { it == 0f })
    }

    @Test
    fun kickDrop_triggersBeatPulseAndRaisesBassEnergy() {
        val processor = SpectrumProcessor(numBars = 32, fftSize = 1024)
        val quiet = generateSine(freqHz = 80.0, sampleRate = 44100, size = 1024, amp = 0.04f)
        repeat(6) { processor.processPcm(quiet, sampleRate = 44100) }
        val quietPulse = processor.getBeatPulse()

        val drop = generateSine(freqHz = 80.0, sampleRate = 44100, size = 1024, amp = 0.95f)
        processor.processPcm(drop, sampleRate = 44100)
        val dropPulse = processor.getBeatPulse()
        val bass = processor.getBassEnergy()

        assertTrue("El golpe de bajo debe activar beatPulse (antes=$quietPulse, drop=$dropPulse)", dropPulse > 0.5f)
        assertTrue("bassEnergy debe subir en el drop ($bass)", bass > 0.5f)
    }
}
