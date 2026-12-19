package com.multilivestudiopro.app.core.usb

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.hardware.usb.UsbConstants
import android.hardware.usb.UsbDevice
import android.hardware.usb.UsbManager
import android.os.Build
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class CaptureProfile(
    val width: Int,
    val height: Int,
    val fps: Int,
    val label: String
)

enum class VideoFormatType { MJPEG, YUY2, NV12, H264, UNKNOWN }

data class UsbCaptureCardState(
    val slot: Int, // 1, 2, or 3 (CAM 1, CAM 2, CAM 3)
    val deviceName: String,
    val productName: String,
    val vendorIdHex: String,
    val productIdHex: String,
    val hasPermission: Boolean,
    val connected: Boolean,
    val activeProfile: CaptureProfile?,
    val videoFormat: VideoFormatType,
    val estimatedBandwidthMbps: Float,
    val uvcInterfaceCount: Int,
    val error: String? = null
)

/**
 * Manages up to 3 simultaneous USB HDMI UVC Capture Cards on Xiaomi Redmi 14C.
 * Uses automatic fallback resolution/FPS probing because USB 2.0 OTG bandwidth
 * (~280-340 Mbps usable) limits uncompressed multi-camera streams.
 */
class UsbCaptureManager(private val context: Context) {

    private val usbManager = context.getSystemService(Context.USB_SERVICE) as UsbManager
    private val actionUsbPermission = "${context.packageName}.USB_PERMISSION"

    private val _cards = MutableStateFlow<List<UsbCaptureCardState>>(emptyList())
    val cards: StateFlow<List<UsbCaptureCardState>> = _cards.asStateFlow()

    // Mandatory fallback probe order specified for Redmi 14C stability
    val fallbackProfiles = listOf(
        CaptureProfile(1920, 1080, 30, "1080p30"),
        CaptureProfile(1280, 720, 30, "720p30"),
        CaptureProfile(854, 480, 30, "480p30"),
        CaptureProfile(1280, 720, 15, "720p15"),
        CaptureProfile(854, 480, 15, "480p15")
    )

    private val slotAssignments = LinkedHashMap<String, Int>() // deviceName -> slot 1..3

    private val usbReceiver = object : BroadcastReceiver() {
        override fun onReceive(ctx: Context, intent: Intent) {
            when (intent.action) {
                UsbManager.ACTION_USB_DEVICE_ATTACHED,
                UsbManager.ACTION_USB_DEVICE_DETACHED,
                actionUsbPermission -> {
                    scanDevices()
                }
            }
        }
    }

    fun register() {
        val filter = IntentFilter().apply {
            addAction(UsbManager.ACTION_USB_DEVICE_ATTACHED)
            addAction(UsbManager.ACTION_USB_DEVICE_DETACHED)
            addAction(actionUsbPermission)
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            context.registerReceiver(usbReceiver, filter, Context.RECEIVER_NOT_EXPORTED)
        } else {
            context.registerReceiver(usbReceiver, filter)
        }
        scanDevices()
    }

    fun unregister() {
        runCatching { context.unregisterReceiver(usbReceiver) }
    }

    fun scanDevices() {
        val uvcDevices = usbManager.deviceList.values
            .filter { isUvcCaptureDevice(it) }
            .sortedBy { it.deviceName }

        // Remove disconnected devices without disrupting remaining camera slots
        val activeNames = uvcDevices.map { it.deviceName }.toSet()
        slotAssignments.keys.retainAll(activeNames)

        // Assign free slots 1..3
        for (device in uvcDevices) {
            if (!slotAssignments.containsKey(device.deviceName)) {
                val used = slotAssignments.values.toSet()
                val nextSlot = (1..3).firstOrNull { it !in used }
                if (nextSlot != null) {
                    slotAssignments[device.deviceName] = nextSlot
                }
            }
        }

        val list = uvcDevices.mapNotNull { device ->
            val slot = slotAssignments[device.deviceName] ?: return@mapNotNull null
            val uvcCount = (0 until device.interfaceCount).count { idx ->
                device.getInterface(idx).interfaceClass == UsbConstants.USB_CLASS_VIDEO
            }
            val safeProfile = recommendProfileForCount(uvcDevices.size)
            val estMbps = estimateMjpegBandwidthMbps(safeProfile)
            UsbCaptureCardState(
                slot = slot,
                deviceName = device.deviceName,
                productName = device.productName ?: "USB UVC Capture",
                vendorIdHex = String.format("0x%04X", device.vendorId),
                productIdHex = String.format("0x%04X", device.productId),
                hasPermission = usbManager.hasPermission(device),
                connected = true,
                activeProfile = safeProfile,
                videoFormat = VideoFormatType.MJPEG,
                estimatedBandwidthMbps = estMbps,
                uvcInterfaceCount = uvcCount
            )
        }.sortedBy { it.slot }

        _cards.value = list
    }

    fun requestPermission(deviceName: String) {
        val device = usbManager.deviceList[deviceName] ?: return
        val flags = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            PendingIntent.FLAG_MUTABLE
        } else {
            0
        }
        val pi = PendingIntent.getBroadcast(context, device.deviceId, Intent(actionUsbPermission), flags)
        usbManager.requestPermission(device, pi)
    }

    private fun isUvcCaptureDevice(device: UsbDevice): Boolean {
        if (device.deviceClass == UsbConstants.USB_CLASS_VIDEO) return true
        for (i in 0 until device.interfaceCount) {
            if (device.getInterface(i).interfaceClass == UsbConstants.USB_CLASS_VIDEO) {
                return true
            }
        }
        return false
    }

    /**
     * Conservative initial bandwidth profile selector for USB 2.0 OTG hubs on Redmi 14C.
     * Actual runtime negotiation must probe libuvc descriptors and drop down if frames stall.
     */
    fun recommendProfileForCount(activeCount: Int): CaptureProfile {
        return when {
            activeCount <= 1 -> fallbackProfiles[0] // 1080p30
            activeCount == 2 -> fallbackProfiles[1] // 720p30
            else -> fallbackProfiles[2]             // 480p30 (safe starting point for 3 cards)
        }
    }

    private fun estimateMjpegBandwidthMbps(profile: CaptureProfile): Float {
        // Typical 1:10 to 1:15 MJPEG compression ratio from MacroSilicon MS2109/MS2130
        val rawBitsPerSec = profile.width.toLong() * profile.height.toLong() * 16L * profile.fps.toLong()
        val mjpegBits = rawBitsPerSec / 12.0
        return (mjpegBits / 1_000_000.0).toFloat()
    }
}
