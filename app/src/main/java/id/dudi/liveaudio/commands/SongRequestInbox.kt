package id.dudi.liveaudio.commands

import id.dudi.liveaudio.playlist.AudioTrack
import java.util.ArrayDeque

enum class SongRequestResult { QUEUED, DUPLICATE_COMMENT, NO_MATCH, DUPLICATE_TRACK, QUEUE_FULL }

/**
 * Bounded viewer-request queue. It is independent from playlist navigation;
 * callers explicitly poll a request and decide when to hand it to playback.
 */
class SongRequestInbox(
    private val deduplicator: CommentDeduplicator = CommentDeduplicator(),
    private val maxPending: Int = DEFAULT_MAX_PENDING,
) {
    private val pending = ArrayDeque<AudioTrack>()
    private val pendingIds = mutableSetOf<String>()
    private val recentAcceptedTrackIds = LinkedHashSet<String>()

    init { require(maxPending > 0) { "maxPending must be positive" } }

    @Synchronized
    fun submit(comment: String, tracks: List<AudioTrack>): SongRequestResult {
        // Do not consume a comment's dedupe window when it cannot be queued.
        // This lets a viewer retry after the playlist changes or queue space opens.
        if (deduplicator.isDuplicate(comment)) return SongRequestResult.DUPLICATE_COMMENT
        val match = SongRequestMatcher.match(comment, tracks) ?: return SongRequestResult.NO_MATCH
        if (match.id in pendingIds || match.id in recentAcceptedTrackIds) return SongRequestResult.DUPLICATE_TRACK
        if (pending.size >= maxPending) return SongRequestResult.QUEUE_FULL
        if (!deduplicator.shouldAccept(comment)) return SongRequestResult.DUPLICATE_COMMENT
        pending.addLast(match)
        pendingIds.add(match.id)
        return SongRequestResult.QUEUED
    }

    /** Removes the next request for the playback adapter and remembers it for the session. */
    @Synchronized
    fun poll(): AudioTrack? {
        val track = pending.pollFirst() ?: return null
        pendingIds.remove(track.id)
        recentAcceptedTrackIds.add(track.id)
        while (recentAcceptedTrackIds.size > MAX_RECENT_TRACKS) {
            val iterator = recentAcceptedTrackIds.iterator()
            iterator.next()
            iterator.remove()
        }
        return track
    }

    @Synchronized fun snapshot(): List<AudioTrack> = pending.toList()

    @Synchronized
    fun clear() {
        pending.clear()
        pendingIds.clear()
        recentAcceptedTrackIds.clear()
        deduplicator.clear()
    }

    companion object {
        const val DEFAULT_MAX_PENDING = 32
        private const val MAX_RECENT_TRACKS = 128
    }
}
