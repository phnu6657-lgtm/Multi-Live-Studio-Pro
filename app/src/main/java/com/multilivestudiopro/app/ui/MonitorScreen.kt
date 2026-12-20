package com.multilivestudiopro.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Usb
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.multilivestudiopro.app.ui.theme.StudioColors

@Composable
fun MonitorScreen(vm: StudioViewModel) {
    val hw by vm.hardware.collectAsState()
    val usbCards by vm.usbCards.collectAsState()
    val quality by vm.quality.collectAsState()
    val live by vm.liveState.collectAsState()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(StudioColors.Canvas)
            .verticalScroll(rememberScrollState())
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Column {
            Text("Hardware Monitor", color = StudioColors.TextPrimary, fontSize = 20.sp, fontWeight = FontWeight.Bold)
            Text("${hw.deviceModel} · Android API ${hw.apiLevel} · ${live.networkTypeLabel}", color = StudioColors.TextSecondary, fontSize = 11.sp)
        }

        // Real RAM progress bar
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(StudioColors.Surface)
                .border(1.dp, StudioColors.Hairline, RoundedCornerShape(12.dp))
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("RAM Usage", color = Color.White, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                Text(
                    "${hw.ramPercent}% (${hw.ramUsedMb}/${hw.ramTotalMb} MB)",
                    color = if (hw.ramPercent >= 80) StudioColors.LiveRedBright else StudioColors.OnAirGreenBright,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold
                )
            }
            LinearProgressIndicator(
                progress = { (hw.ramPercent / 100f).coerceIn(0f, 1f) },
                modifier = Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(4.dp)),
                color = if (hw.ramPercent >= 80) StudioColors.LiveRed else if (hw.ramPercent >= 65) StudioColors.WarnAmber else StudioColors.OnAirGreen,
                trackColor = StudioColors.Canvas
            )
        }

        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            TelemetryCard("Thermal", hw.thermalStatusLabel, "PowerManager API", Modifier.weight(1f))
            TelemetryCard("USB Cards", "${usbCards.size} / 3", "Active UVC inputs", Modifier.weight(1f))
        }
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            TelemetryCard("Target Video", "${quality.resolution} @ ${quality.fps}", "${quality.videoBitrateKbps} kbps", Modifier.weight(1f))
            TelemetryCard("Memory Alert", if (hw.lowMemoryWarning) "LOW RAM" else "Healthy", if (hw.lowResourceModeRecommended) "Use Low Mode" else "Normal", Modifier.weight(1f))
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(StudioColors.Surface)
                .border(1.dp, StudioColors.Hairline, RoundedCornerShape(12.dp))
                .padding(14.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text("Low Resource Mode (3-Cam Test)", color = Color.White, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                Text("ลดเป็น 480p30/15 เพื่อลดความร้อนและ RAM บน Redmi 14C", color = StudioColors.TextSecondary, fontSize = 11.sp)
            }
            Switch(
                checked = quality.lowResourceMode,
                onCheckedChange = { on ->
                    vm.updateQuality {
                        it.copy(lowResourceMode = on, resolution = if (on) "480p" else "720p")
                    }
                }
            )
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(StudioColors.Surface)
                .border(1.dp, StudioColors.Hairline, RoundedCornerShape(12.dp))
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Icon(Icons.Rounded.Usb, contentDescription = null, tint = StudioColors.ActionBlueBright, modifier = Modifier.size(16.dp))
                    Text("USB Host Bus Devices", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                }
                TextButton(onClick = { vm.usbManager.scanDevices() }) {
                    Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(15.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Scan", fontSize = 12.sp)
                }
            }
            if (usbCards.isEmpty()) {
                Text("No USB HDMI Capture Cards attached right now.", color = StudioColors.TextSecondary, fontSize = 12.sp)
            } else {
                usbCards.forEach { card ->
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .background(StudioColors.SurfaceElevated)
                            .padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text("CAM ${card.slot} · ${card.productName}", color = Color.White, fontWeight = FontWeight.SemiBold, fontSize = 12.sp)
                        Text(
                            "${card.vendorIdHex}:${card.productIdHex} · ${card.activeProfile?.label ?: "Probing"} · ${"%.1f".format(card.estimatedBandwidthMbps)} Mbps",
                            color = StudioColors.TextSecondary,
                            fontSize = 11.sp
                        )
                        if (!card.hasPermission) {
                            Button(
                                onClick = { vm.usbManager.requestPermission(card.deviceName) },
                                modifier = Modifier.height(34.dp),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 2.dp)
                            ) {
                                Text("Grant USB Permission", fontSize = 11.sp)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TelemetryCard(title: String, value: String, subtitle: String, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(StudioColors.Surface)
            .border(1.dp, StudioColors.Hairline, RoundedCornerShape(12.dp))
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        Text(title, color = StudioColors.TextSecondary, fontSize = 11.sp)
        Text(value, color = StudioColors.TextPrimary, fontSize = 19.sp, fontWeight = FontWeight.Bold)
        Text(subtitle, color = StudioColors.TextMuted, fontSize = 10.sp)
    }
}
