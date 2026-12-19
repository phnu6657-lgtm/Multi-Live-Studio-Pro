package com.multilivestudiopro.app.core.platforms

import com.multilivestudiopro.app.BuildConfig
import com.multilivestudiopro.app.core.security.KeystoreManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject

enum class PlatformType { FACEBOOK, TIKTOK, YOUTUBE, CUSTOM_RTMP }

enum class IntegrationStatus {
    NOT_CONNECTED,
    CONNECTED_READY,
    INTEGRATION_PENDING,
    ERROR
}

data class PlatformAccountState(
    val platform: PlatformType,
    val selected: Boolean = false,
    val status: IntegrationStatus = IntegrationStatus.NOT_CONNECTED,
    val accountLabel: String = "",
    val detailMessage: String = ""
)

/**
 * Official API integration coordinator.
 * All OAuth client secrets remain strictly on the Relay Backend.
 * TikTok strictly enforces authorized API / Stream permission checks — no scraping or key bypasses.
 */
class PlatformIntegrations(private val keystore: KeystoreManager) {

    private val client = OkHttpClient()

    fun getInitialStates(): List<PlatformAccountState> = listOf(
        PlatformAccountState(
            platform = PlatformType.FACEBOOK,
            status = if (keystore.hasSecret(KeystoreManager.KEY_FB_ACCESS_TOKEN)) {
                IntegrationStatus.CONNECTED_READY
            } else IntegrationStatus.NOT_CONNECTED,
            detailMessage = "Uses Meta Graph API OAuth & Page Live Broadcast"
        ),
        PlatformAccountState(
            platform = PlatformType.YOUTUBE,
            status = if (keystore.hasSecret(KeystoreManager.KEY_YT_ACCESS_TOKEN)) {
                IntegrationStatus.CONNECTED_READY
            } else IntegrationStatus.NOT_CONNECTED,
            detailMessage = "Uses YouTube Data API v3 LiveBroadcast + LiveStream"
        ),
        PlatformAccountState(
            platform = PlatformType.TIKTOK,
            status = IntegrationStatus.INTEGRATION_PENDING,
            detailMessage = "Requires official TikTok LIVE third-party streaming approval"
        ),
        PlatformAccountState(
            platform = PlatformType.CUSTOM_RTMP,
            status = if (keystore.hasSecret(KeystoreManager.KEY_CUSTOM_RTMP_URL)) {
                IntegrationStatus.CONNECTED_READY
            } else IntegrationStatus.NOT_CONNECTED,
            detailMessage = "Direct RTMP/RTMPS fallback stored in Android Keystore"
        )
    )

    suspend fun checkRelayHealth(): Result<JSONObject> = withContext(Dispatchers.IO) {
        runCatching {
            val req = Request.Builder()
                .url("${BuildConfig.RELAY_BASE_URL}/api/health")
                .get()
                .build()
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) error("Relay HTTP ${resp.code}")
                JSONObject(resp.body?.string() ?: "{}")
            }
        }
    }
}
