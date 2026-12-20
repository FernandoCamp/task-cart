package com.homecore.taskcart.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Storefront
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import com.homecore.taskcart.data.model.ItemKind
import com.homecore.taskcart.data.model.TaskCartItem
import com.homecore.taskcart.ui.TaskCartUiState
import com.homecore.taskcart.ui.components.AssigneeSelector
import com.homecore.taskcart.ui.components.MAX_ITEM_TITLE_LENGTH
import com.homecore.taskcart.ui.components.QuantityOrSubtitleField
import com.homecore.taskcart.ui.components.ReminderDateTimeField
import com.homecore.taskcart.ui.components.TaskCartContextualTopBar
import com.homecore.taskcart.ui.components.TimerMinutesField
import com.homecore.taskcart.ui.components.capitalizeFirstChar
import com.homecore.taskcart.ui.components.isTimerMinutesInputValid
import com.homecore.taskcart.ui.components.parseTimerMinutesInput

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EditItemBottomSheet(
    item: TaskCartItem,
    uiState: TaskCartUiState,
    onDismiss: () -> Unit,
    onSave: (
        id: Long,
        title: String,
        quantityOrSubtitle: String,
        notes: String,
        urgent: Boolean,
        alertAtSupermarket: Boolean,
        reminderTime: String?,
        reminderAt: String?,
        timerMinutes: Int?,
        assignedToUserId: Long?
    ) -> Unit,
    onDelete: (Long) -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val isShopping = item.kind == ItemKind.SHOPPING
    val headerTitle = if (isShopping) "Editar Item" else "Editar Tarefa"
    val headerSubtitle = if (isShopping) {
        "${uiState.pendingShoppingCount} itens pendentes"
    } else {
        "${uiState.pendingTasksCount} tarefas pendentes"
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surfaceContainer,
        contentColor = MaterialTheme.colorScheme.onSurface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .imePadding()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp, vertical = 8.dp)
                .padding(bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(20.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = headerTitle,
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = headerSubtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            EditItemFormContent(
                item = item,
                uiState = uiState,
                onSave = onSave,
                onDelete = onDelete
            )
        }
    }
}

