package com.multilivestudiopro.app.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.multilivestudiopro.app.core.audio.AudioInputSource
import com.multilivestudiopro.app.core.mixer.CameraSource
import com.multilivestudiopro.app.core.mixer.TransitionMode
import com.multilivestudiopro.app.ui.theme.StudioColors

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StudioSheetHost(
    sheet: StudioSheet,
    vm: StudioViewModel,
    onStartDirectRtmp: () -> Unit = {},
    onDismiss: () -> Unit
) {
    if (sheet == StudioSheet.NONE) return

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = StudioColors.Surface,
        contentColor = StudioColors.TextPrimary,
        dragHandle = { BottomSheetDefaults.DragHandle(color = StudioColors.HairlineStrong) }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 18.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            when (sheet) {
                StudioSheet.LOGO -> LogoSheetContent(vm)
                StudioSheet.TEXT -> TextSheetContent(vm)
                StudioSheet.COMMENTS -> CommentsSheetContent(vm)
                StudioSheet.AUDIO -> AudioSheetContent(vm)
                StudioSheet.RECORD -> RecordSheetContent(vm)
                StudioSheet.SETTINGS -> SettingsSheetContent(vm)
                StudioSheet.USB_INSPECTOR -> UsbInspectorSheetContent(vm)
                StudioSheet.GO_LIVE -> GoLiveSheetContent(vm, onStartDirectRtmp, onDismiss)
                StudioSheet.NONE -> Unit
            }
        }
    }
}

@Composable
private fun LogoSheetContent(vm: StudioViewModel) {
    val logo by vm.logo.collectAsState()
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) vm.setLogoUri(uri)
    }

    SheetHeader("Logo Overlay (PNG / JPG / WebP)", "ลากโลโก้ด้วยนิ้วบนจอ Program เพื่อย้ายตำแหน่ง") {
        Switch(
            checked = logo.enabled,
            onCheckedChange = { enabled -> vm.updateLogo { it.copy(enabled = enabled) } }
        )
    }

    Button(
        onClick = {
            picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
        },
        modifier = Modifier.fillMaxWidth().height(48.dp),
        colors = ButtonDefaults.buttonColors(containerColor = StudioColors.ActionBlue),
        shape = RoundedCornerShape(10.dp)
    ) {
        Icon(Icons.Rounded.Image, contentDescription = null, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(8.dp))
        Text(if (logo.uri != null) "เปลี่ยนรูปโลโก้" else "เลือกรูปโลโก้จากโทรศัพท์")
    }

    SliderRow("ขนาดโลโก้", "${logo.sizeDp.toInt()} dp", logo.sizeDp, 40f..180f) { v ->
        vm.updateLogo { it.copy(sizeDp = v) }
    }
    SliderRow("ความโปร่งใส (Opacity)", "${(logo.opacity * 100).toInt()}%", logo.opacity, 0f..1f) { v ->
        vm.updateLogo { it.copy(opacity = v) }
    }
    SliderRow("หมุนโลโก้", "${logo.rotationDeg.toInt()}°", logo.rotationDeg, -180f..180f) { v ->
        vm.updateLogo { it.copy(rotationDeg = v) }
    }
}

