package com.diego.epicmusic.domain.queue

import com.diego.epicmusic.domain.model.Track
import kotlin.random.Random

/**
 * Motor de cola ponderada por niveles:
 *  - 3★★★ -> 10x (primer nivel dominante)
 *  - 2★★  -> 4x  (segundo nivel)
 *  - 1★   -> 2x  (tercer nivel)
 *  - 0★   -> 1x  (sin calificar)
 */
object WeightedQueueEngine {

    fun weightForStars(stars: Int): Int = when (stars.coerceIn(0, 3)) {
        0 -> 1
        1 -> 2
        2 -> 4
        3 -> 10
        else -> 1
    }

    /**
     * Construye la cola de reproducción.
     * En modo aleatorio genera un pool ponderado (cada pista aparece [weightForStars] veces),
     * manteniendo [currentTrackUri] al inicio si existe y evitando repetir consecutivamente
     * la misma canción siempre que haya otra disponible.
     */
    fun buildQueue(
        tracks: List<Track>,
        randomMode: Boolean,
        currentTrackUri: String? = null,
        seed: Long? = null
    ): List<Track> {
        if (tracks.isEmpty()) return emptyList()
        if (!randomMode) return tracks.toList()

        val random = if (seed != null) Random(seed) else Random.Default
        val remaining = IntArray(tracks.size) { idx -> weightForStars(tracks[idx].stars) }
        var totalRemaining = remaining.sum()

        val result = ArrayList<Track>(totalRemaining)
        var lastUri: String? = null

        if (currentTrackUri != null) {
            val currentIdx = tracks.indexOfFirst { it.uriString == currentTrackUri }
            if (currentIdx >= 0 && remaining[currentIdx] > 0) {
                result.add(tracks[currentIdx])
                remaining[currentIdx]--
                totalRemaining--
                lastUri = tracks[currentIdx].uriString
            }
        }

        while (totalRemaining > 0) {
            var eligibleWeight = 0
            var forcedIdx = -1
            for (i in tracks.indices) {
                val count = remaining[i]
                if (count > 0 && tracks[i].uriString != lastUri) {
                    eligibleWeight += count
                    // Prioriza la pista dominante antes de que sea inevitable repetirla.
                    if (count * 2 >= totalRemaining + 1) {
                        forcedIdx = i
                    }
                }
            }

            val chosenIdx = if (forcedIdx >= 0) {
                forcedIdx
            } else {
                val allowRepeat = eligibleWeight == 0
                val totalWeight = if (allowRepeat) totalRemaining else eligibleWeight
                var draw = random.nextInt(totalWeight)
                var picked = -1

                for (i in tracks.indices) {
                    val count = remaining[i]
                    if (count <= 0) continue
                    if (!allowRepeat && tracks[i].uriString == lastUri) continue
                    if (draw < count) {
                        picked = i
                        break
                    }
                    draw -= count
                }

                if (picked < 0) remaining.indexOfFirst { it > 0 } else picked
            }

            result.add(tracks[chosenIdx])
            remaining[chosenIdx]--
            totalRemaining--
            lastUri = tracks[chosenIdx].uriString
        }

        return result
    }

    fun pickNextIndex(currentIndex: Int, queueSize: Int, repeatOne: Boolean): Int {
        if (queueSize <= 0) return -1
        if (repeatOne) return currentIndex.coerceIn(0, queueSize - 1)
        if (currentIndex < 0) return 0
        return (currentIndex + 1) % queueSize
    }

    fun pickPrevIndex(currentIndex: Int, queueSize: Int): Int {
        if (queueSize <= 0) return -1
        if (currentIndex <= 0) return queueSize - 1
        return (currentIndex - 1) % queueSize
    }
}
