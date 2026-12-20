package com.multilivestudiopro.app.ui

import android.app.Application
import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.Uri
import android.os.Environment
import android.os.StatFs
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.multilivestudiopro.app.MultiLiveApp
import com.multilivestudiopro.app.core.audio.AudioInputSource
import com.multilivestudiopro.app.core.audio.AudioMixerEngine
import com.multilivestudiopro.app.core.audio.AudioMixerState
import com.multilivestudiopro.app.core.mixer.CameraSource
import com.multilivestudiopro.app.core.mixer.TransitionMode
import com.multilivestudiopro.app.core.monitor.HardwareSnapshot
import com.multilivestudiopro.app.core.platforms.AutoBroadcastResult
import com.multilivestudiopro.app.core.platforms.IntegrationStatus
import com.multilivestudiopro.app.core.platforms.PlatformAccountState
import com.multilivestudiopro.app.core.platforms.PlatformType
import com.multilivestudiopro.app.core.streaming.RtmpStreamingService
import com.multilivestudiopro.app.core.streaming.StreamSessionConfig
import com.multilivestudiopro.app.core.usb.UsbCaptureCardState
import com.multilivestudiopro.app.data.preset.BroadcastPreset
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.io.File

class StudioViewModel(application: Application) : AndroidViewModel(application) {

    private val app = application as MultiLiveApp
    val usbManager = app.usbCaptureManager
    val hardwareMonitor = app.hardwareMonitor
    val keystoreManager = app.keystoreManager
    val platformIntegrations = app.platformIntegrations
    val presetRepository = app.presetRepository

    val audioEngine = AudioMixerEngine()
    val audioState: StateFlow<AudioMixerState> = audioEngine.state
    val usbCards: StateFlow<List<UsbCaptureCardState>> = usbManager.cards

    private val _activeCamera = MutableStateFlow(CameraSource.PHONE)
    val activeCamera: StateFlow<CameraSource> = _activeCamera.asStateFlow()

    private val _previousCamera = MutableStateFlow(CameraSource.CAM1)
    val previousCamera: StateFlow<CameraSource> = _previousCamera.asStateFlow()

    private val _fullScreenCamera = MutableStateFlow<CameraSource?>(null)
    val fullScreenCamera: StateFlow<CameraSource?> = _fullScreenCamera.asStateFlow()

    private val _activeSheet = MutableStateFlow(StudioSheet.NONE)
    val activeSheet: StateFlow<StudioSheet> = _activeSheet.asStateFlow()

    private val _logo = MutableStateFlow(StudioLogoState())
    val logo: StateFlow<StudioLogoState> = _logo.asStateFlow()

    private val _textItems = MutableStateFlow(
        listOf(
            StudioTextItem(
                id = "t_main",
                enabled = false,
                text = "ถ่ายทอดสด Multi Live Studio Pro",
                fontStyleName = "Sans Bold",
                textSizeSp = 15f,
                textColorHex = 0xFFFFFFFFL,
                bgColorHex = 0xFF07090DL,
                bgOpacity = 0.72f,
                xFraction = 0.04f,
                yFraction = 0.76f
            ),
            StudioTextItem(
                id = "t_sub",
                enabled = false,
                text = "สถานที่ / ชื่อผู้สนับสนุน",
                fontStyleName = "Sans Regular",
                textSizeSp = 12f,
                textColorHex = 0xFFE5E7EBL,
                bgColorHex = 0xFF10141BL,
                bgOpacity = 0.65f,
                xFraction = 0.04f,
                yFraction = 0.87f
            )
        )
    )
    val textItems: StateFlow<List<StudioTextItem>> = _textItems.asStateFlow()

    private val _commentConfig = MutableStateFlow(StudioCommentOverlayConfig())
    val commentConfig: StateFlow<StudioCommentOverlayConfig> = _commentConfig.asStateFlow()

    private val _quality = MutableStateFlow(StudioQualityState())
    val quality: StateFlow<StudioQualityState> = _quality.asStateFlow()

    private val _recordState = MutableStateFlow(StudioRecordState(freeStorageGb = readFreeStorageGb()))
    val recordState: StateFlow<StudioRecordState> = _recordState.asStateFlow()

    private val _liveState = MutableStateFlow(StudioLiveState())
    val liveState: StateFlow<StudioLiveState> = _liveState.asStateFlow()

    private val _hardware = MutableStateFlow(hardwareMonitor.sample())
    val hardware: StateFlow<HardwareSnapshot> = _hardware.asStateFlow()

