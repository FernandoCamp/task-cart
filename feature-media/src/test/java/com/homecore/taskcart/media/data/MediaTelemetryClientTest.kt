package com.homecore.taskcart.media.data

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MediaTelemetryClientTest {

    @Test
    fun sanitizeTelemetryTextScrubsSecretsAndUrls() {
        val raw = "GET https://torrentio.strem.fun/resolve/realdebrid/MYSECRETKEY99/hash/0?token=eyJabc.def&api_key=XYZ123"
        val clean = sanitizeTelemetryText(raw)
        assertFalse(clean.contains("MYSECRETKEY99"))
        assertFalse(clean.contains("eyJabc.def"))
        assertFalse(clean.contains("XYZ123"))
        assertTrue(clean.contains("/realdebrid/[REDACTED]/hash/0"))
        assertTrue(clean.contains("token=[REDACTED]"))
        assertTrue(clean.contains("api_key=[REDACTED]"))

        val bearer = sanitizeTelemetryText("Authorization: Bearer eyJ123.456.789 expired")
        assertFalse(bearer.contains("eyJ123.456.789"))
        assertTrue(bearer.contains("Bearer [REDACTED]"))
    }

    @Test
    fun sanitizeTelemetryContextMasksSensitiveKeys() {
        val ctx = sanitizeTelemetryContext(
            mapOf(
                "token" to "jwt-secret",
                "api_key" to "rd-secret",
                "url" to "https://example.com/realdebrid/KEY123/video.mkv",
                "fps" to 59.5,
                "badNum" to Double.NaN
            )
        )
        assertEquals("\"[REDACTED]\"", ctx["token"].toString())
        assertEquals("\"[REDACTED]\"", ctx["api_key"].toString())
        assertEquals("\"https://example.com/realdebrid/[REDACTED]/video.mkv\"", ctx["url"].toString())
        assertEquals("59.5", ctx["fps"].toString())
        assertFalse(ctx.containsKey("badNum"))
    }

    @Test
    fun batchesCapsQueueAndHandlesSenderFailure() = runBlocking {
        val sent = mutableListOf<List<TelemetryEventPayload>>()
        val client = MediaTelemetryClient(
            deviceId = "mobile-test",
            appVersion = "android-test",
            maxQueueSize = 5,
            autoSchedule = false,
            sender = { batch -> sent.add(batch) }
        )
        for (i in 1..7) {
            client.record(level = "info", category = "playback", event = "ev_$i", message = "msg $i")
        }
        assertEquals(5, client.queueSize())
        assertTrue(client.flushNow())
        assertEquals(0, client.queueSize())
        assertEquals(1, sent.size)
        assertEquals(listOf("ev_3", "ev_4", "ev_5", "ev_6", "ev_7"), sent[0].map { it.event })

        val failingClient = MediaTelemetryClient(
            deviceId = "mobile-test",
            autoSchedule = false,
            sender = { throw RuntimeException("network down") }
        )
        failingClient.record(level = "warn", category = "ws", event = "ws_failure", message = "boom")
        assertFalse(failingClient.flushNow())
        assertEquals(0, failingClient.queueSize())
    }
}
