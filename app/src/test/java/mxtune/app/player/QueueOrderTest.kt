package mxtune.app.player

import androidx.media3.common.Player
import mxtune.app.data.Track
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertSame
import org.junit.Test
import kotlin.random.Random

class QueueOrderTest {
    private val tracks =
        listOf(
            Track(1L, "beta", "Zed", 3000L),
            Track(2L, "Alpha", "Mia", 1000L),
            Track(3L, "gamma", "mia", 2000L),
            Track(4L, "delta", "Ann", 2000L),
        )

    @Test
    fun singleDragAcrossLargeQueueUsesOneCommand() {
        val queue = List(10_000) { Track(it.toLong(), "", "", 0L) }
        for ((from, target) in listOf(0 to 9999, 9999 to 0, 40 to 4000, 778 to 100)) {
            val desired = queue.toMutableList().apply { add(target, removeAt(from)) }
            val commands = mutableListOf<Pair<Int, Int>>()
            moveQueueItems(queue, desired) { a, b -> commands += a to b }
            assertEquals(listOf(from to target), commands)
        }
    }

    @Test
    fun reorderCommandsProduceExactOrderIncludingAdjacentSwapsAndDuplicates() {
        val random = Random(17)
        repeat(500) {
            val current = List(random.nextInt(2, 50)) { tracks.random(random) }
            val desired = current.shuffled(random)
            val applied = current.toMutableList()
            moveQueueItems(current, desired) { from, to -> applied.add(to, applied.removeAt(from)) }
            assertEquals(desired, applied)
        }
        moveQueueItems(tracks, tracks) { _, _ -> error("Already sorted") }
        moveQueueItems(tracks, tracks.drop(1)) { _, _ -> error("Different sizes") }
    }

    @Test
    fun nameSortIsCaseInsensitive() {
        assertEquals(
            listOf(2L, 1L, 4L, 3L),
            sortQueue(tracks, QueueSort.NameAsc).map { it.id },
        )
        assertEquals(
            listOf(3L, 4L, 1L, 2L),
            sortQueue(tracks, QueueSort.NameDesc).map { it.id },
        )
    }

    @Test
    fun artistSortOrdersByArtistThenTitle() {
        assertEquals(
            listOf(4L, 2L, 3L, 1L),
            sortQueue(tracks, QueueSort.Artist).map { it.id },
        )
    }

    @Test
    fun durationSortIsStableForEqualDurations() {
        assertEquals(
            listOf(2L, 4L, 3L, 1L),
            sortQueue(tracks, QueueSort.Duration).map { it.id },
        )
    }

    @Test
    fun shuffleKeepsAllTracksAndChangesOrder() {
        val result = shuffleQueue(tracks, Random(42))
        assertEquals(tracks.map { it.id }.toSet(), result.map { it.id }.toSet())
        assertEquals(tracks.size, result.size)
        assertNotEquals(tracks, result)
    }

    @Test
    fun shuffleLeavesSingleTrackUntouched() {
        val single = tracks.subList(0, 1)
        assertSame(single, shuffleQueue(single, Random(7)))
        val pair = tracks.take(2)
        val result = shuffleQueue(pair, Random(7))
        assertEquals(pair.map { it.id }.toSet(), result.map { it.id }.toSet())
        assertNotEquals(pair, result)
    }

    @Test
    fun repeatCyclesOffPlaylistTrack() {
        assertEquals(Player.REPEAT_MODE_ALL, nextRepeatMode(Player.REPEAT_MODE_OFF))
        assertEquals(Player.REPEAT_MODE_ONE, nextRepeatMode(Player.REPEAT_MODE_ALL))
        assertEquals(Player.REPEAT_MODE_OFF, nextRepeatMode(Player.REPEAT_MODE_ONE))
    }

    @Test
    fun stepIndexWrapsOnlyWithRepeatAll() {
        assertEquals(3, stepIndex(2, 4, 1, wrap = true))
        assertEquals(-1, stepIndex(3, 4, 1, wrap = false))
        assertEquals(0, stepIndex(3, 4, 1, wrap = true))
        assertEquals(3, stepIndex(0, 4, -1, wrap = true))
        assertEquals(-1, stepIndex(0, 4, -1, wrap = false))
        assertEquals(-1, stepIndex(0, 0, 1, wrap = true))
    }
}
