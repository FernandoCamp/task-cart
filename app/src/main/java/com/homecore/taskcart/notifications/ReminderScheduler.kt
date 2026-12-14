package com.homecore.taskcart.notifications

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.work.CoroutineWorker
import androidx.work.Data
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.homecore.taskcart.R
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
                "Timers de Tarefas",
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "Alertas quando o prazo de uma tarefa estiver acabando"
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
        val title = inputData.getString("title") ?: "Tarefa pendente"
        val subtitle = inputData.getString("subtitle").orEmpty().ifBlank { "Prazo do timer atingido" }

        ReminderChannels.ensureCreated(applicationContext)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(
                applicationContext,
                Manifest.permission.POST_NOTIFICATIONS
            ) != PackageManager.PERMISSION_GRANTED
        ) {
            return Result.success()
        }

        val notification = NotificationCompat.Builder(applicationContext, ReminderChannels.CHANNEL_TIMERS)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle(title)
            .setContentText(subtitle)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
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

        val notification = NotificationCompat.Builder(applicationContext, ReminderChannels.CHANNEL_DAILY)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle("Resumo do TaskCart")
            .setContentText("$pendingCount itens pendentes e afazeres para hoje")
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setAutoCancel(true)
            .build()

        NotificationManagerCompat.from(applicationContext).notify(9001, notification)
        return Result.success()
    }
}

interface ReminderScheduler {
    fun scheduleTaskTimer(itemId: Long, title: String, subtitle: String, delayMinutes: Int)
    fun cancelTaskTimer(itemId: Long)
    fun syncDailySummary(enabled: Boolean, pendingCount: Int)
}

class WorkManagerReminderScheduler(private val context: Context) : ReminderScheduler {

    override fun scheduleTaskTimer(itemId: Long, title: String, subtitle: String, delayMinutes: Int) {
        if (delayMinutes <= 0) return
        ReminderChannels.ensureCreated(context)
        val input = Data.Builder()
            .putLong("item_id", itemId)
            .putString("title", title)
            .putString("subtitle", subtitle)
            .build()
        val req = OneTimeWorkRequestBuilder<TaskTimerWorker>()
            .setInitialDelay(delayMinutes.toLong(), TimeUnit.MINUTES)
            .setInputData(input)
            .addTag("task_timer_$itemId")
            .build()
        WorkManager.getInstance(context)
            .enqueueUniqueWork("task_timer_$itemId", ExistingWorkPolicy.REPLACE, req)
    }

    override fun cancelTaskTimer(itemId: Long) {
        WorkManager.getInstance(context).cancelUniqueWork("task_timer_$itemId")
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
}
