package com.multilivestudiopro.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ChatBubbleOutline
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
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
fun CommentsScreen(vm: StudioViewModel) {
    val cfg by vm.commentConfig.collectAsState()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(StudioColors.Canvas)
            .verticalScroll(rememberScrollState())
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text("Live Comments", color = StudioColors.TextPrimary, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                Text("รวมคอมเมนต์จริงจาก Facebook · TikTok · YouTube", color = StudioColors.TextSecondary, fontSize = 11.sp)
            }
            Button(
                onClick = { vm.updateCommentConfig { it.copy(visibleOnAir = !it.visibleOnAir) } },
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (cfg.visibleOnAir) StudioColors.OnAirGreen else StudioColors.SurfaceElevated
                ),
                shape = RoundedCornerShape(10.dp)
            ) {
                Icon(
                    if (cfg.visibleOnAir) Icons.Rounded.Visibility else Icons.Rounded.VisibilityOff,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(Modifier.width(6.dp))
                Text(if (cfg.visibleOnAir) "SHOW" else "HIDE", fontSize = 11.sp, fontWeight = FontWeight.Bold)
            }
        }

        // Filter row
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf("ALL", "FACEBOOK", "TIKTOK", "YOUTUBE").forEach { tag ->
                val active = cfg.filterPlatform == tag
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(38.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(if (active) StudioColors.ActionBlue else StudioColors.SurfaceElevated)
                        .border(1.dp, if (active) StudioColors.ActionBlueBright else StudioColors.Hairline, RoundedCornerShape(8.dp))
                        .clickable { vm.updateCommentConfig { it.copy(filterPlatform = tag) } },
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        if (tag == "FACEBOOK") "FB" else if (tag == "YOUTUBE") "YT" else if (tag == "TIKTOK") "TT" else "ALL",
                        color = Color.White,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }

        // Honest empty state (no mock comments)
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(StudioColors.Surface)
                .border(1.dp, StudioColors.Hairline, RoundedCornerShape(12.dp))
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(Icons.Rounded.ChatBubbleOutline, contentDescription = null, tint = StudioColors.TextMuted, modifier = Modifier.size(32.dp))
            Text("ยังไม่มีคอมเมนต์จริงเชื่อมต่อ", color = Color.White, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
            Text(
                "เชื่อมต่อ Facebook Graph API หรือ YouTube Data API v3 ผ่าน Relay Server เพื่อดึงคอมเมนต์จริง · ระบบไม่สร้าง Mock Comments ในโหมดใช้งานจริง",
                color = StudioColors.TextSecondary,
                fontSize = 11.sp
            )
        }

        // Controls card
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(StudioColors.Surface)
                .border(1.dp, StudioColors.Hairline, RoundedCornerShape(12.dp))
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text("Overlay Controls", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 13.sp)
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text("แสดงกรอบจัดตำแหน่งบนจอ (Preview Only)", color = StudioColors.TextSecondary, fontSize = 12.sp)
                Switch(
                    checked = cfg.previewGuide,
                    onCheckedChange = { on -> vm.updateCommentConfig { it.copy(previewGuide = on, visibleOnAir = on || it.visibleOnAir) } }
                )
            }
            Text("Font Size: ${cfg.fontSizeSp.toInt()} sp", color = StudioColors.TextSecondary, fontSize = 12.sp)
            Slider(value = cfg.fontSizeSp, onValueChange = { v -> vm.updateCommentConfig { it.copy(fontSizeSp = v) } }, valueRange = 11f..28f)
            Text("Opacity: ${(cfg.opacity * 100).toInt()}%", color = StudioColors.TextSecondary, fontSize = 12.sp)
            Slider(value = cfg.opacity, onValueChange = { v -> vm.updateCommentConfig { it.copy(opacity = v) } }, valueRange = 0.2f..1f)
            Text("Max Messages: ${cfg.maxMessages}", color = StudioColors.TextSecondary, fontSize = 12.sp)
            Slider(value = cfg.maxMessages.toFloat(), onValueChange = { v -> vm.updateCommentConfig { it.copy(maxMessages = v.toInt()) } }, valueRange = 1f..8f)
            Text("Scroll Speed: ${cfg.scrollSpeed}x", color = StudioColors.TextSecondary, fontSize = 12.sp)
            Slider(value = cfg.scrollSpeed.toFloat(), onValueChange = { v -> vm.updateCommentConfig { it.copy(scrollSpeed = v.toInt()) } }, valueRange = 1f..5f)
        }
    }
}