    private val _platforms = MutableStateFlow(platformIntegrations.getInitialStates())
    val platforms: StateFlow<List<PlatformAccountState>> = _platforms.asStateFlow()

    private val _authNotice = MutableStateFlow<String?>(null)
    val authNotice: StateFlow<String?> = _authNotice.asStateFlow()

    private val _broadcastResults = MutableStateFlow<List<AutoBroadcastResult>>(emptyList())
    val broadcastResults: StateFlow<List<AutoBroadcastResult>> = _broadcastResults.asStateFlow()

    private val _isCreatingBroadcasts = MutableStateFlow(false)
    val isCreatingBroadcasts: StateFlow<Boolean> = _isCreatingBroadcasts.asStateFlow()

    private val _relayBaseUrl = MutableStateFlow(platformIntegrations.getRelayBaseUrl())
    val relayBaseUrl: StateFlow<String> = _relayBaseUrl.asStateFlow()

    init {
        // Observe REAL RTMP/RTMPS engine telemetry (honest LIVE state & error reporting!)
        viewModelScope.launch {
            RtmpStreamingService.liveTelemetry.collect { tel ->
                _liveState.value = _liveState.value.copy(
                    isLiveConfirmed = tel.isLive,
                    isConnecting = tel.isConnecting,
                    statusBanner = if (tel.statusMessage == "Idle") _liveState.value.statusBanner else tel.statusMessage,
                    elapsedSec = if (!tel.isLive) 0L else _liveState.value.elapsedSec
                )
            }
        }
        // Hydrate Page/Channel lists for already-remembered logins when reopening the app
        viewModelScope.launch {
            _platforms.value.filter { it.connected && it.platform != PlatformType.CUSTOM_RTMP }.forEach { p ->
                loadTargetsFor(p.platform)
            }
        }
        viewModelScope.launch {
            while (true) {
                _hardware.value = hardwareMonitor.sample()
                refreshNetworkStatus()
                if (_recordState.value.isRecording) {
                    _recordState.value = _recordState.value.copy(
                        elapsedSec = _recordState.value.elapsedSec + 2L,
                        freeStorageGb = readFreeStorageGb()
                    )
                }
                if (_liveState.value.isLiveConfirmed) {
                    _liveState.value = _liveState.value.copy(
                        elapsedSec = _liveState.value.elapsedSec + 2L
                    )
                }
                delay(2000L)
            }
        }
    }

    fun switchCamera(target: CameraSource) {
        if (target == _activeCamera.value) return
        _previousCamera.value = _activeCamera.value
        _activeCamera.value = target
        if (!audioState.value.lockAudioSource) {
            val mapped = when (target) {
                CameraSource.CAM1 -> AudioInputSource.CAM1_UAC
                CameraSource.CAM2 -> AudioInputSource.CAM2_UAC
                CameraSource.CAM3 -> AudioInputSource.CAM3_UAC
                CameraSource.PHONE -> AudioInputSource.PHONE_MIC
            }
            audioEngine.setSource(mapped)
        }
    }

    fun openFullScreen(source: CameraSource?) {
        _fullScreenCamera.value = source
    }

    fun openSheet(sheet: StudioSheet) {
        _activeSheet.value = sheet
        if (sheet == StudioSheet.RECORD) {
            _recordState.value = _recordState.value.copy(freeStorageGb = readFreeStorageGb())
        }
        if (sheet == StudioSheet.GO_LIVE) {
            refreshNetworkStatus()
            _broadcastResults.value = emptyList()
        }
    }

    fun closeSheet() {
        _activeSheet.value = StudioSheet.NONE
    }

    // --- Logo Overlay ---
    fun setLogoUri(uri: Uri?) {
        _logo.value = _logo.value.copy(uri = uri, enabled = uri != null)
    }

    fun updateLogo(transform: (StudioLogoState) -> StudioLogoState) {
        _logo.value = transform(_logo.value)
    }

    // --- Text Overlays ---
    fun addTextItem(text: String) {
        val next = StudioTextItem(
            id = "t_${System.currentTimeMillis()}",
            enabled = true,
            text = text.ifBlank { "ข้อความใหม่" },
            yFraction = (0.18f + (_textItems.value.size % 5) * 0.12f).coerceAtMost(0.84f)
        )
        _textItems.value = _textItems.value + next
    }

    fun updateTextItem(id: String, transform: (StudioTextItem) -> StudioTextItem) {
        _textItems.value = _textItems.value.map { if (it.id == id) transform(it) else it }
    }

