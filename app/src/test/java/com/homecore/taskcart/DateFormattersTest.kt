package com.homecore.taskcart

import com.homecore.taskcart.data.model.formatRelativeDatePtBr
import com.homecore.taskcart.data.model.isWithinLastDays
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.ZoneOffset
import java.time.temporal.ChronoUnit

class DateFormattersTest {

    @Test
    fun formatRelativeDatePtBr_handlesTodayYesterdayAndOlderDays() {
        val now = Instant.parse("2026-12-14T15:00:00Z")
        val nowMillis = now.toEpochMilli()

        assertEquals("Hoje", formatRelativeDatePtBr("2026-12-14T08:00:00Z", nowMillis, ZoneOffset.UTC))
        assertEquals("Ontem", formatRelativeDatePtBr("2026-12-13T18:00:00Z", nowMillis, ZoneOffset.UTC))
        assertEquals("Há 2 dias", formatRelativeDatePtBr("2026-12-12T10:00:00Z", nowMillis, ZoneOffset.UTC))
    }

    @Test
    fun isWithinLastDays_enforcesThreeDayWindow() {
        val now = Instant.parse("2026-12-14T15:00:00Z")
        val nowMillis = now.toEpochMilli()

        val twoDaysAgo = now.minus(2, ChronoUnit.DAYS).toString()
        val fiveDaysAgo = now.minus(5, ChronoUnit.DAYS).toString()

        assertTrue(isWithinLastDays(twoDaysAgo, days = 3L, nowMillis = nowMillis))
        assertFalse(isWithinLastDays(fiveDaysAgo, days = 3L, nowMillis = nowMillis))
    }
}
