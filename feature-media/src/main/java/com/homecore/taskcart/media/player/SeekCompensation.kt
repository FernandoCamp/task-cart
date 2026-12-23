package com.homecore.taskcart.media.player

internal const val BACKWARD_SEEK_OVERSHOOT_TOLERANCE_MS = 3_000L
internal val BACKWARD_SEEK_RETRY_STEPS_MS = longArrayOf(3_500L, 4_000L, 4_500L)
internal const val CAST_SEEK_STALE_WINDOW_MS = 1_800L

internal fun computeBackwardSeekOvershootRetryMs(
    desiredTargetMs: Long,
    lastRequestedMs: Long,
    actualMs: Long,
    direction: Int,
    retries: Int
): Long? {
    if (direction >= 0) return null
    if (retries < 0 || retries >= BACKWARD_SEEK_RETRY_STEPS_MS.size) return null
    if (lastRequestedMs <= 1_000L) return null
    if (actualMs <= desiredTargetMs + BACKWARD_SEEK_OVERSHOOT_TOLERANCE_MS) return null
    val nextTarget = (lastRequestedMs - BACKWARD_SEEK_RETRY_STEPS_MS[retries]).coerceAtLeast(0L)
    if (nextTarget >= lastRequestedMs - 500L) return null
    return nextTarget
}

internal fun shouldIgnoreStaleCastSeekPosition(
    incomingPosMs: Long,
    lastSeekTargetMs: Long,
    lastSeekDirection: Int,
    elapsedSinceSeekMs: Long
): Boolean {
    if (lastSeekTargetMs < 0L || elapsedSinceSeekMs !in 0L..CAST_SEEK_STALE_WINDOW_MS) return false
    return (lastSeekDirection < 0 && incomingPosMs > lastSeekTargetMs + BACKWARD_SEEK_OVERSHOOT_TOLERANCE_MS) ||
        (lastSeekDirection > 0 && incomingPosMs < lastSeekTargetMs - BACKWARD_SEEK_OVERSHOOT_TOLERANCE_MS)
}
