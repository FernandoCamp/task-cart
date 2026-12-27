package com.homecore.taskcart.media.data

import com.homecore.taskcart.media.MediaAuthCredentials
import com.homecore.taskcart.media.MediaAuthProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MediaWsClientParseTest {

    private val client = MediaWsClient(
        authProvider = object : MediaAuthProvider {
            override suspend fun getCredentials() = MediaAuthCredentials(
                serverUrl = "http://192.168.0.56:8090",
                token = "test-token"
            )
        },
        deviceId = "mobile-test"
    )

    @Test
    fun parsesNestedPlaybackStatePlaying() {
        val raw = """
            {
              "type": "playback.state",
              "session_id": "samsung-tv-lan",
              "ts": "2026-12-21T16:00:00Z",
              "payload": {
                "device_id": "samsung-tv-lan",
                "state": {
                  "imdb_id": "tt0133093",
                  "media_type": "movie",
                  "season": 0,
                  "episode": 0,
                  "title": "The Matrix",
                  "stream_url": "https://cdn.example/matrix.mkv",
                  "position_ms": 123000,
                  "duration_ms": 8160000,
                  "paused": false,
                  "audio_lang": "eng",
                  "subtitle_lang": "pt-BR",
                  "subtitle_offset_ms": -250
                }
              }
            }
        """.trimIndent()

        val event = client.parseIncomingEvent(raw) as MediaWsEvent.PlaybackState
        assertEquals("samsung-tv-lan", event.fromDeviceId)
        assertEquals("tt0133093", event.state.titleId)
        assertEquals("movie", event.state.type)
        assertEquals("The Matrix", event.state.title)
        assertEquals("https://cdn.example/matrix.mkv", event.state.streamUrl)
        assertEquals(123000L, event.state.positionMs)
        assertEquals(8160000L, event.state.durationMs)
        assertTrue(event.state.isPlaying)
        assertEquals(-250L, event.state.subtitleOffsetMs)
        assertEquals("eng", event.state.audioLang)
        assertEquals("pt-BR", event.state.subtitleLang)
        assertEquals(null, event.state.season)
        assertEquals(null, event.state.episode)
    }

    @Test
    fun parsesNestedPlaybackStatePaused() {
        val raw = """
            {
              "type": "playback.state",
              "payload": {
                "device_id": "samsung-tv-lan",
                "state": {
                  "imdb_id": "tt0944947",
                  "media_type": "series",
                  "season": 1,
                  "episode": 2,
                  "stream_url": "https://cdn.example/got.mkv",
                  "position_ms": 45000,
                  "duration_ms": 3200000,
                  "paused": true
                }
              }
            }
        """.trimIndent()

        val event = client.parseIncomingEvent(raw) as MediaWsEvent.PlaybackState
        assertFalse(event.state.isPlaying)
        assertEquals(1, event.state.season)
        assertEquals(2, event.state.episode)
    }

    @Test
    fun parsesHandoffStartControlCmdSubtitleSwitchAndPresence() {
        val handoffRaw = """
            {
              "type": "handoff.start",
              "payload": {
                "from": "web-1",
                "target": "tv",
                "imdb_id": "tt0133093",
                "media_type": "movie",
                "url": "https://cdn.example/matrix.mkv",
                "subtitle_url": "https://subs.example/pt.srt",
                "subtitle_lang": "pt-BR",
                "position_ms": 50000,
                "offset_ms": 300
              }
            }
        """.trimIndent()
        val handoff = client.parseIncomingEvent(handoffRaw) as MediaWsEvent.HandoffRequest
        assertEquals("web-1", handoff.fromDeviceId)
        assertEquals("tv", handoff.request.target)
        assertEquals("tt0133093", handoff.request.titleId)
        assertEquals("https://cdn.example/matrix.mkv", handoff.request.streamUrl)
        assertEquals("https://subs.example/pt.srt", handoff.request.subtitleUrl)
        assertEquals(300L, handoff.request.subtitleOffsetMs)

        val cmdRaw = """
            {
              "type": "control.cmd",
              "payload": {
                "from": "mobile-1",
                "target": "tv",
                "command": "set_audio",
                "track": 1,
                "position_ms": 60000
              }
            }
        """.trimIndent()
        val cmd = client.parseIncomingEvent(cmdRaw) as MediaWsEvent.ControlCommand
        assertEquals("mobile-1", cmd.fromDeviceId)
        assertEquals("tv", cmd.target)
        assertEquals("set_audio", cmd.command.command)
        assertEquals(1, cmd.command.track)
        assertEquals(60000L, cmd.command.positionMs)

        val subRaw = """
            {
              "type": "subtitle.switch",
              "payload": {
                "from": "mobile-1",
                "target": "tv",
                "subtitle_id": "s1",
                "url": "https://subs.example/en.srt",
                "lang": "en",
                "offset_ms": -100
              }
            }
        """.trimIndent()
        val sw = client.parseIncomingEvent(subRaw) as MediaWsEvent.SubtitleSwitch
        assertEquals("mobile-1", sw.fromDeviceId)
        assertEquals("tv", sw.target)
        assertEquals("https://subs.example/en.srt", sw.switch.url)
        assertEquals(-100L, sw.switch.offsetMs)

        val joinedRaw = """
            {
              "type": "device.joined",
              "payload": {
                "device": {
                  "device_id": "samsung-tv-lan",
                  "role": "tv"
                }
              }
            }
        """.trimIndent()
        val joined = client.parseIncomingEvent(joinedRaw) as MediaWsEvent.DevicePresence
        assertEquals("samsung-tv-lan", joined.deviceId)
        assertEquals("tv", joined.role)
        assertTrue(joined.joined)

        val leftRaw = """
            {
              "type": "device.left",
              "payload": {
                "device_id": "samsung-tv-lan",
                "role": "tv"
              }
            }
        """.trimIndent()
        val left = client.parseIncomingEvent(leftRaw) as MediaWsEvent.DevicePresence
        assertEquals("samsung-tv-lan", left.deviceId)
        assertFalse(left.joined)
    }

    @Test
    fun disconnectInvalidatesPriorSocketGeneration() {
        val ws = MediaWsClient(
            authProvider = object : MediaAuthProvider {
                override suspend fun getCredentials() = MediaAuthCredentials(
                    serverUrl = "http://192.168.0.56:8090",
                    token = "test-token"
                )
            },
            deviceId = "mobile-gen-test"
        )
        assertTrue(ws.isCurrentSocketGeneration(0L))
        assertFalse(ws.isCurrentSocketGeneration(1L))
        ws.disconnect()
        assertFalse(ws.isCurrentSocketGeneration(0L))
        assertTrue(ws.isCurrentSocketGeneration(1L))
        ws.disconnect()
        assertFalse(ws.isCurrentSocketGeneration(1L))
        assertTrue(ws.isCurrentSocketGeneration(2L))
    }

    @Test
    fun connectNonForcePreservesPendingBackoff() {
        val ws = MediaWsClient(
            authProvider = object : MediaAuthProvider {
                override suspend fun getCredentials() = MediaAuthCredentials(
                    serverUrl = "not-a-valid-url",
                    token = "test-token"
                )
            },
            deviceId = "mobile-backoff-test"
        )
        ws.markWaitingForBackoffForTest(active = true, attempt = 5)
        assertTrue(ws.isWaitingForBackoff())
        assertEquals(5, ws.currentReconnectAttempt())

        ws.connect(force = false)
        assertTrue(ws.isWaitingForBackoff())
        assertEquals(5, ws.currentReconnectAttempt())
        ws.disconnect()
    }

    @Test
    fun connectForceCancelsPendingBackoffAndResetsAttempt() {
        val ws = MediaWsClient(
            authProvider = object : MediaAuthProvider {
                override suspend fun getCredentials() = MediaAuthCredentials(
                    serverUrl = "not-a-valid-url",
                    token = "test-token"
                )
            },
            deviceId = "mobile-backoff-force-test"
        )
        ws.markWaitingForBackoffForTest(active = true, attempt = 5)
        assertTrue(ws.isWaitingForBackoff())
        assertEquals(5, ws.currentReconnectAttempt())

        ws.connect(force = true)
        assertFalse(ws.isWaitingForBackoff())
        assertEquals(0, ws.currentReconnectAttempt())
        ws.disconnect()
    }

    @Test
    fun pauseForBackgroundClearsBackoffAndInvalidatesGeneration() {
        val ws = MediaWsClient(
            authProvider = object : MediaAuthProvider {
                override suspend fun getCredentials() = MediaAuthCredentials(
                    serverUrl = "http://192.168.0.56:8090",
                    token = "test-token"
                )
            },
            deviceId = "mobile-bg-test"
        )
        assertTrue(ws.isCurrentSocketGeneration(0L))
        ws.markWaitingForBackoffForTest(active = true, attempt = 3)
        ws.pauseForBackground()
        assertFalse(ws.isWaitingForBackoff())
        assertFalse(ws.isCurrentSocketGeneration(0L))
        assertTrue(ws.isCurrentSocketGeneration(1L))
        assertFalse(ws.connected.value)
    }

    @Test
    fun shouldEmitFailureTelemetryRespectsOfflineAttemptAndThrottle() {
        val ws = MediaWsClient(
            authProvider = object : MediaAuthProvider {
                override suspend fun getCredentials() = MediaAuthCredentials(
                    serverUrl = "http://192.168.0.56:8090",
                    token = "test-token"
                )
            },
            deviceId = "mobile-telemetry-test"
        )
        assertFalse(ws.shouldEmitFailureTelemetry(attempt = 0, nowMs = 1_000L, online = true, active = true))
        assertFalse(ws.shouldEmitFailureTelemetry(attempt = 1, nowMs = 1_000L, online = true, active = true))
        assertFalse(ws.shouldEmitFailureTelemetry(attempt = 3, nowMs = 1_000L, online = false, active = true))
        assertFalse(ws.shouldEmitFailureTelemetry(attempt = 3, nowMs = 1_000L, online = true, active = false))
        assertTrue(ws.shouldEmitFailureTelemetry(attempt = 2, nowMs = 1_000L, online = true, active = true))
        ws.markFailureTelemetryEmittedForTest(1_000L)
        assertFalse(ws.shouldEmitFailureTelemetry(attempt = 3, nowMs = 30_000L, online = true, active = true))
        assertFalse(ws.shouldEmitFailureTelemetry(attempt = 3, nowMs = 60_999L, online = true, active = true))
        assertTrue(ws.shouldEmitFailureTelemetry(attempt = 3, nowMs = 61_000L, online = true, active = true))
    }

    @Test
    fun ignoresPongControlFrame() {
        assertEquals(null, client.parseIncomingEvent("""{"type":"pong"}"""))
    }

    @Test
    fun encodesOutboundPlaybackStateWithImdbIdMediaTypeAndPaused() {
        val parser = kotlinx.serialization.json.Json { ignoreUnknownKeys = true }
        val playingJson = client.encodePlaybackStateEnvelope(
            PlaybackStatePayload(
                titleId = "tt0133093",
                title = "The Matrix",
                type = "movie",
                streamUrl = "https://cdn.example/matrix.mkv",
                positionMs = 15_000L,
                durationMs = 8_000_000L,
                isPlaying = true
            )
        )
        val playingRoot = parser.parseToJsonElement(playingJson) as kotlinx.serialization.json.JsonObject
        val playingPayload = playingRoot["payload"] as kotlinx.serialization.json.JsonObject
        assertEquals("tt0133093", playingPayload.str("imdb_id"))
        assertEquals("movie", playingPayload.str("media_type"))
        assertEquals(false, playingPayload.bool("paused"))
        assertFalse(playingPayload.containsKey("title_id"))
        assertFalse(playingPayload.containsKey("type"))
        assertFalse(playingPayload.containsKey("is_playing"))

        // Even if caller mutated isPlaying via copy(...) without updating paused, encoder normalizes it.
        val pausedJson = client.encodePlaybackStateEnvelope(
            PlaybackStatePayload(
                titleId = "tt0944947",
                type = "series",
                isPlaying = true
            ).copy(isPlaying = false)
        )
        val pausedRoot = parser.parseToJsonElement(pausedJson) as kotlinx.serialization.json.JsonObject
        val pausedPayload = pausedRoot["payload"] as kotlinx.serialization.json.JsonObject
        assertEquals("tt0944947", pausedPayload.str("imdb_id"))
        assertEquals("series", pausedPayload.str("media_type"))
        assertEquals(true, pausedPayload.bool("paused"))
        assertFalse(pausedPayload.containsKey("title_id"))
        assertFalse(pausedPayload.containsKey("type"))
        assertFalse(pausedPayload.containsKey("is_playing"))
    }

    @Test
    fun ensureAliveDoesNotResetBackoffUnlessNetworkRestored() {
        val ws = MediaWsClient(
            authProvider = object : MediaAuthProvider {
                override suspend fun getCredentials() = MediaAuthCredentials(
                    serverUrl = "not-a-valid-url",
                    token = "test-token"
                )
            },
            deviceId = "mobile-ensure-alive-test"
        )
        ws.markWaitingForBackoffForTest(active = true, attempt = 4)
        ws.ensureAlive()
        assertTrue(ws.isWaitingForBackoff())
        assertEquals(4, ws.currentReconnectAttempt())

        ws.ensureAlive(networkRestored = true)
        assertFalse(ws.isWaitingForBackoff())
        assertEquals(0, ws.currentReconnectAttempt())
        ws.disconnect()
    }

    @Test
    fun encodesTvRoleInPlaybackStateAndParsesControlLangAndHandoffAudioLang() {
        val tvWs = MediaWsClient(
            authProvider = object : MediaAuthProvider {
                override suspend fun getCredentials() = MediaAuthCredentials(
                    serverUrl = "http://192.168.0.56:8090",
                    token = null
                )
            },
            deviceId = "chromecast-tv-lan",
            role = "tv"
        )
        val encoded = tvWs.encodePlaybackStateEnvelope(
            PlaybackStatePayload(titleId = "tt0133093", title = "The Matrix", isPlaying = true)
        )
        val root = kotlinx.serialization.json.Json.parseToJsonElement(encoded) as kotlinx.serialization.json.JsonObject
        assertEquals("tv", root.str("role"))

        val cmd = tvWs.parseIncomingEvent(
            """{"type":"control.cmd","payload":{"command":"set_audio","lang":"por","track":1}}"""
        ) as MediaWsEvent.ControlCommand
        assertEquals("por", cmd.command.lang)
        assertEquals(1, cmd.command.track)

        val handoff = tvWs.parseIncomingEvent(
            """{"type":"handoff.start","payload":{"target":"tv","stream_url":"https://cdn.example/a.mkv","audio_lang":"eng"}}"""
        ) as MediaWsEvent.HandoffRequest
        assertEquals("eng", handoff.request.audioLang)
    }
}
