package com.multilivestudiopro.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.multilivestudiopro.app.core.monitor.HardwareMonitor
import com.multilivestudiopro.app.core.usb.UsbCaptureManager
import kotlinx.coroutines.delay

@Composable
fun MonitorScreen(
    hardwareMonitor: HardwareMonitor,
    usbManager: UsbCaptureManager
) {
    var snapshot by remember { mutableStateOf(hardwareMonitor.sample()) }
    var lowResourceMode by remember { mutableStateOf(false) }
    val usbCards by usbManager.cards.collectAsState()

    LaunchedEffect(Unit) {
        while (true) {
            snapshot = hardwareMonitor.sample()
            delay(2000L)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF0B0D10))
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text("Hardware Monitor (Redmi 14C)", color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Bold)
        Text("${snapshot.deviceModel} · Android API ${snapshot.apiLevel}", color = Color(0xFF9CA3AF), fontSize = 12.sp)

        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            MetricTile("RAM Used", "${snapshot.ramPercent}%", "${snapshot.ramUsedMb}/${snapshot.ramTotalMb} MB", Modifier.weight(1f))
            MetricTile("Thermal", snapshot.thermalStatusLabel, "PowerManager API", Modifier.weight(1f))
        }

        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            MetricTile("USB Capture", "${usbCards.size}/3", "UVC devices", Modifier.weight(1f))
            MetricTile("Memory Warn", if (snapshot.lowMemoryWarning) "YES" else "OK", "Auto-check", Modifier.weight(1f))
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(Color(0xFF13171D), RoundedCornerShape(10.dp))
                .border(1.dp, Color(0xFF272E38), RoundedCornerShape(10.dp))
                .padding(14.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text("Low Resource Mode", color = Color.White, fontWeight = FontWeight.SemiBold)
                Text("Switches UVC cards to 480p30/15 & reduces preview load", color = Color(0xFF9CA3AF), fontSize = 11.sp)
            }
            Switch(checked = lowResourceMode, onCheckedChange = { lowResourceMode = it })
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(Color(0xFF13171D), RoundedCornerShape(10.dp))
                .border(1.dp, Color(0xFF272E38), RoundedCornerShape(10.dp))
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text("Detected USB UVC Cards", color = Color.White, fontWeight = FontWeight.SemiBold)
            if (usbCards.isEmpty()) {
                Text("No USB HDMI Capture Cards attached.", color = Color(0xFF9CA3AF), fontSize = 12.sp)
            } else {
                usbCards.forEach { card ->
                    Text(
                        "CAM ${card.slot}: ${card.productName} (${card.vendorIdHex}:${card.productIdHex}) · ${card.activeProfile?.label ?: "Probing"} · Perm=${card.hasPermission}",
                        color = Color(0xFFD1D5DB),
                        fontSize = 12.sp
                    )
                }
            }
            Button(onClick = { usbManager.scanDevices() }, modifier = Modifier.fillMaxWidth().height(44.dp)) {
                Text("Rescan USB Host Bus")
            }
        }
    }
}

@Composable
private fun MetricTile(title: String, value: String, subtitle: String, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier
            .background(Color(0xFF13171D), RoundedCornerShape(10.dp))
            .border(1.dp, Color(0xFF272E38), RoundedCornerShape(10.dp))
            .padding(12.dp)
    ) {
        Text(title, color = Color(0xFF9CA3AF), fontSize = 11.sp)
        Text(value, color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.Bold)
        Text(subtitle, color = Color(0xFF6B7280), fontSize = 10.sp)
    }
}
