package com.homecore.taskcart.media.data

import com.homecore.taskcart.media.MediaAuthProvider
import java.util.UUID
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.decodeFromJsonElement
import kotlinx.serialization.json.encodeToJsonElement
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener

sealed interface MediaWsEvent {
    data class PlaybackState(val state: PlaybackStatePayload, val fromDeviceId: String?) : MediaWsEvent
    data class ControlCommand(val command: ControlCommandPayload, val fromDeviceId: String?) : MediaWsEvent
    data class HandoffRequest(val request: HandoffRequestPayload, val fromDeviceId: String?) : MediaWsEvent
    data class SubtitleSyncResult(val result: SubtitleSyncResultPayload) : MediaWsEvent
    data class SubtitleSwitch(val switch: SubtitleSwitchPayload) : MediaWsEvent
    data class Raw(val envelope: MediaWsEnvelope) : MediaWsEvent
}

class MediaWsClient(
    private val authProvider: MediaAuthProvider,
    val deviceId: String = "mobile-${UUID.randomUUID().toString().take(8)}",
    private val httpClient: OkHttpClient = OkHttpClient.Builder()
        .pingInterval(20, TimeUnit.SECONDS)
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(0, TimeUnit.MILLISECONDS)
        .build(),
    private val json: Json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
        explicitNulls = false
    }
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val _connected = MutableStateFlow(false)
    val connected: StateFlow<Boolean> = _connected.asStateFlow()

    private val _events = MutableSharedFlow<MediaWsEvent>(extraBufferCapacity = 32)
    val events: SharedFlow<MediaWsEvent> = _events.asSharedFlow()

    @Volatile
    private var webSocket: WebSocket? = null

    @Volatile
    private var shouldReconnect = false

    private var reconnectJob: Job? = null
    private var reconnectAttempt = 0

    fun connect() {
        shouldReconnect = true
        reconnectJob?.cancel()
        reconnectJob = scope.launch {
            openSocket()
        }
    }

    fun disconnect() {
        shouldReconnect = false
        reconnectJob?.cancel()
        reconnectJob = null
        webSocket?.close(1000, "Client closing")
        webSocket = null
        _connected.value = false
    }

    fun sendPlaybackState(payload: PlaybackStatePayload, targetDeviceId: String? = null): Boolean {
        return send(
            MediaWsEnvelope(
                type = "playback.state",
                deviceId = deviceId,
                targetDeviceId = targetDeviceId,
                role = "mobile",
                payload = json.encodeToJsonElement(payload),
                timestamp = System.currentTimeMillis()
            )
        )
    }

    fun sendControlCommand(payload: ControlCommandPayload, targetDeviceId: String? = null): Boolean {
        return send(
            MediaWsEnvelope(
                type = "control.cmd",
                deviceId = deviceId,
                targetDeviceId = targetDeviceId,
                role = "mobile",
                payload = json.encodeToJsonElement(payload),
                timestamp = System.currentTimeMillis()
            )
        )
    }

    fun sendHandoffRequest(payload: HandoffRequestPayload, targetDeviceId: String? = null): Boolean {
        return send(
            MediaWsEnvelope(
                type = "handoff.request",
                deviceId = deviceId,
                targetDeviceId = targetDeviceId,
                role = "mobile",
                payload = json.encodeToJsonElement(payload),
                timestamp = System.currentTimeMillis()
            )
        )
    }

    fun sendSubtitleSwitch(payload: SubtitleSwitchPayload, targetDeviceId: String? = null): Boolean {
        return send(
            MediaWsEnvelope(
                type = "subtitle.switch",
                deviceId = deviceId,
                targetDeviceId = targetDeviceId,
                role = "mobile",
                payload = json.encodeToJsonElement(payload),
                timestamp = System.currentTimeMillis()
            )
        )
    }

    private fun send(envelope: MediaWsEnvelope): Boolean {
        val ws = webSocket ?: return false
        return runCatching {
            ws.send(json.encodeToString(envelope))
        }.getOrDefault(false)
    }

    private suspend fun openSocket() {
        val creds = authProvider.getCredentials()
        val httpBase = creds.serverUrl.trimEnd('/')
        val wsUrl = httpBase
            .replaceFirst("https://", "wss://")
            .replaceFirst("http://", "ws://") + "/api/media/ws"

        val parsed = httpBase.toHttpUrlOrNull() ?: return
        val fullUrl = parsed.newBuilder()
            .scheme(if (parsed.isHttps) "https" else "http")
            .encodedPath("/api/media/ws")
            .addQueryParameter("role", "mobile")
            .addQueryParameter("device_id", deviceId)
            .build()
            .toString()
            .replaceFirst("https://", "wss://")
            .replaceFirst("http://", "ws://")

        val requestBuilder = Request.Builder().url(fullUrl.ifBlank { wsUrl })
        creds.token?.takeIf { it.isNotBlank() }?.let { token ->
            requestBuilder.header("Authorization", "Bearer $token")
        }

        webSocket?.cancel()
        webSocket = httpClient.newWebSocket(requestBuilder.build(), object : WebSocketListener() {
            override fun onOpen(webSocket: WebSocket, response: Response) {
                reconnectAttempt = 0
                _connected.value = true
            }

            override fun onMessage(webSocket: WebSocket, text: String) {
                handleIncoming(text)
            }

            override fun onClosing(webSocket: WebSocket, code: Int, reason: String) {
                _connected.value = false
                webSocket.close(code, reason)
            }

            override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
                _connected.value = false
                scheduleReconnect()
            }

            override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                _connected.value = false
                scheduleReconnect()
            }
        })
    }

    private fun handleIncoming(text: String) {
        val envelope = runCatching {
            json.decodeFromString<MediaWsEnvelope>(text)
        }.getOrNull() ?: return

        val event: MediaWsEvent = runCatching {
            when (envelope.type) {
                "playback.state" -> {
                    val payload = envelope.payload?.let {
                        json.decodeFromJsonElement<PlaybackStatePayload>(it)
                    } ?: PlaybackStatePayload()
                    MediaWsEvent.PlaybackState(payload, envelope.deviceId)
                }
                "control.cmd" -> {
                    val payload = envelope.payload?.let {
                        json.decodeFromJsonElement<ControlCommandPayload>(it)
                    } ?: return
                    MediaWsEvent.ControlCommand(payload, envelope.deviceId)
                }
                "handoff.request" -> {
                    val payload = envelope.payload?.let {
                        json.decodeFromJsonElement<HandoffRequestPayload>(it)
                    } ?: return
                    MediaWsEvent.HandoffRequest(payload, envelope.deviceId)
                }
                "subtitle.sync_result" -> {
                    val payload = envelope.payload?.let {
                        json.decodeFromJsonElement<SubtitleSyncResultPayload>(it)
                    } ?: SubtitleSyncResultPayload()
                    MediaWsEvent.SubtitleSyncResult(payload)
                }
                "subtitle.switch" -> {
                    val payload = envelope.payload?.let {
                        json.decodeFromJsonElement<SubtitleSwitchPayload>(it)
                    } ?: return
                    MediaWsEvent.SubtitleSwitch(payload)
                }
                else -> MediaWsEvent.Raw(envelope)
            }
        }.getOrElse { MediaWsEvent.Raw(envelope) }

        _events.tryEmit(event)
    }

    private fun scheduleReconnect() {
        if (!shouldReconnect) return
        val delayMs = (1000L * (1L shl reconnectAttempt.coerceAtMost(5))).coerceAtMost(30_000L)
        reconnectAttempt++
        reconnectJob?.cancel()
        reconnectJob = scope.launch {
            delay(delayMs)
            if (shouldReconnect) {
                openSocket()
            }
        }
    }
}
