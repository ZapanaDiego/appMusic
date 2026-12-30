package com.diego.epicmusic.service

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

object SpectrumHub {
    const val NUM_BARS = 32
    val SYNC_DELAY_PRESETS = longArrayOf(0L, 120L, 180L, 260L)

    private val _bars = MutableStateFlow(FloatArray(NUM_BARS))
    val bars: StateFlow<FloatArray> = _bars.asStateFlow()

    private val _peaks = MutableStateFlow(FloatArray(NUM_BARS))
    val peaks: StateFlow<FloatArray> = _peaks.asStateFlow()

    private val _bassEnergy = MutableStateFlow(0f)
    val bassEnergy: StateFlow<Float> = _bassEnergy.asStateFlow()

    private val _midEnergy = MutableStateFlow(0f)
    val midEnergy: StateFlow<Float> = _midEnergy.asStateFlow()

    private val _highEnergy = MutableStateFlow(0f)
    val highEnergy: StateFlow<Float> = _highEnergy.asStateFlow()

    private val _beatPulse = MutableStateFlow(0f)
    val beatPulse: StateFlow<Float> = _beatPulse.asStateFlow()

    private val _flashPulse = MutableStateFlow(0f)
    val flashPulse: StateFlow<Float> = _flashPulse.asStateFlow()

    // Compensa el retardo entre el AudioProcessor de ExoPlayer y la salida real del altavoz.
    private val _syncDelayMs = MutableStateFlow(180L)
    val syncDelayMs: StateFlow<Long> = _syncDelayMs.asStateFlow()

    @Volatile
    var isVisualizerActive: Boolean = false

    fun cycleSyncDelay() {
        val current = _syncDelayMs.value
        val idx = SYNC_DELAY_PRESETS.indexOfFirst { it == current }
        val next = SYNC_DELAY_PRESETS[(idx + 1) % SYNC_DELAY_PRESETS.size]
        _syncDelayMs.value = next
    }

    fun update(
        newBars: FloatArray,
        newPeaks: FloatArray,
        bass: Float = 0f,
        mid: Float = 0f,
        high: Float = 0f,
        pulse: Float = 0f,
        flash: Float = 0f
    ) {
        _bars.value = newBars.copyOf()
        _peaks.value = newPeaks.copyOf()
        _bassEnergy.value = bass.coerceIn(0f, 1f)
        _midEnergy.value = mid.coerceIn(0f, 1f)
        _highEnergy.value = high.coerceIn(0f, 1f)
        _beatPulse.value = pulse.coerceIn(0f, 1f)
        _flashPulse.value = flash.coerceIn(0f, 1f)
    }

    fun clear() {
        _bars.value = FloatArray(NUM_BARS)
        _peaks.value = FloatArray(NUM_BARS)
        _bassEnergy.value = 0f
        _midEnergy.value = 0f
        _highEnergy.value = 0f
        _beatPulse.value = 0f
        _flashPulse.value = 0f
    }
}
