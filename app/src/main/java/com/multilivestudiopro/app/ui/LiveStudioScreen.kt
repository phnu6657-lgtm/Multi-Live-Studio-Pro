package com.multilivestudiopro.app.ui

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.view.PreviewView
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.multilivestudiopro.app.core.camera.PhoneCameraManager
import com.multilivestudiopro.app.core.mixer.CameraSource
import com.multilivestudiopro.app.core.mixer.TransitionMode
import com.multilivestudiopro.app.core.monitor.HardwareMonitor
import com.multilivestudiopro.app.core.usb.UsbCaptureManager

@Composable
fun LiveStudioScreen(
    usbManager: UsbCaptureManager,
    hardwareMonitor: HardwareMonitor
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val usbCards by usbManager.cards.collectAsState()

    val phoneCameraManager = remember { PhoneCameraManager(context) }
    val phoneCamState by phoneCameraManager.state.collectAsState()
    var previewViewRef by remember { mutableStateOf<PreviewView?>(null) }

    var hasCameraPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
                PackageManager.PERMISSION_GRANTED
        )
    }

    val cameraPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasCameraPermission = granted
    }

    // Default to PHONE so the real built-in camera lights up right away on Redmi 14C
    var activeCam by remember { mutableStateOf(CameraSource.PHONE) }
    var transitionMode by remember { mutableStateOf(TransitionMode.FADE) }
    val hw = remember(usbCards) { hardwareMonitor.sample() }

    // Bind real CameraX stream whenever PHONE is active & permission granted
    LaunchedEffect(activeCam, hasCameraPermission, previewViewRef) {
        val view = previewViewRef ?: return@LaunchedEffect
        if (activeCam == CameraSource.PHONE && hasCameraPermission) {
            phoneCameraManager.bind(
                lifecycleOwner = lifecycleOwner,
                surfaceProvider = view.surfaceProvider
            )
        } else {
            phoneCameraManager.release()
        }
    }

    DisposableEffect(Unit) {
        onDispose { phoneCameraManager.release() }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF0B0D10))
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // Header bar
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "MULTI LIVE STUDIO PRO",
                color = Color(0xFFE6E9EE),
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = "RAM ${hw.ramPercent}% · USB ${usbCards.size}/3 · ${hw.thermalStatusLabel}",
                color = Color(0xFF9CA3AF),
                fontSize = 12.sp
            )
        }

        // Real Program Preview (CameraX PreviewView for PHONE, UVC placeholder until native libuvc is compiled)
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .clip(RoundedCornerShape(10.dp))
                .background(Color(0xFF13171D))
                .border(2.dp, Color(0xFF16A34A), RoundedCornerShape(10.dp)),
            contentAlignment = Alignment.Center
        ) {
            if (activeCam == CameraSource.PHONE) {
                if (hasCameraPermission) {
                    AndroidView(
                        factory = { ctx ->
                            PreviewView(ctx).apply {
                                scaleType = PreviewView.ScaleType.FILL_CENTER
                                implementationMode = PreviewView.ImplementationMode.COMPATIBLE
                                previewViewRef = this
                            }
                        },
                        update = { view -> previewViewRef = view },
                        modifier = Modifier.fillMaxSize()
                    )
                    // ON AIR label & lens flip button overlaid cleanly
                    Row(
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .fillMaxWidth()
                            .padding(10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "ON AIR · PHONE",
                            color = Color(0xFF4ADE80),
                            fontWeight = FontWeight.Bold,
                            fontSize = 12.sp,
                            modifier = Modifier
                                .background(Color(0xB30B0D10), RoundedCornerShape(6.dp))
                                .padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                        Button(
                            onClick = {
                                previewViewRef?.let { view ->
                                    phoneCameraManager.switchCamera(lifecycleOwner, view.surfaceProvider)
                                }
                            },
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                            modifier = Modifier.height(34.dp)
                        ) {
                            Text("Flip Lens", fontSize = 11.sp)
                        }
                    }
                } else {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.padding(16.dp)
                    ) {
                        Text("Camera permission required", color = Color.White, fontWeight = FontWeight.SemiBold)
                        Button(onClick = { cameraPermissionLauncher.launch(Manifest.permission.CAMERA) }) {
                            Text("Allow Phone Camera")
                        }
                    }
                }
            } else {
                val matchedCard = usbCards.find { "CAM${it.slot}" == activeCam.name }
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.padding(16.dp)
                ) {
                    Text("ON AIR: ${activeCam.name}", color = Color(0xFF4ADE80), fontWeight = FontWeight.Bold)
                    Text(
                        if (matchedCard != null) {
                            "${matchedCard.productName} (${matchedCard.vendorIdHex}:${matchedCard.productIdHex}) · Connect libmlsp_uvc.so to decode HDMI video"
                        } else {
                            "No USB HDMI Capture Card detected on ${activeCam.name}. Plug in via OTG hub or switch to PHONE."
                        },
                        color = Color(0xFF9CA3AF),
                        fontSize = 12.sp
                    )
                }
            }
        }

        // Real hardware zoom slider for CameraX PHONE camera
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                "ZOOM ${"%.1f".format(phoneCamState.zoomRatio)}x",
                color = Color(0xFFE6E9EE),
                fontSize = 12.sp
            )
            Slider(
                value = phoneCamState.zoomRatio,
                onValueChange = { phoneCameraManager.setZoomRatio(it) },
                valueRange = phoneCamState.minZoom..phoneCamState.maxZoom.coerceAtLeast(phoneCamState.minZoom + 0.1f),
                modifier = Modifier.weight(1f)
            )
        }

        // 4-Camera Live Switcher buttons
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            CameraSource.entries.forEach { src ->
                val isOnAir = activeCam == src
                val borderColor = if (isOnAir) Color(0xFF16A34A) else Color(0xFF272E38)
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(52.dp)
                        .background(
                            if (isOnAir) Color(0xFF12261A) else Color(0xFF13171D),
                            RoundedCornerShape(8.dp)
                        )
                        .border(2.dp, borderColor, RoundedCornerShape(8.dp))
                        .clickable { activeCam = src },
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = if (src == CameraSource.PHONE) "PHONE" else src.name,
                        color = if (isOnAir) Color(0xFF4ADE80) else Color(0xFFE6E9EE),
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 13.sp
                    )
                }
            }
        }

        // Bottom control actions
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Button(
                onClick = {
                    transitionMode = if (transitionMode == TransitionMode.CUT) TransitionMode.FADE else TransitionMode.CUT
                },
                modifier = Modifier.weight(1f).height(48.dp)
            ) {
                Text(transitionMode.name)
            }
            Button(
                onClick = { usbManager.scanDevices() },
                modifier = Modifier.weight(1f).height(48.dp)
            ) {
                Text("SCAN USB (${usbCards.size})")
            }
            Button(
                onClick = { /* Starts pre-flight check & RtmpStreamingService */ },
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFDC2626)),
                modifier = Modifier.weight(1.4f).height(48.dp)
            ) {
                Text("GO LIVE", fontWeight = FontWeight.Bold)
            }
        }
    }
}
