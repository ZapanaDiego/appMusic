package com.diego.epicmusic.domain.audio

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.log10
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Motor espectral orgánico inspirado en CAVA 1.0.0:
 *  - FFT Cooley-Tukey de 2048 muestras (~21.5 Hz/bin a 44.1 kHz).
 *  - Rango audible completo: 25 Hz – 18.000 Hz.
 *  - Separación dual: BAJOS/RITMO (25–250 Hz) vs MELODÍA/ARMÓNICOS (250–4.000 Hz) + aire (4–18 kHz).
 *  - Física orgánica: autosens dinámico, suavizado Monstercat y gravedad parabólica.
 *  - Simetría duplicada desde el centro: [Agudos ← Melodía ← Bajos | Bajos → Melodía → Agudos].
 */
class SpectrumProcessor(
    val numBars: Int = 40,
    val fftSize: Int = 2048
) {
    init {
        require(numBars >= 2 && numBars % 2 == 0) { "numBars debe ser par y >= 2" }
        require(fftSize > 0 && (fftSize and (fftSize - 1)) == 0) {
            "fftSize debe ser potencia de 2"
        }
    }

    val uniqueBands: Int = numBars / 2
    private val halfSize = fftSize / 2
    private val hannWindow = FloatArray(fftSize) { i ->
        (0.5 * (1.0 - cos(2.0 * PI * i / (fftSize - 1)))).toFloat()
    }

    private val real = FloatArray(fftSize)
    private val imag = FloatArray(fftSize)
    private val magnitudes = FloatArray(halfSize)

    // Estado por banda única (0 = sub-bajos 25 Hz, uniqueBands-1 = agudos 18 kHz)
    private val rawBands = FloatArray(uniqueBands)
    private val prevRawBands = FloatArray(uniqueBands)
    private val smoothBands = FloatArray(uniqueBands)
    private val fallPeaks = FloatArray(uniqueBands)
    private val fallFrames = IntArray(uniqueBands)
    private val peakHold = FloatArray(uniqueBands)
    private val bandStarts = IntArray(uniqueBands)
    private val bandEnds = IntArray(uniqueBands)
    private val bandCenters = FloatArray(uniqueBands)
    private var cachedSampleRate = -1

    // Arreglos de salida espejados (tamaño = numBars)
    private val bars = FloatArray(numBars)
    private val peaks = FloatArray(numBars)

    // Rango audible casi completo (25 Hz – 18 kHz)
    private val minFreqHz = 25.0
    private val maxFreqHz = 18000.0
    private val minDb = -74.0
    private val maxDb = -4.0

    // Autosens dinámico estilo CAVA
    private var sensitivity = 1.15f
    private val minSensitivity = 0.55f
    private val maxSensitivity = 3.20f

    // Física parabólica y suavizado
    private val gravityStep = 0.011f
    private val peakCapGravity = 0.028f
    private val integralAlpha = 0.62f
    private val silenceThreshold = 0.002f

    // Métricas duales independientes: BAJOS vs MELODÍA
    private var bassEnergy = 0f
    private var melodyEnergy = 0f
    private var highEnergy = 0f
    private var beatPulse = 0f
    private var melodyPulse = 0f
    private var avgBassFlux = 0.05f
    private var avgMelodyFlux = 0.04f
    private var framesSinceBeat = 6
    private var framesSinceMelody = 6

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

        val normFactor = 1.8f / halfSize
        for (i in 0 until halfSize) {
            val r = real[i]
            val im = imag[i]
            magnitudes[i] = sqrt(r * r + im * im) * normFactor
        }

        val dbSpan = maxDb - minDb
        val bassEnd = (uniqueBands * 0.35f).toInt().coerceIn(2, uniqueBands - 2) // ~25–250 Hz
        val melodyEnd = (uniqueBands * 0.80f).toInt().coerceIn(bassEnd + 2, uniqueBands - 1) // ~250–4000 Hz

        var maxRaw = 0f
        var overshoot = false
        var bassFlux = 0f
        var melodyFlux = 0f

        for (b in 0 until uniqueBands) {
            val startBin = bandStarts[b]
            val endBin = bandEnds[b]
            val mag = if (startBin == endBin) {
                val exactBin = bandCenters[b].coerceIn(1f, (halfSize - 2).toFloat())
                val lo = exactBin.toInt()
                val frac = exactBin - lo
                magnitudes[lo] * (1f - frac) + magnitudes[lo + 1] * frac
            } else {
                var sum = 0f
                var maxM = 0f
                val bins = endBin - startBin + 1
                for (bin in startBin..endBin) {
                    val m = magnitudes[bin]
                    sum += m
                    if (m > maxM) maxM = m
                }
                maxM * 0.62f + (sum / bins) * 0.38f
            }

            val ratio = if (uniqueBands > 1) b.toDouble() / (uniqueBands - 1) else 0.0
            // Tilt suave progresivo para compensar caída natural de medios/agudos en música real
            val tiltDb = -3.0 + 25.0 * ratio.pow(1.18)
            val db = 20.0 * log10(mag.toDouble() + 1e-9) + tiltDb
            val linear = ((db - minDb) / dbSpan).coerceIn(0.0, 1.0).toFloat()
            val scaled = (linear.pow(1.15f) * sensitivity)
            if (scaled > 1.03f) overshoot = true
            val clamped = scaled.coerceIn(0f, 1f)
            if (clamped > maxRaw) maxRaw = clamped

            val posDiff = (clamped - prevRawBands[b]).coerceAtLeast(0f)
            if (b < bassEnd) {
                bassFlux += posDiff
            } else if (b < melodyEnd) {
                melodyFlux += posDiff
            }
            prevRawBands[b] = clamped
            rawBands[b] = clamped
        }

        // Autosens dinámico estilo CAVA: mantiene las barras vivas tanto en temas suaves como épicos
        sensitivity = when {
            overshoot -> (sensitivity * 0.965f).coerceAtLeast(minSensitivity)
            maxRaw in 0.05f..0.60f -> (sensitivity * 1.018f).coerceAtMost(maxSensitivity)
            else -> sensitivity
        }

        // Suavizado espacial Monstercat (ondas orgánicas entre barras vecinas)
        for (b in 0 until uniqueBands) {
            var valB = rawBands[b]
            for (k in 1..2) {
                val factor = if (k == 1) 1f / 1.55f else 1f / 2.4f
                if (b - k >= 0) {
                    val left = rawBands[b - k] * factor
                    if (left > valB) valB = left
                }
                if (b + k < uniqueBands) {
                    val right = rawBands[b + k] * factor
                    if (right > valB) valB = right
                }
            }

            // Física de gravedad parabólica + integral estilo CAVA
            val current = smoothBands[b]
            val integrated = if (valB >= current) {
                current + (valB - current) * (0.88f)
            } else {
                val nextFrames = fallFrames[b] + 1
                fallFrames[b] = nextFrames
                val gravY = fallPeaks[b] - (gravityStep * nextFrames * nextFrames * 0.35f)
                val target = maxOf(valB, gravY).coerceAtLeast(0f)
                current + (target - current) * integralAlpha
            }

            if (valB >= current) {
                fallPeaks[b] = integrated
                fallFrames[b] = 0
            }

            smoothBands[b] = if (integrated < silenceThreshold) 0f else integrated.coerceIn(0f, 1f)

            if (smoothBands[b] >= peakHold[b]) {
                peakHold[b] = smoothBands[b]
            } else {
                peakHold[b] = (peakHold[b] - peakCapGravity).coerceAtLeast(smoothBands[b]).coerceIn(0f, 1f)
            }
        }

        // Simetría duplicada desde el centro: [Agudos ← Melodía ← Bajos | Bajos → Melodía → Agudos]
        for (b in 0 until uniqueBands) {
            val leftIdx = uniqueBands - 1 - b
            val rightIdx = uniqueBands + b
            bars[leftIdx] = smoothBands[b]
            bars[rightIdx] = smoothBands[b]
            peaks[leftIdx] = peakHold[b]
            peaks[rightIdx] = peakHold[b]
        }

        // Calcular energías duales (Bajos vs Melodía) y aire (Agudos)
        var bSum = 0f
        for (i in 0 until bassEnd) bSum += smoothBands[i]
        var mSum = 0f
        for (i in bassEnd until melodyEnd) mSum += smoothBands[i]
        var hSum = 0f
        for (i in melodyEnd until uniqueBands) hSum += smoothBands[i]

        bassEnergy = (bSum / bassEnd).coerceIn(0f, 1f)
        melodyEnergy = (mSum / (melodyEnd - bassEnd).coerceAtLeast(1)).coerceIn(0f, 1f)
        highEnergy = (hSum / (uniqueBands - melodyEnd).coerceAtLeast(1)).coerceIn(0f, 1f)

        val normBassFlux = bassFlux / bassEnd
        val normMelodyFlux = melodyFlux / (melodyEnd - bassEnd).coerceAtLeast(1)

        avgBassFlux = avgBassFlux * 0.88f + normBassFlux * 0.12f
        avgMelodyFlux = avgMelodyFlux * 0.88f + normMelodyFlux * 0.12f

        framesSinceBeat++
        framesSinceMelody++

        // Sección 1: BAJOS / RITMO (golpe explosivo)
        if ((normBassFlux > avgBassFlux * 1.45f && normBassFlux > 0.04f && framesSinceBeat >= 3) ||
            (normBassFlux > 0.13f && framesSinceBeat >= 2)
        ) {
            beatPulse = 1f
            framesSinceBeat = 0
        } else {
            beatPulse = (beatPulse * 0.72f).let { if (it < 0.01f) 0f else it }
        }

        // Sección 2: MELODÍA / ARMÓNICOS (brillo fluido y orgánico)
        if ((normMelodyFlux > avgMelodyFlux * 1.4f && normMelodyFlux > 0.032f && framesSinceMelody >= 3) ||
            (normMelodyFlux > 0.10f && framesSinceMelody >= 2)
        ) {
            melodyPulse = 1f
            framesSinceMelody = 0
        } else {
            melodyPulse = (melodyPulse * 0.78f).let { if (it < 0.01f) 0f else it }
        }

        return bars.copyOf()
    }

    fun getPeaks(): FloatArray = peaks.copyOf()
    fun getBassEnergy(): Float = bassEnergy
    fun getMidEnergy(): Float = melodyEnergy
    fun getMelodyEnergy(): Float = melodyEnergy
    fun getHighEnergy(): Float = highEnergy
    fun getBeatPulse(): Float = beatPulse
    fun getFlashPulse(): Float = melodyPulse
    fun getMelodyPulse(): Float = melodyPulse

    fun decay(): FloatArray {
        for (b in 0 until uniqueBands) {
            val next = smoothBands[b] * 0.80f
            smoothBands[b] = if (next < silenceThreshold) 0f else next
            prevRawBands[b] *= 0.80f
            fallPeaks[b] = smoothBands[b]
            fallFrames[b] = 0
            peakHold[b] = (peakHold[b] - peakCapGravity).coerceAtLeast(smoothBands[b])
            if (peakHold[b] < silenceThreshold) peakHold[b] = 0f

            val leftIdx = uniqueBands - 1 - b
            val rightIdx = uniqueBands + b
            bars[leftIdx] = smoothBands[b]
            bars[rightIdx] = smoothBands[b]
            peaks[leftIdx] = peakHold[b]
            peaks[rightIdx] = peakHold[b]
        }
        bassEnergy *= 0.78f
        melodyEnergy *= 0.80f
        highEnergy *= 0.78f
        beatPulse *= 0.72f
        melodyPulse *= 0.76f
        return bars.copyOf()
    }

    fun reset() {
        rawBands.fill(0f)
        prevRawBands.fill(0f)
        smoothBands.fill(0f)
        fallPeaks.fill(0f)
        fallFrames.fill(0)
        peakHold.fill(0f)
        bars.fill(0f)
        peaks.fill(0f)
        bassEnergy = 0f
        melodyEnergy = 0f
        highEnergy = 0f
        beatPulse = 0f
        melodyPulse = 0f
        sensitivity = 1.15f
        avgBassFlux = 0.05f
        avgMelodyFlux = 0.04f
        framesSinceBeat = 6
        framesSinceMelody = 6
    }

    private fun computeBandEdges(sampleRate: Int) {
        val nyquist = sampleRate / 2.0
        val highFreq = min(maxFreqHz, nyquist).coerceAtLeast(minFreqHz + 1.0)
        val lowFreq = min(minFreqHz, highFreq * 0.5).coerceAtLeast(1.0)
        val binResolution = sampleRate.toDouble() / fftSize

        for (b in 0 until uniqueBands) {
            val fStart = lowFreq * (highFreq / lowFreq).pow(b.toDouble() / uniqueBands)
            val fEnd = lowFreq * (highFreq / lowFreq).pow((b + 1).toDouble() / uniqueBands)
            val fCenter = sqrt(fStart * fEnd)
            bandCenters[b] = (fCenter / binResolution).toFloat().coerceIn(1f, (halfSize - 2).toFloat())
            val startBin = (fStart / binResolution).toInt().coerceIn(1, halfSize - 1)
            val endBin = (fEnd / binResolution).toInt().coerceIn(startBin, halfSize - 1)
            bandStarts[b] = startBin
            bandEnds[b] = endBin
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
