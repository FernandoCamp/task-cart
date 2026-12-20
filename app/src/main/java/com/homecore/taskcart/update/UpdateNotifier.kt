package com.homecore.taskcart.update

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.homecore.taskcart.MainActivity
import com.homecore.taskcart.R

internal object UpdateNotifier {
    const val CHANNEL_UPDATES = "taskcart_updates"
    private const val NOTIFICATION_ID_UPDATE_READY = 9401

    fun ensureChannel(context: Context) {
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val channel = NotificationChannel(
            CHANNEL_UPDATES,
            "Atualizações do App",
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = "Notificações quando uma nova versão do TaskCart está pronta para instalar"
        }
        manager.createNotificationChannel(channel)
    }

    fun showUpdateReadyNotification(context: Context, update: ReadyUpdate) {
        ensureChannel(context)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) != PackageManager.PERMISSION_GRANTED
        ) {
            return
        }

        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
            putExtra(UpdateManager.EXTRA_INSTALL_READY_UPDATE, true)
            putExtra(UpdateManager.EXTRA_READY_VERSION_CODE, update.versionCode)
        }
        val pendingIntent = PendingIntent.getActivity(
            context,
            NOTIFICATION_ID_UPDATE_READY,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(context, CHANNEL_UPDATES)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle("Atualização pronta — toque para instalar")
            .setContentText("TaskCart ${update.versionName} já foi baixado e validado.")
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setContentIntent(pendingIntent)
            .setAutoCancel(true)
            .build()

        NotificationManagerCompat.from(context).notify(NOTIFICATION_ID_UPDATE_READY, notification)
    }

    fun cancelUpdateReadyNotification(context: Context) {
        NotificationManagerCompat.from(context).cancel(NOTIFICATION_ID_UPDATE_READY)
    }
}
