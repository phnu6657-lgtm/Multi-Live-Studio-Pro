package com.multilivestudiopro.app.core.security

import android.content.Context
import android.content.SharedPreferences
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey

/**
 * Stores OAuth tokens, refresh tokens, and Custom RTMP stream keys encrypted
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

    companion object {
        const val KEY_FB_ACCESS_TOKEN = "fb_access_token"
        const val KEY_YT_ACCESS_TOKEN = "yt_access_token"
        const val KEY_YT_REFRESH_TOKEN = "yt_refresh_token"
        const val KEY_CUSTOM_RTMP_URL = "custom_rtmp_url"
        const val KEY_CUSTOM_STREAM_KEY = "custom_stream_key"
        const val KEY_RELAY_SESSION_TOKEN = "relay_session_token"
    }
}
