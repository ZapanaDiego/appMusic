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
        val processor = SpectrumProcessor(numBars = 40, fftSize = 2048)
        val silence = FloatArray(2048) { 0f }

        val bars = processor.processPcm(silence, sampleRate = 44100)
        val peaks = processor.getPeaks()

        assertEquals(40, bars.size)
        assertEquals(40, peaks.size)
        assertTrue(bars.all { it == 0f })
        assertTrue(peaks.all { it == 0f })
    }

    @Test
    fun symmetricMirror_matchesLeftAndRightHalvesExactly() {
        val processor = SpectrumProcessor(numBars = 40, fftSize = 2048)
        val sine = generateSine(freqHz = 120.0, sampleRate = 44100, size = 2048, amp = 0.7f)

        val bars = processor.processPcm(sine, sampleRate = 44100)
        val peaks = processor.getPeaks()

        for (i in 0 until 20) {
            assertEquals("Simetría de barra $i vs ${39 - i}", bars[i], bars[39 - i], 0.0001f)
            assertEquals("Simetría de pico $i vs ${39 - i}", peaks[i], peaks[39 - i], 0.0001f)
        }
    }

    @Test
    fun bassVsMelodySeparation_distinguishes80HzFrom1200Hz() {
        val bassProc = SpectrumProcessor(numBars = 40, fftSize = 2048)
        val bassTone = generateSine(freqHz = 80.0, sampleRate = 44100, size = 2048, amp = 0.8f)
        repeat(6) { bassProc.processPcm(bassTone, sampleRate = 44100) }
        assertTrue("80 Hz debe activar principalmente bassEnergy", bassProc.getBassEnergy() > bassProc.getMelodyEnergy())

        val melProc = SpectrumProcessor(numBars = 40, fftSize = 2048)
        val melTone = generateSine(freqHz = 1200.0, sampleRate = 44100, size = 2048, amp = 0.8f)
        repeat(6) { melProc.processPcm(melTone, sampleRate = 44100) }
        assertTrue("1200 Hz debe activar principalmente melodyEnergy", melProc.getMelodyEnergy() > melProc.getBassEnergy())
    }

    @Test
    fun decayAndReset_reduceLevelsTowardZero() {
        val processor = SpectrumProcessor(numBars = 40, fftSize = 2048)
        val sine = generateSine(freqHz = 1000.0, sampleRate = 44100, size = 2048)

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
        val processor = SpectrumProcessor(numBars = 40, fftSize = 2048)
        val quiet = generateSine(freqHz = 80.0, sampleRate = 44100, size = 2048, amp = 0.04f)
        repeat(6) { processor.processPcm(quiet, sampleRate = 44100) }
        val quietPulse = processor.getBeatPulse()

        val drop = generateSine(freqHz = 80.0, sampleRate = 44100, size = 2048, amp = 0.95f)
        processor.processPcm(drop, sampleRate = 44100)
        val dropPulse = processor.getBeatPulse()
        val bass = processor.getBassEnergy()

        assertTrue("El golpe de bajo debe activar beatPulse (antes=$quietPulse, drop=$dropPulse)", dropPulse > 0.5f)
        assertTrue("bassEnergy debe subir en el drop ($bass)", bass > 0.5f)
    }
}
