package com.multilivestudiopro.app.ui

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.multilivestudiopro.app.BuildConfig
import com.multilivestudiopro.app.core.platforms.IntegrationStatus
import com.multilivestudiopro.app.core.platforms.PlatformAccountState
import com.multilivestudiopro.app.core.platforms.PlatformIntegrations
import com.multilivestudiopro.app.core.platforms.PlatformType
import com.multilivestudiopro.app.core.security.KeystoreManager

@Composable
fun PlatformsScreen(
    integrations: PlatformIntegrations,
    keystore: KeystoreManager
) {
    val context = LocalContext.current
    var platforms by remember { mutableStateOf(integrations.getInitialStates()) }
    var customUrl by remember { mutableStateOf(keystore.getSecret(KeystoreManager.KEY_CUSTOM_RTMP_URL) ?: "") }
    var customKey by remember { mutableStateOf("") }
    var savedBanner by remember { mutableStateOf<String?>(null) }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF0B0D10))
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Platforms & Accounts", color = Color(0xFFE6E9EE), fontSize = 20.sp, fontWeight = FontWeight.Bold)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TextButton(onClick = { platforms = platforms.map { it.copy(selected = true) } }) {
                        Text("All")
                    }
                    TextButton(onClick = { platforms = platforms.map { it.copy(selected = false) } }) {
                        Text("Clear")
                    }
                }
            }
        }

        items(platforms, key = { it.platform.name }) { item ->
            val statusColor = when (item.status) {
                IntegrationStatus.CONNECTED_READY -> Color(0xFF4ADE80)
                IntegrationStatus.INTEGRATION_PENDING -> Color(0xFFF59E0B)
                IntegrationStatus.ERROR -> Color(0xFFF87171)
                IntegrationStatus.NOT_CONNECTED -> Color(0xFF9CA3AF)
            }
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Color(0xFF13171D), RoundedCornerShape(10.dp))
                    .border(
                        1.dp,
                        if (item.selected) Color(0xFF2563EB) else Color(0xFF272E38),
                        RoundedCornerShape(10.dp)
                    )
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(
                            checked = item.selected,
                            onCheckedChange = { checked ->
                                platforms = platforms.map {
                                    if (it.platform == item.platform) it.copy(selected = checked) else it
                                }
                            }
                        )
                        Column {
                            Text(item.platform.name.replace('_', ' '), color = Color.White, fontWeight = FontWeight.SemiBold)
                            Text(item.status.name.replace('_', ' '), color = statusColor, fontSize = 11.sp)
                        }
                    }

                    if (item.platform == PlatformType.FACEBOOK || item.platform == PlatformType.YOUTUBE) {
                        val slug = item.platform.name.lowercase()
                        Button(
                            onClick = {
                                val url = "${BuildConfig.RELAY_BASE_URL}/oauth/$slug/start"
                                val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url))
                                runCatching { context.startActivity(intent) }
                            },
                            modifier = Modifier.height(38.dp)
                        ) {
                            Text("OAuth Connect", fontSize = 12.sp)
                        }
                    }
                }
                Text(item.detailMessage, color = Color(0xFF9CA3AF), fontSize = 12.sp)
            }
        }

        item {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Color(0xFF13171D), RoundedCornerShape(10.dp))
                    .border(1.dp, Color(0xFF272E38), RoundedCornerShape(10.dp))
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text("Custom RTMP Fallback (Android Keystore)", color = Color.White, fontWeight = FontWeight.SemiBold)
                OutlinedTextField(
                    value = customUrl,
                    onValueChange = { customUrl = it },
                    label = { Text("RTMP / RTMPS URL") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = customKey,
                    onValueChange = { customKey = it },
                    label = { Text("Stream Key (Encrypted AES-256-GCM)") },
                    visualTransformation = PasswordVisualTransformation(),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Button(
                    onClick = {
                        if (customUrl.startsWith("rtmp://") || customUrl.startsWith("rtmps://")) {
                            keystore.saveSecret(KeystoreManager.KEY_CUSTOM_RTMP_URL, customUrl.trim())
                            if (customKey.isNotBlank()) {
                                keystore.saveSecret(KeystoreManager.KEY_CUSTOM_STREAM_KEY, customKey.trim())
                                customKey = ""
                            }
                            savedBanner = "Saved securely into Android Keystore"
                            platforms = integrations.getInitialStates()
                        } else {
                            savedBanner = "URL must start with rtmp:// or rtmps://"
                        }
                    },
                    modifier = Modifier.fillMaxWidth().height(46.dp)
                ) {
                    Text("Save Encrypted RTMP")
                }
                savedBanner?.let {
                    Text(it, color = Color(0xFF4ADE80), fontSize = 12.sp)
                }
            }
        }
    }
}
