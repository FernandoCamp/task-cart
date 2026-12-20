package com.homecore.taskcart.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleStartEffect
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.homecore.taskcart.data.model.RecordType
import com.homecore.taskcart.data.model.TaskCartStreamCategory
import com.homecore.taskcart.ui.components.TaskCartBottomBar
import com.homecore.taskcart.ui.components.TaskCartExpressiveFabMenu
import com.homecore.taskcart.ui.components.TaskCartVoiceMicButton
import com.homecore.taskcart.ui.components.TopLevelDestination
import com.homecore.taskcart.ui.screens.AddRecordScreen
import com.homecore.taskcart.ui.screens.EditItemBottomSheet
import com.homecore.taskcart.ui.screens.EditItemScreen
import com.homecore.taskcart.ui.screens.LoginScreen
import com.homecore.taskcart.ui.screens.ReimbursementListScreen
import com.homecore.taskcart.ui.screens.SettingsScreen
import com.homecore.taskcart.ui.screens.ShoppingListScreen
import com.homecore.taskcart.ui.screens.TaskListScreen
import kotlinx.coroutines.launch

private const val SCREEN_TRANSITION_DURATION_MS = 150
private const val MAIN_ROUTE = "main"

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
                    isRedirectingSso = uiState.isRedirectingSso,
                    isExchangingSso = uiState.isExchangingSso,
                    errorMessage = uiState.errorMessage,
                    onStartBrowserSso = viewModel::initiateBrowserSso,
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
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route ?: MAIN_ROUTE

    val pagerState = rememberPagerState(initialPage = TopLevelDestination.TASKS.ordinal) {
        TopLevelDestination.entries.size
    }
    val coroutineScope = rememberCoroutineScope()

    var fabMenuExpanded by remember { mutableStateOf(false) }
    var editingItemId by remember { mutableStateOf<Long?>(null) }
    var activeAssistReimbursement by remember { mutableStateOf<PendingAssistReimbursement?>(null) }
    var bottomBarVisible by remember { mutableStateOf(true) }
    var bottomBarHeightPx by remember { mutableIntStateOf(0) }
    var accumulatedDy by remember { mutableFloatStateOf(0f) }

    val density = LocalDensity.current
    val navBarBottomDp = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val scrollThresholdPx = with(density) { 12.dp.toPx() }

    LaunchedEffect(currentRoute, pagerState.currentPage) {
        fabMenuExpanded = false
        bottomBarVisible = true
        accumulatedDy = 0f
    }

    LaunchedEffect(fabMenuExpanded) {
        if (fabMenuExpanded) {
            bottomBarVisible = true
            accumulatedDy = 0f
        }
    }

    val isMainRoute = currentRoute == MAIN_ROUTE
    val currentDestination = TopLevelDestination.entries.getOrElse(pagerState.currentPage) {
        TopLevelDestination.TASKS
    }
    val settledDestination = TopLevelDestination.entries.getOrElse(pagerState.settledPage) {
        TopLevelDestination.TASKS
    }

    LaunchedEffect(uiState.pendingAssistReimbursement) {
        val pending = uiState.pendingAssistReimbursement ?: return@LaunchedEffect
        activeAssistReimbursement = pending
        viewModel.consumeAssistReimbursement()
        fabMenuExpanded = false
        navController.navigate("add/${RecordType.REIMBURSEMENT.name}")
    }

    LaunchedEffect(settledDestination) {
        viewModel.setActiveCategory(settledDestination.toStreamCategory())
    }

    LifecycleStartEffect(viewModel) {
        viewModel.setAppForeground(true)
        onStopOrDispose {
            viewModel.setAppForeground(false)
        }
    }

    val isTopLevelRoute = isMainRoute
    val showFabMenu = isMainRoute && currentDestination != TopLevelDestination.SETTINGS

    val currentIsTopLevel by rememberUpdatedState(isTopLevelRoute)
    val currentFabExpanded by rememberUpdatedState(fabMenuExpanded)

    val bottomBarScrollConnection = remember(scrollThresholdPx) {
        object : NestedScrollConnection {
            override fun onPostScroll(
                consumed: Offset,
                available: Offset,
                source: NestedScrollSource
            ): Offset {
                if (!currentIsTopLevel || currentFabExpanded) return Offset.Zero
                val dy = consumed.y
                if ((dy < 0f && accumulatedDy > 0f) || (dy > 0f && accumulatedDy < 0f)) {
                    accumulatedDy = 0f
                }
                accumulatedDy += dy
                if (accumulatedDy <= -scrollThresholdPx) {
                    bottomBarVisible = false
                    accumulatedDy = 0f
                } else if (accumulatedDy >= scrollThresholdPx || (available.y >= scrollThresholdPx && dy >= 0f)) {
                    bottomBarVisible = true
                    accumulatedDy = 0f
                }
                return Offset.Zero
            }
        }
    }

    val measuredBottomBarDp = with(density) { bottomBarHeightPx.toDp() }
    val effectiveBottomBarDp = if (measuredBottomBarDp > 0.dp) measuredBottomBarDp else 72.dp + navBarBottomDp
    val animatedBottomInset by animateDpAsState(
        targetValue = if (isTopLevelRoute && bottomBarVisible) effectiveBottomBarDp else navBarBottomDp,
        animationSpec = tween(durationMillis = SCREEN_TRANSITION_DURATION_MS),
        label = "bottomBarInset"
    )

    BackHandler(enabled = isMainRoute && !fabMenuExpanded && pagerState.currentPage != TopLevelDestination.TASKS.ordinal) {
        coroutineScope.launch {
            pagerState.animateScrollToPage(
                page = TopLevelDestination.TASKS.ordinal,
                animationSpec = tween(durationMillis = SCREEN_TRANSITION_DURATION_MS)
            )
        }
    }

    val navigateToTopLevel: (TopLevelDestination) -> Unit = { dest ->
        fabMenuExpanded = false
        bottomBarVisible = true
        accumulatedDy = 0f
        if (!isMainRoute) {
            navController.popBackStack(MAIN_ROUTE, inclusive = false)
        }
        coroutineScope.launch {
            pagerState.animateScrollToPage(
                page = dest.ordinal,
                animationSpec = tween(durationMillis = SCREEN_TRANSITION_DURATION_MS)
            )
        }
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.surface,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        snackbarHost = {
            SnackbarHost(
                hostState = snackbarHostState,
                modifier = Modifier.padding(bottom = animatedBottomInset)
            )
        }
    ) { outerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(outerPadding)
                .nestedScroll(bottomBarScrollConnection)
        ) {
            NavHost(
                navController = navController,
                startDestination = MAIN_ROUTE,
                modifier = Modifier.fillMaxSize(),
                enterTransition = { fadeIn(animationSpec = tween(SCREEN_TRANSITION_DURATION_MS)) },
                exitTransition = { fadeOut(animationSpec = tween(SCREEN_TRANSITION_DURATION_MS)) },
                popEnterTransition = { fadeIn(animationSpec = tween(SCREEN_TRANSITION_DURATION_MS)) },
                popExitTransition = { fadeOut(animationSpec = tween(SCREEN_TRANSITION_DURATION_MS)) }
            ) {
                composable(MAIN_ROUTE) {
                    HorizontalPager(
                        state = pagerState,
                        userScrollEnabled = !fabMenuExpanded,
                        modifier = Modifier.fillMaxSize()
                    ) { page ->
                        when (TopLevelDestination.entries[page]) {
                            TopLevelDestination.TASKS -> TaskListScreen(
                                uiState = uiState,
                                onToggleItem = viewModel::toggleItem,
                                onOpenEditItem = { item -> editingItemId = item.id }
                            )

                            TopLevelDestination.SHOPPING -> ShoppingListScreen(
                                uiState = uiState,
                                onToggleItem = viewModel::toggleItem,
                                onOpenEditItem = { item -> editingItemId = item.id }
                            )

                            TopLevelDestination.REIMBURSEMENTS -> ReimbursementListScreen(
                                uiState = uiState,
                                receiptUrlProvider = viewModel::receiptUrl,
                                onMarkStatus = viewModel::updateReimbursementStatus,
                                onDeleteReimbursement = viewModel::deleteReimbursement
                            )

                            TopLevelDestination.SETTINGS -> SettingsScreen(
                                uiState = uiState,
                                onUpdateSettings = viewModel::updateSettings,
                                onUpdateThemeConfig = viewModel::updateThemeConfig,
                                onUpdateServerUrl = viewModel::updateServerUrl,
                                onUpdateAssistDefaultHour = viewModel::updateAssistDefaultHour,
                                onUpdateAssistModelUrl = viewModel::updateAssistModelUrl,
                                onUpdateAssistAutoDownload = viewModel::updateAssistAutoDownload,
                                onRefreshAssistHealth = viewModel::refreshAssistHealth,
                                onLogout = viewModel::logout
                            )
                        }
                    }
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
                        pendingAssistReimbursement = if (initialType == RecordType.REIMBURSEMENT) {
                            activeAssistReimbursement
                        } else {
                            null
                        },
                        onBack = {
                            activeAssistReimbursement = null
                            navController.popBackStack()
                        },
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
                                onSuccess = {
                                    activeAssistReimbursement = null
                                    navController.popBackStack()
                                }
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

            if (showFabMenu) {
                TaskCartExpressiveFabMenu(
                    expanded = fabMenuExpanded,
                    onExpandedChange = { expanded ->
                        if (expanded) bottomBarVisible = true
                        fabMenuExpanded = expanded
                    },
                    onSelectType = { type ->
                        navController.navigate("add/${type.name}")
                    },
                    bottomPadding = animatedBottomInset + 16.dp
                )

                // Microfone flutuante no meio inferior (na mesma linha do FAB +). Segurar = ouvir.
                TaskCartVoiceMicButton(
                    visible = !fabMenuExpanded,
                    bottomPadding = animatedBottomInset + 16.dp,
                    isProcessing = uiState.isProcessingVoice,
                    processingLabel = uiState.voiceStatusLabel,
                    onCaptured = { capture ->
                        viewModel.submitVoiceCapture(capture.file)
                    },
                    onMessage = { msg ->
                        coroutineScope.launch { snackbarHostState.showSnackbar(msg) }
                    }
                )
            }

            AnimatedVisibility(
                visible = isTopLevelRoute && bottomBarVisible,
                enter = slideInVertically(animationSpec = tween(SCREEN_TRANSITION_DURATION_MS)) { it },
                exit = slideOutVertically(animationSpec = tween(SCREEN_TRANSITION_DURATION_MS)) { it },
                modifier = Modifier.align(Alignment.BottomCenter)
            ) {
                TaskCartBottomBar(
                    currentDestination = currentDestination,
                    onNavigate = navigateToTopLevel,
                    modifier = Modifier.onSizeChanged { size ->
                        if (size.height > 0) bottomBarHeightPx = size.height
                    }
                )
            }
        }
    }

    val editingItem = editingItemId?.let { id -> uiState.items.firstOrNull { it.id == id } }
    LaunchedEffect(editingItemId, editingItem) {
        if (editingItemId != null && editingItem == null) {
            editingItemId = null
        }
    }
    if (editingItem != null) {
        EditItemBottomSheet(
            item = editingItem,
            uiState = uiState,
            onDismiss = { editingItemId = null },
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
                    onSuccess = { editingItemId = null }
                )
            },
            onDelete = { id ->
                viewModel.deleteItem(id) { editingItemId = null }
            }
        )
    }
}

private fun TopLevelDestination.toStreamCategory(): TaskCartStreamCategory = when (this) {
    TopLevelDestination.TASKS -> TaskCartStreamCategory.TASKS
    TopLevelDestination.SHOPPING -> TaskCartStreamCategory.SHOPPING
    TopLevelDestination.REIMBURSEMENTS -> TaskCartStreamCategory.REIMBURSEMENTS
    TopLevelDestination.SETTINGS -> TaskCartStreamCategory.SETTINGS
}
