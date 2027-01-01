package id.dudi.liveaudio.capture

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.PixelFormat
import android.hardware.display.DisplayManager
import android.hardware.display.VirtualDisplay
import android.media.Image
import android.media.ImageReader
import android.media.projection.MediaProjection
import android.media.projection.MediaProjectionManager
import android.os.Build
import android.os.Handler
import android.os.HandlerThread
import android.os.IBinder
import android.os.SystemClock
import android.content.pm.ServiceInfo
import id.dudi.liveaudio.MainActivity
import id.dudi.liveaudio.commands.SongRequestInbox
import id.dudi.liveaudio.commands.SongRequestResult
import id.dudi.liveaudio.media.LocalPlaybackService
import id.dudi.liveaudio.playlist.PlaylistStore
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Opt-in, on-device LIVE comment reader.
 *
 * Only a fixed lower-left comment region is cropped before OCR. Raw frames and
 * recognized comment text are never persisted or transmitted. The user must
 * grant a fresh MediaProjection token for every session.
 */
class LiveCommentCaptureService : Service() {
    private var projection: MediaProjection? = null
    private var virtualDisplay: VirtualDisplay? = null
    private var imageReader: ImageReader? = null
    private var captureThread: HandlerThread? = null
    private var captureHandler: Handler? = null
    private val recognizerDelegate = lazy { TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS) }
    private val recognizer by recognizerDelegate
    private val processing = AtomicBoolean(false)
    private val inbox = SongRequestInbox()
    private var lastFrameAt = 0L
    private var lastNoticeAt = 0L
    private var isStopped = false

    override fun onCreate() {
        super.onCreate()
        createNotificationChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            stopCapture()
            return START_NOT_STICKY
        }
        if (intent?.action != ACTION_START) {
            stopSelf(startId)
            return START_NOT_STICKY
        }
        if (isStopped) {
            stopSelf(startId)
            return START_NOT_STICKY
        }
        if (projection != null) {
            updateNotice("Pembaca komentar sudah aktif")
            return START_NOT_STICKY
        }
        val resultCode = intent.getIntExtra(EXTRA_RESULT_CODE, 0)
        val resultData = intent.getParcelableExtra<Intent>(EXTRA_RESULT_DATA)
        if (resultData == null || resultCode != android.app.Activity.RESULT_OK) {
            stopSelf(startId)
            return START_NOT_STICKY
        }

        try {
            if (Build.VERSION.SDK_INT >= 29) {
                startForeground(NOTIFICATION_ID, notification("Menyiapkan pembacaan komentar lokal"),
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION)
            } else {
                startForeground(NOTIFICATION_ID, notification("Menyiapkan pembacaan komentar lokal"))
            }
            startProjection(resultCode, resultData)
        } catch (_: SecurityException) {
            updateNotice("Izin tangkap layar ditolak atau sesi tidak valid")
            stopCapture()
        } catch (_: Exception) {
            updateNotice("Tidak dapat memulai pembacaan layar")
            stopCapture()
        }
        return START_NOT_STICKY
    }

    private fun startProjection(resultCode: Int, resultData: Intent) {
        val manager = getSystemService(Context.MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
        projection = manager.getMediaProjection(resultCode, resultData)
            ?: throw IllegalStateException("MediaProjection unavailable")

        val metrics = resources.displayMetrics
        val width = metrics.widthPixels.coerceAtLeast(1)
        val height = metrics.heightPixels.coerceAtLeast(1)
        val density = metrics.densityDpi

        captureThread = HandlerThread("DudiLiveCommentOCR").also { it.start() }
        captureHandler = Handler(captureThread!!.looper)
        imageReader = ImageReader.newInstance(width, height, PixelFormat.RGBA_8888, 2)
        imageReader!!.setOnImageAvailableListener({ reader -> processLatestFrame(reader) }, captureHandler)

        projection!!.registerCallback(object : MediaProjection.Callback() {
            override fun onStop() {
                stopCapture()
            }
        }, captureHandler)

        virtualDisplay = projection!!.createVirtualDisplay(
            "Dudi LIVE comment reader",
            width, height, density,
            DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR,
            imageReader!!.surface, null, captureHandler
        )
        updateNotice("Aktif • OCR lokal area komentar • tekan Hentikan untuk selesai")
    }

    private fun processLatestFrame(reader: ImageReader) {
        val now = SystemClock.elapsedRealtime()
        if (now - lastFrameAt < FRAME_INTERVAL_MS || !processing.compareAndSet(false, true)) {
            runCatching { reader.acquireLatestImage()?.close() }
            return
        }
        lastFrameAt = now
        val image = try { reader.acquireLatestImage() } catch (_: Exception) { null }
        if (image == null) {
            processing.set(false)
            return
        }

        val cropped = try { cropCommentRegion(image) } catch (_: Exception) { null } finally { image.close() }
        if (cropped == null) {
            processing.set(false)
            return
        }

        val input = InputImage.fromBitmap(cropped, 0)
        try {
            recognizer.process(input)
                .addOnSuccessListener { result -> handleRecognizedText(result.text) }
                .addOnFailureListener { updateNotice("OCR gagal membaca frame; sesi tetap lokal") }
                .addOnCompleteListener {
                    cropped.recycle()
                    processing.set(false)
                }
        } catch (_: Exception) {
            cropped.recycle()
            processing.set(false)
            updateNotice("OCR belum siap; coba mulai ulang sesi")
        }
    }

    /**
     * TikTok portrait LIVE comments normally appear in the lower-left portion.
     * The crop intentionally excludes most of the upper screen and right-side UI.
     * If a device layout differs, this prototype must be calibrated rather than
     * expanding capture to unrelated screen content.
     */
    private fun cropCommentRegion(image: Image): Bitmap? {
        val plane = image.planes.firstOrNull() ?: return null
        val buffer = plane.buffer
        val pixelStride = plane.pixelStride
        val rowStride = plane.rowStride
        if (pixelStride <= 0) return null
        val paddedWidth = rowStride / pixelStride
        val full = Bitmap.createBitmap(paddedWidth, image.height, Bitmap.Config.ARGB_8888)
        buffer.rewind()
        full.copyPixelsFromBuffer(buffer)
        val left = 0
        val top = (image.height * COMMENT_TOP_FRACTION).toInt().coerceIn(0, image.height - 1)
        val right = (image.width * COMMENT_RIGHT_FRACTION).toInt().coerceIn(1, image.width)
        val bottom = (image.height * COMMENT_BOTTOM_FRACTION).toInt().coerceIn(top + 1, image.height)
        val safeRight = right.coerceAtMost(full.width)
        val crop = Bitmap.createBitmap(full, left, top, safeRight - left, bottom - top)
        full.recycle()
        return crop
    }

    private fun handleRecognizedText(text: String) {
        if (text.isBlank() || isStopped) return
        val tracks = PlaylistStore(this).load()
        if (tracks.isEmpty()) {
            updateNotice("Komentar terlihat • impor playlist audio lokal terlebih dahulu")
            return
        }
        when (val result = inbox.submit(text, tracks)) {
            SongRequestResult.QUEUED -> {
                val track = inbox.poll() ?: return
                val command = Intent(this, LocalPlaybackService::class.java).apply {
                    action = LocalPlaybackService.ACTION_ENQUEUE_TRACK
                    putExtra(LocalPlaybackService.EXTRA_TRACK_URI, track.uri)
                    putExtra(LocalPlaybackService.EXTRA_TRACK_TITLE, track.title)
                }
                try {
                    if (Build.VERSION.SDK_INT >= 26) startForegroundService(command) else startService(command)
                    updateNotice("Permintaan cocok: ${track.title}")
                } catch (_: Exception) {
                    updateNotice("Cocok: ${track.title}, tetapi player gagal dimulai")
                }
            }
            SongRequestResult.DUPLICATE_COMMENT, SongRequestResult.DUPLICATE_TRACK -> Unit
            SongRequestResult.NO_MATCH -> {
                if (SystemClock.elapsedRealtime() - lastNoticeAt > NOTICE_INTERVAL_MS) {
                    updateNotice("Memindai area komentar • belum ada judul yang cocok")
                }
            }
            SongRequestResult.QUEUE_FULL -> updateNotice("Antrean permintaan penuh")
        }
    }

    private fun updateNotice(message: String) {
        lastNoticeAt = SystemClock.elapsedRealtime()
        val manager = getSystemService(NotificationManager::class.java)
        manager.notify(NOTIFICATION_ID, notification(message))
    }

    private fun notification(message: String): Notification {
        val open = PendingIntent.getActivity(this, 71, Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        val stop = PendingIntent.getService(this, 72,
            Intent(this, LiveCommentCaptureService::class.java).setAction(ACTION_STOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        return Notification.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_menu_view)
            .setContentTitle("Dudi LIVE • Pembaca komentar")
            .setContentText(message)
            .setContentIntent(open)
            .setOngoing(true)
            .addAction(android.R.drawable.ic_menu_close_clear_cancel, "Hentikan", stop)
            .build()
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= 26) {
            getSystemService(NotificationManager::class.java).createNotificationChannel(
                NotificationChannel(CHANNEL_ID, "Pembaca komentar LIVE", NotificationManager.IMPORTANCE_LOW)
            )
        }
    }

    private fun stopCapture() {
        if (isStopped) return
        isStopped = true
        runCatching { virtualDisplay?.release() }
        virtualDisplay = null
        runCatching { imageReader?.setOnImageAvailableListener(null, null) }
        runCatching { imageReader?.close() }
        imageReader = null
        runCatching { projection?.stop() }
        projection = null
        runCatching { captureThread?.quitSafely() }
        captureThread = null
        captureHandler = null
        if (recognizerDelegate.isInitialized()) runCatching { recognizer.close() }
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    override fun onDestroy() {
        if (!isStopped) {
            isStopped = true
            runCatching { virtualDisplay?.release() }
            runCatching { imageReader?.close() }
            runCatching { projection?.stop() }
            runCatching { captureThread?.quitSafely() }
            if (recognizerDelegate.isInitialized()) runCatching { recognizer.close() }
        }
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    companion object {
        const val ACTION_START = "id.dudi.liveaudio.capture.START"
        const val ACTION_STOP = "id.dudi.liveaudio.capture.STOP"
        const val EXTRA_RESULT_CODE = "capture_result_code"
        const val EXTRA_RESULT_DATA = "capture_result_data"
        private const val CHANNEL_ID = "live_comment_capture"
        private const val NOTIFICATION_ID = 7301
        private const val FRAME_INTERVAL_MS = 1_500L
        private const val NOTICE_INTERVAL_MS = 8_000L
        private const val COMMENT_TOP_FRACTION = 0.43
        private const val COMMENT_RIGHT_FRACTION = 0.72
        private const val COMMENT_BOTTOM_FRACTION = 0.96
    }
}
