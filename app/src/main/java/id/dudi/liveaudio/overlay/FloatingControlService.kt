package id.dudi.liveaudio.overlay

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.IBinder
import android.provider.Settings
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.Button
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import id.dudi.liveaudio.MainActivity
import id.dudi.liveaudio.media.ActiveMedia
import id.dudi.liveaudio.media.MediaAction
import id.dudi.liveaudio.media.MediaResult
import id.dudi.liveaudio.media.MediaSessionArtwork

class FloatingControlService : Service() {
    private lateinit var wm: WindowManager
    private lateinit var lp: WindowManager.LayoutParams
    private var panel: View? = null
    private var panelBackground: GradientDrawable? = null
    private var opacity = 235
    private var panelWidth = 0
    private var panelHeight = 0
    private val artworkView by lazy { ImageView(this) }
    private val trackText by lazy { TextView(this) }
    private val artistText by lazy { TextView(this) }
    private val mainHandler = android.os.Handler(android.os.Looper.getMainLooper())
    private var artworkThread: android.os.HandlerThread? = null
    private var artworkHandler: android.os.Handler? = null
    private val artworkRefresh = object : Runnable {
        override fun run() {
            // Binder/session metadata lookup runs off the UI thread to avoid jank on lower-RAM phones.
            val track = MediaSessionArtwork.current(this@FloatingControlService)
            mainHandler.post {
                if (panel == null) return@post
                if (track != null) {
                    trackText.text = track.title.ifBlank { "YouTube Music" }
                    artistText.text = track.artist
                    artworkView.setImageBitmap(track.artwork)
                    artworkView.visibility = if (track.artwork == null) View.GONE else View.VISIBLE
                } else {
                    trackText.text = "Buka YouTube Music untuk menampilkan lagu"
                    artistText.text = "Aktifkan akses notifikasi media bila diminta"
                    artworkView.setImageDrawable(null)
                    artworkView.visibility = View.GONE
                }
            }
            artworkHandler?.postDelayed(this, 2000)
        }
    }
    private val prefs by lazy { getSharedPreferences("floating_overlay", MODE_PRIVATE) }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        if (!Settings.canDrawOverlays(this)) {
            stopSelf()
            return
        }
        createNotificationChannel()
        val notification = buildNotification()
        if (Build.VERSION.SDK_INT >= 34) {
            startForeground(
                NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
            )
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }

        artworkThread = android.os.HandlerThread("DudiMediaMetadata").apply { start() }
        artworkHandler = android.os.Handler(artworkThread!!.looper)

