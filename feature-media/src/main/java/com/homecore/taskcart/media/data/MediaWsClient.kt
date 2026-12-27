package com.homecore.taskcart.media.data

import com.homecore.taskcart.media.MediaAuthProvider
import java.util.UUID
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicLong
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
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.decodeFromJsonElement
import kotlinx.serialization.json.encodeToJsonElement
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.longOrNull
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener

sealed interface MediaWsEvent {
    data class PlaybackState(val state: PlaybackStatePayload, val fromDeviceId: String?) : MediaWsEvent
    data class ControlCommand(
        val command: ControlCommandPayload,
        val fromDeviceId: String?,
        val target: String? = null
    ) : MediaWsEvent
    data class HandoffRequest(val request: HandoffRequestPayload, val fromDeviceId: String?) : MediaWsEvent
    data class HandoffStatus(val stage: String, val message: String) : MediaWsEvent
    data class HandoffError(val error: String) : MediaWsEvent
    data class SubtitleSyncResult(val result: SubtitleSyncResultPayload) : MediaWsEvent
    data class SubtitleBindingReady(
        val streamUrl: String?,
        val imdbId: String?,
        val season: Int?,
        val episode: Int?,
        val binding: ResolvedSubtitleBinding
    ) : MediaWsEvent
    data class SubtitleSwitch(
        val switch: SubtitleSwitchPayload,
        val fromDeviceId: String? = null,
        val target: String? = null
    ) : MediaWsEvent
    data class DevicePresence(
        val deviceId: String,
        val role: String?,
        val joined: Boolean
    ) : MediaWsEvent
    data class Raw(val envelope: MediaWsEnvelope) : MediaWsEvent
}

internal fun JsonObject.str(key: String): String? {
    val prim = this[key] as? JsonPrimitive ?: return null
    if (prim is JsonNull) return null
    return prim.contentOrNull
}

internal fun JsonObject.int(key: String): Int? = (this[key] as? JsonPrimitive)?.takeIf { it !is JsonNull }?.intOrNull

internal fun JsonObject.long(key: String): Long? = (this[key] as? JsonPrimitive)?.takeIf { it !is JsonNull }?.longOrNull

internal fun JsonObject.bool(key: String): Boolean? = (this[key] as? JsonPrimitive)?.takeIf { it !is JsonNull }?.booleanOrNull

internal fun parsePlaybackStateObject(st: JsonObject?): PlaybackStatePayload {
    if (st == null) return PlaybackStatePayload()
    val isPlaying = if (st.containsKey("paused") && st["paused"] !is JsonNull) {
        !(st.bool("paused") ?: true)
    } else {
        st.bool("is_playing") ?: false
    }
    val titleId = st.str("imdb_id") ?: st.str("title_id") ?: ""
    val mediaType = st.str("media_type") ?: st.str("type") ?: "movie"
    return PlaybackStatePayload(
        titleId = titleId,
        imdbId = titleId,
        title = st.str("title") ?: "",
        type = mediaType,
        mediaType = mediaType,
        season = st.int("season")?.takeIf { it > 0 },
        episode = st.int("episode")?.takeIf { it > 0 },
        streamUrl = st.str("stream_url")?.takeIf { it.isNotBlank() },
        positionMs = st.long("position_ms") ?: 0L,
        durationMs = st.long("duration_ms") ?: 0L,
        isPlaying = isPlaying,
        paused = !isPlaying,
        subtitleId = st.str("subtitle_id"),
        subtitleOffsetMs = st.long("subtitle_offset_ms") ?: st.long("offset_ms") ?: 0L,
        audioLang = st.str("audio_lang"),
        subtitleLang = st.str("subtitle_lang")
    )
}

