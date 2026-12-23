package com.homecore.taskcart.media.download

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DownloadSchedulerTest {

    @Test
    fun `starts earliest arrival first when idle`() {
        val queued = listOf(
            DownloadScheduler.PendingEntry(id = "second", queueOrder = 2L),
            DownloadScheduler.PendingEntry(id = "first", queueOrder = 1L),
            DownloadScheduler.PendingEntry(id = "third", queueOrder = 3L)
        )
        val promotions = DownloadScheduler.selectPromotions(
            activeMetrics = emptyList(),
            queued = queued,
            estimatedCapacityBps = 10L * 1024L * 1024L
        )
        assertEquals(listOf("first"), promotions)
    }

    @Test
    fun `waits during warmup before promoting second download`() {
        val promotions = DownloadScheduler.selectPromotions(
            activeMetrics = listOf(
                DownloadScheduler.ActiveMetric(id = "first", elapsedMs = 2_000L, speedBytesPerSec = 500_000L)
            ),
            queued = listOf(DownloadScheduler.PendingEntry(id = "second", queueOrder = 2L)),
            estimatedCapacityBps = 10L * 1024L * 1024L,
            warmupMs = 5_000L
        )
        assertTrue(promotions.isEmpty())
    }

    @Test
    fun `holds second download when first saturates bandwidth`() {
        val capacity = 10L * 1024L * 1024L
        val promotions = DownloadScheduler.selectPromotions(
            activeMetrics = listOf(
                DownloadScheduler.ActiveMetric(
                    id = "first",
                    elapsedMs = 8_000L,
                    speedBytesPerSec = (capacity * 0.90).toLong()
                )
            ),
            queued = listOf(DownloadScheduler.PendingEntry(id = "second", queueOrder = 2L)),
            estimatedCapacityBps = capacity,
            warmupMs = 5_000L,
            saturationRatio = 0.80
        )
        assertTrue(promotions.isEmpty())
    }

    @Test
    fun `promotes next fifo download when first uploader is slow`() {
        val capacity = 10L * 1024L * 1024L
        val promotions = DownloadScheduler.selectPromotions(
            activeMetrics = listOf(
                DownloadScheduler.ActiveMetric(
                    id = "first",
                    elapsedMs = 8_000L,
                    speedBytesPerSec = 2L * 1024L * 1024L // only 20% of link used
                )
            ),
            queued = listOf(
                DownloadScheduler.PendingEntry(id = "third", queueOrder = 3L),
                DownloadScheduler.PendingEntry(id = "second", queueOrder = 2L)
            ),
            estimatedCapacityBps = capacity,
            warmupMs = 5_000L,
            saturationRatio = 0.80
        )
        assertEquals(listOf("second"), promotions)
    }

    @Test
    fun `never exceeds max concurrent limit`() {
        val capacity = 20L * 1024L * 1024L
        val promotions = DownloadScheduler.selectPromotions(
            activeMetrics = listOf(
                DownloadScheduler.ActiveMetric("a", 10_000L, 1_000_000L),
                DownloadScheduler.ActiveMetric("b", 10_000L, 1_000_000L),
                DownloadScheduler.ActiveMetric("c", 10_000L, 1_000_000L)
            ),
            queued = listOf(DownloadScheduler.PendingEntry("d", 4L)),
            estimatedCapacityBps = capacity,
            maxConcurrent = 3
        )
        assertTrue(promotions.isEmpty())
    }

    @Test
    fun `capacity estimate rises immediately on higher aggregate peak`() {
        val updated = DownloadScheduler.updateCapacityEstimate(
            previousCapacityBps = 8L * 1024L * 1024L,
            aggregateSpeedBps = 18L * 1024L * 1024L
        )
        assertEquals(18L * 1024L * 1024L, updated)
    }
}
