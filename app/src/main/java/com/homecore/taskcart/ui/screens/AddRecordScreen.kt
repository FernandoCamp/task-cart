package com.homecore.taskcart.ui.screens

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import android.provider.OpenableColumns
import android.util.Base64
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ReceiptLong
import androidx.compose.material.icons.outlined.AddAPhoto
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.PhotoCamera
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material.icons.outlined.Storefront
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import com.homecore.taskcart.assist.ScreenTextExtractor
import com.homecore.taskcart.data.model.ItemKind
import com.homecore.taskcart.data.model.RecordType
import com.homecore.taskcart.ui.PendingAssistReimbursement
import com.homecore.taskcart.ui.TaskCartUiState
import com.homecore.taskcart.ui.components.AssigneeSelector
import com.homecore.taskcart.ui.components.MAX_ITEM_TITLE_LENGTH
import com.homecore.taskcart.ui.components.QuantityOrSubtitleField
import com.homecore.taskcart.ui.components.ReminderDateTimeField
import com.homecore.taskcart.ui.components.StatusTagBadge
import com.homecore.taskcart.ui.components.TaskCartContextualTopBar
import com.homecore.taskcart.ui.components.TimerMinutesField
import com.homecore.taskcart.ui.components.capitalizeFirstChar
import com.homecore.taskcart.ui.components.isTimerMinutesInputValid
import com.homecore.taskcart.ui.components.parseTimerMinutesInput
import com.homecore.taskcart.ui.theme.TaskCartTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File

private data class AttachedReceipt(
    val filename: String,
    val mime: String,
    val base64: String,
    val previewBitmap: Bitmap?
)

