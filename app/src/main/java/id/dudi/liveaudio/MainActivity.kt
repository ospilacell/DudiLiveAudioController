package id.dudi.liveaudio

import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.media.MediaPlayer
import android.provider.OpenableColumns
import android.os.Bundle
import android.provider.Settings
import android.view.Gravity
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.ScrollView
import id.dudi.liveaudio.media.ActiveMedia
import id.dudi.liveaudio.media.MediaAction
import id.dudi.liveaudio.overlay.FloatingControlService
import id.dudi.liveaudio.playlist.AudioTrack
import id.dudi.liveaudio.playlist.PlaylistQueue
import id.dudi.liveaudio.playlist.PlaylistStore

class MainActivity : Activity() {
    private lateinit var status: TextView
    private lateinit var playlistStatus: TextView
    private lateinit var playlistStore: PlaylistStore
    private lateinit var playlistQueue: PlaylistQueue
    private var localPlayer: MediaPlayer? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        playlistStore = PlaylistStore(this)
        playlistQueue = PlaylistQueue(playlistStore.load())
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
        root.addView(Button(this).apply {
            text = "Impor audio dari perangkat"
            setOnClickListener {
                val intent = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
                    addCategory(Intent.CATEGORY_OPENABLE)
                    type = "audio/*"
                    putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true)
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION)
                }
                startActivityForResult(intent, REQUEST_IMPORT_AUDIO)
            }
        })
        playlistStatus = TextView(this).apply { setPadding(0, 8, 0, 12) }
        root.addView(playlistStatus)
        root.addView(Button(this).apply {
            text = "Putar lagu terpilih"
            setOnClickListener { playCurrentTrack() }
        })
        root.addView(Button(this).apply {
            text = "Lagu sebelumnya"
            setOnClickListener {
                if (playlistQueue.previous() != null) playCurrentTrack()
            }
        })
        root.addView(Button(this).apply {
            text = "Lagu berikutnya"
            setOnClickListener { playNextTrack() }
        })
        root.addView(Button(this).apply {
            text = "Jeda / Lanjutkan"
            setOnClickListener {
                localPlayer?.let { player ->
                    if (player.isPlaying) player.pause() else runCatching { player.start() }
                }
            }
        })
        root.addView(Button(this).apply {
            text = "Kosongkan playlist"
            setOnClickListener {
                playlistQueue.clear()
                playlistStore.save(emptyList())
                refreshPlaylistStatus()
                status.text = "Playlist dikosongkan."
            }
        })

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
        setContentView(ScrollView(this).apply {
            isFillViewport = true
            addView(root)
        })
        status.text = "Siap. Impor audio yang tersedia di perangkat untuk menyiapkan playlist lokal."
        refreshPlaylistStatus()
    }

    private fun playCurrentTrack() {
        val track = playlistQueue.current()
        if (track == null) { status.text = "Playlist masih kosong."; return }
        runCatching { localPlayer?.release(); localPlayer = null }
        val player = MediaPlayer()
        localPlayer = player
        player.setOnPreparedListener { it.start(); status.text = "Memutar: ${track.title}" }
        player.setOnCompletionListener { playNextTrack() }
        player.setOnErrorListener { _, what, extra ->
            status.text = "Gagal memutar audio ($what/$extra). Periksa format dan izin file."
            true
        }
        try {
            player.setDataSource(this, Uri.parse(track.uri))
            player.prepareAsync()
            status.text = "Menyiapkan: ${track.title}"
        } catch (error: Exception) {
            player.release()
            localPlayer = null
            status.text = "Tidak bisa membuka audio: ${error.localizedMessage ?: "URI tidak tersedia"}"
        }
    }

    private fun playNextTrack() {
        if (playlistQueue.next() == null) { status.text = "Playlist selesai."; return }
        playCurrentTrack()
    }

    override fun onDestroy() {
        localPlayer?.release()
        localPlayer = null
        super.onDestroy()
    }

    @Deprecated("Uses the platform document picker for broad Android compatibility")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode != REQUEST_IMPORT_AUDIO || resultCode != RESULT_OK || data == null) return
        val resolver = contentResolver
        val selected = mutableListOf<Uri>()
        data.clipData?.let { clip ->
            for (index in 0 until clip.itemCount) selected.add(clip.getItemAt(index).uri)
        } ?: data.data?.let(selected::add)
        val imported = selected.mapNotNull { uri ->
            runCatching {
                val flags = data.flags and (Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION)
                if (flags != 0) resolver.takePersistableUriPermission(uri, flags and Intent.FLAG_GRANT_READ_URI_PERMISSION)
                val title = resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
                    if (cursor.moveToFirst()) cursor.getString(0) else null
                } ?: uri.lastPathSegment ?: "Audio"
                AudioTrack(uri.toString(), title, uri.toString())
            }.getOrNull()
        }
        val accepted = playlistQueue.addBatch(imported, 20)
        playlistStore.save(playlistQueue.snapshot())
        status.text = "$accepted audio ditambahkan. Maksimal 20 audio per impor."
        refreshPlaylistStatus()
    }

    private fun refreshPlaylistStatus() {
        val tracks = playlistQueue.snapshot()
        playlistStatus.text = buildString {
            append("Playlist lokal: ${tracks.size} lagu\n")
            tracks.forEachIndexed { index, track -> append("${index + 1}. ${track.title}\n") }
            if (tracks.isEmpty()) append("Belum ada audio. Pilih file audio dari penyimpanan perangkat.")
        }
    }

    companion object {
        private const val REQUEST_IMPORT_AUDIO = 4102
    }
}
