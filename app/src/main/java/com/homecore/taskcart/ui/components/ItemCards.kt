package com.homecore.taskcart.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.PhotoCamera
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.homecore.taskcart.data.model.ReimbursementStatus
import com.homecore.taskcart.data.model.TaskCartItem
import com.homecore.taskcart.data.model.TaskCartReimbursement
import com.homecore.taskcart.data.model.TaskCartUser
import com.homecore.taskcart.data.model.formatRelativeDatePtBr
import com.homecore.taskcart.data.model.formatReminderDateTimePtBr
import com.homecore.taskcart.ui.theme.TaskCartTheme

@Composable
private fun ItemCheckbox(
    checked: Boolean,
    label: String,
    onToggle: () -> Unit
) {
    val bg = if (checked) MaterialTheme.colorScheme.primary else Color.Transparent
    val borderColor = if (checked) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline

    Box(
        modifier = Modifier
            .size(24.dp)
            .clip(RoundedCornerShape(4.dp))
            .background(bg)
            .border(2.dp, borderColor, RoundedCornerShape(4.dp))
            .clickable(role = Role.Checkbox, onClick = onToggle)
            .semantics {
                contentDescription = if (checked) {
                    "Desmarcar $label"
                } else {
                    "Marcar $label como concluído"
                }
            },
        contentAlignment = Alignment.Center
    ) {
        if (checked) {
            Icon(
                imageVector = Icons.Outlined.Check,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onPrimary,
                modifier = Modifier.size(16.dp)
            )
        }
    }
}

@Composable
fun ShoppingItemCard(
    item: TaskCartItem,
    usersById: Map<Long, TaskCartUser>,
    onToggle: () -> Unit,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val creator = usersById[item.createdByUserId]
    val assignee = item.assignedToUserId?.let { usersById[it] }
    val reminderDisplay = formatReminderDateTimePtBr(item.reminderAt) ?: item.reminderTime?.takeIf { it.isNotBlank() }
    val subtitleText = buildString {
        val parts = buildList {
            if (item.quantityOrSubtitle.isNotBlank()) add(item.quantityOrSubtitle)
            if (reminderDisplay != null && !item.completed) add(reminderDisplay)
            if (item.quantityOrSubtitle.isBlank() && item.notes.isNotBlank()) add(item.notes)
        }
        if (parts.isEmpty()) {
            append("Supermercado")
        } else {
            append(parts.joinToString(" · "))
        }
        if (item.completed) {
            append(" · ")
            append(formatRelativeDatePtBr(item.completedAt ?: item.updatedAt))
        }
    }

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .alpha(if (item.completed) 0.75f else 1f)
            .clip(MaterialTheme.shapes.medium)
            .clickable(onClick = onClick),
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(
            width = 1.dp,
            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = if (item.completed) 0.3f else 0.4f)
        )
    ) {
        Row(
            modifier = Modifier.padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            ItemCheckbox(
                checked = item.completed,
                label = item.title,
                onToggle = onToggle
            )
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    text = item.title,
                    style = MaterialTheme.typography.titleSmall.copy(
                        textDecoration = if (item.completed) TextDecoration.LineThrough else TextDecoration.None
                    ),
                    color = MaterialTheme.colorScheme.onSurface
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = subtitleText,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier
                            .weight(1f)
                            .padding(end = 8.dp)
                    )
                    AssignmentFlowBadge(creator = creator, assignee = assignee)
                }
            }
        }
    }
}

