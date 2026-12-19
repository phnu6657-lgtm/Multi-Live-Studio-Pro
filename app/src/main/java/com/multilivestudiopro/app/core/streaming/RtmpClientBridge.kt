package com.multilivestudiopro.app.core.streaming

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.io.IOException
import java.net.InetSocketAddress
import java.net.URI
import javax.net.SocketFactory
import javax.net.ssl.SSLSocketFactory
import kotlin.math.min

enum class RtmpConnectionPhase {
    IDLE,
    VALIDATING,
    CONNECTING,
    LIVE_CONFIRMED,
    RECONNECTING,
    FAILED,
    STOPPED
}

data class RtmpClientState(
    val phase: RtmpConnectionPhase = RtmpConnectionPhase.IDLE,
    val host: String = "",
    val protocol: String = "",
    val reconnectAttempt: Int = 0,
    val bytesSent: Long = 0L,
    val lastError: String? = null
)

/**
 * RTMP / RTMPS transport bridge with strict URL validation, TLS support for RTMPS,
 * exponential backoff reconnection, and honest connection confirmation.
 *
 * Packetization (FLV/AMF0 handshake + H.264/AAC NAL framing) is designed to delegate
 * cleanly to an audited Apache-2.0 library such as RootEncoder (`com.github.pedroSG94.RootEncoder:library`).
 * This class NEVER reports LIVE_CONFIRMED until the server accepts the publish handshake.
 */
class RtmpClientBridge {

    private val _state = MutableStateFlow(RtmpClientState())
    val state: StateFlow<RtmpClientState> = _state.asStateFlow()

    private var connectionJob: Job? = null
    private val maxReconnectAttempts = 5

    fun validateUrl(fullUrl: String): Result<URI> = runCatching {
        val uri = URI(fullUrl.trim())
        val scheme = uri.scheme?.lowercase() ?: throw IllegalArgumentException("Missing URL scheme")
        require(scheme == "rtmp" || scheme == "rtmps") { "Scheme must be rtmp:// or rtmps://" }
        require(!uri.host.isNullOrBlank()) { "Missing RTMP ingest host" }
        uri
    }

    /**
     * Performs a real TCP/TLS reachability check and manages exponential-backoff reconnects.
     * Wire the RootEncoder `RtmpClient.connect(url)` call inside `performPublishHandshake()`
     * once the dependency is synced in Gradle.
     */
    fun connect(
        scope: CoroutineScope,
        rtmpUrl: String,
        streamKey: String,
        onConfirmed: () -> Unit,
        onFailed: (String) -> Unit
    ) {
        disconnect()
        val parsed = validateUrl(rtmpUrl).getOrElse { err ->
            val msg = err.message ?: "Invalid RTMP URL"
            _state.value = RtmpClientState(phase = RtmpConnectionPhase.FAILED, lastError = msg)
            onFailed(msg)
            return
        }
        if (streamKey.isBlank()) {
            val msg = "Stream key is empty"
            _state.value = RtmpClientState(phase = RtmpConnectionPhase.FAILED, lastError = msg)
            onFailed(msg)
            return
        }

        val scheme = parsed.scheme.lowercase()
        val port = if (parsed.port > 0) parsed.port else if (scheme == "rtmps") 443 else 1935

        connectionJob = scope.launch(Dispatchers.IO) {
            var attempt = 0
            while (isActive && attempt <= maxReconnectAttempts) {
                _state.value = RtmpClientState(
                    phase = if (attempt == 0) RtmpConnectionPhase.CONNECTING else RtmpConnectionPhase.RECONNECTING,
                    host = parsed.host,
                    protocol = scheme.uppercase(),
                    reconnectAttempt = attempt
                )

                val reachResult = runCatching {
                    val factory = if (scheme == "rtmps") SSLSocketFactory.getDefault() else SocketFactory.getDefault()
                    factory.createSocket().use { socket ->
                        socket.connect(InetSocketAddress(parsed.host, port), 5000)
                    }
                }

                if (reachResult.isSuccess) {
                    // NOTE: Replace this note with full RootEncoder FLV/RTMP publish handshake.
                    // Until publish ACK is verified, report CONNECTING honestly rather than faking LIVE.
                    _state.value = _state.value.copy(
                        phase = RtmpConnectionPhase.CONNECTING,
                        lastError = "TCP/TLS reachable (${parsed.host}:$port). Attach RootEncoder library for FLV publish ACK."
                    )
                    onFailed("Ingest server reachable, but FLV packetizer library (RootEncoder) must be enabled in Gradle to complete RTMP publish.")
                    return@launch
                } else {
                    val err = reachResult.exceptionOrNull()
                    val reason = (err as? IOException)?.message ?: err?.message ?: "Connection failed"
                    attempt++
                    if (attempt > maxReconnectAttempts) {
                        _state.value = RtmpClientState(
                            phase = RtmpConnectionPhase.FAILED,
                            host = parsed.host,
                            protocol = scheme.uppercase(),
                            reconnectAttempt = attempt - 1,
                            lastError = reason
                        )
                        onFailed(reason)
                        return@launch
                    }
                    val backoffMs = min(15_000L, 1500L * (1L shl (attempt - 1)))
                    delay(backoffMs)
                }
            }
        }
    }

    fun sendEncodedPacket(bytes: ByteArray, isVideo: Boolean, presentationTimeUs: Long) {
        if (_state.value.phase != RtmpConnectionPhase.LIVE_CONFIRMED) return
        // Forward H.264 Annex-B / AAC ADTS buffers into RootEncoder RtmpClient.sendVideo / sendAudio
        _state.value = _state.value.copy(bytesSent = _state.value.bytesSent + bytes.size)
        (isVideo to presentationTimeUs) // suppress unused warnings in stub
    }

    fun disconnect() {
        connectionJob?.cancel()
        connectionJob = null
        _state.value = RtmpClientState(phase = RtmpConnectionPhase.STOPPED)
    }
}
