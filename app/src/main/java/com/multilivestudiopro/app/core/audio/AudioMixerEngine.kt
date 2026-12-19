package com.multilivestudiopro.app.core.audio

import android.annotation.SuppressLint
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.log10
import kotlin.math.sqrt

enum class AudioInputSource { PHONE_MIC, CAM1_UAC, CAM2_UAC, CAM3_UAC, USB_AUDIO_INTERFACE }

data class AudioMixerState(
    val selectedSource: AudioInputSource = AudioInputSource.PHONE_MIC,
    val lockAudioSource: Boolean = true, // Keep audio constant even when switching video cameras
    val muted: Boolean = false,
    val gain: Float = 1.0f, // 0.0f to 2.0f
    val monitoringEnabled: Boolean = false,
    val levelDb: Float = -60f,
    val running: Boolean = false
)

/**
 * Low-latency PCM audio capture and metering engine.
 * Supports locking audio independently of video switching and software gain scaling.
 */
class AudioMixerEngine {

    private val sampleRate = 48000
    private val channelConfig = AudioFormat.CHANNEL_IN_MONO
    private val encoding = AudioFormat.ENCODING_PCM_16BIT
    private var audioRecord: AudioRecord? = null
    private var captureJob: Job? = null

    private val _state = MutableStateFlow(AudioMixerState())
    val state: StateFlow<AudioMixerState> = _state.asStateFlow()

    @SuppressLint("MissingPermission")
    fun start(scope: CoroutineScope, onPcmFrame: (ShortArray, Int, Long) -> Unit) {
        if (captureJob?.isActive == true) return
        val minBuf = AudioRecord.getMinBufferSize(sampleRate, channelConfig, encoding)
        val bufferSize = (minBuf * 2).coerceAtLeast(4096)
        audioRecord = AudioRecord(
            MediaRecorder.AudioSource.CAMCORDER,
            sampleRate,
            channelConfig,
            encoding,
            bufferSize
        )
        audioRecord?.startRecording()
        _state.value = _state.value.copy(running = true)

        captureJob = scope.launch(Dispatchers.IO) {
            val pcm = ShortArray(1024)
            while (isActive) {
                val read = audioRecord?.read(pcm, 0, pcm.size) ?: break
                if (read > 0) {
                    val current = _state.value
                    var sumSq = 0.0
                    for (i in 0 until read) {
                        val scaled = if (current.muted) 0 else (pcm[i] * current.gain).toInt()
                            .coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt())
                        pcm[i] = scaled.toShort()
                        val norm = abs(scaled) / 32768.0
                        sumSq += norm * norm
                    }
                    val rms = sqrt(sumSq / read)
                    val db = if (rms > 1e-6) (20.0 * log10(rms)).toFloat().coerceIn(-60f, 0f) else -60f
                    _state.value = current.copy(levelDb = db)
                    onPcmFrame(pcm, read, System.nanoTime() / 1000L)
                }
            }
        }
    }

    fun setMuted(muted: Boolean) {
        _state.value = _state.value.copy(muted = muted)
    }

    fun setGain(gain: Float) {
        _state.value = _state.value.copy(gain = gain.coerceIn(0f, 2f))
    }

    fun setSource(source: AudioInputSource) {
        _state.value = _state.value.copy(selectedSource = source)
    }

    fun setLockAudio(locked: Boolean) {
        _state.value = _state.value.copy(lockAudioSource = locked)
    }

    fun stop() {
        captureJob?.cancel()
        captureJob = null
        runCatching { audioRecord?.stop() }
        runCatching { audioRecord?.release() }
        audioRecord = null
        _state.value = _state.value.copy(running = false, levelDb = -60f)
    }
}
