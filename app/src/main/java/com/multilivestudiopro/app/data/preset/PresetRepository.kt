package com.multilivestudiopro.app.data.preset

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

private val Context.presetDataStore by preferencesDataStore(name = "mlsp_presets")

@Serializable
data class BroadcastPreset(
    val id: String,
    val name: String,
    val platforms: List<String>,
    val defaultCamera: String = "CAM1",
    val resolution: String = "720p",
    val fps: Int = 30,
    val audioSource: String = "PHONE_MIC",
    val showComments: Boolean = false
)

class PresetRepository(private val context: Context) {

    private val presetsKey = stringPreferencesKey("saved_presets_json")
    private val json = Json { ignoreUnknownKeys = true }

    val presets: Flow<List<BroadcastPreset>> = context.presetDataStore.data.map { prefs ->
        val raw = prefs[presetsKey]
        if (raw.isNullOrBlank()) defaultPresets()
        else runCatching { json.decodeFromString<List<BroadcastPreset>>(raw) }
            .getOrDefault(defaultPresets())
    }

    suspend fun savePresets(list: List<BroadcastPreset>) {
        context.presetDataStore.edit { prefs ->
            prefs[presetsKey] = json.encodeToString(list)
        }
    }

    private fun defaultPresets() = listOf(
        BroadcastPreset("p1", "PRESET 1: Facebook + YouTube", listOf("FACEBOOK", "YOUTUBE"), "CAM1", "720p", 30),
        BroadcastPreset("p2", "PRESET 2: Facebook + TikTok + YouTube", listOf("FACEBOOK", "TIKTOK", "YOUTUBE"), "CAM1", "720p", 30),
        BroadcastPreset("p3", "PRESET 3: งานคอนเสิร์ต 3 กล้อง", listOf("FACEBOOK", "YOUTUBE"), "CAM1", "480p", 30, "USB_AUDIO_INTERFACE"),
        BroadcastPreset("p4", "PRESET 4: ถ่ายทอดสดทั่วไป", listOf("YOUTUBE"), "PHONE", "720p", 30)
    )
}
