package id.dudi.liveaudio.playlist

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

/** Persists only user-selected audio document URIs and their display names. */
class PlaylistStore(context: Context) {
    private val prefs = context.getSharedPreferences("local_playlist", Context.MODE_PRIVATE)

    fun load(): List<AudioTrack> {
        val raw = prefs.getString("tracks", null) ?: return emptyList()
        return runCatching {
            val array = JSONArray(raw)
            (0 until array.length()).mapNotNull { index ->
                val item = array.optJSONObject(index) ?: return@mapNotNull null
                val uri = item.optString("uri")
                if (uri.isBlank()) null else AudioTrack(item.optString("id", uri), item.optString("title", "Audio"), uri)
            }
        }.getOrDefault(emptyList())
    }

    fun save(tracks: List<AudioTrack>) {
        val array = JSONArray()
        tracks.forEach { track ->
            array.put(JSONObject().put("id", track.id).put("title", track.title).put("uri", track.uri))
        }
        prefs.edit().putString("tracks", array.toString()).apply()
    }
}
