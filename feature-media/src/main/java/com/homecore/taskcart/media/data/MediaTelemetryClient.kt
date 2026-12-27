package com.homecore.taskcart.media.data

import java.util.ArrayDeque
import java.util.UUID
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject

private val RD_PATH_REGEX = Regex("""(/realdebrid/)[^/?&#"'\s]+""", RegexOption.IGNORE_CASE)
private val RD_ENC_PATH_REGEX = Regex("""(%2frealdebrid%2f)[^%&#"'\s]+""", RegexOption.IGNORE_CASE)
private val KV_SECRET_REGEX = Regex(
    """((?:realdebrid|token|api_key|apikey|access_token|authorization)(?:=|%3d))[^&;\s"'\]}]+""",
    RegexOption.IGNORE_CASE
)
private val BEARER_REGEX = Regex("""(bearer\s+)[^\s&;"'\]}]+""", RegexOption.IGNORE_CASE)

private val SENSITIVE_CONTEXT_KEYS = setOf(
    "token",
    "api_key",
    "apikey",
    "authorization",
    "rd_api_key",
    "secret",
    "password",
    "cookie",
    "access_token",
    "refresh_token"
)

fun sanitizeTelemetryText(raw: String): String {
    var s = RD_PATH_REGEX.replace(raw, "$1[REDACTED]")
    s = RD_ENC_PATH_REGEX.replace(s, "$1[REDACTED]")
    s = KV_SECRET_REGEX.replace(s, "$1[REDACTED]")
    s = BEARER_REGEX.replace(s, "$1[REDACTED]")
    return s
}

fun sanitizeTelemetryContext(map: Map<String, Any?>): JsonObject = buildJsonObject {
    for ((key, value) in map) {
        if (key.lowercase() in SENSITIVE_CONTEXT_KEYS) {
            put(key, JsonPrimitive("[REDACTED]"))
        } else {
            when (value) {
                null -> put(key, JsonNull)
                is Boolean -> put(key, JsonPrimitive(value))
                is Number -> {
                    val d = value.toDouble()
                    if (d.isFinite()) put(key, JsonPrimitive(value))
                }
                is String -> put(key, JsonPrimitive(sanitizeTelemetryText(value).take(500)))
                else -> put(key, JsonPrimitive(sanitizeTelemetryText(value.toString()).take(500)))
            }
        }
    }
}

class MediaTelemetryClient(
    private val deviceId: String,
    private val appVersion: String = "android-taskcart",
    private val sessionId: String = "android-${UUID.randomUUID().toString().take(8)}",
    private val maxQueueSize: Int = 40,
    private val flushIntervalMs: Long = 20_000L,
    private val errorFlushCooldownMs: Long = 2_000L,
    private val nowMs: () -> Long = { System.currentTimeMillis() },
    private val scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.IO),
    private val autoSchedule: Boolean = true,
    private val source: String = "android",
    private val sender: suspend (List<TelemetryEventPayload>) -> Unit
) {
    private val lock = Any()
    private val queue = ArrayDeque<TelemetryEventPayload>()
    private val flushing = AtomicBoolean(false)
    @Volatile
    private var lastErrorFlushAtMs = 0L
    private var tickerJob: Job? = null

    init {
        if (autoSchedule && flushIntervalMs > 0L) {
            tickerJob = scope.launch {
                while (isActive) {
                    delay(flushIntervalMs)
                    if (queueSize() > 0) {
                        flushNow()
                    }
                }
            }
        }
    }

    fun queueSize(): Int = synchronized(lock) { queue.size }

    fun record(
        level: String,
        category: String,
        event: String,
        imdbId: String? = null,
        valueMs: Double? = null,
        message: String? = null,
        context: Map<String, Any?> = emptyMap()
    ) {
        val normLevel = level.trim().lowercase().ifBlank { "info" }
        val cleanVal = valueMs?.takeIf { it.isFinite() && it >= 0.0 }
        val payload = TelemetryEventPayload(
            source = source,
            level = normLevel,
            category = category.trim().lowercase().take(48).ifBlank { "app" },
            event = event.trim().take(96).ifBlank { "event" },
            tsMs = nowMs(),
            deviceId = deviceId.take(96),
            sessionId = sessionId.take(96),
            appVersion = appVersion.take(48),
            imdbId = imdbId?.takeIf { it.isNotBlank() }?.take(32),
            valueMs = cleanVal,
            message = message?.takeIf { it.isNotBlank() }?.let { sanitizeTelemetryText(it).take(500) },
            context = sanitizeTelemetryContext(context)
        )
        synchronized(lock) {
            while (queue.size >= maxQueueSize) {
                queue.removeFirst()
            }
            queue.addLast(payload)
        }
        if (normLevel == "error") {
            val now = nowMs()
            if (now - lastErrorFlushAtMs >= errorFlushCooldownMs) {
                lastErrorFlushAtMs = now
                scope.launch { flushNow() }
            }
        }
    }

    suspend fun flushNow(): Boolean {
        if (!flushing.compareAndSet(false, true)) return false
        return try {
            val batch = synchronized(lock) {
                if (queue.isEmpty()) {
                    emptyList()
                } else {
                    val items = ArrayList<TelemetryEventPayload>(minOf(queue.size, maxQueueSize))
                    while (queue.isNotEmpty() && items.size < maxQueueSize) {
                        items.add(queue.removeFirst())
                    }
                    items
                }
            }
            if (batch.isEmpty()) return false
            runCatching { sender(batch) }.isSuccess
        } finally {
            flushing.set(false)
        }
    }

    fun flushAsync() {
        if (queueSize() > 0) {
            scope.launch { flushNow() }
        }
    }

    fun close() {
        tickerJob?.cancel()
        tickerJob = null
        flushAsync()
    }

    companion object {
        fun create(
            api: MediaApiClient,
            deviceId: String,
            appVersion: String = "android-taskcart",
            source: String = "android"
        ): MediaTelemetryClient = MediaTelemetryClient(
            deviceId = deviceId,
            appVersion = appVersion,
            source = source,
            sender = { events -> api.postTelemetryEvents(events) }
        )
    }
}
