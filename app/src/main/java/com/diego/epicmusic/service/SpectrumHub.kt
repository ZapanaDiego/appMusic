package com.diego.epicmusic.service

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

object SpectrumHub {
    const val NUM_BARS = 40

    private val _bars = MutableStateFlow(FloatArray(NUM_BARS))
    val bars: StateFlow<FloatArray> = _bars.asStateFlow()

    private val _peaks = MutableStateFlow(FloatArray(NUM_BARS))
    val peaks: StateFlow<FloatArray> = _peaks.asStateFlow()

    private val _bassEnergy = MutableStateFlow(0f)
    val bassEnergy: StateFlow<Float> = _bassEnergy.asStateFlow()

    private val _melodyEnergy = MutableStateFlow(0f)
    val melodyEnergy: StateFlow<Float> = _melodyEnergy.asStateFlow()

    private val _highEnergy = MutableStateFlow(0f)
    val highEnergy: StateFlow<Float> = _highEnergy.asStateFlow()

    private val _beatPulse = MutableStateFlow(0f)
    val beatPulse: StateFlow<Float> = _beatPulse.asStateFlow()

    private val _melodyPulse = MutableStateFlow(0f)
    val melodyPulse: StateFlow<Float> = _melodyPulse.asStateFlow()

    @Volatile
    var isVisualizerActive: Boolean = false

    fun update(
        newBars: FloatArray,
        newPeaks: FloatArray,
        bass: Float = 0f,
        melody: Float = 0f,
        high: Float = 0f,
        pulse: Float = 0f,
        melodyFlash: Float = 0f
    ) {
        _bars.value = newBars.copyOf()
        _peaks.value = newPeaks.copyOf()
        _bassEnergy.value = bass.coerceIn(0f, 1f)
        _melodyEnergy.value = melody.coerceIn(0f, 1f)
        _highEnergy.value = high.coerceIn(0f, 1f)
        _beatPulse.value = pulse.coerceIn(0f, 1f)
        _melodyPulse.value = melodyFlash.coerceIn(0f, 1f)
    }

    fun clear() {
        _bars.value = FloatArray(NUM_BARS)
        _peaks.value = FloatArray(NUM_BARS)
        _bassEnergy.value = 0f
        _melodyEnergy.value = 0f
        _highEnergy.value = 0f
        _beatPulse.value = 0f
        _melodyPulse.value = 0f
    }
}
