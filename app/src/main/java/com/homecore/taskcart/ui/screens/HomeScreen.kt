package com.homecore.taskcart.ui.screens

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ReceiptLong
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Autorenew
import androidx.compose.material.icons.outlined.Checklist
import androidx.compose.material.icons.outlined.NotificationsActive
import androidx.compose.material.icons.outlined.ShoppingCart
import androidx.compose.material.icons.outlined.Timer
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.TabRowDefaults
import androidx.compose.material3.TabRowDefaults.tabIndicatorOffset
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.homecore.taskcart.data.model.ItemKind
import com.homecore.taskcart.data.model.ReimbursementStatus
import com.homecore.taskcart.data.model.TaskCartItem
import com.homecore.taskcart.data.model.TaskCartReimbursement
import com.homecore.taskcart.ui.TaskCartUiState
import com.homecore.taskcart.ui.components.ReimbursementCard
import com.homecore.taskcart.ui.components.SectionHeaderWithBadge
import com.homecore.taskcart.ui.components.ShoppingItemCard
import com.homecore.taskcart.ui.components.TaskCartFilterChip
import com.homecore.taskcart.ui.components.TaskCartMainTopBar
import com.homecore.taskcart.ui.components.TaskItemCard

private enum class HomeTab(val label: String) {
    ALL("Todas"),
    SUPERMARKET("Supermercado"),
    TASKS("Tarefas")
}

private enum class HomeChip(val label: String) {
    ALL("Todos"),
    SHOPPING("Compras"),
    URGENT("Urgentes"),
    REIMBURSEMENTS("Reembolsos")
}

