package id.dudi.liveaudio.overlay

import android.app.Service
import android.content.Intent
import android.content.SharedPreferences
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
import android.widget.LinearLayout
import android.widget.TextView
import id.dudi.liveaudio.media.ActiveMedia
import id.dudi.liveaudio.media.MediaAction

class FloatingControlService : Service() {
    private lateinit var wm: WindowManager
    private lateinit var lp: WindowManager.LayoutParams
    private var panel: View? = null
    private var panelBackground: GradientDrawable? = null
    private var opacity = 235
    private val prefs by lazy { getSharedPreferences("floating_overlay", MODE_PRIVATE) }
    private val buttonPrefs by lazy { getSharedPreferences(ButtonAccess.PREFS_NAME, MODE_PRIVATE) }
    private val controlButtons = mutableMapOf<MediaAction, Button>()

    private val buttonAccessListener = SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
        if (key in MediaAction.entries.map(ButtonAccess::key)) refreshButtonStates()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        if (!Settings.canDrawOverlays(this)) {
            stopSelf()
            return
        }
        wm = getSystemService(WINDOW_SERVICE) as WindowManager
        opacity = prefs.getInt("opacity", 235).coerceIn(100, 245)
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
            text = "Dudi Audio  ⋮  (geser)"
            setTextColor(Color.WHITE)
            textSize = 13f
            setPadding(8, 8, 8, 10)
        }
        head.setOnTouchListener(Drag())
        box.addView(head)

        val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        listOf(
            "▶" to MediaAction.PLAY,
            "Ⅱ" to MediaAction.PAUSE,
            "⏮" to MediaAction.PREVIOUS,
            "⏭" to MediaAction.NEXT,
            "■" to MediaAction.STOP
        ).forEach { (label, action) ->
            val enabled = ButtonAccess.isEnabled(buttonPrefs, action)
            val button = Button(this@FloatingControlService).apply {
                text = label
                textSize = 12f
                minWidth = 40
                setPadding(1, 0, 1, 0)
                isEnabled = enabled
                alpha = if (enabled) 1f else 0.45f
                setOnClickListener {
                    if (ButtonAccess.isEnabled(buttonPrefs, action)) {
                        ActiveMedia.control(this@FloatingControlService, action)
                    }
                }
            }
            controlButtons[action] = button
            row.addView(button)
        }
        box.addView(row)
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
        buttonPrefs.registerOnSharedPreferenceChangeListener(buttonAccessListener)
    }

    private fun refreshButtonStates() {
        controlButtons.forEach { (action, button) ->
            val enabled = ButtonAccess.isEnabled(buttonPrefs, action)
            button.isEnabled = enabled
            button.alpha = if (enabled) 1f else 0.45f
        }
    }

    override fun onDestroy() {
        buttonPrefs.unregisterOnSharedPreferenceChangeListener(buttonAccessListener)
        controlButtons.clear()
        panel?.let { runCatching { wm.removeView(it) } }
        panel = null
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
                MotionEvent.ACTION_UP -> {
                    prefs.edit().putInt("x", lp.x).putInt("y", lp.y).apply()
                    return true
                }
            }
            return true
        }
    }
}
