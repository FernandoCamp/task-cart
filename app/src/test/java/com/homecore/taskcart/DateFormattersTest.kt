package com.homecore.taskcart

import com.homecore.taskcart.data.model.ItemKind
import com.homecore.taskcart.data.model.ItemListFilter
import com.homecore.taskcart.data.model.TaskCartItem
import com.homecore.taskcart.data.model.computeReminderDelayMillis
import com.homecore.taskcart.data.model.formatRelativeDatePtBr
import com.homecore.taskcart.data.model.formatReminderDateTimePtBr
import com.homecore.taskcart.data.model.isReminderOverdue
import com.homecore.taskcart.data.model.isWithinLastDays
import com.homecore.taskcart.data.model.matchesFilter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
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

    @Test
    fun formatReminderDateTimePtBr_andDelayCalculation() {
        val formatted = formatReminderDateTimePtBr("2026-12-20T14:35:00Z", ZoneOffset.UTC)
        assertEquals("20/12/2026 14:35", formatted)
        assertNull(formatReminderDateTimePtBr("invalid"))
        assertNull(formatReminderDateTimePtBr(null))

        val nowMs = Instant.parse("2026-12-14T10:00:00Z").toEpochMilli()
        val futureDelay = computeReminderDelayMillis("2026-12-14T10:15:00Z", nowMs)
        assertEquals(15 * 60_000L, futureDelay)
        assertNull(computeReminderDelayMillis("2026-12-14T09:59:00Z", nowMs))
        assertNull(computeReminderDelayMillis(null, nowMs))
    }

    @Test
    fun isReminderOverdue_andItemMatchesFilter() {
        val nowMs = Instant.parse("2026-12-20T12:00:00Z").toEpochMilli()
        assertTrue(isReminderOverdue("2026-12-20T11:59:59Z", nowMs))
        assertFalse(isReminderOverdue("2026-12-20T12:00:00Z", nowMs))
        assertFalse(isReminderOverdue("2026-12-20T12:00:01Z", nowMs))
        assertFalse(isReminderOverdue(null, nowMs))
        assertFalse(isReminderOverdue("invalid", nowMs))

        val baseItem = TaskCartItem(
            id = 1L,
            kind = ItemKind.TASK,
            title = "Pagar conta",
            createdByUserId = 1L,
            createdAt = "2026-12-19T10:00:00Z",
            updatedAt = "2026-12-19T10:00:00Z"
        )
        val urgentMineOverdue = baseItem.copy(
            urgent = true,
            assignedToUserId = 42L,
            reminderAt = "2026-12-20T10:00:00Z",
            completed = false
        )
        val completedOverdue = urgentMineOverdue.copy(completed = true)
        val futureOther = baseItem.copy(
            urgent = false,
            assignedToUserId = 99L,
            reminderAt = "2026-12-21T10:00:00Z"
        )

        assertTrue(urgentMineOverdue.matchesFilter(ItemListFilter.ALL, 42L, nowMs))
        assertTrue(urgentMineOverdue.matchesFilter(ItemListFilter.URGENT, 42L, nowMs))
        assertTrue(urgentMineOverdue.matchesFilter(ItemListFilter.ASSIGNED_TO_ME, 42L, nowMs))
        assertTrue(urgentMineOverdue.matchesFilter(ItemListFilter.OVERDUE, 42L, nowMs))

        assertFalse(completedOverdue.matchesFilter(ItemListFilter.OVERDUE, 42L, nowMs))
        assertFalse(futureOther.matchesFilter(ItemListFilter.URGENT, 42L, nowMs))
        assertFalse(futureOther.matchesFilter(ItemListFilter.ASSIGNED_TO_ME, 42L, nowMs))
        assertFalse(futureOther.matchesFilter(ItemListFilter.OVERDUE, 42L, nowMs))
        assertFalse(urgentMineOverdue.matchesFilter(ItemListFilter.ASSIGNED_TO_ME, null, nowMs))
    }
}