@Composable
private fun TextSheetContent(vm: StudioViewModel) {
    val items by vm.textItems.collectAsState()
    var newText by remember { mutableStateOf("") }
    val colorSwatches = listOf(0xFFFFFFFFL, 0xFFFBBF24L, 0xFF4ADE80L, 0xFF60A5FAL, 0xFFF87171L)

    SheetHeader("Text Overlay (ไทย / EN)", "เพิ่มได้หลายชุดและลากวางบนจอภาพด้วยนิ้ว")

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        OutlinedTextField(
            value = newText,
            onValueChange = { newText = it },
            label = { Text("ชื่อรายการ / สถานที่ / ผู้สนับสนุน") },
            singleLine = true,
            modifier = Modifier.weight(1f)
        )
        Button(
            onClick = {
                vm.addTextItem(newText)
                newText = ""
            },
            modifier = Modifier.height(54.dp),
            shape = RoundedCornerShape(10.dp)
        ) {
            Icon(Icons.Rounded.Add, contentDescription = "Add")
        }
    }

    items.forEach { item ->
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(10.dp))
                .background(StudioColors.SurfaceElevated)
                .border(1.dp, StudioColors.Hairline, RoundedCornerShape(10.dp))
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Switch(
                    checked = item.enabled,
                    onCheckedChange = { on -> vm.updateTextItem(item.id) { it.copy(enabled = on) } }
                )
                OutlinedTextField(
                    value = item.text,
                    onValueChange = { txt -> vm.updateTextItem(item.id) { it.copy(text = txt) } },
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
                IconButton(onClick = { vm.deleteTextItem(item.id) }) {
                    Icon(Icons.Rounded.Delete, contentDescription = "Delete", tint = StudioColors.LiveRedBright)
                }
            }

            // Font & Color swatches
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf("Sans Bold", "Sans Regular", "Serif", "Mono").forEach { style ->
                        val active = item.fontStyleName == style
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .background(if (active) StudioColors.ActionBlue else StudioColors.Surface)
                                .clickable { vm.updateTextItem(item.id) { it.copy(fontStyleName = style) } }
                                .padding(horizontal = 8.dp, vertical = 5.dp)
                        ) {
                            Text(style.substringBefore(" "), fontSize = 10.sp, color = Color.White)
                        }
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    colorSwatches.forEach { hex ->
                        Box(
                            modifier = Modifier
                                .size(22.dp)
                                .clip(CircleShape)
                                .background(Color(hex))
                                .border(
                                    if (item.textColorHex == hex) 2.dp else 1.dp,
                                    if (item.textColorHex == hex) Color.White else StudioColors.Hairline,
                                    CircleShape
                                )
                                .clickable { vm.updateTextItem(item.id) { it.copy(textColorHex = hex) } }
                        )
                    }
                }
            }

            SliderRow("ขนาดตัวอักษร", "${item.textSizeSp.toInt()} sp", item.textSizeSp, 11f..32f) { v ->
                vm.updateTextItem(item.id) { it.copy(textSizeSp = v) }
            }
            SliderRow("พื้นหลังโปร่งใส", "${(item.bgOpacity * 100).toInt()}%", item.bgOpacity, 0f..1f) { v ->
                vm.updateTextItem(item.id) { it.copy(bgOpacity = v) }
            }
        }
    }
}

