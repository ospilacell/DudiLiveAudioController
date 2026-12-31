package id.dudi.liveaudio.media

import android.content.Context
import android.media.AudioManager
import android.view.KeyEvent

enum class MediaAction { PLAY, PAUSE, NEXT, PREVIOUS, STOP }
sealed class MediaResult {
    data object Sent : MediaResult()
    data class Failed(val message: String) : MediaResult()
}

/**
 * Sends standard Android media-button events.
 * This avoids Notification Listener access and does not read notifications.
 * Android routes the event to the current media-button receiver/session.
 */
object ActiveMedia {
    fun control(context: Context, action: MediaAction): MediaResult {
        val keyCode = when (action) {
            MediaAction.PLAY -> KeyEvent.KEYCODE_MEDIA_PLAY
            MediaAction.PAUSE -> KeyEvent.KEYCODE_MEDIA_PAUSE
            MediaAction.NEXT -> KeyEvent.KEYCODE_MEDIA_NEXT
            MediaAction.PREVIOUS -> KeyEvent.KEYCODE_MEDIA_PREVIOUS
            MediaAction.STOP -> KeyEvent.KEYCODE_MEDIA_STOP
        }
        return runCatching {
            val audio = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
            val downTime = android.os.SystemClock.uptimeMillis()
            audio.dispatchMediaKeyEvent(KeyEvent(downTime, downTime, KeyEvent.ACTION_DOWN, keyCode, 0))
            audio.dispatchMediaKeyEvent(KeyEvent(android.os.SystemClock.uptimeMillis(), downTime, KeyEvent.ACTION_UP, keyCode, 0))
            MediaResult.Sent
        }.getOrElse { MediaResult.Failed(it.message ?: "Media command failed") }
    }
}
