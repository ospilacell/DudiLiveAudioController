package id.dudi.liveaudio.commands

import id.dudi.liveaudio.playlist.AudioTrack
import org.junit.Assert.*
import org.junit.Test

class SongRequestInboxTest {
    private val tracks = listOf(
        AudioTrack("1", "Cinta Luar Biasa", "content://1"),
        AudioTrack("2", "Separuh Aku", "content://2")
    )

    @Test fun queuesMatchedTrackWithoutChangingPlaylist() {
        val inbox = SongRequestInbox()
        assertEquals(SongRequestResult.QUEUED, inbox.submit("putar Separuh Aku", tracks))
        assertEquals(listOf(tracks[1]), inbox.snapshot())
        assertEquals(2, tracks.size)
    }

    @Test fun rejectsRepeatedOcrComment() {
        val inbox = SongRequestInbox()
        assertEquals(SongRequestResult.QUEUED, inbox.submit("putar Separuh Aku", tracks))
        assertEquals(SongRequestResult.DUPLICATE_COMMENT, inbox.submit("PUTAR SEPARUH AKU!", tracks))
    }

    @Test fun rejectsSameTrackRequestedWithDifferentCommentsWhilePending() {
        val inbox = SongRequestInbox()
        assertEquals(SongRequestResult.QUEUED, inbox.submit("putar Separuh Aku", tracks))
        assertEquals(SongRequestResult.DUPLICATE_TRACK, inbox.submit("request Separuh Aku", tracks))
    }

    @Test fun rejectsSameTrackAgainAfterPollWithinSession() {
        val inbox = SongRequestInbox()
        inbox.submit("putar Separuh Aku", tracks)
        assertEquals(tracks[1], inbox.poll())
        assertEquals(SongRequestResult.DUPLICATE_TRACK, inbox.submit("request Separuh Aku", tracks))
    }

    @Test fun allowsTrackAgainAfterSessionReset() {
        val inbox = SongRequestInbox()
        inbox.submit("putar Separuh Aku", tracks)
        inbox.poll()
        inbox.clear()
        assertEquals(SongRequestResult.QUEUED, inbox.submit("request Separuh Aku", tracks))
    }

    @Test fun rejectsUnknownAndFullQueue() {
        val inbox = SongRequestInbox(maxPending = 1)
        assertEquals(SongRequestResult.NO_MATCH, inbox.submit("lagu tidak ada", tracks))
        assertEquals(SongRequestResult.QUEUED, inbox.submit("putar Separuh Aku", tracks))
        assertEquals(SongRequestResult.QUEUE_FULL, inbox.submit("putar Cinta Luar Biasa", tracks))
    }

    @Test fun queueFullDoesNotConsumeCommentCooldownAndAllowsRetry() {
        val inbox = SongRequestInbox(maxPending = 1)
        assertEquals(SongRequestResult.QUEUED, inbox.submit("putar Cinta Luar Biasa", tracks))
        assertEquals(SongRequestResult.QUEUE_FULL, inbox.submit("putar Separuh Aku", tracks))
        inbox.poll()
        assertEquals(SongRequestResult.QUEUED, inbox.submit("putar Separuh Aku", tracks))
    }

    @Test fun noMatchDoesNotConsumeCommentCooldown() {
        val inbox = SongRequestInbox()
        assertEquals(SongRequestResult.NO_MATCH, inbox.submit("putar Lagu Baru", tracks))
        val expanded = tracks + AudioTrack("3", "Lagu Baru", "content://3")
        assertEquals(SongRequestResult.QUEUED, inbox.submit("putar Lagu Baru", expanded))
    }

    @Test fun clearResetsQueueAndDuplicateHistory() {
        val inbox = SongRequestInbox()
        inbox.submit("putar Separuh Aku", tracks)
        inbox.clear()
        assertTrue(inbox.snapshot().isEmpty())
        assertEquals(SongRequestResult.QUEUED, inbox.submit("putar Separuh Aku", tracks))
    }
}