@Composable
private fun CommentsSheetContent(vm: StudioViewModel) {
    val cfg by vm.commentConfig.collectAsState()

    SheetHeader("Unified Live Comments", "แสดงคอมเมนต์จริงจาก API เท่านั้น (ไม่มี Mock)") {
        Switch(
            checked = cfg.visibleOnAir,
            onCheckedChange = { on -> vm.updateCommentConfig { it.copy(visibleOnAir = on) } }
        )
    }

    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        listOf("ALL", "FACEBOOK", "TIKTOK", "YOUTUBE").forEach { plat ->
            val selected = cfg.filterPlatform == plat
            Button(
                onClick = { vm.updateCommentConfig { it.copy(filterPlatform = plat) } },
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (selected) StudioColors.ActionBlue else StudioColors.SurfaceElevated
                ),
                contentPadding = PaddingValues(horizontal = 4.dp, vertical = 6.dp),
                modifier = Modifier.weight(1f).height(38.dp),
                shape = RoundedCornerShape(8.dp)
            ) {
                Text(if (plat == "FACEBOOK") "FB" else if (plat == "YOUTUBE") "YT" else if (plat == "TIKTOK") "TT" else "ALL", fontSize = 11.sp)
            }
        }
    }

    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        ToggleCheck("FB", cfg.enableFacebook) { v -> vm.updateCommentConfig { it.copy(enableFacebook = v) } }
        ToggleCheck("TikTok", cfg.enableTikTok) { v -> vm.updateCommentConfig { it.copy(enableTikTok = v) } }
        ToggleCheck("YouTube", cfg.enableYouTube) { v -> vm.updateCommentConfig { it.copy(enableYouTube = v) } }
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(StudioColors.SurfaceElevated)
            .padding(horizontal = 12.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text("แสดงกรอบจัดตำแหน่งบนจอ (Preview Only)", fontSize = 12.sp, color = StudioColors.TextPrimary)
        Switch(
            checked = cfg.previewGuide,
            onCheckedChange = { on -> vm.updateCommentConfig { it.copy(previewGuide = on, visibleOnAir = on || it.visibleOnAir) } }
        )
    }

    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        listOf("Bottom Left", "Bottom Right", "Top Left", "Top Right").forEach { pos ->
            val selected = cfg.position == pos
            Box(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(8.dp))
                    .background(if (selected) StudioColors.ActionBlue else StudioColors.SurfaceElevated)
                    .clickable { vm.updateCommentConfig { it.copy(position = pos) } }
                    .padding(vertical = 8.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(pos.replace("Bottom ", "B·").replace("Top ", "T·"), fontSize = 10.sp, color = Color.White)
            }
        }
    }

    SliderRow("ขนาดตัวอักษร", "${cfg.fontSizeSp.toInt()} sp", cfg.fontSizeSp, 11f..26f) { v ->
        vm.updateCommentConfig { it.copy(fontSizeSp = v) }
    }
    SliderRow("ความโปร่งใส", "${(cfg.opacity * 100).toInt()}%", cfg.opacity, 0.2f..1f) { v ->
        vm.updateCommentConfig { it.copy(opacity = v) }
    }
    SliderRow("จำนวนข้อความ", "${cfg.maxMessages}", cfg.maxMessages.toFloat(), 1f..8f) { v ->
        vm.updateCommentConfig { it.copy(maxMessages = v.toInt()) }
    }
    SliderRow("ความเร็วเลื่อน", "${cfg.scrollSpeed}x", cfg.scrollSpeed.toFloat(), 1f..5f) { v ->
        vm.updateCommentConfig { it.copy(scrollSpeed = v.toInt()) }
    }
}

@Composable
private fun AudioSheetContent(vm: StudioViewModel) {
    val audio by vm.audioState.collectAsState()
    val meterFraction = ((audio.levelDb + 60f) / 60f).coerceIn(0f, 1f)

    SheetHeader("Audio Mixer", "แยกเลือกเสียงอิสระจากภาพ และล็อกเสียงระหว่างสลับกล้องได้") {
        Button(
            onClick = { vm.toggleAudioEngine() },
            colors = ButtonDefaults.buttonColors(
                containerColor = if (audio.running) StudioColors.OnAirGreen else StudioColors.ActionBlue
            ),
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
            modifier = Modifier.height(34.dp)
        ) {
            Text(if (audio.running) "ON" else "Enable Mic", fontSize = 11.sp)
        }
    }

    // Real RMS Audio Level Meter
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text("Peak Level Meter", fontSize = 12.sp, color = StudioColors.TextSecondary)
            Text(
                if (audio.muted) "MUTED" else "${audio.levelDb.toInt()} dB",
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                color = if (audio.muted) StudioColors.LiveRedBright else StudioColors.OnAirGreenBright
            )
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(12.dp)
                .clip(RoundedCornerShape(6.dp))
                .background(StudioColors.Canvas)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxHeight()
                    .fillMaxWidth(if (audio.muted) 0f else meterFraction)
                    .background(
                        when {
                            meterFraction > 0.85f -> StudioColors.LiveRed
                            meterFraction > 0.65f -> StudioColors.WarnAmber
                            else -> StudioColors.OnAirGreen
                        }
                    )
            )
        }
    }

    Text("Audio Source", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = StudioColors.TextPrimary)
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        AudioInputSource.entries.forEach { src ->
            val selected = audio.selectedSource == src
            val shortLabel = when (src) {
                AudioInputSource.PHONE_MIC -> "MIC"
                AudioInputSource.CAM1_UAC -> "CAM1"
                AudioInputSource.CAM2_UAC -> "CAM2"
                AudioInputSource.CAM3_UAC -> "CAM3"
                AudioInputSource.USB_AUDIO_INTERFACE -> "USB"
            }
            Box(
                modifier = Modifier
                    .weight(1f)
                    .height(40.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(if (selected) StudioColors.ActionBlue else StudioColors.SurfaceElevated)
                    .border(1.dp, if (selected) StudioColors.ActionBlueBright else StudioColors.Hairline, RoundedCornerShape(8.dp))
                    .clickable { vm.audioEngine.setSource(src) },
                contentAlignment = Alignment.Center
            ) {
                Text(shortLabel, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = Color.White)
            }
        }
    }

    SliderRow("Audio Gain", "${(audio.gain * 100).toInt()}%", audio.gain, 0f..2f) { v ->
        vm.audioEngine.setGain(v)
    }

    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Button(
            onClick = { vm.audioEngine.setMuted(!audio.muted) },
            colors = ButtonDefaults.buttonColors(
                containerColor = if (audio.muted) StudioColors.LiveRed else StudioColors.SurfaceElevated
            ),
            modifier = Modifier.weight(1f).height(44.dp),
            shape = RoundedCornerShape(10.dp)
        ) {
            Icon(if (audio.muted) Icons.Rounded.MicOff else Icons.Rounded.Mic, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(6.dp))
            Text(if (audio.muted) "Unmute" else "Mute")
        }
        Button(
            onClick = { vm.audioEngine.setLockAudio(!audio.lockAudioSource) },
            colors = ButtonDefaults.buttonColors(
                containerColor = if (audio.lockAudioSource) StudioColors.OnAirGreen else StudioColors.SurfaceElevated
            ),
            modifier = Modifier.weight(1f).height(44.dp),
            shape = RoundedCornerShape(10.dp)
        ) {
            Icon(Icons.Rounded.Lock, contentDescription = null, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(6.dp))
            Text(if (audio.lockAudioSource) "Audio Locked" else "Follow Cam", fontSize = 12.sp)
        }
    }
}

