package com.homecore.taskcart.media

import android.util.Rational
import com.homecore.taskcart.media.ui.MediaScreen

internal const val PIP_MIN_ASPECT = 0.42f
internal const val PIP_MAX_ASPECT = 2.38f

internal fun clampPipAspectPair(videoWidth: Int, videoHeight: Int): Pair<Int, Int> {
    if (videoWidth <= 0 || videoHeight <= 0) return 16 to 9
    val ratio = videoWidth.toFloat() / videoHeight.toFloat()
    return if (ratio in PIP_MIN_ASPECT..PIP_MAX_ASPECT) {
        videoWidth to videoHeight
    } else {
        val clamped = ratio.coerceIn(PIP_MIN_ASPECT, PIP_MAX_ASPECT)
        (clamped * 1000f).toInt() to 1000
    }
}

internal fun clampPipAspectRatio(videoWidth: Int, videoHeight: Int): Rational {
    val (num, den) = clampPipAspectPair(videoWidth, videoHeight)
    return Rational(num, den)
}

internal fun shouldAutoEnterPip(
    screen: MediaScreen,
    isMiniPlayer: Boolean,
    isCastRemoteMode: Boolean,
    isPlaying: Boolean,
    hasActiveUrl: Boolean
): Boolean {
    return !isCastRemoteMode &&
        hasActiveUrl &&
        isPlaying &&
        (screen == MediaScreen.PLAYER || isMiniPlayer)
}
