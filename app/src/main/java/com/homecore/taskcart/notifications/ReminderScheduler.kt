package com.homecore.taskcart.notifications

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
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.Data
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.homecore.taskcart.MainActivity
import com.homecore.taskcart.R
import com.homecore.taskcart.data.model.ItemKind
import com.homecore.taskcart.location.SupermarketLocationWorker
import java.util.concurrent.TimeUnit

object ReminderChannels {
    const val CHANNEL_TIMERS = "taskcart_timers"
    const val CHANNEL_DAILY = "taskcart_daily"
    const val CHANNEL_GEOFENCE = "taskcart_geofence"

    fun ensureCreated(context: Context) {
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val channels = listOf(
            NotificationChannel(
                CHANNEL_TIMERS,
                "Lembretes de Tarefas e Compras",
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "Alertas agendados por data e hora para tarefas e compras"
            },
            NotificationChannel(
                CHANNEL_DAILY,
                "Resumo Diário",
                NotificationManager.IMPORTANCE_DEFAULT
            ).apply {
                description = "Resumo matinal dos itens e afazeres pendentes"
            },
            NotificationChannel(
                CHANNEL_GEOFENCE,
                "Proximidade de Supermercado",
                NotificationManager.IMPORTANCE_DEFAULT
            ).apply {
                description = "Avisos da lista de compras perto de supermercados"
            }
        )
        channels.forEach { manager.createNotificationChannel(it) }
    }
}

class TaskTimerWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val itemId = inputData.getLong("item_id", 0L)
        val kindName = inputData.getString("kind") ?: ItemKind.TASK.name
        val title = inputData.getString("title") ?: "Lembrete"
        val subtitle = inputData.getString("subtitle").orEmpty()
            .ifBlank { "Hora do lembrete agendado no TaskCart" }

        val prefix = if (kindName == ItemKind.SHOPPING.name) {
            "Lembrete de Compra"
        } else {
            "Lembrete de Tarefa"
        }

        ReminderChannels.ensureCreated(applicationContext)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(
                applicationContext,
                Manifest.permission.POST_NOTIFICATIONS
            ) != PackageManager.PERMISSION_GRANTED
        ) {
            return Result.success()
        }

        val openIntent = Intent(applicationContext, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pendingIntent = PendingIntent.getActivity(
            applicationContext,
            itemId.toInt(),
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(applicationContext, ReminderChannels.CHANNEL_TIMERS)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle("$prefix: $title")
            .setContentText(subtitle)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setContentIntent(pendingIntent)
            .setAutoCancel(true)
            .build()

        NotificationManagerCompat.from(applicationContext).notify(itemId.toInt(), notification)
        return Result.success()
    }
}

class DailySummaryWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val pendingCount = inputData.getInt("pending_count", 0)
        if (pendingCount <= 0) return Result.success()

        ReminderChannels.ensureCreated(applicationContext)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(
                applicationContext,
                Manifest.permission.POST_NOTIFICATIONS
            ) != PackageManager.PERMISSION_GRANTED
        ) {
            return Result.success()
        }

        val openIntent = Intent(applicationContext, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pendingIntent = PendingIntent.getActivity(
            applicationContext,
            9001,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(applicationContext, ReminderChannels.CHANNEL_DAILY)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle("Resumo do TaskCart")
            .setContentText("$pendingCount itens pendentes e afazeres para hoje")
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setContentIntent(pendingIntent)
            .setAutoCancel(true)
            .build()

        NotificationManagerCompat.from(applicationContext).notify(9001, notification)
        return Result.success()
    }
}

interface ReminderScheduler {
    fun scheduleItemReminder(
        itemId: Long,
        kind: ItemKind,
        title: String,
        subtitle: String,
        triggerAtMillis: Long
    )

    fun cancelItemReminder(itemId: Long)
    fun syncDailySummary(enabled: Boolean, pendingCount: Int)
    fun syncBackgroundLocation(enabled: Boolean, radiusMeters: Int)
}

class WorkManagerReminderScheduler(private val context: Context) : ReminderScheduler {

    override fun scheduleItemReminder(
        itemId: Long,
        kind: ItemKind,
        title: String,
        subtitle: String,
        triggerAtMillis: Long
    ) {
        val delayMs = triggerAtMillis - System.currentTimeMillis()
        if (delayMs <= 0L) {
            cancelItemReminder(itemId)
            return
        }
        ReminderChannels.ensureCreated(context)
        val input = Data.Builder()
            .putLong("item_id", itemId)
            .putString("kind", kind.name)
            .putString("title", title)
            .putString("subtitle", subtitle)
            .build()
        val req = OneTimeWorkRequestBuilder<TaskTimerWorker>()
            .setInitialDelay(delayMs, TimeUnit.MILLISECONDS)
            .setInputData(input)
            .addTag("item_reminder_$itemId")
            .build()
        WorkManager.getInstance(context)
            .enqueueUniqueWork("item_reminder_$itemId", ExistingWorkPolicy.REPLACE, req)
    }

    override fun cancelItemReminder(itemId: Long) {
        val wm = WorkManager.getInstance(context)
        wm.cancelUniqueWork("item_reminder_$itemId")
        wm.cancelUniqueWork("task_timer_$itemId")
    }

    override fun syncDailySummary(enabled: Boolean, pendingCount: Int) {
        val wm = WorkManager.getInstance(context)
        if (!enabled) {
            wm.cancelUniqueWork("taskcart_daily_summary")
            return
        }
        ReminderChannels.ensureCreated(context)
        val input = Data.Builder().putInt("pending_count", pendingCount).build()
        val req = PeriodicWorkRequestBuilder<DailySummaryWorker>(24, TimeUnit.HOURS)
            .setInitialDelay(12, TimeUnit.HOURS)
            .setInputData(input)
            .build()
        wm.enqueueUniquePeriodicWork(
            "taskcart_daily_summary",
            ExistingPeriodicWorkPolicy.UPDATE,
            req
        )
    }

    override fun syncBackgroundLocation(enabled: Boolean, radiusMeters: Int) {
        val wm = WorkManager.getInstance(context)
        if (!enabled) {
            wm.cancelUniqueWork("taskcart_supermarket_location")
            return
        }
        ReminderChannels.ensureCreated(context)
        val constraints = Constraints.Builder()
            .setRequiredNetworkType(NetworkType.CONNECTED)
            .build()
        val input = Data.Builder().putInt("radius_meters", radiusMeters).build()
        val req = PeriodicWorkRequestBuilder<SupermarketLocationWorker>(15, TimeUnit.MINUTES)
            .setConstraints(constraints)
            .setInputData(input)
            .build()
        wm.enqueueUniquePeriodicWork(
            "taskcart_supermarket_location",
            ExistingPeriodicWorkPolicy.UPDATE,
            req
        )
    }
}
