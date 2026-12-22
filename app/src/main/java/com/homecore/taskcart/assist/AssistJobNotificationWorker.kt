package com.homecore.taskcart.assist

import android.Manifest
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
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.homecore.taskcart.MainActivity
import com.homecore.taskcart.R
import com.homecore.taskcart.data.local.SessionPreferences
import com.homecore.taskcart.data.model.AssistStreamResult
import com.homecore.taskcart.data.model.TaskCartStreamCategory
import com.homecore.taskcart.data.model.computeReminderDelayMillis
import com.homecore.taskcart.data.model.parseIsoInstant
import com.homecore.taskcart.data.remote.TaskCartApiClient
import com.homecore.taskcart.data.remote.UnauthorizedException
import com.homecore.taskcart.notifications.ReminderChannels
import com.homecore.taskcart.notifications.WorkManagerReminderScheduler
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.withTimeoutOrNull
import java.io.IOException
import java.util.concurrent.ConcurrentHashMap

data class FormattedAssistOutcome(
    val bannerMessage: String,
    val notificationTitle: String,
    val notificationBody: String
)

object AssistResultFormatter {
    fun format(result: AssistStreamResult): FormattedAssistOutcome {
        if (result.status == "empty_audio") {
            return FormattedAssistOutcome(
                bannerMessage = "Não entendi o áudio. Tente falar novamente.",
                notificationTitle = "Áudio não entendido",
                notificationBody = "Tente falar novamente."
            )
        }
        if (result.status == "error") {
            val detail = result.error?.takeIf { it.isNotBlank() } ?: "falha no servidor"
            return FormattedAssistOutcome(
                bannerMessage = "Erro ao processar áudio: $detail",
                notificationTitle = "Erro ao processar voz",
                notificationBody = detail.replaceFirstChar { it.uppercaseChar() }
            )
        }
        if (result.resolvedItems.isNotEmpty()) {
            val titles = result.resolvedItems.joinToString(", ") { it.title }
            val msg = if (result.resolvedItems.size == 1) {
                "Concluído: $titles"
            } else {
                "${result.resolvedItems.size} ações concluídas: $titles"
            }
            return FormattedAssistOutcome(
                bannerMessage = msg,
                notificationTitle = "Ação resolvida no TaskCart",
                notificationBody = result.resolvedItems.joinToString("\n") { "• ${it.title}" }
            )
        }
        val batch = AssistFlowRouter.formatBatchResultMessage(
            created = result.createdItems,
            updated = result.updatedItems,
            duplicates = result.duplicateItems,
            assignedToName = result.assignedToName
        )
        if (batch != null) {
            return FormattedAssistOutcome(
                bannerMessage = batch.bannerMessage,
                notificationTitle = batch.notificationTitle ?: "TaskCart",
                notificationBody = batch.notificationBody ?: batch.bannerMessage
            )
        }
        val transcript = result.transcript?.trim().orEmpty()
        val msg = if (transcript.isNotEmpty()) {
            val preview = if (transcript.length > 42) transcript.take(42) + "…" else transcript
            "Nenhuma ação encontrada em: \"$preview\""
        } else {
            "Nenhuma ação encontrada no áudio."
        }
        return FormattedAssistOutcome(
            bannerMessage = msg,
            notificationTitle = "Comando de voz",
            notificationBody = msg
        )
    }
}

object AssistJobTracker {
    private const val RETENTION_MS = 10 * 60 * 1000L
    const val KEY_JOB_ID = "assist_job_id"

    private val deliveredJobs = ConcurrentHashMap<String, Long>()

    fun markDelivered(jobId: String): Boolean {
        val now = System.currentTimeMillis()
        pruneExpired(now)
        return deliveredJobs.putIfAbsent(jobId, now) == null
    }

    fun isDelivered(jobId: String): Boolean {
        val now = System.currentTimeMillis()
        pruneExpired(now)
        return deliveredJobs.containsKey(jobId)
    }