class MediaWsClient(
    private val authProvider: MediaAuthProvider,
    val deviceId: String = "mobile-${UUID.randomUUID().toString().take(8)}",
    private val httpClient: OkHttpClient = OkHttpClient.Builder()
        .pingInterval(15, TimeUnit.SECONDS)
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(0, TimeUnit.MILLISECONDS)
        .build(),
    private val json: Json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
        explicitNulls = false
    },
    private val isNetworkAvailable: () -> Boolean = { true },
    val role: String = "mobile"
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val _connected = MutableStateFlow(false)
    val connected: StateFlow<Boolean> = _connected.asStateFlow()

    private val _events = MutableSharedFlow<MediaWsEvent>(extraBufferCapacity = 32)
    val events: SharedFlow<MediaWsEvent> = _events.asSharedFlow()

    var onTelemetry: ((level: String, category: String, event: String, message: String?, context: Map<String, Any?>) -> Unit)? = null

    @Volatile
    private var webSocket: WebSocket? = null

    @Volatile
    private var shouldReconnect = false

    private val connectionGeneration = AtomicLong(0L)
    private var reconnectJob: Job? = null
    private var reconnectAttempt = 0

    @Volatile
    private var waitingForBackoff = false

    @Volatile
    private var lastIncomingAtMs: Long = 0L

    @Volatile
    private var lastFailureTelemetryAtMs: Long = 0L

    internal fun isCurrentSocketGeneration(callbackGen: Long): Boolean =
        connectionGeneration.get() == callbackGen

    internal fun isWaitingForBackoff(): Boolean = waitingForBackoff

    internal fun markWaitingForBackoffForTest(active: Boolean, attempt: Int = 5) {
        waitingForBackoff = active
        reconnectAttempt = attempt
        shouldReconnect = true
        reconnectJob?.cancel()
        reconnectJob = scope.launch {
            delay(60_000L)
        }
    }

    internal fun currentReconnectAttempt(): Int = reconnectAttempt

    internal fun markFailureTelemetryEmittedForTest(tsMs: Long) {
        lastFailureTelemetryAtMs = tsMs
    }

    internal fun shouldEmitFailureTelemetry(
        attempt: Int,
        nowMs: Long,
        online: Boolean,
        active: Boolean
    ): Boolean {
        if (!active || !online || attempt < 2) return false
        return lastFailureTelemetryAtMs == 0L || (nowMs - lastFailureTelemetryAtMs) >= 60_000L
    }

    fun connect(force: Boolean = false) {
        shouldReconnect = true
        if (!force && (webSocket != null || reconnectJob?.isActive == true)) return
        if (force) {
            reconnectAttempt = 0
        }
        waitingForBackoff = false
        reconnectJob?.cancel()
        reconnectJob = scope.launch {
            openSocket()
        }
    }

    fun sendPing(): Boolean {
        return send(
            MediaWsEnvelope(
                type = "ping",
                deviceId = deviceId,
                role = role,
                timestamp = System.currentTimeMillis()
            )
        )
    }

    fun ensureAlive(maxIdleMs: Long = 25_000L, networkRestored: Boolean = false) {
        shouldReconnect = true
        if (waitingForBackoff) {
            if (networkRestored) {
                connect(force = true)
            }
            return
        }
        val idleMs = if (lastIncomingAtMs > 0L) System.currentTimeMillis() - lastIncomingAtMs else 0L
        if (!_connected.value || webSocket == null) {
            connect(force = false)
            return
        }
        if (idleMs > maxIdleMs || !sendPing()) {
            connect(force = true)
        }
    }

    fun pauseForBackground() {
        shouldReconnect = false
        waitingForBackoff = false
        connectionGeneration.incrementAndGet()
        reconnectJob?.cancel()
        reconnectJob = null
        val previous = webSocket
        webSocket = null
        previous?.close(1000, "App backgrounded")
        _connected.value = false
    }

    fun disconnect() {
        shouldReconnect = false
        waitingForBackoff = false
        reconnectAttempt = 0
        lastFailureTelemetryAtMs = 0L
        connectionGeneration.incrementAndGet()
        reconnectJob?.cancel()
        reconnectJob = null
        val previous = webSocket
        webSocket = null
        previous?.close(1000, "Client closing")
        _connected.value = false
    }

    internal fun encodePlaybackStateEnvelope(payload: PlaybackStatePayload, targetDeviceId: String? = null): String {
        val normalized = payload.copy(
            imdbId = payload.imdbId.ifBlank { payload.titleId },
            mediaType = payload.mediaType.ifBlank { payload.type },
            paused = !payload.isPlaying
        )
        val canonicalPayload = (json.encodeToJsonElement(normalized) as JsonObject).toMutableMap().apply {
            remove("title_id")
            remove("type")
            remove("is_playing")
            put("imdb_id", JsonPrimitive(normalized.imdbId))
            put("media_type", JsonPrimitive(normalized.mediaType))
            put("paused", JsonPrimitive(normalized.paused))
        }
        return json.encodeToString(
            MediaWsEnvelope(
                type = "playback.state",
                deviceId = deviceId,
                targetDeviceId = targetDeviceId,
                role = role,
                payload = JsonObject(canonicalPayload),
                timestamp = System.currentTimeMillis()
            )
        )
    }

    fun sendPlaybackState(payload: PlaybackStatePayload, targetDeviceId: String? = null): Boolean {
        val ws = webSocket ?: return false
        return runCatching {
            ws.send(encodePlaybackStateEnvelope(payload, targetDeviceId))
        }.getOrDefault(false)
    }

    fun sendControlCommand(payload: ControlCommandPayload, targetDeviceId: String? = null): Boolean {
        return send(
            MediaWsEnvelope(
                type = "control.cmd",
                deviceId = deviceId,
                targetDeviceId = targetDeviceId,
                role = role,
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
                role = role,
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
                role = role,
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
        if (!isNetworkAvailable()) {
            scheduleReconnect()
            return
        }
        val creds = authProvider.getCredentials()
        val httpBase = creds.serverUrl.trimEnd('/')
        val wsUrl = httpBase
            .replaceFirst("https://", "wss://")
            .replaceFirst("http://", "ws://") + "/api/media/ws"

        val parsed = httpBase.toHttpUrlOrNull() ?: return
        val fullUrl = parsed.newBuilder()
            .scheme(if (parsed.isHttps) "https" else "http")
            .encodedPath("/api/media/ws")
            .addQueryParameter("role", role)
            .addQueryParameter("device_id", deviceId)
            .build()
            .toString()
            .replaceFirst("https://", "wss://")
            .replaceFirst("http://", "ws://")

        val requestBuilder = Request.Builder().url(fullUrl.ifBlank { wsUrl })
        creds.token?.takeIf { it.isNotBlank() }?.let { token ->
            requestBuilder.header("Authorization", "Bearer $token")
        }

        val gen = connectionGeneration.incrementAndGet()
        val previous = webSocket
        webSocket = null
        previous?.cancel()
        webSocket = httpClient.newWebSocket(requestBuilder.build(), object : WebSocketListener() {
            override fun onOpen(webSocket: WebSocket, response: Response) {
                if (!isCurrentSocketGeneration(gen)) return
                reconnectAttempt = 0
                lastFailureTelemetryAtMs = 0L
                lastIncomingAtMs = System.currentTimeMillis()
                _connected.value = true
            }

            override fun onMessage(webSocket: WebSocket, text: String) {
                if (!isCurrentSocketGeneration(gen)) return
                lastIncomingAtMs = System.currentTimeMillis()
                handleIncoming(text)
            }

            override fun onClosing(webSocket: WebSocket, code: Int, reason: String) {
                if (!isCurrentSocketGeneration(gen)) return
                _connected.value = false
                webSocket.close(code, reason)
            }

            override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
                if (!isCurrentSocketGeneration(gen)) return
                if (this@MediaWsClient.webSocket === webSocket) {
                    this@MediaWsClient.webSocket = null
                }
                _connected.value = false
                if (code != 1000) {
                    onTelemetry?.invoke(
                        "warn",
                        "ws",
                        "ws_closed",
                        "WS closed ($code): $reason",
                        mapOf("code" to code, "attempt" to reconnectAttempt)
                    )
                }
                scheduleReconnect()
            }

            override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                if (!isCurrentSocketGeneration(gen)) return
                if (this@MediaWsClient.webSocket === webSocket) {
                    this@MediaWsClient.webSocket = null
                }
                _connected.value = false
                val nowMs = System.currentTimeMillis()
                if (shouldEmitFailureTelemetry(reconnectAttempt, nowMs, isNetworkAvailable(), shouldReconnect)) {
                    lastFailureTelemetryAtMs = nowMs
                    onTelemetry?.invoke(
                        "warn",
                        "ws",
                        "ws_failure",
                        t.message ?: "WebSocket failure",
                        mapOf("code" to response?.code, "attempt" to reconnectAttempt)
                    )
                }
                scheduleReconnect()
            }
        })
    }

    internal fun parseIncomingEvent(text: String): MediaWsEvent? {
        val envelope = runCatching {
            json.decodeFromString<MediaWsEnvelope>(text)
        }.getOrNull() ?: return null

        val obj = envelope.payload as? JsonObject
        return runCatching {
            when (envelope.type) {
                "playback.state" -> {
                    val fromDev = obj?.str("device_id") ?: envelope.deviceId
                    val st = (obj?.get("state") as? JsonObject) ?: obj
                    MediaWsEvent.PlaybackState(parsePlaybackStateObject(st), fromDev)
                }
                "control.cmd" -> {
                    val cmdObj = obj ?: return null
                    val fromDev = cmdObj.str("from") ?: envelope.deviceId
                    val target = cmdObj.str("target")
                    val commandName = cmdObj.str("command") ?: cmdObj.str("cmd") ?: cmdObj.str("action") ?: return null
                    val payload = ControlCommandPayload(
                        command = commandName,
                        target = target ?: "tv",
                        positionMs = cmdObj.long("position_ms"),
                        deltaMs = cmdObj.long("delta_ms"),
                        volume = cmdObj.int("volume"),
                        subtitleOffsetMs = cmdObj.long("subtitle_offset_ms") ?: cmdObj.long("offset_ms"),
                        subtitleId = cmdObj.str("subtitle_id"),
                        track = cmdObj.int("track"),
                        index = cmdObj.int("index"),
                        value = cmdObj.int("value"),
                        lang = cmdObj.str("lang") ?: cmdObj.str("audio_lang") ?: cmdObj.str("subtitle_lang"),
                        codec = cmdObj.str("codec")
                    )
                    MediaWsEvent.ControlCommand(payload, fromDev, target)
                }
                "handoff.status" -> {
                    val stage = obj?.str("stage") ?: ""
                    val msg = obj?.str("message") ?: return null
                    MediaWsEvent.HandoffStatus(stage, msg)
                }
                "handoff.error" -> {
                    val err = obj?.str("error") ?: "Não foi possível abrir o app na TV"
                    MediaWsEvent.HandoffError(err)
                }
                "handoff.start", "handoff.request" -> {
                    val fromDev = obj?.str("from") ?: envelope.deviceId
                    val target = obj?.str("target") ?: "tv"
                    val streamUrl = obj?.str("stream_url") ?: obj?.str("url") ?: ""
                    val titleId = obj?.str("imdb_id") ?: obj?.str("title_id") ?: ""
                    val type = obj?.str("media_type") ?: obj?.str("type") ?: "movie"
                    val offsetMs = obj?.long("subtitle_offset_ms") ?: obj?.long("offset_ms") ?: 0L
                    val payload = HandoffRequestPayload(
                        target = target,
                        titleId = titleId,
                        imdbId = titleId.takeIf { it.isNotBlank() },
                        title = obj?.str("title") ?: "",
                        type = type,
                        mediaType = type,
                        season = obj?.int("season")?.takeIf { it > 0 },
                        episode = obj?.int("episode")?.takeIf { it > 0 },
                        streamUrl = streamUrl,
                        url = streamUrl.takeIf { it.isNotBlank() },
                        positionMs = obj?.long("position_ms") ?: 0L,
                        subtitleId = obj?.str("subtitle_id"),
                        subtitleUrl = obj?.str("subtitle_url"),
                        subtitleLang = obj?.str("subtitle_lang"),
                        subtitleOffsetMs = offsetMs,
                        audioLang = obj?.str("audio_lang")
                    )
                    MediaWsEvent.HandoffRequest(payload, fromDev)
                }
                "subtitle.binding_ready" -> {
                    val bindingEl = obj?.get("binding")
                    val binding = bindingEl?.let {
                        runCatching { json.decodeFromJsonElement<ResolvedSubtitleBinding>(it) }.getOrNull()
                    }
                    if (binding != null) {
                        MediaWsEvent.SubtitleBindingReady(
                            streamUrl = obj.str("stream_url"),
                            imdbId = obj.str("imdb_id"),
                            season = obj.int("season")?.takeIf { it > 0 },
                            episode = obj.int("episode")?.takeIf { it > 0 },
                            binding = binding
                        )
                    } else {
                        MediaWsEvent.Raw(envelope)
                    }
                }
                "subtitle.sync_result" -> {
                    val payload = envelope.payload?.let {
                        json.decodeFromJsonElement<SubtitleSyncResultPayload>(it)
                    } ?: SubtitleSyncResultPayload()
                    MediaWsEvent.SubtitleSyncResult(payload)
                }
                "subtitle.switch" -> {
                    val fromDev = obj?.str("from") ?: envelope.deviceId
                    val target = obj?.str("target")
                    val payload = SubtitleSwitchPayload(
                        target = target ?: "tv",
                        subtitleId = obj?.str("subtitle_id") ?: "",
                        url = obj?.str("url") ?: obj?.str("subtitle_url"),
                        lang = obj?.str("lang"),
                        offsetMs = obj?.long("offset_ms") ?: 0L
                    )
                    MediaWsEvent.SubtitleSwitch(payload, fromDev, target)
                }
                "device.joined" -> {
                    val devObj = obj?.get("device") as? JsonObject
                    MediaWsEvent.DevicePresence(
                        deviceId = devObj?.str("device_id") ?: "",
                        role = devObj?.str("role"),
                        joined = true
                    )
                }
                "device.left" -> {
                    MediaWsEvent.DevicePresence(
                        deviceId = obj?.str("device_id") ?: "",
                        role = obj?.str("role"),
                        joined = false
                    )
                }
                "pong" -> null
                else -> MediaWsEvent.Raw(envelope)
            }
        }.getOrElse { MediaWsEvent.Raw(envelope) }
    }

    private fun handleIncoming(text: String) {
        val event = parseIncomingEvent(text) ?: return
        _events.tryEmit(event)
    }

    private fun scheduleReconnect() {
        if (!shouldReconnect) return
        val delayMs = (1000L * (1L shl reconnectAttempt.coerceAtMost(5))).coerceAtMost(30_000L)
        reconnectAttempt++
        reconnectJob?.cancel()
        waitingForBackoff = true
        reconnectJob = scope.launch {
            try {
                delay(delayMs)
            } finally {
                waitingForBackoff = false
            }
            if (shouldReconnect) {
                openSocket()
            }
        }
    }
}
