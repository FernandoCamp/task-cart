package com.homecore.taskcart.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.homecore.taskcart.data.model.RecordType
import com.homecore.taskcart.ui.components.TaskCartDrawerContent
import com.homecore.taskcart.ui.components.TopLevelDestination
import com.homecore.taskcart.ui.screens.AddRecordScreen
import com.homecore.taskcart.ui.screens.EditItemScreen
import com.homecore.taskcart.ui.screens.HomeScreen
import com.homecore.taskcart.ui.screens.LoginScreen
import com.homecore.taskcart.ui.screens.ReimbursementListScreen
import com.homecore.taskcart.ui.screens.SettingsScreen
import com.homecore.taskcart.ui.screens.ShoppingListScreen
import com.homecore.taskcart.ui.screens.TaskListScreen
import kotlinx.coroutines.launch

@Composable
fun TaskCartApp(viewModel: TaskCartViewModel) {
    val uiState by viewModel.uiState.collectAsState()
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(uiState.snackbarMessage) {
        val msg = uiState.snackbarMessage
        if (!msg.isNullOrBlank()) {
            snackbarHostState.showSnackbar(msg)
            viewModel.clearSnackbar()
        }
    }

    Surface(
        modifier = Modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.surface
    ) {
        when {
            uiState.isCheckingSession -> {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
                }
            }
            !uiState.isAuthenticated -> {
                LoginScreen(
                    initialServerUrl = uiState.serverUrl,
                    isLoading = uiState.isLoading,
                    isExchangingSso = uiState.isExchangingSso,
                    errorMessage = uiState.errorMessage,
                    onStartBrowserSso = viewModel::initiateBrowserSso,
                    onLogin = viewModel::login,
                    onClearError = viewModel::clearError
                )
            }
            else -> {
                AuthenticatedTaskCartNav(
                    uiState = uiState,
                    viewModel = viewModel,
                    snackbarHostState = snackbarHostState
                )
            }
        }
    }
}

