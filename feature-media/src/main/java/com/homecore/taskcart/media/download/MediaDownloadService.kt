package com.homecore.taskcart.media.download

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.drawable.Icon
import android.os.IBinder
import com.homecore.taskcart.media.MediaActivity
import java.util.Locale

/**
 * Foreground service that keeps active media downloads alive in the background
 * and displays live progress, speed, queue count, and a Cancel action in the notification bar.
 */
class MediaDownloadService : Service() {

    private lateinit var notificationManager: NotificationManager

    override fun onCreate() {
        super.onCreate()
        notificationManager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        ensureChannels(notificationManager)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent == null) {
            isRunningInForeground = false
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf()
            return START_NOT_STICKY
        }
        when (intent.action) {
            ACTION_CANCEL_ALL -> {
                isRunningInForeground = false
                MediaDownloadManager.getInstance(applicationContext).cancelAllActive()
                stopForeground(STOP_FOREGROUND_REMOVE)
                stopSelf()
                return START_NOT_STICKY
            }
            ACTION_STOP -> {
                isRunningInForeground = false
                stopForeground(STOP_FOREGROUND_REMOVE)
                stopSelf()
                return START_NOT_STICKY
            }
            else -> {
                if (!MediaDownloadManager.getInstance(applicationContext).hasActiveDownloads()) {
                    isRunningInForeground = false
                    stopForeground(STOP_FOREGROUND_REMOVE)
                    stopSelf()
                    return START_NOT_STICKY
                }
                val activeCount = intent.getIntExtra(EXTRA_ACTIVE_COUNT, 1)
                val queuedCount = intent.getIntExtra(EXTRA_QUEUED_COUNT, 0)
                val title = intent.getStringExtra(EXTRA_TITLE) ?: "Baixando mídia..."
                val text = intent.getStringExtra(EXTRA_TEXT) ?: "Preparando download..."
                val progress = intent.getIntExtra(EXTRA_PROGRESS, -1)
                val notification = buildProgressNotification(
                    context = applicationContext,
                    title = title,
                    text = text,
                    progressPercent = progress,
                    indeterminate = progress < 0,
                    activeCount = activeCount,
                    queuedCount = queuedCount
                )
                runCatching {
                    startForeground(
                        PROGRESS_NOTIFICATION_ID,
                        notification,
                        ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC
                    )
                    isRunningInForeground = true
                }.onFailure {
                    // Fallback if OS denied foreground promotion from background state.
                    isRunningInForeground = false
                    runCatching { notificationManager.notify(PROGRESS_NOTIFICATION_ID, notification) }
                }
            }
        }
        return START_NOT_STICKY
    }

    override fun onTimeout(startId: Int, fgsType: Int) {
        isRunningInForeground = false
        MediaDownloadManager.getInstance(applicationContext).cancelAllActive()
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    override fun onDestroy() {
        isRunningInForeground = false
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    companion object {
        @Volatile
        private var isRunningInForeground: Boolean = false
        const val CHANNEL_PROGRESS_ID = "homecore_media_downloads"
        const val CHANNEL_DONE_ID = "homecore_media_downloads_done"
        const val PROGRESS_NOTIFICATION_ID = 4301
        private const val ACTION_UPDATE = "com.homecore.taskcart.media.DOWNLOAD_UPDATE"
        private const val ACTION_STOP = "com.homecore.taskcart.media.DOWNLOAD_STOP"
        private const val ACTION_CANCEL_ALL = "com.homecore.taskcart.media.DOWNLOAD_CANCEL_ALL"
        private const val EXTRA_TITLE = "extra_title"
        private const val EXTRA_TEXT = "extra_text"
        private const val EXTRA_PROGRESS = "extra_progress"
        private const val EXTRA_ACTIVE_COUNT = "extra_active_count"
        private const val EXTRA_QUEUED_COUNT = "extra_queued_count"

        fun ensureChannels(nm: NotificationManager) {
            val progressChannel = NotificationChannel(
                CHANNEL_PROGRESS_ID,
                "Downloads de Mídia",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Progresso dos filmes e episódios baixados no HomeCore Media"
                setShowBadge(false)
                setSound(null, null)
                enableVibration(false)
            }
            val doneChannel = NotificationChannel(
                CHANNEL_DONE_ID,
                "Downloads Concluídos",
                NotificationManager.IMPORTANCE_DEFAULT
            ).apply {
                description = "Avisos quando um download offline termina"
            }
            nm.createNotificationChannel(progressChannel)
            nm.createNotificationChannel(doneChannel)
        }

        fun updateNotification(
            context: Context,
            title: String,
            text: String,
            progressPercent: Int,
            activeCount: Int,
            queuedCount: Int
        ) {
            val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            ensureChannels(nm)
            val notification = buildProgressNotification(
                context = context,
                title = title,
                text = text,
                progressPercent = progressPercent,
                indeterminate = progressPercent < 0,
                activeCount = activeCount,
                queuedCount = queuedCount
            )
            if (isRunningInForeground) {
                runCatching { nm.notify(PROGRESS_NOTIFICATION_ID, notification) }
                return
            }
            val intent = Intent(context, MediaDownloadService::class.java).apply {
                action = ACTION_UPDATE
                putExtra(EXTRA_TITLE, title)
                putExtra(EXTRA_TEXT, text)
                putExtra(EXTRA_PROGRESS, progressPercent)
                putExtra(EXTRA_ACTIVE_COUNT, activeCount)
                putExtra(EXTRA_QUEUED_COUNT, queuedCount)
            }
            runCatching {
                context.startForegroundService(intent)
            }.onFailure {
                runCatching { nm.notify(PROGRESS_NOTIFICATION_ID, notification) }
            }
        }

        fun stop(context: Context) {
            isRunningInForeground = false
            val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            runCatching { nm.cancel(PROGRESS_NOTIFICATION_ID) }
            runCatching {
                val intent = Intent(context, MediaDownloadService::class.java).apply { action = ACTION_STOP }
                context.stopService(intent)
            }
        }

        fun notifyCompleted(context: Context, item: DownloadItem) {
            val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            ensureChannels(nm)
            val openIntent = Intent(context, MediaActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_REORDER_TO_FRONT
            }
            val pi = PendingIntent.getActivity(
                context,
                item.id.hashCode(),
                openIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            val meta = listOfNotNull(
                item.displayEpisodeTag,
                item.codec,
                item.resolution,
                formatBytes(item.downloadedBytes.takeIf { it > 0L } ?: item.expectedBytes)
            ).joinToString(" · ")
            val subInfo = if (!item.localSubtitlePath.isNullOrBlank()) {
                " • Legenda ${item.subtitleLang ?: "ok"}"
            } else ""
            val notif = Notification.Builder(context, CHANNEL_DONE_ID)
                .setSmallIcon(android.R.drawable.stat_sys_download_done)
                .setContentTitle("Download concluído: ${item.title}")
                .setContentText("$meta$subInfo")
                .setContentIntent(pi)
                .setAutoCancel(true)
                .build()
            runCatching { nm.notify(4400 + (item.id.hashCode() and 0x0FFF), notif) }
        }

        fun buildProgressNotification(
            context: Context,
            title: String,
            text: String,
            progressPercent: Int,
            indeterminate: Boolean,
            activeCount: Int,
            queuedCount: Int
        ): Notification {
            val openIntent = Intent(context, MediaActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_REORDER_TO_FRONT
            }
            val contentPi = PendingIntent.getActivity(
                context,
                200,
                openIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            val cancelIntent = Intent(context, MediaDownloadService::class.java).apply {
                action = ACTION_CANCEL_ALL
            }
            val cancelPi = PendingIntent.getService(
                context,
                201,
                cancelIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            val cancelAction = Notification.Action.Builder(
                Icon.createWithResource(context, android.R.drawable.ic_menu_close_clear_cancel),
                "Cancelar",
                cancelPi
            ).build()

            val subText = buildString {
                append("$activeCount ativo(s)")
                if (queuedCount > 0) append(" · $queuedCount na fila")
            }

            return Notification.Builder(context, CHANNEL_PROGRESS_ID)
                .setSmallIcon(android.R.drawable.stat_sys_download)
                .setContentTitle(title)
                .setContentText(text)
                .setSubText(subText)
                .setContentIntent(contentPi)
                .setOngoing(true)
                .setOnlyAlertOnce(true)
                .setProgress(100, progressPercent.coerceIn(0, 100), indeterminate)
                .addAction(cancelAction)
                .build()
        }

        fun formatBytes(bytes: Long): String {
            if (bytes <= 0L) return "0 MB"
            val gb = bytes / (1024.0 * 1024.0 * 1024.0)
            return if (gb >= 1.0) {
                String.format(Locale.US, "%.2f GB", gb)
            } else {
                val mb = bytes / (1024.0 * 1024.0)
                String.format(Locale.US, "%.0f MB", mb)
            }
        }

        fun formatSpeed(bytesPerSec: Long): String {
            if (bytesPerSec <= 0L) return "—"
            val mbps = bytesPerSec / (1024.0 * 1024.0)
            return if (mbps >= 1.0) {
                String.format(Locale.US, "%.1f MB/s", mbps)
            } else {
                String.format(Locale.US, "%.0f KB/s", bytesPerSec / 1024.0)
            }
        }
    }
}