@Composable
fun EditItemScreen(
    item: TaskCartItem,
    uiState: TaskCartUiState,
    onBack: () -> Unit,
    onSave: (
        id: Long,
        title: String,
        quantityOrSubtitle: String,
        notes: String,
        urgent: Boolean,
        alertAtSupermarket: Boolean,
        reminderTime: String?,
        reminderAt: String?,
        timerMinutes: Int?,
        assignedToUserId: Long?
    ) -> Unit,
    onDelete: (Long) -> Unit
) {
    val isShopping = item.kind == ItemKind.SHOPPING
    Scaffold(
        containerColor = MaterialTheme.colorScheme.surface,
        contentWindowInsets = WindowInsets.navigationBars,
        topBar = {
            TaskCartContextualTopBar(
                title = if (isShopping) "Editar Item" else "Editar Tarefa",
                subtitle = if (isShopping) {
                    "${uiState.pendingShoppingCount} itens pendentes"
                } else {
                    "${uiState.pendingTasksCount} tarefas pendentes"
                },
                onBack = onBack
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 8.dp)
                .padding(bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(20.dp)
        ) {
            EditItemFormContent(
                item = item,
                uiState = uiState,
                onSave = onSave,
                onDelete = onDelete
            )
        }
    }
}

@Composable
private fun EditItemFormContent(
    item: TaskCartItem,
    uiState: TaskCartUiState,
    onSave: (
        id: Long,
        title: String,
        quantityOrSubtitle: String,
        notes: String,
        urgent: Boolean,
        alertAtSupermarket: Boolean,
        reminderTime: String?,
        reminderAt: String?,
        timerMinutes: Int?,
        assignedToUserId: Long?
    ) -> Unit,
    onDelete: (Long) -> Unit
) {
    val isShopping = item.kind == ItemKind.SHOPPING
    var title by rememberSaveable(item.id) { mutableStateOf(item.title) }
    var quantityOrSubtitle by rememberSaveable(item.id) { mutableStateOf(item.quantityOrSubtitle) }
    var reminderTime by rememberSaveable(item.id) { mutableStateOf(item.reminderTime.orEmpty()) }
    var reminderAtIso by rememberSaveable(item.id) { mutableStateOf(item.reminderAt) }
    var timerMinutesText by rememberSaveable(item.id) { mutableStateOf(item.timerMinutes?.toString().orEmpty()) }
    var alertAtSupermarket by rememberSaveable(item.id) { mutableStateOf(item.alertAtSupermarket) }
    var urgent by rememberSaveable(item.id) { mutableStateOf(item.urgent) }
    var assignedToUserId by rememberSaveable(item.id) { mutableStateOf(item.assignedToUserId) }
    var notes by rememberSaveable(item.id) { mutableStateOf(item.notes) }
    var showDeleteConfirm by remember { mutableStateOf(false) }

    val showTimerField = !isShopping || item.timerMinutes != null
    val timerValid = !showTimerField || isTimerMinutesInputValid(timerMinutesText)

    val creatorName = uiState.usersById[item.createdByUserId]?.displayName ?: "Usuário"
    val fieldColors = OutlinedTextFieldDefaults.colors(
        focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
        unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
        focusedBorderColor = MaterialTheme.colorScheme.primary,
        unfocusedBorderColor = MaterialTheme.colorScheme.outline,
        focusedTextColor = MaterialTheme.colorScheme.onSurface,
        unfocusedTextColor = MaterialTheme.colorScheme.onSurface
    )

    // Item Preview Card
    Surface(
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Text(
                text = title.ifBlank { item.title },
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface
            )
            val previewSubtitle = if (quantityOrSubtitle.isNotBlank()) {
                "${quantityOrSubtitle.trim()} · Lista compartilhada · $creatorName"
            } else {
                "Lista compartilhada · $creatorName"
            }
            Text(
                text = previewSubtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }

    Text(
        text = if (isShopping) "Editar Item" else "Editar Tarefa",
        style = MaterialTheme.typography.titleMedium,
        color = MaterialTheme.colorScheme.onSurface
    )

    // Nome do Item / Título da Tarefa
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(
            text = if (isShopping) "Nome do Item" else "Título da Tarefa",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        OutlinedTextField(
            value = title,
            onValueChange = { if (it.length <= MAX_ITEM_TITLE_LENGTH) title = capitalizeFirstChar(it) },
            singleLine = true,
            keyboardOptions = KeyboardOptions(
                capitalization = KeyboardCapitalization.Sentences,
                imeAction = ImeAction.Next
            ),
            colors = fieldColors,
            modifier = Modifier.fillMaxWidth()
        )
    }

    QuantityOrSubtitleField(
        value = quantityOrSubtitle,
        onValueChange = { quantityOrSubtitle = it },
        isShopping = isShopping,
        fieldColors = fieldColors
    )

    if (isShopping) {
        Surface(
            shape = MaterialTheme.shapes.medium,
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier.padding(14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.primaryContainer),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Storefront,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.size(18.dp)
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Alertar em Supermercado (opcional)",
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "Avisa quando passar perto de um supermercado",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Switch(
                    checked = alertAtSupermarket,
                    onCheckedChange = { alertAtSupermarket = it },
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = MaterialTheme.colorScheme.onPrimary,
                        checkedTrackColor = MaterialTheme.colorScheme.primary
                    )
                )
            }
        }
    }

    ReminderDateTimeField(
        reminderAtIso = reminderAtIso,
        legacyLabel = reminderTime.takeIf { it.isNotBlank() },
        onSelectReminder = { iso, label ->
            reminderAtIso = iso
            reminderTime = label
        },
        onClearReminder = {
            reminderAtIso = null
            reminderTime = ""
        }
    )

    if (showTimerField) {
        TimerMinutesField(
            value = timerMinutesText,
            onValueChange = { timerMinutesText = it },
            hasDateTimeReminder = !reminderAtIso.isNullOrBlank(),
            fieldColors = fieldColors
        )
    }

    Surface(
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                Text(
                    text = "Marcar como urgente",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = if (item.kind == ItemKind.SHOPPING) {
                        "Destaca o item nos filtros de urgência"
                    } else {
                        "Destaca a tarefa nos filtros de urgência"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Switch(
                checked = urgent,
                onCheckedChange = { urgent = it },
                colors = SwitchDefaults.colors(
                    checkedThumbColor = MaterialTheme.colorScheme.onPrimary,
                    checkedTrackColor = MaterialTheme.colorScheme.primary
                )
            )
        }
    }

    val selectedAssigneeName = assignedToUserId?.let { id ->
        uiState.users.firstOrNull { it.id == id }?.displayName
    }
    AssigneeSelector(
        label = "Responsável",
        users = uiState.users,
        currentUserId = uiState.currentUser?.id,
        selectedUserId = assignedToUserId,
        allowEveryone = true,
        onSelectUserId = { assignedToUserId = it },
        helperText = if (selectedAssigneeName == null) {
            "Sem pessoa específica: todo mundo é dono e recebe o alerta"
        } else {
            "Atribuído para $selectedAssigneeName"
        }
    )

    // Observações (0 / 280)
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(
            text = "Observações (opcional)",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        OutlinedTextField(
            value = notes,
            onValueChange = { if (it.length <= 280) notes = capitalizeFirstChar(it) },
            placeholder = {
                Text(
                    if (item.kind == ItemKind.SHOPPING) {
                        "Ex: Pegar 2 caixas da marca Parmalat"
                    } else {
                        "Ex: Confirmar horário de atendimento antes de sair"
                    }
                )
            },
            minLines = 3,
            maxLines = 4,
            keyboardOptions = KeyboardOptions(
                capitalization = KeyboardCapitalization.Sentences
            ),
            colors = fieldColors,
            modifier = Modifier.fillMaxWidth()
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = "Detalhes adicionais para o responsável",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = "${notes.length} / 280",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }

    // Action Bar
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Button(
            onClick = { showDeleteConfirm = true },
            shape = CircleShape,
            colors = ButtonDefaults.buttonColors(
                containerColor = MaterialTheme.colorScheme.errorContainer,
                contentColor = MaterialTheme.colorScheme.onErrorContainer
            ),
            modifier = Modifier
                .weight(1f)
                .height(42.dp)
        ) {
            Text("Excluir", style = MaterialTheme.typography.labelLarge)
        }

        Button(
            onClick = {
                onSave(
                    item.id,
                    title,
                    quantityOrSubtitle,
                    notes,
                    urgent,
                    if (isShopping) alertAtSupermarket else false,
                    reminderTime.ifBlank { null },
                    reminderAtIso,
                    if (showTimerField) parseTimerMinutesInput(timerMinutesText) else null,
                    assignedToUserId
                )
            },
            enabled = !uiState.isSaving && timerValid,
            shape = CircleShape,
            colors = ButtonDefaults.buttonColors(
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary
            ),
            modifier = Modifier
                .weight(1f)
                .height(42.dp)
        ) {
            if (uiState.isSaving) {
                CircularProgressIndicator(
                    modifier = Modifier.size(18.dp),
                    strokeWidth = 2.dp,
                    color = MaterialTheme.colorScheme.onPrimary
                )
            } else {
                Text(
                    text = if (isShopping) "Salvar Item" else "Salvar Tarefa",
                    style = MaterialTheme.typography.labelLarge
                )
            }
        }
    }

    if (showDeleteConfirm) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            title = { Text(if (isShopping) "Excluir item" else "Excluir tarefa") },
            text = { Text("Deseja remover \"${item.title}\" da lista compartilhada?") },
            confirmButton = {
                TextButton(
                    onClick = {
                        showDeleteConfirm = false
                        onDelete(item.id)
                    }
                ) {
                    Text("Excluir", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteConfirm = false }) {
                    Text("Cancelar")
                }
            }
        )
    }
}