@Composable
private fun RecordSheetContent(vm: StudioViewModel) {
    val rec by vm.recordState.collectAsState()

    SheetHeader("Local Video Recording (MP4)", "บันทึกวิดีโอลงเครื่องพร้อมไลฟ์โดยไม่หยุดสตรีม")

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(StudioColors.SurfaceElevated)
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        InfoRow("สถานะ", if (rec.isRecording) "REC ${formatElapsed(rec.elapsedSec)}" else "Standby")
        InfoRow("พื้นที่ว่างในเครื่อง", "${"%.2f".format(rec.freeStorageGb)} GB")
        InfoRow("โฟลเดอร์จัดเก็บ", rec.outputFolderLabel)
    }

    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        listOf("720p", "1080p").forEach { res ->
            val selected = rec.resolution == res
            Box(
                modifier = Modifier
                    .weight(1f)
                    .height(40.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(if (selected) StudioColors.ActionBlue else StudioColors.SurfaceElevated)
                    .clickable { vm.setRecordingResolution(res) },
                contentAlignment = Alignment.Center
            ) {
                Text(res, color = Color.White, fontWeight = FontWeight.SemiBold, fontSize = 12.sp)
            }
        }
    }

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text("บันทึกเสียงพร้อมวิดีโอ", fontSize = 13.sp, color = StudioColors.TextPrimary)
        Switch(checked = rec.includeAudio, onCheckedChange = { vm.setIncludeAudioInRecording(it) })
    }

    Button(
        onClick = { vm.toggleRecording() },
        colors = ButtonDefaults.buttonColors(
            containerColor = if (rec.isRecording) StudioColors.LiveRed else StudioColors.ActionBlue
        ),
        modifier = Modifier.fillMaxWidth().height(50.dp),
        shape = RoundedCornerShape(10.dp)
    ) {
        Icon(if (rec.isRecording) Icons.Rounded.Stop else Icons.Rounded.FiberManualRecord, contentDescription = null)
        Spacer(Modifier.width(8.dp))
        Text(if (rec.isRecording) "STOP RECORDING" else "START RECORDING", fontWeight = FontWeight.Bold)
    }

    rec.lastMessage?.let {
        Text(it, fontSize = 11.sp, color = StudioColors.WarnAmberBright)
    }
}

