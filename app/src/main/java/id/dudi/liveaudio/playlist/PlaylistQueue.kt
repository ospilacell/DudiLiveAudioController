package id.dudi.liveaudio.playlist

/**
 * A playlist item references audio the user has already stored locally or is
 * otherwise authorized to play. This class never downloads or decrypts media.
 */
data class AudioTrack(
    val id: String,
    val title: String,
    val uri: String,
)

class PlaylistQueue(initialTracks: List<AudioTrack> = emptyList()) {
    private val tracks = initialTracks.toMutableList()
    private var currentIndex = if (tracks.isEmpty()) -1 else 0

    @Synchronized fun snapshot(): List<AudioTrack> = tracks.toList()
    @Synchronized fun current(): AudioTrack? = tracks.getOrNull(currentIndex)
    @Synchronized fun size(): Int = tracks.size

    @Synchronized fun addBatch(batch: List<AudioTrack>, maxBatchSize: Int = 20): Int {
        require(maxBatchSize > 0) { "maxBatchSize must be positive" }
        val existingIds = tracks.mapTo(HashSet()) { it.id }
        val accepted = batch.asSequence()
            .filterNot { it.id in existingIds }
            .distinctBy { it.id }
            .take(maxBatchSize)
            .toList()
        tracks.addAll(accepted)
        if (currentIndex == -1 && tracks.isNotEmpty()) currentIndex = 0
        return accepted.size
    }

    @Synchronized fun next(): AudioTrack? {
        if (tracks.isEmpty()) { currentIndex = -1; return null }
        if (currentIndex < tracks.lastIndex) currentIndex++
        return current()
    }

    @Synchronized fun previous(): AudioTrack? {
        if (tracks.isEmpty()) { currentIndex = -1; return null }
        if (currentIndex > 0) currentIndex--
        return current()
    }

    @Synchronized fun remove(id: String): Boolean {
        val index = tracks.indexOfFirst { it.id == id }
        if (index < 0) return false
        tracks.removeAt(index)
        if (tracks.isEmpty()) currentIndex = -1
        else if (index < currentIndex) currentIndex--
        else if (currentIndex >= tracks.size) currentIndex = tracks.lastIndex
        return true
    }

    @Synchronized fun clear() {
        tracks.clear()
        currentIndex = -1
    }
}
