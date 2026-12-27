package com.homecore.taskcart.media.clip

import java.text.Normalizer
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToLong

enum class ClipEndpoint {
    START,
    END
}

data class ClipSelection(
    val startMs: Long,
    val endMs: Long,
    val windowStartMs: Long,
    val windowDurationMs: Long,
    val mediaDurationMs: Long,
    val activeEndpoint: ClipEndpoint = ClipEndpoint.START
) {
    val durationMs: Long
        get() = (endMs - startMs).coerceAtLeast(0L)

    val windowEndMs: Long
        get() = (windowStartMs + windowDurationMs).coerceAtMost(mediaDurationMs.coerceAtLeast(windowDurationMs))
}

data class RulerTick(
    val timeMs: Long,
    val isMajor: Boolean,
    val label: String?
)

const val MIN_CLIP_DURATION_MS = 1_000L
const val MAX_CLIP_DURATION_MS = 300_000L
const val DEFAULT_CLIP_DURATION_MS = 15_000L
val ZOOM_PRESETS_MS: List<Long> = listOf(15_000L, 60_000L, 180_000L, 600_000L)

private fun clampWindowStart(windowStartMs: Long, windowDurationMs: Long, mediaDurationMs: Long): Long {
    val maxStart = (mediaDurationMs - windowDurationMs).coerceAtLeast(0L)
    return windowStartMs.coerceIn(0L, maxStart)
}

private fun ensureEndpointVisible(
    selection: ClipSelection,
    pointMs: Long
): ClipSelection {
    val winDur = selection.windowDurationMs
    if (winDur <= 0L || selection.mediaDurationMs <= winDur) {
        return selection.copy(windowStartMs = 0L)
    }
    val margin = (winDur * 0.12f).toLong().coerceAtLeast(500L)
    val leftBound = selection.windowStartMs + margin
    val rightBound = selection.windowStartMs + winDur - margin
    val desiredStart = when {
        pointMs < leftBound -> pointMs - margin
        pointMs > rightBound -> pointMs - (winDur - margin)
        else -> selection.windowStartMs
    }
    return selection.copy(
        windowStartMs = clampWindowStart(desiredStart, winDur, selection.mediaDurationMs)
    )
}

fun createInitialClipSelection(currentPosMs: Long, mediaDurationMs: Long): ClipSelection {
    val safeMediaDur = mediaDurationMs.coerceAtLeast(MIN_CLIP_DURATION_MS)
    val safePos = currentPosMs.coerceIn(0L, safeMediaDur)
    val targetClipDur = DEFAULT_CLIP_DURATION_MS.coerceAtMost(safeMediaDur)

    val (startMs, endMs) = if (safePos >= targetClipDur) {
        (safePos - targetClipDur) to safePos
    } else {
        val end = (safePos + targetClipDur).coerceAtMost(safeMediaDur)
        val start = (end - targetClipDur).coerceAtLeast(0L)
        start to end
    }

    val winDur = 60_000L.coerceAtMost(safeMediaDur).coerceAtLeast(MIN_CLIP_DURATION_MS)
    val center = (startMs + endMs) / 2L
    val winStart = clampWindowStart(center - winDur / 2L, winDur, safeMediaDur)

    return ClipSelection(
        startMs = startMs,
        endMs = endMs,
        windowStartMs = winStart,
        windowDurationMs = winDur,
        mediaDurationMs = safeMediaDur,
        activeEndpoint = ClipEndpoint.START
    )
}

fun changeZoomWindow(selection: ClipSelection, requestedWindowMs: Long): ClipSelection {
    val safeMediaDur = selection.mediaDurationMs.coerceAtLeast(MIN_CLIP_DURATION_MS)
    val newWinDur = requestedWindowMs.coerceIn(MIN_CLIP_DURATION_MS, safeMediaDur)
    val center = if (selection.durationMs <= (newWinDur * 0.85f).toLong()) {
        (selection.startMs + selection.endMs) / 2L
    } else {
        when (selection.activeEndpoint) {
            ClipEndpoint.START -> selection.startMs
            ClipEndpoint.END -> selection.endMs
        }
    }
    val winStart = clampWindowStart(center - newWinDur / 2L, newWinDur, safeMediaDur)
    return selection.copy(
        windowStartMs = winStart,
        windowDurationMs = newWinDur
    )
}

fun panZoomWindow(selection: ClipSelection, deltaMs: Long): ClipSelection {
    val nextStart = clampWindowStart(
        selection.windowStartMs + deltaMs,
        selection.windowDurationMs,
        selection.mediaDurationMs
    )
    return selection.copy(windowStartMs = nextStart)
}

fun centerZoomWindowAt(selection: ClipSelection, centerMs: Long): ClipSelection {
    val safeCenter = centerMs.coerceIn(0L, selection.mediaDurationMs)
    val nextStart = clampWindowStart(
        safeCenter - selection.windowDurationMs / 2L,
        selection.windowDurationMs,
        selection.mediaDurationMs
    )
    return selection.copy(windowStartMs = nextStart)
}

