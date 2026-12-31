package id.dudi.liveaudio.commands

import java.text.Normalizer
import java.util.LinkedHashMap
import java.util.Locale

/**
 * In-memory duplicate guard for repeated LIVE comments (for example, the same
 * visible OCR line being recognized in several consecutive screen frames).
 *
 * This class stores only normalized comment text and timestamps in memory.
 * It is deliberately independent from TikTok, OCR, and playback transport.
 */
class CommentDeduplicator(
    private val cooldownMs: Long = DEFAULT_COOLDOWN_MS,
    private val maxEntries: Int = DEFAULT_MAX_ENTRIES,
    private val clock: () -> Long = System::currentTimeMillis,
) {
    private val seenAt = LinkedHashMap<String, Long>()

    init {
        require(cooldownMs >= 0) { "cooldownMs must not be negative" }
        require(maxEntries > 0) { "maxEntries must be positive" }
    }

    /**
     * Returns true once per normalized comment during the cooldown window.
     * Empty/noise-only strings are rejected. A backward clock adjustment is
     * treated conservatively as a duplicate rather than bypassing the guard.
     */
    @Synchronized
    fun isDuplicate(comment: String): Boolean {
        val key = normalize(comment)
        if (key.isEmpty()) return true
        val previous = seenAt[key] ?: return false
        return clock() - previous < cooldownMs
    }

    @Synchronized
    fun shouldAccept(comment: String): Boolean {
        val key = normalize(comment)
        if (key.isEmpty()) return false

        val now = clock()
        val previous = seenAt[key]
        if (previous != null && now - previous < cooldownMs) return false

        seenAt[key] = now
        prune(now)
        while (seenAt.size > maxEntries) {
            val oldest = seenAt.entries.iterator()
            if (oldest.hasNext()) {
                oldest.next()
                oldest.remove()
            } else break
        }
        return true
    }

    @Synchronized
    fun clear() {
        seenAt.clear()
    }

    private fun prune(now: Long) {
        val iterator = seenAt.entries.iterator()
        while (iterator.hasNext()) {
            val age = now - iterator.next().value
            if (age >= cooldownMs && age >= 0) iterator.remove()
        }
    }

    private fun normalize(value: String): String =
        Normalizer.normalize(value.lowercase(Locale.ROOT), Normalizer.Form.NFD)
            .replace(Regex("\\p{Mn}+"), "")
            .replace(Regex("[^a-z0-9]+"), " ")
            .trim()
            .replace(Regex("\\s+"), " ")

    companion object {
        const val DEFAULT_COOLDOWN_MS = 30_000L
        const val DEFAULT_MAX_ENTRIES = 256
    }
}
