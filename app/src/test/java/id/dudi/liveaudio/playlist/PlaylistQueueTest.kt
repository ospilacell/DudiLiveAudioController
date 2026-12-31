package id.dudi.liveaudio.playlist

import org.junit.Assert.*
import org.junit.Test

class PlaylistQueueTest {
    private fun track(n: Int) = AudioTrack("id-$n", "Track $n", "content://audio/$n")

    @Test fun batchIsCappedAtTwentyAndDeduplicated() {
        val q = PlaylistQueue()
        val input = (1..25).map(::track) + track(1)
        assertEquals(20, q.addBatch(input))
        assertEquals(20, q.size())
    }

    @Test fun existingTracksDoNotConsumeTheTwentyNewTrackLimit() {
        val q = PlaylistQueue(listOf(track(1)))
        val batch = listOf(track(1)) + (2..22).map(::track) + track(2)
        assertEquals(20, q.addBatch(batch))
        assertEquals(21, q.size())
        assertEquals(track(1), q.current())
    }

    @Test fun nextAndPreviousKeepCurrentWithinBounds() {
        val q = PlaylistQueue(listOf(track(1), track(2)))
        assertEquals(track(1), q.current())
        assertEquals(track(2), q.next())
        assertEquals(track(2), q.next())
        assertEquals(track(1), q.previous())
        assertEquals(track(1), q.previous())
    }

    @Test fun removeAdjustsCurrentIndex() {
        val q = PlaylistQueue(listOf(track(1), track(2), track(3)))
        q.next()
        assertTrue(q.remove("id-1"))
        assertEquals(track(2), q.current())
        assertFalse(q.remove("missing"))
    }

    @Test fun clearResetsQueue() {
        val q = PlaylistQueue(listOf(track(1)))
        q.clear()
        assertEquals(0, q.size())
        assertNull(q.current())
        assertNull(q.next())
    }
}