@Composable
fun AddRecordScreen(
    initialType: RecordType,
    uiState: TaskCartUiState,
    pendingAssistReimbursement: PendingAssistReimbursement? = null,
    onBack: () -> Unit,
    onSaveItem: (
        kind: ItemKind,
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
    onSaveReimbursement: (
        description: String,
        notes: String,
        recipientUserId: Long,
        receiptFilename: String,
        receiptMime: String?,
        receiptBase64: String
    ) -> Unit
) {
    var recordType by rememberSaveable(initialType) { mutableStateOf(initialType) }
    var title by rememberSaveable { mutableStateOf("") }
    var quantityOrSubtitle by rememberSaveable { mutableStateOf("") }
    var reminderLabel by rememberSaveable { mutableStateOf("") }
    var reminderAtIso by rememberSaveable { mutableStateOf<String?>(null) }
    var timerMinutesText by rememberSaveable { mutableStateOf("") }
    var alertAtSupermarket by rememberSaveable { mutableStateOf(true) }
    var isUrgent by rememberSaveable { mutableStateOf(false) }
    var assignedUserId by rememberSaveable { mutableStateOf<Long?>(null) }
    var recipientUserId by rememberSaveable(uiState.currentUser?.id) {
        mutableStateOf(uiState.currentUser?.id ?: uiState.users.firstOrNull()?.id)
    }
    var description by rememberSaveable { mutableStateOf("") }
    var notes by rememberSaveable { mutableStateOf("") }
    var photoValidationError by remember { mutableStateOf<String?>(null) }
    var attachedReceipt by remember { mutableStateOf<AttachedReceipt?>(null) }
    val coroutineScope = rememberCoroutineScope()

    LaunchedEffect(pendingAssistReimbursement) {
        val pending = pendingAssistReimbursement ?: return@LaunchedEffect
        if (description.isBlank() && pending.evidence.isNotBlank()) {
            description = capitalizeFirstChar(pending.evidence.lines().firstOrNull().orEmpty().take(180))
        }
    }

    val context = LocalContext.current
    var pendingCameraFilePath by rememberSaveable { mutableStateOf<String?>(null) }

    val runReceiptOcr: (AttachedReceipt) -> Unit = { receipt ->
        val bmp = receipt.previewBitmap
        if (bmp != null && notes.isBlank()) {
            coroutineScope.launch {
                val ocrText = runCatching { ScreenTextExtractor.extractWithOcrFallback(bmp, null) }
                    .getOrDefault("")
                    .replace(Regex("\\s+"), " ")
                    .trim()
                if (ocrText.isNotBlank() && notes.isBlank()) {
                    notes = capitalizeFirstChar(ocrText.take(240))
                }
            }
        }
    }

    val galleryLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri: Uri? ->
        if (uri != null) {
            coroutineScope.launch {
                val loaded = withContext(Dispatchers.IO) { readAndCompressUri(context, uri) }
                if (loaded != null) {
                    attachedReceipt = loaded
                    photoValidationError = null
                    runReceiptOcr(loaded)
                } else {
                    photoValidationError = "Não foi possível ler a imagem selecionada."
                }
            }
        }
    }

    val cameraLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.TakePicture()
    ) { success: Boolean ->
        val path = pendingCameraFilePath
        pendingCameraFilePath = null
        if (path != null) {
            coroutineScope.launch {
                val loaded = withContext(Dispatchers.IO) {
                    val file = File(path)
                    try {
                        if (success && file.exists()) {
                            val bytes = file.readBytes()
                            compressBytesToReceipt(bytes, file.name)
                        } else {
                            null
                        }
                    } finally {
                        runCatching { if (file.exists()) file.delete() }
                    }
                }
                if (loaded != null) {
                    attachedReceipt = loaded
                    photoValidationError = null
                    runReceiptOcr(loaded)
                }
            }
        }
    }

    val topTitle = when (recordType) {
        RecordType.SHOPPING -> "Adicionar Item"
        RecordType.TASK -> "Adicionar Tarefa"
        RecordType.REIMBURSEMENT -> "Adicionar Reembolso"
    }
    val topSubtitle = when (recordType) {
        RecordType.SHOPPING -> "${uiState.pendingItemsCount} itens pendentes"
        RecordType.TASK -> "Nova tarefa para a lista de afazeres"
        RecordType.REIMBURSEMENT -> "Processamento automático em segundo plano"
    }
    val sectionTitle = when (recordType) {
        RecordType.SHOPPING -> "Novo Item de Compra"
        RecordType.TASK -> "Nova Tarefa"
        RecordType.REIMBURSEMENT -> "Novo Reembolso"
    }

    val fieldColors = OutlinedTextFieldDefaults.colors(
        focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
        unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
        focusedBorderColor = MaterialTheme.colorScheme.primary,
        unfocusedBorderColor = MaterialTheme.colorScheme.outline,
        focusedTextColor = MaterialTheme.colorScheme.onSurface,
        unfocusedTextColor = MaterialTheme.colorScheme.onSurface
    )

    Scaffold(
        containerColor = MaterialTheme.colorScheme.surface,
        contentWindowInsets = WindowInsets.navigationBars,
        topBar = {
            TaskCartContextualTopBar(
                title = topTitle,
                subtitle = topSubtitle,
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
            Text(
                text = sectionTitle,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface
            )

            if (recordType == RecordType.REIMBURSEMENT) {
                val extraColors = TaskCartTheme.extraColors
                val hasReceipt = attachedReceipt != null

                if (pendingAssistReimbursement != null && pendingAssistReimbursement.missingFields.isNotEmpty() && !hasReceipt) {
                    Surface(
                        shape = MaterialTheme.shapes.medium,
                        color = MaterialTheme.colorScheme.secondaryContainer,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.4f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                text = "Envio pausado pelo Assistente",
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSecondaryContainer
                            )
                            Text(
                                text = "Faltam: ${pendingAssistReimbursement.missingFields.joinToString(", ")}. Fotografe ou anexe o comprovante para concluir o envio ao N100.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSecondaryContainer
                            )
                        }
                    }
                }
                val outlineColor = if (photoValidationError != null) {
                    MaterialTheme.colorScheme.error
                } else {
                    MaterialTheme.colorScheme.outline
                }

                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Foto do comprovante",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        StatusTagBadge(
                            text = if (hasReceipt) "Foto anexada" else "Obrigatório",
                            containerColor = if (hasReceipt) {
                                extraColors.successContainer
                            } else {
                                MaterialTheme.colorScheme.errorContainer
                            },
                            contentColor = if (hasReceipt) {
                                extraColors.onSuccessContainer
                            } else {
                                MaterialTheme.colorScheme.onErrorContainer
                            }
                        )
                    }

                    val receipt = attachedReceipt
                    if (receipt == null) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(MaterialTheme.colorScheme.surfaceContainerLow)
                                .drawBehind {
                                    drawRoundRect(
                                        color = outlineColor,
                                        style = Stroke(
                                            width = 2f,
                                            pathEffect = PathEffect.dashPathEffect(floatArrayOf(12f, 8f))
                                        ),
                                        cornerRadius = CornerRadius(12.dp.toPx())
                                    )
                                }
                                .padding(16.dp)
                        ) {
                            Column(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(44.dp)
                                        .clip(CircleShape)
                                        .background(MaterialTheme.colorScheme.primaryContainer),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.AddAPhoto,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onPrimaryContainer
                                    )
                                }
                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    Text(
                                        text = "Anexar foto da nota ou recibo",
                                        style = MaterialTheme.typography.titleSmall,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        textAlign = TextAlign.Center
                                    )
                                    Text(
                                        text = "Obrigatório para processar o reembolso",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        textAlign = TextAlign.Center
                                    )
                                }
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Button(
                                        onClick = {
                                            val dir = File(context.cacheDir, "receipts").apply { mkdirs() }
                                            val file = File(dir, "comprovante_${System.currentTimeMillis()}.jpg")
                                            pendingCameraFilePath = file.absolutePath
                                            val uri = FileProvider.getUriForFile(
                                                context,
                                                "${context.packageName}.fileprovider",
                                                file
                                            )
                                            cameraLauncher.launch(uri)
                                        },
                                        shape = CircleShape,
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = MaterialTheme.colorScheme.secondaryContainer,
                                            contentColor = MaterialTheme.colorScheme.onSecondaryContainer
                                        ),
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(40.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Outlined.PhotoCamera,
                                            contentDescription = null,
                                            modifier = Modifier
                                                .padding(end = 6.dp)
                                                .size(18.dp)
                                        )
                                        Text("Câmera", style = MaterialTheme.typography.labelMedium)
                                    }
                                    OutlinedButton(
                                        onClick = { galleryLauncher.launch("image/*") },
                                        shape = CircleShape,
                                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(40.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Outlined.PhotoLibrary,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier
                                                .padding(end = 6.dp)
                                                .size(18.dp)
                                        )
                                        Text(
                                            "Galeria",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                        }
                    } else {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerLow,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.5f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(
                                    modifier = Modifier.weight(1f),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    if (receipt.previewBitmap != null) {
                                        Image(
                                            bitmap = receipt.previewBitmap.asImageBitmap(),
                                            contentDescription = "Prévia do comprovante",
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier
                                                .size(44.dp)
                                                .clip(RoundedCornerShape(8.dp))
                                        )
                                    } else {
                                        Box(
                                            modifier = Modifier
                                                .size(44.dp)
                                                .clip(RoundedCornerShape(8.dp))
                                                .background(MaterialTheme.colorScheme.primaryContainer),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Icon(
                                                imageVector = Icons.AutoMirrored.Outlined.ReceiptLong,
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.onPrimaryContainer
                                            )
                                        }
                                    }
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = receipt.filename,
                                            style = MaterialTheme.typography.titleSmall,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                        Text(
                                            text = "Foto anexada",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = extraColors.success
                                        )
                                    }
                                }
                                IconButton(onClick = { attachedReceipt = null }) {
                                    Icon(
                                        imageVector = Icons.Outlined.Delete,
                                        contentDescription = "Remover foto do comprovante",
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }

                    if (photoValidationError != null) {
                        Text(
                            text = photoValidationError!!,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error
                        )
                    }
                }

                val selectedRecipient = uiState.users.firstOrNull { it.id == recipientUserId }
                val recipientName = if (selectedRecipient != null) {
                    if (selectedRecipient.id == uiState.currentUser?.id) {
                        "${selectedRecipient.displayName} (Você)"
                    } else {
                        selectedRecipient.displayName
                    }
                } else {
                    "usuário selecionado"
                }

                AssigneeSelector(
                    label = "Quem vai receber o reembolso",
                    users = uiState.users,
                    currentUserId = uiState.currentUser?.id,
                    selectedUserId = recipientUserId,
                    allowEveryone = false,
                    onSelectUserId = { recipientUserId = it },
                    helperText = "O reembolso para $recipientName será processado automaticamente em segundo plano"
                )

                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "Descrição (opcional)",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    OutlinedTextField(
                        value = description,
                        onValueChange = { description = capitalizeFirstChar(it) },
                        placeholder = { Text("Ex: Compra na farmácia ou Conta de internet") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(
                            capitalization = KeyboardCapitalization.Sentences,
                            imeAction = ImeAction.Next
                        ),
                        colors = fieldColors,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Text(
                        text = "Opcional: se preferir, envie apenas a foto do comprovante",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            } else {
                // Shopping or Task
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = if (recordType == RecordType.SHOPPING) "Título" else "Título da Tarefa",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    OutlinedTextField(
                        value = title,
                        onValueChange = { if (it.length <= MAX_ITEM_TITLE_LENGTH) title = capitalizeFirstChar(it) },
                        placeholder = {
                            Text(
                                if (recordType == RecordType.SHOPPING) {
                                    "Ex: Galeto"
                                } else {
                                    "Ex: Escovar os dentes do Joey"
                                }
                            )
                        },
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
                    isShopping = recordType == RecordType.SHOPPING,
                    fieldColors = fieldColors
                )

                if (recordType == RecordType.SHOPPING) {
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
                    legacyLabel = reminderLabel.takeIf { it.isNotBlank() },
                    onSelectReminder = { iso, label ->
                        reminderAtIso = iso
                        reminderLabel = label
                    },
                    onClearReminder = {
                        reminderAtIso = null
                        reminderLabel = ""
                    }
                )

                if (recordType == RecordType.TASK) {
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
                                text = if (recordType == RecordType.SHOPPING) {
                                    "Destaca o item nos filtros de urgência"
                                } else {
                                    "Destaca a tarefa nos filtros de urgência"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = isUrgent,
                            onCheckedChange = { isUrgent = it },
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = MaterialTheme.colorScheme.onPrimary,
                                checkedTrackColor = MaterialTheme.colorScheme.primary
                            )
                        )
                    }
                }

                val selectedAssigneeName = assignedUserId?.let { id ->
                    uiState.users.firstOrNull { it.id == id }?.displayName
                }
                AssigneeSelector(
                    label = "Responsável",
                    users = uiState.users,
                    currentUserId = uiState.currentUser?.id,
                    selectedUserId = assignedUserId,
                    allowEveryone = true,
                    onSelectUserId = { assignedUserId = it },
                    helperText = if (selectedAssigneeName == null) {
                        "Sem pessoa específica: todo mundo é dono e recebe o alerta"
                    } else {
                        "Somente $selectedAssigneeName receberá o alerta principal"
                    }
                )
            }

            // Observações (shared across all 3 types, 0 / 280)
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
                            when (recordType) {
                                RecordType.SHOPPING -> "Ex: Pegar 2 caixas da marca Parmalat"
                                RecordType.TASK -> "Ex: Confirmar horário de atendimento antes de sair"
                                RecordType.REIMBURSEMENT -> "Detalhes opcionais sobre o reembolso"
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
                        text = if (recordType == RecordType.REIMBURSEMENT) {
                            "Campo opcional para anotar detalhes adicionais"
                        } else {
                            "Detalhes adicionais para o responsável"
                        },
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
                    onClick = onBack,
                    shape = CircleShape,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.secondaryContainer,
                        contentColor = MaterialTheme.colorScheme.onSecondaryContainer
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .height(42.dp)
                ) {
                    Text("Cancelar", style = MaterialTheme.typography.labelLarge)
                }

                val timerValid = recordType != RecordType.TASK || isTimerMinutesInputValid(timerMinutesText)
                Button(
                    onClick = {
                        when (recordType) {
                            RecordType.SHOPPING -> onSaveItem(
                                ItemKind.SHOPPING,
                                title,
                                quantityOrSubtitle,
                                notes,
                                isUrgent,
                                alertAtSupermarket,
                                reminderLabel.ifBlank { null },
                                reminderAtIso,
                                null,
                                assignedUserId
                            )
                            RecordType.TASK -> onSaveItem(
                                ItemKind.TASK,
                                title,
                                quantityOrSubtitle,
                                notes,
                                isUrgent,
                                false,
                                reminderLabel.ifBlank { null },
                                reminderAtIso,
                                parseTimerMinutesInput(timerMinutesText),
                                assignedUserId
                            )
                            RecordType.REIMBURSEMENT -> {
                                val receipt = attachedReceipt
                                val targetRecipient = recipientUserId ?: uiState.currentUser?.id ?: uiState.users.firstOrNull()?.id
                                if (receipt == null) {
                                    photoValidationError = "A foto do comprovante é obrigatória."
                                } else if (targetRecipient != null) {
                                    onSaveReimbursement(
                                        description,
                                        notes,
                                        targetRecipient,
                                        receipt.filename,
                                        receipt.mime,
                                        receipt.base64
                                    )
                                }
                            }
                        }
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
                            text = when (recordType) {
                                RecordType.SHOPPING -> "Salvar"
                                RecordType.TASK -> "Salvar Tarefa"
                                RecordType.REIMBURSEMENT -> "Salvar Reembolso"
                            },
                            style = MaterialTheme.typography.labelLarge
                        )
                    }
                }
            }
        }
    }
}