    fun enqueueJobWatcher(context: Context, jobId: String) {
        if (jobId.isBlank()) return
        val request = OneTimeWorkRequestBuilder<AssistJobNotificationWorker>()
            .setConstraints(
                Constraints.Builder()
                    .setRequiredNetworkType(NetworkType.CONNECTED)
                    .build()
            )
            .setInputData(workDataOf(KEY_JOB_ID to jobId))
            .build()
        WorkManager.getInstance(context).enqueueUniqueWork(
            uniqueWorkName(jobId),
            ExistingWorkPolicy.REPLACE,
            request
        )
    }

    fun cancelJobWatcher(context: Context, jobId: String) {
        if (jobId.isBlank()) return
        WorkManager.getInstance(context).cancelUniqueWork(uniqueWorkName(jobId))
    }

    private fun uniqueWorkName(jobId: String): String = "assist_job_$jobId"

    private fun pruneExpired(nowMs: Long) {
        deliveredJobs.entries.removeIf { (_, ts) -> nowMs - ts > RETENTION_MS }
    }
}

class AssistJobNotificationWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val jobId = inputData.getString(AssistJobTracker.KEY_JOB_ID)?.trim().orEmpty()
        if (jobId.isEmpty() || AssistJobTracker.isDelivered(jobId)) {
            return Result.success()
        }

        val session = SessionPreferences(applicationContext).getSnapshot()
        val token = session.token
        if (token.isNullOrBlank()) {
            return Result.success()
        }

        return try {
            val event = withTimeoutOrNull(STREAM_WAIT_TIMEOUT_MS) {
                TaskCartApiClient()
                    .streamCategory(
                        baseUrl = session.serverUrl,
                        token = token,
                        category = TaskCartStreamCategory.SHOPPING,
                        jobId = jobId
                    )
                    .firstOrNull { it.assistResult?.jobId == jobId }
            }
            val assistResult = event?.assistResult ?: return Result.success()
            if (!AssistJobTracker.markDelivered(jobId)) {
                return Result.success()
            }

            syncReminders(session.settings.taskTimerAlertsEnabled, assistResult)
            val outcome = AssistResultFormatter.format(assistResult)
            postNotification(jobId, outcome.notificationTitle, outcome.notificationBody)
            Result.success()
        } catch (_: UnauthorizedException) {
            Result.success()
        } catch (_: IOException) {
            if (runAttemptCount < MAX_RETRIES) Result.retry() else Result.success()
        }
    }

    private fun syncReminders(alertsEnabled: Boolean, result: AssistStreamResult) {
        val scheduler = WorkManagerReminderScheduler(applicationContext)
        result.resolvedItems.forEach { scheduler.cancelItemReminder(it.id) }
        if (!alertsEnabled) return
        (result.createdItems + result.updatedItems).forEach { item ->
            val reminderIso = item.reminderAt ?: return@forEach
            val triggerInstant = parseIsoInstant(reminderIso) ?: return@forEach
            if (computeReminderDelayMillis(reminderIso) != null) {
                scheduler.scheduleItemReminder(
                    itemId = item.id,
                    kind = item.kind,
                    title = item.title,
                    subtitle = item.quantityOrSubtitle.ifBlank { item.notes },
                    triggerAtMillis = triggerInstant.toEpochMilli()
                )
            }
        }
    }

    private fun postNotification(jobId: String, title: String, body: String) {
        ReminderChannels.ensureCreated(applicationContext)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(
                applicationContext,
                Manifest.permission.POST_NOTIFICATIONS
            ) != PackageManager.PERMISSION_GRANTED
        ) {
            return
        }

        val tapIntent = Intent(applicationContext, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val notificationId = NOTIFICATION_ID_BASE + (jobId.hashCode() and 0x0FFF)
        val pendingIntent = PendingIntent.getActivity(
            applicationContext,
            notificationId,
            tapIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(applicationContext, ReminderChannels.CHANNEL_TIMERS)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setContentIntent(pendingIntent)
            .setAutoCancel(true)
            .build()

        NotificationManagerCompat.from(applicationContext).notify(notificationId, notification)
    }

    private companion object {
        private const val STREAM_WAIT_TIMEOUT_MS = 240_000L
        private const val MAX_RETRIES = 2
        private const val NOTIFICATION_ID_BASE = 77500
    }
}
