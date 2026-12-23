package com.homecore.taskcart.media.download

/**
 * Pure FIFO + adaptive bandwidth-aware concurrency scheduler.
 *
 * Rules:
 * 1. Downloads are prioritized strictly by arrival order ([queueOrder], FIFO).
 * 2. The head of queue ALWAYS gets priority and runs first.
 * 3. Once active download(s) pass [warmupMs], if their aggregate throughput is below
 *    [saturationRatio] * [estimatedCapacityBps] (meaning the uploader/source is not saturating
 *    our connection), the scheduler promotes the next FIFO queued item to run concurrently
 *    using the remaining bandwidth.
 * 4. If active download(s) ARE saturating available bandwidth, queued items stay in QUEUED
 *    state so earlier arrivals finish as fast as possible.
 */
object DownloadScheduler {

    const val DEFAULT_MAX_CONCURRENT = 3
    const val DEFAULT_WARMUP_MS = 5_000L
    const val DEFAULT_SATURATION_RATIO = 0.80
    const val DEFAULT_INITIAL_CAPACITY_BPS = 8L * 1024L * 1024L // 8 MB/s baseline before first peak
    const val MIN_CAPACITY_BPS = 1L * 1024L * 1024L // 1 MB/s floor

    data class ActiveMetric(
        val id: String,
        val elapsedMs: Long,
        val speedBytesPerSec: Long
    )

    data class PendingEntry(
        val id: String,
        val queueOrder: Long
    )

    /**
     * Updates the observed aggregate link capacity estimate with slow decay when throughput drops
     * over time, or immediate upward adjustment on new peak aggregate speed.
     */
    fun updateCapacityEstimate(
        previousCapacityBps: Long,
        aggregateSpeedBps: Long
    ): Long {
        val base = maxOf(previousCapacityBps, MIN_CAPACITY_BPS)
        return when {
            aggregateSpeedBps >= base -> aggregateSpeedBps
            aggregateSpeedBps > 0L -> maxOf(MIN_CAPACITY_BPS, ((base * 95L) + (aggregateSpeedBps * 5L)) / 100L)
            else -> base
        }
    }

    /**
     * Returns the list of item IDs that should be promoted from [queued] to active right now.
     *
     * Active downloads are NEVER preempted/cancelled just because speed fluctuates;
     * instead, new promotions are gated on spare bandwidth availability.
     */
    fun selectPromotions(
        activeMetrics: List<ActiveMetric>,
        queued: List<PendingEntry>,
        estimatedCapacityBps: Long,
        maxConcurrent: Int = DEFAULT_MAX_CONCURRENT,
        warmupMs: Long = DEFAULT_WARMUP_MS,
        saturationRatio: Double = DEFAULT_SATURATION_RATIO
    ): List<String> {
        if (queued.isEmpty()) return emptyList()
        val slotsLeft = maxConcurrent - activeMetrics.size
        if (slotsLeft <= 0) return emptyList()

        val sortedQueue = queued.sortedBy { it.queueOrder }

        // No active downloads: always start the earliest arrival immediately.
        if (activeMetrics.isEmpty()) {
            return listOf(sortedQueue.first().id)
        }

        // Wait until all currently active downloads have warmed up before judging saturation.
        val allWarmedUp = activeMetrics.all { it.elapsedMs >= warmupMs }
        if (!allWarmedUp) {
            return emptyList()
        }

        val capacity = maxOf(estimatedCapacityBps, MIN_CAPACITY_BPS)
        val aggregateSpeed = activeMetrics.sumOf { it.speedBytesPerSec.coerceAtLeast(0L) }
        val threshold = (capacity.toDouble() * saturationRatio).toLong()

        // If active downloads are NOT saturating our link bandwidth, promote the NEXT FIFO item
        // to consume the remaining bandwidth (one at a time so each gets warmup measurement).
        return if (aggregateSpeed < threshold) {
            listOf(sortedQueue.first().id)
        } else {
            emptyList()
        }
    }
}
