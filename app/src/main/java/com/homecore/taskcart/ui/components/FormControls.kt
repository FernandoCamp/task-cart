package com.homecore.taskcart.ui.components

import android.Manifest
import android.app.DatePickerDialog
import android.app.TimePickerDialog
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Remove
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextFieldColors
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.homecore.taskcart.data.model.TaskCartUser
import com.homecore.taskcart.data.model.computeReminderDelayMillis
import com.homecore.taskcart.data.model.formatReminderDateTimePtBr
import com.homecore.taskcart.data.model.parseIsoInstant
import java.time.ZoneId
import java.time.ZonedDateTime
import java.util.Locale

const val MAX_ITEM_TITLE_LENGTH = 200
const val MAX_QUANTITY_SUBTITLE_LENGTH = 200
const val MAX_TIMER_MINUTES = 10_080

private val LEADING_INT_REGEX = Regex("^(\\s*)(\\d+)(.*)$")

fun capitalizeFirstChar(value: String): String {
    val firstIndex = value.indexOfFirst { !it.isWhitespace() }
    if (firstIndex < 0) return value
    val ch = value[firstIndex]
    val upper = ch.titlecase(Locale.getDefault())
    if (upper == ch.toString()) return value
    return value.substring(0, firstIndex) + upper + value.substring(firstIndex + 1)
}

fun adjustQuantityString(current: String, delta: Int): String {
    if (current.isBlank()) {
        return if (delta > 0) "1" else current
    }
    val match = LEADING_INT_REGEX.matchEntire(current) ?: return current
    val prefix = match.groupValues[1]
    val num = match.groupValues[2].toIntOrNull() ?: return current
    val suffix = match.groupValues[3]
    val next = (num + delta).coerceIn(1, 9999)
    return "$prefix$next$suffix"
}

fun canDecrementQuantity(current: String): Boolean {
    val match = LEADING_INT_REGEX.matchEntire(current) ?: return false
    val num = match.groupValues[2].toIntOrNull() ?: return false
    return num > 1
}

fun canIncrementQuantity(current: String): Boolean {
    if (current.isBlank()) return true
    val match = LEADING_INT_REGEX.matchEntire(current) ?: return false
    val num = match.groupValues[2].toIntOrNull() ?: return false
    return num in 0..9998
}

fun parseTimerMinutesInput(raw: String): Int? {
    val trimmed = raw.trim()
    if (trimmed.isEmpty()) return null
    return trimmed.toIntOrNull()?.takeIf { it in 1..MAX_TIMER_MINUTES }
}

fun isTimerMinutesInputValid(raw: String): Boolean =
    raw.isBlank() || parseTimerMinutesInput(raw) != null

