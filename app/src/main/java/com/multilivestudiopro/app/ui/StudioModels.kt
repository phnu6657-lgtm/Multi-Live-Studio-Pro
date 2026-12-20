package com.multilivestudiopro.app.ui

import android.net.Uri
import com.multilivestudiopro.app.core.mixer.CameraSource
import com.multilivestudiopro.app.core.mixer.TransitionMode

enum class StudioSheet {
    NONE,
    LOGO,
    TEXT,
    COMMENTS,
    AUDIO,
    RECORD,
    SETTINGS,
    GO_LIVE,
    USB_INSPECTOR
}

data class StudioLogoState(
    val enabled: Boolean = false,
    val uri: Uri? = null,
    val xFraction: Float = 0.04f,
    val yFraction: Float = 0.08f,
    val sizeDp: Float = 84f,
    val opacity: Float = 1.0f,
    val rotationDeg: Float = 0f
)

data class StudioTextItem(
    val id: String,
    val enabled: Boolean = true,
    val text: String,
    val fontStyleName: String = "Sans Bold",
    val textSizeSp: Float = 16f,
    val textColorHex: Long = 0xFFFFFFFFL,
    val bgColorHex: Long = 0xFF07090DL,
    val bgOpacity: Float = 0.72f,
    val opacity: Float = 1.0f,
    val xFraction: Float = 0.04f,
    val yFraction: Float = 0.78f
)

data class StudioCommentOverlayConfig(
    val visibleOnAir: Boolean = false,
    val previewGuide: Boolean = false,
    val filterPlatform: String = "ALL",
    val enableFacebook: Boolean = true,
    val enableTikTok: Boolean = true,
    val enableYouTube: Boolean = true,
    val fontSizeSp: Float = 13f,
    val textColorHex: Long = 0xFFF3F6FAL,
    val position: String = "Bottom Left",
    val opacity: Float = 0.85f,
    val maxMessages: Int = 4,
    val scrollSpeed: Int = 2
)

data class StudioQualityState(
    val resolution: String = "720p",
    val fps: Int = 30,
    val videoBitrateKbps: Int = 3500,
    val audioBitrateKbps: Int = 128,
    val isLandscapeOutput: Boolean = true,
    val adaptiveBitrate: Boolean = true,
    val lowResourceMode: Boolean = false,
    val defaultCamera: CameraSource = CameraSource.PHONE,
    val transitionMode: TransitionMode = TransitionMode.FADE,
    val fadeDurationMs: Int = 450
)

data class StudioRecordState(
    val isRecording: Boolean = false,
    val elapsedSec: Long = 0L,
    val includeAudio: Boolean = true,
    val resolution: String = "720p",
    val freeStorageGb: Double = 0.0,
    val outputFolderLabel: String = "Movies/MultiLiveStudioPro",
    val lastMessage: String? = null
)

data class StudioLiveState(
    val isLiveConfirmed: Boolean = false,
    val isConnecting: Boolean = false,
    val elapsedSec: Long = 0L,
    val networkConnected: Boolean = false,
    val networkTypeLabel: String = "Checking",
    val statusBanner: String? = null
)
