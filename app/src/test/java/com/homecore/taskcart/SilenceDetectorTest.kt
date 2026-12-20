package com.homecore.taskcart

import com.homecore.taskcart.assist.SilenceDetector
import com.homecore.taskcart.assist.SilenceDetector.Decision
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SilenceDetectorTest {

    @Test
    fun stopsAfterSilenceFollowingSpeech() {
        val d = SilenceDetector(silenceMs = 1_500L)
        assertEquals(Decision.CONTINUE, d.onLevel(0.01f, 0L))
        assertEquals(Decision.CONTINUE, d.onLevel(0.3f, 500L))
        assertTrue(d.hasSpeech)
        assertEquals(Decision.CONTINUE, d.onLevel(0.01f, 1_900L))
        assertEquals(Decision.STOP_SPEECH_ENDED, d.onLevel(0.01f, 2_000L))
    }

    @Test
    fun speechResetsSilenceTimer() {
        val d = SilenceDetector(silenceMs = 1_500L)
        d.onLevel(0.3f, 0L)
        assertEquals(Decision.CONTINUE, d.onLevel(0.01f, 1_400L))
        assertEquals(Decision.CONTINUE, d.onLevel(0.3f, 1_500L))
        assertEquals(Decision.CONTINUE, d.onLevel(0.01f, 2_900L))
        assertEquals(Decision.STOP_SPEECH_ENDED, d.onLevel(0.01f, 3_000L))
    }

    @Test
    fun cancelsWhenNobodySpeaks() {
        val d = SilenceDetector(noSpeechTimeoutMs = 8_000L)
        assertEquals(Decision.CONTINUE, d.onLevel(0.0f, 0L))
        assertFalse(d.hasSpeech)
        assertEquals(Decision.CONTINUE, d.onLevel(0.0f, 7_900L))
        assertEquals(Decision.CANCEL_NO_SPEECH, d.onLevel(0.0f, 8_000L))
    }

    @Test
    fun stopsAtMaxDuration() {
        val d = SilenceDetector(maxDurationMs = 10_000L)
        d.onLevel(0.5f, 0L)
        assertEquals(Decision.CONTINUE, d.onLevel(0.5f, 9_900L))
        assertEquals(Decision.STOP_MAX_DURATION, d.onLevel(0.5f, 10_000L))
    }
}
