package com.homecore.taskcart

import android.graphics.Bitmap
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.isToggleable
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeDown
import androidx.compose.ui.test.swipeLeft
import androidx.compose.ui.test.swipeRight
import androidx.compose.ui.test.swipeUp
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

        composeTestRule.onNodeWithText("Autenticação segura via Google OAuth").assertIsDisplayed()
        composeTestRule.onNodeWithText("Entrar com Google").performScrollTo().performClick()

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
            composeTestRule.onAllNodesWithText("Tarefas Pendentes").fetchSemanticsNodes().isNotEmpty()
        }
        composeTestRule.onNodeWithText("Tarefas Pendentes").assertIsDisplayed()
    }

    @Test
    fun authenticatedFlow_bottomNavQuickTapToggleLongPressEditAndSettings() {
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
        // Lands on TaskListScreen ("Tarefas")
        composeTestRule.onNodeWithText("Tarefas Pendentes").assertIsDisplayed()
        composeTestRule.onNodeWithText("Ligar para o pet shop").assertIsDisplayed()

        // Quick tap on task card toggles completion without opening Edit popup
        composeTestRule.onNodeWithText("Ligar para o pet shop").performClick()
        composeTestRule.waitForIdle()
        assert(composeTestRule.onAllNodesWithText("Nome do Item").fetchSemanticsNodes().isEmpty())
        assert(vm.uiState.value.items.first { it.id == 2L }.completed)

        // Navigate to Compras via bottom bar
        composeTestRule.onNodeWithText("Compras").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("Itens para Comprar").assertIsDisplayed()
        composeTestRule.onNodeWithText("Café em grãos Arábica").assertIsDisplayed()

        // Quick tap on shopping item crosses out without opening Edit popup, tap again to restore
        composeTestRule.onNodeWithText("Café em grãos Arábica").performClick()
        composeTestRule.waitForIdle()
        assert(composeTestRule.onAllNodesWithText("Nome do Item").fetchSemanticsNodes().isEmpty())
        assert(vm.uiState.value.items.first { it.id == 1L }.completed)
        composeTestRule.onNodeWithText("Café em grãos Arábica").performClick()
        composeTestRule.waitForIdle()
        assert(!vm.uiState.value.items.first { it.id == 1L }.completed)

        // Long-press on shopping item opens EditItemBottomSheet popup
        composeTestRule.onNodeWithText("Café em grãos Arábica").performTouchInput { longClick() }
        composeTestRule.waitUntil(3_000L) {
            composeTestRule.onAllNodesWithText("Nome do Item").fetchSemanticsNodes().isNotEmpty()
        }
        composeTestRule.onNodeWithText("Nome do Item").assertIsDisplayed()
        composeTestRule.onNodeWithText("Lembrete (data e hora)").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithText("Fernando (Você)").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithText("Cristhinne").assertIsDisplayed()
        composeTestRule.onAllNodes(hasSetTextAction())[0].performTextReplacement("café em pó 500g")
        assert(composeTestRule.onAllNodesWithText("Café em pó 500g").fetchSemanticsNodes().isNotEmpty())
        composeTestRule.onNodeWithText("Salvar Item").performScrollTo().performClick()
        composeTestRule.waitUntil(5_000L) {
            composeTestRule.onAllNodesWithText("Nome do Item").fetchSemanticsNodes().isEmpty() &&
                composeTestRule.onAllNodesWithText("Café em pó 500g").fetchSemanticsNodes().isNotEmpty()
        }
        composeTestRule.onNodeWithText("Café em pó 500g").assertIsDisplayed()
        composeTestRule.waitForIdle()

        // Navigate to Reembolsos via bottom bar: quick tap does nothing, long press opens popup
        composeTestRule.onNodeWithText("Reembolsos").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("Em processamento").assertIsDisplayed()
        composeTestRule.onNodeWithText("Conta de internet").assertIsDisplayed()
        composeTestRule.onNodeWithText("Conta de internet").performClick()
        composeTestRule.waitForIdle()
        assert(composeTestRule.onAllNodesWithText("Marcar como Pago").fetchSemanticsNodes().isEmpty())
        composeTestRule.onNodeWithText("Conta de internet").performTouchInput { longClick() }
        composeTestRule.waitUntil(3_000L) {
            composeTestRule.onAllNodesWithText("Marcar como Pago").fetchSemanticsNodes().isNotEmpty()
        }
        composeTestRule.onNodeWithText("Marcar como Pago").assertIsDisplayed()
        composeTestRule.onNodeWithText("Excluir").assertIsDisplayed()
        // Dismiss bottom sheet with Back via tapping outside or marking paid
        composeTestRule.onNodeWithText("Marcar como Pago").performClick()
        composeTestRule.waitUntil(3_000L) {
            composeTestRule.onAllNodesWithText("Marcar como Pago").fetchSemanticsNodes().isEmpty()
        }

        // Navigate to Ajustes via bottom bar: check Theme picker & location permission row
        composeTestRule.onNodeWithText("Ajustes").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("Aparência e Tema").assertIsDisplayed()
        composeTestRule.onNodeWithText("Hearth").performScrollTo().performClick()
        composeTestRule.onNodeWithText("Terracota").performScrollTo().performClick()
        composeTestRule.waitForIdle()
        assert(vm.uiState.value.themeConfig.style == AppThemeStyle.HEARTH)
        assert(vm.uiState.value.themeConfig.color == AppThemeColor.TERRACOTTA)

        composeTestRule.waitUntil(6_000L) {
            composeTestRule.onAllNodesWithText("Reembolso marcado como pago").fetchSemanticsNodes().isEmpty()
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
    }

    @Test
    fun horizontalSwipe_navigatesBetweenTopLevelTabs() {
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
        composeTestRule.onNodeWithText("Tarefas Pendentes").assertIsDisplayed()

        // Swipe left: Tarefas -> Compras -> Reembolsos -> Ajustes
        composeTestRule.onRootCompat().performTouchInput { swipeLeft() }
        composeTestRule.waitUntil(3_000L) {
            composeTestRule.onAllNodesWithText("Itens para Comprar").fetchSemanticsNodes().isNotEmpty()
        }
        composeTestRule.onNodeWithText("Itens para Comprar").assertIsDisplayed()

        composeTestRule.onRootCompat().performTouchInput { swipeLeft() }
        composeTestRule.waitUntil(3_000L) {
            composeTestRule.onAllNodesWithText("Em processamento").fetchSemanticsNodes().isNotEmpty()
        }
        composeTestRule.onNodeWithText("Em processamento").assertIsDisplayed()

        composeTestRule.onRootCompat().performTouchInput { swipeLeft() }
        composeTestRule.waitUntil(3_000L) {
            composeTestRule.onAllNodesWithText("Aparência e Tema").fetchSemanticsNodes().isNotEmpty()
        }
        composeTestRule.onNodeWithText("Aparência e Tema").assertIsDisplayed()
        assert(composeTestRule.onAllNodesWithText("Abrir menu de criação").fetchSemanticsNodes().isEmpty())

        // Swipe right: Ajustes -> Reembolsos -> Compras -> Tarefas
        composeTestRule.onRootCompat().performTouchInput { swipeRight() }
        composeTestRule.waitUntil(3_000L) {
            composeTestRule.onAllNodesWithText("Em processamento").fetchSemanticsNodes().isNotEmpty()
        }
        composeTestRule.onNodeWithText("Em processamento").assertIsDisplayed()

        composeTestRule.onRootCompat().performTouchInput { swipeRight() }
        composeTestRule.waitUntil(3_000L) {
            composeTestRule.onAllNodesWithText("Itens para Comprar").fetchSemanticsNodes().isNotEmpty()
        }
        composeTestRule.onNodeWithText("Itens para Comprar").assertIsDisplayed()

        composeTestRule.onRootCompat().performTouchInput { swipeRight() }
        composeTestRule.waitUntil(3_000L) {
            composeTestRule.onAllNodesWithText("Tarefas Pendentes").fetchSemanticsNodes().isNotEmpty()
        }
        composeTestRule.onNodeWithText("Tarefas Pendentes").assertIsDisplayed()
    }

    @Test
    fun scrollDown_hidesBottomBarAndScrollUp_showsBottomBar() {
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
        composeTestRule.onNodeWithText("Ajustes").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("Compras").assertIsDisplayed()

        // Scroll down -> bottom bar hides
        composeTestRule.onRootCompat().performTouchInput { swipeUp() }
        composeTestRule.waitUntil(3_000L) {
            composeTestRule.onAllNodesWithText("Compras").fetchSemanticsNodes().isEmpty()
        }

        // Scroll up -> bottom bar reappears
        composeTestRule.onRootCompat().performTouchInput { swipeDown() }
        composeTestRule.waitUntil(3_000L) {
            composeTestRule.onAllNodesWithText("Compras").fetchSemanticsNodes().isNotEmpty()
        }
        composeTestRule.onNodeWithText("Compras").assertIsDisplayed()
    }

    @Test
    fun expressiveFabMenu_opensDedicatedAddScreensWithoutTypeSelector() {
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

        // Open FAB menu -> choose Compras
        composeTestRule.onNodeWithContentDescription("Abrir menu de criação").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onAllNodesWithText("Compras").let { nodes ->
            // Bottom bar + FAB menu pill both show "Compras"; click the FAB menu item (last)
            assert(nodes.fetchSemanticsNodes().size >= 2)
            nodes[nodes.fetchSemanticsNodes().lastIndex].performClick()
        }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("Novo Item de Compra").assertIsDisplayed()
        assert(composeTestRule.onAllNodesWithText("Tipo de Registro").fetchSemanticsNodes().isEmpty())
        composeTestRule.onAllNodes(hasSetTextAction())[0].performTextInput("galeto")
        composeTestRule.onNodeWithText("Galeto").assertIsDisplayed()
        composeTestRule.onNodeWithText("Lembrete (data e hora)").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithContentDescription("Voltar").performClick()
        composeTestRule.waitForIdle()

        // Open FAB menu -> choose Tarefas
        composeTestRule.onNodeWithContentDescription("Abrir menu de criação").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onAllNodesWithText("Tarefas").let { nodes ->
            assert(nodes.fetchSemanticsNodes().size >= 2)
            nodes[nodes.fetchSemanticsNodes().lastIndex].performClick()
        }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("Nova Tarefa").assertIsDisplayed()
        assert(composeTestRule.onAllNodesWithText("Tipo de Registro").fetchSemanticsNodes().isEmpty())
        composeTestRule.onAllNodes(hasSetTextAction())[0].performTextReplacement("escovar os dentes")
        composeTestRule.onNodeWithText("Escovar os dentes").assertIsDisplayed()
        composeTestRule.onNodeWithText("Lembrete (data e hora)").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithContentDescription("Voltar").performClick()
        composeTestRule.waitForIdle()

        // Open FAB menu -> choose Reembolso
        composeTestRule.onNodeWithContentDescription("Abrir menu de criação").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("Reembolso").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("Novo Reembolso").assertIsDisplayed()
        assert(composeTestRule.onAllNodesWithText("Tipo de Registro").fetchSemanticsNodes().isEmpty())
        composeTestRule.onNodeWithText("Salvar Reembolso").performScrollTo().performClick()
        composeTestRule.waitUntil(3_000L) {
            composeTestRule.onAllNodesWithText("A foto do comprovante é obrigatória.").fetchSemanticsNodes().isNotEmpty()
        }
        composeTestRule.onNodeWithText("A foto do comprovante é obrigatória.").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithContentDescription("Voltar").performClick()
        composeTestRule.waitForIdle()
    }

    @Test
    fun shoppingUrgency_createFilterBadgeAndEditToggle() {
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

        // Create an urgent shopping item via FAB menu
        composeTestRule.onNodeWithContentDescription("Abrir menu de criação").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onAllNodesWithText("Compras").let { nodes ->
            nodes[nodes.fetchSemanticsNodes().lastIndex].performClick()
        }
        composeTestRule.waitForIdle()

        composeTestRule.onAllNodes(hasSetTextAction())[0].performTextInput("leite integral")
        composeTestRule.onNodeWithText("Marcar como urgente").performScrollTo().assertIsDisplayed()
        composeTestRule.onAllNodes(isToggleable())[1].performScrollTo().performClick()
        composeTestRule.onNodeWithText("Salvar").performScrollTo().performClick()
        composeTestRule.waitUntil(3_000L) {
            composeTestRule.onAllNodesWithText("Novo Item de Compra").fetchSemanticsNodes().isEmpty()
        }

        // Navigate to Compras and verify Urgent badge and filter chips
        composeTestRule.onNodeWithText("Compras").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("Leite integral").assertIsDisplayed()
        composeTestRule.onNodeWithText("Urgente").assertIsDisplayed()
        composeTestRule.onNodeWithText("Café em grãos Arábica").assertIsDisplayed()

        composeTestRule.onNodeWithText("Urgentes").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("Leite integral").assertIsDisplayed()
        assert(composeTestRule.onAllNodesWithText("Café em grãos Arábica").fetchSemanticsNodes().isEmpty())

        composeTestRule.onNodeWithText("Todos").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("Café em grãos Arábica").assertIsDisplayed()

        // Long-press existing shopping item and toggle urgency + edit quantity & notes in EditItemBottomSheet
        composeTestRule.onNodeWithText("Café em grãos Arábica").performTouchInput { longClick() }
        composeTestRule.waitUntil(3_000L) {
            composeTestRule.onAllNodesWithText("Nome do Item").fetchSemanticsNodes().isNotEmpty()
        }
        composeTestRule.onNodeWithText("Quantidade (opcional)").performScrollTo().assertIsDisplayed()
        composeTestRule.onAllNodes(hasSetTextAction())[1].performScrollTo().performTextReplacement("2 caixas")
        composeTestRule.onNodeWithContentDescription("Aumentar quantidade").performClick()
        assert(composeTestRule.onAllNodesWithText("3 caixas").fetchSemanticsNodes().isNotEmpty())
        composeTestRule.onNodeWithText("Marcar como urgente").performScrollTo().assertIsDisplayed()
        composeTestRule.onAllNodes(isToggleable())[1].performScrollTo().performClick()
        composeTestRule.onNodeWithText("Observações (opcional)").performScrollTo().assertIsDisplayed()
        composeTestRule.onAllNodes(hasSetTextAction())[2].performScrollTo().performTextReplacement("pegar marca parmalat")
        assert(composeTestRule.onAllNodesWithText("Pegar marca parmalat").fetchSemanticsNodes().isNotEmpty())
        composeTestRule.onNodeWithText("Salvar Item").performScrollTo().performClick()
        composeTestRule.waitUntil(5_000L) {
            composeTestRule.onAllNodesWithText("Nome do Item").fetchSemanticsNodes().isEmpty() &&
                vm.uiState.value.items.first { it.id == 1L }.urgent
        }
        val editedItem = vm.uiState.value.items.first { it.id == 1L }
        assert(editedItem.urgent)
        assert(editedItem.quantityOrSubtitle == "3 caixas")
        assert(editedItem.notes == "Pegar marca parmalat")
    }

    @Test
    fun taskEditBottomSheet_editsAllTaskFields() {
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
        composeTestRule.onNodeWithText("Ligar para o pet shop").performTouchInput { longClick() }
        composeTestRule.waitUntil(3_000L) {
            composeTestRule.onAllNodesWithText("Título da Tarefa").fetchSemanticsNodes().isNotEmpty()
        }

        composeTestRule.onNodeWithText("Título da Tarefa").assertIsDisplayed()
        composeTestRule.onNodeWithText("Subtítulo / Quantidade (opcional)").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithText("Lembrete (data e hora)").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithText("Timer em minutos (opcional)").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithText("Marcar como urgente").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithText("Responsável").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithText("Observações (opcional)").performScrollTo().assertIsDisplayed()

        // [0]=Title, [1]=Subtítulo, [2]=Timer, [3]=Observações
        composeTestRule.onAllNodes(hasSetTextAction())[0].performScrollTo().performTextReplacement("ligar para clínica veterinária")
        composeTestRule.onAllNodes(hasSetTextAction())[1].performScrollTo().performTextReplacement("consulta anual")
        composeTestRule.onNodeWithText("30 min").performScrollTo().performClick()
        composeTestRule.onNodeWithText("Cristhinne").performScrollTo().performClick()
        composeTestRule.onAllNodes(hasSetTextAction())[3].performScrollTo().performTextReplacement("levar carteira de vacinação")
        composeTestRule.onNodeWithText("Salvar Tarefa").performScrollTo().performClick()

        composeTestRule.waitUntil(5_000L) {
            composeTestRule.onAllNodesWithText("Título da Tarefa").fetchSemanticsNodes().isEmpty() &&
                vm.uiState.value.items.first { it.id == 2L }.timerMinutes == 30
        }
        val editedTask = vm.uiState.value.items.first { it.id == 2L }
        assert(editedTask.title == "Ligar para clínica veterinária")
        assert(editedTask.quantityOrSubtitle == "Consulta anual")
        assert(editedTask.timerMinutes == 30)
        assert(editedTask.assignedToUserId == cristhinne.id)
        assert(editedTask.notes == "Levar carteira de vacinação")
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
        composeTestRule.onNodeWithText("Tarefas Pendentes").assertIsDisplayed()
        capturePng("tasks.png")

        composeTestRule.onNodeWithText("Compras").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("Itens para Comprar").assertIsDisplayed()
        capturePng("shopping.png")

        composeTestRule.onNodeWithText("Reembolsos").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("Em processamento").assertIsDisplayed()
        capturePng("reimbursements.png")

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

        composeTestRule.onRootCompat().performTouchInput { swipeDown() }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("Compras").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithContentDescription("Abrir menu de criação").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onAllNodesWithText("Compras").let { nodes ->
            nodes[nodes.fetchSemanticsNodes().lastIndex].performClick()
        }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("Lembrete (data e hora)").performScrollTo().assertIsDisplayed()
        capturePng("add_item.png")
    }

    private fun androidx.compose.ui.test.junit4.ComposeContentTestRule.onRootCompat() =
        onAllNodes(isRoot())[0]

    private class FakeAndroidRepo(
        authenticated: Boolean,
        private val seededUsers: List<TaskCartUser>,
        extraItems: List<TaskCartItem> = emptyList(),
        extraReimbursements: List<TaskCartReimbursement> = emptyList()
    ) : TaskCartRepository {
        private var storedToken: String? = if (authenticated) "fake-token" else null
        private var storedUser: TaskCartUser? = if (authenticated) seededUsers.first() else null
        private var pendingSso: PkceSession? = null
        private var settings = TaskCartSettings()
        private var themeConfig = ThemeConfig()
        private val items = (mutableListOf(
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
        ) + extraItems).toMutableList()
        private val reimbursements = (mutableListOf(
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
        ) + extraReimbursements).toMutableList()

        override val sessionFlow: Flow<StoredSession> = MutableStateFlow(
            StoredSession(SessionPreferences.DEFAULT_EXTERNAL_URL, storedToken, storedUser, settings, themeConfig)
        )

        override suspend fun getStoredSession(): StoredSession =
            StoredSession(SessionPreferences.DEFAULT_EXTERNAL_URL, storedToken, storedUser, settings, themeConfig)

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
            val updated = items[idx].copy(
                title = request.title,
                quantityOrSubtitle = request.quantityOrSubtitle,
                notes = request.notes,
                urgent = request.urgent,
                alertAtSupermarket = request.alertAtSupermarket,
                reminderTime = request.reminderTime,
                reminderAt = request.reminderAt,
                timerMinutes = request.timerMinutes,
                assignedToUserId = request.assignedToUserId
            )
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