fun centerZoomWindowOnSelection(selection: ClipSelection): ClipSelection {
    return centerZoomWindowAt(selection, (selection.startMs + selection.endMs) / 2L)
}

fun updateClipStart(selection: ClipSelection, newStartMs: Long): ClipSelection {
    val minAllowed = (selection.endMs - MAX_CLIP_DURATION_MS).coerceAtLeast(0L)
    val maxAllowed = (selection.endMs - MIN_CLIP_DURATION_MS).coerceAtLeast(0L)
    val clamped = newStartMs.coerceIn(minAllowed, maxAllowed)
    return selection.copy(
        startMs = clamped,
        activeEndpoint = ClipEndpoint.START
    )
}

fun updateClipEnd(selection: ClipSelection, newEndMs: Long): ClipSelection {
    val minAllowed = (selection.startMs + MIN_CLIP_DURATION_MS).coerceAtMost(selection.mediaDurationMs)
    val maxAllowed = (selection.startMs + MAX_CLIP_DURATION_MS).coerceAtMost(selection.mediaDurationMs)
    val clamped = newEndMs.coerceIn(minAllowed, maxAllowed)
    return selection.copy(
        endMs = clamped,
        activeEndpoint = ClipEndpoint.END
    )
}

fun nudgeActiveEndpoint(selection: ClipSelection, deltaMs: Long): ClipSelection {
    val updated = when (selection.activeEndpoint) {
        ClipEndpoint.START -> updateClipStart(selection, selection.startMs + deltaMs)
        ClipEndpoint.END -> updateClipEnd(selection, selection.endMs + deltaMs)
    }
    val pointMs = when (updated.activeEndpoint) {
        ClipEndpoint.START -> updated.startMs
        ClipEndpoint.END -> updated.endMs
    }
    return ensureEndpointVisible(updated, pointMs)
}

fun snapEndpointToPosition(
    selection: ClipSelection,
    endpoint: ClipEndpoint,
    playheadMs: Long
): ClipSelection {
    val safeMedia = selection.mediaDurationMs.coerceAtLeast(MIN_CLIP_DURATION_MS)
    val pos = playheadMs.coerceIn(0L, safeMedia)
    val desiredDur = selection.durationMs.coerceIn(MIN_CLIP_DURATION_MS, MAX_CLIP_DURATION_MS)
        .coerceAtMost(safeMedia)

    val adjusted = when (endpoint) {
        ClipEndpoint.START -> {
            if (pos <= selection.endMs - MIN_CLIP_DURATION_MS &&
                pos >= selection.endMs - MAX_CLIP_DURATION_MS
            ) {
                selection.copy(startMs = pos, activeEndpoint = ClipEndpoint.START)
            } else {
                val newEnd = (pos + desiredDur).coerceAtMost(safeMedia)
                val newStart = (newEnd - desiredDur).coerceAtLeast(0L)
                selection.copy(startMs = newStart, endMs = newEnd, activeEndpoint = ClipEndpoint.START)
            }
        }
        ClipEndpoint.END -> {
            if (pos >= selection.startMs + MIN_CLIP_DURATION_MS &&
                pos <= selection.startMs + MAX_CLIP_DURATION_MS
            ) {
                selection.copy(endMs = pos, activeEndpoint = ClipEndpoint.END)
            } else {
                val newStart = (pos - desiredDur).coerceAtLeast(0L)
                val newEnd = (newStart + desiredDur).coerceAtMost(safeMedia)
                selection.copy(startMs = newStart, endMs = newEnd, activeEndpoint = ClipEndpoint.END)
            }
        }
    }
    val focus = if (endpoint == ClipEndpoint.START) adjusted.startMs else adjusted.endMs
    return ensureEndpointVisible(adjusted, focus)
}

fun computeEdgeAutoPanDeltaMs(handleFraction: Float, windowDurationMs: Long): Long {
    if (windowDurationMs <= 0L) return 0L
    val edgeThreshold = 0.10f
    val maxStepMs = (windowDurationMs * 0.055f).toLong().coerceAtLeast(250L)
    return when {
        handleFraction < edgeThreshold -> {
            val intensity = ((edgeThreshold - handleFraction) / edgeThreshold).coerceIn(0f, 1f)
            -(maxStepMs * intensity).roundToLong().coerceAtLeast(150L)
        }
        handleFraction > 1f - edgeThreshold -> {
            val intensity = ((handleFraction - (1f - edgeThreshold)) / edgeThreshold).coerceIn(0f, 1f)
            (maxStepMs * intensity).roundToLong().coerceAtLeast(150L)
        }
        else -> 0L
    }
}