private fun readAndCompressUri(context: Context, uri: Uri): AttachedReceipt? {
    val filename = runCatching {
        context.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
            val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
            if (idx >= 0 && cursor.moveToFirst()) cursor.getString(idx) else null
        }
    }.getOrNull() ?: "comprovante_nota.jpg"

    val rawBytes = runCatching {
        context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
    }.getOrNull() ?: return null

    return compressBytesToReceipt(rawBytes, filename)
}

private fun calculateInSampleSize(width: Int, height: Int, maxDim: Int): Int {
    var sampleSize = 1
    val largest = maxOf(width, height)
    while (largest / sampleSize > maxDim * 2) {
        sampleSize *= 2
    }
    return sampleSize
}

private fun applyExifOrientation(bitmap: Bitmap, rawBytes: ByteArray): Bitmap {
    val orientation = runCatching {
        ExifInterface(ByteArrayInputStream(rawBytes)).getAttributeInt(
            ExifInterface.TAG_ORIENTATION,
            ExifInterface.ORIENTATION_NORMAL
        )
    }.getOrDefault(ExifInterface.ORIENTATION_NORMAL)

    val matrix = Matrix()
    when (orientation) {
        ExifInterface.ORIENTATION_ROTATE_90 -> matrix.postRotate(90f)
        ExifInterface.ORIENTATION_ROTATE_180 -> matrix.postRotate(180f)
        ExifInterface.ORIENTATION_ROTATE_270 -> matrix.postRotate(270f)
        ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> matrix.preScale(-1f, 1f)
        ExifInterface.ORIENTATION_FLIP_VERTICAL -> matrix.preScale(1f, -1f)
        ExifInterface.ORIENTATION_TRANSPOSE -> {
            matrix.postRotate(90f)
            matrix.preScale(-1f, 1f)
        }
        ExifInterface.ORIENTATION_TRANSVERSE -> {
            matrix.postRotate(270f)
            matrix.preScale(-1f, 1f)
        }
        else -> return bitmap
    }
    return runCatching {
        Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
    }.getOrDefault(bitmap)
}

