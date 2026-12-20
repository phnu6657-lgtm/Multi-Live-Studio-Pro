package com.multilivestudiopro.app.core.streaming

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.os.Binder
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.view.TextureView
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.pedro.common.ConnectChecker
import com.pedro.encoder.input.sources.video.Camera2Source
import com.pedro.encoder.input.video.CameraHelper
import com.pedro.library.rtmp.RtmpStream
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.lang.ref.WeakReference
import java.net.URI

data class StreamSessionConfig(
    val width: Int = 1280,
    val height: Int = 720,
    val fps: Int = 30,
    val videoBitrateBps: Int = 2_500_000,
    val audioBitrateBps: Int = 128_000,
    val rtmpIngestUrl: String = "",
    val streamKey: String = "",
    val isLandscape: Boolean = true
)

data class StreamingTelemetry(
    val isLive: Boolean = false,
    val isConnecting: Boolean = false,
    val isRecording: Boolean = false,
    val confirmedDestinationCount: Int = 0,
    val currentBitrateBps: Int = 0,
    val droppedFrames: Long = 0,
    val elapsedSeconds: Long = 0,
    val statusMessage: String = "Idle",
    val lastError: String? = null
)

/**
 * Real Foreground Service streaming live H.264/AAC over RTMP/RTMPS directly from
 * the phone camera & microphone using RootEncoder (`RtmpStream`).
 *
 * Key Facebook Live RTMPS fixes:
 * - Strips stray whitespace/newlines from URL and Stream Key.
 * - Rejects empty Stream Key (e.g. preset URL alone) with a clear Thai prompt.
 * - Uses 16-aligned dimensions + 2-second keyframe interval + CameraHelper rotation.
 * - Falls back from stereo AAC to mono AAC automatically if device AudioRecord rejects stereo.
 * - Reports live upload bitrate in kbps honestly so users can verify video/audio is flowing.
 */
class RtmpStreamingService : Service(), ConnectChecker {

    private val binder = LocalBinder()
    private val mainHandler = Handler(Looper.getMainLooper())
    private var rtmpStream: RtmpStream? = null
    private var currentConfig: StreamSessionConfig? = null
    private var sawPositiveBitrate = false

    private val zeroBitrateCheck = Runnable {
        if (_liveTelemetry.value.isLive && !sawPositiveBitrate) {
            _liveTelemetry.value = _liveTelemetry.value.copy(
                statusMessage = "เชื่อมต่อแล้วแต่ยังไม่พบสัญญาณภาพส่งออก (0 kbps) — ลองกดหยุดแล้วเริ่มใหม่ หรือตรวจสิทธิ์กล้อง/ไมค์และ Stream Key"
            )
        }
    }

    inner class LocalBinder : Binder() {
        fun service(): RtmpStreamingService = this@RtmpStreamingService
    }

    override fun onBind(intent: Intent?): IBinder = binder