private fun formatTickLabel(timeMs: Long): String {
    val totalSec = (timeMs / 1000L).coerceAtLeast(0L)
    val h = totalSec / 3600L
    val m = (totalSec % 3600L) / 60L
    val s = totalSec % 60L
    return if (h > 0L) {
        String.format(Locale.US, "%d:%02d:%02d", h, m, s)
    } else {
        String.format(Locale.US, "%02d:%02d", m, s)
    }
}

fun computeRulerTicks(windowStartMs: Long, windowDurationMs: Long): List<RulerTick> {
    if (windowDurationMs <= 0L) return emptyList()
    val (minorStep, majorStep) = when {
        windowDurationMs <= 20_000L -> 1_000L to 5_000L
        windowDurationMs <= 90_000L -> 5_000L to 15_000L
        windowDurationMs <= 240_000L -> 10_000L to 30_000L
        windowDurationMs <= 600_000L -> 30_000L to 120_000L
        else -> 60_000L to 300_000L
    }
    val safeStart = windowStartMs.coerceAtLeast(0L)
    val windowEnd = safeStart + windowDurationMs
    val firstTick = ((safeStart + minorStep - 1L) / minorStep) * minorStep
    val result = mutableListOf<RulerTick>()
    var t = firstTick
    while (t <= windowEnd) {
        val isMajor = t % majorStep == 0L
        result.add(
            RulerTick(
                timeMs = t,
                isMajor = isMajor,
                label = if (isMajor) formatTickLabel(t) else null
            )
        )
        t += minorStep
    }
    return result
}

fun formatClipTimestamp(ms: Long): String {
    val safe = ms.coerceAtLeast(0L)
    val totalTenths = (safe / 100L)
    val tenths = totalTenths % 10L
    val totalSec = totalTenths / 10L
    val h = totalSec / 3600L
    val m = (totalSec % 3600L) / 60L
    val s = totalSec % 60L
    return if (h > 0L) {
        String.format(Locale.US, "%d:%02d:%02d.%d", h, m, s, tenths)
    } else {
        String.format(Locale.US, "%02d:%02d.%d", m, s, tenths)
    }
}

fun formatClipDuration(ms: Long): String {
    val safe = ms.coerceAtLeast(0L)
    if (safe < 60_000L) {
        val tenths = (safe / 100L) / 10.0
        return String.format(Locale.US, "%.1fs", tenths)
    }
    val totalSec = safe / 1000L
    val m = totalSec / 60L
    val s = totalSec % 60L
    return if (s == 0L) "${m}m" else "${m}m ${s}s"
}

fun parseClipTimestamp(raw: String): Long? {
    val clean = raw.trim().replace(',', '.')
    if (clean.isEmpty()) return null
    val parts = clean.split(':')
    if (parts.size > 3) return null

    return runCatching {
        val secPart = parts.last()
        val secTokens = secPart.split('.')
        if (secTokens.size > 2) return null
        val secs = secTokens[0].ifEmpty { "0" }.toLong()
        val fracStr = secTokens.getOrNull(1).orEmpty()
        if (fracStr.isNotEmpty() && !fracStr.all { it.isDigit() }) return null
        val msPart = when (fracStr.length) {
            0 -> 0L
            1 -> fracStr.toLong() * 100L
            2 -> fracStr.toLong() * 10L
            else -> fracStr.substring(0, 3).toLong()
        }
        val (hours, minutes) = when (parts.size) {
            1 -> 0L to 0L
            2 -> 0L to parts[0].toLong()
            else -> parts[0].toLong() to parts[1].toLong()
        }
        if (hours < 0L || minutes < 0L || secs < 0L) return null
        if (parts.size >= 2 && secs >= 60L) return null
        if (parts.size == 3 && minutes >= 60L) return null
        ((hours * 3600L + minutes * 60L + secs) * 1000L) + msPart
    }.getOrNull()
}

fun buildClipFilename(
    title: String?,
    season: Int? = null,
    episode: Int? = null,
    startMs: Long = 0L
): String {
    val normalized = title.orEmpty().let { raw ->
        Normalizer.normalize(raw, Normalizer.Form.NFD)
            .replace(Regex("\\p{InCombiningDiacriticalMarks}+"), "")
            .lowercase(Locale.US)
            .replace(Regex("[^a-z0-9]+"), "-")
            .trim('-')
            .take(40)
            .trim('-')
    }
    val base = normalized.ifBlank { "clip" }
    val epPart = if (season != null && season > 0 && episode != null && episode > 0) {
        String.format(Locale.US, "_s%02de%02d", season, episode)
    } else ""
    val totalSec = (startMs.coerceAtLeast(0L) / 1000L)
    val h = totalSec / 3600L
    val m = (totalSec % 3600L) / 60L
    val s = totalSec % 60L
    val ts = if (h > 0L) {
        String.format(Locale.US, "%02dh%02dm%02ds", h, m, s)
    } else {
        String.format(Locale.US, "%02dm%02ds", m, s)
    }
    return "$base$epPart" + "_$ts.mp4"
}