@Composable
private fun SettingsSheetContent(vm: StudioViewModel) {
    val q by vm.quality.collectAsState()

    SheetHeader("Streaming Quality & Switcher", "ปรับความละเอียด FPS Bitrate และ Transition")

    OptionStrip("Resolution", listOf("480p", "720p", "1080p"), q.resolution) { v ->
        vm.updateQuality { it.copy(resolution = v) }
    }
    OptionStrip("FPS", listOf("15", "24", "30", "60"), q.fps.toString()) { v ->
        vm.updateQuality { it.copy(fps = v.toInt()) }
    }
    OptionStrip("Aspect Ratio", listOf("16:9", "9:16"), if (q.isLandscapeOutput) "16:9" else "9:16") { v ->
        vm.updateQuality { it.copy(isLandscapeOutput = v == "16:9") }
    }
    OptionStrip("Default Camera", CameraSource.entries.map { it.name }, q.defaultCamera.name) { v ->
        vm.updateQuality { it.copy(defaultCamera = CameraSource.valueOf(v)) }
    }
    OptionStrip("Transition", listOf("CUT", "FADE"), q.transitionMode.name) { v ->
        vm.updateQuality { it.copy(transitionMode = TransitionMode.valueOf(v)) }
    }

    SliderRow("Video Bitrate", "${q.videoBitrateKbps} kbps", q.videoBitrateKbps.toFloat(), 800f..8000f) { v ->
        vm.updateQuality { it.copy(videoBitrateKbps = (v / 100f).toInt() * 100) }
    }
    SliderRow("Fade Duration", "${q.fadeDurationMs} ms", q.fadeDurationMs.toFloat(), 150f..1500f) { v ->
        vm.updateQuality { it.copy(fadeDurationMs = (v / 50f).toInt() * 50) }
    }

    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
        Text("Adaptive Bitrate เมื่อเน็ตไม่เสถียร", fontSize = 12.sp, color = StudioColors.TextPrimary)
        Switch(checked = q.adaptiveBitrate, onCheckedChange = { on -> vm.updateQuality { it.copy(adaptiveBitrate = on) } })
    }
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
        Text("Low Resource Mode (สำหรับ 3 กล้อง)", fontSize = 12.sp, color = StudioColors.TextPrimary)
        Switch(checked = q.lowResourceMode, onCheckedChange = { on -> vm.updateQuality { it.copy(lowResourceMode = on) } })
    }
}

@Composable
private fun UsbInspectorSheetContent(vm: StudioViewModel) {
    val cards by vm.usbCards.collectAsState()

    SheetHeader("USB HDMI Capture Cards", "ตรวจจับอัตโนมัติผ่าน Android USB Host API") {
        TextButton(onClick = { vm.usbManager.scanDevices() }) {
            Text("Scan Bus")
        }
    }

    if (cards.isEmpty()) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(10.dp))
                .background(StudioColors.SurfaceElevated)
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Text("ยังตรวจไม่พบ USB Capture Card", fontWeight = FontWeight.SemiBold, color = Color.White)
            Text(
                "ตรวจสอบว่าเปิด OTG ในการตั้งค่า HyperOS แล้ว และแนะนำให้ใช้ Powered USB Hub (มีไฟเลี้ยงแยก) เมื่อต่อ 2–3 ตัวบน Redmi 14C",
                fontSize = 12.sp,
                color = StudioColors.TextSecondary
            )
        }
    } else {
        cards.forEach { card ->
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(StudioColors.SurfaceElevated)
                    .border(1.dp, StudioColors.Hairline, RoundedCornerShape(10.dp))
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text("CAM ${card.slot} · ${card.productName}", fontWeight = FontWeight.Bold, color = Color.White)
                InfoRow("VID / PID", "${card.vendorIdHex} : ${card.productIdHex}")
                InfoRow("Recommended Profile", "${card.activeProfile?.label ?: "Probing"} · ${card.videoFormat.name}")
                InfoRow("Est. Bandwidth", "${"%.1f".format(card.estimatedBandwidthMbps)} Mbps")
                if (!card.hasPermission) {
                    Button(
                        onClick = { vm.usbManager.requestPermission(card.deviceName) },
                        modifier = Modifier.fillMaxWidth().height(40.dp)
                    ) {
                        Text("Grant USB Permission")
                    }
                } else {
                    Text("USB Permission Granted · Ready for libuvc backend", fontSize = 11.sp, color = StudioColors.OnAirGreenBright)
                }
            }
        }
    }
}

