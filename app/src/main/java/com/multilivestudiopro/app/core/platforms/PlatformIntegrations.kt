package com.multilivestudiopro.app.core.platforms

import com.multilivestudiopro.app.BuildConfig
import com.multilivestudiopro.app.core.security.KeystoreManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject

enum class PlatformType(val displayName: String, val oauthSlug: String) {
    FACEBOOK("Facebook Live", "facebook"),
    YOUTUBE("YouTube Live", "youtube"),
    TIKTOK("TikTok LIVE", "tiktok"),
    CUSTOM_RTMP("Custom RTMP", "custom_rtmp")
}

enum class IntegrationStatus {
    NOT_CONNECTED,
    CONNECTED_READY,
    INTEGRATION_PENDING,
    LIVE_CONFIRMED,
    DISCONNECTED,
    ERROR
}

data class PlatformTarget(
    val id: String,
    val name: String,
    val subtitle: String = ""
)

data class PlatformAccountState(
    val platform: PlatformType,
    val selected: Boolean = false,
    val connected: Boolean = false,
    val status: IntegrationStatus = IntegrationStatus.NOT_CONNECTED,
    val accountLabel: String = "",
    val targets: List<PlatformTarget> = emptyList(),
    val selectedTargetId: String? = null,
    val selectedTargetName: String? = null,
    val lastError: String? = null,
    val detailMessage: String = ""
)

data class AutoBroadcastResult(
    val platform: PlatformType,
    val ok: Boolean,
    val integrationPending: Boolean = false,
    val targetName: String = "",
    val broadcastId: String? = null,
    val message: String = ""
)

/**
 * Official zero-key API integration coordinator.
 * All OAuth client secrets remain strictly on the Relay Backend.
 * Each platform maintains an independent encrypted session in Android Keystore so
 * closing/reopening the app remembers every login and logout affects only that app.
 */
class PlatformIntegrations(private val keystore: KeystoreManager) {

    private val client = OkHttpClient()
    private val jsonMedia = "application/json; charset=utf-8".toMediaType()

    fun sessionKeyFor(platform: PlatformType): String? = when (platform) {
        PlatformType.FACEBOOK -> KeystoreManager.KEY_FB_ACCESS_TOKEN
        PlatformType.YOUTUBE -> KeystoreManager.KEY_YT_ACCESS_TOKEN
        PlatformType.TIKTOK -> KeystoreManager.KEY_TT_ACCESS_TOKEN
        PlatformType.CUSTOM_RTMP -> null
    }

    fun getRelayBaseUrl(): String {
        val saved = keystore.getSecret(KeystoreManager.KEY_RELAY_BASE_URL)?.trim().orEmpty()
        val raw = if (saved.startsWith("http://") || saved.startsWith("https://")) saved else BuildConfig.RELAY_BASE_URL
        return raw.trimEnd('/')
    }

    fun setRelayBaseUrl(url: String) {
        val clean = url.trim().trimEnd('/')
        if (clean.isBlank()) {
            keystore.removeSecret(KeystoreManager.KEY_RELAY_BASE_URL)
        } else {
            keystore.saveSecret(KeystoreManager.KEY_RELAY_BASE_URL, clean)
        }
    }

