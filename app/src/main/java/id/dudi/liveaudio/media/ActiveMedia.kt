package id.dudi.liveaudio.media

import android.content.ComponentName
import android.content.Context
import android.media.session.MediaController
import android.media.session.MediaSessionManager
import android.provider.Settings
import android.content.Intent
import android.text.TextUtils

object ActiveMedia {
    fun hasNotificationAccess(context: Context): Boolean {
        val enabled = Settings.Secure.getString(
            context.contentResolver, "enabled_notification_listeners"
        ) ?: return false
        val expected = ComponentName(context, MediaNotificationListener::class.java)
        return TextUtils.SimpleStringSplitter(':').run {
            setString(enabled)
            asSequence().any { ComponentName.unflattenFromString(it) == expected }
        }
    }

    fun openNotificationAccessSettings(context: Context) {
        context.startActivity(
            Intent("android.settings.ACTION_NOTIFICATION_LISTENER_SETTINGS")
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        )
    }

    fun control(context: Context, action: String): Boolean {
        if (!hasNotificationAccess(context)) {
            openNotificationAccessSettings(context)
            return false
        }
        val manager = context.getSystemService(Context.MEDIA_SESSION_SERVICE) as MediaSessionManager
        val listener = ComponentName(context, MediaNotificationListener::class.java)
        val sessions = try { manager.getActiveSessions(listener) } catch (_: SecurityException) { emptyList() }
        val controller = sessions.firstOrNull { it.playbackState?.state in setOf(
            android.media.session.PlaybackState.STATE_PLAYING,
            android.media.session.PlaybackState.STATE_PAUSED,
            android.media.session.PlaybackState.STATE_BUFFERING,
            android.media.session.PlaybackState.STATE_CONNECTING
        ) } ?: sessions.firstOrNull() ?: return false
        val controls = controller.transportControls
        when (action) {
            MediaAction.PLAY -> controls.play()
            MediaAction.PAUSE -> controls.pause()
            MediaAction.PREVIOUS -> controls.skipToPrevious()
            MediaAction.NEXT -> controls.skipToNext()
            MediaAction.STOP -> controls.stop()
            else -> return false
        }
        return true
    }
}
