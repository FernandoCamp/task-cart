package com.homecore.taskcart.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.NotificationsActive
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.homecore.taskcart.data.model.ItemKind
import com.homecore.taskcart.data.model.TaskCartItem
import com.homecore.taskcart.data.model.isWithinLastDays
import com.homecore.taskcart.ui.TaskCartUiState
import com.homecore.taskcart.ui.components.SectionHeaderWithBadge
import com.homecore.taskcart.ui.components.ShoppingItemCard
import com.homecore.taskcart.ui.components.TaskCartMainTopBar

@Composable
fun ShoppingListScreen(
    uiState: TaskCartUiState,
    onOpenDrawer: () -> Unit,
    onToggleItem: (TaskCartItem) -> Unit,
    onOpenEditItem: (TaskCartItem) -> Unit,
    onAddClick: () -> Unit
) {
    val usersById = uiState.usersById
    val shoppingItems = uiState.items.filter { it.kind == ItemKind.SHOPPING }
    val pending = shoppingItems.filter { !it.completed }
    val recentCompleted = shoppingItems.filter {
        it.completed && isWithinLastDays(it.completedAt ?: it.updatedAt, days = 3L)
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.surface,
        contentWindowInsets = WindowInsets.navigationBars,
        topBar = {
            TaskCartMainTopBar(
                title = "Lista de Compras",
                subtitle = "Alertas automáticos por supermercado",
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
                    contentDescription = "Adicionar item de compra"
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
                SectionHeaderWithBadge(
                    title = "Itens para Comprar",
                    badgeText = "Por local",
                    badgeIcon = Icons.Outlined.NotificationsActive,
                    badgeContainerColor = MaterialTheme.colorScheme.primaryContainer,
                    badgeContentColor = MaterialTheme.colorScheme.onPrimaryContainer
                )
            }

            if (pending.isEmpty()) {
                item {
                    EmptySectionCard("Nenhum item pendente na lista de compras")
                }
            } else {
                items(pending, key = { "shop_p_${it.id}" }) { item ->
                    ShoppingItemCard(
                        item = item,
                        usersById = usersById,
                        onToggle = { onToggleItem(item) },
                        onClick = { onOpenEditItem(item) }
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
                        onClick = { onOpenEditItem(item) }
                    )
                }
            }
        }
    }
}
