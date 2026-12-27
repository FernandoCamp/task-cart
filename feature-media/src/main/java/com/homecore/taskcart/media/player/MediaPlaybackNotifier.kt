package com.homecore.taskcart.media.player

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.drawable.Icon
import android.media.MediaMetadata
import android.media.session.MediaSession
import android.media.session.PlaybackState
import android.os.Build
import android.os.SystemClock
import com.homecore.taskcart.media.MediaActivity
import kotlin.math.abs

internal fun didNotificationMetaChange(
    title: String,
    subtitle: String,
    lastTitle: String,
    lastSubtitle: String
): Boolean = title != lastTitle || subtitle != lastSubtitle

internal fun shouldPushPlaybackState(
    nowElapsedMs: Long,
    lastPushElapsedMs: Long,
    isPlaying: Boolean,
    lastIsPlaying: Boolean?,
    speed: Float,
    lastSpeed: Float?,
    positionMs: Long,
    lastPositionMs: Long,
    minIntervalMs: Long = 1_000L
): Boolean {
    if (lastIsPlaying == null || lastIsPlaying != isPlaying || lastSpeed != speed) return true
    val elapsedSincePush = nowElapsedMs - lastPushElapsedMs
    if (elapsedSincePush < 0L || elapsedSincePush >= minIntervalMs) return true
    val expectedPos = if (isPlaying) {
        lastPositionMs + (elapsedSincePush * speed).toLong()
    } else {
        lastPositionMs
    }
    return abs(positionMs - expectedPos) > 2_500L
}

/**
 * Integrates HomeCore Media playback with Android OS Media Controls
 * (lockscreen, notification shade, Quick Settings media player, Bluetooth/headset buttons)
 * using zero external dependencies (platform MediaSession + Notification.MediaStyle).
 */
