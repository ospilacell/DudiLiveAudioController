package id.dudi.liveaudio.media

import android.content.ComponentName
import android.content.Context
import android.media.MediaMetadata
import android.media.session.MediaSessionManager
import android.provider.Settings

data class TrackDisplay(val title: String, val artist: String, val artwork: android.graphics.Bitmap?)

object MediaSessionArtwork {
    private const val YOUTUBE_MUSIC_PACKAGE = "com.google.android.apps.youtube.music"

    fun current(context: Context): TrackDisplay? {
        val enabled = Settings.Secure.getString(
            context.contentResolver,
            "enabled_notification_listeners"
        ) ?: return null
        val listener = ComponentName(context, MediaSessionNotificationListener::class.java)
        val accessGranted = enabled.split(':').any {
            ComponentName.unflattenFromString(it) == listener
        }
        if (!accessGranted) return null

        return runCatching {
            val manager = context.getSystemService(Context.MEDIA_SESSION_SERVICE) as MediaSessionManager
            val controller = manager.getActiveSessions(listener).firstOrNull {
                it.packageName == YOUTUBE_MUSIC_PACKAGE
            } ?: return null
            val metadata = controller.metadata ?: return null

            val title = metadata.getString(MediaMetadata.METADATA_KEY_DISPLAY_TITLE)
                ?.takeIf { it.isNotBlank() }
                ?: metadata.getString(MediaMetadata.METADATA_KEY_TITLE).orEmpty()
            val artist = metadata.getString(MediaMetadata.METADATA_KEY_ARTIST)
                ?.takeIf { it.isNotBlank() }
                ?: metadata.getString(MediaMetadata.METADATA_KEY_ALBUM_ARTIST)
                    ?.takeIf { it.isNotBlank() }
                ?: metadata.getString(MediaMetadata.METADATA_KEY_DISPLAY_SUBTITLE).orEmpty()

            // A broken/oversized artwork parcel must not discard valid title and artist metadata.
            // Media apps use different standard keys for the same cover image.
            val artwork = runCatching {
                metadata.getBitmap(MediaMetadata.METADATA_KEY_DISPLAY_ICON)
                    ?: metadata.getBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART)
                    ?: metadata.getBitmap(MediaMetadata.METADATA_KEY_ART)
            }.getOrNull()

            if (title.isBlank() && artist.isBlank() && artwork == null) {
                null
            } else {
                TrackDisplay(title, artist, artwork)
            }
        }.getOrNull()
    }
}
