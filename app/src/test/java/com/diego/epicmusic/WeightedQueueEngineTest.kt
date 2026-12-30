package com.diego.epicmusic

import com.diego.epicmusic.domain.model.Track
import com.diego.epicmusic.domain.queue.WeightedQueueEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class WeightedQueueEngineTest {

    private fun track(id: Long, stars: Int) = Track(
        id = id,
        uriString = "content://media/external/audio/media/$id",
        title = "Track $id",
        artist = "Artist",
        album = "Album",
        folderName = "EpicMusic",
        relativePath = "Music/EpicMusic/",
        durationMs = 180_000L,
        fileName = "track_$id.mp3",
        stars = stars
    )

    @Test
    fun weightForStars_matchesExpectedTiers() {
        assertEquals(1, WeightedQueueEngine.weightForStars(0))
        assertEquals(2, WeightedQueueEngine.weightForStars(1))
        assertEquals(4, WeightedQueueEngine.weightForStars(2))
        assertEquals(10, WeightedQueueEngine.weightForStars(3))
        assertEquals(1, WeightedQueueEngine.weightForStars(-5))
        assertEquals(10, WeightedQueueEngine.weightForStars(99))
    }

    @Test
    fun buildQueue_randomMode_respectsTieredDistributionAndAvoidsConsecutiveDuplicates() {
        val tracks = listOf(
            track(1, stars = 0),
            track(2, stars = 1),
            track(3, stars = 2),
            track(4, stars = 3)
        )

        val queue = WeightedQueueEngine.buildQueue(
            tracks = tracks,
            randomMode = true,
            currentTrackUri = tracks[3].uriString,
            seed = 42L
        )

        // 1 + 2 + 4 + 10 = 17 elementos
        assertEquals(17, queue.size)
        assertEquals(tracks[3].uriString, queue.first().uriString)

        val counts = queue.groupingBy { it.id }.eachCount()
        assertEquals(1, counts[1L])
        assertEquals(2, counts[2L])
        assertEquals(4, counts[3L])
        assertEquals(10, counts[4L])

        // Con 10 de 17 empezando por la dominante, la distribución se respeta siempre;
        // en pools reales (>5 pistas) el otro test exige 0 repeticiones consecutivas.
        var adjacentRepeats = 0
        for (i in 1 until queue.size) {
            if (queue[i - 1].uriString == queue[i].uriString) adjacentRepeats++
        }
        assertTrue("Repeticiones consecutivas excesivas: $adjacentRepeats", adjacentRepeats <= 2)
    }

    @Test
    fun buildQueue_randomMode_largerPoolHasZeroConsecutiveDuplicates() {
        val tracks = listOf(
            track(1, stars = 0),
            track(2, stars = 1),
            track(3, stars = 2),
            track(4, stars = 3),
            track(5, stars = 3),
            track(6, stars = 2)
        )
        val queue = WeightedQueueEngine.buildQueue(tracks, randomMode = true, seed = 7L)
        for (i in 1 until queue.size) {
            assertNotEquals(
                "No debe repetir consecutivamente en índice $i",
                queue[i - 1].uriString,
                queue[i].uriString
            )
        }
    }

    @Test
    fun buildQueue_sequentialMode_preservesOrder() {
        val tracks = listOf(track(1, 0), track(2, 3), track(3, 2))
        val queue = WeightedQueueEngine.buildQueue(tracks, randomMode = false)
        assertEquals(tracks, queue)
    }

    @Test
    fun buildQueue_sameSeed_isDeterministic() {
        val tracks = listOf(track(1, 1), track(2, 2), track(3, 3))
        val q1 = WeightedQueueEngine.buildQueue(tracks, randomMode = true, seed = 1234L)
        val q2 = WeightedQueueEngine.buildQueue(tracks, randomMode = true, seed = 1234L)
        assertEquals(q1, q2)
        assertTrue(q1.isNotEmpty())
    }

    @Test
    fun pickNextAndPrevIndex_handleBoundsAndRepeatOne() {
        assertEquals(-1, WeightedQueueEngine.pickNextIndex(0, 0, repeatOne = false))
        assertEquals(-1, WeightedQueueEngine.pickPrevIndex(0, 0))

        assertEquals(2, WeightedQueueEngine.pickNextIndex(2, 5, repeatOne = true))
        assertEquals(3, WeightedQueueEngine.pickNextIndex(2, 5, repeatOne = false))
        assertEquals(0, WeightedQueueEngine.pickNextIndex(4, 5, repeatOne = false))

        assertEquals(4, WeightedQueueEngine.pickPrevIndex(0, 5))
        assertEquals(1, WeightedQueueEngine.pickPrevIndex(2, 5))
    }
}
