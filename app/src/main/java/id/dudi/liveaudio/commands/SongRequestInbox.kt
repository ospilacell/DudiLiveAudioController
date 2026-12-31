package id.dudi.liveaudio.commands

import id.dudi.liveaudio.playlist.AudioTrack
import java.util.ArrayDeque

enum class SongRequestResult { QUEUED, DUPLICATE_COMMENT, NO_MATCH, DUPLICATE_TRACK, QUEUE_FULL }

/**
 * A bounded, in-memory viewer request queue, intentionally separate from the
 * user's playlist navigation queue. It does not start playback by itself.
 */
class SongRequestInbox(
    private val deduplicator: CommentDeduplicator = CommentDeduplicator(),
    private val maxPending: Int = DEFAULT_MAX_PENDING,
) {
    private val pending = ArrayDeque<AudioTrack>()
    private val pendingIds = mutableSetOf<String>()

    init {
        require(maxPending > 0) { "maxPending must be positive" }
    }

    @Synchronized
    fun submit(comment: String, tracks: List<AudioTrack>): SongRequestResult {
        if (!deduplicator.shouldAccept(comment)) return SongRequestResult.DUPLICATE_COMMENT
        val match = SongRequestMatcher.match(comment, tracks) ?: return SongRequestResult.NO_MATCH
        if (match.id in pendingIds) return SongRequestResult.DUPLICATE_TRACK
        if (pending.size >= maxPending) return SongRequestResult.QUEUE_FULL
        pending.addLast(match)
        pendingIds.add(match.id)
        return SongRequestResult.QUEUED
    }

    @Synchronized
    fun poll(): AudioTrack? {
        val track = pending.pollFirst() ?: return null
        pendingIds.remove(track.id)
        return track
    }

    @Synchronized
    fun snapshot(): List<AudioTrack> = pending.toList()

    @Synchronized
    fun clear() {
        pending.clear()
        pendingIds.clear()
        deduplicator.clear()
    }

    companion object {
        const val DEFAULT_MAX_PENDING = 32
    }
}
