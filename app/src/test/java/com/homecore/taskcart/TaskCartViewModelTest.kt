package com.homecore.taskcart

import com.homecore.taskcart.data.local.SessionPreferences
import com.homecore.taskcart.data.local.StoredSession
import com.homecore.taskcart.data.model.AssistStreamResult
import com.homecore.taskcart.data.model.CreateItemRequest
import com.homecore.taskcart.data.model.VoiceAsyncAcceptedResponse
import com.homecore.taskcart.data.model.CreateReimbursementRequest
import com.homecore.taskcart.data.model.ItemKind
import com.homecore.taskcart.data.model.ReimbursementStatus
import com.homecore.taskcart.data.model.TaskCartItem
import com.homecore.taskcart.data.model.TaskCartReimbursement
import com.homecore.taskcart.data.model.TaskCartSettings
import com.homecore.taskcart.data.model.TaskCartStreamCategory
import com.homecore.taskcart.data.model.TaskCartStreamEvent
import com.homecore.taskcart.data.model.TaskCartUser
import com.homecore.taskcart.data.model.UpdateItemRequest
import com.homecore.taskcart.data.remote.PkceSession
import com.homecore.taskcart.data.remote.SyncDelta
import com.homecore.taskcart.data.remote.UnauthorizedException
import com.homecore.taskcart.data.repository.TaskCartRepository
import com.homecore.taskcart.notifications.ReminderScheduler
import com.homecore.taskcart.ui.TaskCartViewModel
import com.homecore.taskcart.ui.theme.AppThemeColor
import com.homecore.taskcart.ui.theme.AppThemeMode
import com.homecore.taskcart.ui.theme.AppThemeStyle
import com.homecore.taskcart.ui.theme.ThemeConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class TaskCartViewModelTest {

    private val testDispatcher = StandardTestDispatcher()

    private val fernando = TaskCartUser(
        id = 1L,
        email = "fernandocampanatevieira@gmail.com",
        displayName = "Fernando",
        initial = "F",
        role = "admin"
    )
    private val cristhinne = TaskCartUser(
        id = 3L,
        email = "cristhinneg@gmail.com",
        displayName = "Cristhinne",
        initial = "C",
        role = "user"
    )

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private fun kotlinx.coroutines.test.TestScope.authenticateViaSso(
        vm: TaskCartViewModel,
        serverUrl: String = SessionPreferences.DEFAULT_EXTERNAL_URL
    ) {
        vm.initiateBrowserSso(serverUrl)
        advanceUntilIdle()
        val authUrl = vm.uiState.value.pendingBrowserAuthUrl!!
        val state = authUrl.substringAfter("state=").substringBefore("&")
        vm.handleAuthCallback("taskcart://auth/callback?code=sso_code_ok&state=$state")
        advanceUntilIdle()
    }

    @Test
    fun login_loadsRealDatabaseUsersAndInitialData() = runTest(testDispatcher) {
        val repo = InMemoryFakeRepository(listOf(fernando, cristhinne))
        val vm = TaskCartViewModel(
            repository = repo,
            reminderScheduler = null,
            enablePolling = false,
            autoRestoreSession = false
        )

        authenticateViaSso(vm)

        val state = vm.uiState.value
        assertTrue(state.isAuthenticated)
        assertEquals("Fernando", state.currentUser?.displayName)
        assertEquals(2, state.users.size)
        assertEquals(listOf("Fernando", "Cristhinne"), state.users.map { it.displayName })
        assertEquals(2, state.items.size)
        assertEquals(1, state.reimbursements.size)
    }

    @Test
    fun incrementalPolling_handlesNoChangesAndMergesDeltaUpdates() = runTest(testDispatcher) {
        val repo = InMemoryFakeRepository(listOf(fernando, cristhinne))
        val vm = TaskCartViewModel(
            repository = repo,
            reminderScheduler = null,
            enablePolling = false,
            autoRestoreSession = false
        )

        authenticateViaSso(vm)

        // First poll returns NoChanges (HTTP 200 empty body)
        repo.nextItemsDelta = SyncDelta.NoChanges
        repo.nextReimbDelta = SyncDelta.NoChanges
        vm.pollUpdatesOnce()
        assertEquals(2, vm.uiState.value.items.size)
        assertNotNull(repo.lastCapturedSince)

        // Second poll returns 1 new item
        val deltaItem = TaskCartItem(
            id = 99L,
            kind = ItemKind.SHOPPING,
            title = "Azeite Extra Virgem",
            quantityOrSubtitle = "500 ml",
            createdByUserId = cristhinne.id,
            assignedToUserId = fernando.id,
            createdAt = "2026-12-14T12:00:00Z",
            updatedAt = "2026-12-14T12:00:00Z"
        )
        repo.nextItemsDelta = SyncDelta.Updates(listOf(deltaItem), "2026-12-14T12:00:01Z")
        vm.pollUpdatesOnce()
        assertEquals(3, vm.uiState.value.items.size)
        assertTrue(vm.uiState.value.items.any { it.id == 99L && it.title == "Azeite Extra Virgem" })
    }

    @Test
    fun createToggleDeleteItem_andScheduleDateTimeReminderForTasksAndShopping() = runTest(testDispatcher) {
        val repo = InMemoryFakeRepository(listOf(fernando, cristhinne))
        val scheduler = FakeScheduler()
        val vm = TaskCartViewModel(
            repository = repo,
            reminderScheduler = scheduler,
            enablePolling = false,
            autoRestoreSession = false
        )

        authenticateViaSso(vm)

        val futureIso = java.time.Instant.now().plusSeconds(3600).toString()
        var createdTaskOk = false
        vm.createItem(
            kind = ItemKind.TASK,
            title = "Ligar para o pet shop",
            quantityOrSubtitle = "",
            notes = "Agendar tosa",
            urgent = true,
            alertAtSupermarket = false,
            reminderTime = "20/12/2026 14:30",
            reminderAt = futureIso,
            timerMinutes = null,
            assignedToUserId = cristhinne.id,
            onSuccess = { createdTaskOk = true }
        )
        advanceUntilIdle()
        assertTrue(createdTaskOk)
        assertEquals(1, scheduler.scheduledItems.size)
        assertEquals(ItemKind.TASK, scheduler.scheduledItems.first().second)

        var createdShopOk = false
        vm.createItem(
            kind = ItemKind.SHOPPING,
            title = "Pão artesanal",
            quantityOrSubtitle = "2 un",
            notes = "",
            urgent = false,
            alertAtSupermarket = true,
            reminderTime = "20/12/2026 18:00",
            reminderAt = futureIso,
            timerMinutes = null,
            assignedToUserId = fernando.id,
            onSuccess = { createdShopOk = true }
        )
        advanceUntilIdle()
        assertTrue(createdShopOk)
        assertEquals(2, scheduler.scheduledItems.size)
        assertEquals(ItemKind.SHOPPING, scheduler.scheduledItems.last().second)

        val createdItem = vm.uiState.value.items.first { it.title == "Ligar para o pet shop" }
        vm.toggleItem(createdItem)
        advanceUntilIdle()
        assertTrue(vm.uiState.value.items.first { it.id == createdItem.id }.completed)
        assertTrue(scheduler.cancelledIds.contains(createdItem.id))

        var deletedOk = false
        vm.deleteItem(createdItem.id) { deletedOk = true }
        advanceUntilIdle()
        assertTrue(deletedOk)
        assertFalse(vm.uiState.value.items.any { it.id == createdItem.id })
    }

    @Test
    fun updateThemeConfig_persistsAndSurvivesLogout() = runTest(testDispatcher) {
        val repo = InMemoryFakeRepository(listOf(fernando, cristhinne))
        val scheduler = FakeScheduler()
        val vm = TaskCartViewModel(
            repository = repo,
            reminderScheduler = scheduler,
            enablePolling = false,
            autoRestoreSession = false
        )

        authenticateViaSso(vm)

        val customTheme = ThemeConfig(
            style = AppThemeStyle.HEARTH,
            color = AppThemeColor.TERRACOTTA,
            mode = AppThemeMode.LIGHT
        )
        vm.updateThemeConfig(customTheme)
        advanceUntilIdle()
        assertEquals(customTheme, vm.uiState.value.themeConfig)
        assertEquals(customTheme, repo.getStoredSession().themeConfig)

        vm.logout()
        advanceUntilIdle()
        assertFalse(vm.uiState.value.isAuthenticated)
        assertEquals(customTheme, vm.uiState.value.themeConfig)
    }

    @Test
    fun reimbursementCreation_rejectsEmptyReceiptAndUpdatesSettings() = runTest(testDispatcher) {
        val repo = InMemoryFakeRepository(listOf(fernando, cristhinne))
        val scheduler = FakeScheduler()
        val vm = TaskCartViewModel(
            repository = repo,
            reminderScheduler = scheduler,
            enablePolling = false,
            autoRestoreSession = false
        )

        authenticateViaSso(vm)

        var called = false
        vm.createReimbursement(
            description = "Farmácia",
            notes = "",
            recipientUserId = fernando.id,
            receiptFilename = "nota.jpg",
            receiptMime = "image/jpeg",
            receiptBase64 = "",
            onSuccess = { called = true }
        )
        advanceUntilIdle()
        assertFalse(called)
        assertEquals("Anexe a foto do comprovante", vm.uiState.value.snackbarMessage)

        vm.createReimbursement(
            description = "Farmácia",
            notes = "Remédio",
            recipientUserId = fernando.id,
            receiptFilename = "nota.jpg",
            receiptMime = "image/jpeg",
            receiptBase64 = "AQID",
            onSuccess = { called = true }
        )
        advanceUntilIdle()
        assertTrue(called)
        assertEquals(2, vm.uiState.value.reimbursements.size)

        vm.updateSettings(
            TaskCartSettings(
                backgroundGeofenceEnabled = false,
                taskTimerAlertsEnabled = true,
                supermarketRadiusMeters = 500,
                dailyPushEnabled = false
            )
        )
        advanceUntilIdle()
        assertEquals(500, vm.uiState.value.settings.supermarketRadiusMeters)
        assertFalse(vm.uiState.value.settings.backgroundGeofenceEnabled)
        assertEquals(false to 500, scheduler.lastLocationSync)
    }

    @Test
    fun browserSso_defaultsToKazooieAndHandlesCallbackAndStateMismatch() = runTest(testDispatcher) {
        val repo = InMemoryFakeRepository(listOf(fernando, cristhinne))
        val vm = TaskCartViewModel(
            repository = repo,
            reminderScheduler = null,
            enablePolling = false,
            autoRestoreSession = true,
            autoRedirectSso = true
        )

        advanceUntilIdle()
        val authUrl = vm.uiState.value.pendingBrowserAuthUrl
        assertNotNull(authUrl)
        assertTrue(authUrl!!.startsWith("${SessionPreferences.DEFAULT_EXTERNAL_URL}/api/taskcart/auth/start?"))

        val state = authUrl.substringAfter("state=").substringBefore("&")
        vm.consumeBrowserAuthUrl()
        assertEquals(null, vm.uiState.value.pendingBrowserAuthUrl)

        // State mismatch must reject and keep unauthenticated
        vm.handleAuthCallback("taskcart://auth/callback?code=sso_code&state=wrong_state")
        advanceUntilIdle()
        assertFalse(vm.uiState.value.isAuthenticated)
        assertNotNull(vm.uiState.value.errorMessage)

        // Re-initiate SSO and supply matching state
        vm.initiateBrowserSso()
        advanceUntilIdle()
        val authUrl2 = vm.uiState.value.pendingBrowserAuthUrl!!
        val state2 = authUrl2.substringAfter("state=").substringBefore("&")
        vm.handleAuthCallback("taskcart://auth/callback?code=sso_code_ok&state=$state2")
        advanceUntilIdle()

        assertTrue(vm.uiState.value.isAuthenticated)
        assertEquals("Fernando", vm.uiState.value.currentUser?.displayName)
        assertEquals(2, vm.uiState.value.users.size)
    }

    @Test
    fun coldStartWithStalePendingSso_stillAutoRedirects_andCancelClearsFlag() = runTest(testDispatcher) {
        val repo = InMemoryFakeRepository(listOf(fernando, cristhinne))
        repo.savePendingSso(
            PkceSession(
                state = "stale_state",
                codeVerifier = "dBjftJeZ4CVP-mB92K27uhbUJU1p1r_wW1gFWFOEjXk",
                codeChallenge = "E9Melhoa2OwvFrEMTJguCHaoeK1t8URWbuGJSstw-cM",
                serverUrl = "http://192.168.0.56:8090"
            )
        )
        val vm = TaskCartViewModel(
            repository = repo,
            reminderScheduler = null,
            enablePolling = false,
            autoRestoreSession = true,
            autoRedirectSso = true
        )

        advanceUntilIdle()
        assertTrue(vm.uiState.value.isRedirectingSso)
        val authUrl = vm.uiState.value.pendingBrowserAuthUrl
        assertNotNull(authUrl)
        assertTrue(authUrl!!.startsWith("${SessionPreferences.DEFAULT_EXTERNAL_URL}/api/taskcart/auth/start?"))

        vm.consumeBrowserAuthUrl()
        vm.onBrowserAuthCancelledByUser()
        assertFalse(vm.uiState.value.isRedirectingSso)
        assertFalse(vm.uiState.value.isAuthenticated)
    }

    @Test
    fun sseCategoryStream_switchesCategoriesAppliesDeltasAndRespectsForeground() = runTest(testDispatcher) {
        val repo = InMemoryFakeRepository(listOf(fernando, cristhinne))
        val scheduler = FakeScheduler()
        val vm = TaskCartViewModel(
            repository = repo,
            reminderScheduler = scheduler,
            enablePolling = true,
            autoRestoreSession = false
        )

        authenticateViaSso(vm)
        runCurrent()

        // Default active category is TASKS
        assertEquals(listOf(TaskCartStreamCategory.TASKS), repo.requestedCategories)
        assertEquals(1, repo.activeStreamCount)

        // Emit snapshot for TASKS replacing task 2 with task 50 while preserving shopping item 1
        val newTask = TaskCartItem(
            id = 50L,
            kind = ItemKind.TASK,
            title = "Nova tarefa via SSE",
            reminderAt = java.time.Instant.now().plusSeconds(7200).toString(),
            createdByUserId = cristhinne.id,
            assignedToUserId = fernando.id,
            createdAt = "2026-12-15T00:00:00Z",
            updatedAt = "2026-12-15T00:00:00Z"
        )
        repo.streamEvents.emit(
            TaskCartStreamEvent(
                category = "tasks",
                serverTime = "2026-12-15T00:00:01Z",
                incremental = false,
                items = listOf(newTask)
            )
        )
        runCurrent()

        assertTrue(vm.uiState.value.items.any { it.id == 1L && it.kind == ItemKind.SHOPPING })
        assertTrue(vm.uiState.value.items.any { it.id == 50L && it.kind == ItemKind.TASK })
        assertFalse(vm.uiState.value.items.any { it.id == 2L })
        assertTrue(scheduler.cancelledIds.contains(2L))
        assertTrue(scheduler.scheduledItems.any { it.first == 50L })

        // Incremental deletion on TASKS removes item 50 and cancels reminder
        repo.streamEvents.emit(
            TaskCartStreamEvent(
                category = "tasks",
                serverTime = "2026-12-15T00:00:02Z",
                incremental = true,
                deletedItemIds = listOf(50L)
            )
        )
        runCurrent()
        assertFalse(vm.uiState.value.items.any { it.id == 50L })
        assertTrue(scheduler.cancelledIds.contains(50L))

        // Switch to SHOPPING -> old stream cancelled, new SHOPPING stream opened
        vm.setActiveCategory(TaskCartStreamCategory.SHOPPING)
        runCurrent()
        assertEquals(
            listOf(TaskCartStreamCategory.TASKS, TaskCartStreamCategory.SHOPPING),
            repo.requestedCategories
        )
        assertEquals(1, repo.activeStreamCount)

        // Stale event for "tasks" while on "shopping" is ignored
        repo.streamEvents.emit(
            TaskCartStreamEvent(
                category = "tasks",
                serverTime = "2026-12-15T00:00:03Z",
                incremental = true,
                items = listOf(newTask)
            )
        )
        runCurrent()
        assertFalse(vm.uiState.value.items.any { it.id == 50L })

        // Switch to REIMBURSEMENTS and apply update
        vm.setActiveCategory(TaskCartStreamCategory.REIMBURSEMENTS)
        runCurrent()
        val updatedReimb = TaskCartReimbursement(
            id = 10L,
            title = "Conta de internet",
            description = "Fatura mensal",
            status = ReimbursementStatus.PAID,
            createdByUserId = fernando.id,
            recipientUserId = cristhinne.id,
            createdAt = "2026-12-14T09:00:00Z",
            updatedAt = "2026-12-15T00:00:04Z"
        )
        repo.streamEvents.emit(
            TaskCartStreamEvent(
                category = "reimbursements",
                serverTime = "2026-12-15T00:00:04Z",
                incremental = true,
                reimbursements = listOf(updatedReimb)
            )
        )
        runCurrent()
        assertEquals(ReimbursementStatus.PAID, vm.uiState.value.reimbursements.first { it.id == 10L }.status)

        // Switch to SETTINGS and apply update -> caches settings
        vm.setActiveCategory(TaskCartStreamCategory.SETTINGS)
        runCurrent()
        val newSettings = TaskCartSettings(
            backgroundGeofenceEnabled = false,
            taskTimerAlertsEnabled = true,
            supermarketRadiusMeters = 750,
            dailyPushEnabled = false
        )
        repo.streamEvents.emit(
            TaskCartStreamEvent(
                category = "settings",
                serverTime = "2026-12-15T00:00:05Z",
                settings = newSettings
            )
        )
        runCurrent()
        assertEquals(750, vm.uiState.value.settings.supermarketRadiusMeters)
        assertEquals(750, repo.cachedSettingsCount)

        // Backgrounding closes active stream; foregrounding reopens it
        vm.setAppForeground(false)
        runCurrent()
        assertEquals(0, repo.activeStreamCount)

        vm.setAppForeground(true)
        runCurrent()
        assertEquals(1, repo.activeStreamCount)
        assertEquals(TaskCartStreamCategory.SETTINGS, repo.requestedCategories.last())

        vm.logout()
        advanceUntilIdle()
        assertEquals(0, repo.activeStreamCount)
    }

    @Test
    fun sseCategoryStream_unauthorizedTriggersLogout() = runTest(testDispatcher) {
        val repo = InMemoryFakeRepository(listOf(fernando, cristhinne))
        repo.streamError = UnauthorizedException("Token expirado")
        val vm = TaskCartViewModel(
            repository = repo,
            reminderScheduler = null,
            enablePolling = true,
            autoRestoreSession = false,
            autoRedirectSso = false
        )

        authenticateViaSso(vm)
        advanceUntilIdle()

        assertFalse(vm.uiState.value.isAuthenticated)
        assertEquals("Token expirado", vm.uiState.value.errorMessage)
        assertEquals(0, repo.activeStreamCount)
    }

    @Test
    fun urgentShoppingItem_createdSortedFirstAndToggledViaUpdate() = runTest(testDispatcher) {
        val repo = InMemoryFakeRepository(listOf(fernando, cristhinne))
        val vm = TaskCartViewModel(
            repository = repo,
            reminderScheduler = null,
            enablePolling = false,
            autoRestoreSession = false
        )

        authenticateViaSso(vm)

        var createdOk = false
        vm.createItem(
            kind = ItemKind.SHOPPING,
            title = "Leite sem lactose",
            quantityOrSubtitle = "2 L",
            notes = "",
            urgent = true,
            alertAtSupermarket = true,
            reminderTime = null,
            reminderAt = null,
            timerMinutes = null,
            assignedToUserId = fernando.id,
            onSuccess = { createdOk = true }
        )
        advanceUntilIdle()
        assertTrue(createdOk)

        val pendingShoppingAfterCreate = vm.uiState.value.items.filter {
            it.kind == ItemKind.SHOPPING && !it.completed
        }
        assertEquals(2, pendingShoppingAfterCreate.size)
        assertEquals("Leite sem lactose", pendingShoppingAfterCreate.first().title)
        assertTrue(pendingShoppingAfterCreate.first().urgent)

        val created = pendingShoppingAfterCreate.first()
        var updatedOk = false
        vm.updateItem(
            id = created.id,
            title = created.title,
            quantityOrSubtitle = created.quantityOrSubtitle,
            notes = created.notes,
            urgent = false,
            alertAtSupermarket = created.alertAtSupermarket,
            reminderTime = created.reminderTime,
            reminderAt = created.reminderAt,
            timerMinutes = created.timerMinutes,
            assignedToUserId = created.assignedToUserId,
            onSuccess = { updatedOk = true }
        )
        advanceUntilIdle()
        assertTrue(updatedOk)

        val storedAfterUnset = vm.uiState.value.items.first { it.id == created.id }
        assertFalse(storedAfterUnset.urgent)

        var reUrgentOk = false
        vm.updateItem(
            id = created.id,
            title = created.title,
            quantityOrSubtitle = created.quantityOrSubtitle,
            notes = "Pegar 2 caixas da marca Parmalat",
            urgent = true,
            alertAtSupermarket = created.alertAtSupermarket,
            reminderTime = created.reminderTime,
            reminderAt = created.reminderAt,
            timerMinutes = created.timerMinutes,
            assignedToUserId = created.assignedToUserId,
            onSuccess = { reUrgentOk = true }
        )
        advanceUntilIdle()
        assertTrue(reUrgentOk)

        val pendingShoppingAfterReUrgent = vm.uiState.value.items.filter {
            it.kind == ItemKind.SHOPPING && !it.completed
        }
        assertEquals(created.id, pendingShoppingAfterReUrgent.first().id)
        assertTrue(pendingShoppingAfterReUrgent.first().urgent)
        assertEquals("Pegar 2 caixas da marca Parmalat", pendingShoppingAfterReUrgent.first().notes)
    }

    @Test
    fun updateItem_editsAllFieldsForShoppingAndTaskItems() = runTest(testDispatcher) {
        val repo = InMemoryFakeRepository(listOf(fernando, cristhinne))
        val scheduler = FakeScheduler()
        val vm = TaskCartViewModel(
            repository = repo,
            reminderScheduler = scheduler,
            enablePolling = false,
            autoRestoreSession = false
        )

        authenticateViaSso(vm)

        val futureIso = java.time.Instant.now().plusSeconds(7200).toString()

        // 1. Shopping item: create with quantity "1", edit every field, then clear optional fields
        var shopCreatedOk = false
        vm.createItem(
            kind = ItemKind.SHOPPING,
            title = "Sabão da lava louças",
            quantityOrSubtitle = "1",
            notes = "",
            urgent = false,
            alertAtSupermarket = true,
            reminderTime = null,
            reminderAt = null,
            timerMinutes = null,
            assignedToUserId = null,
            onSuccess = { shopCreatedOk = true }
        )
        advanceUntilIdle()
        assertTrue(shopCreatedOk)

        val shoppingItem = vm.uiState.value.items.first { it.title == "Sabão da lava louças" }
        assertEquals("1", shoppingItem.quantityOrSubtitle)

        var shopUpdatedOk = false
        vm.updateItem(
            id = shoppingItem.id,
            title = "Sabão líquido lava louças",
            quantityOrSubtitle = "3 un",
            notes = "Finish Powerball",
            urgent = true,
            alertAtSupermarket = false,
            reminderTime = "20/12/2026 19:00",
            reminderAt = futureIso,
            timerMinutes = null,
            assignedToUserId = cristhinne.id,
            onSuccess = { shopUpdatedOk = true }
        )
        advanceUntilIdle()
        assertTrue(shopUpdatedOk)

        val editedShop = vm.uiState.value.items.first { it.id == shoppingItem.id }
        assertEquals("Sabão líquido lava louças", editedShop.title)
        assertEquals("3 un", editedShop.quantityOrSubtitle)
        assertEquals("Finish Powerball", editedShop.notes)
        assertTrue(editedShop.urgent)
        assertFalse(editedShop.alertAtSupermarket)
        assertEquals("20/12/2026 19:00", editedShop.reminderTime)
        assertEquals(futureIso, editedShop.reminderAt)
        assertEquals(cristhinne.id, editedShop.assignedToUserId)
        assertTrue(scheduler.scheduledItems.any { it.first == shoppingItem.id && it.second == ItemKind.SHOPPING })

        // Clear optional shopping fields back to empty/null
        var shopClearedOk = false
        vm.updateItem(
            id = shoppingItem.id,
            title = "Sabão líquido lava louças",
            quantityOrSubtitle = "",
            notes = "",
            urgent = false,
            alertAtSupermarket = true,
            reminderTime = null,
            reminderAt = null,
            timerMinutes = null,
            assignedToUserId = null,
            onSuccess = { shopClearedOk = true }
        )
        advanceUntilIdle()
        assertTrue(shopClearedOk)

        val clearedShop = vm.uiState.value.items.first { it.id == shoppingItem.id }
        assertEquals("", clearedShop.quantityOrSubtitle)
        assertEquals("", clearedShop.notes)
        assertFalse(clearedShop.urgent)
        assertTrue(clearedShop.alertAtSupermarket)
        assertEquals(null, clearedShop.reminderTime)
        assertEquals(null, clearedShop.reminderAt)
        assertEquals(null, clearedShop.assignedToUserId)
        assertTrue(scheduler.cancelledIds.contains(shoppingItem.id))

        // 2. Task item: edit all fields including quantityOrSubtitle and timerMinutes, then clear timer
        val taskItem = vm.uiState.value.items.first { it.kind == ItemKind.TASK }
        var taskUpdatedOk = false
        vm.updateItem(
            id = taskItem.id,
            title = "Pagar fatura do cartão Nubank",
            quantityOrSubtitle = "App do banco",
            notes = "Conferir fechamento antes",
            urgent = true,
            alertAtSupermarket = false,
            reminderTime = null,
            reminderAt = null,
            timerMinutes = 45,
            assignedToUserId = cristhinne.id,
            onSuccess = { taskUpdatedOk = true }
        )
        advanceUntilIdle()
        assertTrue(taskUpdatedOk)

        val editedTask = vm.uiState.value.items.first { it.id == taskItem.id }
        assertEquals("Pagar fatura do cartão Nubank", editedTask.title)
        assertEquals("App do banco", editedTask.quantityOrSubtitle)
        assertEquals("Conferir fechamento antes", editedTask.notes)
        assertTrue(editedTask.urgent)
        assertEquals(45, editedTask.timerMinutes)
        assertEquals(cristhinne.id, editedTask.assignedToUserId)
        assertTrue(scheduler.scheduledItems.any { it.first == taskItem.id && it.second == ItemKind.TASK })

        var taskClearedOk = false
        vm.updateItem(
            id = taskItem.id,
            title = editedTask.title,
            quantityOrSubtitle = "",
            notes = "",
            urgent = false,
            alertAtSupermarket = false,
            reminderTime = null,
            reminderAt = null,
            timerMinutes = null,
            assignedToUserId = null,
            onSuccess = { taskClearedOk = true }
        )
        advanceUntilIdle()
        assertTrue(taskClearedOk)

        val clearedTask = vm.uiState.value.items.first { it.id == taskItem.id }
        assertEquals("", clearedTask.quantityOrSubtitle)
        assertEquals("", clearedTask.notes)
        assertFalse(clearedTask.urgent)
        assertEquals(null, clearedTask.timerMinutes)
        assertEquals(null, clearedTask.assignedToUserId)
        assertTrue(scheduler.cancelledIds.contains(taskItem.id))
    }

    @Test
    fun timerMinutes_anchorsToUpdatedAtSkipsExpiredAndAvoidsReschedulingOnSync() = runTest(testDispatcher) {
        val nowMs = java.time.Instant.parse("2026-12-27T18:00:00Z").toEpochMilli()
        val futureUpdated = "2026-12-27T17:50:00Z"
        val expiredUpdated = "2026-12-27T16:00:00Z"

        val activeTimer = TaskCartItem(
            id = 701L,
            kind = ItemKind.TASK,
            title = "Tirar o bolo do forno",
            timerMinutes = 30,
            createdByUserId = fernando.id,
            createdAt = "2026-12-27T17:40:00Z",
            updatedAt = futureUpdated
        )
        val expectedTrigger = java.time.Instant.parse(futureUpdated).toEpochMilli() + 30 * 60_000L
        assertEquals(expectedTrigger, com.homecore.taskcart.ui.computeItemReminderTriggerAtMillis(activeTimer, nowMs))

        val expiredTimer = activeTimer.copy(id = 702L, updatedAt = expiredUpdated)
        assertEquals(null, com.homecore.taskcart.ui.computeItemReminderTriggerAtMillis(expiredTimer, nowMs))

        val fallbackCreatedTimer = activeTimer.copy(id = 703L, updatedAt = "", createdAt = futureUpdated)
        assertEquals(expectedTrigger, com.homecore.taskcart.ui.computeItemReminderTriggerAtMillis(fallbackCreatedTimer, nowMs))

        // Repeated SSE syncs with the same updatedAt must NOT reschedule the reminder again.
        val repo = InMemoryFakeRepository(listOf(fernando, cristhinne))
        val scheduler = FakeScheduler()
        val vm = TaskCartViewModel(
            repository = repo,
            reminderScheduler = scheduler,
            enablePolling = true,
            autoRestoreSession = false
        )
        authenticateViaSso(vm)
        vm.setActiveCategory(TaskCartStreamCategory.TASKS)
        runCurrent()

        val liveNowIso = java.time.Instant.now().toString()
        val liveTask = activeTimer.copy(id = 710L, updatedAt = liveNowIso, createdAt = liveNowIso)
        repeat(2) { idx ->
            repo.streamEvents.emit(
                TaskCartStreamEvent(
                    category = "tasks",
                    serverTime = "2026-12-27T18:00:0${idx}Z",
                    incremental = true,
                    items = listOf(liveTask)
                )
            )
            runCurrent()
        }
        assertEquals(1, scheduler.scheduledItems.count { it.first == 710L })
        vm.setAppForeground(false)
    }

    private class FakeScheduler : ReminderScheduler {
        val scheduledItems = mutableListOf<Pair<Long, ItemKind>>()
        val cancelledIds = mutableListOf<Long>()
        var lastLocationSync: Pair<Boolean, Int>? = null
        override fun scheduleItemReminder(
            itemId: Long,
            kind: ItemKind,
            title: String,
            subtitle: String,
            triggerAtMillis: Long
        ) {
            scheduledItems.add(itemId to kind)
        }
        override fun cancelItemReminder(itemId: Long) {
            cancelledIds.add(itemId)
        }
        override fun syncDailySummary(enabled: Boolean, pendingCount: Int) = Unit
        override fun syncBackgroundLocation(enabled: Boolean, radiusMeters: Int) {
            lastLocationSync = enabled to radiusMeters
        }
    }

    @Test
    fun submitVoiceCapture_enqueuesAsyncJobAndAppliesSseAssistResult() = runTest(testDispatcher) {
        val repo = InMemoryFakeRepository(listOf(fernando, cristhinne))
        val acceptedJobs = mutableListOf<String>()
        val deliveredJobs = mutableListOf<String>()
        val vm = TaskCartViewModel(
            repository = repo,
            reminderScheduler = null,
            enablePolling = true,
            autoRestoreSession = false,
            onVoiceJobAccepted = { acceptedJobs.add(it) },
            onVoiceJobDelivered = { deliveredJobs.add(it) }
        )

        authenticateViaSso(vm)
        vm.setAppForeground(true)
        vm.setActiveCategory(TaskCartStreamCategory.TASKS)
        runCurrent()

        val tmpWav = java.io.File.createTempFile("voice_test_", ".wav")
        try {
            tmpWav.writeBytes("RIFFxxxxWAVEdata".toByteArray())
            vm.submitVoiceCapture(tmpWav)
            advanceUntilIdle()
            val deadline = System.currentTimeMillis() + 5_000L
            while (
                (vm.uiState.value.isProcessingVoice || vm.uiState.value.snackbarMessage == null) &&
                System.currentTimeMillis() < deadline
            ) {
                Thread.sleep(15)
                advanceUntilIdle()
            }

            assertFalse(vm.uiState.value.isProcessingVoice)
            assertFalse("WAV should be deleted after 202 Accepted", tmpWav.exists())
            assertEquals(listOf("vj-async-test-1"), acceptedJobs)
            assertEquals("Áudio enviado! Processando em segundo plano…", vm.uiState.value.snackbarMessage)

            val createdItem = TaskCartItem(
                id = 555L,
                kind = ItemKind.SHOPPING,
                title = "Presente para Emily",
                alertAtSupermarket = true,
                createdByUserId = cristhinne.id,
                assignedToUserId = cristhinne.id,
                createdAt = "2026-12-22T15:10:00Z",
                updatedAt = "2026-12-22T15:10:00Z"
            )
            repo.streamEvents.emit(
                TaskCartStreamEvent(
                    category = "shopping",
                    serverTime = "2026-12-22T15:10:05Z",
                    assistResult = AssistStreamResult(
                        jobId = "vj-async-test-1",
                        ok = true,
                        status = "ok",
                        intent = "compra",
                        transcript = "Comprar presente para Emily",
                        createdItems = listOf(createdItem),
                        assignedToName = "Cristhinne"
                    )
                )
            )
            runCurrent()

            assertEquals(listOf("vj-async-test-1"), deliveredJobs)
            assertTrue(vm.uiState.value.items.any { it.id == 555L && it.title == "Presente para Emily" })
            assertTrue(vm.uiState.value.snackbarMessage?.contains("Presente para Emily") == true)
        } finally {
            vm.setAppForeground(false)
            tmpWav.delete()
        }
    }

    private class InMemoryFakeRepository(
        private val seededUsers: List<TaskCartUser>
    ) : TaskCartRepository {
        private val items = mutableListOf(
            TaskCartItem(
                id = 1L,
                kind = ItemKind.SHOPPING,
                title = "Café em grãos Arábica",
                quantityOrSubtitle = "500 g",
                alertAtSupermarket = true,
                createdByUserId = seededUsers[0].id,
                assignedToUserId = null,
                createdAt = "2026-12-14T10:00:00Z",
                updatedAt = "2026-12-14T10:00:00Z"
            ),
            TaskCartItem(
                id = 2L,
                kind = ItemKind.TASK,
                title = "Pagar fatura do cartão",
                quantityOrSubtitle = "Vencimento hoje",
                urgent = false,
                createdByUserId = seededUsers[1].id,
                assignedToUserId = seededUsers[0].id,
                createdAt = "2026-12-14T10:05:00Z",
                updatedAt = "2026-12-14T10:05:00Z"
            )
        )
        private val reimbursements = mutableListOf(
            TaskCartReimbursement(
                id = 10L,
                title = "Conta de internet",
                description = "Fatura mensal",
                status = ReimbursementStatus.PROCESSING,
                createdByUserId = seededUsers[0].id,
                recipientUserId = seededUsers[1].id,
                createdAt = "2026-12-14T09:00:00Z",
                updatedAt = "2026-12-14T09:00:00Z"
            )
        )
        private var settings = TaskCartSettings()
        private var themeConfig = ThemeConfig()
        private var nextId = 200L
        private var pendingSso: PkceSession? = null

        var nextItemsDelta: SyncDelta<TaskCartItem>? = null
        var nextReimbDelta: SyncDelta<TaskCartReimbursement>? = null
        var lastCapturedSince: String? = null
        val streamEvents = MutableSharedFlow<TaskCartStreamEvent>(extraBufferCapacity = 16)
        val requestedCategories = mutableListOf<TaskCartStreamCategory>()
        var activeStreamCount = 0
        var cachedSettingsCount = 0
        var streamError: Throwable? = null

        override val sessionFlow: Flow<StoredSession> = MutableStateFlow(
            StoredSession(SessionPreferences.DEFAULT_EXTERNAL_URL, null, null, settings, themeConfig)
        )

        override suspend fun getStoredSession(): StoredSession =
            StoredSession(SessionPreferences.DEFAULT_EXTERNAL_URL, null, null, settings, themeConfig)

        override suspend fun savePendingSso(session: PkceSession) {
            pendingSso = session
        }

        override suspend fun getPendingSso(): PkceSession? = pendingSso

        override suspend fun clearPendingSso() {
            pendingSso = null
        }

        override suspend fun exchangeAuthCode(
            serverUrl: String,
            code: String,
            codeVerifier: String,
            redirectUri: String
        ): Pair<String, TaskCartUser> {
            pendingSso = null
            return "sso-jwt-token" to seededUsers.first()
        }

        override suspend fun logout() = Unit

        override suspend fun updateServerUrl(serverUrl: String) = Unit

        override suspend fun fetchUsers(serverUrl: String, token: String): Pair<Long, List<TaskCartUser>> =
            seededUsers.first().id to seededUsers

        override suspend fun fetchItems(serverUrl: String, token: String, since: String?): SyncDelta<TaskCartItem> {
            lastCapturedSince = since
            if (since != null && nextItemsDelta != null) {
                return nextItemsDelta!!
            }
            return SyncDelta.Updates(items.toList(), "2026-12-14T11:00:00Z")
        }

        override suspend fun createItem(serverUrl: String, token: String, request: CreateItemRequest): TaskCartItem {
            val item = TaskCartItem(
                id = nextId++,
                kind = request.kind,
                title = request.title,
                quantityOrSubtitle = request.quantityOrSubtitle,
                notes = request.notes,
                urgent = request.urgent,
                alertAtSupermarket = request.alertAtSupermarket,
                reminderTime = request.reminderTime,
                reminderAt = request.reminderAt,
                timerMinutes = request.timerMinutes,
                createdByUserId = seededUsers.first().id,
                assignedToUserId = request.assignedToUserId,
                createdAt = "2026-12-14T11:10:00Z",
                updatedAt = "2026-12-14T11:10:00Z"
            )
            items.add(item)
            return item
        }

        override suspend fun updateItem(
            serverUrl: String,
            token: String,
            id: Long,
            request: UpdateItemRequest
        ): TaskCartItem {
            val idx = items.indexOfFirst { it.id == id }
            val updated = items[idx].copy(
                title = request.title,
                quantityOrSubtitle = request.quantityOrSubtitle,
                notes = request.notes,
                urgent = request.urgent,
                alertAtSupermarket = request.alertAtSupermarket,
                reminderTime = request.reminderTime,
                reminderAt = request.reminderAt,
                timerMinutes = request.timerMinutes,
                assignedToUserId = request.assignedToUserId,
                updatedAt = java.time.Instant.now().toString()
            )
            items[idx] = updated
            return updated
        }

        override suspend fun toggleItem(serverUrl: String, token: String, id: Long): TaskCartItem {
            val idx = items.indexOfFirst { it.id == id }
            val current = items[idx]
            val updated = current.copy(completed = !current.completed)
            items[idx] = updated
            return updated
        }

        override suspend fun deleteItem(serverUrl: String, token: String, id: Long) {
            items.removeAll { it.id == id }
        }

        override suspend fun fetchReimbursements(
            serverUrl: String,
            token: String,
            since: String?
        ): SyncDelta<TaskCartReimbursement> {
            if (since != null && nextReimbDelta != null) {
                return nextReimbDelta!!
            }
            return SyncDelta.Updates(reimbursements.toList(), "2026-12-14T11:00:00Z")
        }

        override suspend fun createReimbursement(
            serverUrl: String,
            token: String,
            request: CreateReimbursementRequest
        ): TaskCartReimbursement {
            val item = TaskCartReimbursement(
                id = nextId++,
                title = request.description ?: "Comprovante",
                description = request.description.orEmpty(),
                notes = request.notes.orEmpty(),
                createdByUserId = seededUsers.first().id,
                recipientUserId = request.recipientUserId,
                createdAt = "2026-12-14T11:15:00Z",
                updatedAt = "2026-12-14T11:15:00Z"
            )
            reimbursements.add(item)
            return item
        }

        override suspend fun updateReimbursementStatus(
            serverUrl: String,
            token: String,
            id: Long,
            status: ReimbursementStatus
        ): TaskCartReimbursement {
            val idx = reimbursements.indexOfFirst { it.id == id }
            val updated = reimbursements[idx].copy(status = status)
            reimbursements[idx] = updated
            return updated
        }

        override suspend fun deleteReimbursement(serverUrl: String, token: String, id: Long) {
            reimbursements.removeAll { it.id == id }
        }

        override suspend fun fetchSettings(serverUrl: String, token: String): TaskCartSettings = settings

        override suspend fun updateSettings(
            serverUrl: String,
            token: String,
            settings: TaskCartSettings
        ): TaskCartSettings {
            this.settings = settings
            return settings
        }

        override suspend fun updateThemeConfig(config: ThemeConfig) {
            this.themeConfig = config
        }

        override fun receiptImageUrl(serverUrl: String, id: Long): String =
            "$serverUrl/api/taskcart/reimbursements/$id/receipt"

        override fun observeCategoryStream(
            serverUrl: String,
            token: String,
            category: TaskCartStreamCategory
        ): Flow<TaskCartStreamEvent> = flow {
            requestedCategories.add(category)
            activeStreamCount += 1
            try {
                streamError?.let { throw it }
                streamEvents.collect { emit(it) }
            } finally {
                activeStreamCount -= 1
            }
        }

        override suspend fun cacheSettings(settings: TaskCartSettings) {
            this.settings = settings
            this.cachedSettingsCount = settings.supermarketRadiusMeters
        }

        override suspend fun submitVoiceAsync(
            serverUrl: String,
            token: String,
            wavBytes: ByteArray,
            defaultHour: Int,
            timezoneOffsetMinutes: Int
        ): VoiceAsyncAcceptedResponse = VoiceAsyncAcceptedResponse(
            ok = true,
            accepted = true,
            jobId = "vj-async-test-1"
        )
    }
}
