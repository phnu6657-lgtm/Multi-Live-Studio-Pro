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

@Composable
fun CommentsScreen() {
    var showOverlay by remember { mutableStateOf(false) }
    var filter by remember { mutableStateOf("ALL") }
    var enableFb by remember { mutableStateOf(true) }
    var enableTt by remember { mutableStateOf(true) }
    var enableYt by remember { mutableStateOf(true) }
    var fontSize by remember { mutableFloatStateOf(16f) }
    var opacity by remember { mutableFloatStateOf(0.85f) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF0B0D10))
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("Unified Live Comments", color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Bold)
            Button(
                onClick = { showOverlay = !showOverlay },
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (showOverlay) Color(0xFF16A34A) else Color(0xFF272E38)
                )
            ) {
                Text(if (showOverlay) "SHOW ON AIR" else "HIDDEN")
            }
        }

        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf("ALL", "FB", "TT", "YT").forEach { tag ->
                OutlinedButton(
                    onClick = { filter = tag },
                    modifier = Modifier.weight(1f).height(38.dp),
                    contentPadding = PaddingValues(0.dp)
                ) {
                    Text(tag, color = if (filter == tag) Color(0xFF60A5FA) else Color(0xFF9CA3AF), fontSize = 12.sp)
                }
            }
        }

        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Checkbox(checked = enableFb, onCheckedChange = { enableFb = it })
                Text("FB", color = Color.White, fontSize = 12.sp)
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Checkbox(checked = enableTt, onCheckedChange = { enableTt = it })
                Text("TikTok", color = Color.White, fontSize = 12.sp)
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Checkbox(checked = enableYt, onCheckedChange = { enableYt = it })
                Text("YouTube", color = Color.White, fontSize = 12.sp)
            }
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .background(Color(0xFF13171D), RoundedCornerShape(10.dp))
                .border(1.dp, Color(0xFF272E38), RoundedCornerShape(10.dp))
                .padding(20.dp),
            contentAlignment = Alignment.Center
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("No live comments connected", color = Color.White, fontWeight = FontWeight.SemiBold)
                Text(
                    "Connect Facebook Graph API or YouTube Data API v3 on the Relay Server to stream real comments. Mock comments are disabled.",
                    color = Color(0xFF9CA3AF),
                    fontSize = 12.sp
                )
            }
        }

        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text("Font Size: ${fontSize.toInt()} sp", color = Color(0xFFD1D5DB), fontSize = 12.sp)
            Slider(value = fontSize, onValueChange = { fontSize = it }, valueRange = 12f..32f)
            Text("Overlay Opacity: ${(opacity * 100).toInt()}%", color = Color(0xFFD1D5DB), fontSize = 12.sp)
            Slider(value = opacity, onValueChange = { opacity = it }, valueRange = 0.2f..1f)
        }
    }
}
