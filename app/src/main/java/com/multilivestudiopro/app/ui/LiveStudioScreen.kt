package com.multilivestudiopro.app.ui

import android.Manifest
import android.app.Activity
import android.content.pm.ActivityInfo
import android.content.pm.PackageManager
import android.content.res.Configuration
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.view.PreviewView
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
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
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.multilivestudiopro.app.core.camera.PhoneCameraManager
import com.multilivestudiopro.app.core.mixer.CameraSource
import com.multilivestudiopro.app.core.mixer.TransitionMode
import com.multilivestudiopro.app.core.usb.UsbCaptureCardState
import com.multilivestudiopro.app.ui.theme.StudioColors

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
    val cameraPermLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted -> hasCameraPermission = granted }

    LaunchedEffect(activeCam, hasCameraPermission, previewViewRef) {
        val view = previewViewRef ?: return@LaunchedEffect
        if (activeCam == CameraSource.PHONE && hasCameraPermission) {
            phoneCameraManager.bind(lifecycleOwner, view.surfaceProvider)
        } else if (activeCam != CameraSource.PHONE) {
            phoneCameraManager.release()
        }
    }

    DisposableEffect(Unit) {
        onDispose { phoneCameraManager.release() }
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

    val monitorComposable: @Composable (Modifier) -> Unit = { mod ->
        ProgramMonitorCard(
            activeCam = activeCam,
            prevCam = prevCam,
            usbCards = usbCards,
            hasCameraPermission = hasCameraPermission,
            zoomRatio = phoneCamState.zoomRatio,
            exposureIndex = phoneCamState.exposureIndex,
            minExposure = phoneCamState.minExposure,
            maxExposure = phoneCamState.maxExposure,
            isRecording = recordState.isRecording,
            recordElapsedSec = recordState.elapsedSec,
            isLiveConfirmed = liveState.isLiveConfirmed,
            liveElapsedSec = liveState.elapsedSec,
            logo = logo,
            textItems = textItems,
            commentConfig = commentConfig,
            onPreviewViewReady = { previewViewRef = it },
            onRequestCameraPermission = { cameraPermLauncher.launch(Manifest.permission.CAMERA) },
            onFlipLens = {
                previewViewRef?.let { phoneCameraManager.switchCamera(lifecycleOwner, it.surfaceProvider) }
            },
            onTapFocus = { nx, ny -> phoneCameraManager.triggerAutoFocus(nx, ny) },
            onExposureChange = { delta -> phoneCameraManager.setExposure(phoneCamState.exposureIndex + delta) },
            onOpenUsbInspector = { vm.openSheet(StudioSheet.USB_INSPECTOR) },
            onOpenFullScreen = { vm.openFullScreen(activeCam) },
            onDragLogo = { dx, dy ->
                vm.updateLogo {
                    it.copy(
                        xFraction = (it.xFraction + dx).coerceIn(0f, 0.85f),
                        yFraction = (it.yFraction + dy).coerceIn(0f, 0.85f)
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

    val zoomBarComposable: @Composable () -> Unit = {
        ZoomControlStrip(
            zoomRatio = phoneCamState.zoomRatio,
            minZoom = phoneCamState.minZoom,
            maxZoom = phoneCamState.maxZoom.coerceAtLeast(phoneCamState.minZoom + 0.1f),
            onZoomChange = { phoneCameraManager.setZoomRatio(it) }
        )
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(StudioColors.Canvas)
    ) {
        if (isLandscape) {
            // === PRO LANDSCAPE BROADCAST CONTROL ROOM ===
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 10.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                // Main left monitor column (always large & unobstructed!)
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
                    monitorComposable(Modifier.weight(1f).fillMaxWidth())
                    zoomBarComposable()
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
                    // 2x2 Camera Switcher Pads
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

                    // Transition toggle
                    TransitionButton(
                        mode = quality.transitionMode,
                        fadeMs = quality.fadeDurationMs,
                        onClick = { vm.toggleTransitionMode() },
                        modifier = Modifier.fillMaxWidth().height(32.dp)
                    )

                    // Compact 2x3 Tool Grid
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

                    // Primary GO LIVE / STOP LIVE trigger
                    GoLiveButton(
                        isLive = liveState.isLiveConfirmed,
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

                // Program Monitor
                monitorComposable(Modifier.weight(1f).fillMaxWidth())

                // Zoom Bar directly on main screen
                zoomBarComposable()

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
                        onGoLive = { vm.openSheet(StudioSheet.GO_LIVE) },
                        onStop = { vm.stopLiveSession() },
                        modifier = Modifier.weight(1.6f).height(50.dp)
                    )
                }
            }
        }
    }

    // Modal Bottom Sheets for every studio tool
    StudioSheetHost(sheet = activeSheet, vm = vm, onDismiss = { vm.closeSheet() })

    // Full-screen single camera preview dialog
    fullScreenCam?.let { fs ->
        Dialog(
            onDismissRequest = { vm.openFullScreen(null) },
            properties = DialogProperties(usePlatformDefaultWidth = false)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black)
                    .padding(16.dp)
            ) {
                Column(
                    modifier = Modifier.align(Alignment.Center),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text("${fs.name} Full Preview", color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                    val card = usbCards.find { "CAM${it.slot}" == fs.name }
                    Text(
                        when {
                            fs == CameraSource.PHONE -> "Active CameraX lens view"
                            card != null -> "${card.productName} · ${card.vendorIdHex}:${card.productIdHex} · ${card.activeProfile?.label ?: ""}"
                            else -> "No USB HDMI Capture Card connected on ${fs.name}"
                        },
                        color = StudioColors.TextSecondary,
                        fontSize = 13.sp
                    )
                }
                IconButton(
                    onClick = { vm.openFullScreen(null) },
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .clip(CircleShape)
                        .background(StudioColors.SurfaceElevated)
                ) {
                    Icon(Icons.Rounded.Close, contentDescription = "Close", tint = Color.White)
                }
            }
        }
    }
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

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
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
}

@Composable
private fun ProgramMonitorCard(
    activeCam: CameraSource,
    prevCam: CameraSource,
    usbCards: List<UsbCaptureCardState>,
    hasCameraPermission: Boolean,
    zoomRatio: Float,
    exposureIndex: Int,
    minExposure: Int,
    maxExposure: Int,
    isRecording: Boolean,
    recordElapsedSec: Long,
    isLiveConfirmed: Boolean,
    liveElapsedSec: Long,
    logo: StudioLogoState,
    textItems: List<StudioTextItem>,
    commentConfig: StudioCommentOverlayConfig,
    onPreviewViewReady: (PreviewView) -> Unit,
    onRequestCameraPermission: () -> Unit,
    onFlipLens: () -> Unit,
    onTapFocus: (Float, Float) -> Unit,
    onExposureChange: (Int) -> Unit,
    onOpenUsbInspector: () -> Unit,
    onOpenFullScreen: () -> Unit,
    onDragLogo: (Float, Float) -> Unit,
    onDragText: (String, Float, Float) -> Unit,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(StudioColors.Surface)
            .border(
                width = 2.dp,
                color = if (isLiveConfirmed) StudioColors.LiveRed else StudioColors.OnAirGreen,
                shape = RoundedCornerShape(12.dp)
            )
    ) {
        if (activeCam == CameraSource.PHONE) {
            if (hasCameraPermission) {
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
                        .pointerInput(Unit) {
                            detectTapGestures { offset ->
                                val nx = (offset.x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f)
                                val ny = (offset.y / size.height.coerceAtLeast(1)).coerceIn(0f, 1f)
                                onTapFocus(nx, ny)
                            }
                        }
                )
            } else {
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
            }
        } else {
            val matched = usbCards.find { "CAM${it.slot}" == activeCam.name }
            Column(
                modifier = Modifier.align(Alignment.Center).padding(20.dp),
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

        // Real interactive Logo, Thai/English Text, and Comment Layout Overlays
        StudioOverlayLayer(
            logo = logo,
            textItems = textItems,
            commentConfig = commentConfig,
            onDragLogo = onDragLogo,
            onDragText = onDragText,
            modifier = Modifier.fillMaxSize()
        )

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
            Text("PREV ${prevCam.name}", color = StudioColors.TextSecondary, fontSize = 10.sp)
        }

        // Top-right REC badge + quick controls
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
            MonitorIconButton(Icons.Rounded.Fullscreen, "Full screen", onOpenFullScreen)
        }

        // Bottom-right Exposure EV quick control when PHONE camera active
        if (activeCam == CameraSource.PHONE && hasCameraPermission) {
            Row(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(8.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(Color(0xB807090D))
                    .padding(horizontal = 6.dp, vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    "−",
                    color = if (exposureIndex > minExposure) Color.White else StudioColors.TextMuted,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.clickable { onExposureChange(-1) }.padding(horizontal = 6.dp, vertical = 2.dp)
                )
                Text("EV $exposureIndex", color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.SemiBold)
                Text(
                    "+",
                    color = if (exposureIndex < maxExposure) Color.White else StudioColors.TextMuted,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.clickable { onExposureChange(1) }.padding(horizontal = 6.dp, vertical = 2.dp)
                )
                Text("· ${"%.1f".format(zoomRatio)}x", color = StudioColors.TextSecondary, fontSize = 10.sp)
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
private fun ZoomControlStrip(
    zoomRatio: Float,
    minZoom: Float,
    maxZoom: Float,
    onZoomChange: (Float) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(40.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(StudioColors.Surface)
            .border(1.dp, StudioColors.Hairline, RoundedCornerShape(10.dp))
            .padding(horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        IconButton(
            onClick = { onZoomChange((zoomRatio - 0.25f).coerceAtLeast(minZoom)) },
            modifier = Modifier.size(32.dp)
        ) {
            Icon(Icons.Rounded.Remove, contentDescription = "Zoom out", tint = Color.White, modifier = Modifier.size(18.dp))
        }
        Slider(
            value = zoomRatio.coerceIn(minZoom, maxZoom),
            onValueChange = onZoomChange,
            valueRange = minZoom..maxZoom,
            modifier = Modifier.weight(1f)
        )
        IconButton(
            onClick = { onZoomChange((zoomRatio + 0.25f).coerceAtMost(maxZoom)) },
            modifier = Modifier.size(32.dp)
        ) {
            Icon(Icons.Rounded.Add, contentDescription = "Zoom in", tint = Color.White, modifier = Modifier.size(18.dp))
        }
        Text(
            text = "${"%.1f".format(zoomRatio)}x",
            color = StudioColors.TextPrimary,
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.width(34.dp)
        )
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
    onGoLive: () -> Unit,
    onStop: () -> Unit,
    modifier: Modifier = Modifier
) {
    val brush = if (isLive) {
        Brush.horizontalGradient(listOf(Color(0xFF991B1B), Color(0xFFDC2626)))
    } else {
        Brush.horizontalGradient(listOf(Color(0xFFDC2626), Color(0xFFEF4444)))
    }
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .background(brush)
            .clickable { if (isLive) onStop() else onGoLive() },
        contentAlignment = Alignment.Center
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Icon(
                if (isLive) Icons.Rounded.Stop else Icons.Rounded.Sensors,
                contentDescription = null,
                tint = Color.White,
                modifier = Modifier.size(18.dp)
            )
            Text(
                text = if (isLive) "STOP LIVE" else "GO LIVE",
                color = Color.White,
                fontSize = 14.sp,
                fontWeight = FontWeight.ExtraBold,
                letterSpacing = 0.6.sp
            )
        }
    }
}
