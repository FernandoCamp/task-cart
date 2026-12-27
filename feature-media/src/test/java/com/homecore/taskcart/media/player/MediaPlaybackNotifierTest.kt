package com.homecore.taskcart.media.player

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MediaPlaybackNotifierTest {

    @Test
    fun didNotificationMetaChangeDetectsTitleAndSubtitleUpdates() {
        assertFalse(didNotificationMetaChange("Matrix", "Movie", "Matrix", "Movie"))
        assertTrue(didNotificationMetaChange("Matrix Reloaded", "Movie", "Matrix", "Movie"))
        assertTrue(didNotificationMetaChange("GOT", "T1:E2", "GOT", "T1:E1"))
    }

    @Test
    fun shouldPushPlaybackStateThrottlesSteadyPlaybackAndPushesChanges() {
        // Initial push (lastIsPlaying == null)
        assertTrue(
            shouldPushPlaybackState(
                nowElapsedMs = 1_000L,
                lastPushElapsedMs = 0L,
                isPlaying = true,
                lastIsPlaying = null,
                speed = 1.0f,
                lastSpeed = null,
                positionMs = 10_000L,
                lastPositionMs = 0L
            )
        )
        // Steady playback within 1s -> throttled
        assertFalse(
            shouldPushPlaybackState(
                nowElapsedMs = 1_400L,
                lastPushElapsedMs = 1_000L,
                isPlaying = true,
                lastIsPlaying = true,
                speed = 1.0f,
                lastSpeed = 1.0f,
                positionMs = 10_400L,
                lastPositionMs = 10_000L
            )
        )
        // Play/pause toggle -> push immediately
        assertTrue(
            shouldPushPlaybackState(
                nowElapsedMs = 1_200L,
                lastPushElapsedMs = 1_000L,
                isPlaying = false,
                lastIsPlaying = true,
                speed = 0f,
                lastSpeed = 1.0f,
                positionMs = 10_200L,
                lastPositionMs = 10_000L
            )
        )
        // Large seek jump within 1s -> push immediately
        assertTrue(
            shouldPushPlaybackState(
                nowElapsedMs = 1_200L,
                lastPushElapsedMs = 1_000L,
                isPlaying = true,
                lastIsPlaying = true,
                speed = 1.0f,
                lastSpeed = 1.0f,
                positionMs = 25_000L,
                lastPositionMs = 10_000L
            )
        )
        // Interval elapsed (>= 1s) -> push
        assertTrue(
            shouldPushPlaybackState(
                nowElapsedMs = 2_000L,
                lastPushElapsedMs = 1_000L,
                isPlaying = true,
                lastIsPlaying = true,
                speed = 1.0f,
                lastSpeed = 1.0f,
                positionMs = 11_000L,
                lastPositionMs = 10_000L
            )
        )
    }
}
