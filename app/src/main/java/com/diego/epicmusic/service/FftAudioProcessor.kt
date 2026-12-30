package com.diego.epicmusic.service

import android.os.SystemClock
import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.BaseAudioProcessor
import androidx.media3.common.util.UnstableApi
import com.diego.epicmusic.domain.audio.SpectrumProcessor
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.concurrent.ConcurrentLinkedQueue

/**
 * Snapshot de espectro con timestamp de reproducción compensado por latencia de AudioTrack.
 */
data class SpectrumSnapshot(
    val displayAtElapsedMs: Long,
    val bars: FloatArray,
    val peaks: FloatArray,
    val bass: Float,
    val mid: Float,
    val high: Float,
    val beatPulse: Float,
    val flashPulse: Float
)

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

    // Cola lock-free de snapshots retardados para sincronizar el visualizador con el sonido real
    private val delayedQueue = ConcurrentLinkedQueue<SpectrumSnapshot>()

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

        // Pass-through intacto sin modificar los samples de salida
        val output = replaceOutputBuffer(remaining)
        output.put(inputBuffer)
        output.flip()
    }

    /**
     * Drena hacia [SpectrumHub] el snapshot más reciente cuyo timestamp ya alcanzó la salida real.
     * Llamado a ~60 Hz desde [PlaybackService] únicamente cuando el visualizador está visible.
     */
    fun flushReadySnapshots() {
        val now = SystemClock.elapsedRealtime()
        var latestReady: SpectrumSnapshot? = null
        while (true) {
            val head = delayedQueue.peek() ?: break
            if (head.displayAtElapsedMs <= now) {
                latestReady = delayedQueue.poll()
            } else {
                break
            }
        }
        latestReady?.let { snap ->
            SpectrumHub.update(
                newBars = snap.bars,
                newPeaks = snap.peaks,
                bass = snap.bass,
                mid = snap.mid,
                high = snap.high,
                pulse = snap.beatPulse,
                flash = snap.flashPulse
            )
        }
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

        val bars = spectrumProcessor.processPcm(fftInput, inputAudioFormat.sampleRate)
        val delayMs = SpectrumHub.syncDelayMs.value
        val snapshot = SpectrumSnapshot(
            displayAtElapsedMs = now + delayMs,
            bars = bars,
            peaks = spectrumProcessor.getPeaks(),
            bass = spectrumProcessor.getBassEnergy(),
            mid = spectrumProcessor.getMidEnergy(),
            high = spectrumProcessor.getHighEnergy(),
            beatPulse = spectrumProcessor.getBeatPulse(),
            flashPulse = spectrumProcessor.getFlashPulse()
        )
        if (delayMs <= 0L) {
            SpectrumHub.update(
                newBars = snapshot.bars,
                newPeaks = snapshot.peaks,
                bass = snapshot.bass,
                mid = snapshot.mid,
                high = snapshot.high,
                pulse = snapshot.beatPulse,
                flash = snapshot.flashPulse
            )
        } else {
            // Limita la cola para evitar crecimiento tras pausas o seeks
            while (delayedQueue.size > 48) {
                delayedQueue.poll()
            }
            delayedQueue.offer(snapshot)
        }
    }

    override fun onFlush() {
        delayedQueue.clear()
        clearRingBuffer()
        spectrumProcessor.reset()
    }

    override fun onReset() {
        delayedQueue.clear()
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
        private const val FFT_SIZE = 1024
        private const val BYTES_PER_SAMPLE_16BIT = 2
        private const val DEFAULT_MIN_INTERVAL_MS = 16L
    }
}
