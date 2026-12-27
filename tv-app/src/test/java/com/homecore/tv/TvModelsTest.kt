package com.homecore.tv

import com.homecore.taskcart.media.MediaAuthCredentials
import com.homecore.taskcart.media.MediaAuthProvider
import com.homecore.taskcart.media.data.ControlCommandPayload
import com.homecore.taskcart.media.data.HandoffRequestPayload
import com.homecore.taskcart.media.data.MediaStream
import com.homecore.taskcart.media.data.MediaSubtitle
import com.homecore.taskcart.media.data.MediaTelemetryClient
import com.homecore.taskcart.media.data.MediaWsClient
import com.homecore.taskcart.media.data.TelemetryEventPayload
import com.homecore.taskcart.media.player.PlayerSnapshot
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TvModelsTest {

    @Test
    fun chromecastMpvOptionsUseGpuMediacodecAndLeanCache() {
        val opts = buildChromecastMpvOptions()
        assertEquals("gpu", opts.vo)
        assertEquals("mediacodec", opts.hwdec)
        assertTrue(opts.keepOpen)
        assertEquals(20, opts.cacheSecs)
    }

    @Test
    fun parsesAllRemoteControlCommands() {
        assertEquals(TvRemoteAction.Play, parseRemoteControlAction(ControlCommandPayload("play")))
        assertEquals(TvRemoteAction.Pause, parseRemoteControlAction(ControlCommandPayload("pause")))
        assertEquals(TvRemoteAction.TogglePlayPause, parseRemoteControlAction(ControlCommandPayload("toggle")))
        assertEquals(TvRemoteAction.TogglePlayPause, parseRemoteControlAction(ControlCommandPayload("play_pause")))
        assertEquals(
            TvRemoteAction.SeekTo(45_000L),
            parseRemoteControlAction(ControlCommandPayload("seek", positionMs = 45_000L))
        )
        assertEquals(
            TvRemoteAction.SeekBy(-10_000L),
            parseRemoteControlAction(ControlCommandPayload("seek_rel", deltaMs = -10_000L))
        )
        assertEquals(
            TvRemoteAction.SeekBy(10_000L),
            parseRemoteControlAction(ControlCommandPayload("seek_by", deltaMs = 10_000L))
        )
        assertEquals(
            TvRemoteAction.SetAudio(trackIndex = 2, lang = "eng"),
            parseRemoteControlAction(ControlCommandPayload("set_audio", track = 2, lang = "eng"))
        )
        assertEquals(
            TvRemoteAction.SetSubtitle(trackIndex = -1, lang = null),
            parseRemoteControlAction(ControlCommandPayload("set_subtitle", index = -1))
        )
        assertEquals(
            TvRemoteAction.SetSubtitleOffset(-250L),
            parseRemoteControlAction(ControlCommandPayload("set_offset", subtitleOffsetMs = -250L))
        )
        assertEquals(
            TvRemoteAction.SetSubtitleOffset(500L),
            parseRemoteControlAction(ControlCommandPayload("subtitle_offset", subtitleOffsetMs = 500L))
        )
        assertEquals(
            TvRemoteAction.SetSubtitleOffset(250L),
            parseRemoteControlAction(ControlCommandPayload("set_offset", value = 250))
        )
        assertEquals(TvRemoteAction.NextEpisode, parseRemoteControlAction(ControlCommandPayload("next_episode")))
        assertEquals(TvRemoteAction.Stop, parseRemoteControlAction(ControlCommandPayload("stop")))
        assertEquals(TvRemoteAction.Ignored, parseRemoteControlAction(ControlCommandPayload("unknown_cmd")))
    }

    @Test
    fun handoffTargetFilteringRespectsTvRoleAndDeviceId() {
        val validForTv = HandoffRequestPayload(target = "tv", streamUrl = "https://cdn.example/video.mkv")
        val validForId = HandoffRequestPayload(target = "chromecast-tv-lan", streamUrl = "https://cdn.example/video.mkv")
        val forMobile = HandoffRequestPayload(target = "mobile", streamUrl = "https://cdn.example/video.mkv")
        val missingUrl = HandoffRequestPayload(target = "tv", streamUrl = "")

        assertTrue(shouldAcceptHandoffForTv(validForTv, "chromecast-tv-lan"))
        assertTrue(shouldAcceptHandoffForTv(validForId, "chromecast-tv-lan"))
        assertFalse(shouldAcceptHandoffForTv(forMobile, "chromecast-tv-lan"))
        assertFalse(shouldAcceptHandoffForTv(missingUrl, "chromecast-tv-lan"))
    }

    @Test
    fun clearPlaybackUiStateResetsActiveIdentityAndReturnsToPreviousScreen() {
        val activeState = TvUiState(
            screen = TvScreen.PLAYER,
            previousScreen = TvScreen.DETAIL,
            activeMedia = TvActiveMedia(
                imdbId = "tt0133093",
                mediaType = "movie",
                title = "The Matrix",
                streamUrl = "https://cdn.example/matrix.mkv"
            ),
            activeSubtitle = MediaSubtitle(id = "sub1", lang = "pt-BR", url = "https://subs.example/pt.srt"),
            activeSubtitleLang = "pt-BR",
            subtitleOffsetMs = -250L,
            userSelectedSub = true,
            playerDrawer = TvPlayerDrawer.SUBTITLES,
            seekFlashText = "+10s",
            playerState = PlayerSnapshot(
                isPlaying = true,
                positionMs = 123_000L,
                durationMs = 8_000_000L,
                activeUrl = "https://cdn.example/matrix.mkv"
            )
        )

        val cleared = clearPlaybackUiState(activeState)
        assertEquals(TvScreen.DETAIL, cleared.screen)
        assertNull(cleared.activeMedia)
        assertNull(cleared.activeSubtitle)
        assertNull(cleared.activeSubtitleLang)
        assertEquals(0L, cleared.subtitleOffsetMs)
        assertFalse(cleared.userSelectedSub)
        assertEquals(TvPlayerDrawer.NONE, cleared.playerDrawer)
        assertNull(cleared.seekFlashText)
        assertNull(cleared.playerState.activeUrl)
        assertFalse(cleared.playerState.isPlaying)
        assertEquals(0L, cleared.playerState.positionMs)

        val idle = buildIdlePlaybackState()
        assertEquals("", idle.imdbId)
        assertNull(idle.streamUrl)
        assertEquals("", idle.title)
        assertFalse(idle.isPlaying)
        assertTrue(idle.paused)
    }

    @Test
    fun rankStreamsPrefersCachedFriendly1080pForChromecast() {
        val streams = listOf(
            MediaStream(id = "1", title = "Movie 2160p AV1 TrueHD", url = "https://cdn/1.mkv", cached = true, seeders = 500),
            MediaStream(id = "2", title = "Movie 1080p H264 AAC", url = "https://cdn/2.mkv", cached = true, seeders = 20),
            MediaStream(id = "3", title = "Movie 1080p H264", url = null, cached = false, seeders = 900),
            MediaStream(id = "4", title = "Movie 2160p HEVC EAC3", url = "https://cdn/4.mkv", cached = true, seeders = 80)
        )
        val ranked = rankStreamsForTv(streams, preferredTier = 1080)
        assertEquals(listOf("2", "4", "1", "3"), ranked.map { it.id })
    }

    @Test
    fun wsAndTelemetryClientsAcceptTvRoleAndSource() = runBlocking {
        val ws = MediaWsClient(
            authProvider = object : MediaAuthProvider {
                override suspend fun getCredentials() = MediaAuthCredentials(
                    serverUrl = "http://192.168.0.56:8090",
                    token = null
                )
            },
            deviceId = "chromecast-tv-lan",
            role = "tv"
        )
        assertEquals("tv", ws.role)
        assertEquals("chromecast-tv-lan", ws.deviceId)

        val sent = mutableListOf<List<TelemetryEventPayload>>()
        val telemetry = MediaTelemetryClient(
            deviceId = "chromecast-tv-lan",
            appVersion = "chromecast-1.0.0",
            autoSchedule = false,
            source = "tv",
            sender = { sent.add(it) }
        )
        telemetry.record(level = "info", category = "cast", event = "ready")
        assertTrue(telemetry.flushNow())
        assertEquals("tv", sent.single().single().source)
        assertEquals("chromecast-1.0.0", sent.single().single().appVersion)
    }

    @Test
    fun tvTabsFollowExactSamsungTvSixItemOrder() {
        assertEquals(
            listOf(
                TvTab.HOME,
                TvTab.SEARCH,
                TvTab.MOVIES,
                TvTab.SERIES,
                TvTab.CAST,
                TvTab.SETTINGS
            ),
            TvTab.entries.toList()
        )
        assertEquals(
            listOf("Início", "Buscar", "Filmes", "Séries", "Cast & TV", "Ajustes"),
            TvTab.entries.map { it.label }
        )
    }

    @Test
    fun wsStatusResolvesConnectedConnectingAndOffline() {
        assertEquals(TvWsStatus.CONNECTED, resolveWsStatus(connected = true, connecting = false))
        assertEquals(TvWsStatus.CONNECTED, resolveWsStatus(connected = true, connecting = true))
        assertEquals(TvWsStatus.CONNECTING, resolveWsStatus(connected = false, connecting = true))
        assertEquals(TvWsStatus.OFFLINE, resolveWsStatus(connected = false, connecting = false))
    }

    @Test
    fun timeAndOffsetFormattingHelpers() {
        assertEquals("00:05", formatTvTime(5_000L))
        assertEquals("1:02:03", formatTvTime(3_723_000L))
        assertEquals("+250ms", formatOffsetLabel(250L))
        assertEquals("-250ms", formatOffsetLabel(-250L))
        assertEquals("0ms", formatOffsetLabel(0L))
        assertEquals("pt", normalizeTvLang("pt-BR"))
        assertEquals("en", normalizeTvLang("eng"))
        assertEquals("off", normalizeTvLang("off"))
    }
}