@Composable
private fun GoLiveSheetContent(
    vm: StudioViewModel,
    onStartDirectRtmp: () -> Unit,
    onDismiss: () -> Unit
) {
    val live by vm.liveState.collectAsState()
    val platforms by vm.platforms.collectAsState()
    val cards by vm.usbCards.collectAsState()
    val results by vm.broadcastResults.collectAsState()
    val creating by vm.isCreatingBroadcasts.collectAsState()

    val selected = platforms.filter { it.selected }
    val readyCount = selected.count { it.connected }
    val hasRtmp = vm.hasCustomRtmpConfigured()
    var broadcastTitle by remember { mutableStateOf("ถ่ายทอดสด Multi Live Studio Pro") }

    SheetHeader("เริ่มไลฟ์สด", "ไลฟ์ตรงผ่าน RTMP/RTMPS ได้ทันที หรือสร้างห้องไลฟ์อัตโนมัติผ่าน OAuth")

    CheckItem(
        ok = live.networkConnected,
        title = "อินเทอร์เน็ต",
        detail = "${live.networkTypeLabel} (${if (live.networkConnected) "พร้อมส่งสัญญาณ" else "ออฟไลน์"})"
    )
    CheckItem(
        ok = hasRtmp || readyCount > 0,
        title = "ปลายทางไลฟ์ (${if (hasRtmp) "RTMP พร้อม" else "$readyCount/${selected.size}"})",
        detail = when {
            hasRtmp -> "ตั้งค่า RTMP / RTMPS URL แล้ว — กดปุ่มสีแดงด้านล่างเพื่อไลฟ์สดจริงได้ทันที"
            selected.isNotEmpty() -> selected.joinToString(" + ") { it.platform.displayName }
            else -> "ไปที่แท็บ Platforms เพื่อใส่ RTMP URL / Stream Key (Facebook / YouTube)"
        }
    )
    CheckItem(
        ok = true,
        title = "สัญญาณภาพและเสียง",
        detail = "กล้องโทรศัพท์ + ไมโครโฟน (RootEncoder H.264/AAC) · USB ${cards.size}/3"
    )

    val banner = live.statusBanner
    if (!banner.isNullOrBlank() && banner != "Stopped" && banner != "Idle") {
        Text(
            banner,
            color = if (live.isLiveConfirmed) StudioColors.OnAirGreenBright else StudioColors.WarnAmberBright,
            fontSize = 11.sp,
            fontWeight = FontWeight.Medium
        )
    }

    Button(
        onClick = {
            onStartDirectRtmp()
            onDismiss()
        },
        enabled = hasRtmp && live.networkConnected && !live.isConnecting,
        colors = ButtonDefaults.buttonColors(containerColor = StudioColors.LiveRed),
        modifier = Modifier.fillMaxWidth().height(50.dp),
        shape = RoundedCornerShape(10.dp)
    ) {
        Icon(Icons.Rounded.Sensors, contentDescription = null, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(8.dp))
        Text(
            when {
                live.isConnecting -> "กำลังเชื่อมต่อ RTMP..."
                hasRtmp -> "เริ่มไลฟ์สด RTMP ตอนนี้เลย"
                else -> "กรุณาตั้งค่า RTMP ในแท็บ Platforms ก่อน"
            },
            fontWeight = FontWeight.Bold
        )
    }

    OutlinedTextField(
        value = broadcastTitle,
        onValueChange = { broadcastTitle = it },
        label = { Text("ชื่อไลฟ์ (สำหรับสร้างไลฟ์อัตโนมัติผ่าน OAuth)") },
        singleLine = true,
        modifier = Modifier.fillMaxWidth()
    )

    if (results.isNotEmpty()) {
        results.forEach { res ->
            val bg = when {
                res.ok -> StudioColors.OnAirGreen.copy(alpha = 0.14f)
                res.integrationPending -> StudioColors.WarnAmber.copy(alpha = 0.14f)
                else -> StudioColors.LiveRed.copy(alpha = 0.14f)
            }
            val fg = when {
                res.ok -> StudioColors.OnAirGreenBright
                res.integrationPending -> StudioColors.WarnAmberBright
                else -> StudioColors.LiveRedBright
            }
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(8.dp))
                    .background(bg)
                    .padding(10.dp)
            ) {
                Text(
                    "${res.platform.displayName}${if (res.targetName.isNotBlank()) " (${res.targetName})" else ""}",
                    color = fg,
                    fontWeight = FontWeight.Bold,
                    fontSize = 12.sp
                )
                Text(res.message, color = fg, fontSize = 11.sp)
            }
        }
    }

    OutlinedButton(
        onClick = { vm.createAutoBroadcastsForSelected(broadcastTitle) },
        enabled = !creating && selected.any { it.platform != com.multilivestudiopro.app.core.platforms.PlatformType.CUSTOM_RTMP },
        modifier = Modifier.fillMaxWidth().height(44.dp),
        shape = RoundedCornerShape(10.dp)
    ) {
        Text(
            if (creating) "กำลังสร้างไลฟ์ OAuth..." else "สร้างไลฟ์อัตโนมัติผ่านบัญชีที่ล็อกอิน (OAuth)",
            fontWeight = FontWeight.SemiBold,
            fontSize = 12.sp
        )
    }

    TextButton(
        onClick = { onDismiss() },
        modifier = Modifier.fillMaxWidth()
    ) {
        Text("ปิด", fontWeight = FontWeight.SemiBold)
    }
}