private fun compressBytesToReceipt(rawBytes: ByteArray, filename: String): AttachedReceipt? {
    val maxDim = 1600
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeByteArray(rawBytes, 0, rawBytes.size, bounds)
    if (bounds.outWidth <= 0 || bounds.outHeight <= 0) {
        val b64 = Base64.encodeToString(rawBytes, Base64.NO_WRAP)
        return AttachedReceipt(filename = filename, mime = "image/jpeg", base64 = b64, previewBitmap = null)
    }

    val decodeOpts = BitmapFactory.Options().apply {
        inSampleSize = calculateInSampleSize(bounds.outWidth, bounds.outHeight, maxDim)
    }
    val decoded = BitmapFactory.decodeByteArray(rawBytes, 0, rawBytes.size, decodeOpts)
    if (decoded == null) {
        val b64 = Base64.encodeToString(rawBytes, Base64.NO_WRAP)
        return AttachedReceipt(filename = filename, mime = "image/jpeg", base64 = b64, previewBitmap = null)
    }

    val rotated = applyExifOrientation(decoded, rawBytes)
    if (rotated !== decoded && !decoded.isRecycled) {
        decoded.recycle()
    }

    val scale = minOf(1f, maxDim.toFloat() / maxOf(rotated.width, rotated.height).coerceAtLeast(1))
    val scaled = if (scale < 1f) {
        Bitmap.createScaledBitmap(
            rotated,
            (rotated.width * scale).toInt().coerceAtLeast(1),
            (rotated.height * scale).toInt().coerceAtLeast(1),
            true
        )
    } else {
        rotated
    }
    if (scaled !== rotated && !rotated.isRecycled) {
        rotated.recycle()
    }

    val out = ByteArrayOutputStream()
    scaled.compress(Bitmap.CompressFormat.JPEG, 82, out)
    val jpegBytes = out.toByteArray()
    val b64 = Base64.encodeToString(jpegBytes, Base64.NO_WRAP)
    return AttachedReceipt(
        filename = filename,
        mime = "image/jpeg",
        base64 = b64,
        previewBitmap = scaled
    )
}
