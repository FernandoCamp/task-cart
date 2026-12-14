package com.homecore.taskcart

import android.graphics.Bitmap
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import java.io.File
import java.io.FileOutputStream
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
import com.homecore.taskcart.ui.TaskCartApp
import com.homecore.taskcart.ui.TaskCartViewModel
import com.homecore.taskcart.ui.theme.AppThemeColor
import com.homecore.taskcart.ui.theme.AppThemeStyle
import com.homecore.taskcart.ui.theme.TaskCartTheme
import com.homecore.taskcart.ui.theme.ThemeConfig
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class TaskCartUiTest {

    @get:Rule
    val composeTestRule = createComposeRule()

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

    @Test
    fun loginScreen_triggersKazooieSsoAndExchangesCallback() {
        val repo = FakeAndroidRepo(authenticated = false, listOf(fernando, cristhinne))
        val vm = TaskCartViewModel(
            repository = repo,
            reminderScheduler = null,
            enablePolling = false,
            autoRestoreSession = true,
            autoRedirectSso = false
        )

        composeTestRule.setContent {
            TaskCartTheme {
                TaskCartApp(viewModel = vm)
            }
        }

        composeTestRule.onNodeWithText("Autenticação segura via kazooie.tplinkdns.com").assertIsDisplayed()
        composeTestRule.onNodeWithText("Entrar com kazooie.tplinkdns.com").performScrollTo().performClick()

        composeTestRule.waitUntil(3_000L) {
            vm.uiState.value.pendingBrowserAuthUrl != null
        }
        val authUrl = vm.uiState.value.pendingBrowserAuthUrl!!
        assert(authUrl.startsWith("${SessionPreferences.DEFAULT_EXTERNAL_URL}/api/taskcart/auth/start?"))
        assert(authUrl.contains("code_challenge_method=S256"))
        assert(authUrl.contains("taskcart%3A%2F%2Fauth%2Fcallback"))

        val stateParam = authUrl.substringAfter("state=").substringBefore("&")
        vm.consumeBrowserAuthUrl()
        vm.handleAuthCallback("taskcart://auth/callback?code=valid_code&state=$stateParam")

        composeTestRule.waitUntil(5_000L) {
            composeTestRule.onAllNodesWithText("Lista de Supermercado").fetchSemanticsNodes().isNotEmpty()
        }
        composeTestRule.onNodeWithText("Lista de Supermercado").assertIsDisplayed()
    }

    @Test
    fun authenticatedFlow_drawerNavigationEditAndSettings() {
        val repo = FakeAndroidRepo(authenticated = true, listOf(fernando, cristhinne))
        val vm = TaskCartViewModel(
            repository = repo,
            reminderScheduler = null,
            enablePolling = false,
            autoRestoreSession = true
        )

        composeTestRule.setContent {
            TaskCartTheme {
                TaskCartApp(viewModel = vm)
            }
        }

        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("Café em grãos Arábica").assertIsDisplayed()
        composeTestRule.onNodeWithText("Ligar para o pet shop").assertIsDisplayed()
        composeTestRule.onNodeWithText("Conta de internet").assertIsDisplayed()

        // Open Edit screen by tapping item and check date/time reminder picker exists
        composeTestRule.onNodeWithText("Café em grãos Arábica").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("Nome do Item").assertIsDisplayed()
        composeTestRule.onNodeWithText("Lembrete (data e hora)").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithText("Fernando (Você)").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithText("Cristhinne").assertIsDisplayed()
        composeTestRule.onAllNodes(hasSetTextAction())[0].performTextReplacement("Café em pó 500g")
        composeTestRule.onNodeWithText("Salvar Item").performScrollTo().performClick()
        composeTestRule.waitUntil(5_000L) {
            composeTestRule.onAllNodesWithText("Café em pó 500g").fetchSemanticsNodes().isNotEmpty()
        }
        composeTestRule.onNodeWithText("Café em pó 500g").assertIsDisplayed()
        composeTestRule.waitForIdle()

        // Open Drawer and navigate to Ajustes: check Theme picker & location permission row
        composeTestRule.onNodeWithContentDescription("Abrir menu lateral").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("Ajustes").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("Aparência e Tema").assertIsDisplayed()
        composeTestRule.onNodeWithText("Hearth").performScrollTo().performClick()
        composeTestRule.onNodeWithText("Terracota").performScrollTo().performClick()
        composeTestRule.waitForIdle()
        assert(vm.uiState.value.themeConfig.style == AppThemeStyle.HEARTH)
        assert(vm.uiState.value.themeConfig.color == AppThemeColor.TERRACOTTA)

        composeTestRule.waitUntil(6_000L) {
            composeTestRule.onAllNodesWithText("Item atualizado").fetchSemanticsNodes().isEmpty()
        }
        composeTestRule.onNodeWithText("Sair da conta").performScrollTo()
        composeTestRule.onNodeWithText("Geolocalização em segundo plano").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithText("Permissão de localização").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithText("250 m").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithText("Raio de detecção de mercado").performScrollTo().performClick()
        composeTestRule.waitUntil(3_000L) {
            composeTestRule.onAllNodesWithText("500 m").fetchSemanticsNodes().isNotEmpty()
        }
        composeTestRule.onNodeWithText("500 m").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("500 m").performScrollTo().assertIsDisplayed()

        // Open Drawer and navigate to Lista de Compras
        composeTestRule.onNodeWithContentDescription("Abrir menu lateral").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("Lista de Compras").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("Itens para Comprar").assertIsDisplayed()

        // Navigate to Adicionar Item: check Date/Time reminder field on BOTH Compra and Tarefa
        composeTestRule.onNodeWithContentDescription("Adicionar item de compra").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("Lembrete (data e hora)").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithText("Tarefa").performScrollTo().performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("Lembrete (data e hora)").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithText("Reembolso").performScrollTo().performClick()
        composeTestRule.waitForIdle()
        composeTestRule.waitUntil(6_000L) {
            composeTestRule.onAllNodesWithText("Item atualizado").fetchSemanticsNodes().isEmpty()
        }
        composeTestRule.onNodeWithText("Salvar Reembolso").performScrollTo().performClick()
        composeTestRule.waitUntil(3_000L) {
            composeTestRule.onAllNodesWithText("A foto do comprovante é obrigatória.").fetchSemanticsNodes().isNotEmpty()
        }
        composeTestRule.onNodeWithText("A foto do comprovante é obrigatória.").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithContentDescription("Voltar").performClick()
        composeTestRule.waitForIdle()
    }

    @Test
    fun visualCapture_rendersMainScreensCleanly() {
        val repo = FakeAndroidRepo(authenticated = true, listOf(fernando, cristhinne))
        val vm = TaskCartViewModel(
            repository = repo,
            reminderScheduler = null,
            enablePolling = false,
            autoRestoreSession = true
        )

        composeTestRule.setContent {
            val state by vm.uiState.collectAsState()
            TaskCartTheme(themeConfig = state.themeConfig) {
                TaskCartApp(viewModel = vm)
            }
        }

        val outDir = InstrumentationRegistry.getInstrumentation().targetContext.externalCacheDir
        fun capturePng(filename: String) {
            if (outDir == null) return
            val bmp = composeTestRule.onRootCompat().captureToImage().asAndroidBitmap()
            FileOutputStream(File(outDir, filename)).use { fos ->
                bmp.compress(Bitmap.CompressFormat.PNG, 95, fos)
            }
        }

        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("Lista de Supermercado").assertIsDisplayed()
        capturePng("home.png")

        composeTestRule.onNodeWithContentDescription("Abrir menu lateral").performClick()
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithText("Ajustes").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("Aparência e Tema").assertIsDisplayed()
        capturePng("settings_m3_dark.png")

        composeTestRule.onNodeWithText("Hearth").performClick()
        composeTestRule.onNodeWithText("Claro").performClick()
        composeTestRule.onNodeWithText("Terracota").performClick()
        composeTestRule.waitForIdle()
        capturePng("settings_hearth_light.png")

        composeTestRule.onNodeWithText("Geolocalização em segundo plano").performScrollTo().assertIsDisplayed()
        capturePng("settings_location.png")

        composeTestRule.onNodeWithContentDescription("Abrir menu lateral").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("Início").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithContentDescription("Adicionar item ou tarefa").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("Lembrete (data e hora)").performScrollTo().assertIsDisplayed()
        capturePng("add_item.png")
    }

    private fun androidx.compose.ui.test.junit4.ComposeContentTestRule.onRootCompat() =
        onAllNodes(isRoot())[0]

    private class FakeAndroidRepo(
        authenticated: Boolean,
        private val seededUsers: List<TaskCartUser>
    ) : TaskCartRepository {
        private var storedToken: String? = if (authenticated) "fake-token" else null
        private var storedUser: TaskCartUser? = if (authenticated) seededUsers.first() else null
        private var pendingSso: PkceSession? = null
        private var settings = TaskCartSettings()
        private var themeConfig = ThemeConfig()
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
                title = "Ligar para o pet shop",
                quantityOrSubtitle = "Hoje, 15:00",
                urgent = true,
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

        override val sessionFlow: Flow<StoredSession> = MutableStateFlow(
            StoredSession(SessionPreferences.DEFAULT_EXTERNAL_URL, storedToken, storedUser, settings, themeConfig)
        )

        override suspend fun getStoredSession(): StoredSession =
            StoredSession(SessionPreferences.DEFAULT_EXTERNAL_URL, storedToken, storedUser, settings, themeConfig)

        override suspend fun login(serverUrl: String, email: String, password: String): Pair<String, TaskCartUser> {
            storedToken = "fake-token"
            storedUser = seededUsers.first()
            return "fake-token" to seededUsers.first()
        }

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
            storedToken = "sso-token"
            storedUser = seededUsers.first()
            pendingSso = null
            return "sso-token" to seededUsers.first()
        }

        override suspend fun logout() {
            storedToken = null
            storedUser = null
        }

        override suspend fun updateServerUrl(serverUrl: String) = Unit

        override suspend fun fetchUsers(serverUrl: String, token: String): Pair<Long, List<TaskCartUser>> =
            seededUsers.first().id to seededUsers

        override suspend fun fetchItems(serverUrl: String, token: String, since: String?): SyncDelta<TaskCartItem> =
            if (since == null) SyncDelta.Updates(items.toList(), "2026-12-14T11:00:00Z") else SyncDelta.NoChanges

        override suspend fun createItem(serverUrl: String, token: String, request: CreateItemRequest): TaskCartItem {
            val created = TaskCartItem(
                id = 99L,
                kind = request.kind,
                title = request.title,
                quantityOrSubtitle = request.quantityOrSubtitle,
                notes = request.notes,
                urgent = request.urgent,
                alertAtSupermarket = request.alertAtSupermarket,
                reminderTime = request.reminderTime,
                reminderAt = request.reminderAt,
                createdByUserId = seededUsers.first().id,
                assignedToUserId = request.assignedToUserId,
                createdAt = "2026-12-14T11:10:00Z",
                updatedAt = "2026-12-14T11:10:00Z"
            )
            items.add(created)
            return created
        }

        override suspend fun updateItem(serverUrl: String, token: String, id: Long, request: UpdateItemRequest): TaskCartItem {
            val idx = items.indexOfFirst { it.id == id }
            val updated = items[idx].copy(title = request.title)
            items[idx] = updated
            return updated
        }

        override suspend fun toggleItem(serverUrl: String, token: String, id: Long): TaskCartItem {
            val idx = items.indexOfFirst { it.id == id }
            val updated = items[idx].copy(completed = !items[idx].completed)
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
        ): SyncDelta<TaskCartReimbursement> =
            if (since == null) SyncDelta.Updates(reimbursements.toList(), "2026-12-14T11:00:00Z") else SyncDelta.NoChanges

        override suspend fun createReimbursement(
            serverUrl: String,
            token: String,
            request: CreateReimbursementRequest
        ): TaskCartReimbursement = reimbursements.first()

        override suspend fun updateReimbursementStatus(
            serverUrl: String,
            token: String,
            id: Long,
            status: ReimbursementStatus
        ): TaskCartReimbursement = reimbursements.first().copy(status = status)

        override suspend fun deleteReimbursement(serverUrl: String, token: String, id: Long) = Unit

        override suspend fun fetchSettings(serverUrl: String, token: String): TaskCartSettings = settings

        override suspend fun updateSettings(serverUrl: String, token: String, settings: TaskCartSettings): TaskCartSettings {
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