class MediaPlaybackNotifier(
    private val context: Context,
    private val onPlay: () -> Unit,
    private val onPause: () -> Unit,
    private val onSeekBy: (Long) -> Unit,
    private val onSeekTo: (Long) -> Unit,
    private val onStop: () -> Unit
) {
    private val notificationManager =
        context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

    private val session = MediaSession(context, "HomeCoreMedia").apply {
        setCallback(object : MediaSession.Callback() {
            override fun onPlay() = this@MediaPlaybackNotifier.onPlay()
            override fun onPause() = this@MediaPlaybackNotifier.onPause()
            override fun onRewind() = onSeekBy(-10_000L)
            override fun onFastForward() = onSeekBy(10_000L)
            override fun onSeekTo(pos: Long) = this@MediaPlaybackNotifier.onSeekTo(pos)
            override fun onStop() = this@MediaPlaybackNotifier.onStop()
        })
    }

    private var lastTitle: String = ""
    private var lastSubtitle: String = ""
    private var lastDurationMs: Long = 0L
    private var lastIsPlaying: Boolean? = null
    private var lastSpeed: Float? = null
    private var lastPositionMs: Long = 0L
    private var lastStatePushElapsedMs: Long = 0L
    private var lastShown: Boolean = false
    private var receiverRegistered: Boolean = false

    private val actionReceiver = object : BroadcastReceiver() {
        override fun onReceive(ctx: Context?, intent: Intent?) {
            when (intent?.action) {
                ACTION_PLAY -> onPlay()
                ACTION_PAUSE -> onPause()
                ACTION_REWIND -> onSeekBy(-10_000L)
                ACTION_FORWARD -> onSeekBy(10_000L)
                ACTION_STOP -> onStop()
            }
        }
    }

    init {
        ensureChannel()
        val filter = IntentFilter().apply {
            addAction(ACTION_PLAY)
            addAction(ACTION_PAUSE)
            addAction(ACTION_REWIND)
            addAction(ACTION_FORWARD)
            addAction(ACTION_STOP)
        }
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                context.registerReceiver(actionReceiver, filter, Context.RECEIVER_NOT_EXPORTED)
            } else {
                context.registerReceiver(actionReceiver, filter)
            }
            receiverRegistered = true
        }
    }

    private fun ensureChannel() {
        val channel = NotificationChannel(
            CHANNEL_ID,
            "Reprodução de Mídia",
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = "Controles de reprodução do HomeCore Media"
            setShowBadge(false)
            setSound(null, null)
            enableVibration(false)
        }
        notificationManager.createNotificationChannel(channel)
    }

    fun update(
        active: Boolean,
        title: String,
        subtitle: String,
        isPlaying: Boolean,
        positionMs: Long,
        durationMs: Long,
        speed: Float
    ) {
        if (!active || title.isBlank()) {
            dismiss()
            return
        }

        if (!session.isActive) {
            session.isActive = true
        }

        val metaChanged = didNotificationMetaChange(title, subtitle, lastTitle, lastSubtitle)
        if (metaChanged || durationMs != lastDurationMs) {
            lastTitle = title
            lastSubtitle = subtitle
            lastDurationMs = durationMs
            val meta = MediaMetadata.Builder()
                .putString(MediaMetadata.METADATA_KEY_TITLE, title)
                .putString(MediaMetadata.METADATA_KEY_ARTIST, subtitle.ifBlank { "HomeCore Media" })
                .putLong(MediaMetadata.METADATA_KEY_DURATION, durationMs.coerceAtLeast(0L))
                .build()
            session.setMetadata(meta)
        }

        val effectiveSpeed = if (isPlaying) speed else 0f
        val nowElapsed = SystemClock.elapsedRealtime()
        val safePos = positionMs.coerceAtLeast(0L)
        if (shouldPushPlaybackState(
                nowElapsedMs = nowElapsed,
                lastPushElapsedMs = lastStatePushElapsedMs,
                isPlaying = isPlaying,
                lastIsPlaying = lastIsPlaying,
                speed = effectiveSpeed,
                lastSpeed = lastSpeed,
                positionMs = safePos,
                lastPositionMs = lastPositionMs
            )
        ) {
            lastStatePushElapsedMs = nowElapsed
            lastSpeed = effectiveSpeed
            lastPositionMs = safePos
            val pbState = if (isPlaying) PlaybackState.STATE_PLAYING else PlaybackState.STATE_PAUSED
            val actions = PlaybackState.ACTION_PLAY or
                PlaybackState.ACTION_PAUSE or
                PlaybackState.ACTION_PLAY_PAUSE or
                PlaybackState.ACTION_REWIND or
                PlaybackState.ACTION_FAST_FORWARD or
                PlaybackState.ACTION_SEEK_TO or
                PlaybackState.ACTION_STOP

            session.setPlaybackState(
                PlaybackState.Builder()
                    .setActions(actions)
                    .setState(pbState, safePos, effectiveSpeed)
                    .build()
            )
        }

        if (!lastShown || lastIsPlaying != isPlaying || metaChanged) {
            lastShown = true
            lastIsPlaying = isPlaying
            postNotification(title, subtitle, isPlaying)
        }
    }

    fun rewindPendingIntent(): PendingIntent = actionPendingIntent(ACTION_REWIND, 101)

    fun playPausePendingIntent(isPlaying: Boolean): PendingIntent =
        actionPendingIntent(if (isPlaying) ACTION_PAUSE else ACTION_PLAY, 102)

    fun forwardPendingIntent(): PendingIntent = actionPendingIntent(ACTION_FORWARD, 103)

    private fun actionPendingIntent(action: String, reqCode: Int): PendingIntent {
        val intent = Intent(action).setPackage(context.packageName)
        return PendingIntent.getBroadcast(
            context,
            reqCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    private fun postNotification(title: String, subtitle: String, isPlaying: Boolean) {
        val openIntent = Intent(context, MediaActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_REORDER_TO_FRONT
        }
        val contentPi = PendingIntent.getActivity(
            context,
            100,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val rewindAction = Notification.Action.Builder(
            Icon.createWithResource(context, android.R.drawable.ic_media_rew),
            "-10s",
            actionPendingIntent(ACTION_REWIND, 101)
        ).build()

        val playPauseAction = if (isPlaying) {
            Notification.Action.Builder(
                Icon.createWithResource(context, android.R.drawable.ic_media_pause),
                "Pausar",
                actionPendingIntent(ACTION_PAUSE, 102)
            ).build()
        } else {
            Notification.Action.Builder(
                Icon.createWithResource(context, android.R.drawable.ic_media_play),
                "Play",
                actionPendingIntent(ACTION_PLAY, 102)
            ).build()
        }

        val forwardAction = Notification.Action.Builder(
            Icon.createWithResource(context, android.R.drawable.ic_media_ff),
            "+10s",
            actionPendingIntent(ACTION_FORWARD, 103)
        ).build()

        val stopAction = Notification.Action.Builder(
            Icon.createWithResource(context, android.R.drawable.ic_menu_close_clear_cancel),
            "Fechar",
            actionPendingIntent(ACTION_STOP, 104)
        ).build()

        val style = Notification.MediaStyle()
            .setMediaSession(session.sessionToken)
            .setShowActionsInCompactView(0, 1, 2)

        val notification = Notification.Builder(context, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_media_play)
            .setContentTitle(title)
            .setContentText(subtitle.ifBlank { "HomeCore Media" })
            .setContentIntent(contentPi)
            .setOngoing(isPlaying)
            .setOnlyAlertOnce(true)
            .setVisibility(Notification.VISIBILITY_PUBLIC)
            .setStyle(style)
            .addAction(rewindAction)
            .addAction(playPauseAction)
            .addAction(forwardAction)
            .addAction(stopAction)
            .build()

        runCatching { notificationManager.notify(NOTIFICATION_ID, notification) }
    }

    fun dismiss() {
        lastShown = false
        lastIsPlaying = null
        lastSpeed = null
        lastPositionMs = 0L
        lastStatePushElapsedMs = 0L
        session.isActive = false
        runCatching { notificationManager.cancel(NOTIFICATION_ID) }
    }

    fun release() {
        dismiss()
        if (receiverRegistered) {
            runCatching { context.unregisterReceiver(actionReceiver) }
            receiverRegistered = false
        }
        session.release()
    }

    companion object {
        private const val CHANNEL_ID = "homecore_media_playback"
        private const val NOTIFICATION_ID = 4201
        private const val ACTION_PLAY = "com.homecore.taskcart.media.ACTION_PLAY"
        private const val ACTION_PAUSE = "com.homecore.taskcart.media.ACTION_PAUSE"
        private const val ACTION_REWIND = "com.homecore.taskcart.media.ACTION_REWIND"
        private const val ACTION_FORWARD = "com.homecore.taskcart.media.ACTION_FORWARD"
        private const val ACTION_STOP = "com.homecore.taskcart.media.ACTION_STOP"
    }
}
