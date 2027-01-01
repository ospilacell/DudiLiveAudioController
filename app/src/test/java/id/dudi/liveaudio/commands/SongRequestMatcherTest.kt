package id.dudi.liveaudio.commands

import id.dudi.liveaudio.playlist.AudioTrack
import org.junit.Assert.*
import org.junit.Test

class SongRequestMatcherTest {
    private val tracks = listOf(
        AudioTrack("1", "Cinta Luar Biasa", "content://1"),
        AudioTrack("2", "Hati-Hati di Jalan", "content://2"),
        AudioTrack("3", "Separuh Aku", "content://3")
    )

    @Test fun matchesTitleInsideNaturalCommentIgnoringCaseAndPunctuation() {
        assertEquals(tracks[1], SongRequestMatcher.match("min putar HATI HATI DI JALAN dong", tracks))
    }

    @Test fun rejectsUnknownOrTooShortRequests() {
        assertNull(SongRequestMatcher.match("putar lagu ya", tracks))
        assertNull(SongRequestMatcher.match("aku", tracks))
    }

    @Test fun rejectsAmbiguousCommentsInsteadOfPickingWrongTrack() {
        val overlapping = tracks + AudioTrack("4", "Hati-Hati di Jalan Remix", "content://4")
        assertNull(SongRequestMatcher.match("request Hati-Hati di Jalan Remix", overlapping))
    }

    @Test fun doesNotMatchTitleInsideAnotherWord() {
        val shortTitle = listOf(AudioTrack("6", "Aku", "content://6"))
        assertNull(SongRequestMatcher.match("laguaku", shortTitle))
        assertEquals(shortTitle[0], SongRequestMatcher.match("tolong putar aku", shortTitle))
    }

    @Test fun matchesTitlesWithAccentsUsingNormalizedText() {
        val accented = listOf(AudioTrack("5", "Café del Mar", "content://5"))
        assertEquals(accented[0], SongRequestMatcher.match("play cafe del mar", accented))
    }
}