@Composable
private fun AuthenticatedTaskCartNav(
    uiState: TaskCartUiState,
    viewModel: TaskCartViewModel,
    snackbarHostState: SnackbarHostState
) {
    val navController = rememberNavController()
    val drawerState = rememberDrawerState(initialValue = DrawerValue.Closed)
    val scope = rememberCoroutineScope()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route ?: TopLevelDestination.HOME.route

    val currentDestination = when {
        currentRoute.startsWith(TopLevelDestination.SHOPPING.route) -> TopLevelDestination.SHOPPING
        currentRoute.startsWith(TopLevelDestination.TASKS.route) -> TopLevelDestination.TASKS
        currentRoute.startsWith(TopLevelDestination.REIMBURSEMENTS.route) -> TopLevelDestination.REIMBURSEMENTS
        currentRoute.startsWith(TopLevelDestination.SETTINGS.route) -> TopLevelDestination.SETTINGS
        else -> TopLevelDestination.HOME
    }

    val gesturesEnabled = currentRoute in setOf(
        TopLevelDestination.HOME.route,
        TopLevelDestination.SHOPPING.route,
        TopLevelDestination.TASKS.route,
        TopLevelDestination.REIMBURSEMENTS.route,
        TopLevelDestination.SETTINGS.route
    )

    val openDrawer: () -> Unit = {
        scope.launch { drawerState.open() }
    }

    ModalNavigationDrawer(
        drawerState = drawerState,
        gesturesEnabled = gesturesEnabled,
        drawerContent = {
            TaskCartDrawerContent(
                currentUser = uiState.currentUser,
                currentDestination = currentDestination,
                onNavigate = { dest ->
                    scope.launch { drawerState.close() }
                    navController.navigate(dest.route) {
                        popUpTo(TopLevelDestination.HOME.route) { saveState = true }
                        launchSingleTop = true
                        restoreState = true
                    }
                },
                onClose = { scope.launch { drawerState.close() } }
            )
        }
    ) {
        Scaffold(
            containerColor = MaterialTheme.colorScheme.surface,
            contentWindowInsets = WindowInsets(0, 0, 0, 0),
            snackbarHost = {
                SnackbarHost(
                    hostState = snackbarHostState,
                    modifier = Modifier.navigationBarsPadding()
                )
            }
        ) { outerPadding ->
            NavHost(
                navController = navController,
                startDestination = TopLevelDestination.HOME.route,
                modifier = Modifier
                    .fillMaxSize()
                    .padding(outerPadding)
            ) {
                composable(TopLevelDestination.HOME.route) {
                    HomeScreen(
                        uiState = uiState,
                        onOpenDrawer = openDrawer,
                        onToggleItem = viewModel::toggleItem,
                        onOpenEditItem = { item -> navController.navigate("edit/${item.id}") },
                        onOpenReimbursement = { _ ->
                            navController.navigate(TopLevelDestination.REIMBURSEMENTS.route) {
                                launchSingleTop = true
                            }
                        },
                        onAddClick = { navController.navigate("add/${RecordType.SHOPPING.name}") }
                    )
                }

                composable(TopLevelDestination.SHOPPING.route) {
                    ShoppingListScreen(
                        uiState = uiState,
                        onOpenDrawer = openDrawer,
                        onToggleItem = viewModel::toggleItem,
                        onOpenEditItem = { item -> navController.navigate("edit/${item.id}") },
                        onAddClick = { navController.navigate("add/${RecordType.SHOPPING.name}") }
                    )
                }

                composable(TopLevelDestination.TASKS.route) {
                    TaskListScreen(
                        uiState = uiState,
                        onOpenDrawer = openDrawer,
                        onToggleItem = viewModel::toggleItem,
                        onOpenEditItem = { item -> navController.navigate("edit/${item.id}") },
                        onAddClick = { navController.navigate("add/${RecordType.TASK.name}") }
                    )
                }

                composable(TopLevelDestination.REIMBURSEMENTS.route) {
                    ReimbursementListScreen(
                        uiState = uiState,
                        receiptUrlProvider = viewModel::receiptUrl,
                        onOpenDrawer = openDrawer,
                        onMarkStatus = viewModel::updateReimbursementStatus,
                        onDeleteReimbursement = viewModel::deleteReimbursement,
                        onAddClick = { navController.navigate("add/${RecordType.REIMBURSEMENT.name}") }
                    )
                }

                composable(TopLevelDestination.SETTINGS.route) {
                    SettingsScreen(
                        uiState = uiState,
                        onOpenDrawer = openDrawer,
                        onUpdateSettings = viewModel::updateSettings,
                        onUpdateThemeConfig = viewModel::updateThemeConfig,
                        onUpdateServerUrl = viewModel::updateServerUrl,
                        onLogout = viewModel::logout
                    )
                }

                composable(
                    route = "add/{type}",
                    arguments = listOf(navArgument("type") { type = NavType.StringType })
                ) { entry ->
                    val rawType = entry.arguments?.getString("type") ?: RecordType.SHOPPING.name
                    val initialType = runCatching { RecordType.valueOf(rawType) }.getOrDefault(RecordType.SHOPPING)
                    AddRecordScreen(
                        initialType = initialType,
                        uiState = uiState,
                        onBack = { navController.popBackStack() },
                        onSaveItem = { kind, title, qty, notes, urgent, alertGeo, reminder, reminderAt, timerMin, assigneeId ->
                            viewModel.createItem(
                                kind = kind,
                                title = title,
                                quantityOrSubtitle = qty,
                                notes = notes,
                                urgent = urgent,
                                alertAtSupermarket = alertGeo,
                                reminderTime = reminder,
                                reminderAt = reminderAt,
                                timerMinutes = timerMin,
                                assignedToUserId = assigneeId,
                                onSuccess = { navController.popBackStack() }
                            )
                        },
                        onSaveReimbursement = { desc, notes, recipientId, filename, mime, base64 ->
                            viewModel.createReimbursement(
                                description = desc,
                                notes = notes,
                                recipientUserId = recipientId,
                                receiptFilename = filename,
                                receiptMime = mime,
                                receiptBase64 = base64,
                                onSuccess = { navController.popBackStack() }
                            )
                        }
                    )
                }

                composable(
                    route = "edit/{itemId}",
                    arguments = listOf(navArgument("itemId") { type = NavType.LongType })
                ) { entry ->
                    val itemId = entry.arguments?.getLong("itemId") ?: -1L
                    val item = uiState.items.firstOrNull { it.id == itemId }
                    if (item == null) {
                        LaunchedEffect(itemId) { navController.popBackStack() }
                    } else {
                        EditItemScreen(
                            item = item,
                            uiState = uiState,
                            onBack = { navController.popBackStack() },
                            onSave = { id, title, qty, notes, urgent, alertGeo, reminder, reminderAt, timerMin, assigneeId ->
                                viewModel.updateItem(
                                    id = id,
                                    title = title,
                                    quantityOrSubtitle = qty,
                                    notes = notes,
                                    urgent = urgent,
                                    alertAtSupermarket = alertGeo,
                                    reminderTime = reminder,
                                    reminderAt = reminderAt,
                                    timerMinutes = timerMin,
                                    assignedToUserId = assigneeId,
                                    onSuccess = { navController.popBackStack() }
                                )
                            },
                            onDelete = { id ->
                                viewModel.deleteItem(id) { navController.popBackStack() }
                            }
                        )
                    }
                }
            }
        }
    }
}
