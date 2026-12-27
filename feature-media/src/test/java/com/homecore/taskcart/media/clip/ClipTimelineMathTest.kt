package com.homecore.taskcart.media.clip

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ClipTimelineMathTest {

    private val threeHoursMs = 10_800_000L

    @Test
    fun `initial selection in middle of 3h movie picks preceding 15s and 1m window`() {
        val pos = 5_025_000L // 1:23:45
        val sel = createInitialClipSelection(currentPosMs = pos, mediaDurationMs = threeHoursMs)
        assertEquals(pos - 15_000L, sel.startMs)
        assertEquals(pos, sel.endMs)
        assertEquals(15_000L, sel.durationMs)
        assertEquals(60_000L, sel.windowDurationMs)
        assertTrue(sel.startMs >= sel.windowStartMs)
        assertTrue(sel.endMs <= sel.windowEndMs)
    }

    @Test
    fun `initial selection near start selects forward 15s from current position`() {
        val sel = createInitialClipSelection(currentPosMs = 4_000L, mediaDurationMs = threeHoursMs)
        assertEquals(4_000L, sel.startMs)
        assertEquals(19_000L, sel.endMs)
        assertEquals(0L, sel.windowStartMs)
        assertEquals(60_000L, sel.windowDurationMs)
    }

    @Test
    fun `initial selection near end clamps window to movie duration`() {
        val sel = createInitialClipSelection(currentPosMs = threeHoursMs - 2_000L, mediaDurationMs = threeHoursMs)
        assertEquals(threeHoursMs - 17_000L, sel.startMs)
        assertEquals(threeHoursMs - 2_000L, sel.endMs)
        assertEquals(threeHoursMs, sel.windowEndMs)
    }

    @Test
    fun `initial selection on short 20s video fits window to media duration`() {
        val sel = createInitialClipSelection(currentPosMs = 18_000L, mediaDurationMs = 20_000L)
        assertEquals(3_000L, sel.startMs)
        assertEquals(18_000L, sel.endMs)
        assertEquals(0L, sel.windowStartMs)
        assertEquals(20_000L, sel.windowDurationMs)
    }

    @Test
    fun `zoom presets center selection when it fits or active endpoint when larger`() {
        val longSel = createInitialClipSelection(currentPosMs = 5_000_000L, mediaDurationMs = threeHoursMs)
            .let { updateClipEnd(it, it.startMs + 60_000L) }
            .copy(activeEndpoint = ClipEndpoint.END)

        val zoomed15s = changeZoomWindow(longSel, 15_000L)
        assertEquals(15_000L, zoomed15s.windowDurationMs)
        // Active endpoint (END) should be centered inside the 15s window
        val winCenter = zoomed15s.windowStartMs + zoomed15s.windowDurationMs / 2L
        assertEquals(longSel.endMs, winCenter)

        val zoomed3m = changeZoomWindow(longSel, 180_000L)
        assertEquals(180_000L, zoomed3m.windowDurationMs)
        assertEquals((longSel.startMs + longSel.endMs) / 2L, zoomed3m.windowStartMs + zoomed3m.windowDurationMs / 2L)

        val zoomed10m = changeZoomWindow(longSel, 600_000L)
        assertEquals(600_000L, zoomed10m.windowDurationMs)
    }

    @Test
    fun `handle updates enforce min 1s and max 300s bounds`() {
        val sel = createInitialClipSelection(currentPosMs = 5_000_000L, mediaDurationMs = threeHoursMs)
        val tooShortEnd = updateClipEnd(sel, sel.startMs + 200L)
        assertEquals(MIN_CLIP_DURATION_MS, tooShortEnd.durationMs)

        val tooLongEnd = updateClipEnd(sel, sel.startMs + 600_000L)
        assertEquals(MAX_CLIP_DURATION_MS, tooLongEnd.durationMs)

        val tooShortStart = updateClipStart(sel, sel.endMs - 100L)
        assertEquals(MIN_CLIP_DURATION_MS, tooShortStart.durationMs)

        val tooLongStart = updateClipStart(sel, sel.endMs - 500_000L)
        assertEquals(MAX_CLIP_DURATION_MS, tooLongStart.durationMs)
    }

    @Test
    fun `nudge active endpoint shifts and auto pans zoom window`() {
        val base = ClipSelection(
            startMs = 500_000L,
            endMs = 515_000L,
            windowStartMs = 499_000L,
            windowDurationMs = 20_000L,
            mediaDurationMs = threeHoursMs,
            activeEndpoint = ClipEndpoint.START
        )
        val nudgedLeft = nudgeActiveEndpoint(base, -5_000L)
        assertEquals(495_000L, nudgedLeft.startMs)
        assertTrue(nudgedLeft.windowStartMs <= nudgedLeft.startMs)
    }

    @Test
    fun `snap endpoint preserves duration when crossing opposite bound`() {
        val base = createInitialClipSelection(currentPosMs = 100_000L, mediaDurationMs = threeHoursMs)
        // base is 85s..100s (15s). Snapping START to 200s shifts END to 215s.
        val crossedStart = snapEndpointToPosition(base, ClipEndpoint.START, 200_000L)
        assertEquals(200_000L, crossedStart.startMs)
        assertEquals(215_000L, crossedStart.endMs)
        assertEquals(ClipEndpoint.START, crossedStart.activeEndpoint)

        // Snapping END to 50s shifts START to 35s.
        val crossedEnd = snapEndpointToPosition(base, ClipEndpoint.END, 50_000L)
        assertEquals(35_000L, crossedEnd.startMs)
        assertEquals(50_000L, crossedEnd.endMs)
        assertEquals(ClipEndpoint.END, crossedEnd.activeEndpoint)

        // Snapping START inside valid range keeps END unchanged.
        val inside = snapEndpointToPosition(base, ClipEndpoint.START, 90_000L)
        assertEquals(90_000L, inside.startMs)
        assertEquals(100_000L, inside.endMs)
    }

    @Test
    fun `edge auto pan triggers only within 10 percent of edges`() {
        assertEquals(0L, computeEdgeAutoPanDeltaMs(0.5f, 60_000L))
        assertEquals(0L, computeEdgeAutoPanDeltaMs(0.10f, 60_000L))
        assertEquals(0L, computeEdgeAutoPanDeltaMs(0.90f, 60_000L))
        assertTrue(computeEdgeAutoPanDeltaMs(0.02f, 60_000L) < 0L)
        assertTrue(computeEdgeAutoPanDeltaMs(0.98f, 60_000L) > 0L)
    }

    @Test
    fun `compute ruler ticks uses clean round intervals`() {
        val ticks15 = computeRulerTicks(windowStartMs = 1_200L, windowDurationMs = 15_000L)
        assertTrue(ticks15.isNotEmpty())
        assertTrue(ticks15.all { it.timeMs % 1_000L == 0L })
        assertTrue(ticks15.filter { it.isMajor }.all { it.timeMs % 5_000L == 0L && it.label != null })

        val ticks60 = computeRulerTicks(windowStartMs = 5_000_000L, windowDurationMs = 60_000L)
        assertTrue(ticks60.all { it.timeMs % 5_000L == 0L })
        assertTrue(ticks60.filter { it.isMajor }.all { it.timeMs % 15_000L == 0L })
    }

    @Test
    fun `format and parse timestamps and build filenames`() {
        assertEquals("1:23:45.4", formatClipTimestamp(5_025_400L))
        assertEquals("01:15.0", formatClipTimestamp(75_000L))
        assertEquals("15.0s", formatClipDuration(15_000L))
        assertEquals("1m 12s", formatClipDuration(72_000L))
        assertEquals("2m", formatClipDuration(120_000L))

        assertEquals(5_025_400L, parseClipTimestamp("1:23:45.4"))
        assertEquals(5_025_000L, parseClipTimestamp("01:23:45"))
        assertEquals(75_500L, parseClipTimestamp("01:15,5"))
        assertEquals(42_000L, parseClipTimestamp("42"))
        assertNull(parseClipTimestamp("1:99:00"))
        assertNull(parseClipTimestamp("abc"))
        assertNotNull(parseClipTimestamp("00:00"))

        assertEquals(
            "dune-part-two_01h23m45s.mp4",
            buildClipFilename("Dune: Part Two", startMs = 5_025_000L)
        )
        assertEquals(
            "acao-emocao_s02e05_01m15s.mp4",
            buildClipFilename("Ação & Emoção", season = 2, episode = 5, startMs = 75_400L)
        )
        assertEquals("clip_00m00s.mp4", buildClipFilename("   ", startMs = 0L))
    }
}
