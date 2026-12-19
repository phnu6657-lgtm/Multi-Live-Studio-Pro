package com.multilivestudiopro.app.core.monitor

import android.app.ActivityManager
import android.content.Context
import android.os.Build
import android.os.PowerManager

data class HardwareSnapshot(
    val deviceModel: String,
    val apiLevel: Int,
    val ramUsedMb: Long,
    val ramTotalMb: Long,
    val ramPercent: Int,
    val thermalStatusLabel: String,
    val lowMemoryWarning: Boolean,
    val lowResourceModeRecommended: Boolean
)

/**
 * Monitors Xiaomi Redmi 14C (8GB RAM / HyperOS) system health in real time.
 * Recommends Low Resource Mode before opening 3 simultaneous USB capture cards if RAM > 78%.
 */
class HardwareMonitor(private val context: Context) {

    fun sample(): HardwareSnapshot {
        val am = context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
        val info = ActivityManager.MemoryInfo()
        am.getMemoryInfo(info)

        val totalMb = info.totalMem / (1024L * 1024L)
        val availMb = info.availMem / (1024L * 1024L)
        val usedMb = (totalMb - availMb).coerceAtLeast(0L)
        val pct = if (totalMb > 0) ((usedMb * 100L) / totalMb).toInt() else 0

        val thermalLabel = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val pm = context.getSystemService(Context.POWER_SERVICE) as PowerManager
            when (pm.currentThermalStatus) {
                PowerManager.THERMAL_STATUS_NONE -> "Nominal"
                PowerManager.THERMAL_STATUS_LIGHT -> "Light"
                PowerManager.THERMAL_STATUS_MODERATE -> "Moderate"
                PowerManager.THERMAL_STATUS_SEVERE -> "Severe"
                PowerManager.THERMAL_STATUS_CRITICAL -> "Critical"
                else -> "Elevated"
            }
        } else {
            "API < 29"
        }

        return HardwareSnapshot(
            deviceModel = "${Build.MANUFACTURER} ${Build.MODEL}",
            apiLevel = Build.VERSION.SDK_INT,
            ramUsedMb = usedMb,
            ramTotalMb = totalMb,
            ramPercent = pct,
            thermalStatusLabel = thermalLabel,
            lowMemoryWarning = info.lowMemory || pct >= 82,
            lowResourceModeRecommended = pct >= 75
        )
    }
}
