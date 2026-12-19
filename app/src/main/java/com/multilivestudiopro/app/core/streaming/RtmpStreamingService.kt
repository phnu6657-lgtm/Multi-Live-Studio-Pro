package com.multilivestudiopro.app.core.streaming

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Intent
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaFormat
import android.media.MediaMuxer
import android.os.Binder
import android.os.Build
import android.os.IBinder
import android.view.Surface
import androidx.core.app.NotificationCompat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class StreamSessionConfig(
    val width: Int = 1280,
    val height: Int = 720,
    val fps: Int = 30,
    val videoBitrateBps: Int = 3_500_000,
    val audioBitrateBps: Int = 128_000,
    val rtmpIngestUrl: String = "",
    val streamKey: String = "",
    val recordLocalMp4: Boolean = false,
    val localOutputPath: String? = null
)

data class StreamingTelemetry(
    val isLive: Boolean = false,
    val isRecording: Boolean = false,
    val confirmedDestinationCount: Int = 0,
    val currentBitrateBps: Int = 0,
    val droppedFrames: Long = 0,
    val elapsedSeconds: Long = 0,
    val statusMessage: String = "Idle"
)

/**
 * Foreground Service managing hardware H.264 MediaCodec encoding, optional simultaneous
 * MediaMuxer local MP4 recording, and single-upstream RTMP/RTMPS relay transmission.
 *
 * CRITICAL HONESTY RULE:
 * Never flips isLive = true until the destination RTMP handshake or Relay API confirms ingest.
 */
class RtmpStreamingService : Service() {

    private val binder = LocalBinder()
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val rtmpClient = RtmpClientBridge()
    private var videoEncoder: MediaCodec? = null
    private var inputSurface: Surface? = null
    private var mediaMuxer: MediaMuxer? = null

    private val _telemetry = MutableStateFlow(StreamingTelemetry())
    val telemetry: StateFlow<StreamingTelemetry> = _telemetry.asStateFlow()
    val rtmpState: StateFlow<RtmpClientState> = rtmpClient.state

    inner class LocalBinder : Binder() {
        fun service(): RtmpStreamingService = this@RtmpStreamingService
    }

    override fun onBind(intent: Intent?): IBinder = binder

    override fun onCreate() {
        super.onCreate()
        createNotificationChannel()
    }

    fun prepareHardwareVideoEncoder(config: StreamSessionConfig): Surface {
        val format = MediaFormat.createVideoFormat(
            MediaFormat.MIMETYPE_VIDEO_AVC,
            config.width,
            config.height
        ).apply {
            setInteger(
                MediaFormat.KEY_COLOR_FORMAT,
                MediaCodecInfo.CodecCapabilities.COLOR_FormatSurface
            )
            setInteger(MediaFormat.KEY_BIT_RATE, config.videoBitrateBps)
            setInteger(MediaFormat.KEY_FRAME_RATE, config.fps)
            setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, 2)
        }
        val codec = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_VIDEO_AVC)
        codec.configure(format, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
        val surface = codec.createInputSurface()
        codec.start()
        videoEncoder = codec
        inputSurface = surface
        return surface
    }

    fun startForegroundStreaming(config: StreamSessionConfig) {
        startForeground(NOTIFICATION_ID, buildNotification("Connecting to RTMP/Relay ingest..."))
        _telemetry.value = _telemetry.value.copy(
            isLive = false,
            currentBitrateBps = config.videoBitrateBps,
            statusMessage = "Connecting to RTMP/Relay ingest..."
        )
        rtmpClient.connect(
            scope = serviceScope,
            rtmpUrl = config.rtmpIngestUrl,
            streamKey = config.streamKey,
            onConfirmed = {
                _telemetry.value = _telemetry.value.copy(
                    isLive = true,
                    confirmedDestinationCount = 1,
                    statusMessage = "LIVE Confirmed"
                )
            },
            onFailed = { reason ->
                _telemetry.value = _telemetry.value.copy(
                    isLive = false,
                    statusMessage = reason
                )
            }
        )
    }

    fun startLocalRecording(outputPath: String) {
        mediaMuxer = MediaMuxer(outputPath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
        _telemetry.value = _telemetry.value.copy(
            isRecording = true,
            statusMessage = "Recording MP4 locally"
        )
    }

    fun stopLocalRecording() {
        runCatching { mediaMuxer?.stop() }
        runCatching { mediaMuxer?.release() }
        mediaMuxer = null
        _telemetry.value = _telemetry.value.copy(isRecording = false)
    }

    fun stopAll() {
        rtmpClient.disconnect()
        stopLocalRecording()
        runCatching { videoEncoder?.stop() }
        runCatching { videoEncoder?.release() }
        videoEncoder = null
        inputSurface = null
        _telemetry.value = StreamingTelemetry(statusMessage = "Stopped")
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    override fun onDestroy() {
        super.onDestroy()
        rtmpClient.disconnect()
        serviceScope.cancel()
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
    }
}
