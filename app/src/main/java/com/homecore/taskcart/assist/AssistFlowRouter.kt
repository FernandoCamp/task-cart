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
import com.homecore.taskcart.MainActivity
import com.homecore.taskcart.R
import com.homecore.taskcart.data.local.SessionPreferences
import com.homecore.taskcart.data.model.AssistIngestRequest
import com.homecore.taskcart.data.model.ItemKind
import com.homecore.taskcart.data.model.TaskCartItem
import com.homecore.taskcart.data.model.computeReminderDelayMillis
import com.homecore.taskcart.data.model.parseIsoInstant
import com.homecore.taskcart.data.remote.TaskCartApiClient
import com.homecore.taskcart.notifications.ReminderChannels
import com.homecore.taskcart.notifications.WorkManagerReminderScheduler
import java.util.TimeZone

data class CapturedReceiptImage(
    val filename: String,
    val mime: String,
    val base64: String
)

object AssistFlowRouter {

    const val EXTRA_ASSIST_ACTION = "assist_action"
    const val ACTION_OPEN_REIMBURSEMENT = "open_reimbursement"
    const val EXTRA_ASSIST_EVIDENCE = "assist_evidence"
    const val EXTRA_ASSIST_MISSING_FIELDS = "assist_missing_fields"

    private const val ASSIST_NOTIFICATION_ID = 77401

