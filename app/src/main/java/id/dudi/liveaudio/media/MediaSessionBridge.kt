package id.dudi.liveaudio.media

import android.content.ComponentName
import android.content.Context
import android.media.session.MediaSessionManager
import android.provider.Settings

enum class MediaAction { PLAY, PAUSE, NEXT, PREVIOUS, STOP }
sealed class MediaResult {
    data object Sent : MediaResult()
    data class Failed(val message: String) : MediaResult()
}

/**
 * Sends transport commands to YouTube Music's active Android MediaSession.
 * The user must enable this app as a notification listener in Android settings;
 * this grants access to active media sessions, not permission to read notification text.
 */
object ActiveMedia {
    private const val YOUTUBE_MUSIC_PACKAGE = "com.google.android.apps.youtube.music"

    fun control(context: Context, action: MediaAction): MediaResult {
        val component = ComponentName(context, MediaSessionNotificationListener::class.java)
        val enabled = Settings.Secure.getString(
            context.contentResolver,
            "enabled_notification_listeners"
        ).orEmpty().split(':').any { ComponentName.unflattenFromString(it) == component }

        if (!enabled) {
            return MediaResult.Failed("Aktifkan akses media Dudi Audio di Pengaturan Akses Notifikasi Android.")
        }

        return runCatching {
            val manager = context.getSystemService(Context.MEDIA_SESSION_SERVICE) as MediaSessionManager
            val controller = manager.getActiveSessions(component).firstOrNull {
                it.packageName == YOUTUBE_MUSIC_PACKAGE
            } ?: return MediaResult.Failed("Sesi YouTube Music belum aktif. Putar lagu atau playlist terlebih dahulu.")

            when (action) {
                MediaAction.PLAY -> controller.transportControls.play()
                MediaAction.PAUSE -> controller.transportControls.pause()
                MediaAction.NEXT -> controller.transportControls.skipToNext()
                MediaAction.PREVIOUS -> controller.transportControls.skipToPrevious()
                MediaAction.STOP -> controller.transportControls.stop()
            }
            MediaResult.Sent
        }.getOrElse {
            MediaResult.Failed(it.message ?: "Perintah ke sesi YouTube Music gagal.")
        }
    }
}
