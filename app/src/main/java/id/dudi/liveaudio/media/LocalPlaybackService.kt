package id.dudi.liveaudio.media

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.media.MediaPlayer
import android.media.MediaMetadata
import android.media.session.MediaSession
import android.media.session.PlaybackState
import android.net.Uri
import android.os.Build
import android.os.IBinder
import id.dudi.liveaudio.MainActivity

/**
 * Foreground playback owner. Keeps local audio alive while the Activity is backgrounded.
 * Exposes Android MediaSession metadata and transport controls for system media surfaces.
 */
class LocalPlaybackService : Service() {
    private var player: MediaPlayer? = null
    private var uris: ArrayList<String> = arrayListOf()
    private var titles: ArrayList<String> = arrayListOf()
    private var index = 0
    // A pause request may arrive while MediaPlayer is still preparing asynchronously.
    private var pauseWhenPrepared = false
    private lateinit var mediaSession: MediaSession

    override fun onCreate() {
        super.onCreate()
        createChannel()
        mediaSession = MediaSession(this, "DudiLiveAudioController").apply {
            setCallback(object : MediaSession.Callback() {
                override fun onPlay() { pauseWhenPrepared = false; player?.let { runCatching { if (!it.isPlaying) it.start() } }; updatePlaybackState(PlaybackState.STATE_PLAYING); refreshNotification("Memutar") }
                override fun onPause() { pauseWhenPrepared = true; player?.takeIf { it.isPlaying }?.pause(); updatePlaybackState(PlaybackState.STATE_PAUSED); refreshNotification("Dijeda") }
                override fun onSkipToNext() { if (index < uris.lastIndex) { index++; playIndex() } }
                override fun onSkipToPrevious() { if (index > 0) { index--; playIndex() } }
                override fun onStop() { stopPlayback(); updatePlaybackState(PlaybackState.STATE_STOPPED); stopForeground(STOP_FOREGROUND_REMOVE); stopSelf() }
            })
            isActive = true
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val action = intent?.action
        // Overlay buttons can be tapped before a local playlist has started. Do not
        // leave an empty foreground service/notification running for those commands.
        if (action != ACTION_PLAY_LIST && action != ACTION_STOP && action != ACTION_ENQUEUE_TRACK && player == null) {
            stopSelf(startId)
            return START_NOT_STICKY
        }
        if (intent != null && action != ACTION_PLAY_LIST) {
            startForeground(NOTIFICATION_ID, notification("Menghubungkan kontrol audio"))
        }
        when (intent?.action) {
            ACTION_PLAY_LIST -> {
                uris = intent.getStringArrayListExtra(EXTRA_URIS) ?: arrayListOf()
                titles = intent.getStringArrayListExtra(EXTRA_TITLES) ?: arrayListOf()
                index = intent.getIntExtra(EXTRA_INDEX, 0).coerceAtLeast(0)
                pauseWhenPrepared = false
                startForeground(NOTIFICATION_ID, notification("Menyiapkan audio"))
                playIndex()
            }
            ACTION_ENQUEUE_TRACK -> {
                val uri = intent.getStringExtra(EXTRA_TRACK_URI)
                val title = intent.getStringExtra(EXTRA_TRACK_TITLE)
                if (!uri.isNullOrBlank()) {
                    val requestedTitle = title?.takeIf { it.isNotBlank() } ?: "Audio"
                    val existingIndex = uris.indexOf(uri)
                    when {
                        player == null -> {
                            if (existingIndex < 0) {
                                uris.add(uri)
                                titles.add(requestedTitle)
                            }
                            index = existingIndex.takeIf { it >= 0 } ?: uris.lastIndex
                            pauseWhenPrepared = false
                            startForeground(NOTIFICATION_ID, notification("Menyiapkan permintaan lagu"))
                            playIndex()
                        }
                        existingIndex == index -> refreshNotification("Lagu sudah sedang diputar")
                        else -> {
                            if (existingIndex >= 0) {
                                uris.removeAt(existingIndex)
                                if (existingIndex < index) index--
                                titles.removeAt(existingIndex)
                            }
                            val insertAt = (index + 1).coerceAtMost(uris.size)
                            uris.add(insertAt, uri)
                            titles.add(insertAt, requestedTitle)
                            refreshNotification("Permintaan ditambahkan setelah lagu ini")
                        }
                    }
                }
            }
            ACTION_PAUSE -> { pauseWhenPrepared = true; player?.takeIf { it.isPlaying }?.pause(); updatePlaybackState(PlaybackState.STATE_PAUSED); refreshNotification("Dijeda") }
            ACTION_RESUME -> { pauseWhenPrepared = false; player?.let { runCatching { if (!it.isPlaying) it.start() } }; updatePlaybackState(PlaybackState.STATE_PLAYING); refreshNotification("Memutar") }
            ACTION_NEXT -> { if (index < uris.lastIndex) { index++; playIndex() } }
            ACTION_PREVIOUS -> { if (index > 0) { index--; playIndex() } }
            ACTION_STOP -> { stopPlayback(); updatePlaybackState(PlaybackState.STATE_STOPPED); stopForeground(STOP_FOREGROUND_REMOVE); stopSelf() }
        }
        return START_NOT_STICKY
    }

    private fun playIndex() {
        if (index !in uris.indices) { stopPlayback(); stopForeground(STOP_FOREGROUND_REMOVE); stopSelf(); return }
        stopPlayback()
        val mp = MediaPlayer()
        player = mp
        mp.setOnPreparedListener {
            if (player !== mp) return@setOnPreparedListener
            if (!pauseWhenPrepared) it.start()
            val title = titles.getOrNull(index) ?: "Audio"
            mediaSession.setMetadata(MediaMetadata.Builder()
                .putString(MediaMetadata.METADATA_KEY_TITLE, title)
                .putString(MediaMetadata.METADATA_KEY_ARTIST, "Playlist lokal")
                .build())
            val state = if (pauseWhenPrepared) PlaybackState.STATE_PAUSED else PlaybackState.STATE_PLAYING
            updatePlaybackState(state)
            getSystemService(NotificationManager::class.java).notify(NOTIFICATION_ID, notification("${if (pauseWhenPrepared) "Dijeda" else "Memutar"}: $title"))
        }
        mp.setOnCompletionListener {
            if (player !== mp) return@setOnCompletionListener
            if (index < uris.lastIndex) { index++; playIndex() }
            else { stopPlayback(); updatePlaybackState(PlaybackState.STATE_STOPPED); stopForeground(STOP_FOREGROUND_REMOVE); stopSelf() }
        }
        mp.setOnErrorListener { source, _, _ ->
            if (player === source) advanceAfterFailure(source)
            true
        }
        try {
            mp.setDataSource(this, Uri.parse(uris[index]))
            mp.prepareAsync()
        } catch (_: Exception) {
            if (player === mp) advanceAfterFailure(mp)
        }
    }

    /**
     * Skip a track that cannot be opened or decoded instead of abandoning the
     * rest of the user's playlist. Stop cleanly when the failed item was last.
     */
    private fun advanceAfterFailure(failedPlayer: MediaPlayer) {
        if (player !== failedPlayer) return
        stopPlayback()
        if (index < uris.lastIndex) {
            index++
            playIndex()
        } else {
            updatePlaybackState(PlaybackState.STATE_ERROR)
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf()
        }
    }

    private fun stopPlayback() {
        player?.let { runCatching { it.stop() }; it.release() }
        player = null
    }

    private fun refreshNotification(stateText: String) {
        if (player != null) getSystemService(NotificationManager::class.java).notify(NOTIFICATION_ID, notification("$stateText: ${titles.getOrNull(index) ?: "Audio"}"))
    }

    private fun updatePlaybackState(state: Int) {
        if (!::mediaSession.isInitialized) return
        val actions = PlaybackState.ACTION_PLAY or PlaybackState.ACTION_PAUSE or PlaybackState.ACTION_SKIP_TO_NEXT or PlaybackState.ACTION_SKIP_TO_PREVIOUS or PlaybackState.ACTION_STOP
        mediaSession.setPlaybackState(PlaybackState.Builder().setActions(actions).setState(state, player?.currentPosition?.toLong() ?: 0L, if (state == PlaybackState.STATE_PLAYING) 1f else 0f).build())
    }

    private fun notification(text: String): Notification {
        val open = PendingIntent.getActivity(this, 1, Intent(this, MainActivity::class.java), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        return Notification.Builder(this, CHANNEL_ID)
            .setStyle(Notification.MediaStyle().setMediaSession(mediaSession.sessionToken).setShowActionsInCompactView(0, 1, 2))
            .setSmallIcon(android.R.drawable.ic_media_play)
            .setContentTitle("Dudi LIVE Audio Controller")
            .setContentText(text)
            .setContentIntent(open)
            .addAction(android.R.drawable.ic_media_previous, "Sebelumnya", commandPendingIntent(ACTION_PREVIOUS, 2))
            .addAction(android.R.drawable.ic_media_pause, "Jeda", commandPendingIntent(ACTION_PAUSE, 3))
            .addAction(android.R.drawable.ic_media_next, "Berikutnya", commandPendingIntent(ACTION_NEXT, 4))
            .setOngoing(true)
            .build()
    }

    private fun commandPendingIntent(action: String, requestCode: Int): PendingIntent {
        val command = Intent(this, LocalPlaybackService::class.java).setAction(action)
        return PendingIntent.getService(this, requestCode, command, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
    }

    private fun createChannel() {
        if (Build.VERSION.SDK_INT >= 26) {
            getSystemService(NotificationManager::class.java).createNotificationChannel(
                NotificationChannel(CHANNEL_ID, "Pemutaran audio", NotificationManager.IMPORTANCE_LOW)
            )
        }
    }

    override fun onDestroy() { stopPlayback(); if (::mediaSession.isInitialized) { mediaSession.isActive = false; mediaSession.release() }; super.onDestroy() }
    override fun onBind(intent: Intent?): IBinder? = null

    companion object {
        const val ACTION_PLAY_LIST = "id.dudi.liveaudio.PLAY_LIST"
        const val ACTION_ENQUEUE_TRACK = "id.dudi.liveaudio.ENQUEUE_TRACK"
        const val ACTION_PAUSE = "id.dudi.liveaudio.PAUSE"
        const val ACTION_RESUME = "id.dudi.liveaudio.RESUME"
        const val ACTION_NEXT = "id.dudi.liveaudio.NEXT"
        const val ACTION_PREVIOUS = "id.dudi.liveaudio.PREVIOUS"
        const val ACTION_STOP = "id.dudi.liveaudio.STOP"
        const val EXTRA_URIS = "uris"
        const val EXTRA_TITLES = "titles"
        const val EXTRA_INDEX = "index"
        const val EXTRA_TRACK_URI = "track_uri"
        const val EXTRA_TRACK_TITLE = "track_title"
        private const val CHANNEL_ID = "local_audio_playback"
        private const val NOTIFICATION_ID = 7102
    }
}
