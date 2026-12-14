package com.homecore.taskcart.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Autorenew
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.homecore.taskcart.data.model.ReimbursementStatus
import com.homecore.taskcart.data.model.TaskCartReimbursement
import com.homecore.taskcart.ui.TaskCartUiState
import com.homecore.taskcart.ui.components.AssignmentFlowBadge
import com.homecore.taskcart.ui.components.ReimbursementCard
import com.homecore.taskcart.ui.components.SectionHeaderWithBadge
import com.homecore.taskcart.ui.components.StatusTagBadge
import com.homecore.taskcart.ui.components.TaskCartFilterChip
import com.homecore.taskcart.ui.components.TaskCartMainTopBar
import com.homecore.taskcart.ui.theme.TaskCartTheme

private enum class ReimbursementFilter(val label: String) {
    ALL("Todos"),
    FOR_ME("Para mim"),
    SENT_BY_ME("Enviados por mim")
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReimbursementListScreen(
    uiState: TaskCartUiState,
    receiptUrlProvider: (Long) -> String,
    onOpenDrawer: () -> Unit,
    onMarkStatus: (Long, ReimbursementStatus) -> Unit,
    onDeleteReimbursement: (Long) -> Unit,
    onAddClick: () -> Unit,
    initialSelectedId: Long? = null
) {
    var selectedFilter by rememberSaveable { mutableStateOf(ReimbursementFilter.ALL) }
    var selectedReimbursement by remember {
        mutableStateOf(
            initialSelectedId?.let { id -> uiState.reimbursements.firstOrNull { it.id == id } }
        )
    }

    val currentUserId = uiState.currentUser?.id
    val usersById = uiState.usersById

    val filtered = uiState.reimbursements.filter { r ->
        when (selectedFilter) {
            ReimbursementFilter.ALL -> true
            ReimbursementFilter.FOR_ME -> currentUserId != null && r.recipientUserId == currentUserId
            ReimbursementFilter.SENT_BY_ME -> currentUserId != null && r.createdByUserId == currentUserId
        }
    }
    val processing = filtered.filter { it.status == ReimbursementStatus.PROCESSING }
    val recentPaid = filtered.filter { it.status == ReimbursementStatus.PAID }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.surface,
        contentWindowInsets = WindowInsets.navigationBars,
        topBar = {
            TaskCartMainTopBar(
                title = "Lista de Reembolsos",
                subtitle = "Processamento automático",
                currentUser = uiState.currentUser,
                onOpenDrawer = onOpenDrawer
            )
        },
        floatingActionButton = {
            FloatingActionButton(
                onClick = onAddClick,
                shape = MaterialTheme.shapes.large,
                containerColor = MaterialTheme.colorScheme.primaryContainer,
                contentColor = MaterialTheme.colorScheme.onPrimaryContainer
            ) {
                Icon(
                    imageVector = Icons.Outlined.Add,
                    contentDescription = "Adicionar novo reembolso"
                )
            }
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 96.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ReimbursementFilter.entries.forEach { filter ->
                        TaskCartFilterChip(
                            label = filter.label,
                            selected = selectedFilter == filter,
                            onClick = { selectedFilter = filter }
                        )
                    }
                }
            }

            item {
                SectionHeaderWithBadge(
                    title = "Em processamento",
                    badgeText = "Automático",
                    badgeIcon = Icons.Outlined.Autorenew,
                    badgeContainerColor = MaterialTheme.colorScheme.secondaryContainer,
                    badgeContentColor = MaterialTheme.colorScheme.onSecondaryContainer
                )
            }

            if (processing.isEmpty()) {
                item {
                    EmptySectionCard("Nenhum reembolso em processamento")
                }
            } else {
                items(processing, key = { "reimb_p_${it.id}" }) { reimbursement ->
                    ReimbursementCard(
                        reimbursement = reimbursement,
                        usersById = usersById,
                        onClick = { selectedReimbursement = reimbursement }
                    )
                }
            }

            item {
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = "Reembolsos recentes",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            if (recentPaid.isEmpty()) {
                item {
                    EmptySectionCard("Nenhum reembolso pago recentemente")
                }
            } else {
                items(recentPaid, key = { "reimb_c_${it.id}" }) { reimbursement ->
                    ReimbursementCard(
                        reimbursement = reimbursement,
                        usersById = usersById,
                        onClick = { selectedReimbursement = reimbursement }
                    )
                }
            }
        }
    }

    val activeSheetItem = selectedReimbursement
    if (activeSheetItem != null) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        val extraColors = TaskCartTheme.extraColors
        val creator = usersById[activeSheetItem.createdByUserId]
        val recipient = usersById[activeSheetItem.recipientUserId]
        val context = LocalContext.current

        ModalBottomSheet(
            onDismissRequest = { selectedReimbursement = null },
            sheetState = sheetState,
            containerColor = MaterialTheme.colorScheme.surfaceContainer,
            contentColor = MaterialTheme.colorScheme.onSurface
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 8.dp)
                    .padding(bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = activeSheetItem.title,
                        style = MaterialTheme.typography.titleLarge,
                        modifier = Modifier.weight(1f)
                    )
                    StatusTagBadge(
                        text = if (activeSheetItem.status == ReimbursementStatus.PAID) "Pago" else "Processando",
                        containerColor = if (activeSheetItem.status == ReimbursementStatus.PAID) {
                            extraColors.successContainer
                        } else {
                            extraColors.warningContainer
                        },
                        contentColor = if (activeSheetItem.status == ReimbursementStatus.PAID) {
                            extraColors.onSuccessContainer
                        } else {
                            extraColors.onWarningContainer
                        }
                    )
                }

                AssignmentFlowBadge(creator = creator, assignee = recipient)

                if (activeSheetItem.description.isNotBlank()) {
                    Text(
                        text = activeSheetItem.description,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (activeSheetItem.notes.isNotBlank()) {
                    Text(
                        text = activeSheetItem.notes,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                if (activeSheetItem.hasReceipt && !uiState.authToken.isNullOrBlank()) {
                    val request = ImageRequest.Builder(context)
                        .data(receiptUrlProvider(activeSheetItem.id))
                        .addHeader("Authorization", "Bearer ${uiState.authToken}")
                        .crossfade(true)
                        .build()

                    AsyncImage(
                        model = request,
                        contentDescription = "Foto do comprovante ${activeSheetItem.receiptFilename}",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(220.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(MaterialTheme.colorScheme.surfaceContainerHighest)
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    OutlinedButton(
                        onClick = {
                            onDeleteReimbursement(activeSheetItem.id)
                            selectedReimbursement = null
                        },
                        shape = CircleShape,
                        colors = ButtonDefaults.outlinedButtonColors(
                            contentColor = MaterialTheme.colorScheme.error
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .height(42.dp)
                    ) {
                        Text("Excluir")
                    }

                    val nextStatus = if (activeSheetItem.status == ReimbursementStatus.PROCESSING) {
                        ReimbursementStatus.PAID
                    } else {
                        ReimbursementStatus.PROCESSING
                    }
                    Button(
                        onClick = {
                            onMarkStatus(activeSheetItem.id, nextStatus)
                            selectedReimbursement = null
                        },
                        shape = CircleShape,
                        modifier = Modifier
                            .weight(1f)
                            .height(42.dp)
                    ) {
                        Text(
                            if (nextStatus == ReimbursementStatus.PAID) {
                                "Marcar como Pago"
                            } else {
                                "Reabrir"
                            }
                        )
                    }
                }
            }
        }
    }
}
