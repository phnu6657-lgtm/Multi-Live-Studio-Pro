package com.multilivestudiopro.app.core.security

import android.content.Context
import android.content.SharedPreferences
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey

/**
 * Stores per-platform opaque OAuth session IDs, remembered account labels,
 * selected Page/Channel IDs, and Custom RTMP backup credentials encrypted
 * using Android Keystore (AES-256-GCM). Never logs credential values.
 */
class KeystoreManager(context: Context) {

    private val masterKey = MasterKey.Builder(context)
        .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
        .build()

    private val prefs: SharedPreferences = EncryptedSharedPreferences.create(
        context,
        "mlsp_secure_vault",
        masterKey,
        EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
        EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
    )

    fun saveSecret(key: String, value: String) {
        prefs.edit().putString(key, value).apply()
    }

    fun getSecret(key: String): String? = prefs.getString(key, null)

    fun removeSecret(key: String) {
        prefs.edit().remove(key).apply()
    }

    fun hasSecret(key: String): Boolean = !prefs.getString(key, null).isNullOrBlank()

    fun saveSelectedPlatforms(platformNames: Set<String>) {
        prefs.edit().putStringSet(KEY_SELECTED_PLATFORMS, platformNames).apply()
    }

    fun getSelectedPlatforms(): Set<String> =
        prefs.getStringSet(KEY_SELECTED_PLATFORMS, emptySet())?.toSet() ?: emptySet()

    companion object {
        // Facebook (separate login & Page selection)
        const val KEY_FB_ACCESS_TOKEN = "fb_access_token"
        const val KEY_FB_ACCOUNT_NAME = "fb_account_name"
        const val KEY_FB_TARGET_ID = "fb_target_id"
        const val KEY_FB_TARGET_NAME = "fb_target_name"

        // YouTube (separate login & Channel selection)
        const val KEY_YT_ACCESS_TOKEN = "yt_access_token"
        const val KEY_YT_REFRESH_TOKEN = "yt_refresh_token"
        const val KEY_YT_ACCOUNT_NAME = "yt_account_name"
        const val KEY_YT_TARGET_ID = "yt_target_id"
        const val KEY_YT_TARGET_NAME = "yt_target_name"

        // TikTok (separate login & approval tracking)
        const val KEY_TT_ACCESS_TOKEN = "tt_access_token"
        const val KEY_TT_ACCOUNT_NAME = "tt_account_name"
        const val KEY_TT_LIVE_CAPABLE = "tt_live_capable"

        // Custom RTMP backup destination
        const val KEY_CUSTOM_RTMP_URL = "custom_rtmp_url"
        const val KEY_CUSTOM_STREAM_KEY = "custom_stream_key"

        // Relay session, editable backend URL, & remembered multi-platform selection
        const val KEY_RELAY_BASE_URL = "relay_base_url"
        const val KEY_RELAY_SESSION_TOKEN = "relay_session_token"
        const val KEY_SELECTED_PLATFORMS = "selected_platforms_set"
    }
}