    fun getInitialStates(): List<PlatformAccountState> {
        val rememberedSelected = keystore.getSelectedPlatforms()
        val fbConnected = keystore.hasSecret(KeystoreManager.KEY_FB_ACCESS_TOKEN)
        val ytConnected = keystore.hasSecret(KeystoreManager.KEY_YT_ACCESS_TOKEN)
        val ttConnected = keystore.hasSecret(KeystoreManager.KEY_TT_ACCESS_TOKEN)
        val ttLiveCapable = keystore.getSecret(KeystoreManager.KEY_TT_LIVE_CAPABLE) == "true"
        val rtmpUrl = keystore.getSecret(KeystoreManager.KEY_CUSTOM_RTMP_URL).orEmpty().trim()
        val rtmpKey = keystore.getSecret(KeystoreManager.KEY_CUSTOM_STREAM_KEY).orEmpty().trim()
        val rtmpReady = com.multilivestudiopro.app.core.streaming.RtmpStreamingService.hasValidStreamConfig(rtmpUrl, rtmpKey)

        val fbTargetId = keystore.getSecret(KeystoreManager.KEY_FB_TARGET_ID)
        val fbTargetName = keystore.getSecret(KeystoreManager.KEY_FB_TARGET_NAME)
        val ytTargetId = keystore.getSecret(KeystoreManager.KEY_YT_TARGET_ID)
        val ytTargetName = keystore.getSecret(KeystoreManager.KEY_YT_TARGET_NAME)

        return listOf(
            PlatformAccountState(
                platform = PlatformType.FACEBOOK,
                selected = fbConnected && rememberedSelected.contains(PlatformType.FACEBOOK.name),
                connected = fbConnected,
                status = if (fbConnected) IntegrationStatus.CONNECTED_READY else IntegrationStatus.NOT_CONNECTED,
                accountLabel = keystore.getSecret(KeystoreManager.KEY_FB_ACCOUNT_NAME) ?: "",
                selectedTargetId = fbTargetId,
                selectedTargetName = fbTargetName,
                detailMessage = when {
                    fbConnected && !fbTargetName.isNullOrBlank() -> "จำบัญชีแล้ว · เพจ: $fbTargetName (สร้างไลฟ์อัตโนมัติ)"
                    fbConnected -> "ล็อกอินแล้ว · กรุณาเลือก Facebook Page"
                    else -> "กดเลือกเพื่อไปหน้าล็อกอิน Facebook (ไม่ต้องใส่ Stream Key)"
                }
            ),
            PlatformAccountState(
                platform = PlatformType.YOUTUBE,
                selected = ytConnected && rememberedSelected.contains(PlatformType.YOUTUBE.name),
                connected = ytConnected,
                status = if (ytConnected) IntegrationStatus.CONNECTED_READY else IntegrationStatus.NOT_CONNECTED,
                accountLabel = keystore.getSecret(KeystoreManager.KEY_YT_ACCOUNT_NAME) ?: "",
                selectedTargetId = ytTargetId,
                selectedTargetName = ytTargetName,
                detailMessage = when {
                    ytConnected && !ytTargetName.isNullOrBlank() -> "จำบัญชีแล้ว · ช่อง: $ytTargetName (สร้างไลฟ์อัตโนมัติ)"
                    ytConnected -> "ล็อกอิน Google แล้ว · กรุณาเลือกช่อง YouTube"
                    else -> "กดเลือกเพื่อไปหน้าล็อกอิน Google / YouTube (ไม่ต้องใส่ Stream Key)"
                }
            ),
            PlatformAccountState(
                platform = PlatformType.TIKTOK,
                selected = ttConnected && rememberedSelected.contains(PlatformType.TIKTOK.name),
                connected = ttConnected,
                status = if (ttConnected && ttLiveCapable) IntegrationStatus.CONNECTED_READY else IntegrationStatus.INTEGRATION_PENDING,
                accountLabel = keystore.getSecret(KeystoreManager.KEY_TT_ACCOUNT_NAME) ?: "",
                detailMessage = if (ttConnected) {
                    "ล็อกอินบัญชีแล้ว · การสร้างห้องไลฟ์อัตโนมัติรอสิทธิ์ TikTok LIVE API"
                } else {
                    "กดเลือกเพื่อไปหน้าล็อกอิน TikTok (รองรับการสร้างไลฟ์ทันทีเมื่อได้รับสิทธิ์ API)"
                }
            ),
            PlatformAccountState(
                platform = PlatformType.CUSTOM_RTMP,
                selected = rememberedSelected.contains(PlatformType.CUSTOM_RTMP.name),
                connected = rtmpReady,
                status = if (rtmpReady) IntegrationStatus.CONNECTED_READY else IntegrationStatus.NOT_CONNECTED,
                accountLabel = keystore.getSecret(KeystoreManager.KEY_CUSTOM_RTMP_URL) ?: "",
                detailMessage = "ตัวเลือกสำรอง RTMP/RTMPS — เลือกไลฟ์คู่กับ Facebook/YouTube/TikTok ได้"
            )
        )
    }

