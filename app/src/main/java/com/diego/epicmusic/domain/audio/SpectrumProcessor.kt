package com.diego.epicmusic.domain.audio

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.ln
import kotlin.math.log10
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Procesador FFT puro en Kotlin con detección de transientes por Spectral Flux
 * para sincronizar parpadeos, explosiones y barras al ritmo de temas rápidos.
 */
class SpectrumProcessor(
    val numBars: Int = 32,
    val fftSize: Int = 1024
) {
    init {
        require(numBars > 0) { "numBars debe ser mayor que 0" }
        require(fftSize > 0 && (fftSize and (fftSize - 1)) == 0) {
            "fftSize debe ser potencia de 2"
        }
    }

    private val halfSize = fftSize / 2
    private val hannWindow = FloatArray(fftSize) { i ->
        (0.5 * (1.0 - cos(2.0 * PI * i / (fftSize - 1)))).toFloat()
    }

    private val real = FloatArray(fftSize)
    private val imag = FloatArray(fftSize)
    private val magnitudes = FloatArray(halfSize)
    private val prevRawBars = FloatArray(numBars)
    private val bars = FloatArray(numBars)
    private val peaks = FloatArray(numBars)
    private val bandStarts = IntArray(numBars)
    private val bandEnds = IntArray(numBars)
    private val bandCenterBins = FloatArray(numBars)
    private var cachedSampleRate = -1

    private val minFreqHz = 45.0
    private val maxFreqHz = 10000.0
    private val minDb = -74.0
    private val maxDb = -4.0

    // Respuesta frenética y precisa (Hardstyle / Electrónica / AMV)
    private val attackAlpha = 0.96f
    private val releaseAlpha = 0.48f
    private val peakGravity = 0.042f
    private val decayFactor = 0.78f
    private val silenceThreshold = 0.002f

    // Métricas de energía y transientes (Spectral Flux)
    private var bassEnergy = 0f
    private var midEnergy = 0f
    private var highEnergy = 0f
    private var beatPulse = 0f
    private var flashPulse = 0f
    private var avgKickFlux = 0.06f
    private var avgSnapFlux = 0.05f
    private var framesSinceLastBeat = 6
    private var framesSinceLastFlash = 6

    fun processPcm(samples: FloatArray, sampleRate: Int): FloatArray {
        if (sampleRate <= 0 || samples.isEmpty()) {
            return decay()
        }

        if (cachedSampleRate != sampleRate) {
            computeBandEdges(sampleRate)
            cachedSampleRate = sampleRate
        }

        val count = min(samples.size, fftSize)
        var maxSample = 0f
        for (i in 0 until count) {
            val s = samples[i]
            val absS = if (s < 0f) -s else s
            if (absS > maxSample) maxSample = absS
            real[i] = s * hannWindow[i]
            imag[i] = 0f
        }
        for (i in count until fftSize) {
            real[i] = 0f
            imag[i] = 0f
        }

        if (maxSample <= 1e-6f) {
            return decay()
        }

        fftInPlace(real, imag)

        val normFactor = 1.6f / halfSize
        for (i in 0 until halfSize) {
            val r = real[i]
            val im = imag[i]
            magnitudes[i] = sqrt(r * r + im * im) * normFactor
        }

        val dbSpan = maxDb - minDb
        val bassEnd = (numBars / 4).coerceAtLeast(1)
        val midEnd = (numBars * 2 / 3).coerceAtLeast(bassEnd + 1)

        var kickFlux = 0f
        var snapFlux = 0f

        for (b in 0 until numBars) {
            val startBin = bandStarts[b]
            val endBin = bandEnds[b]
            val peakMag = if (startBin == endBin) {
                val exactBin = bandCenterBins[b].coerceIn(1f, (halfSize - 2).toFloat())
                val lo = exactBin.toInt()
                val frac = exactBin - lo
                magnitudes[lo] * (1f - frac) + magnitudes[lo + 1] * frac
            } else {
                var sum = 0f
                var maxM = 0f
                val countBins = endBin - startBin + 1
                for (bin in startBin..endBin) {
                    val m = magnitudes[bin]
                    sum += m
                    if (m > maxM) maxM = m
                }
                maxM * 0.65f + (sum / countBins) * 0.35f
            }

            val ratio = if (numBars > 1) b.toDouble() / (numBars - 1) else 0.0
            val tiltDb = -4.0 + 22.0 * ratio.pow(1.25)
            val db = 20.0 * log10(peakMag.toDouble() + 1e-9) + tiltDb
            val linear = ((db - minDb) / dbSpan).coerceIn(0.0, 1.0)
            val rawLevel = linear.pow(1.18).toFloat()

            // Spectral Flux positivo (solo subidas rápidas de energía)
            val positiveDiff = (rawLevel - prevRawBars[b]).coerceAtLeast(0f)
            if (b < bassEnd) {
                kickFlux += positiveDiff
            } else if (b >= midEnd - 2) {
                snapFlux += positiveDiff
            }
            prevRawBars[b] = rawLevel

            val prev = bars[b]
            val alpha = if (rawLevel > prev) attackAlpha else releaseAlpha
            val smoothed = prev + (rawLevel - prev) * alpha
            bars[b] = if (smoothed < silenceThreshold) 0f else smoothed.coerceIn(0f, 1f)

            if (bars[b] >= peaks[b]) {
                peaks[b] = bars[b]
            } else {
                peaks[b] = (peaks[b] - peakGravity).coerceAtLeast(bars[b]).coerceIn(0f, 1f)
            }
        }

        // Energías por rango
        var bSum = 0f
        for (i in 0 until bassEnd) bSum += bars[i]
        var mSum = 0f
        for (i in bassEnd until midEnd) mSum += bars[i]
        var hSum = 0f
        for (i in midEnd until numBars) hSum += bars[i]

        bassEnergy = (bSum / bassEnd).coerceIn(0f, 1f)
        midEnergy = (mSum / (midEnd - bassEnd).coerceAtLeast(1)).coerceIn(0f, 1f)
        highEnergy = (hSum / (numBars - midEnd).coerceAtLeast(1)).coerceIn(0f, 1f)

        // Normalizar flujo espectral por cantidad de bandas
        val normKickFlux = kickFlux / bassEnd
        val normSnapFlux = snapFlux / (numBars - (midEnd - 2)).coerceAtLeast(1)

        avgKickFlux = avgKickFlux * 0.88f + normKickFlux * 0.12f
        avgSnapFlux = avgSnapFlux * 0.86f + normSnapFlux * 0.14f

        framesSinceLastBeat++
        framesSinceLastFlash++

        // Kick / Bombo: cooldown corto (3 frames ≈ 50–90 ms) para ráfagas rápidas
        if ((normKickFlux > avgKickFlux * 1.55f && normKickFlux > 0.045f && framesSinceLastBeat >= 3) ||
            (normKickFlux > 0.14f && framesSinceLastBeat >= 2)
        ) {
            beatPulse = 1f
            framesSinceLastBeat = 0
        } else {
            beatPulse = (beatPulse * 0.72f).let { if (it < 0.01f) 0f else it }
        }

        // Snare / Hi-hat / Drop agudo: destello rápido
        if ((normSnapFlux > avgSnapFlux * 1.5f && normSnapFlux > 0.04f && framesSinceLastFlash >= 2) ||
            (normSnapFlux > 0.12f && framesSinceLastFlash >= 2)
        ) {
            flashPulse = 1f
            framesSinceLastFlash = 0
        } else {
            flashPulse = (flashPulse * 0.64f).let { if (it < 0.01f) 0f else it }
        }

        return bars.copyOf()
    }

    fun getPeaks(): FloatArray = peaks.copyOf()
    fun getBassEnergy(): Float = bassEnergy
    fun getMidEnergy(): Float = midEnergy
    fun getHighEnergy(): Float = highEnergy
    fun getBeatPulse(): Float = beatPulse
    fun getFlashPulse(): Float = flashPulse

    fun decay(): FloatArray {
        for (i in 0 until numBars) {
            val nextBar = bars[i] * decayFactor
            bars[i] = if (nextBar < silenceThreshold) 0f else nextBar
            prevRawBars[i] *= 0.8f

            val nextPeak = (peaks[i] - peakGravity).coerceAtLeast(bars[i])
            peaks[i] = if (nextPeak < silenceThreshold) 0f else nextPeak
        }
        bassEnergy *= 0.76f
        midEnergy *= 0.76f
        highEnergy *= 0.76f
        beatPulse *= 0.70f
        flashPulse *= 0.62f
        return bars.copyOf()
    }

    fun reset() {
        prevRawBars.fill(0f)
        bars.fill(0f)
        peaks.fill(0f)
        bassEnergy = 0f
        midEnergy = 0f
        highEnergy = 0f
        beatPulse = 0f
        flashPulse = 0f
        avgKickFlux = 0.06f
        avgSnapFlux = 0.05f
        framesSinceLastBeat = 6
        framesSinceLastFlash = 6
    }

    private fun computeBandEdges(sampleRate: Int) {
        val nyquist = sampleRate / 2.0
        val highFreq = min(maxFreqHz, nyquist).coerceAtLeast(minFreqHz + 1.0)
        val lowFreq = min(minFreqHz, highFreq * 0.5).coerceAtLeast(1.0)
        val logRatio = ln(highFreq / lowFreq)
        val binResolution = sampleRate.toDouble() / fftSize

        for (b in 0 until numBars) {
            val fStart = lowFreq * (highFreq / lowFreq).pow(b.toDouble() / numBars)
            val fEnd = lowFreq * (highFreq / lowFreq).pow((b + 1).toDouble() / numBars)
            val fCenter = sqrt(fStart * fEnd)
            bandCenterBins[b] = (fCenter / binResolution).toFloat().coerceIn(1f, (halfSize - 2).toFloat())
            val startBin = (fStart / binResolution).toInt().coerceIn(1, halfSize - 1)
            val rawEndBin = (fEnd / binResolution).toInt().coerceIn(startBin, halfSize - 1)
            bandStarts[b] = startBin
            bandEnds[b] = rawEndBin
        }
        if (logRatio.isNaN()) {
            bandStarts.fill(1)
            bandEnds.fill(1)
        }
    }

    private fun fftInPlace(re: FloatArray, im: FloatArray) {
        val n = re.size
        var j = 0
        for (i in 1 until n) {
            var bit = n shr 1
            while ((j and bit) != 0) {
                j = j xor bit
                bit = bit shr 1
            }
            j = j xor bit
            if (i < j) {
                val tr = re[i]
                re[i] = re[j]
                re[j] = tr
                val ti = im[i]
                im[i] = im[j]
                im[j] = ti
            }
        }

        var len = 2
        while (len <= n) {
            val halfLen = len shr 1
            val angle = -2.0 * PI / len
            val wLenRe = cos(angle).toFloat()
            val wLenIm = sin(angle).toFloat()
            var i = 0
            while (i < n) {
                var wRe = 1f
                var wIm = 0f
                for (k in 0 until halfLen) {
                    val uIdx = i + k
                    val vIdx = uIdx + halfLen
                    val uRe = re[uIdx]
                    val uIm = im[uIdx]
                    val vRe = re[vIdx] * wRe - im[vIdx] * wIm
                    val vIm = re[vIdx] * wIm + im[vIdx] * wRe
                    re[uIdx] = uRe + vRe
                    im[uIdx] = uIm + vIm
                    re[vIdx] = uRe - vRe
                    im[vIdx] = uIm - vIm
                    val nextWRe = wRe * wLenRe - wIm * wLenIm
                    wIm = wRe * wLenIm + wIm * wLenRe
                    wRe = nextWRe
                }
                i += len
            }
            len = len shl 1
        }
    }
}