    suspend fun route(
        context: Context,
        result: LocalIntentResult,
        overlayController: CaptureOverlayController,
        capturedReceipt: CapturedReceiptImage? = null
    ) {
        if (result.evidencia.isBlank() ||
            (result.intent == AssistIntent.INDEFINIDO && LocalIntentClassifier.isNonActionableNoise(result.evidencia))
        ) {
            overlayController.showStatusBanner("Nenhuma ação encontrada para ser feita.")
            return
        }

        if (result.intent == AssistIntent.REEMBOLSO && capturedReceipt == null) {
            val missing = result.camposFaltantes.ifEmpty { listOf("comprovante") }
            overlayController.showStatusBanner(
                "Reembolso detectado. Faltam: ${missing.joinToString(", ")}. Abrindo captura..."
            )
            openReimbursementCapture(context, result.evidencia, missing)
            return
        }

        val prefs = SessionPreferences(context)
        val session = prefs.getSnapshot()
        val token = session.token
        if (token.isNullOrBlank()) {
            overlayController.showStatusBanner("Faça login no TaskCart para salvar capturas.")
            openAppMain(context)
            return
        }

        val isReceiptUpload = result.intent == AssistIntent.REEMBOLSO && capturedReceipt != null
        val progressMsg = when {
            isReceiptUpload -> "Salvando recibo de reembolso no N100..."
            result.intent == AssistIntent.CONCLUIR -> "Buscando ações pendentes para concluir no N100..."
            result.intent == AssistIntent.INDEFINIDO -> "Analisando captura no N100..."
            else -> "Processando ${result.intent.wireValue} no N100..."
        }
        overlayController.showStatusBanner(
            progressMsg,
            autoDismissMs = if (isReceiptUpload) 20_000L else 15_000L
        )

        val tzOffsetMinutes = TimeZone.getDefault().getOffset(System.currentTimeMillis()) / 60_000
        val api = TaskCartApiClient()
        runCatching {
            api.ingestAssistCapture(
                baseUrl = session.serverUrl,
                token = token,
                payload = AssistIngestRequest(
                    intent = result.intent.wireValue,
                    evidencia = result.evidencia,
                    rawText = result.rawCleanText.takeIf { it.isNotBlank() },
                    defaultHour = session.assistDefaultHour,
                    timezoneOffsetMinutes = tzOffsetMinutes,
                    autoCreate = true,
                    receiptFilename = capturedReceipt?.filename,
                    receiptMime = capturedReceipt?.mime,
                    receiptBase64 = capturedReceipt?.base64
                )
            )
        }.onSuccess { response ->
            if (isReceiptUpload) {
                val createdReimb = response.createdReimbursement
                if (createdReimb != null) {
                    val recipientLabel = response.recipientName?.takeIf { it.isNotBlank() }
                    val amountPart = response.extracted.valor
                        ?.takeIf { it.isNotBlank() }
                        ?.let { " • $it" }
                        .orEmpty()
                    val prefix = if (recipientLabel != null) {
                        "Reembolso salvo ($recipientLabel)"
                    } else {
                        "Reembolso salvo"
                    }
                    val msg = "$prefix: ${createdReimb.title}$amountPart"
                    overlayController.showStatusBanner(msg, autoDismissMs = 3800L)
                    postAssistNotification(context, prefix, "${createdReimb.title}$amountPart")
                } else if (response.needsMoreInfo) {
                    val missing = response.missingFields.ifEmpty {
                        result.camposFaltantes.ifEmpty { listOf("comprovante") }
                    }
                    overlayController.showStatusBanner(
                        "Faltam dados do reembolso: ${missing.joinToString(", ")}. Abrindo captura..."
                    )
                    openReimbursementCapture(context, result.evidencia, missing)
                } else {
                    overlayController.showStatusBanner(
                        "Nenhuma ação encontrada para ser feita.",
                        autoDismissMs = 3200L
                    )
                }
                return@onSuccess
            }

            val resolved = response.resolvedItems
            if (resolved.isNotEmpty()) {
                val scheduler = WorkManagerReminderScheduler(context)
                resolved.forEach { scheduler.cancelItemReminder(it.id) }
                val titles = resolved.joinToString(", ") { it.title }
                val msg = if (resolved.size == 1) {
                    "Concluído: $titles"
                } else {
                    "${resolved.size} ações concluídas: $titles"
                }
                overlayController.showStatusBanner(msg, autoDismissMs = 3400L)
                postAssistNotification(context, "Ação resolvida no TaskCart", msg)
                return@onSuccess
            }

            if (response.intent == "concluir") {
                overlayController.showStatusBanner(
                    "Nenhuma ação pendente correspondente encontrada.",
                    autoDismissMs = 3200L
                )
                return@onSuccess
            }

            if (response.intent == "indefinido" ||
                (!response.ok &&
                    response.createdItem == null &&
                    response.createdItems.isEmpty() &&
                    response.updatedItem == null &&
                    response.updatedItems.isEmpty() &&
                    response.duplicateItem == null &&
                    response.duplicateItems.isEmpty())
            ) {
                overlayController.showStatusBanner(
                    "Nenhuma ação encontrada para ser feita.",
                    autoDismissMs = 3200L
                )
            } else {
                val allCreated = response.createdItems.ifEmpty { listOfNotNull(response.createdItem) }
                val allUpdated = response.updatedItems.ifEmpty { listOfNotNull(response.updatedItem) }
                val allDuplicates = response.duplicateItems.ifEmpty { listOfNotNull(response.duplicateItem) }

                if (session.settings.taskTimerAlertsEnabled) {
                    val scheduler = WorkManagerReminderScheduler(context)
                    (allCreated + allUpdated).forEach { item ->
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

                val formatted = formatBatchResultMessage(
                    created = allCreated,
                    updated = allUpdated,
                    duplicates = allDuplicates,
                    assignedToName = response.assignedToName
                )
                if (formatted != null) {
                    val (bannerMsg, notifTitle, notifBody) = formatted
                    val totalItems = allCreated.size + allUpdated.size + allDuplicates.size
                    overlayController.showStatusBanner(
                        bannerMsg,
                        autoDismissMs = if (totalItems > 1) 4500L else 3200L
                    )
                    if (notifTitle != null && notifBody != null) {
                        postAssistNotification(context, notifTitle, notifBody)
                    }
                } else {
                    overlayController.showStatusBanner("Nenhuma ação encontrada para ser feita.")
                }
            }
        }.onFailure { err ->
            val msg = err.message ?: "Falha de conexão com o servidor"
            val prefix = if (isReceiptUpload) "Erro ao enviar recibo para N100" else "Erro ao enviar para N100"
            overlayController.showStatusBanner("$prefix: $msg", autoDismissMs = 3500L)
        }
    }

    private fun openReimbursementCapture(
        context: Context,
        evidence: String,
        missingFields: List<String>
    ) {
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
            putExtra(EXTRA_ASSIST_ACTION, ACTION_OPEN_REIMBURSEMENT)
            putExtra(EXTRA_ASSIST_EVIDENCE, evidence)
            putStringArrayListExtra(EXTRA_ASSIST_MISSING_FIELDS, ArrayList(missingFields))
        }
        runCatching { context.startActivity(intent) }
        postAssistNotification(
            context,
            "Reembolso pendente no TaskCart",
            "Faltam: ${missingFields.joinToString(", ")}. Toque para anexar o comprovante.",
            intent
        )
    }

    private fun openAppMain(context: Context) {
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        runCatching { context.startActivity(intent) }
    }

    private fun postAssistNotification(
        context: Context,
        title: String,
        body: String,
        customIntent: Intent? = null
    ) {
        ReminderChannels.ensureCreated(context)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) != PackageManager.PERMISSION_GRANTED
        ) {
            return
        }

        val tapIntent = customIntent ?: Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pendingIntent = PendingIntent.getActivity(
            context,
            ASSIST_NOTIFICATION_ID,
            tapIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(context, ReminderChannels.CHANNEL_TIMERS)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setContentIntent(pendingIntent)
            .setAutoCancel(true)
            .build()

        NotificationManagerCompat.from(context).notify(ASSIST_NOTIFICATION_ID, notification)
    }