    fun saveOAuthCallback(platform: PlatformType, sessionToken: String, accountName: String, liveCapable: Boolean) {
        when (platform) {
            PlatformType.FACEBOOK -> {
                keystore.saveSecret(KeystoreManager.KEY_FB_ACCESS_TOKEN, sessionToken)
                if (accountName.isNotBlank()) keystore.saveSecret(KeystoreManager.KEY_FB_ACCOUNT_NAME, accountName)
            }
            PlatformType.YOUTUBE -> {
                keystore.saveSecret(KeystoreManager.KEY_YT_ACCESS_TOKEN, sessionToken)
                if (accountName.isNotBlank()) keystore.saveSecret(KeystoreManager.KEY_YT_ACCOUNT_NAME, accountName)
            }
            PlatformType.TIKTOK -> {
                keystore.saveSecret(KeystoreManager.KEY_TT_ACCESS_TOKEN, sessionToken)
                if (accountName.isNotBlank()) keystore.saveSecret(KeystoreManager.KEY_TT_ACCOUNT_NAME, accountName)
                keystore.saveSecret(KeystoreManager.KEY_TT_LIVE_CAPABLE, if (liveCapable) "true" else "false")
            }
            PlatformType.CUSTOM_RTMP -> Unit
        }
        // Automatically select the platform after login completes
        val nextSelected = keystore.getSelectedPlatforms() + platform.name
        keystore.saveSelectedPlatforms(nextSelected)
    }

