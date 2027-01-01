package id.dudi.liveaudio.commands

import id.dudi.liveaudio.playlist.AudioTrack
import java.text.Normalizer
import java.util.Locale

/**
 * Resolves a viewer's free-text comment to one local playlist track.
 *
 * This is deliberately a pure matching layer: a future LIVE event adapter can
 * pass comment text here without coupling TikTok/TikFinity transport to playback.
 * Ambiguous matches are rejected rather than choosing the wrong song.
 */
object SongRequestMatcher {
    fun match(comment: String, tracks: List<AudioTrack>): AudioTrack? {
        val normalizedComment = normalize(comment)
        if (normalizedComment.length < MIN_QUERY_LENGTH) return null

        // Match complete normalized title phrases, not accidental substrings
        // inside a longer word (for example, title "aku" in "laguaku").
        val commentPhrase = " $normalizedComment "
        val matches = tracks.filter { track ->
            val title = normalize(track.title)
            title.length >= MIN_QUERY_LENGTH && commentPhrase.contains(" $title ")
        }
        return matches.singleOrNull()
    }

    private fun normalize(value: String): String =
        Normalizer.normalize(value.lowercase(Locale.ROOT), Normalizer.Form.NFD)
            .replace(Regex("\\p{Mn}+"), "")
            .replace(Regex("[^a-z0-9]+"), " ")
            .trim()
            .replace(Regex("\\s+"), " ")

    private const val MIN_QUERY_LENGTH = 3
}
