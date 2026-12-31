package id.dudi.liveaudio

import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.view.Gravity
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import id.dudi.liveaudio.media.ActiveMedia
import id.dudi.liveaudio.media.MediaAction
import id.dudi.liveaudio.overlay.FloatingControlService

class MainActivity : Activity() {
    private lateinit var status: TextView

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

        listOf(
            "Play" to MediaAction.PLAY,
            "Pause" to MediaAction.PAUSE,
            "Previous" to MediaAction.PREVIOUS,
            "Next" to MediaAction.NEXT,
            "Stop" to MediaAction.STOP
        ).forEach { (label, action) ->
            root.addView(Button(this).apply {
                text = label
                setOnClickListener {
                    status.text = "$label: ${ActiveMedia.control(this@MainActivity, action)}"
                }
            })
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
        setContentView(root)
        status.text = "Siap. Buka YouTube Music dan mulai putar musik untuk menguji perintah."
    }
}
