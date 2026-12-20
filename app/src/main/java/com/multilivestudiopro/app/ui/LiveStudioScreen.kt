package com.multilivestudiopro.app.ui

import android.Manifest
import android.app.Activity
import android.content.pm.ActivityInfo
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.graphics.SurfaceTexture
import android.os.Build
import android.view.TextureView
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.view.PreviewView
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.multilivestudiopro.app.core.camera.PhoneCameraManager
import com.multilivestudiopro.app.core.mixer.CameraSource
import com.multilivestudiopro.app.core.mixer.TransitionMode
import com.multilivestudiopro.app.core.streaming.RtmpStreamingService
import com.multilivestudiopro.app.core.usb.UsbCaptureCardState
import com.multilivestudiopro.app.ui.theme.StudioColors
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable
fun LiveStudioScreen(vm: StudioViewModel) {
    val context = LocalContext.current
    val activity = context as? Activity
    val lifecycleOwner = LocalLifecycleOwner.current
    val configuration = LocalConfiguration.current
    val isLandscape = configuration.orientation == Configuration.ORIENTATION_LANDSCAPE

    val activeCam by vm.activeCamera.collectAsState()
    val prevCam by vm.previousCamera.collectAsState()
    val usbCards by vm.usbCards.collectAsState()
    val logo by vm.logo.collectAsState()
    val textItems by vm.textItems.collectAsState()
    val commentConfig by vm.commentConfig.collectAsState()
    val quality by vm.quality.collectAsState()
    val audio by vm.audioState.collectAsState()
    val recordState by vm.recordState.collectAsState()
    val liveState by vm.liveState.collectAsState()
    val activeSheet by vm.activeSheet.collectAsState()
    val fullScreenCam by vm.fullScreenCamera.collectAsState()

    val phoneCameraManager = remember { PhoneCameraManager(context) }
    val phoneCamState by phoneCameraManager.state.collectAsState()
    var previewViewRef by remember { mutableStateOf<PreviewView?>(null) }

    var hasCameraPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
                PackageManager.PERMISSION_GRANTED
        )
    }
    var hasMicPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
                PackageManager.PERMISSION_GRANTED
        )
    }
    val scope = rememberCoroutineScope()
    var pendingStartLiveAfterPerm by remember { mutableStateOf(false) }

    val rtmpActive = liveState.isConnecting || liveState.isLiveConfirmed

    val launchRtmpAfterCameraRelease: () -> Unit = {
        scope.launch {
            phoneCameraManager.release()
            // Give CameraX/Camera2 HAL time to release the hardware camera on Redmi 14C
            delay(320L)
            vm.startDirectRtmpLive()
        }
    }

    val cameraPermLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted -> hasCameraPermission = granted }

    val livePermLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { perms ->
        val camOk = perms[Manifest.permission.CAMERA] ?: hasCameraPermission
        val micOk = perms[Manifest.permission.RECORD_AUDIO] ?: hasMicPermission
        hasCameraPermission = camOk
        hasMicPermission = micOk
        if (pendingStartLiveAfterPerm) {
            pendingStartLiveAfterPerm = false
            if (camOk && micOk) {
                launchRtmpAfterCameraRelease()
            }
        }
    }

    val startRtmpWithPermissions: () -> Unit = {
        val camOk = ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
        val micOk = ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
        hasCameraPermission = camOk
        hasMicPermission = micOk
        if (camOk && micOk) {
            launchRtmpAfterCameraRelease()
        } else {
            pendingStartLiveAfterPerm = true
            val needed = buildList {
                if (!camOk) add(Manifest.permission.CAMERA)
                if (!micOk) add(Manifest.permission.RECORD_AUDIO)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    add(Manifest.permission.POST_NOTIFICATIONS)
                }
            }.toTypedArray()
            livePermLauncher.launch(needed)
        }
    }

    // Keep CameraX bound in standby; release cleanly while RootEncoder RTMP owns the hardware camera!
    LaunchedEffect(hasCameraPermission, previewViewRef, rtmpActive) {
        if (rtmpActive) {
            phoneCameraManager.release()
            return@LaunchedEffect
        }
        val view = previewViewRef ?: return@LaunchedEffect
        if (hasCameraPermission) {
            phoneCameraManager.bind(lifecycleOwner, view.surfaceProvider)
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            RtmpStreamingService.detachPreviewSurface()
            phoneCameraManager.release()
        }
    }

    val togglePhoneOrientation: () -> Unit = {
        activity?.let { act ->
            if (isLandscape) {
                act.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
                vm.updateQuality { it.copy(isLandscapeOutput = false) }
            } else {
                act.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
                vm.updateQuality { it.copy(isLandscapeOutput = true) }
            }
        }
    }

    val isFullScreen = fullScreenCam != null
    val displayedCam = fullScreenCam ?: activeCam

    val monitorComposable: @Composable (Modifier) -> Unit = { mod ->
        ProgramMonitorCard(
            activeCam = displayedCam,
            prevCam = prevCam,
            usbCards = usbCards,
            hasCameraPermission = hasCameraPermission,
            zoomRatio = phoneCamState.zoomRatio,
            minZoom = phoneCamState.minZoom,
            maxZoom = phoneCamState.maxZoom.coerceAtLeast(phoneCamState.minZoom + 0.1f),
            exposureIndex = phoneCamState.exposureIndex,
            minExposure = phoneCamState.minExposure,
            maxExposure = phoneCamState.maxExposure,
            isRecording = recordState.isRecording,
            recordElapsedSec = recordState.elapsedSec,
            isLiveConfirmed = liveState.isLiveConfirmed,
            isConnecting = liveState.isConnecting,
            liveElapsedSec = liveState.elapsedSec,
            isFullScreen = isFullScreen,
            isSwitchingLens = phoneCamState.isSwitchingLens,
            logo = logo,
            textItems = textItems,
            commentConfig = commentConfig,
            onPreviewViewReady = { previewViewRef = it },
            onRequestCameraPermission = { cameraPermLauncher.launch(Manifest.permission.CAMERA) },
            onZoomChange = { phoneCameraManager.setZoomRatio(it) },
            onFlipLens = {
                if (rtmpActive) {
                    RtmpStreamingService.flipCamera()
                } else {
                    previewViewRef?.let { phoneCameraManager.switchCamera(lifecycleOwner, it.surfaceProvider) }
                }
            },
            onTapFocus = { nx, ny -> phoneCameraManager.triggerAutoFocus(nx, ny) },
            onExposureChange = { delta -> phoneCameraManager.setExposure(phoneCamState.exposureIndex + delta) },
            onOpenUsbInspector = { vm.openSheet(StudioSheet.USB_INSPECTOR) },
            onToggleFullScreen = {
                if (isFullScreen) vm.openFullScreen(null) else vm.openFullScreen(activeCam)
            },
            onTransformLogo = { dx, dy, zoom, rotDelta ->
                val safeZoom = if (zoom.isFinite()) zoom.coerceIn(0.5f, 2.0f) else 1f
                val safeRot = if (rotDelta.isFinite()) rotDelta else 0f
                vm.updateLogo { cur ->
                    cur.copy(
                        xFraction = (cur.xFraction + dx).coerceIn(0f, 0.88f),
                        yFraction = (cur.yFraction + dy).coerceIn(0f, 0.88f),
                        sizeDp = (cur.sizeDp * safeZoom).coerceIn(36f, 260f),
                        rotationDeg = (cur.rotationDeg + safeRot) % 360f
                    )
                }
            },
            onDragText = { id, dx, dy ->
                vm.updateTextItem(id) {
                    it.copy(
                        xFraction = (it.xFraction + dx).coerceIn(0f, 0.85f),
                        yFraction = (it.yFraction + dy).coerceIn(0f, 0.88f)
                    )
                }
            },
            modifier = mod
        )
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(StudioColors.Canvas)
    ) {
        if (isFullScreen) {
            // === TRUE FULL-SCREEN LIVE PREVIEW (same live surface — NEVER black!) ===
            monitorComposable(Modifier.fillMaxSize())
        } else if (isLandscape) {
            // === PRO LANDSCAPE BROADCAST CONTROL ROOM ===
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 10.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                // Main left monitor column (Zoom now lives directly inside the monitor!)
                Column(
                    modifier = Modifier.weight(1.75f).fillMaxHeight(),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    StudioTopHeader(
                        isLive = liveState.isLiveConfirmed,
                        liveSec = liveState.elapsedSec,
                        networkLabel = liveState.networkTypeLabel,
                        networkOk = liveState.networkConnected,
                        isLandscape = true,
                        onRotateClick = togglePhoneOrientation,
                        compact = true
                    )
                    val banner = liveState.statusBanner
                    if (!banner.isNullOrBlank() && banner != "Stopped" && banner != "Idle") {
                        Text(
                            banner,
                            color = if (liveState.isLiveConfirmed) StudioColors.OnAirGreenBright else Color(0xFFFCA5A5),
                            fontSize = 10.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    monitorComposable(Modifier.weight(1f).fillMaxWidth())
                }

                // Right vertical broadcast deck (compact + scrollable for any phone height)
                Column(
                    modifier = Modifier
                        .width(232.dp)
                        .fillMaxHeight()
                        .clip(RoundedCornerShape(12.dp))
                        .background(StudioColors.Surface)
                        .border(1.dp, StudioColors.Hairline, RoundedCornerShape(12.dp))
                        .verticalScroll(rememberScrollState())
                        .padding(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                        Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                            CameraPad(CameraSource.CAM1, activeCam, prevCam, usbCards, { vm.switchCamera(CameraSource.CAM1) }, { vm.openFullScreen(CameraSource.CAM1) }, Modifier.weight(1f), 44)
                            CameraPad(CameraSource.CAM2, activeCam, prevCam, usbCards, { vm.switchCamera(CameraSource.CAM2) }, { vm.openFullScreen(CameraSource.CAM2) }, Modifier.weight(1f), 44)
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                            CameraPad(CameraSource.CAM3, activeCam, prevCam, usbCards, { vm.switchCamera(CameraSource.CAM3) }, { vm.openFullScreen(CameraSource.CAM3) }, Modifier.weight(1f), 44)
                            CameraPad(CameraSource.PHONE, activeCam, prevCam, usbCards, { vm.switchCamera(CameraSource.PHONE) }, { vm.openFullScreen(CameraSource.PHONE) }, Modifier.weight(1f), 44)
                        }
                    }

                    TransitionButton(
                        mode = quality.transitionMode,
                        fadeMs = quality.fadeDurationMs,
                        onClick = { vm.toggleTransitionMode() },
                        modifier = Modifier.fillMaxWidth().height(32.dp)
                    )

                    Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                        Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                            ToolTile(Icons.Rounded.Image, "LOGO", logo.enabled && logo.uri != null, { vm.openSheet(StudioSheet.LOGO) }, Modifier.weight(1f), 42)
                            ToolTile(Icons.Rounded.TextFields, "TEXT", textItems.any { it.enabled }, { vm.openSheet(StudioSheet.TEXT) }, Modifier.weight(1f), 42)
                            ToolTile(Icons.Rounded.ChatBubbleOutline, "CMT", commentConfig.visibleOnAir, { vm.openSheet(StudioSheet.COMMENTS) }, Modifier.weight(1f), 42)
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                            ToolTile(if (audio.muted) Icons.Rounded.MicOff else Icons.Rounded.Mic, "AUDIO", audio.running && !audio.muted, { vm.openSheet(StudioSheet.AUDIO) }, Modifier.weight(1f), 42)
                            ToolTile(Icons.Rounded.FiberManualRecord, "REC", recordState.isRecording, { vm.openSheet(StudioSheet.RECORD) }, Modifier.weight(1f), 42)
                            ToolTile(Icons.Rounded.Tune, "SET", false, { vm.openSheet(StudioSheet.SETTINGS) }, Modifier.weight(1f), 42)
                        }
                    }

                    GoLiveButton(
                        isLive = liveState.isLiveConfirmed,
                        isConnecting = liveState.isConnecting,
                        onGoLive = { vm.openSheet(StudioSheet.GO_LIVE) },
                        onStop = { vm.stopLiveSession() },
                        modifier = Modifier.fillMaxWidth().height(44.dp)
                    )
                }
            }
        } else {
            // === PRO PORTRAIT STUDIO LAYOUT ===
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                StudioTopHeader(
                    isLive = liveState.isLiveConfirmed,
                    liveSec = liveState.elapsedSec,
                    networkLabel = liveState.networkTypeLabel,
                    networkOk = liveState.networkConnected,
                    isLandscape = false,
                    onRotateClick = togglePhoneOrientation,
                    compact = false
                )

                val banner = liveState.statusBanner
                if (!banner.isNullOrBlank() && banner != "Stopped") {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .background(StudioColors.LiveRed.copy(alpha = 0.2f))
                            .border(1.dp, StudioColors.LiveRedBright.copy(alpha = 0.6f), RoundedCornerShape(8.dp))
                            .padding(horizontal = 10.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Rounded.Warning, contentDescription = null, tint = StudioColors.LiveRedBright, modifier = Modifier.size(16.dp))
                        Text(banner, color = Color(0xFFFCA5A5), fontSize = 11.sp, fontWeight = FontWeight.Medium)
                    }
                }

                // Program Monitor (Zoom slider lives cleanly INSIDE the monitor!)
                monitorComposable(Modifier.weight(1f).fillMaxWidth())

                // 4-Camera Switcher Strip
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(7.dp)
                ) {
                    CameraSource.entries.forEach { src ->
                        CameraPad(
                            source = src,
                            activeCam = activeCam,
                            prevCam = prevCam,
                            usbCards = usbCards,
                            onSelect = { vm.switchCamera(src) },
                            onFullScreen = { vm.openFullScreen(src) },
                            modifier = Modifier.weight(1f),
                            heightDp = 58
                        )
                    }
                }

                // Studio Tool Strip (Logo / Text / Comments / Audio / Record / USB / Settings)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    ToolTile(Icons.Rounded.Image, "LOGO", logo.enabled && logo.uri != null, { vm.openSheet(StudioSheet.LOGO) }, Modifier.weight(1f))
                    ToolTile(Icons.Rounded.TextFields, "TEXT", textItems.any { it.enabled }, { vm.openSheet(StudioSheet.TEXT) }, Modifier.weight(1f))
                    ToolTile(Icons.Rounded.ChatBubbleOutline, "CMT", commentConfig.visibleOnAir, { vm.openSheet(StudioSheet.COMMENTS) }, Modifier.weight(1f))
                    ToolTile(if (audio.muted) Icons.Rounded.MicOff else Icons.Rounded.Mic, "AUDIO", audio.running && !audio.muted, { vm.openSheet(StudioSheet.AUDIO) }, Modifier.weight(1f))
                    ToolTile(Icons.Rounded.FiberManualRecord, "REC", recordState.isRecording, { vm.openSheet(StudioSheet.RECORD) }, Modifier.weight(1f))
                    ToolTile(Icons.Rounded.Usb, "USB", usbCards.isNotEmpty(), { vm.openSheet(StudioSheet.USB_INSPECTOR) }, Modifier.weight(1f))
                    ToolTile(Icons.Rounded.Tune, "SET", false, { vm.openSheet(StudioSheet.SETTINGS) }, Modifier.weight(1f))
                }

                // Bottom Transition + GO LIVE / STOP LIVE bar
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    TransitionButton(
                        mode = quality.transitionMode,
                        fadeMs = quality.fadeDurationMs,
                        onClick = { vm.toggleTransitionMode() },
                        modifier = Modifier.weight(0.9f).height(50.dp)
                    )
                    GoLiveButton(
                        isLive = liveState.isLiveConfirmed,
                        isConnecting = liveState.isConnecting,
                        onGoLive = { vm.openSheet(StudioSheet.GO_LIVE) },
                        onStop = { vm.stopLiveSession() },
                        modifier = Modifier.weight(1.6f).height(50.dp)
                    )
                }
            }
        }
    }

    // Modal Bottom Sheets for every studio tool
    StudioSheetHost(
        sheet = activeSheet,
        vm = vm,
        onStartDirectRtmp = startRtmpWithPermissions,
        onDismiss = { vm.closeSheet() }
    )
}

