package id.dudi.liveaudio.overlay

import id.dudi.liveaudio.media.MediaAction

object ButtonAccess {
    const val PREFS_NAME = "button_access"

    fun key(action: MediaAction): String = when (action) {
        MediaAction.PLAY -> "play_enabled"
        MediaAction.PAUSE -> "pause_enabled"
        MediaAction.PREVIOUS -> "previous_enabled"
        MediaAction.NEXT -> "next_enabled"
        MediaAction.STOP -> "stop_enabled"
    }

    fun isEnabled(prefs: android.content.SharedPreferences, action: MediaAction): Boolean =
        prefs.getBoolean(key(action), true)
}
