package com.homecore.taskcart.data.model

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit

@Serializable
enum class ItemKind {
    @SerialName("shopping")
    SHOPPING,

    @SerialName("task")
    TASK
}

@Serializable
enum class ReimbursementStatus {
    @SerialName("processing")
    PROCESSING,

    @SerialName("paid")
    PAID
}

enum class RecordType {
    SHOPPING,
    TASK,
    REIMBURSEMENT
}

@Serializable
data class TaskCartUser(
    val id: Long,
    val email: String,
    val displayName: String,
    val initial: String,
    val role: String
)

@Serializable
data class TaskCartLoginRequest(
    val email: String,
    val password: String
)

@Serializable
data class TaskCartExchangeRequest(
    val code: String,
    val codeVerifier: String,
    val redirectUri: String
)

@Serializable
data class TaskCartLoginResponse(
    val ok: Boolean,
    val token: String,
    val user: TaskCartUser
)

@Serializable
data class TaskCartUsersResponse(
    val currentUserId: Long,
    val users: List<TaskCartUser>
)

@Serializable
data class TaskCartItem(
    val id: Long,
    val kind: ItemKind,
    val title: String,
    val quantityOrSubtitle: String = "",
    val notes: String = "",
    val urgent: Boolean = false,
    val alertAtSupermarket: Boolean = false,
    val reminderTime: String? = null,
    val reminderAt: String? = null,
    val timerMinutes: Int? = null,
    val completed: Boolean = false,
    val completedAt: String? = null,
    val createdByUserId: Long,
    val assignedToUserId: Long? = null,
    val createdAt: String,
    val updatedAt: String
)

@Serializable
data class TaskCartItemsResponse(
    val items: List<TaskCartItem>,
    val serverTime: String
)

@Serializable
data class TaskCartItemResponse(
    val item: TaskCartItem
)

@Serializable
data class CreateItemRequest(
    val kind: ItemKind,
    val title: String,
    val quantityOrSubtitle: String = "",
    val notes: String = "",
    val urgent: Boolean = false,
    val alertAtSupermarket: Boolean = false,
    val reminderTime: String? = null,
    val reminderAt: String? = null,
    val timerMinutes: Int? = null,
    val assignedToUserId: Long? = null
)

@Serializable
data class UpdateItemRequest(
    val title: String,
    val quantityOrSubtitle: String = "",
    val notes: String = "",
    val urgent: Boolean = false,
    val alertAtSupermarket: Boolean = false,
    val reminderTime: String? = null,
    val reminderAt: String? = null,
    val timerMinutes: Int? = null,
    val assignedToUserId: Long? = null
)

@Serializable
data class TaskCartReimbursement(
    val id: Long,
    val title: String,
    val description: String = "",
    val notes: String = "",
    val status: ReimbursementStatus = ReimbursementStatus.PROCESSING,
    val receiptFilename: String = "comprovante_nota.jpg",
    val receiptMime: String = "image/jpeg",
    val hasReceipt: Boolean = true,
    val createdByUserId: Long,
    val recipientUserId: Long,
    val createdAt: String,
    val updatedAt: String
)

@Serializable
data class TaskCartReimbursementsResponse(
    val reimbursements: List<TaskCartReimbursement>,
    val serverTime: String
)

@Serializable
data class TaskCartReimbursementResponse(
    val reimbursement: TaskCartReimbursement
)

@Serializable
data class CreateReimbursementRequest(
    val description: String? = null,
    val notes: String? = null,
    val recipientUserId: Long,
    val receiptFilename: String,
    val receiptMime: String? = null,
    val receiptBase64: String
)

@Serializable
data class UpdateReimbursementStatusRequest(
    val status: ReimbursementStatus
)

@Serializable
data class TaskCartSettings(
    val backgroundGeofenceEnabled: Boolean = true,
    val taskTimerAlertsEnabled: Boolean = true,
    val supermarketRadiusMeters: Int = 250,
    val dailyPushEnabled: Boolean = true
)

@Serializable
data class TaskCartSettingsResponse(
    val settings: TaskCartSettings
)

@Serializable
data class ApiErrorResponse(
    val error: String = ""
)

fun parseIsoInstant(isoTimestamp: String?): Instant? {
    if (isoTimestamp.isNullOrBlank()) return null
    return runCatching { Instant.parse(isoTimestamp.trim()) }.getOrNull()
}

fun formatRelativeDatePtBr(
    isoTimestamp: String?,
    nowMillis: Long = System.currentTimeMillis(),
    zoneId: ZoneId = ZoneId.systemDefault()
): String {
    val instant = parseIsoInstant(isoTimestamp) ?: return "Hoje"
    val targetDate: LocalDate = instant.atZone(zoneId).toLocalDate()
    val todayDate: LocalDate = Instant.ofEpochMilli(nowMillis).atZone(zoneId).toLocalDate()
    val daysDiff = ChronoUnit.DAYS.between(targetDate, todayDate).coerceAtLeast(0L)
    return when (daysDiff) {
        0L -> "Hoje"
        1L -> "Ontem"
        else -> "Há $daysDiff dias"
    }
}

fun isWithinLastDays(
    isoTimestamp: String?,
    days: Long = 3L,
    nowMillis: Long = System.currentTimeMillis()
): Boolean {
    val instant = parseIsoInstant(isoTimestamp) ?: return true
    val age = Duration.between(instant, Instant.ofEpochMilli(nowMillis))
    return age.toDays() <= days
}

private val REMINDER_DISPLAY_FORMATTER: DateTimeFormatter =
    DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm")

fun formatReminderDateTimePtBr(
    isoTimestamp: String?,
    zoneId: ZoneId = ZoneId.systemDefault()
): String? {
    val instant = parseIsoInstant(isoTimestamp) ?: return null
    return instant.atZone(zoneId).format(REMINDER_DISPLAY_FORMATTER)
}

fun computeReminderDelayMillis(
    isoTimestamp: String?,
    nowMillis: Long = System.currentTimeMillis()
): Long? {
    val instant = parseIsoInstant(isoTimestamp) ?: return null
    val delay = instant.toEpochMilli() - nowMillis
    return if (delay > 0L) delay else null
}