@Composable
fun TaskItemCard(
    item: TaskCartItem,
    usersById: Map<Long, TaskCartUser>,
    onToggle: () -> Unit,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val creator = usersById[item.createdByUserId]
    val assignee = item.assignedToUserId?.let { usersById[it] }
    val extraColors = TaskCartTheme.extraColors
    val reminderDisplay = formatReminderDateTimePtBr(item.reminderAt) ?: item.reminderTime?.takeIf { it.isNotBlank() }

    val subtitleText = buildString {
        if (item.completed) {
            val detail = item.quantityOrSubtitle.ifBlank { item.notes }
            if (detail.isNotBlank()) {
                append(detail)
                append(" · ")
            }
            append(formatRelativeDatePtBr(item.completedAt ?: item.updatedAt))
        } else {
            val parts = listOfNotNull(
                item.quantityOrSubtitle.takeIf { it.isNotBlank() },
                reminderDisplay,
                item.notes.takeIf { it.isNotBlank() }
            )
            if (parts.isEmpty()) {
                append(if (item.timerMinutes != null) "Timer ativo" else "Tarefa pendente")
            } else {
                append(parts.joinToString(" · "))
            }
        }
    }

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .alpha(if (item.completed) 0.75f else 1f)
            .clip(MaterialTheme.shapes.medium)
            .clickable(onClick = onClick),
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(
            width = 1.dp,
            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = if (item.completed) 0.3f else 0.4f)
        )
    ) {
        Row(
            modifier = Modifier.padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            ItemCheckbox(
                checked = item.completed,
                label = item.title,
                onToggle = onToggle
            )
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = item.title,
                        style = MaterialTheme.typography.titleSmall.copy(
                            textDecoration = if (item.completed) TextDecoration.LineThrough else TextDecoration.None
                        ),
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier
                            .weight(1f)
                            .padding(end = 8.dp)
                    )
                    if (!item.completed) {
                        if (item.urgent) {
                            StatusTagBadge(
                                text = "Urgente",
                                containerColor = MaterialTheme.colorScheme.errorContainer,
                                contentColor = MaterialTheme.colorScheme.onErrorContainer
                            )
                        } else if (item.timerMinutes != null && item.timerMinutes > 0) {
                            StatusTagBadge(
                                text = "${item.timerMinutes} min",
                                containerColor = extraColors.warningContainer,
                                contentColor = extraColors.onWarningContainer
                            )
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = subtitleText,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier
                            .weight(1f)
                            .padding(end = 8.dp)
                    )
                    AssignmentFlowBadge(creator = creator, assignee = assignee)
                }
            }
        }
    }
}

@Composable
fun ReimbursementCard(
    reimbursement: TaskCartReimbursement,
    usersById: Map<Long, TaskCartUser>,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val creator = usersById[reimbursement.createdByUserId]
    val recipient = usersById[reimbursement.recipientUserId]
    val extraColors = TaskCartTheme.extraColors
    val isPaid = reimbursement.status == ReimbursementStatus.PAID

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .alpha(if (isPaid) 0.75f else 1f)
            .clip(MaterialTheme.shapes.medium)
            .clickable(onClick = onClick),
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(
            width = 1.dp,
            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = if (isPaid) 0.3f else 0.4f)
        )
    ) {
        if (!isPaid) {
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = reimbursement.title,
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier
                            .weight(1f)
                            .padding(end = 8.dp)
                    )
                    StatusTagBadge(
                        text = "Processando",
                        containerColor = extraColors.warningContainer,
                        contentColor = extraColors.onWarningContainer
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .padding(end = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.PhotoCamera,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(14.dp)
                        )
                        Text(
                            text = reimbursement.description.ifBlank { "Sem descrição · Comprovante" },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    AssignmentFlowBadge(creator = creator, assignee = recipient)
                }
            }
        } else {
            Row(
                modifier = Modifier.padding(14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .padding(end = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.CheckCircle,
                        contentDescription = null,
                        tint = extraColors.success,
                        modifier = Modifier.size(20.dp)
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = reimbursement.title,
                            style = MaterialTheme.typography.titleSmall.copy(
                                textDecoration = TextDecoration.LineThrough
                            ),
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = reimbursement.description.ifBlank { "Comprovante enviado" },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    AssignmentFlowBadge(creator = creator, assignee = recipient)
                    StatusTagBadge(
                        text = "Pago",
                        containerColor = extraColors.successContainer,
                        contentColor = extraColors.onSuccessContainer
                    )
                }
            }
        }
    }
}

@Composable
fun StatusTagBadge(
    text: String,
    containerColor: Color,
    contentColor: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(8.dp),
        color = containerColor
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            color = contentColor,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
        )
    }
}