    internal data class BatchBannerDisplay(
        val bannerMessage: String,
        val notificationTitle: String?,
        val notificationBody: String?
    )

    internal fun formatBatchResultMessage(
        created: List<TaskCartItem>,
        updated: List<TaskCartItem>,
        duplicates: List<TaskCartItem>,
        assignedToName: String?
    ): BatchBannerDisplay? {
        val total = created.size + updated.size + duplicates.size
        if (total == 0) return null

        if (total == 1) {
            val savedOrUpdated = updated.firstOrNull() ?: created.firstOrNull()
            if (savedOrUpdated != null) {
                val isUpdate = updated.isNotEmpty()
                val targetLabel = if (savedOrUpdated.kind == ItemKind.SHOPPING) "Compras" else "Tarefas"
                val assigneePart = assignedToName
                    ?.takeIf { it.isNotBlank() }
                    ?.let { " ($it)" }
                    .orEmpty()
                val timePart = savedOrUpdated.reminderTime?.let { " • $it" }.orEmpty()
                val actionVerb = if (isUpdate) "Atualizado em" else "Salvo em"
                val title = "$actionVerb $targetLabel$assigneePart"
                val body = "${savedOrUpdated.title}$timePart"
                return BatchBannerDisplay(
                    bannerMessage = "$title: $body",
                    notificationTitle = title,
                    notificationBody = body
                )
            }
            val dup = duplicates.first()
            val targetLabel = if (dup.kind == ItemKind.SHOPPING) "Compras" else "Tarefas"
            return BatchBannerDisplay(
                bannerMessage = "Já existe em $targetLabel: ${dup.title}",
                notificationTitle = null,
                notificationBody = null
            )
        }

        fun previewTitles(items: List<TaskCartItem>): String {
            val head = items.take(3).joinToString(", ") { it.title }
            val extra = items.size - 3
            return if (extra > 0) "$head +$extra" else head
        }

        val primaryParts = mutableListOf<String>()
        val extraParts = mutableListOf<String>()

        if (created.isNotEmpty()) {
            val shoppingCount = created.count { it.kind == ItemKind.SHOPPING }
            val taskCount = created.count { it.kind == ItemKind.TASK }
            val label = when {
                shoppingCount > 0 && taskCount > 0 ->
                    "${created.size} itens salvos (${countLabel(shoppingCount, "compra", "compras")}, ${countLabel(taskCount, "tarefa", "tarefas")})"
                shoppingCount > 0 ->
                    if (shoppingCount == 1) "1 compra salva" else "$shoppingCount compras salvas"
                else ->
                    if (taskCount == 1) "1 tarefa salva" else "$taskCount tarefas salvas"
            }
            primaryParts.add("$label: ${previewTitles(created)}")
        }

        if (updated.isNotEmpty()) {
            val label = if (updated.size == 1) "1 atualizado" else "${updated.size} atualizados"
            if (created.isEmpty()) {
                primaryParts.add("$label: ${previewTitles(updated)}")
            } else {
                extraParts.add(label)
            }
        }

        if (duplicates.isNotEmpty()) {
            val label = if (duplicates.size == 1) "1 já existia" else "${duplicates.size} já existiam"
            if (created.isEmpty() && updated.isEmpty()) {
                primaryParts.add("$label: ${previewTitles(duplicates)}")
            } else {
                extraParts.add(label)
            }
        }

        val bannerMessage = (primaryParts + extraParts).joinToString(" • ")

        val actionItems = created + updated
        val (notifTitle, notifBody) = if (actionItems.isNotEmpty()) {
            val shoppingTotal = actionItems.count { it.kind == ItemKind.SHOPPING }
            val taskTotal = actionItems.count { it.kind == ItemKind.TASK }
            val title = when {
                shoppingTotal > 0 && taskTotal > 0 -> "${actionItems.size} itens processados no TaskCart"
                shoppingTotal > 0 -> if (shoppingTotal == 1) "1 compra processada" else "$shoppingTotal compras processadas"
                else -> if (taskTotal == 1) "1 tarefa processada" else "$taskTotal tarefas processadas"
            }
            val bodyLines = actionItems.joinToString("\n") { "• ${it.title}" }
            title to bodyLines
        } else {
            null to null
        }

        return BatchBannerDisplay(
            bannerMessage = bannerMessage,
            notificationTitle = notifTitle,
            notificationBody = notifBody
        )
    }

    private fun countLabel(count: Int, singular: String, plural: String): String =
        if (count == 1) "1 $singular" else "$count $plural"
}
