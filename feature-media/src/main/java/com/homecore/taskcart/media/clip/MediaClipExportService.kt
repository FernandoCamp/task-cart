package com.homecore.taskcart.media.clip

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.drawable.Icon
import android.net.Uri
import android.os.IBinder
import com.homecore.taskcart.media.MediaActivity
import com.homecore.taskcart.media.download.MediaDownloadService

/**
 * Foreground service that keeps clip generation and download alive in the background
 * on Android 15+, showing live progress and completion/failure notifications.
 */
class MediaClipExportService : Service() {

    private lateinit var notificationManager: NotificationManager

    override fun onCreate() {
        super.onCreate()
        notificationManager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        ensureChannels(notificationManager)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent == null) {
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf()
            return START_NOT_STICKY
        }
        when (intent.action) {
            ACTION_CANCEL -> {
                MediaClipManager.getInstance(applicationContext).cancelExport()
                stopForeground(STOP_FOREGROUND_REMOVE)
                stopSelf()
                return START_NOT_STICKY
            }
            ACTION_STOP -> {
                stopForeground(STOP_FOREGROUND_REMOVE)
                stopSelf()
                return START_NOT_STICKY
            }
            else -> {
                val title = intent?.getStringExtra(EXTRA_TITLE) ?: "Salvando trecho..."
                val text = intent?.getStringExtra(EXTRA_TEXT) ?: "Preparando recorte..."
                val subText = intent?.getStringExtra(EXTRA_SUB_TEXT).orEmpty()
                val progress = intent?.getIntExtra(EXTRA_PROGRESS, -1) ?: -1
                val notification = buildProgressNotification(
                    context = applicationContext,
                    title = title,
                    text = text,
                    subText = subText,
                    progressPercent = progress,
                    indeterminate = progress < 0
                )
                runCatching {
                    startForeground(
                        PROGRESS_NOTIFICATION_ID,
                        notification,
                        ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC
                    )
                }.onFailure {
                    runCatching { notificationManager.notify(PROGRESS_NOTIFICATION_ID, notification) }
                }
            }
        }
        return START_NOT_STICKY
    }

    override fun onTimeout(startId: Int, fgsType: Int) {
        MediaClipManager.getInstance(applicationContext).cancelExport()
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    companion object {
        const val CHANNEL_PROGRESS_ID = "homecore_media_clips_progress"
        const val CHANNEL_DONE_ID = "homecore_media_clips_done"
        const val PROGRESS_NOTIFICATION_ID = 4351
        private const val ACTION_UPDATE = "com.homecore.taskcart.media.CLIP_UPDATE"
        private const val ACTION_STOP = "com.homecore.taskcart.media.CLIP_STOP"
        private const val ACTION_CANCEL = "com.homecore.taskcart.media.CLIP_CANCEL"
        private const val EXTRA_TITLE = "extra_clip_title"
        private const val EXTRA_TEXT = "extra_clip_text"
        private const val EXTRA_SUB_TEXT = "extra_clip_sub_text"
        private const val EXTRA_PROGRESS = "extra_clip_progress"

        fun ensureChannels(nm: NotificationManager) {
            val progressChannel = NotificationChannel(
                CHANNEL_PROGRESS_ID,
                "Recortes de Vídeo",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Progresso dos trechos sendo preparados e baixados no HomeCore Media"
                setShowBadge(false)
                setSound(null, null)
                enableVibration(false)
            }
            val doneChannel = NotificationChannel(
                CHANNEL_DONE_ID,
                "Trechos Salvos",
                NotificationManager.IMPORTANCE_DEFAULT
            ).apply {
                description = "Avisos quando um trecho é salvo na Galeria ou falha"
            }
            nm.createNotificationChannel(progressChannel)
            nm.createNotificationChannel(doneChannel)
        }

        fun updateProgress(
            context: Context,
            title: String,
            text: String,
            subText: String,
            progressPercent: Int
        ) {
            val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            ensureChannels(nm)
            val intent = Intent(context, MediaClipExportService::class.java).apply {
                action = ACTION_UPDATE
                putExtra(EXTRA_TITLE, title)
                putExtra(EXTRA_TEXT, text)
                putExtra(EXTRA_SUB_TEXT, subText)
                putExtra(EXTRA_PROGRESS, progressPercent)
            }
            runCatching {
                context.startForegroundService(intent)
            }.onFailure {
                val notification = buildProgressNotification(
                    context = context,
                    title = title,
                    text = text,
                    subText = subText,
                    progressPercent = progressPercent,
                    indeterminate = progressPercent < 0
                )
                runCatching { nm.notify(PROGRESS_NOTIFICATION_ID, notification) }
            }
        }

        fun stop(context: Context) {
            val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            runCatching { nm.cancel(PROGRESS_NOTIFICATION_ID) }
            runCatching {
                val intent = Intent(context, MediaClipExportService::class.java).apply { action = ACTION_STOP }
                context.stopService(intent)
            }
        }

        fun notifyCompleted(
            context: Context,
            title: String,
            durationLabel: String,
            saved: SavedClipResult,
            burnedSubtitles: Boolean,
            subtitleWarning: String?
        ) {
            val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            ensureChannels(nm)
            val uri = Uri.parse(saved.uriString)
            val openIntent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, "video/mp4")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            val openPi = PendingIntent.getActivity(
                context,
                saved.fileName.hashCode(),
                openIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            val shareTarget = Intent(Intent.ACTION_SEND).apply {
                type = "video/mp4"
                putExtra(Intent.EXTRA_STREAM, uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            val shareChooser = Intent.createChooser(shareTarget, "Compartilhar trecho").apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            val sharePi = PendingIntent.getActivity(
                context,
                saved.fileName.hashCode() xor 0x5A5A,
                shareChooser,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )

            val subSuffix = when {
                burnedSubtitles -> " · Com legenda"
                !subtitleWarning.isNullOrBlank() -> " · $subtitleWarning"
                else -> ""
            }
            val sizeText = MediaDownloadService.formatBytes(saved.sizeBytes)
            val contentText = "$title · $durationLabel · $sizeText$subSuffix"

            val shareAction = Notification.Action.Builder(
                Icon.createWithResource(context, android.R.drawable.ic_menu_share),
                "Compartilhar",
                sharePi
            ).build()
            val openAction = Notification.Action.Builder(
                Icon.createWithResource(context, android.R.drawable.ic_menu_view),
                "Abrir",
                openPi
            ).build()

            val notif = Notification.Builder(context, CHANNEL_DONE_ID)
                .setSmallIcon(android.R.drawable.stat_sys_download_done)
                .setContentTitle("Trecho salvo na Galeria")
                .setContentText(contentText)
                .setStyle(Notification.BigTextStyle().bigText(contentText))
                .setContentIntent(openPi)
                .setAutoCancel(true)
                .addAction(shareAction)
                .addAction(openAction)
                .build()
            runCatching { nm.notify(4500 + (saved.fileName.hashCode() and 0x0FFF), notif) }
        }

        fun notifyFailed(context: Context, title: String, errorMessage: String) {
            val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            ensureChannels(nm)
            val openIntent = Intent(context, MediaActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_REORDER_TO_FRONT
            }
            val pi = PendingIntent.getActivity(
                context,
                301,
                openIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            val text = "$title: $errorMessage"
            val notif = Notification.Builder(context, CHANNEL_DONE_ID)
                .setSmallIcon(android.R.drawable.stat_notify_error)
                .setContentTitle("Falha ao salvar trecho")
                .setContentText(text)
                .setStyle(Notification.BigTextStyle().bigText(text))
                .setContentIntent(pi)
                .setAutoCancel(true)
                .build()
            runCatching { nm.notify(4599, notif) }
        }

        fun buildProgressNotification(
            context: Context,
            title: String,
            text: String,
            subText: String,
            progressPercent: Int,
            indeterminate: Boolean
        ): Notification {
            val openIntent = Intent(context, MediaActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_REORDER_TO_FRONT
            }
            val contentPi = PendingIntent.getActivity(
                context,
                300,
                openIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            val cancelIntent = Intent(context, MediaClipExportService::class.java).apply {
                action = ACTION_CANCEL
            }
            val cancelPi = PendingIntent.getService(
                context,
                302,
                cancelIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            val cancelAction = Notification.Action.Builder(
                Icon.createWithResource(context, android.R.drawable.ic_menu_close_clear_cancel),
                "Cancelar",
                cancelPi
            ).build()

            val builder = Notification.Builder(context, CHANNEL_PROGRESS_ID)
                .setSmallIcon(android.R.drawable.stat_sys_download)
                .setContentTitle(title)
                .setContentText(text)
                .setContentIntent(contentPi)
                .setOngoing(true)
                .setOnlyAlertOnce(true)
                .setProgress(100, progressPercent.coerceIn(0, 100), indeterminate)
                .addAction(cancelAction)
            if (subText.isNotBlank()) {
                builder.setSubText(subText)
            }
            return builder.build()
        }
    }
}
