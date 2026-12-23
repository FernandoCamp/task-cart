package com.homecore.taskcart.media.player

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SeekCompensationTest {

    @Test
    fun `parasyte 10s GOP overshoot retries and settles on previous keyframe`() {
        val retry1 = computeBackwardSeekOvershootRetryMs(
            desiredTargetMs = 1_133_100L,
            lastRequestedMs = 1_133_100L,
            actualMs = 1_141_140L,
            direction = -1,
            retries = 0
        )
        assertEquals(1_129_600L, retry1)

        val retry2 = computeBackwardSeekOvershootRetryMs(
            desiredTargetMs = 1_133_100L,
            lastRequestedMs = 1_129_600L,
            actualMs = 1_131_130L,
            direction = -1,
            retries = 1
        )
        assertNull(retry2)
    }

    @Test
    fun `backward overshoot performs multiple retries until within tolerance`() {
        val retry1 = computeBackwardSeekOvershootRetryMs(
            desiredTargetMs = 1_137_000L,
            lastRequestedMs = 1_137_000L,
            actualMs = 1_141_140L,
            direction = -1,
            retries = 0
        )
        assertEquals(1_133_500L, retry1)

        val retry2 = computeBackwardSeekOvershootRetryMs(
            desiredTargetMs = 1_137_000L,
            lastRequestedMs = 1_133_500L,
            actualMs = 1_141_140L,
            direction = -1,
            retries = 1
        )
        assertEquals(1_129_500L, retry2)

        val done = computeBackwardSeekOvershootRetryMs(
            desiredTargetMs = 1_137_000L,
            lastRequestedMs = 1_129_500L,
            actualMs = 1_131_130L,
            direction = -1,
            retries = 2
        )
        assertNull(done)
    }

    @Test
    fun `stops after max retries`() {
        assertNull(
            computeBackwardSeekOvershootRetryMs(
                desiredTargetMs = 50_000L,
                lastRequestedMs = 38_000L,
                actualMs = 58_000L,
                direction = -1,
                retries = 3
            )
        )
    }

    @Test
    fun `accepts landing within tolerance`() {
        assertNull(
            computeBackwardSeekOvershootRetryMs(
                desiredTargetMs = 100_000L,
                lastRequestedMs = 100_000L,
                actualMs = 103_000L,
                direction = -1,
                retries = 0
            )
        )
    }

    @Test
    fun `ignores forward seek and near-zero floor`() {
        assertNull(
            computeBackwardSeekOvershootRetryMs(
                desiredTargetMs = 100_000L,
                lastRequestedMs = 100_000L,
                actualMs = 110_000L,
                direction = 1,
                retries = 0
            )
        )
        assertNull(
            computeBackwardSeekOvershootRetryMs(
                desiredTargetMs = 0L,
                lastRequestedMs = 1_000L,
                actualMs = 8_000L,
                direction = -1,
                retries = 0
            )
        )
    }

    @Test
    fun `cast stale position guard filters in-flight pre-seek packets`() {
        // Stale pre-seek backward packet ignored
        assertTrue(
            shouldIgnoreStaleCastSeekPosition(
                incomingPosMs = 110_000L,
                lastSeekTargetMs = 100_000L,
                lastSeekDirection = -1,
                elapsedSinceSeekMs = 450L
            )
        )
        // Settled backward packet accepted
        assertFalse(
            shouldIgnoreStaleCastSeekPosition(
                incomingPosMs = 101_000L,
                lastSeekTargetMs = 100_000L,
                lastSeekDirection = -1,
                elapsedSinceSeekMs = 450L
            )
        )
        // Expired window accepted even if high
        assertFalse(
            shouldIgnoreStaleCastSeekPosition(
                incomingPosMs = 110_000L,
                lastSeekTargetMs = 100_000L,
                lastSeekDirection = -1,
                elapsedSinceSeekMs = CAST_SEEK_STALE_WINDOW_MS + 1L
            )
        )
        // Stale pre-seek forward packet ignored
        assertTrue(
            shouldIgnoreStaleCastSeekPosition(
                incomingPosMs = 90_000L,
                lastSeekTargetMs = 100_000L,
                lastSeekDirection = 1,
                elapsedSinceSeekMs = 300L
            )
        )
        // Settled forward packet accepted
        assertFalse(
            shouldIgnoreStaleCastSeekPosition(
                incomingPosMs = 99_000L,
                lastSeekTargetMs = 100_000L,
                lastSeekDirection = 1,
                elapsedSinceSeekMs = 300L
            )
        )
        // Negative target disables guard
        assertFalse(
            shouldIgnoreStaleCastSeekPosition(
                incomingPosMs = 110_000L,
                lastSeekTargetMs = -1L,
                lastSeekDirection = -1,
                elapsedSinceSeekMs = 100L
            )
        )
    }
}