    suspend fun fetchTargets(platform: PlatformType): Result<List<PlatformTarget>> = withContext(Dispatchers.IO) {
        runCatching {
            val key = sessionKeyFor(platform) ?: return@runCatching emptyList()
            val token = keystore.getSecret(key) ?: return@runCatching emptyList()
            val req = Request.Builder()
                .url("${getRelayBaseUrl()}/oauth/targets")
                .addHeader("Authorization", "Bearer $token")
                .get()
                .build()
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) error("HTTP ${resp.code}")
                val json = JSONObject(resp.body?.string() ?: "{}")
                val arr = json.optJSONArray("targets") ?: return@use emptyList()
                val list = mutableListOf<PlatformTarget>()
                for (i in 0 until arr.length()) {
                    val obj = arr.getJSONObject(i)
                    list.add(
                        PlatformTarget(
                            id = obj.optString("id"),
                            name = obj.optString("name"),
                            subtitle = obj.optString("subtitle")
                        )
                    )
                }
                val selId = json.optString("selectedTargetId")
                val selName = json.optString("selectedTargetName")
                if (selId.isNotBlank() && selName.isNotBlank()) {
                    saveSelectedTarget(platform, selId, selName)
                }
                list
            }
        }
    }

    suspend fun selectTarget(platform: PlatformType, targetId: String, targetName: String): Result<Unit> =
        withContext(Dispatchers.IO) {
            runCatching {
                saveSelectedTarget(platform, targetId, targetName)
                val key = sessionKeyFor(platform) ?: return@runCatching
                val token = keystore.getSecret(key) ?: return@runCatching
                val body = JSONObject().put("targetId", targetId).toString().toRequestBody(jsonMedia)
                val req = Request.Builder()
                    .url("${getRelayBaseUrl()}/oauth/select-target")
                    .addHeader("Authorization", "Bearer $token")
                    .post(body)
                    .build()
                client.newCall(req).execute().use { /* persist server-side when reachable */ }
            }
        }

    private fun saveSelectedTarget(platform: PlatformType, targetId: String, targetName: String) {
        when (platform) {
            PlatformType.FACEBOOK -> {
                keystore.saveSecret(KeystoreManager.KEY_FB_TARGET_ID, targetId)
                keystore.saveSecret(KeystoreManager.KEY_FB_TARGET_NAME, targetName)
            }
            PlatformType.YOUTUBE -> {
                keystore.saveSecret(KeystoreManager.KEY_YT_TARGET_ID, targetId)
                keystore.saveSecret(KeystoreManager.KEY_YT_TARGET_NAME, targetName)
            }
            else -> Unit
        }
    }

    /** Logs out ONLY the requested platform; all other logged-in apps remain untouched! */
    suspend fun logoutPlatform(platform: PlatformType) = withContext(Dispatchers.IO) {
        val key = sessionKeyFor(platform)
        val token = key?.let { keystore.getSecret(it) }
        if (!token.isNullOrBlank()) {
            runCatching {
                val req = Request.Builder()
                    .url("${getRelayBaseUrl()}/oauth/logout")
                    .addHeader("Authorization", "Bearer $token")
                    .post("{}".toRequestBody(jsonMedia))
                    .build()
                client.newCall(req).execute().close()
            }
        }
        when (platform) {
            PlatformType.FACEBOOK -> {
                keystore.removeSecret(KeystoreManager.KEY_FB_ACCESS_TOKEN)
                keystore.removeSecret(KeystoreManager.KEY_FB_ACCOUNT_NAME)
                keystore.removeSecret(KeystoreManager.KEY_FB_TARGET_ID)
                keystore.removeSecret(KeystoreManager.KEY_FB_TARGET_NAME)
            }
            PlatformType.YOUTUBE -> {
                keystore.removeSecret(KeystoreManager.KEY_YT_ACCESS_TOKEN)
                keystore.removeSecret(KeystoreManager.KEY_YT_REFRESH_TOKEN)
                keystore.removeSecret(KeystoreManager.KEY_YT_ACCOUNT_NAME)
                keystore.removeSecret(KeystoreManager.KEY_YT_TARGET_ID)
                keystore.removeSecret(KeystoreManager.KEY_YT_TARGET_NAME)
            }
            PlatformType.TIKTOK -> {
                keystore.removeSecret(KeystoreManager.KEY_TT_ACCESS_TOKEN)
                keystore.removeSecret(KeystoreManager.KEY_TT_ACCOUNT_NAME)
                keystore.removeSecret(KeystoreManager.KEY_TT_LIVE_CAPABLE)
            }
            PlatformType.CUSTOM_RTMP -> {
                keystore.removeSecret(KeystoreManager.KEY_CUSTOM_RTMP_URL)
                keystore.removeSecret(KeystoreManager.KEY_CUSTOM_STREAM_KEY)
            }
        }
        keystore.saveSelectedPlatforms(keystore.getSelectedPlatforms() - platform.name)
    }

    /**
     * Automatically creates a live broadcast for a single platform (no manual Stream Key!).
     * Failures are isolated per platform so other selected apps continue live streaming.
     */
    suspend fun createAutoBroadcast(platform: PlatformType, title: String): AutoBroadcastResult =
        withContext(Dispatchers.IO) {
            if (platform == PlatformType.TIKTOK) {
                return@withContext AutoBroadcastResult(
                    platform = platform,
                    ok = false,
                    integrationPending = true,
                    message = "รอสิทธิ์ TikTok LIVE API Third-Party Streaming (แพลตฟอร์มอื่นยังไลฟ์ต่อได้ปกติ)"
                )
            }
            if (platform == PlatformType.CUSTOM_RTMP) {
                val url = keystore.getSecret(KeystoreManager.KEY_CUSTOM_RTMP_URL).orEmpty().trim()
                val key = keystore.getSecret(KeystoreManager.KEY_CUSTOM_STREAM_KEY).orEmpty().trim()
                val ready = com.multilivestudiopro.app.core.streaming.RtmpStreamingService.hasValidStreamConfig(url, key)
                return@withContext AutoBroadcastResult(
                    platform = platform,
                    ok = ready,
                    message = if (ready) "พร้อมส่งออก RTMP ตรงจากโทรศัพท์ทันที (ไม่ต้องผ่าน Relay)" else "ยังไม่ได้ใส่ Stream Key ของ Facebook / YouTube"
                )
            }
            val key = sessionKeyFor(platform) ?: return@withContext AutoBroadcastResult(platform, false, message = "Unsupported")
            val token = keystore.getSecret(key) ?: return@withContext AutoBroadcastResult(platform, false, message = "ยังไม่ได้ล็อกอิน ${platform.displayName}")

            runCatching {
                val body = JSONObject()
                    .put("title", title.ifBlank { "Multi Live Studio Pro" })
                    .put("description", "Live broadcast")
                    .toString()
                    .toRequestBody(jsonMedia)
                val req = Request.Builder()
                    .url("${getRelayBaseUrl()}/oauth/broadcast/create")
                    .addHeader("Authorization", "Bearer $token")
                    .post(body)
                    .build()
                client.newCall(req).execute().use { resp ->
                    val json = JSONObject(resp.body?.string() ?: "{}")
                    if (!resp.isSuccessful) {
                        val err = json.optString("error", "สร้างไลฟ์ ${platform.displayName} ไม่สำเร็จ")
                        return@runCatching AutoBroadcastResult(
                            platform = platform,
                            ok = false,
                            integrationPending = json.optString("status") == "integration_pending",
                            message = err
                        )
                    }
                    AutoBroadcastResult(
                        platform = platform,
                        ok = true,
                        targetName = json.optString("targetName"),
                        broadcastId = json.optString("broadcastId"),
                        message = "สร้างไลฟ์ ${platform.displayName} อัตโนมัติแล้ว"
                    )
                }
            }.getOrElse { err ->
                AutoBroadcastResult(
                    platform = platform,
                    ok = false,
                    message = "${platform.displayName} เชื่อมต่อ Relay ไม่สำเร็จ (${err.message ?: "network error"})"
                )
            }
        }

    data class OAuthProbeResult(
        val canLaunchBrowser: Boolean,
        val loginUrl: String = "",
        val message: String = ""
    )

    /**
     * Checks whether the configured Backend / Relay Server is reachable and whether
     * Meta/Google/TikTok OAuth credentials are actually configured on it.
     */
    suspend fun checkOAuthReadiness(platform: PlatformType): OAuthProbeResult = withContext(Dispatchers.IO) {
        val base = getRelayBaseUrl()
        if (base.contains("example.com", ignoreCase = true) || !base.startsWith("http")) {
            return@withContext OAuthProbeResult(
                canLaunchBrowser = false,
                message = "ยังไม่ได้ตั้งค่า Server URL สำหรับล็อกอิน ${platform.displayName} — ใช้ช่องทาง Custom RTMP (Facebook/YouTube Preset) ด้านล่างเพื่อไลฟ์สดได้ทันทีครับ"
            )
        }

        // First probe Express web backend (/api/auth/status)
        val statusResult = runCatching {
            val req = Request.Builder().url("$base/api/auth/status").get().build()
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@use null
                JSONObject(resp.body?.string() ?: "{}")
            }
        }.getOrNull()

        if (statusResult != null) {
            val platformsObj = statusResult.optJSONObject("platforms")
            val entry = platformsObj?.optJSONObject(platform.oauthSlug)
            val configured = entry?.optBoolean("configured", false) == true
            if (!configured) {
                val missingKeyHint = when (platform) {
                    PlatformType.FACEBOOK -> "META_APP_ID / META_APP_SECRET"
                    PlatformType.YOUTUBE -> "GOOGLE_CLIENT_ID / GOOGLE_CLIENT_SECRET"
                    PlatformType.TIKTOK -> "TIKTOK_CLIENT_KEY / TIKTOK_CLIENT_SECRET"
                    PlatformType.CUSTOM_RTMP -> ""
                }
                return@withContext OAuthProbeResult(
                    canLaunchBrowser = false,
                    message = "ติดต่อเซิร์ฟเวอร์ได้แล้ว แต่ยังไม่ได้ตั้งค่า $missingKeyHint จึงยังล็อกอิน ${platform.displayName} ตรงไม่ได้ · แนะนำใช้ปุ่ม Custom RTMP (Facebook Live Preset) ด้านล่างใส่ Stream Key เพื่อไลฟ์สดได้ทันทีครับ"
                )
            }
            return@withContext OAuthProbeResult(
                canLaunchBrowser = true,
                loginUrl = "$base/api/auth/${platform.oauthSlug}/start"
            )
        }

        // Otherwise check standalone Relay Server (/api/health)
        val relayHealth = checkRelayHealth()
        if (relayHealth.isSuccess) {
            return@withContext OAuthProbeResult(
                canLaunchBrowser = true,
                loginUrl = "$base/oauth/${platform.oauthSlug}/start"
            )
        }

        OAuthProbeResult(
            canLaunchBrowser = false,
            message = "ติดต่อเซิร์ฟเวอร์ล็อกอินไม่ได้ ($base) · กรุณาตรวจสอบอินเทอร์เน็ต หรือใช้ช่องทาง Custom RTMP ด้านล่างเพื่อไลฟ์สดได้ทันทีครับ"
        )
    }

    suspend fun checkRelayHealth(): Result<JSONObject> = withContext(Dispatchers.IO) {
        runCatching {
            val req = Request.Builder()
                .url("${getRelayBaseUrl()}/api/health")
                .get()
                .build()
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) error("Relay HTTP ${resp.code}")
                JSONObject(resp.body?.string() ?: "{}")
            }
        }
    }
}
