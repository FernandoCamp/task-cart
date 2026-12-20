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
import com.homecore.taskcart.data.model.ItemListFilter
import com.homecore.taskcart.data.model.TaskCartItem
import com.homecore.taskcart.data.model.isWithinLastDays
import com.homecore.taskcart.data.model.matchesFilter
import com.homecore.taskcart.ui.TaskCartUiState
import com.homecore.taskcart.ui.components.EmptySectionCard
import com.homecore.taskcart.ui.components.SectionHeaderWithBadge
import com.homecore.taskcart.ui.components.ShoppingItemCard
import com.homecore.taskcart.ui.components.TaskCartFilterChip
import com.homecore.taskcart.ui.components.TaskCartMainTopBar

private enum class ShoppingFilter(val label: String, val filter: ItemListFilter) {
    ALL("Todos", ItemListFilter.ALL),
    URGENT("Urgentes", ItemListFilter.URGENT),
    ASSIGNED_TO_ME("Para mim", ItemListFilter.ASSIGNED_TO_ME),
    OVERDUE("Atrasados", ItemListFilter.OVERDUE)
}

@Composable
fun ShoppingListScreen(
    uiState: TaskCartUiState,
    onToggleItem: (TaskCartItem) -> Unit,
    onOpenEditItem: (TaskCartItem) -> Unit
) {
    var selectedFilter by rememberSaveable { mutableStateOf(ShoppingFilter.ALL) }

    val currentUserId = uiState.currentUser?.id
    val usersById = uiState.usersById
    val shoppingItems = uiState.items.filter { it.kind == ItemKind.SHOPPING }
    val pending = shoppingItems.filter {
        !it.completed && it.matchesFilter(selectedFilter.filter, currentUserId)
    }
    val recentCompleted = shoppingItems.filter {
        it.completed && isWithinLastDays(it.completedAt ?: it.updatedAt, days = 3L)
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.surface,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            TaskCartMainTopBar(
                title = "Lista de Compras",
                subtitle = "Alertas automáticos por supermercado",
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
                    ShoppingFilter.entries.forEach { filter ->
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
                    title = "Itens para Comprar",
                    badgeText = pending.size.toString(),
                    badgeContainerColor = MaterialTheme.colorScheme.primaryContainer,
                    badgeContentColor = MaterialTheme.colorScheme.onPrimaryContainer
                )
            }

            if (pending.isEmpty()) {
                item {
                    val emptyMessage = when (selectedFilter) {
                        ShoppingFilter.ALL -> "Nenhum item pendente na lista de compras"
                        ShoppingFilter.URGENT -> "Nenhum item urgente na lista de compras"
                        ShoppingFilter.ASSIGNED_TO_ME -> "Nenhum item atribuído a você"
                        ShoppingFilter.OVERDUE -> "Nenhum item atrasado na lista de compras"
                    }
                    EmptySectionCard(emptyMessage)
                }
            } else {
                items(pending, key = { "shop_p_${it.id}" }) { item ->
                    ShoppingItemCard(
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
                    title = "Compras recentes",
                    badgeText = "Últimos 3 dias",
                    mutedTitle = true,
                    badgeContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                    badgeContentColor = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            if (recentCompleted.isEmpty()) {
                item {
                    EmptySectionCard("Nenhuma compra concluída nos últimos 3 dias")
                }
            } else {
                items(recentCompleted, key = { "shop_c_${it.id}" }) { item ->
                    ShoppingItemCard(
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