    fun deleteTextItem(id: String) {
        _textItems.value = _textItems.value.filterNot { it.id == id }
    }

    // --- Comments ---
    fun updateCommentConfig(transform: (StudioCommentOverlayConfig) -> StudioCommentOverlayConfig) {
        _commentConfig.value = transform(_commentConfig.value)
    }

    // --- Quality ---
    fun updateQuality(transform: (StudioQualityState) -> StudioQualityState) {
        _quality.value = transform(_quality.value)
    }

    fun toggleTransitionMode() {
        val next = if (_quality.value.transitionMode == TransitionMode.CUT) {
            TransitionMode.FADE
        } else {
            TransitionMode.CUT
        }
        _quality.value = _quality.value.copy(transitionMode = next)
    }

    // --- Audio ---
    fun toggleAudioEngine() {
        if (audioState.value.running) {
            audioEngine.stop()
        } else {
            runCatching {
                audioEngine.start(viewModelScope) { _, _, _ -> /* Wired to AAC encoder inside ForegroundService */ }
            }
        }
    }

    // --- Recording ---
    fun toggleRecording() {
        if (_recordState.value.isRecording) {
            _recordState.value = _recordState.value.copy(
                isRecording = false,
                lastMessage = "Recording stopped (wire MediaMuxer encoder drain inside RtmpStreamingService for final MP4 output)"
            )
        } else {
            val freeGb = readFreeStorageGb()
            if (freeGb < 0.5) {
                _recordState.value = _recordState.value.copy(
                    lastMessage = "พื้นที่ว่างเหลือน้อย (< 0.5 GB) ไม่สามารถเริ่มบันทึกได้"
                )
                return
            }
            _recordState.value = _recordState.value.copy(
                isRecording = true,
                elapsedSec = 0L,
                freeStorageGb = freeGb,
                lastMessage = "Session timer active · Connect GL encoder surface to write MP4 into ${_recordState.value.outputFolderLabel}"
            )
        }
    }

    fun setIncludeAudioInRecording(include: Boolean) {
        _recordState.value = _recordState.value.copy(includeAudio = include)
    }

    fun setRecordingResolution(res: String) {
        _recordState.value = _recordState.value.copy(resolution = res)
    }

    // --- Zero-Key Multi-Platform OAuth & Remembered Accounts ---
    fun clearAuthNotice() {
        _authNotice.value = null
    }

    fun setAuthNotice(message: String) {
        _authNotice.value = message
    }

    fun saveRelayBaseUrl(url: String) {
        platformIntegrations.setRelayBaseUrl(url)
        _relayBaseUrl.value = platformIntegrations.getRelayBaseUrl()
        _authNotice.value = "บันทึก Server URL เรียบร้อยแล้ว: ${_relayBaseUrl.value}"
    }

    fun attemptOAuthLogin(platform: PlatformType, onOpenUrl: (String) -> Unit) {
        viewModelScope.launch {
            _authNotice.value = "กำลังตรวจสอบการเชื่อมต่อกับเซิร์ฟเวอร์ล็อกอิน ${platform.displayName}..."
            val probe = platformIntegrations.checkOAuthReadiness(platform)
            if (probe.canLaunchBrowser && probe.loginUrl.isNotBlank()) {
                _authNotice.value = null
                onOpenUrl(probe.loginUrl)
            } else {
                _authNotice.value = probe.message
            }
        }
    }

    fun handleOAuthCallback(
        platformSlug: String,
        status: String,
        sessionToken: String,
        accountName: String,
        liveCapable: Boolean
    ) {
        val type = PlatformType.entries.find { it.oauthSlug == platformSlug } ?: return
        if (status == "connected" && sessionToken.isNotBlank()) {
            platformIntegrations.saveOAuthCallback(type, sessionToken, accountName, liveCapable)
            refreshPlatforms()
            _authNotice.value = "ล็อกอิน ${type.displayName} สำเร็จและจำบัญชีไว้แล้ว · กลับมาหน้าเลือกแพลตฟอร์มเรียบร้อย"
            viewModelScope.launch { loadTargetsFor(type) }
        } else {
            _authNotice.value = "ล็อกอิน ${type.displayName} ไม่สำเร็จ กรุณาลองใหม่"
        }
    }

