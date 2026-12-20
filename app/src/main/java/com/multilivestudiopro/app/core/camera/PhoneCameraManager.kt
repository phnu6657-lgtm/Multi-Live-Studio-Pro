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
    val targetResolution: Size = Size(1280, 720),
    val isSwitchingLens: Boolean = false
)

/**
 * Manages built-in phone camera as CAM 4 via CameraX.
 *
 * Optimizations for fast switching (no long black screen):
 * - Caches ProcessCameraProvider and reuses the same Preview UseCase & ResolutionSelector.
 * - Avoids redundant re-binding if the same lens and surface are already active.
 * - Pre-warms the camera provider right on creation so the first switch is snappy.
 */
class PhoneCameraManager(private val context: Context) {

    private val mainExecutor = ContextCompat.getMainExecutor(context)
    private var cameraProvider: ProcessCameraProvider? = null
    private var previewUseCase: Preview? = null
    private var activeCamera: Camera? = null
    private var boundLensFacing: Int? = null
    private var boundSurfaceProvider: Preview.SurfaceProvider? = null

    private val _state = MutableStateFlow(PhoneCameraUiState())
    val state: StateFlow<PhoneCameraUiState> = _state.asStateFlow()

    init {
        // Pre-warm ProcessCameraProvider asynchronously so switching/binding is immediate
        val future = ProcessCameraProvider.getInstance(context)
        future.addListener({
            runCatching { cameraProvider = future.get() }
        }, mainExecutor)
    }

    fun bind(
        lifecycleOwner: LifecycleOwner,
        surfaceProvider: Preview.SurfaceProvider,
        lensFacing: Int = _state.value.lensFacing,
        resolution: Size = _state.value.targetResolution,
        forceRebind: Boolean = false
    ) {
        // Fast path: already bound to the exact same lens & surface -> instant (0ms)!
        if (!forceRebind && activeCamera != null && boundLensFacing == lensFacing && boundSurfaceProvider === surfaceProvider) {
            return
        }

        val existing = cameraProvider
        if (existing != null) {
            bindWithProvider(existing, lifecycleOwner, surfaceProvider, lensFacing, resolution)
            return
        }

        val future = ProcessCameraProvider.getInstance(context)
        future.addListener({
            runCatching {
                val provider = future.get()
                cameraProvider = provider
                bindWithProvider(provider, lifecycleOwner, surfaceProvider, lensFacing, resolution)
            }.onFailure {
                _state.value = _state.value.copy(isSwitchingLens = false)
            }
        }, mainExecutor)
    }

    private fun bindWithProvider(
        provider: ProcessCameraProvider,
        lifecycleOwner: LifecycleOwner,
        surfaceProvider: Preview.SurfaceProvider,
        lensFacing: Int,
        resolution: Size
    ) {
        val reusePreview = previewUseCase ?: Preview.Builder()
            .setResolutionSelector(
                ResolutionSelector.Builder()
                    .setResolutionStrategy(
                        ResolutionStrategy(
                            resolution,
                            ResolutionStrategy.FALLBACK_RULE_CLOSEST_LOWER_THEN_HIGHER
                        )
                    )
                    .build()
            )
            .build()
            .also { previewUseCase = it }

        if (boundSurfaceProvider !== surfaceProvider) {
            reusePreview.setSurfaceProvider(surfaceProvider)
            boundSurfaceProvider = surfaceProvider
        }

        // Only unbind the preview use case (faster than tearing down unrelated pipelines)
        runCatching { provider.unbind(reusePreview) }

        val selector = CameraSelector.Builder()
            .requireLensFacing(lensFacing)
            .build()

        runCatching {
            val cam = provider.bindToLifecycle(lifecycleOwner, selector, reusePreview)
            activeCamera = cam
            boundLensFacing = lensFacing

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
                exposureIndex = expState.exposureCompensationIndex,
                isSwitchingLens = false
            )
        }.onFailure {
            _state.value = _state.value.copy(isSwitchingLens = false)
        }
    }

    fun switchCamera(lifecycleOwner: LifecycleOwner, surfaceProvider: Preview.SurfaceProvider) {
        val next = if (_state.value.lensFacing == CameraSelector.LENS_FACING_BACK) {
            CameraSelector.LENS_FACING_FRONT
        } else {
            CameraSelector.LENS_FACING_BACK
        }
        _state.value = _state.value.copy(isSwitchingLens = true)
        bind(lifecycleOwner, surfaceProvider, lensFacing = next, forceRebind = true)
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
        runCatching { cameraProvider?.unbindAll() }
        activeCamera = null
        boundLensFacing = null
        boundSurfaceProvider = null
        previewUseCase = null
    }
}
