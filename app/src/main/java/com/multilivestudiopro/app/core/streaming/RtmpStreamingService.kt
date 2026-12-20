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
import android.os.IBinder
import android.view.TextureView
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.pedro.common.ConnectChecker
import com.pedro.encoder.input.sources.video.Camera2Source
import com.pedro.library.rtmp.RtmpStream
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.lang.ref.WeakReference

data class StreamSessionConfig(
    val width: Int = 1280,
    val height: Int = 720,
    val fps: Int = 30,
    val videoBitrateBps: Int = 3_500_000,
    val audioBitrateBps: Int = 128_000,
    val rtmpIngestUrl: String = "",
    val streamKey: String = "",
    val rotationDeg: Int = 0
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
 * CRITICAL HONESTY RULE:
 * `isLive` becomes `true` ONLY when `ConnectChecker.onConnectionSuccess()` fires
 * (real server publish ACK confirmed).
 */
class RtmpStreamingService : Service(), ConnectChecker {

    private val binder = LocalBinder()
    private var rtmpStream: RtmpStream? = null
    private var currentConfig: StreamSessionConfig? = null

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
                    videoBitrateBps = intent.getIntExtra(EXTRA_VIDEO_BITRATE, 3_000_000),
                    audioBitrateBps = intent.getIntExtra(EXTRA_AUDIO_BITRATE, 128_000),
                    rtmpIngestUrl = intent.getStringExtra(EXTRA_RTMP_URL).orEmpty(),
                    streamKey = intent.getStringExtra(EXTRA_STREAM_KEY).orEmpty(),
                    rotationDeg = intent.getIntExtra(EXTRA_ROTATION, 0)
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
        _liveTelemetry.value = StreamingTelemetry(
            isLive = false,
            isConnecting = true,
            currentBitrateBps = config.videoBitrateBps,
            statusMessage = "กำลังเชื่อมต่อไปยัง RTMP..."
        )

        val stream = RtmpStream(this, this)
        rtmpStream = stream

        val prepared = runCatching {
            val videoOk = stream.prepareVideo(
                width = config.width,
                height = config.height,
                bitrate = config.videoBitrateBps,
                fps = config.fps,
                iFrameInterval = 2,
                rotation = config.rotationDeg
            )
            val audioOk = stream.prepareAudio(
                sampleRate = 44100,
                isStereo = true,
                bitrate = config.audioBitrateBps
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

        // Attach preview surface if UI has already provided a TextureView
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
        updateNotification("LIVE · กำลังถ่ายทอดสดผ่าน RTMP")
        _liveTelemetry.value = _liveTelemetry.value.copy(
            isLive = true,
            isConnecting = false,
            confirmedDestinationCount = 1,
            lastError = null,
            statusMessage = "LIVE Confirmed · ส่งสัญญาณภาพและเสียงจริงสำเร็จ"
        )
    }

    override fun onConnectionFailed(reason: String) {
        val friendly = when {
            reason.contains("UnknownHost", ignoreCase = true) -> "ไม่พบเซิร์ฟเวอร์ RTMP กรุณาตรวจสอบอินเทอร์เน็ตและ URL"
            reason.contains("refused", ignoreCase = true) -> "เซิร์ฟเวอร์ปฏิเสธการเชื่อมต่อ RTMP กรุณาตรวจสอบพอร์ต/URL"
            reason.contains("timeout", ignoreCase = true) -> "หมดเวลาเชื่อมต่อ RTMP (เน็ตช้าหรือถูกบล็อก)"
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
        _liveTelemetry.value = _liveTelemetry.value.copy(
            currentBitrateBps = bitrate.toInt()
        )
    }

    override fun onDisconnect() {
        val wasLive = _liveTelemetry.value.isLive
        _liveTelemetry.value = _liveTelemetry.value.copy(
            isLive = false,
            isConnecting = false,
            confirmedDestinationCount = 0,
            statusMessage = if (wasLive) "ตัดการเชื่อมต่อจากเซิร์ฟเวอร์ RTMP แล้ว" else "Stopped"
        )
    }

    override fun onAuthError() {
        _liveTelemetry.value = _liveTelemetry.value.copy(
            isLive = false,
            isConnecting = false,
            confirmedDestinationCount = 0,
            lastError = "Auth error",
            statusMessage = "Stream Key หรือสิทธิ์ไม่ถูกต้อง (เซิร์ฟเวอร์ปฏิเสธการยืนยันตัวตน)"
        )
        stopStreamInternal(releaseEngine = true)
        runCatching { stopForeground(STOP_FOREGROUND_REMOVE) }
        stopSelf()
    }

    override fun onAuthSuccess() {
        _liveTelemetry.value = _liveTelemetry.value.copy(
            statusMessage = "ยืนยัน Stream Key สำเร็จ กำลังเริ่มไลฟ์..."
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
        private const val EXTRA_ROTATION = "rotation"

        private val _liveTelemetry = MutableStateFlow(StreamingTelemetry())
        val liveTelemetry: StateFlow<StreamingTelemetry> = _liveTelemetry.asStateFlow()

        private var activeInstance: WeakReference<RtmpStreamingService>? = null
        private var pendingTextureView: WeakReference<TextureView>? = null

        fun buildRtmpEndpoint(baseUrl: String, streamKey: String): String? {
            val cleanUrl = baseUrl.trim()
            if (!cleanUrl.startsWith("rtmp://", ignoreCase = true) &&
                !cleanUrl.startsWith("rtmps://", ignoreCase = true)
            ) {
                return null
            }
            val cleanKey = streamKey.trim()
            return if (cleanKey.isBlank()) {
                // User pasted full URL including stream key into URL box
                cleanUrl
            } else {
                "${cleanUrl.trimEnd('/')}/${cleanKey.trimStart('/')}"
            }
        }

        fun start(context: Context, config: StreamSessionConfig) {
            val intent = Intent(context, RtmpStreamingService::class.java).apply {
                action = ACTION_START_RTMP
                putExtra(EXTRA_WIDTH, config.width)
                putExtra(EXTRA_HEIGHT, config.height)
                putExtra(EXTRA_FPS, config.fps)
                putExtra(EXTRA_VIDEO_BITRATE, config.videoBitrateBps)
                putExtra(EXTRA_AUDIO_BITRATE, config.audioBitrateBps)
                putExtra(EXTRA_RTMP_URL, config.rtmpIngestUrl)
                putExtra(EXTRA_STREAM_KEY, config.streamKey)
                putExtra(EXTRA_ROTATION, config.rotationDeg)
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