    fun loadTargetsFor(platform: PlatformType) {
        viewModelScope.launch {
            platformIntegrations.fetchTargets(platform).onSuccess { targets ->
                _platforms.value = _platforms.value.map { item ->
                    if (item.platform != platform) item else {
                        val chosenId = item.selectedTargetId ?: targets.firstOrNull()?.id
                        val chosenName = item.selectedTargetName ?: targets.firstOrNull()?.name
                        item.copy(
                            targets = targets,
                            selectedTargetId = chosenId,
                            selectedTargetName = chosenName,
                            detailMessage = if (!chosenName.isNullOrBlank()) {
                                "จำบัญชีแล้ว · เลือกไว้: $chosenName (สร้างไลฟ์อัตโนมัติ)"
                            } else item.detailMessage
                        )
                    }
                }
            }
        }
    }

    fun selectPlatformTarget(platform: PlatformType, targetId: String, targetName: String) {
        viewModelScope.launch {
            platformIntegrations.selectTarget(platform, targetId, targetName)
            _platforms.value = _platforms.value.map { item ->
                if (item.platform != platform) item else item.copy(
                    selectedTargetId = targetId,
                    selectedTargetName = targetName,
                    detailMessage = "จำบัญชีแล้ว · เลือกไว้: $targetName (สร้างไลฟ์อัตโนมัติ)"
                )
            }
        }
    }

    fun logoutPlatform(platform: PlatformType) {
        viewModelScope.launch {
            platformIntegrations.logoutPlatform(platform)
            refreshPlatforms()
            _authNotice.value = "ออกจากระบบ ${platform.displayName} แล้ว (แอปอื่นที่ล็อกอินไว้ยังคงอยู่ปกติ)"
        }
    }

    fun refreshPlatforms() {
        _platforms.value = platformIntegrations.getInitialStates().map { fresh ->
            val old = _platforms.value.find { it.platform == fresh.platform }
            if (old != null && old.targets.isNotEmpty() && fresh.connected) {
                fresh.copy(targets = old.targets)
            } else fresh
        }
    }

    fun togglePlatformSelection(platformName: String) {
        val nextList = _platforms.value.map {
            if (it.platform.name == platformName) it.copy(selected = !it.selected) else it
        }
        _platforms.value = nextList
        keystoreManager.saveSelectedPlatforms(nextList.filter { it.selected }.map { it.platform.name }.toSet())
    }

    fun setAllPlatformsSelected(selected: Boolean) {
        val nextList = _platforms.value.map {
            // Only select social apps that are already logged in, or Custom RTMP backup
            val canSelect = !selected || it.platform == PlatformType.CUSTOM_RTMP || it.connected
            it.copy(selected = selected && canSelect)
        }
        _platforms.value = nextList
        keystoreManager.saveSelectedPlatforms(nextList.filter { it.selected }.map { it.platform.name }.toSet())
    }

    /** Creates live broadcasts independently for every selected platform (one failure NEVER stops others!) */
    fun createAutoBroadcastsForSelected(title: String) {
        val selected = _platforms.value.filter { it.selected }
        if (selected.isEmpty()) return
        viewModelScope.launch {
            _isCreatingBroadcasts.value = true
            val deferred = selected.map { p ->
                async { platformIntegrations.createAutoBroadcast(p.platform, title) }
            }
            val results = deferred.awaitAll()
            _broadcastResults.value = results
            _platforms.value = _platforms.value.map { item ->
                val res = results.find { it.platform == item.platform } ?: return@map item
                when {
                    res.ok -> item.copy(lastError = null, status = IntegrationStatus.CONNECTED_READY, detailMessage = res.message)
                    res.integrationPending -> item.copy(lastError = null, status = IntegrationStatus.INTEGRATION_PENDING, detailMessage = res.message)
                    else -> item.copy(lastError = res.message, status = IntegrationStatus.DISCONNECTED, detailMessage = res.message)
                }
            }
            val dropped = results.filter { !it.ok && !it.integrationPending }
            if (dropped.isNotEmpty()) {
                val droppedNames = dropped.joinToString(", ") { it.platform.displayName }
                _liveState.value = _liveState.value.copy(
                    statusBanner = "$droppedNames หลุด/มีปัญหา — แพลตฟอร์มที่เหลือยังดำเนินการต่อได้"
                )
            }
            _isCreatingBroadcasts.value = false
        }
    }