@Composable
private fun SheetHeader(
    title: String,
    subtitle: String,
    trailing: (@Composable () -> Unit)? = null
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(title, fontSize = 17.sp, fontWeight = FontWeight.Bold, color = StudioColors.TextPrimary)
            Text(subtitle, fontSize = 11.sp, color = StudioColors.TextSecondary)
        }
        trailing?.invoke()
    }
}

@Composable
private fun SliderRow(
    label: String,
    valueText: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    onChange: (Float) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(label, fontSize = 12.sp, color = StudioColors.TextSecondary)
            Text(valueText, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = StudioColors.TextPrimary)
        }
        Slider(value = value, onValueChange = onChange, valueRange = range)
    }
}

@Composable
private fun OptionStrip(label: String, options: List<String>, selected: String, onSelect: (String) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(label, fontSize = 12.sp, color = StudioColors.TextSecondary)
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            options.forEach { opt ->
                val active = opt == selected
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(38.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(if (active) StudioColors.ActionBlue else StudioColors.SurfaceElevated)
                        .border(1.dp, if (active) StudioColors.ActionBlueBright else StudioColors.Hairline, RoundedCornerShape(8.dp))
                        .clickable { onSelect(opt) },
                    contentAlignment = Alignment.Center
                ) {
                    Text(opt, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = Color.White)
                }
            }
        }
    }
}

@Composable
private fun ToggleCheck(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Checkbox(checked = checked, onCheckedChange = onChange)
        Text(label, fontSize = 12.sp, color = StudioColors.TextPrimary)
    }
}

@Composable
private fun InfoRow(label: String, value: String) {
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label, fontSize = 12.sp, color = StudioColors.TextSecondary)
        Text(value, fontSize = 12.sp, fontWeight = FontWeight.Medium, color = StudioColors.TextPrimary)
    }
}

@Composable
private fun CheckItem(ok: Boolean, title: String, detail: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .background(StudioColors.SurfaceElevated)
            .padding(12.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.Top
    ) {
        Icon(
            if (ok) Icons.Rounded.CheckCircle else Icons.Rounded.Warning,
            contentDescription = null,
            tint = if (ok) StudioColors.OnAirGreenBright else StudioColors.WarnAmberBright,
            modifier = Modifier.size(18.dp).padding(top = 1.dp)
        )
        Column {
            Text(title, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = Color.White)
            Text(detail, fontSize = 11.sp, color = StudioColors.TextSecondary)
        }
    }
}

fun formatElapsed(sec: Long): String {
    val h = sec / 3600
    val m = (sec % 3600) / 60
    val s = sec % 60
    return "%02d:%02d:%02d".format(h, m, s)
}