@Composable
private fun StudioTopHeader(
    isLive: Boolean,
    liveSec: Long,
    networkLabel: String,
    networkOk: Boolean,
    isLandscape: Boolean,
    onRotateClick: () -> Unit,
    compact: Boolean
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(if (compact) 36.dp else 42.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column {
            Text(
                text = "MULTI LIVE STUDIO PRO",
                color = StudioColors.TextPrimary,
                fontSize = if (compact) 13.sp else 15.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 0.6.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = "${if (isLive) "LIVE ${formatElapsed(liveSec)}" else "STANDBY 00:00:00"} · $networkLabel",
                color = if (isLive) StudioColors.LiveRedBright else if (networkOk) StudioColors.TextSecondary else StudioColors.WarnAmberBright,
                fontSize = 10.sp
            )
        }

        Box(
            modifier = Modifier
                .clip(RoundedCornerShape(8.dp))
                .background(StudioColors.SurfaceElevated)
                .border(1.dp, StudioColors.Hairline, RoundedCornerShape(8.dp))
                .clickable { onRotateClick() }
                .padding(horizontal = 10.dp, vertical = 6.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Icon(
                    Icons.Rounded.ScreenRotation,
                    contentDescription = "Rotate orientation",
                    tint = StudioColors.ActionBlueBright,
                    modifier = Modifier.size(15.dp)
                )
                Text(
                    text = if (isLandscape) "9:16" else "16:9",
                    color = StudioColors.TextPrimary,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }
    }
}

@Composable
private fun ProgramMonitorCard(
    activeCam: CameraSource,
    prevCam: CameraSource,
    usbCards: List<UsbCaptureCardState>,
    hasCameraPermission: Boolean,
    zoomRatio: Float,
    minZoom: Float,
    maxZoom: Float,
    exposureIndex: Int,
    minExposure: Int,
    maxExposure: Int,
    isRecording: Boolean,
    recordElapsedSec: Long,
    isLiveConfirmed: Boolean,
    isConnecting: Boolean,
    liveElapsedSec: Long,
    isFullScreen: Boolean,
    isSwitchingLens: Boolean,
    logo: StudioLogoState,
    textItems: List<StudioTextItem>,
    commentConfig: StudioCommentOverlayConfig,
    onPreviewViewReady: (PreviewView) -> Unit,
    onRequestCameraPermission: () -> Unit,
    onZoomChange: (Float) -> Unit,
    onFlipLens: () -> Unit,
    onTapFocus: (Float, Float) -> Unit,
    onExposureChange: (Int) -> Unit,
    onOpenUsbInspector: () -> Unit,
    onToggleFullScreen: () -> Unit,
    onTransformLogo: (Float, Float, Float, Float) -> Unit,
    onDragText: (String, Float, Float) -> Unit,
    modifier: Modifier = Modifier
) {
    val cornerShape = if (isFullScreen) RoundedCornerShape(0.dp) else RoundedCornerShape(12.dp)
    val safeInsetModifier = if (isFullScreen) {
        Modifier.safeDrawingPadding()
    } else {
        Modifier
    }

    Box(
        modifier = modifier
            .clip(cornerShape)
            .background(StudioColors.Surface)
            .then(
                if (isFullScreen) Modifier
                else Modifier.border(
                    width = 2.dp,
                    color = if (isLiveConfirmed) StudioColors.LiveRed else StudioColors.OnAirGreen,
                    shape = cornerShape
                )
            )
            // Double-tap ANYWHERE on the monitor to expand OR minimize fullscreen!
            .pointerInput(activeCam, isFullScreen, isLiveConfirmed, isConnecting) {
                detectTapGestures(
                    onDoubleTap = { onToggleFullScreen() },
                    onTap = { offset ->
                        if (activeCam == CameraSource.PHONE && !isLiveConfirmed && !isConnecting) {
                            val nx = (offset.x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f)
                            val ny = (offset.y / size.height.coerceAtLeast(1)).coerceIn(0f, 1f)
                            onTapFocus(nx, ny)
                        }
                    }
                )
            }
    ) {
        // Use RtmpStreamingService TextureView preview when LIVE/CONNECTING; CameraX PreviewView in standby!
        if (hasCameraPermission && (isLiveConfirmed || isConnecting)) {
            AndroidView(
                factory = { ctx ->
                    TextureView(ctx).apply {
                        surfaceTextureListener = object : TextureView.SurfaceTextureListener {
                            override fun onSurfaceTextureAvailable(surface: SurfaceTexture, width: Int, height: Int) {
                                RtmpStreamingService.attachPreviewSurface(this@apply)
                            }
                            override fun onSurfaceTextureSizeChanged(surface: SurfaceTexture, width: Int, height: Int) = Unit
                            override fun onSurfaceTextureDestroyed(surface: SurfaceTexture): Boolean {
                                RtmpStreamingService.detachPreviewSurface()
                                return true
                            }
                            override fun onSurfaceTextureUpdated(surface: SurfaceTexture) = Unit
                        }
                        if (isAvailable) {
                            RtmpStreamingService.attachPreviewSurface(this)
                        }
                    }
                },
                modifier = Modifier
                    .fillMaxSize()
                    .alpha(if (activeCam == CameraSource.PHONE) 1f else 0f)
            )
        } else if (hasCameraPermission) {
            AndroidView(
                factory = { ctx ->
                    PreviewView(ctx).apply {
                        scaleType = PreviewView.ScaleType.FILL_CENTER
                        implementationMode = PreviewView.ImplementationMode.COMPATIBLE
                        onPreviewViewReady(this)
                    }
                },
                update = { onPreviewViewReady(it) },
                modifier = Modifier
                    .fillMaxSize()
                    .alpha(if (activeCam == CameraSource.PHONE) 1f else 0f)
            )
        }

        // Camera permission prompt or USB placeholder layered cleanly over hidden PreviewView
        if (activeCam == CameraSource.PHONE && !hasCameraPermission) {
            Column(
                modifier = Modifier.align(Alignment.Center).padding(20.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(Icons.Rounded.VideocamOff, contentDescription = null, tint = StudioColors.TextMuted, modifier = Modifier.size(36.dp))
                Text("ต้องอนุญาตสิทธิ์กล้องโทรศัพท์", color = Color.White, fontWeight = FontWeight.SemiBold)
                Button(
                    onClick = onRequestCameraPermission,
                    colors = ButtonDefaults.buttonColors(containerColor = StudioColors.ActionBlue),
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Text("เปิดกล้องโทรศัพท์")
                }
            }
        } else if (activeCam != CameraSource.PHONE) {
            val matched = usbCards.find { "CAM${it.slot}" == activeCam.name }
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(StudioColors.Surface),
                contentAlignment = Alignment.Center
            ) {
                Column(
                    modifier = Modifier.padding(20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(Icons.Rounded.Usb, contentDescription = null, tint = StudioColors.TextMuted, modifier = Modifier.size(34.dp))
                    Text(
                        if (matched != null) "${activeCam.name} · ${matched.productName}" else "${activeCam.name} · No Capture Card",
                        color = Color.White,
                        fontWeight = FontWeight.Bold,
                        fontSize = 15.sp
                    )
                    Text(
                        if (matched != null) {
                            "${matched.vendorIdHex}:${matched.productIdHex} · รอเปิด libmlsp_uvc.so เพื่อถอดรหัสภาพ HDMI"
                        } else {
                            "เสียบ HDMI Capture Card ผ่าน USB OTG Hub หรือกด PHONE"
                        },
                        color = StudioColors.TextSecondary,
                        fontSize = 12.sp
                    )
                    OutlinedButton(onClick = onOpenUsbInspector) {
                        Text("Inspect USB Bus", fontSize = 11.sp)
                    }
                }
            }
        }

        // Brief sleek indicator when flipping front/back lens
        if (isSwitchingLens && activeCam == CameraSource.PHONE) {
            Box(
                modifier = Modifier
                    .align(Alignment.Center)
                    .clip(RoundedCornerShape(10.dp))
                    .background(Color(0x9907090D))
                    .padding(horizontal = 12.dp, vertical = 6.dp)
            ) {
                Text("กำลังสลับกล้อง...", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
            }
        }

        // Real interactive Logo (pinch to resize/rotate + drag!), Text, and Comment Layout Overlays
        StudioOverlayLayer(
            logo = logo,
            textItems = textItems,
            commentConfig = commentConfig,
            onTransformLogo = onTransformLogo,
            onDragText = onDragText,
            modifier = Modifier.fillMaxSize()
        )

        // Overlay HUD padded cleanly inside status bar / notch / navigation bar when fullscreen!
        Box(
            modifier = Modifier
                .fillMaxSize()
                .then(safeInsetModifier)
        ) {
            // Top-left subtle broadcast tally scrim
            Row(
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(10.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .background(Color(0xB807090D))
                    .padding(horizontal = 9.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = if (isLiveConfirmed) "LIVE ${formatElapsed(liveElapsedSec)}" else "ON AIR · ${activeCam.name}",
                    color = if (isLiveConfirmed) StudioColors.LiveRedBright else StudioColors.OnAirGreenBright,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold
                )
                Text("·", color = StudioColors.TextMuted, fontSize = 11.sp)
                Text(
                    text = if (isFullScreen) "เคาะ 2 ครั้ง = ย่อ" else "เคาะ 2 ครั้ง = ขยาย",
                    color = StudioColors.TextSecondary,
                    fontSize = 10.sp
                )
            }

            // Top-right REC badge + Flip Lens + Fullscreen Expand/Collapse
            Row(
                modifier = Modifier.align(Alignment.TopEnd).padding(8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                if (isRecording) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(StudioColors.LiveRed)
                            .padding(horizontal = 8.dp, vertical = 4.dp)
                    ) {
                        Text("REC ${formatElapsed(recordElapsedSec)}", color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                    }
                }
                if (activeCam == CameraSource.PHONE && hasCameraPermission) {
                    MonitorIconButton(Icons.Rounded.Cameraswitch, "Flip lens", onFlipLens)
                }
                MonitorIconButton(
                    if (isFullScreen) Icons.Rounded.CloseFullscreen else Icons.Rounded.Fullscreen,
                    if (isFullScreen) "Exit full screen" else "Full screen",
                    onToggleFullScreen
                )
            }

            // Bottom overlay bar INSIDE the screen: Zoom Slider + Exposure EV
            if (activeCam == CameraSource.PHONE && hasCameraPermission) {
                Row(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                // Translucent in-screen Zoom control
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .height(34.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(Color(0xA607090D))
                        .padding(horizontal = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    IconButton(
                        onClick = { onZoomChange((zoomRatio - 0.25f).coerceAtLeast(minZoom)) },
                        modifier = Modifier.size(28.dp)
                    ) {
                        Icon(Icons.Rounded.Remove, contentDescription = "Zoom out", tint = Color.White, modifier = Modifier.size(16.dp))
                    }
                    Slider(
                        value = zoomRatio.coerceIn(minZoom, maxZoom),
                        onValueChange = onZoomChange,
                        valueRange = minZoom..maxZoom,
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(
                        onClick = { onZoomChange((zoomRatio + 0.25f).coerceAtMost(maxZoom)) },
                        modifier = Modifier.size(28.dp)
                    ) {
                        Icon(Icons.Rounded.Add, contentDescription = "Zoom in", tint = Color.White, modifier = Modifier.size(16.dp))
                    }
                    Text(
                        text = "${"%.1f".format(zoomRatio)}x",
                        color = Color.White,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(end = 4.dp)
                    )
                }

                // Compact EV control beside zoom
                Row(
                    modifier = Modifier
                        .height(34.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(Color(0xA607090D))
                        .padding(horizontal = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Text(
                        "−",
                        color = if (exposureIndex > minExposure) Color.White else StudioColors.TextMuted,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.clickable { onExposureChange(-1) }.padding(horizontal = 4.dp)
                    )
                    Text("EV$exposureIndex", color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.SemiBold)
                    Text(
                        "+",
                        color = if (exposureIndex < maxExposure) Color.White else StudioColors.TextMuted,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.clickable { onExposureChange(1) }.padding(horizontal = 4.dp)
                    )
                }
            }
        }
        }
    }
}

@Composable
private fun MonitorIconButton(icon: ImageVector, desc: String, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .size(34.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(Color(0xB807090D))
            .clickable { onClick() },
        contentAlignment = Alignment.Center
    ) {
        Icon(icon, contentDescription = desc, tint = Color.White, modifier = Modifier.size(18.dp))
    }
}

@Composable
private fun CameraPad(
    source: CameraSource,
    activeCam: CameraSource,
    prevCam: CameraSource,
    usbCards: List<UsbCaptureCardState>,
    onSelect: () -> Unit,
    onFullScreen: () -> Unit,
    modifier: Modifier = Modifier,
    heightDp: Int = 56
) {
    val isOnAir = activeCam == source
    val isPrev = prevCam == source && !isOnAir
    val isConnected = source == CameraSource.PHONE || usbCards.any { "CAM${it.slot}" == source.name }
    val borderColor = when {
        isOnAir -> StudioColors.OnAirGreen
        isPrev -> StudioColors.WarnAmber
        else -> StudioColors.Hairline
    }
    val bgColor = when {
        isOnAir -> StudioColors.OnAirGreenTint
        else -> StudioColors.SurfaceElevated
    }

    Box(
        modifier = modifier
            .height(heightDp.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(bgColor)
            .border(if (isOnAir) 2.dp else 1.dp, borderColor, RoundedCornerShape(10.dp))
            .clickable { onSelect() }
            .padding(horizontal = 8.dp, vertical = 6.dp)
    ) {
        Column(
            modifier = Modifier.align(Alignment.CenterStart),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = if (source == CameraSource.PHONE) "PHONE" else source.name.replace("CAM", "CAM "),
                color = if (isOnAir) StudioColors.OnAirGreenBright else Color.White,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1
            )
            Text(
                text = when {
                    isOnAir -> "ON AIR"
                    isPrev -> "PREV"
                    isConnected -> "READY"
                    else -> "USB OFF"
                },
                color = when {
                    isOnAir -> StudioColors.OnAirGreenBright
                    isPrev -> StudioColors.WarnAmberBright
                    isConnected -> StudioColors.TextSecondary
                    else -> StudioColors.TextMuted
                },
                fontSize = 9.sp,
                fontWeight = FontWeight.SemiBold
            )
        }
        Icon(
            Icons.Rounded.OpenInFull,
            contentDescription = "Fullscreen ${source.name}",
            tint = StudioColors.TextMuted,
            modifier = Modifier
                .align(Alignment.TopEnd)
                .size(14.dp)
                .clickable { onFullScreen() }
        )
    }
}

@Composable
private fun ToolTile(
    icon: ImageVector,
    label: String,
    active: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    heightDp: Int = 48
) {
    Column(
        modifier = modifier
            .height(heightDp.dp)
            .clip(RoundedCornerShape(9.dp))
            .background(if (active) StudioColors.ActionBlue.copy(alpha = 0.22f) else StudioColors.SurfaceElevated)
            .border(
                1.dp,
                if (active) StudioColors.ActionBlueBright else StudioColors.Hairline,
                RoundedCornerShape(9.dp)
            )
            .clickable { onClick() },
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Icon(
            icon,
            contentDescription = label,
            tint = if (active) StudioColors.ActionBlueBright else StudioColors.TextSecondary,
            modifier = Modifier.size(16.dp)
        )
        Text(
            text = label,
            color = if (active) Color.White else StudioColors.TextSecondary,
            fontSize = 9.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1
        )
    }
}

@Composable
private fun TransitionButton(
    mode: TransitionMode,
    fadeMs: Int,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .background(StudioColors.SurfaceElevated)
            .border(1.dp, StudioColors.HairlineStrong, RoundedCornerShape(10.dp))
            .clickable { onClick() },
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = if (mode == TransitionMode.CUT) "CUT" else "FADE ${fadeMs}ms",
            color = Color.White,
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold
        )
    }
}

@Composable
private fun GoLiveButton(
    isLive: Boolean,
    isConnecting: Boolean = false,
    onGoLive: () -> Unit,
    onStop: () -> Unit,
    modifier: Modifier = Modifier
) {
    val active = isLive || isConnecting
    val brush = when {
        isLive -> Brush.horizontalGradient(listOf(Color(0xFF991B1B), Color(0xFFDC2626)))
        isConnecting -> Brush.horizontalGradient(listOf(Color(0xFFB45309), Color(0xFFD97706)))
        else -> Brush.horizontalGradient(listOf(Color(0xFFDC2626), Color(0xFFEF4444)))
    }
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .background(brush)
            .clickable { if (active) onStop() else onGoLive() },
        contentAlignment = Alignment.Center
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Icon(
                if (active) Icons.Rounded.Stop else Icons.Rounded.Sensors,
                contentDescription = null,
                tint = Color.White,
                modifier = Modifier.size(18.dp)
            )
            Text(
                text = when {
                    isLive -> "STOP LIVE"
                    isConnecting -> "CANCEL..."
                    else -> "GO LIVE"
                },
                color = Color.White,
                fontSize = 14.sp,
                fontWeight = FontWeight.ExtraBold,
                letterSpacing = 0.6.sp
            )
        }
    }
}