    fun applyPreset(preset: BroadcastPreset) {
        val cam = runCatching { CameraSource.valueOf(preset.defaultCamera) }.getOrDefault(CameraSource.PHONE)
        _activeCamera.value = cam
        _quality.value = _quality.value.copy(
            resolution = preset.resolution,
            fps = preset.fps,
            defaultCamera = cam
        )
        val nextList = _platforms.value.map {
            it.copy(selected = preset.platforms.contains(it.platform.name) && (it.platform == PlatformType.CUSTOM_RTMP || it.connected))
        }
        _platforms.value = nextList
        keystoreManager.saveSelectedPlatforms(nextList.filter { it.selected }.map { it.platform.name }.toSet())
    }

    fun hasCustomRtmpConfigured(): Boolean {
        val url = keystoreManager.getSecret(com.multilivestudiopro.app.core.security.KeystoreManager.KEY_CUSTOM_RTMP_URL).orEmpty()
        val key = keystoreManager.getSecret(com.multilivestudiopro.app.core.security.KeystoreManager.KEY_CUSTOM_STREAM_KEY).orEmpty()
        return RtmpStreamingService.hasValidStreamConfig(url, key)
    }

    /** Starts REAL H.264/AAC RTMP/RTMPS live stream directly from this phone via RootEncoder! */
    fun startDirectRtmpLive(): Boolean {
        val url = keystoreManager.getSecret(com.multilivestudiopro.app.core.security.KeystoreManager.KEY_CUSTOM_RTMP_URL).orEmpty()
        val key = keystoreManager.getSecret(com.multilivestudiopro.app.core.security.KeystoreManager.KEY_CUSTOM_STREAM_KEY).orEmpty()
        if (RtmpStreamingService.buildRtmpEndpoint(url, key) == null) {
            _liveState.value = _liveState.value.copy(
                statusBanner = "ยังไม่ได้ตั้งค่า RTMP URL (ไปที่แท็บ Platforms → RTMP แล้วกดบันทึก)"
            )
            return false
        }
        if (!RtmpStreamingService.hasValidStreamConfig(url, key)) {
            _liveState.value = _liveState.value.copy(
                statusBanner = "ยังไม่ได้ใส่ Stream Key! คัดลอก Stream Key จาก Facebook Live Producer / YouTube Studio แล้วกดบันทึกก่อนครับ"
            )
            return false
        }

        val q = _quality.value
        val (w, h) = when (q.resolution) {
            "480p" -> if (q.isLandscapeOutput) 848 to 480 else 480 to 848
            "1080p" -> if (q.isLandscapeOutput) 1920 to 1080 else 1080 to 1920
            else -> if (q.isLandscapeOutput) 1280 to 720 else 720 to 1280
        }

        _liveState.value = _liveState.value.copy(
            isConnecting = true,
            isLiveConfirmed = false,
            elapsedSec = 0L,
            statusBanner = "กำลังเริ่มสตรีม RTMP..."
        )
        RtmpStreamingService.start(
            context = app,
            config = StreamSessionConfig(
                width = w,
                height = h,
                fps = q.fps.coerceIn(15, 30),
                videoBitrateBps = (q.videoBitrateKbps.coerceIn(1000, 4500)) * 1000,
                audioBitrateBps = 128_000,
                rtmpIngestUrl = url,
                streamKey = key,
                isLandscape = q.isLandscapeOutput
            )
        )
        return true
    }

    fun stopLiveSession() {
        RtmpStreamingService.stop(app)
        _liveState.value = _liveState.value.copy(
            isLiveConfirmed = false,
            isConnecting = false,
            elapsedSec = 0L,
            statusBanner = "Stopped"
        )
    }

    fun refreshNetworkStatus() {
        val cm = app.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        val active = cm.activeNetwork
        val caps = active?.let { cm.getNetworkCapabilities(it) }
        val connected = caps?.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) == true
        val typeLabel = when {
            caps == null -> "Offline"
            caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> "Wi-Fi"
            caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> "Mobile Data"
            caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) -> "Ethernet"
            else -> "Online"
        }
        _liveState.value = _liveState.value.copy(
            networkConnected = connected,
            networkTypeLabel = typeLabel
        )
    }

    private fun readFreeStorageGb(): Double {
        return runCatching {
            val dir: File = app.getExternalFilesDir(Environment.DIRECTORY_MOVIES) ?: app.filesDir
            val stat = StatFs(dir.path)
            val bytes = stat.availableBlocksLong * stat.blockSizeLong
            bytes.toDouble() / (1024.0 * 1024.0 * 1024.0)
        }.getOrDefault(0.0)
    }

    override fun onCleared() {
        super.onCleared()
        audioEngine.stop()
    }
}
