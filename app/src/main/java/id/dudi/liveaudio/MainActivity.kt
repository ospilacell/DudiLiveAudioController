package id.dudi.liveaudio

import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.view.Gravity
import android.widget.Button
import android.widget.CheckBox
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import id.dudi.liveaudio.media.ActiveMedia
import id.dudi.liveaudio.media.MediaAction
import id.dudi.liveaudio.overlay.ButtonAccess
import id.dudi.liveaudio.overlay.FloatingControlService

class MainActivity : Activity() {
    private lateinit var status: TextView
    private val controlButtons = mutableMapOf<MediaAction, Button>()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.TOP
            setPadding(24, 28, 24, 24)
        }
        root.addView(TextView(this).apply {
            text = "Dudi LIVE Audio Controller"
            textSize = 22f
        })
        root.addView(TextView(this).apply {
            text = "Panel pendamping StreamingIn • kontrol tombol media Android"
            textSize = 13f
            setPadding(0, 4, 0, 12)
        })
        root.addView(TextView(this).apply {
            text = "PRIVASI: Aplikasi tidak meminta akses Notification Listener dan tidak membaca notifikasi. Perintah media dikirim melalui Android AudioManager ke pemutar yang sedang aktif. Tidak ada izin INTERNET pada aplikasi."
            textSize = 12f
            setPadding(0, 8, 0, 16)
        })
        status = TextView(this).apply { setPadding(0, 8, 0, 12) }
        root.addView(status)

        val accessPrefs = getSharedPreferences(ButtonAccess.PREFS_NAME, MODE_PRIVATE)
        root.addView(TextView(this).apply {
            text = "Pengaturan hak akses tombol floating"
            textSize = 16f
            setPadding(0, 12, 0, 4)
        })
        root.addView(TextView(this).apply {
            text = "Aktifkan hanya tombol yang ingin digunakan. Perubahan langsung diterapkan pada panel yang sedang tampil."
            textSize = 12f
            setPadding(0, 0, 0, 8)
        })

        listOf(
            "Play" to MediaAction.PLAY,
            "Pause" to MediaAction.PAUSE,
            "Previous" to MediaAction.PREVIOUS,
            "Next" to MediaAction.NEXT,
            "Stop" to MediaAction.STOP
        ).forEach { (label, action) ->
            val checkbox = CheckBox(this).apply {
                text = label
                isChecked = accessPrefs.getBoolean(ButtonAccess.key(action), true)
                setOnCheckedChangeListener { _, checked ->
                    accessPrefs.edit().putBoolean(ButtonAccess.key(action), checked).apply()
                    controlButtons[action]?.isEnabled = checked
                    controlButtons[action]?.alpha = if (checked) 1f else 0.45f
                }
            }
            root.addView(checkbox)
        }

        listOf(
            "Play" to MediaAction.PLAY,
            "Pause" to MediaAction.PAUSE,
            "Previous" to MediaAction.PREVIOUS,
            "Next" to MediaAction.NEXT,
            "Stop" to MediaAction.STOP
        ).forEach { (label, action) ->
            val enabled = accessPrefs.getBoolean(ButtonAccess.key(action), true)
            val button = Button(this).apply {
                text = label
                isEnabled = enabled
                alpha = if (enabled) 1f else 0.45f
                setOnClickListener {
                    status.text = "$label: ${ActiveMedia.control(this@MainActivity, action)}"
                }
            }
            controlButtons[action] = button
            root.addView(button)
        }

        root.addView(Button(this).apply {
            text = "Izinkan tampil di atas aplikasi"
            setOnClickListener {
                startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName")))
            }
        })
        root.addView(Button(this).apply {
            text = "Tampilkan Floating Overlay"
            setOnClickListener {
                if (Settings.canDrawOverlays(this@MainActivity)) {
                    startService(Intent(this@MainActivity, FloatingControlService::class.java))
                    status.text = "Floating overlay dijalankan."
                } else {
                    status.text = "Aktifkan izin overlay terlebih dahulu."
                }
            }
        })
        setContentView(ScrollView(this).apply {
            isFillViewport = true
            addView(root)
        })
        status.text = "Siap. Buka pemutar musik dan mulai putar musik untuk menguji perintah."
    }
}
