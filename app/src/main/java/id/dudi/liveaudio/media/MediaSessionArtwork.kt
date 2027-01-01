package id.dudi.liveaudio.media

import android.content.ComponentName
import android.content.Context
import android.media.MediaMetadata
import android.media.session.MediaSessionManager
import android.provider.Settings
import android.text.TextUtils

data class TrackDisplay(val title: String, val artist: String, val artwork: android.graphics.Bitmap?)

object MediaSessionArtwork {
    fun current(context: Context): TrackDisplay? {
        val enabled = Settings.Secure.getString(context.contentResolver, "enabled_notification_listeners") ?: return null
        val component = ComponentName(context, MediaSessionNotificationListener::class.java)
        // SimpleStringSplitter is an Iterator, not an Iterable/Sequence. Convert the
        // colon-delimited secure setting directly so this compiles on the CI Kotlin toolchain.
        val allowed = enabled.split(':').any { ComponentName.unflattenFromString(it) == component }
        if (!allowed) return null
        return runCatching {
            val manager = context.getSystemService(Context.MEDIA_SESSION_SERVICE) as MediaSessionManager
            val controller = manager.getActiveSessions(component).firstOrNull {
                it.packageName == "com.google.android.apps.youtube.music"
            } ?: return null
            val metadata = controller.metadata ?: return null
            val title = metadata.getString(MediaMetadata.METADATA_KEY_TITLE).orEmpty()
            val artist = metadata.getString(MediaMetadata.METADATA_KEY_ARTIST)
                ?: metadata.getString(MediaMetadata.METADATA_KEY_ALBUM_ARTIST).orEmpty()
            val art = metadata.getBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART)
                ?: metadata.getBitmap(MediaMetadata.METADATA_KEY_ART)
            if (title.isBlank() && artist.isBlank() && art == null) null else TrackDisplay(title, artist, art)
        }.getOrNull()
    }
}
