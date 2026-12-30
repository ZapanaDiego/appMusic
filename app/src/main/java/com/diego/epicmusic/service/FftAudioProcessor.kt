package com.diego.epicmusic.service

import android.os.SystemClock
import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.BaseAudioProcessor
import androidx.media3.common.util.UnstableApi
import com.diego.epicmusic.domain.audio.SpectrumProcessor
import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * AudioProcessor pass-through con análisis FFT 2048 inmediato (sin cola de espera artificial).
 * Solo consume CPU cuando [SpectrumHub.isVisualizerActive] es true.
 */
@UnstableApi
class FftAudioProcessor(
    private val minIntervalMs: Long = DEFAULT_MIN_INTERVAL_MS
) : BaseAudioProcessor() {

    private val spectrumProcessor = SpectrumProcessor(
        numBars = SpectrumHub.NUM_BARS,
        fftSize = FFT_SIZE
    )

    private val ringBuffer = FloatArray(FFT_SIZE)
    private val fftInput = FloatArray(FFT_SIZE)
    private var writeIndex = 0
    private var filledCount = 0
    private var lastProcessTimeMs = 0L

    override fun onConfigure(
        inputAudioFormat: AudioProcessor.AudioFormat
    ): AudioProcessor.AudioFormat {
        return if (
            inputAudioFormat.encoding == C.ENCODING_PCM_16BIT &&
            inputAudioFormat.channelCount > 0 &&
            inputAudioFormat.sampleRate > 0
        ) {
            inputAudioFormat
        } else {
            AudioProcessor.AudioFormat.NOT_SET
        }
    }

    override fun queueInput(inputBuffer: ByteBuffer) {
        val remaining = inputBuffer.remaining()
        if (remaining == 0) return

        if (
            SpectrumHub.isVisualizerActive &&
            inputAudioFormat.encoding == C.ENCODING_PCM_16BIT &&
            inputAudioFormat.channelCount > 0 &&
            inputAudioFormat.sampleRate > 0
        ) {
            analyzePcm16(inputBuffer, remaining)
        }

        // Pass-through intacto sin alterar el audio
        val output = replaceOutputBuffer(remaining)
        output.put(inputBuffer)
        output.flip()
    }

    private fun analyzePcm16(inputBuffer: ByteBuffer, remainingBytes: Int) {
        val channelCount = inputAudioFormat.channelCount
        val bytesPerFrame = channelCount * BYTES_PER_SAMPLE_16BIT
        if (bytesPerFrame <= 0) return

        val frameCount = remainingBytes / bytesPerFrame
        if (frameCount <= 0) return

        val readOnly = inputBuffer.asReadOnlyBuffer().order(ByteOrder.LITTLE_ENDIAN)
        val startPos = readOnly.position()
        val invScale = 1f / (32768f * channelCount)

        for (frame in 0 until frameCount) {
            val frameOffset = startPos + frame * bytesPerFrame
            var sum = 0f
            for (ch in 0 until channelCount) {
                sum += readOnly.getShort(frameOffset + ch * BYTES_PER_SAMPLE_16BIT).toFloat()
            }
            ringBuffer[writeIndex] = sum * invScale
            writeIndex = (writeIndex + 1) % FFT_SIZE
            if (filledCount < FFT_SIZE) {
                filledCount++
            }
        }

        if (filledCount < FFT_SIZE) return

        val now = SystemClock.elapsedRealtime()
        if (now - lastProcessTimeMs < minIntervalMs) return
        lastProcessTimeMs = now

        for (i in 0 until FFT_SIZE) {
            fftInput[i] = ringBuffer[(writeIndex + i) % FFT_SIZE]
        }

        // Publicación inmediata (0 ms de espera artificial)
        val bars = spectrumProcessor.processPcm(fftInput, inputAudioFormat.sampleRate)
        SpectrumHub.update(
            newBars = bars,
            newPeaks = spectrumProcessor.getPeaks(),
            bass = spectrumProcessor.getBassEnergy(),
            melody = spectrumProcessor.getMelodyEnergy(),
            high = spectrumProcessor.getHighEnergy(),
            pulse = spectrumProcessor.getBeatPulse(),
            melodyFlash = spectrumProcessor.getMelodyPulse()
        )
    }

    override fun onFlush() {
        clearRingBuffer()
        spectrumProcessor.reset()
    }

    override fun onReset() {
        clearRingBuffer()
        spectrumProcessor.reset()
        SpectrumHub.clear()
    }

    private fun clearRingBuffer() {
        ringBuffer.fill(0f)
        fftInput.fill(0f)
        writeIndex = 0
        filledCount = 0
        lastProcessTimeMs = 0L
    }

    companion object {
        private const val FFT_SIZE = 2048
        private const val BYTES_PER_SAMPLE_16BIT = 2
        private const val DEFAULT_MIN_INTERVAL_MS = 16L
    }
}