    override fun onCreate() {
        super.onCreate()
        createNotificationChannel()
        activeInstance = WeakReference(this)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_START_RTMP -> {
                val cfg = StreamSessionConfig(
                    width = intent.getIntExtra(EXTRA_WIDTH, 1280),
                    height = intent.getIntExtra(EXTRA_HEIGHT, 720),
                    fps = intent.getIntExtra(EXTRA_FPS, 30),
                    videoBitrateBps = intent.getIntExtra(EXTRA_VIDEO_BITRATE, 2_500_000),
                    audioBitrateBps = intent.getIntExtra(EXTRA_AUDIO_BITRATE, 128_000),
                    rtmpIngestUrl = intent.getStringExtra(EXTRA_RTMP_URL).orEmpty(),
                    streamKey = intent.getStringExtra(EXTRA_STREAM_KEY).orEmpty(),
                    isLandscape = intent.getBooleanExtra(EXTRA_IS_LANDSCAPE, true)
                )
                startForegroundStreaming(cfg)
            }
            ACTION_STOP_RTMP -> {
                stopAll()
            }
        }
        return START_NOT_STICKY
    }

    fun startForegroundStreaming(config: StreamSessionConfig) {
        val hasCam = ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA) ==
            PackageManager.PERMISSION_GRANTED
        val hasMic = ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) ==
            PackageManager.PERMISSION_GRANTED

        if (!hasCam || !hasMic) {
            val missing = buildList {
                if (!hasCam) add("กล้อง")
                if (!hasMic) add("ไมโครโฟน")
            }.joinToString(" และ ")
            _liveTelemetry.value = StreamingTelemetry(
                isLive = false,
                isConnecting = false,
                statusMessage = "กรุณาอนุญาตสิทธิ์$missing ก่อนกดไลฟ์",
                lastError = "Missing permission: $missing"
            )
            stopSelf()
            return
        }

        val fullUrl = buildRtmpEndpoint(config.rtmpIngestUrl, config.streamKey)
        if (fullUrl == null) {
            _liveTelemetry.value = StreamingTelemetry(
                isLive = false,
                isConnecting = false,
                statusMessage = "RTMP URL ไม่ถูกต้อง (ต้องขึ้นต้นด้วย rtmp:// หรือ rtmps://)",
                lastError = "Invalid RTMP URL"
            )
            stopSelf()
            return
        }

        if (!hasStreamKeySegment(fullUrl)) {
            _liveTelemetry.value = StreamingTelemetry(
                isLive = false,
                isConnecting = false,
                statusMessage = "ยังไม่ได้ใส่ Stream Key! คัดลอก Stream Key จากหน้า Facebook Live Producer / YouTube Studio แล้วกดบันทึกในแท็บ Platforms ก่อนครับ",
                lastError = "Missing stream key"
            )
            stopSelf()
            return
        }

        if (!startForegroundSafe("กำลังเชื่อมต่อไปยังเซิร์ฟเวอร์ไลฟ์...")) {
            _liveTelemetry.value = StreamingTelemetry(
                isLive = false,
                isConnecting = false,
                statusMessage = "ไม่สามารถเริ่มโหมดไลฟ์เบื้องหลังได้ กรุณาตรวจสอบสิทธิ์แอปในเครื่อง",
                lastError = "Foreground service denied"
            )
            stopSelf()
            return
        }

        stopStreamInternal(releaseEngine = true)
        currentConfig = config
        sawPositiveBitrate = false

        _liveTelemetry.value = StreamingTelemetry(
            isLive = false,
            isConnecting = true,
            currentBitrateBps = config.videoBitrateBps,
            statusMessage = "กำลังเชื่อมต่อไปยัง RTMP..."
        )

        val stream = RtmpStream(this, this)
        rtmpStream = stream
        runCatching { stream.getStreamClient().setReTries(5) }

        val prepared = runCatching {
            val rotation = CameraHelper.getCameraOrientation(this)
            val safeWidth = align16(config.width)
            val safeHeight = align16(config.height)
            val safeBitrate = config.videoBitrateBps.coerceIn(1_000_000, 4_500_000)

            val videoOk = stream.prepareVideo(
                width = safeWidth,
                height = safeHeight,
                bitrate = safeBitrate,
                fps = config.fps.coerceIn(15, 30),
                iFrameInterval = 2,
                rotation = rotation
            )
            // Try stereo AAC 44.1kHz first, fall back to mono AAC for MediaTek/Redmi 14C compatibility
            val audioOk = stream.prepareAudio(
                sampleRate = 44100,
                isStereo = true,
                bitrate = config.audioBitrateBps
            ) || stream.prepareAudio(
                sampleRate = 44100,
                isStereo = false,
                bitrate = 96_000
            )
            videoOk && audioOk
        }.getOrElse { err ->
            _liveTelemetry.value = StreamingTelemetry(
                isLive = false,
                isConnecting = false,
                statusMessage = "เตรียมตัวเข้ารหัสวิดีโอ/เสียงไม่สำเร็จ: ${err.message ?: "Hardware encoder error"}",
                lastError = err.message
            )
            stopAll()
            return
        }

        if (!prepared) {
            _liveTelemetry.value = StreamingTelemetry(
                isLive = false,
                isConnecting = false,
                statusMessage = "เครื่องไม่รองรับความละเอียด/บิตเรตนี้ กรุณาลองปรับเป็น 720p 30fps",
                lastError = "prepareVideo/prepareAudio returned false"
            )
            stopAll()
            return
        }

        // Start camera preview if surface is already ready before starting RTMP push
        pendingTextureView?.get()?.let { tv ->
            runCatching {
                if (tv.isAvailable && !stream.isOnPreview) {
                    stream.startPreview(tv)
                }
            }
        }

        runCatching {
            stream.startStream(fullUrl)
        }.onFailure { err ->
            _liveTelemetry.value = StreamingTelemetry(
                isLive = false,
                isConnecting = false,
                statusMessage = "เริ่มส่งสัญญาณ RTMP ไม่สำเร็จ: ${err.message ?: "Unknown error"}",
                lastError = err.message
            )
            stopAll()
        }
    }

    private fun align16(value: Int): Int {
        val rounded = (value / 16) * 16
        return rounded.coerceAtLeast(320)
    }

    private fun startForegroundSafe(text: String): Boolean {
        return runCatching {
            val notif = buildNotification(text)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                var types = ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    types = types or ServiceInfo.FOREGROUND_SERVICE_TYPE_CAMERA or
                        ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE
                }
                startForeground(NOTIFICATION_ID, notif, types)
            } else {
                startForeground(NOTIFICATION_ID, notif)
            }
            true
        }.getOrDefault(false)
    }

    private fun stopStreamInternal(releaseEngine: Boolean) {
        mainHandler.removeCallbacks(zeroBitrateCheck)
        val stream = rtmpStream ?: return
        runCatching {
            if (stream.isStreaming) stream.stopStream()
        }
        if (releaseEngine) {
            runCatching {
                if (stream.isOnPreview) stream.stopPreview()
            }
            runCatching { stream.release() }
            rtmpStream = null
        }
    }

    fun attachPreview(textureView: TextureView) {
        pendingTextureView = WeakReference(textureView)
        val stream = rtmpStream ?: return
        if (textureView.isAvailable) {
            runCatching {
                if (stream.isOnPreview) stream.stopPreview()
                stream.startPreview(textureView)
            }
        }
    }

    fun detachPreview() {
        pendingTextureView = null
        val stream = rtmpStream ?: return
        runCatching {
            if (stream.isOnPreview) stream.stopPreview()
        }
    }

    fun flipActiveCamera() {
        val stream = rtmpStream ?: return
        runCatching {
            (stream.videoSource as? Camera2Source)?.switchCamera()
        }
    }

    fun stopAll() {
        stopStreamInternal(releaseEngine = true)
        currentConfig = null
        sawPositiveBitrate = false
        _liveTelemetry.value = StreamingTelemetry(
            isLive = false,
            isConnecting = false,
            statusMessage = "Stopped"
        )
        runCatching { stopForeground(STOP_FOREGROUND_REMOVE) }
        stopSelf()
    }

    override fun onDestroy() {
        super.onDestroy()
        stopStreamInternal(releaseEngine = true)
        if (activeInstance?.get() === this) {
            activeInstance = null
        }
    }

    // === ConnectChecker (Real RTMP Server Callbacks) ===
    override fun onConnectionStarted(url: String) {
        _liveTelemetry.value = _liveTelemetry.value.copy(
            isConnecting = true,
            isLive = false,
            statusMessage = "กำลังเชื่อมต่อ RTMP..."
        )
    }

    override fun onConnectionSuccess() {
        updateNotification("LIVE · กำลังส่งสัญญาณภาพและเสียง")
        _liveTelemetry.value = _liveTelemetry.value.copy(
            isLive = true,
            isConnecting = false,
            confirmedDestinationCount = 1,
            lastError = null,
            statusMessage = "เชื่อมต่อ RTMP สำเร็จ · กำลังส่งภาพและเสียงให้แพลตฟอร์ม (รอปุ่มถ่ายทอดสด ~5-10 วิ)"
        )
        mainHandler.removeCallbacks(zeroBitrateCheck)
        mainHandler.postDelayed(zeroBitrateCheck, 6000L)
    }

    override fun onConnectionFailed(reason: String) {
        mainHandler.removeCallbacks(zeroBitrateCheck)
        val friendly = when {
            reason.contains("UnknownHost", ignoreCase = true) -> "ไม่พบเซิร์ฟเวอร์ RTMP กรุณาตรวจสอบอินเทอร์เน็ตและ URL"
            reason.contains("refused", ignoreCase = true) -> "เซิร์ฟเวอร์ปฏิเสธการเชื่อมต่อ RTMP กรุณาตรวจสอบพอร์ต/URL"
            reason.contains("timeout", ignoreCase = true) -> "หมดเวลาเชื่อมต่อ RTMP (เน็ตช้าหรือถูกบล็อก)"
            reason.contains("SSL", ignoreCase = true) || reason.contains("TLS", ignoreCase = true) ->
                "เชื่อมต่อ RTMPS (SSL) ไม่สำเร็จ: $reason"
            else -> "เชื่อมต่อ RTMP ไม่สำเร็จ: $reason"
        }
        _liveTelemetry.value = _liveTelemetry.value.copy(
            isLive = false,
            isConnecting = false,
            confirmedDestinationCount = 0,
            lastError = reason,
            statusMessage = friendly
        )
        stopStreamInternal(releaseEngine = true)
        runCatching { stopForeground(STOP_FOREGROUND_REMOVE) }
        stopSelf()
    }

    override fun onNewBitrate(bitrate: Long) {
        val kbps = (bitrate / 1000L).coerceAtLeast(0L)
        if (kbps > 0L) {
            sawPositiveBitrate = true
            mainHandler.removeCallbacks(zeroBitrateCheck)
        }
        _liveTelemetry.value = _liveTelemetry.value.copy(
            currentBitrateBps = bitrate.toInt(),
            statusMessage = if (_liveTelemetry.value.isLive && kbps > 0L) {
                "LIVE · กำลังส่ง $kbps kbps (ไปกดปุ่มถ่ายทอดสดที่ Facebook/YouTube ได้เลย)"
            } else {
                _liveTelemetry.value.statusMessage
            }
        )
    }

    override fun onDisconnect() {
        mainHandler.removeCallbacks(zeroBitrateCheck)
        val wasLive = _liveTelemetry.value.isLive
        _liveTelemetry.value = _liveTelemetry.value.copy(
            isLive = false,
            isConnecting = false,
            confirmedDestinationCount = 0,
            statusMessage = if (wasLive) "ตัดการเชื่อมต่อจากเซิร์ฟเวอร์ RTMP แล้ว" else "Stopped"
        )
    }

    override fun onAuthError() {
        mainHandler.removeCallbacks(zeroBitrateCheck)
        _liveTelemetry.value = _liveTelemetry.value.copy(
            isLive = false,
            isConnecting = false,
            confirmedDestinationCount = 0,
            lastError = "Auth error",
            statusMessage = "Stream Key ไม่ถูกต้องหรือหมดอายุ กรุณาสร้างคีย์ใหม่บน Facebook/YouTube"
        )
        stopStreamInternal(releaseEngine = true)
        runCatching { stopForeground(STOP_FOREGROUND_REMOVE) }
        stopSelf()
    }

    override fun onAuthSuccess() {
        _liveTelemetry.value = _liveTelemetry.value.copy(
            statusMessage = "ยืนยัน Stream Key สำเร็จ กำลังส่งสัญญาณ..."
        )
    }

    private fun updateNotification(text: String) {
        runCatching {
            val nm = getSystemService(NotificationManager::class.java)
            nm.notify(NOTIFICATION_ID, buildNotification(text))
        }
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "Multi Live Studio Pro",
                NotificationManager.IMPORTANCE_LOW
            )
            getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
        }
    }

    private fun buildNotification(text: String): Notification {
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle("Multi Live Studio Pro")
            .setContentText(text)
            .setSmallIcon(android.R.drawable.presence_video_online)
            .setOngoing(true)
            .build()
    }

    companion object {
        private const val CHANNEL_ID = "mlsp_live_channel"
        private const val NOTIFICATION_ID = 1001

        const val ACTION_START_RTMP = "com.multilivestudiopro.app.START_RTMP"
        const val ACTION_STOP_RTMP = "com.multilivestudiopro.app.STOP_RTMP"

        private const val EXTRA_WIDTH = "width"
        private const val EXTRA_HEIGHT = "height"
        private const val EXTRA_FPS = "fps"
        private const val EXTRA_VIDEO_BITRATE = "video_bitrate"
        private const val EXTRA_AUDIO_BITRATE = "audio_bitrate"
        private const val EXTRA_RTMP_URL = "rtmp_url"
        private const val EXTRA_STREAM_KEY = "stream_key"
        private const val EXTRA_IS_LANDSCAPE = "is_landscape"

        private val _liveTelemetry = MutableStateFlow(StreamingTelemetry())
        val liveTelemetry: StateFlow<StreamingTelemetry> = _liveTelemetry.asStateFlow()

        private var activeInstance: WeakReference<RtmpStreamingService>? = null
        private var pendingTextureView: WeakReference<TextureView>? = null

        private fun stripWhitespace(value: String): String =
            value.replace(Regex("\\s+"), "")

        fun buildRtmpEndpoint(baseUrl: String, streamKey: String): String? {
            val cleanUrl = stripWhitespace(baseUrl)
            if (!cleanUrl.startsWith("rtmp://", ignoreCase = true) &&
                !cleanUrl.startsWith("rtmps://", ignoreCase = true)
            ) {
                return null
            }
            val cleanKey = stripWhitespace(streamKey)
            return if (cleanKey.isBlank()) {
                cleanUrl
            } else {
                "${cleanUrl.trimEnd('/')}/${cleanKey.trimStart('/')}"
            }
        }

        /** Ensures URL actually contains a stream key segment (not just bare /rtmp/ or /live2/). */
        fun hasStreamKeySegment(fullUrl: String): Boolean {
            return runCatching {
                val uri = URI(stripWhitespace(fullUrl))
                val segments = uri.path.orEmpty().split('/').filter { it.isNotBlank() }
                // e.g. /rtmp/<KEY>, /live2/<KEY>, /live/<KEY> -> must have at least 2 path segments
                segments.size >= 2
            }.getOrDefault(false)
        }

        fun hasValidStreamConfig(baseUrl: String, streamKey: String): Boolean {
            val full = buildRtmpEndpoint(baseUrl, streamKey) ?: return false
            return hasStreamKeySegment(full)
        }

        fun start(context: Context, config: StreamSessionConfig) {
            val intent = Intent(context, RtmpStreamingService::class.java).apply {
                action = ACTION_START_RTMP
                putExtra(EXTRA_WIDTH, config.width)
                putExtra(EXTRA_HEIGHT, config.height)
                putExtra(EXTRA_FPS, config.fps)
                putExtra(EXTRA_VIDEO_BITRATE, config.videoBitrateBps)
                putExtra(EXTRA_AUDIO_BITRATE, config.audioBitrateBps)
                putExtra(EXTRA_RTMP_URL, stripWhitespace(config.rtmpIngestUrl))
                putExtra(EXTRA_STREAM_KEY, stripWhitespace(config.streamKey))
                putExtra(EXTRA_IS_LANDSCAPE, config.isLandscape)
            }
            ContextCompat.startForegroundService(context, intent)
        }

        fun stop(context: Context) {
            activeInstance?.get()?.stopAll() ?: runCatching {
                context.stopService(Intent(context, RtmpStreamingService::class.java))
            }
            _liveTelemetry.value = StreamingTelemetry(statusMessage = "Stopped")
        }

        fun attachPreviewSurface(textureView: TextureView) {
            pendingTextureView = WeakReference(textureView)
            activeInstance?.get()?.attachPreview(textureView)
        }

        fun detachPreviewSurface() {
            pendingTextureView = null
            activeInstance?.get()?.detachPreview()
        }

        fun flipCamera() {
            activeInstance?.get()?.flipActiveCamera()
        }
    }
}
