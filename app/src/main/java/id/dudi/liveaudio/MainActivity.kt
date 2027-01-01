package id.dudi.liveaudio

import android.Manifest
import android.app.Activity
import android.content.pm.PackageManager
import android.content.Intent
import android.net.Uri
import android.provider.OpenableColumns
import android.os.Bundle
import android.provider.Settings
import android.view.Gravity
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.ScrollView
import android.media.projection.MediaProjectionManager
import id.dudi.liveaudio.capture.LiveCommentCaptureService
import id.dudi.liveaudio.media.ActiveMedia
import id.dudi.liveaudio.media.MediaAction
import id.dudi.liveaudio.media.LocalPlaybackService
import id.dudi.liveaudio.commands.SongRequestInbox
import id.dudi.liveaudio.commands.SongRequestResult
import id.dudi.liveaudio.overlay.FloatingControlService
import id.dudi.liveaudio.playlist.AudioTrack
import id.dudi.liveaudio.playlist.PlaylistQueue
import id.dudi.liveaudio.playlist.PlaylistStore

class MainActivity : Activity() {
    private lateinit var status: TextView
    private lateinit var playlistStatus: TextView
    private lateinit var playlistStore: PlaylistStore
    private lateinit var playlistQueue: PlaylistQueue
    private lateinit var playlistItemsContainer: LinearLayout
    private val songRequestInbox = SongRequestInbox()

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
            text = "Kontrol YouTube Music memakai Android MediaSession. Aktifkan akses media Dudi Audio pada Pengaturan Akses Notifikasi agar aplikasi dapat membaca judul, artis, cover, dan mengirim kontrol ke sesi YouTube Music. Isi notifikasi lain tidak dibaca. Tidak ada izin INTERNET."
            textSize = 12f
            setPadding(0, 8, 0, 16)
        })
        status = TextView(this).apply { setPadding(0, 8, 0, 12) }
        root.addView(status)
        root.addView(TextView(this).apply {
            text = "Uji OCR komentar LIVE: izin tangkap layar diminta setiap sesi. Hanya area kiri-bawah layar yang diproses di perangkat; tidak ada screenshot atau teks komentar yang dikirim ke server atau disimpan."
            textSize = 12f
            setPadding(0, 4, 0, 8)
        })
        root.addView(Button(this).apply {
            text = "Mulai uji baca komentar LIVE"
            setOnClickListener {
                beginCommentCapturePermissionFlow()
            }
        })
        root.addView(Button(this).apply {
            text = "Hentikan pembaca komentar"
            setOnClickListener {
                startService(Intent(this@MainActivity, LiveCommentCaptureService::class.java).setAction(LiveCommentCaptureService.ACTION_STOP))
                status.text = "Perintah berhenti dikirim ke pembaca komentar."
            }
        })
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
        playlistStatus = TextView(this).apply { setPadding(0, 8, 0, 8) }
        root.addView(playlistStatus)
        playlistItemsContainer = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        root.addView(playlistItemsContainer)
        root.addView(Button(this).apply {
            text = "Putar playlist lokal"
            setOnClickListener { startLocalPlaylist() }
        })
        val songRequestInput = EditText(this).apply {
            hint = "Ketik judul lagu yang diminta penonton"
            setSingleLine(true)
        }
        root.addView(songRequestInput)
        root.addView(Button(this).apply {
            text = "Masukkan permintaan ke antrean player"
            setOnClickListener {
                val query = songRequestInput.text?.toString().orEmpty().trim()
                if (query.isBlank()) {
                    status.text = "Tulis judul lagu terlebih dahulu."
                } else {
                    val result = songRequestInbox.submit(query, playlistQueue.snapshot())
                    when (result) {
                        SongRequestResult.QUEUED -> {
                            val track = songRequestInbox.snapshot().firstOrNull()
                            if (track == null) {
                                status.text = "Antrean permintaan kosong."
                            } else {
                                val command = Intent(this@MainActivity, LocalPlaybackService::class.java).apply {
                                    action = LocalPlaybackService.ACTION_ENQUEUE_TRACK
                                    putExtra(LocalPlaybackService.EXTRA_TRACK_URI, track.uri)
                                    putExtra(LocalPlaybackService.EXTRA_TRACK_TITLE, track.title)
                                }
                                try {
                                    if (android.os.Build.VERSION.SDK_INT >= 26) startForegroundService(command) else startService(command)
                                    songRequestInbox.poll()
                                    status.text = "Permintaan '${track.title}' diteruskan ke antrean player."
                                    songRequestInput.text?.clear()
                                } catch (error: Exception) {
                                    status.text = "Pengiriman gagal: ${error.localizedMessage ?: "layanan player tidak tersedia"}. Permintaan tetap disimpan; coba lagi."
                                }
                            }
                        }
                        SongRequestResult.DUPLICATE_COMMENT, SongRequestResult.DUPLICATE_TRACK -> status.text = "Permintaan lagu yang sama sudah diterima."
                        SongRequestResult.NO_MATCH -> status.text = "Lagu tidak ditemukan di playlist lokal."
                        SongRequestResult.QUEUE_FULL -> status.text = "Antrean permintaan penuh."
                    }
                }
            }
        })
        root.addView(Button(this).apply {
            text = "Lagu sebelumnya"
            setOnClickListener { sendPlaybackCommand(LocalPlaybackService.ACTION_PREVIOUS) }
        })
        root.addView(Button(this).apply {
            text = "Lagu berikutnya"
            setOnClickListener { sendPlaybackCommand(LocalPlaybackService.ACTION_NEXT) }
        })
        root.addView(Button(this).apply {
            text = "Jeda"
            setOnClickListener { sendPlaybackCommand(LocalPlaybackService.ACTION_PAUSE) }
        })
        root.addView(Button(this).apply {
            text = "Lanjutkan"
            setOnClickListener { sendPlaybackCommand(LocalPlaybackService.ACTION_RESUME) }
        })
        root.addView(Button(this).apply {
            text = "Stop player"
            setOnClickListener { sendPlaybackCommand(LocalPlaybackService.ACTION_STOP) }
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
            text = "Izinkan metadata & cover YouTube Music"
            setOnClickListener {
                startActivity(Intent("android.settings.ACTION_NOTIFICATION_LISTENER_SETTINGS"))
            }
        })
        root.addView(Button(this).apply {
            text = "Buka YouTube Music"
            setOnClickListener {
                val ytmIntent = packageManager.getLaunchIntentForPackage("com.google.android.apps.youtube.music")
                if (ytmIntent == null) {
                    status.text = "YouTube Music belum terpasang. Pasang aplikasinya terlebih dahulu."
                } else {
                    ytmIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    startActivity(ytmIntent)
                    status.text = "YouTube Music dibuka. Pilih dan mulai playlist di YouTube Music; setelah sesi aktif, overlay mengontrol Play/Pause/Next/Previous."
                }
            }
        })
        root.addView(Button(this).apply {
            text = "Tampilkan Floating Overlay"
            setOnClickListener {
                if (Settings.canDrawOverlays(this@MainActivity)) {
                    val overlayIntent = Intent(this@MainActivity, FloatingControlService::class.java)
                    if (android.os.Build.VERSION.SDK_INT >= 26) startForegroundService(overlayIntent) else startService(overlayIntent)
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
        status.text = "Siap. Buka YouTube Music, mulai playlist, lalu aktifkan floating overlay untuk mengontrol sesi musik yang sedang berjalan."
        refreshPlaylistStatus()
    }

    private fun startLocalPlaylist() {
        val tracks = playlistQueue.snapshot()
        if (tracks.isEmpty()) { status.text = "Playlist masih kosong."; return }
        val intent = Intent(this, LocalPlaybackService::class.java).apply {
            action = LocalPlaybackService.ACTION_PLAY_LIST
            putStringArrayListExtra(LocalPlaybackService.EXTRA_URIS, ArrayList(tracks.map { it.uri }))
            putStringArrayListExtra(LocalPlaybackService.EXTRA_TITLES, ArrayList(tracks.map { it.title }))
            putExtra(LocalPlaybackService.EXTRA_INDEX, tracks.indexOf(playlistQueue.current()).coerceAtLeast(0))
        }
        try {
            if (android.os.Build.VERSION.SDK_INT >= 26) startForegroundService(intent) else startService(intent)
            status.text = "Memulai pemutaran playlist di layanan latar depan."
        } catch (error: Exception) {
            status.text = "Tidak dapat memulai player: ${error.localizedMessage ?: "izin sistem"}"
        }
    }

    private fun sendPlaybackCommand(action: String) {
        try {
            val command = Intent(this, LocalPlaybackService::class.java).setAction(action)
            if (android.os.Build.VERSION.SDK_INT >= 26) startForegroundService(command) else startService(command)
        } catch (error: Exception) {
            status.text = "Kontrol player gagal: ${error.localizedMessage ?: "layanan tidak aktif"}"
        }
    }

    private fun beginCommentCapturePermissionFlow() {
        if (android.os.Build.VERSION.SDK_INT >= 33 &&
            checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), REQUEST_CAPTURE_NOTIFICATIONS)
            return
        }
        launchScreenCaptureConsent()
    }

    private fun launchScreenCaptureConsent() {
        val manager = getSystemService(MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
        startActivityForResult(manager.createScreenCaptureIntent(), REQUEST_CAPTURE_SCREEN)
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == REQUEST_CAPTURE_NOTIFICATIONS) {
            if (grantResults.firstOrNull() == PackageManager.PERMISSION_GRANTED) {
                launchScreenCaptureConsent()
            } else {
                status.text = "Izin notifikasi diperlukan agar sesi tangkap layar selalu terlihat dan bisa dihentikan. Aktifkan notifikasi aplikasi di Pengaturan."
            }
        }
    }

    @Deprecated("Uses the platform document picker for broad Android compatibility")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == REQUEST_CAPTURE_SCREEN) {
            if (resultCode == RESULT_OK && data != null) {
                val captureIntent = Intent(this, LiveCommentCaptureService::class.java).apply {
                    action = LiveCommentCaptureService.ACTION_START
                    putExtra(LiveCommentCaptureService.EXTRA_RESULT_CODE, resultCode)
                    putExtra(LiveCommentCaptureService.EXTRA_RESULT_DATA, data)
                }
                try {
                    if (android.os.Build.VERSION.SDK_INT >= 26) startForegroundService(captureIntent) else startService(captureIntent)
                    status.text = "Izin diterima. Pembaca komentar lokal sedang disiapkan."
                } catch (error: Exception) {
                    status.text = "Tidak dapat memulai pembaca komentar: ${error.localizedMessage ?: "izin sistem"}"
                }
            } else {
                status.text = "Izin tangkap layar dibatalkan. Tidak ada layar yang dibaca."
            }
            return
        }
        if (requestCode != REQUEST_IMPORT_AUDIO || resultCode != RESULT_OK || data == null) return
        val resolver = contentResolver
        val selected = mutableListOf<Uri>()
        data.clipData?.let { clip ->
            for (index in 0 until clip.itemCount) selected.add(clip.getItemAt(index).uri)
        } ?: data.data?.let(selected::add)
        val imported = selected.mapNotNull { uri ->
            runCatching {
                val flags = data.flags and Intent.FLAG_GRANT_READ_URI_PERMISSION
                if (flags == 0) return@runCatching null
                resolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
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
        playlistStatus.text = "Playlist lokal: ${tracks.size} lagu (maksimal 20 per impor)"
        playlistItemsContainer.removeAllViews()
        tracks.forEachIndexed { index, track ->
            playlistItemsContainer.addView(LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                addView(TextView(this@MainActivity).apply {
                    text = "${index + 1}. ${track.title}"
                    textSize = 14f
                    setPadding(0, 6, 8, 6)
                }, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
                addView(Button(this@MainActivity).apply {
                    text = "Hapus"
                    setOnClickListener {
                        playlistQueue.remove(track.id)
                        playlistStore.save(playlistQueue.snapshot())
                        refreshPlaylistStatus()
                        status.text = "Lagu dihapus dari playlist."
                    }
                })
            })
        }
        if (tracks.isEmpty()) playlistItemsContainer.addView(TextView(this).apply {
            text = "Belum ada audio. Pilih file audio dari penyimpanan perangkat."
            textSize = 13f
        })
    }

    companion object {
        private const val REQUEST_IMPORT_AUDIO = 4102
        private const val REQUEST_CAPTURE_SCREEN = 4103
        private const val REQUEST_CAPTURE_NOTIFICATIONS = 4104
    }
}
