package id.dudi.liveaudio.commands

import org.junit.Assert.*
import org.junit.Test

class CommentDeduplicatorTest {
    @Test fun rejectsRepeatedCommentWithinCooldown() {
        var now = 1_000L
        val guard = CommentDeduplicator(cooldownMs = 5_000L, clock = { now })
        assertTrue(guard.shouldAccept("Putar Cinta Luar Biasa"))
        now += 1_000L
        assertFalse(guard.shouldAccept("PUTAR cinta-luar-biasa!"))
    }

    @Test fun acceptsSameCommentAfterCooldown() {
        var now = 10_000L
        val guard = CommentDeduplicator(cooldownMs = 2_000L, clock = { now })
        assertTrue(guard.shouldAccept("request Separuh Aku"))
        now += 2_000L
        assertTrue(guard.shouldAccept("request Separuh Aku"))
    }

    @Test fun rejectsBlankAndPunctuationOnlyInput() {
        val guard = CommentDeduplicator()
        assertFalse(guard.shouldAccept(""))
        assertFalse(guard.shouldAccept(" !!! "))
    }

    @Test fun boundsMemoryByEvictingOldestEntry() {
        var now = 1L
        val guard = CommentDeduplicator(cooldownMs = 60_000L, maxEntries = 2, clock = { now++ })
        assertTrue(guard.shouldAccept("first"))
        assertTrue(guard.shouldAccept("second"))
        assertTrue(guard.shouldAccept("third"))
        assertTrue(guard.shouldAccept("first"))
    }

    @Test fun treatsBackwardClockMovementAsDuplicate() {
        var now = 5_000L
        val guard = CommentDeduplicator(cooldownMs = 2_000L, clock = { now })
        assertTrue(guard.shouldAccept("lagu favorit"))
        now = 4_000L
        assertFalse(guard.shouldAccept("lagu favorit"))
    }

    @Test fun rejectsInvalidConfiguration() {
        assertThrows(IllegalArgumentException::class.java) {
            CommentDeduplicator(cooldownMs = -1L)
        }
        assertThrows(IllegalArgumentException::class.java) {
            CommentDeduplicator(maxEntries = 0)
        }
    }

    @Test fun clearResetsDuplicateHistory() {
        val guard = CommentDeduplicator()
        assertTrue(guard.shouldAccept("lagu favorit"))
        guard.clear()
        assertTrue(guard.shouldAccept("lagu favorit"))
    }
}
