package com.multilivestudiopro.app.core.usb

import android.graphics.SurfaceTexture
import android.hardware.usb.UsbDevice
import android.hardware.usb.UsbManager
import android.view.Surface
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class UvcNegotiatedStream(
    val slot: Int,
    val deviceName: String,
    val profile: CaptureProfile,
    val format: VideoFormatType,
    val active: Boolean,
    val frameCount: Long = 0L,
    val droppedFrames: Long = 0L,
    val lastError: String? = null
)

/**
 * Bridge connecting Android USB Host descriptors (UsbManager / UsbDeviceConnection)
 * to a native libuvc backend (loaded via JNI library `mlsp_uvc` when compiled with NDK,
 * or via an audited Apache-2.0 wrapper such as UVCCamera / AndroidUSBCamera).
 *
 * Implements automatic resolution/FPS fallback negotiation:
 *   1080p30 -> 720p30 -> 480p30 -> 720p15 -> 480p15
 */
class UvcStreamBridge(
    private val usbManager: UsbManager,
    private val captureManager: UsbCaptureManager
) {
    private val _streams = MutableStateFlow<Map<Int, UvcNegotiatedStream>>(emptyMap())
    val streams: StateFlow<Map<Int, UvcNegotiatedStream>> = _streams.asStateFlow()

    private val nativeHandles = mutableMapOf<Int, Long>()
    private val activeSurfaces = mutableMapOf<Int, Surface>()

    val isNativeLibraryLoaded: Boolean = runCatching {
        System.loadLibrary("mlsp_uvc")
        true
    }.getOrDefault(false)

    /**
     * Opens a USB HDMI Capture Card on slot 1..3 and binds its decoded output
     * directly to the GlVideoMixer external OES SurfaceTexture (zero-copy GPU path).
     */
    fun openStreamToSurface(
        slot: Int,
        device: UsbDevice,
        surfaceTexture: SurfaceTexture,
        preferredStartIndex: Int = 0
    ): Result<UvcNegotiatedStream> {
        if (!usbManager.hasPermission(device)) {
            return Result.failure(SecurityException("USB permission not granted for ${device.deviceName}"))
        }
        val connection = usbManager.openDevice(device)
            ?: return Result.failure(IllegalStateException("UsbManager.openDevice() returned null"))

        val fd = connection.fileDescriptor
        val outputSurface = Surface(surfaceTexture)
        val candidates = captureManager.fallbackProfiles.drop(preferredStartIndex)

        if (!isNativeLibraryLoaded) {
            outputSurface.release()
            connection.close()
            val errorMsg = "Native libmlsp_uvc.so not built yet — enable externalNativeBuild in app/build.gradle.kts with libuvc/libusb"
            updateSlotState(
                slot,
                UvcNegotiatedStream(
                    slot = slot,
                    deviceName = device.deviceName,
                    profile = candidates.first(),
                    format = VideoFormatType.MJPEG,
                    active = false,
                    lastError = errorMsg
                )
            )
            return Result.failure(UnsatisfiedLinkError(errorMsg))
        }

        // Probe resolution/FPS candidates top-down until native UVC negotiation succeeds
        for (profile in candidates) {
            val handle = nativeOpenUvc(
                fd = fd,
                vendorId = device.vendorId,
                productId = device.productId,
                width = profile.width,
                height = profile.height,
                fps = profile.fps,
                formatCode = FORMAT_MJPEG
            )
            if (handle != 0L) {
                val started = nativeStartPreview(handle, outputSurface)
                if (started) {
                    nativeHandles[slot] = handle
                    activeSurfaces[slot] = outputSurface
                    val state = UvcNegotiatedStream(
                        slot = slot,
                        deviceName = device.deviceName,
                        profile = profile,
                        format = VideoFormatType.MJPEG,
                        active = true
                    )
                    updateSlotState(slot, state)
                    return Result.success(state)
                } else {
                    nativeCloseUvc(handle)
                }
            }
        }

        outputSurface.release()
        connection.close()
        val failed = UvcNegotiatedStream(
            slot = slot,
            deviceName = device.deviceName,
            profile = candidates.last(),
            format = VideoFormatType.UNKNOWN,
            active = false,
            lastError = "All fallback profiles (1080p30 -> 480p15) rejected by USB device or bandwidth limit"
        )
        updateSlotState(slot, failed)
        return Result.failure(IllegalStateException(failed.lastError))
    }

    /**
     * Stops only the specified slot without disturbing other active HDMI capture cards.
     */
    fun closeSlot(slot: Int) {
        val handle = nativeHandles.remove(slot)
        if (handle != null && isNativeLibraryLoaded) {
            runCatching { nativeStopPreview(handle) }
            runCatching { nativeCloseUvc(handle) }
        }
        activeSurfaces.remove(slot)?.release()
        _streams.value = _streams.value - slot
    }

    fun closeAll() {
        nativeHandles.keys.toList().forEach { closeSlot(it) }
    }

    private fun updateSlotState(slot: Int, state: UvcNegotiatedStream) {
        _streams.value = _streams.value + (slot to state)
    }

    // Native JNI declarations implemented in src/main/cpp/uvc_bridge.cpp
    private external fun nativeOpenUvc(
        fd: Int,
        vendorId: Int,
        productId: Int,
        width: Int,
        height: Int,
        fps: Int,
        formatCode: Int
    ): Long

    private external fun nativeStartPreview(handle: Long, surface: Surface): Boolean
    private external fun nativeStopPreview(handle: Long)
    private external fun nativeCloseUvc(handle: Long)

    companion object {
        const val FORMAT_MJPEG = 1
        const val FORMAT_YUY2 = 2
        const val FORMAT_NV12 = 3
        const val FORMAT_H264 = 4
    }
}
