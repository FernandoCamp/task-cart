package com.homecore.taskcart.media

import com.homecore.taskcart.media.ui.MediaScreen
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PipParamsHelperTest {

    @Test
    fun `clampPipAspectPair falls back to 16_9 for unknown dimensions`() {
        assertEquals(16 to 9, clampPipAspectPair(0, 0))
        assertEquals(16 to 9, clampPipAspectPair(1920, 0))
        assertEquals(16 to 9, clampPipAspectPair(-10, 1080))
    }

    @Test
    fun `clampPipAspectPair preserves standard ratios and clamps extremes`() {
        assertEquals(1920 to 1080, clampPipAspectPair(1920, 1080))

        val (cNum, cDen) = clampPipAspectPair(2560, 1066)
        val cRatio = cNum.toDouble() / cDen.toDouble()
        assertTrue(cRatio <= 2.381)
        assertTrue(cRatio >= 2.37)

        val (pNum, pDen) = clampPipAspectPair(400, 1200)
        val pRatio = pNum.toDouble() / pDen.toDouble()
        assertTrue(pRatio >= 0.419)
        assertTrue(pRatio <= 0.43)
    }

    @Test
    fun `shouldAutoEnterPip requires local playing player or mini-player`() {
        assertTrue(
            shouldAutoEnterPip(
                screen = MediaScreen.PLAYER,
                isMiniPlayer = false,
                isCastRemoteMode = false,
                isPlaying = true,
                hasActiveUrl = true
            )
        )
        assertTrue(
            shouldAutoEnterPip(
                screen = MediaScreen.HOME,
                isMiniPlayer = true,
                isCastRemoteMode = false,
                isPlaying = true,
                hasActiveUrl = true
            )
        )
        assertFalse(
            shouldAutoEnterPip(
                screen = MediaScreen.PLAYER,
                isMiniPlayer = false,
                isCastRemoteMode = false,
                isPlaying = false,
                hasActiveUrl = true
            )
        )
        assertFalse(
            shouldAutoEnterPip(
                screen = MediaScreen.PLAYER,
                isMiniPlayer = false,
                isCastRemoteMode = true,
                isPlaying = true,
                hasActiveUrl = true
            )
        )
        assertFalse(
            shouldAutoEnterPip(
                screen = MediaScreen.PLAYER,
                isMiniPlayer = false,
                isCastRemoteMode = false,
                isPlaying = true,
                hasActiveUrl = false
            )
        )
        assertFalse(
            shouldAutoEnterPip(
                screen = MediaScreen.HOME,
                isMiniPlayer = false,
                isCastRemoteMode = false,
                isPlaying = true,
                hasActiveUrl = true
            )
        )
    }
}
