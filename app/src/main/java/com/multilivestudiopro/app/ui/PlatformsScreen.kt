package com.multilivestudiopro.app.ui

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.multilivestudiopro.app.BuildConfig
import com.multilivestudiopro.app.core.platforms.IntegrationStatus
import com.multilivestudiopro.app.core.platforms.PlatformAccountState
import com.multilivestudiopro.app.core.platforms.PlatformType
import com.multilivestudiopro.app.core.security.KeystoreManager
import com.multilivestudiopro.app.ui.theme.StudioColors

@Composable
fun PlatformsScreen(vm: StudioViewModel) {
    val context = LocalContext.current
    val platforms by vm.platforms.collectAsState()
    val authNotice by vm.authNotice.collectAsState()
    val keystore = vm.keystoreManager

    val savedRelayUrl by vm.relayBaseUrl.collectAsState()
    var customUrl by remember { mutableStateOf(keystore.getSecret(KeystoreManager.KEY_CUSTOM_RTMP_URL) ?: "") }
    var customKey by remember { mutableStateOf("") }
    var serverUrlInput by remember(savedRelayUrl) { mutableStateOf(savedRelayUrl) }
    var savedMsg by remember { mutableStateOf<String?>(null) }

    val launchOAuth: (PlatformType) -> Unit = { p ->
        vm.attemptOAuthLogin(p) { loginUrl ->
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(loginUrl))
            runCatching { context.startActivity(intent) }.onFailure {
                vm.setAuthNotice("ไม่พบเบราว์เซอร์สำหรับเปิดหน้าล็อกอิน ${p.displayName} กรุณาติดตั้ง Chrome หรือใช้ Custom RTMP ด้านล่าง")
            }
        }
    }

    val handlePlatformToggle: (PlatformAccountState) -> Unit = { item ->
        // If user taps an unauthenticated social app, jump straight to its login page!
        if (item.platform != PlatformType.CUSTOM_RTMP && !item.selected && !item.connected) {
            launchOAuth(item.platform)
        } else {
            vm.togglePlatformSelection(item.platform.name)
        }
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(StudioColors.Canvas)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("เลือกแพลตฟอร์ม & ล็อกอิน", fontSize = 19.sp, fontWeight = FontWeight.Bold, color = StudioColors.TextPrimary)
                    Text("ไม่ต้องใส่ Stream Key · จำบัญชีไว้เปิดใหม่ไม่ต้องล็อกอินซ้ำ", fontSize = 11.sp, color = StudioColors.TextSecondary)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    SmallActionPill("ทั้งหมด") { vm.setAllPlatformsSelected(true) }
                    SmallActionPill("ล้าง") { vm.setAllPlatformsSelected(false) }
                }
            }
        }

            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(StudioColors.ActionBlue.copy(alpha = 0.14f))
                        .border(1.dp, StudioColors.ActionBlueBright.copy(alpha = 0.4f), RoundedCornerShape(10.dp))
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.Top
                ) {
                    Icon(Icons.Rounded.Info, contentDescription = null, tint = StudioColors.ActionBlueBright, modifier = Modifier.size(16.dp).padding(top = 1.dp))
                    Text(
                        "การล็อกอินเชื่อมต่อแอป Facebook / YouTube ในเครื่องโดยตรงต้องใช้ App ID จาก Meta/Google บนเซิร์ฟเวอร์ — ตอนนี้สามารถไลฟ์เข้า Facebook / YouTube ได้ทันทีด้วยช่องทาง RTMP + Stream Key ด้านล่างครับ",
                        color = StudioColors.TextPrimary,
                        fontSize = 11.sp
                    )
                }
            }

        if (!authNotice.isNullOrBlank()) {
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(StudioColors.OnAirGreen.copy(alpha = 0.14f))
                        .border(1.dp, StudioColors.OnAirGreenBright.copy(alpha = 0.45f), RoundedCornerShape(10.dp))
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(authNotice ?: "", color = StudioColors.OnAirGreenBright, fontSize = 11.sp, modifier = Modifier.weight(1f))
                    IconButton(onClick = { vm.clearAuthNotice() }, modifier = Modifier.size(28.dp)) {
                        Icon(Icons.Rounded.Close, contentDescription = "Close", tint = StudioColors.OnAirGreenBright, modifier = Modifier.size(16.dp))
                    }
                }
            }
        }

        items(platforms, key = { it.platform.name }) { item ->
            val brandColor = when (item.platform) {
                PlatformType.FACEBOOK -> StudioColors.FacebookBlue
                PlatformType.YOUTUBE -> StudioColors.YouTubeRed
                PlatformType.TIKTOK -> StudioColors.TikTokTeal
                PlatformType.CUSTOM_RTMP -> StudioColors.ActionBlue
            }
            val brandGlyph = when (item.platform) {
                PlatformType.FACEBOOK -> "f"
                PlatformType.YOUTUBE -> "▶"
                PlatformType.TIKTOK -> "♪"
                PlatformType.CUSTOM_RTMP -> "RT"
            }
            val statusLabel = when (item.status) {
                IntegrationStatus.LIVE_CONFIRMED -> "กำลังไลฟ์ (LIVE)"
                IntegrationStatus.CONNECTED_READY -> "ล็อกอินแล้ว · พร้อมไลฟ์"
                IntegrationStatus.INTEGRATION_PENDING -> if (item.connected) "ล็อกอินแล้ว · รอสิทธิ์ TikTok LIVE API" else "รอสิทธิ์ TikTok LIVE API"
                IntegrationStatus.DISCONNECTED -> "หลุดการเชื่อมต่อ"
                IntegrationStatus.ERROR -> "เกิดข้อผิดพลาด"
                IntegrationStatus.NOT_CONNECTED -> "ยังไม่ได้ล็อกอิน"
            }
            val statusColor = when (item.status) {
                IntegrationStatus.CONNECTED_READY, IntegrationStatus.LIVE_CONFIRMED -> StudioColors.OnAirGreenBright
                IntegrationStatus.INTEGRATION_PENDING -> StudioColors.WarnAmberBright
                IntegrationStatus.DISCONNECTED, IntegrationStatus.ERROR -> StudioColors.LiveRedBright
                IntegrationStatus.NOT_CONNECTED -> StudioColors.TextSecondary
            }

            var targetMenuOpen by remember { mutableStateOf(false) }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(
                        when {
                            item.status == IntegrationStatus.DISCONNECTED -> Color(0xFF231215)
                            item.selected -> StudioColors.SurfaceElevated
                            else -> StudioColors.Surface
                        }
                    )
                    .border(
                        width = if (item.selected || item.status == IntegrationStatus.DISCONNECTED) 1.5.dp else 1.dp,
                        color = when {
                            item.status == IntegrationStatus.DISCONNECTED -> StudioColors.LiveRedBright
                            item.selected -> brandColor.copy(alpha = 0.85f)
                            else -> StudioColors.Hairline
                        },
                        shape = RoundedCornerShape(12.dp)
                    )
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.weight(1f).clickable { handlePlatformToggle(item) }
                    ) {
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(brandColor.copy(alpha = 0.18f))
                                .border(1.dp, brandColor.copy(alpha = 0.55f), RoundedCornerShape(10.dp)),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(brandGlyph, color = brandColor, fontSize = 16.sp, fontWeight = FontWeight.ExtraBold)
                        }
                        Column {
                            Text(item.platform.displayName, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                            Text(
                                buildString {
                                    append(statusLabel)
                                    if (item.accountLabel.isNotBlank()) append(" · ${item.accountLabel}")
                                },
                                color = statusColor,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }

                    Checkbox(
                        checked = item.selected,
                        onCheckedChange = { handlePlatformToggle(item) }
                    )
                }

                Text(item.detailMessage, color = StudioColors.TextSecondary, fontSize = 11.sp)

                val errText = item.lastError
                if (!errText.isNullOrBlank()) {
                    Text(
                        errText,
                        color = StudioColors.LiveRedBright,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Medium
                    )
                }

                // Page / Channel Selector for logged-in Facebook or YouTube (Zero Stream Key!)
                if ((item.platform == PlatformType.FACEBOOK || item.platform == PlatformType.YOUTUBE) && item.connected) {
                    Box {
                        OutlinedButton(
                            onClick = {
                                if (item.targets.isEmpty()) vm.loadTargetsFor(item.platform)
                                targetMenuOpen = true
                            },
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(8.dp)
                        ) {
                            Icon(Icons.Rounded.ArrowDropDown, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(
                                text = when {
                                    !item.selectedTargetName.isNullOrBlank() ->
                                        if (item.platform == PlatformType.FACEBOOK) "เพจ: ${item.selectedTargetName}" else "ช่อง: ${item.selectedTargetName}"
                                    item.platform == PlatformType.FACEBOOK -> "เลือก Facebook Page"
                                    else -> "เลือกช่อง YouTube"
                                },
                                fontSize = 12.sp
                            )
                        }
                        DropdownMenu(
                            expanded = targetMenuOpen,
                            onDismissRequest = { targetMenuOpen = false }
                        ) {
                            if (item.targets.isEmpty()) {
                                DropdownMenuItem(
                                    text = { Text("กำลังโหลดรายการเพจ/ช่อง...") },
                                    onClick = {
                                        vm.loadTargetsFor(item.platform)
                                        targetMenuOpen = false
                                    }
                                )
                            } else {
                                item.targets.forEach { t ->
                                    DropdownMenuItem(
                                        text = { Text(t.name) },
                                        onClick = {
                                            vm.selectPlatformTarget(item.platform, t.id, t.name)
                                            targetMenuOpen = false
                                        }
                                    )
                                }
                            }
                        }
                    }
                }

                // Separate Login / Logout button per app
                if (item.platform != PlatformType.CUSTOM_RTMP) {
                    if (!item.connected) {
                        Button(
                            onClick = { launchOAuth(item.platform) },
                            colors = ButtonDefaults.buttonColors(containerColor = brandColor),
                            shape = RoundedCornerShape(8.dp),
                            modifier = Modifier.fillMaxWidth().height(40.dp)
                        ) {
                            Icon(Icons.Rounded.Link, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("ล็อกอิน ${item.platform.displayName} (ไม่ต้องใส่ Key)", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                        }
                    } else {
                        OutlinedButton(
                            onClick = { vm.logoutPlatform(item.platform) },
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = StudioColors.LiveRedBright),
                            shape = RoundedCornerShape(8.dp),
                            modifier = Modifier.fillMaxWidth().height(38.dp)
                        ) {
                            Icon(Icons.Rounded.Logout, contentDescription = null, modifier = Modifier.size(15.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("ออกจากระบบ ${item.platform.displayName}", fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            }
        }

        // Custom RTMP Direct Live (works directly from phone — Facebook Live, YouTube Live, or any RTMP server!)
        item {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(StudioColors.Surface)
                    .border(1.dp, StudioColors.Hairline, RoundedCornerShape(12.dp))
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(Icons.Rounded.Security, contentDescription = null, tint = StudioColors.OnAirGreenBright, modifier = Modifier.size(16.dp))
                    Text("RTMP / RTMPS ไลฟ์ตรงจากมือถือ (Keystore AES-256)", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                }
                Text(
                    "เลือกพรีเซ็ตด้านล่าง แล้ววาง Stream Key จากหน้า Facebook Live Producer / YouTube Studio เพื่อกดไลฟ์ได้ทันที",
                    color = StudioColors.TextSecondary,
                    fontSize = 11.sp
                )
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    SmallActionPill("Facebook Live") {
                        customUrl = "rtmps://live-api-s.facebook.com:443/rtmp/"
                        savedMsg = "ใส่ URL ของ Facebook Live แล้ว — วาง Stream Key ด้านล่างแล้วกดบันทึก"
                    }
                    SmallActionPill("YouTube Live") {
                        customUrl = "rtmp://a.rtmp.youtube.com/live2/"
                        savedMsg = "ใส่ URL ของ YouTube Live แล้ว — วาง Stream Key ด้านล่างแล้วกดบันทึก"
                    }
                }
                OutlinedTextField(
                    value = customUrl,
                    onValueChange = { customUrl = it },
                    label = { Text("RTMP / RTMPS Ingest URL (วางรวม Key ในช่องนี้ก็ได้)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = customKey,
                    onValueChange = { customKey = it },
                    label = { Text("Stream Key (เข้ารหัสในเครื่อง · เว้นว่างได้ถ้ารวมไว้ใน URL)") },
                    visualTransformation = PasswordVisualTransformation(),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Button(
                    onClick = {
                        val cleanUrl = customUrl.replace(Regex("\\s+"), "")
                        val cleanKey = customKey.replace(Regex("\\s+"), "")
                        val validEndpoint = com.multilivestudiopro.app.core.streaming.RtmpStreamingService
                            .hasValidStreamConfig(cleanUrl, cleanKey)
                        when {
                            !cleanUrl.startsWith("rtmp://", ignoreCase = true) &&
                                !cleanUrl.startsWith("rtmps://", ignoreCase = true) -> {
                                savedMsg = "URL ต้องขึ้นต้นด้วย rtmp:// หรือ rtmps://"
                            }
                            !validEndpoint -> {
                                savedMsg = "ยังไม่ได้ใส่ Stream Key! คัดลอก Stream Key จาก Facebook Live Producer / YouTube Studio มาวางก่อนครับ"
                            }
                            else -> {
                                keystore.saveSecret(KeystoreManager.KEY_CUSTOM_RTMP_URL, cleanUrl)
                                if (cleanKey.isNotBlank()) {
                                    keystore.saveSecret(KeystoreManager.KEY_CUSTOM_STREAM_KEY, cleanKey)
                                    customKey = ""
                                } else {
                                    keystore.removeSecret(KeystoreManager.KEY_CUSTOM_STREAM_KEY)
                                }
                                val nextSel = keystore.getSelectedPlatforms() + PlatformType.CUSTOM_RTMP.name
                                keystore.saveSelectedPlatforms(nextSel)
                                vm.refreshPlatforms()
                                savedMsg = "บันทึกเรียบร้อย · กลับหน้า Studio กด GO LIVE → เริ่มไลฟ์ RTMP ได้เลย!"
                            }
                        }
                    },
                    modifier = Modifier.fillMaxWidth().height(46.dp),
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Text("บันทึกปลายทาง RTMP พร้อมไลฟ์", fontWeight = FontWeight.SemiBold)
                }
                savedMsg?.let {
                    Text(it, color = StudioColors.OnAirGreenBright, fontSize = 11.sp)
                }
            }
        }

        // Editable Backend / Relay Server URL for Zero-Key OAuth Login
        item {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(StudioColors.Surface)
                    .border(1.dp, StudioColors.Hairline, RoundedCornerShape(12.dp))
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text("Server URL สำหรับล็อกอิน Facebook / Google", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                OutlinedTextField(
                    value = serverUrlInput,
                    onValueChange = { serverUrlInput = it },
                    label = { Text("Backend / Relay HTTPS URL") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = { vm.saveRelayBaseUrl(serverUrlInput) },
                        modifier = Modifier.weight(1f).height(40.dp),
                        shape = RoundedCornerShape(8.dp)
                    ) {
                        Text("บันทึก URL", fontSize = 11.sp)
                    }
                    Button(
                        onClick = {
                            vm.saveRelayBaseUrl(serverUrlInput)
                            vm.attemptOAuthLogin(PlatformType.FACEBOOK) { loginUrl ->
                                runCatching {
                                    context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(loginUrl)))
                                }
                            }
                        },
                        modifier = Modifier.weight(1f).height(40.dp),
                        shape = RoundedCornerShape(8.dp)
                    ) {
                        Text("ทดสอบล็อกอิน FB", fontSize = 11.sp)
                    }
                }
            }
        }
    }
}

@Composable
private fun SmallActionPill(label: String, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .background(StudioColors.SurfaceElevated)
            .border(1.dp, StudioColors.Hairline, RoundedCornerShape(8.dp))
            .clickable { onClick() }
            .padding(horizontal = 12.dp, vertical = 6.dp)
    ) {
        Text(label, color = StudioColors.TextPrimary, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
    }
}