@Composable
fun QuantityOrSubtitleField(
    value: String,
    onValueChange: (String) -> Unit,
    isShopping: Boolean,
    fieldColors: TextFieldColors,
    modifier: Modifier = Modifier
) {
    val label = if (isShopping) "Quantidade (opcional)" else "Subtítulo / Quantidade (opcional)"
    val placeholder = if (isShopping) {
        "Ex: 2 un, 500 g, 1 caixa"
    } else {
        "Ex: Cozinha, 2x por semana, Vencimento hoje"
    }
    val helperText = if (isShopping) {
        "Use -/+ para ajustar ou digite livremente (ex: 500 g, 2 caixas)"
    } else {
        "Detalhe curto exibido abaixo do título na lista"
    }
    val clearDesc = if (isShopping) "Limpar quantidade" else "Limpar subtítulo"

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        if (isShopping) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FilledTonalIconButton(
                    onClick = { onValueChange(adjustQuantityString(value, -1)) },
                    enabled = canDecrementQuantity(value),
                    shape = CircleShape,
                    colors = IconButtonDefaults.filledTonalIconButtonColors(
                        containerColor = MaterialTheme.colorScheme.secondaryContainer,
                        contentColor = MaterialTheme.colorScheme.onSecondaryContainer
                    ),
                    modifier = Modifier.size(44.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Remove,
                        contentDescription = "Diminuir quantidade",
                        modifier = Modifier.size(20.dp)
                    )
                }

                OutlinedTextField(
                    value = value,
                    onValueChange = {
                        if (it.length <= MAX_QUANTITY_SUBTITLE_LENGTH) {
                            onValueChange(capitalizeFirstChar(it))
                        }
                    },
                    placeholder = { Text(placeholder) },
                    singleLine = true,
                    trailingIcon = if (value.isNotEmpty()) {
                        {
                            IconButton(onClick = { onValueChange("") }) {
                                Icon(
                                    imageVector = Icons.Outlined.Close,
                                    contentDescription = clearDesc,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    } else {
                        null
                    },
                    keyboardOptions = KeyboardOptions(
                        capitalization = KeyboardCapitalization.Sentences,
                        imeAction = ImeAction.Next
                    ),
                    colors = fieldColors,
                    modifier = Modifier.weight(1f)
                )

                FilledTonalIconButton(
                    onClick = { onValueChange(adjustQuantityString(value, +1)) },
                    enabled = canIncrementQuantity(value),
                    shape = CircleShape,
                    colors = IconButtonDefaults.filledTonalIconButtonColors(
                        containerColor = MaterialTheme.colorScheme.secondaryContainer,
                        contentColor = MaterialTheme.colorScheme.onSecondaryContainer
                    ),
                    modifier = Modifier.size(44.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Add,
                        contentDescription = "Aumentar quantidade",
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
        } else {
            OutlinedTextField(
                value = value,
                onValueChange = {
                    if (it.length <= MAX_QUANTITY_SUBTITLE_LENGTH) {
                        onValueChange(capitalizeFirstChar(it))
                    }
                },
                placeholder = { Text(placeholder) },
                singleLine = true,
                trailingIcon = if (value.isNotEmpty()) {
                    {
                        IconButton(onClick = { onValueChange("") }) {
                            Icon(
                                imageVector = Icons.Outlined.Close,
                                contentDescription = clearDesc,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                } else {
                    null
                },
                keyboardOptions = KeyboardOptions(
                    capitalization = KeyboardCapitalization.Sentences,
                    imeAction = ImeAction.Next
                ),
                colors = fieldColors,
                modifier = Modifier.fillMaxWidth()
            )
        }
        Text(
            text = helperText,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TimerMinutesField(
    value: String,
    onValueChange: (String) -> Unit,
    hasDateTimeReminder: Boolean,
    fieldColors: TextFieldColors,
    modifier: Modifier = Modifier
) {
    val isValid = isTimerMinutesInputValid(value)
    val parsed = parseTimerMinutesInput(value)
    val presets = listOf(15, 30, 60, 120)

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(
            text = "Timer em minutos (opcional)",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        OutlinedTextField(
            value = value,
            onValueChange = { raw -> onValueChange(raw.filter(Char::isDigit).take(5)) },
            placeholder = { Text("Ex: 15, 30, 60") },
            suffix = if (value.isNotBlank()) {
                { Text("min") }
            } else {
                null
            },
            trailingIcon = if (value.isNotBlank()) {
                {
                    IconButton(onClick = { onValueChange("") }) {
                        Icon(
                            imageVector = Icons.Outlined.Close,
                            contentDescription = "Limpar timer",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            } else {
                null
            },
            isError = !isValid,
            singleLine = true,
            keyboardOptions = KeyboardOptions(
                keyboardType = KeyboardType.Number,
                imeAction = ImeAction.Next
            ),
            colors = fieldColors,
            modifier = Modifier.fillMaxWidth()
        )
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            presets.forEach { preset ->
                val presetStr = preset.toString()
                val selected = value == presetStr
                TaskCartFilterChip(
                    label = "$preset min",
                    selected = selected,
                    onClick = { onValueChange(if (selected) "" else presetStr) }
                )
            }
        }
        Text(
            text = when {
                !isValid -> "Informe um valor entre 1 e 10080 minutos"
                parsed != null && hasDateTimeReminder -> "Lembrete com data e hora tem prioridade sobre o timer"
                parsed != null -> "Notificação em $parsed min após salvar"
                else -> "Alerta rápido em minutos após salvar (opcional)"
            },
            style = MaterialTheme.typography.bodySmall,
            color = if (!isValid) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
fun SectionHeaderWithBadge(
    title: String,
    badgeText: String,
    badgeIcon: ImageVector? = null,
    titleIcon: ImageVector? = null,
    titleIconTint: Color = MaterialTheme.colorScheme.primary,
    badgeContainerColor: Color = MaterialTheme.colorScheme.primaryContainer,
    badgeContentColor: Color = MaterialTheme.colorScheme.onPrimaryContainer,
    mutedTitle: Boolean = false,
    onClick: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val rowModifier = modifier
        .fillMaxWidth()
        .let { base ->
            if (onClick != null) {
                base
                    .clip(MaterialTheme.shapes.small)
                    .clickable(onClick = onClick)
                    .padding(vertical = 6.dp)
            } else {
                base
            }
        }
    Row(
        modifier = rowModifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (titleIcon != null) {
                Icon(
                    imageVector = titleIcon,
                    contentDescription = null,
                    tint = titleIconTint,
                    modifier = Modifier.size(20.dp)
                )
            }
            Text(
                text = title,
                style = if (mutedTitle) MaterialTheme.typography.titleSmall else MaterialTheme.typography.titleMedium,
                color = if (mutedTitle) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface
            )
        }
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Surface(
                modifier = Modifier.defaultMinSize(minWidth = 24.dp),
                shape = MaterialTheme.shapes.small,
                color = badgeContainerColor
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterHorizontally)
                ) {
                    if (badgeIcon != null) {
                        Icon(
                            imageVector = badgeIcon,
                            contentDescription = null,
                            tint = badgeContentColor,
                            modifier = Modifier.size(14.dp)
                        )
                    }
                    Text(
                        text = badgeText,
                        style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                        color = badgeContentColor
                    )
                }
            }
            if (onClick != null) {
                Icon(
                    imageVector = Icons.AutoMirrored.Outlined.KeyboardArrowRight,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}

@Composable
fun TaskCartFilterChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier
            .height(32.dp)
            .clip(RoundedCornerShape(8.dp))
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(8.dp),
        color = if (selected) MaterialTheme.colorScheme.secondaryContainer else Color.Transparent,
        border = if (selected) null else BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            if (selected) {
                Icon(
                    imageVector = Icons.Outlined.Check,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSecondaryContainer,
                    modifier = Modifier.size(16.dp)
                )
            }
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = if (selected) {
                    MaterialTheme.colorScheme.onSecondaryContainer
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                }
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AssigneeSelector(
    label: String,
    users: List<TaskCartUser>,
    currentUserId: Long?,
    selectedUserId: Long?,
    allowEveryone: Boolean,
    onSelectUserId: (Long?) -> Unit,
    helperText: String,
    modifier: Modifier = Modifier
) {
    val selectedName = when {
        selectedUserId == null && allowEveryone -> "Todo mundo"
        selectedUserId != null -> {
            val u = users.firstOrNull { it.id == selectedUserId }
            if (u != null) {
                if (u.id == currentUserId) "${u.displayName} (Você)" else u.displayName
            } else {
                "Usuário"
            }
        }
        else -> "Selecionar"
    }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            StatusTagBadge(
                text = selectedName,
                containerColor = if (selectedUserId != null) {
                    MaterialTheme.colorScheme.primaryContainer
                } else {
                    MaterialTheme.colorScheme.surfaceContainerHigh
                },
                contentColor = if (selectedUserId != null) {
                    MaterialTheme.colorScheme.onPrimaryContainer
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                }
            )
        }

        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (allowEveryone) {
                val isSelected = selectedUserId == null
                Surface(
                    modifier = Modifier
                        .height(40.dp)
                        .clip(CircleShape)
                        .clickable { onSelectUserId(null) },
                    shape = CircleShape,
                    color = if (isSelected) {
                        MaterialTheme.colorScheme.secondaryContainer
                    } else {
                        MaterialTheme.colorScheme.surfaceContainerLow
                    },
                    border = if (isSelected) {
                        null
                    } else {
                        BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
                    }
                ) {
                    Row(
                        modifier = Modifier.padding(start = 6.dp, end = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        EveryoneAvatar(size = 28.dp, iconSize = 16.dp)
                        Text(
                            text = "Todo mundo",
                            style = MaterialTheme.typography.labelMedium,
                            color = if (isSelected) {
                                MaterialTheme.colorScheme.onSecondaryContainer
                            } else {
                                MaterialTheme.colorScheme.onSurface
                            }
                        )
                    }
                }
            }

            users.forEach { user ->
                val isSelected = selectedUserId == user.id
                val chipLabel = if (user.id == currentUserId) "${user.displayName} (Você)" else user.displayName
                Surface(
                    modifier = Modifier
                        .height(40.dp)
                        .clip(CircleShape)
                        .clickable { onSelectUserId(user.id) },
                    shape = CircleShape,
                    color = if (isSelected) {
                        MaterialTheme.colorScheme.secondaryContainer
                    } else {
                        MaterialTheme.colorScheme.surfaceContainerLow
                    },
                    border = if (isSelected) {
                        null
                    } else {
                        BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
                    }
                ) {
                    Row(
                        modifier = Modifier.padding(start = 6.dp, end = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        UserInitialAvatar(
                            user = user,
                            size = 28.dp,
                            fontSize = 12.sp
                        )
                        Text(
                            text = chipLabel,
                            style = MaterialTheme.typography.labelMedium,
                            color = if (isSelected) {
                                MaterialTheme.colorScheme.onSecondaryContainer
                            } else {
                                MaterialTheme.colorScheme.onSurface
                            }
                        )
                    }
                }
            }
        }

        Text(
            text = helperText,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
fun ReminderDateTimeField(
    reminderAtIso: String?,
    legacyLabel: String?,
    onSelectReminder: (isoTimestamp: String, displayLabel: String) -> Unit,
    onClearReminder: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val isDarkSurface = MaterialTheme.colorScheme.surface.luminance() < 0.5f
    val dialogTheme = if (isDarkSurface) {
        android.R.style.Theme_DeviceDefault_Dialog_Alert
    } else {
        android.R.style.Theme_DeviceDefault_Light_Dialog_Alert
    }

    val notificationLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { }

    val formattedFromIso = formatReminderDateTimePtBr(reminderAtIso)
    val displayText = formattedFromIso ?: legacyLabel.orEmpty()
    val hasReminder = displayText.isNotBlank()
    val isInPast = reminderAtIso != null && computeReminderDelayMillis(reminderAtIso) == null

    val openPickers: () -> Unit = {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) != PackageManager.PERMISSION_GRANTED
        ) {
            notificationLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }

        val zone = ZoneId.systemDefault()
        val now = ZonedDateTime.now(zone)
        val defaultZdt = now.plusHours(1).withSecond(0).withNano(0)
        val parsedZdt = parseIsoInstant(reminderAtIso)?.atZone(zone)
        val initialZdt = if (parsedZdt != null && !parsedZdt.isBefore(now)) {
            parsedZdt
        } else {
            defaultZdt
        }

        val dateDialog = DatePickerDialog(
            context,
            dialogTheme,
            { _, year, month, dayOfMonth ->
                TimePickerDialog(
                    context,
                    dialogTheme,
                    { _, hourOfDay, minute ->
                        val pickedZdt = ZonedDateTime.of(
                            year,
                            month + 1,
                            dayOfMonth,
                            hourOfDay,
                            minute,
                            0,
                            0,
                            zone
                        )
                        val iso = pickedZdt.toInstant().toString()
                        val formatted = formatReminderDateTimePtBr(iso, zone) ?: ""
                        onSelectReminder(iso, formatted)
                    },
                    initialZdt.hour,
                    initialZdt.minute,
                    true
                ).show()
            },
            initialZdt.year,
            initialZdt.monthValue - 1,
            initialZdt.dayOfMonth
        )
        dateDialog.datePicker.minDate = System.currentTimeMillis() - 60_000L
        dateDialog.show()
    }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Text(
            text = "Lembrete (data e hora)",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Surface(
            shape = MaterialTheme.shapes.medium,
            color = MaterialTheme.colorScheme.surfaceContainerHighest,
            border = BorderStroke(
                width = 1.dp,
                color = if (hasReminder) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline
            ),
            modifier = Modifier
                .fillMaxWidth()
                .clip(MaterialTheme.shapes.medium)
                .clickable(onClick = openPickers)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.CalendarMonth,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        text = if (hasReminder) displayText else "Sem data e hora (opcional)",
                        style = MaterialTheme.typography.bodyLarge,
                        color = if (hasReminder) {
                            MaterialTheme.colorScheme.onSurface
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        }
                    )
                }
                if (hasReminder) {
                    IconButton(
                        onClick = onClearReminder,
                        modifier = Modifier.size(32.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Close,
                            contentDescription = "Limpar lembrete",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                } else {
                    TextButton(onClick = openPickers) {
                        Text("Definir")
                    }
                }
            }
        }
        Text(
            text = when {
                isInPast -> "Horário selecionado já passou — escolha uma data futura"
                formattedFromIso != null -> "Notificação agendada para $formattedFromIso"
                hasReminder -> "Lembrete atual: $displayText (toque para definir data/hora)"
                else -> "Toque para selecionar data e hora (HH:mm) da notificação"
            },
            style = MaterialTheme.typography.bodySmall,
            color = if (isInPast) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}