        wm = getSystemService(WINDOW_SERVICE) as WindowManager
        opacity = prefs.getInt("opacity", 235).coerceIn(100, 245)
        panelWidth = prefs.getInt("panel_width", 0).coerceAtLeast(0)
        panelHeight = prefs.getInt("panel_height", 0).coerceAtLeast(0)
        lp = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            if (Build.VERSION.SDK_INT >= 26) WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY else @Suppress("DEPRECATION") WindowManager.LayoutParams.TYPE_PHONE,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = prefs.getInt("x", 18)
            y = prefs.getInt("y", 180)
        }

        if (panelWidth > 0 && panelHeight > 0) {
            lp.width = panelWidth
            lp.height = panelHeight
        }

        val bg = GradientDrawable().apply {
            setColor(Color.argb(opacity, 25, 28, 36))
            cornerRadius = 22f
            setStroke(1, Color.GRAY)
        }
        panelBackground = bg
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(10, 8, 10, 8)
            background = bg
        }
        val head = TextView(this).apply {
            text = "Dudi Audio  ⋮  (tekan & geser)"
            setTextColor(Color.WHITE)
            textSize = 13f
            setPadding(12, 14, 12, 16)
            minHeight = 52
            gravity = Gravity.CENTER_VERTICAL
        }
        head.setOnTouchListener(Drag())
        box.addView(head)

        // Large square artwork is the visual focus of the floating player.
        // The bitmap is supplied by YouTube Music's active Android media session metadata.
        artworkView.layoutParams = LinearLayout.LayoutParams(184, 184).apply {
            gravity = Gravity.CENTER_HORIZONTAL
            bottomMargin = 8
        }
        artworkView.scaleType = ImageView.ScaleType.CENTER_CROP
        artworkView.adjustViewBounds = false
        artworkView.setBackgroundColor(Color.rgb(42, 45, 54))
        artworkView.contentDescription = "Cover lagu yang sedang diputar"
        artworkView.visibility = View.GONE
        box.addView(artworkView)
        trackText.apply {
            text = "Menunggu metadata YouTube Music"
            setTextColor(Color.WHITE)
            textSize = 13f
            gravity = Gravity.CENTER
            maxLines = 1
        }
        box.addView(trackText)
        artistText.apply {
            setTextColor(Color.LTGRAY)
            textSize = 11f
            gravity = Gravity.CENTER
            maxLines = 1
        }
        box.addView(artistText)
        artworkHandler?.post(artworkRefresh)

        val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        listOf(
            "▶" to MediaAction.PLAY,
            "Ⅱ" to MediaAction.PAUSE,
            "⏮" to MediaAction.PREVIOUS,
            "⏭" to MediaAction.NEXT,
            "■" to MediaAction.STOP
        ).forEach { (label, action) ->
            row.addView(Button(this@FloatingControlService).apply {
                text = label
                textSize = 12f
                minWidth = 40
                setPadding(1, 0, 1, 0)
                setOnClickListener {
                    // Control the currently active Android media session (e.g. YouTube Music),
                    // not the app's separate local-file MediaPlayer.
                    when (val result = ActiveMedia.control(this@FloatingControlService, action)) {
                        is id.dudi.liveaudio.media.MediaResult.Failed -> android.widget.Toast.makeText(
                            this@FloatingControlService, result.message, android.widget.Toast.LENGTH_SHORT
                        ).show()
                        MediaResult.Sent -> Unit
                    }
                }
            })
        }
        box.addView(row)
        box.addView(LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            addView(Button(this@FloatingControlService).apply {
                text = "A−"
                contentDescription = "Perkecil panel"
                setOnClickListener { changePanelScale(-0.1f) }
            }, LinearLayout.LayoutParams(0, WindowManager.LayoutParams.WRAP_CONTENT, 1f))
            addView(Button(this@FloatingControlService).apply {
                text = "A+"
                contentDescription = "Perbesar panel"
                setOnClickListener { changePanelScale(0.1f) }
            }, LinearLayout.LayoutParams(0, WindowManager.LayoutParams.WRAP_CONTENT, 1f))
        })
        box.addView(Button(this).apply {
            text = "Transparansi"
            textSize = 11f
            setOnClickListener {
                opacity = when (opacity) { in 220..255 -> 175; in 150..219 -> 115; else -> 235 }
                panelBackground?.setColor(Color.argb(opacity, 25, 28, 36))
                prefs.edit().putInt("opacity", opacity).apply()
            }
        })
        box.addView(TextView(this).apply {
            text = "Tutup overlay"
            setTextColor(Color.LTGRAY)
            gravity = Gravity.CENTER
            setPadding(8, 8, 8, 4)
            setOnClickListener { stopSelf() }
        })
        panel = box
        wm.addView(box, lp)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int = START_STICKY

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= 26) {
            getSystemService(NotificationManager::class.java).createNotificationChannel(
                NotificationChannel(CHANNEL_ID, "Kontrol overlay", NotificationManager.IMPORTANCE_LOW)
            )
        }
    }

    private fun buildNotification(): Notification {
        val openApp = PendingIntent.getActivity(
            this,
            7103,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        return Notification.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_media_play)
            .setContentTitle("Dudi LIVE Audio Controller")
            .setContentText("Floating overlay aktif di atas aplikasi LIVE")
            .setContentIntent(openApp)
            .setCategory(Notification.CATEGORY_SERVICE)
            .setOngoing(true)
            .build()
    }

    private fun changePanelScale(delta: Float) {
        val current = panel ?: return
        val currentWidth = if (lp.width > 0) lp.width else current.width
        val currentHeight = if (lp.height > 0) lp.height else current.height
        if (currentWidth <= 0 || currentHeight <= 0) return
        val factor = 1f + delta
        lp.width = (currentWidth * factor).toInt().coerceIn(220, 720)
        lp.height = (currentHeight * factor).toInt().coerceIn(120, 900)
        wm.updateViewLayout(current, lp)
        panelWidth = lp.width
        panelHeight = lp.height
        prefs.edit().putInt("panel_width", panelWidth).putInt("panel_height", panelHeight).apply()
    }

    override fun onDestroy() {
        artworkHandler?.removeCallbacks(artworkRefresh)
        artworkThread?.quitSafely()
        panel?.let { runCatching { wm.removeView(it) } }
        panel = null
        if (Build.VERSION.SDK_INT >= 24) stopForeground(STOP_FOREGROUND_REMOVE) else @Suppress("DEPRECATION") stopForeground(true)
        super.onDestroy()
    }

    private inner class Drag : View.OnTouchListener {
        private var startX = 0
        private var startY = 0
        private var rawX = 0f
        private var rawY = 0f

        override fun onTouch(v: View, event: MotionEvent): Boolean {
            when (event.action) {
                MotionEvent.ACTION_DOWN -> {
                    startX = lp.x
                    startY = lp.y
                    rawX = event.rawX
                    rawY = event.rawY
                    return true
                }
                MotionEvent.ACTION_MOVE -> {
                    lp.x = startX + (event.rawX - rawX).toInt()
                    lp.y = startY + (event.rawY - rawY).toInt()
                    panel?.let { wm.updateViewLayout(it, lp) }
                    return true
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    prefs.edit().putInt("x", lp.x).putInt("y", lp.y).apply()
                    return true
                }
            }
            return true
        }
    }

    companion object {
        private const val CHANNEL_ID = "floating_overlay_controls"
        private const val NOTIFICATION_ID = 7103
    }
}
