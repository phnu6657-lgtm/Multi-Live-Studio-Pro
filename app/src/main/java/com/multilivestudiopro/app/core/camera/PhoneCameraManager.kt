package com.multilivestudiopro.app.core.camera

import android.content.Context
import android.util.Size
import androidx.camera.core.Camera
import androidx.camera.core.CameraSelector
import androidx.camera.core.FocusMeteringAction
import androidx.camera.core.Preview
import androidx.camera.core.SurfaceOrientedMeteringPointFactory
import androidx.camera.core.resolutionselector.ResolutionSelector
import androidx.camera.core.resolutionselector.ResolutionStrategy
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.core.content.ContextCompat
import androidx.lifecycle.LifecycleOwner
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class PhoneCameraUiState(
    val lensFacing: Int = CameraSelector.LENS_FACING_BACK,
    val zoomRatio: Float = 1.0f,
    val minZoom: Float = 1.0f,
    val maxZoom: Float = 4.0f,
    val exposureIndex: Int = 0,
    val minExposure: Int = -2,
    val maxExposure: Int = 2,
    val targetResolution: Size = Size(1280, 720)
)

/**
 * Manages built-in phone camera as CAM 4 via CameraX.
 * Supports live lens switching, zoom slider, exposure, and tap autofocus.
 */
class PhoneCameraManager(private val context: Context) {

    private var cameraProvider: ProcessCameraProvider? = null
    private var activeCamera: Camera? = null

    private val _state = MutableStateFlow(PhoneCameraUiState())
    val state: StateFlow<PhoneCameraUiState> = _state.asStateFlow()

    fun bind(
        lifecycleOwner: LifecycleOwner,
        surfaceProvider: Preview.SurfaceProvider,
        lensFacing: Int = _state.value.lensFacing,
        resolution: Size = _state.value.targetResolution
    ) {
        val future = ProcessCameraProvider.getInstance(context)
        future.addListener({
            val provider = future.get()
            cameraProvider = provider
            provider.unbindAll()

            val resSelector = ResolutionSelector.Builder()
                .setResolutionStrategy(
                    ResolutionStrategy(
                        resolution,
                        ResolutionStrategy.FALLBACK_RULE_CLOSEST_LOWER_THEN_HIGHER
                    )
                ).build()

            val preview = Preview.Builder()
                .setResolutionSelector(resSelector)
                .build()
                .also { it.setSurfaceProvider(surfaceProvider) }

            val selector = CameraSelector.Builder()
                .requireLensFacing(lensFacing)
                .build()

            val cam = provider.bindToLifecycle(lifecycleOwner, selector, preview)
            activeCamera = cam

            val zoomState = cam.cameraInfo.zoomState.value
            val expState = cam.cameraInfo.exposureState
            _state.value = _state.value.copy(
                lensFacing = lensFacing,
                targetResolution = resolution,
                minZoom = zoomState?.minZoomRatio ?: 1.0f,
                maxZoom = zoomState?.maxZoomRatio ?: 4.0f,
                zoomRatio = zoomState?.zoomRatio ?: 1.0f,
                minExposure = expState.exposureCompensationRange.lower,
                maxExposure = expState.exposureCompensationRange.upper,
                exposureIndex = expState.exposureCompensationIndex
            )
        }, ContextCompat.getMainExecutor(context))
    }

    fun switchCamera(lifecycleOwner: LifecycleOwner, surfaceProvider: Preview.SurfaceProvider) {
        val next = if (_state.value.lensFacing == CameraSelector.LENS_FACING_BACK) {
            CameraSelector.LENS_FACING_FRONT
        } else {
            CameraSelector.LENS_FACING_BACK
        }
        bind(lifecycleOwner, surfaceProvider, lensFacing = next)
    }

    fun setZoomRatio(ratio: Float) {
        val clamped = ratio.coerceIn(_state.value.minZoom, _state.value.maxZoom)
        activeCamera?.cameraControl?.setZoomRatio(clamped)
        _state.value = _state.value.copy(zoomRatio = clamped)
    }

    fun setExposure(index: Int) {
        val clamped = index.coerceIn(_state.value.minExposure, _state.value.maxExposure)
        activeCamera?.cameraControl?.setExposureCompensationIndex(clamped)
        _state.value = _state.value.copy(exposureIndex = clamped)
    }

    fun triggerAutoFocus(nx: Float = 0.5f, ny: Float = 0.5f) {
        val factory = SurfaceOrientedMeteringPointFactory(1f, 1f)
        val point = factory.createPoint(nx, ny)
        val action = FocusMeteringAction.Builder(point).build()
        activeCamera?.cameraControl?.startFocusAndMetering(action)
    }

    fun release() {
        cameraProvider?.unbindAll()
        activeCamera = null
    }
}
