package com.homecore.taskcart.ui.screens

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.homecore.taskcart.data.model.ItemKind
import com.homecore.taskcart.data.model.TaskCartItem
import com.homecore.taskcart.data.model.isWithinLastDays
import com.homecore.taskcart.ui.TaskCartUiState
import com.homecore.taskcart.ui.components.EmptySectionCard
import com.homecore.taskcart.ui.components.SectionHeaderWithBadge
import com.homecore.taskcart.ui.components.TaskCartFilterChip
import com.homecore.taskcart.ui.components.TaskCartMainTopBar
import com.homecore.taskcart.ui.components.TaskItemCard

private enum class TaskFilter(val label: String) {
    ALL("Todas"),
    URGENT("Urgentes")
}

@Composable
fun TaskListScreen(
    uiState: TaskCartUiState,
    onToggleItem: (TaskCartItem) -> Unit,
    onOpenEditItem: (TaskCartItem) -> Unit
) {
    var selectedFilter by rememberSaveable { mutableStateOf(TaskFilter.ALL) }

    val usersById = uiState.usersById
    val allTasks = uiState.items.filter { it.kind == ItemKind.TASK }
    val pending = allTasks.filter {
        !it.completed && (selectedFilter == TaskFilter.ALL || it.urgent)
    }
    val recentCompleted = allTasks.filter {
        it.completed && isWithinLastDays(it.completedAt ?: it.updatedAt, days = 3L)
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.surface,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            TaskCartMainTopBar(
                title = "Lista de Tarefas",
                subtitle = "Afazeres com notificações por timer",
                currentUser = uiState.currentUser
            )
        }
    ) { innerPadding ->
        val navBarBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 168.dp + navBarBottom),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    TaskFilter.entries.forEach { filter ->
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
                    title = "Tarefas Pendentes",
                    badgeText = pending.size.toString(),
                    badgeContainerColor = MaterialTheme.colorScheme.tertiaryContainer,
                    badgeContentColor = MaterialTheme.colorScheme.onTertiaryContainer
                )
            }

            if (pending.isEmpty()) {
                item {
                    EmptySectionCard(
                        if (selectedFilter == TaskFilter.URGENT) {
                            "Nenhuma tarefa urgente pendente"
                        } else {
                            "Nenhuma tarefa pendente"
                        }
                    )
                }
            } else {
                items(pending, key = { "task_p_${it.id}" }) { item ->
                    TaskItemCard(
                        item = item,
                        usersById = usersById,
                        onToggle = { onToggleItem(item) },
                        onLongClick = { onOpenEditItem(item) }
                    )
                }
            }

            item {
                Spacer(modifier = Modifier.height(6.dp))
                SectionHeaderWithBadge(
                    title = "Concluídas recentemente",
                    badgeText = "Últimos 3 dias",
                    mutedTitle = true,
                    badgeContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                    badgeContentColor = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            if (recentCompleted.isEmpty()) {
                item {
                    EmptySectionCard("Nenhuma tarefa concluída nos últimos 3 dias")
                }
            } else {
                items(recentCompleted, key = { "task_c_${it.id}" }) { item ->
                    TaskItemCard(
                        item = item,
                        usersById = usersById,
                        onToggle = { onToggleItem(item) },
                        onLongClick = { onOpenEditItem(item) }
                    )
                }
            }
        }
    }
}