@Composable
fun HomeScreen(
    uiState: TaskCartUiState,
    onOpenDrawer: () -> Unit,
    onToggleItem: (TaskCartItem) -> Unit,
    onOpenEditItem: (TaskCartItem) -> Unit,
    onOpenReimbursement: (TaskCartReimbursement) -> Unit,
    onAddClick: () -> Unit
) {
    var selectedTab by rememberSaveable { mutableStateOf(HomeTab.ALL) }
    var selectedChip by rememberSaveable { mutableStateOf(HomeChip.ALL) }

    val usersById = uiState.usersById
    val pendingShopping = uiState.items.filter { it.kind == ItemKind.SHOPPING && !it.completed }
    val pendingTasks = uiState.items.filter { it.kind == ItemKind.TASK && !it.completed }
    val processingReimbursements = uiState.reimbursements.filter { it.status == ReimbursementStatus.PROCESSING }

    val showShoppingSection = when (selectedChip) {
        HomeChip.ALL, HomeChip.SHOPPING -> selectedTab == HomeTab.ALL || selectedTab == HomeTab.SUPERMARKET
        HomeChip.URGENT -> false
        HomeChip.REIMBURSEMENTS -> false
    }
    val showTasksSection = when (selectedChip) {
        HomeChip.ALL, HomeChip.URGENT -> selectedTab == HomeTab.ALL || selectedTab == HomeTab.TASKS
        HomeChip.SHOPPING, HomeChip.REIMBURSEMENTS -> false
    }
    val showReimbursementsSection = when (selectedChip) {
        HomeChip.ALL -> selectedTab == HomeTab.ALL
        HomeChip.REIMBURSEMENTS -> true
        HomeChip.SHOPPING, HomeChip.URGENT -> false
    }

    val visibleShopping = if (selectedChip == HomeChip.URGENT) emptyList() else pendingShopping
    val visibleTasks = if (selectedChip == HomeChip.URGENT) {
        pendingTasks.filter { it.urgent }
    } else {
        pendingTasks
    }

    val tabs = listOf(
        HomeTab.ALL to "${HomeTab.ALL.label} ${uiState.pendingItemsCount}",
        HomeTab.SUPERMARKET to "${HomeTab.SUPERMARKET.label} ${uiState.pendingShoppingCount}",
        HomeTab.TASKS to "${HomeTab.TASKS.label} ${uiState.pendingTasksCount}"
    )

    Scaffold(
        containerColor = MaterialTheme.colorScheme.surface,
        contentWindowInsets = WindowInsets.navigationBars,
        topBar = {
            TaskCartMainTopBar(
                title = "Início",
                subtitle = "${uiState.pendingItemsCount} itens pendentes e ${uiState.completedItemsCount} concluídos",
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
                    contentDescription = "Adicionar item ou tarefa"
                )
            }
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 96.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                TabRow(
                    selectedTabIndex = selectedTab.ordinal,
                    containerColor = MaterialTheme.colorScheme.surface,
                    contentColor = MaterialTheme.colorScheme.primary,
                    divider = {
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    },
                    indicator = { tabPositions ->
                        TabRowDefaults.SecondaryIndicator(
                            modifier = Modifier.tabIndicatorOffset(tabPositions[selectedTab.ordinal]),
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                ) {
                    tabs.forEachIndexed { index, (tab, title) ->
                        val selected = selectedTab.ordinal == index
                        Tab(
                            selected = selected,
                            onClick = { selectedTab = tab },
                            text = {
                                Text(
                                    text = title,
                                    style = MaterialTheme.typography.labelMedium.copy(fontSize = 11.sp),
                                    color = if (selected) {
                                        MaterialTheme.colorScheme.primary
                                    } else {
                                        MaterialTheme.colorScheme.onSurfaceVariant
                                    },
                                    softWrap = false,
                                    overflow = TextOverflow.Ellipsis,
                                    maxLines = 1
                                )
                            }
                        )
                    }
                }
            }

            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(vertical = 2.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    HomeChip.entries.forEach { chip ->
                        TaskCartFilterChip(
                            label = chip.label,
                            selected = selectedChip == chip,
                            onClick = { selectedChip = chip }
                        )
                    }
                }
            }

            if (showShoppingSection) {
                item {
                    SectionHeaderWithBadge(
                        title = "Lista de Supermercado",
                        badgeText = "Por local",
                        badgeIcon = Icons.Outlined.NotificationsActive,
                        titleIcon = Icons.Outlined.ShoppingCart,
                        titleIconTint = MaterialTheme.colorScheme.primary,
                        badgeContainerColor = MaterialTheme.colorScheme.primaryContainer,
                        badgeContentColor = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                }
                if (visibleShopping.isEmpty()) {
                    item {
                        EmptySectionCard("Nenhum item pendente de supermercado")
                    }
                } else {
                    items(visibleShopping, key = { "shop_${it.id}" }) { item ->
                        ShoppingItemCard(
                            item = item,
                            usersById = usersById,
                            onToggle = { onToggleItem(item) },
                            onClick = { onOpenEditItem(item) }
                        )
                    }
                }
            }

            if (showTasksSection) {
                item {
                    Spacer(modifier = Modifier.height(4.dp))
                    SectionHeaderWithBadge(
                        title = "Lista de Tarefas (To-Do)",
                        badgeText = "Por timer",
                        badgeIcon = Icons.Outlined.Timer,
                        titleIcon = Icons.Outlined.Checklist,
                        titleIconTint = MaterialTheme.colorScheme.tertiary,
                        badgeContainerColor = MaterialTheme.colorScheme.tertiaryContainer,
                        badgeContentColor = MaterialTheme.colorScheme.onTertiaryContainer
                    )
                }
                if (visibleTasks.isEmpty()) {
                    item {
                        EmptySectionCard(
                            if (selectedChip == HomeChip.URGENT) {
                                "Nenhuma tarefa urgente pendente"
                            } else {
                                "Nenhuma tarefa pendente"
                            }
                        )
                    }
                } else {
                    items(visibleTasks, key = { "task_${it.id}" }) { item ->
                        TaskItemCard(
                            item = item,
                            usersById = usersById,
                            onToggle = { onToggleItem(item) },
                            onClick = { onOpenEditItem(item) }
                        )
                    }
                }
            }

            if (showReimbursementsSection) {
                item {
                    Spacer(modifier = Modifier.height(4.dp))
                    SectionHeaderWithBadge(
                        title = "Reembolsos",
                        badgeText = "Automático",
                        badgeIcon = Icons.Outlined.Autorenew,
                        titleIcon = Icons.AutoMirrored.Outlined.ReceiptLong,
                        titleIconTint = MaterialTheme.colorScheme.secondary,
                        badgeContainerColor = MaterialTheme.colorScheme.secondaryContainer,
                        badgeContentColor = MaterialTheme.colorScheme.onSecondaryContainer
                    )
                }
                if (processingReimbursements.isEmpty()) {
                    item {
                        EmptySectionCard("Nenhum reembolso em processamento")
                    }
                } else {
                    items(processingReimbursements, key = { "reimb_${it.id}" }) { reimbursement ->
                        ReimbursementCard(
                            reimbursement = reimbursement,
                            usersById = usersById,
                            onClick = { onOpenReimbursement(reimbursement) }
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun EmptySectionCard(message: String, modifier: Modifier = Modifier) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surfaceContainerLow
    ) {
        Box(
            modifier = Modifier.padding(16.dp),
            contentAlignment = Alignment.CenterStart
        ) {
            Text(
                text = message,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
