package com.homecore.taskcart

import com.homecore.taskcart.data.local.SessionPreferences
import com.homecore.taskcart.data.local.StoredSession
import com.homecore.taskcart.data.model.CreateItemRequest
import com.homecore.taskcart.data.model.CreateReimbursementRequest
import com.homecore.taskcart.data.model.ItemKind
import com.homecore.taskcart.data.model.ReimbursementStatus
import com.homecore.taskcart.data.model.TaskCartItem
import com.homecore.taskcart.data.model.TaskCartReimbursement
import com.homecore.taskcart.data.model.TaskCartSettings
import com.homecore.taskcart.data.model.TaskCartUser
import com.homecore.taskcart.data.model.UpdateItemRequest
import com.homecore.taskcart.data.remote.PkceSession
import com.homecore.taskcart.data.remote.SyncDelta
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
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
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
        email = "fernando.campanate@hotmail.com",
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

    @Test
    fun login_loadsRealDatabaseUsersAndInitialData() = runTest(testDispatcher) {
        val repo = InMemoryFakeRepository(listOf(fernando, cristhinne))
        val vm = TaskCartViewModel(
            repository = repo,
            reminderScheduler = null,
            enablePolling = false,
            autoRestoreSession = false
        )

        vm.login("http://192.168.0.56:8090", "fernando.campanate@hotmail.com", "secret123")
        advanceUntilIdle()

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

        vm.login("http://192.168.0.56:8090", "fernando.campanate@hotmail.com", "secret123")
        advanceUntilIdle()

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

        vm.login("http://192.168.0.56:8090", "fernando.campanate@hotmail.com", "secret123")
        advanceUntilIdle()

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

        vm.login("http://192.168.0.56:8090", "fernando.campanate@hotmail.com", "secret123")
        advanceUntilIdle()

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

        vm.login("http://192.168.0.56:8090", "fernando.campanate@hotmail.com", "secret123")
        advanceUntilIdle()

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

        override val sessionFlow: Flow<StoredSession> = MutableStateFlow(
            StoredSession(SessionPreferences.DEFAULT_EXTERNAL_URL, null, null, settings, themeConfig)
        )

        override suspend fun getStoredSession(): StoredSession =
            StoredSession(SessionPreferences.DEFAULT_EXTERNAL_URL, null, null, settings, themeConfig)

        override suspend fun login(serverUrl: String, email: String, password: String): Pair<String, TaskCartUser> =
            "fake-jwt-token" to seededUsers.first()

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
            val updated = items[idx].copy(title = request.title, notes = request.notes)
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
    }
}
