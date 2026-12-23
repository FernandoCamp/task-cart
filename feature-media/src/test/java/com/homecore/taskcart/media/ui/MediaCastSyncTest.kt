package com.homecore.taskcart.media.ui

import com.homecore.taskcart.media.data.MediaDeviceInfo
import com.homecore.taskcart.media.data.PlaybackStatePayload
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MediaCastSyncTest {

    @Test
    fun `isTvDeviceInfo detects role tv and tv deviceId`() {
        assertTrue(isTvDeviceInfo(MediaDeviceInfo(deviceId = "abc", role = "tv")))
        assertTrue(isTvDeviceInfo(MediaDeviceInfo(deviceId = "samsung-tv-lan", role = "unknown")))
        assertFalse(isTvDeviceInfo(MediaDeviceInfo(deviceId = "mobile-1234", role = "mobile")))
    }

    @Test
    fun `hasActiveTvPlayback requires non blank stream url`() {
        assertFalse(hasActiveTvPlayback(null))
        assertFalse(hasActiveTvPlayback(PlaybackStatePayload(title = "Pronto", streamUrl = null)))
        assertFalse(hasActiveTvPlayback(PlaybackStatePayload(title = "Pronto", streamUrl = "  ")))
        assertTrue(hasActiveTvPlayback(PlaybackStatePayload(title = "Body Heat", streamUrl = "https://rd/video.mkv")))
    }

    @Test
    fun `isTvPlaybackStale detects stale and disconnected states accurately`() {
        // Fresh update (< 12s) while WS connected
        assertFalse(
            isTvPlaybackStale(
                isCastRemoteMode = true,
                isPlaying = true,
                wsConnected = true,
                lastTvStateAtMs = 10_000L,
                lastHandoffAtMs = 0L,
                nowMs = 18_000L
            )
        )
        // Inside handoff grace window (even if WS momentarily disconnected or no update yet)
        assertFalse(
            isTvPlaybackStale(
                isCastRemoteMode = true,
                isPlaying = true,
                wsConnected = false,
                lastTvStateAtMs = 0L,
                lastHandoffAtMs = 10_000L,
                nowMs = 18_000L
            )
        )
        // Paused playback is never marked stale
        assertFalse(
            isTvPlaybackStale(
                isCastRemoteMode = true,
                isPlaying = false,
                wsConnected = true,
                lastTvStateAtMs = 1_000L,
                lastHandoffAtMs = 0L,
                nowMs = 50_000L
            )
        )
        // Stale (>= 12s without update during active playback)
        assertTrue(
            isTvPlaybackStale(
                isCastRemoteMode = true,
                isPlaying = true,
                wsConnected = true,
                lastTvStateAtMs = 10_000L,
                lastHandoffAtMs = 0L,
                nowMs = 22_000L
            )
        )
        // Disconnected WS outside handoff grace window
        assertTrue(
            isTvPlaybackStale(
                isCastRemoteMode = true,
                isPlaying = true,
                wsConnected = false,
                lastTvStateAtMs = 20_000L,
                lastHandoffAtMs = 0L,
                nowMs = 21_000L
            )
        )
    }
}
