package com.homecore.taskcart.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.homecore.taskcart.data.local.SessionPreferences
import com.homecore.taskcart.data.local.normalizeServerUrl
import com.homecore.taskcart.data.model.CreateItemRequest
import com.homecore.taskcart.data.model.CreateReimbursementRequest
import com.homecore.taskcart.data.model.ItemKind
import com.homecore.taskcart.data.model.ReimbursementStatus
import com.homecore.taskcart.data.model.TaskCartItem
import com.homecore.taskcart.data.model.TaskCartReimbursement
import com.homecore.taskcart.data.model.TaskCartSettings
import com.homecore.taskcart.data.model.TaskCartUser
import com.homecore.taskcart.data.model.UpdateItemRequest
import com.homecore.taskcart.data.model.computeReminderDelayMillis
import com.homecore.taskcart.data.model.parseIsoInstant
import com.homecore.taskcart.data.remote.PkceAuth
import com.homecore.taskcart.data.remote.SyncDelta
import com.homecore.taskcart.data.remote.TASKCART_CALLBACK_URI
import com.homecore.taskcart.data.remote.UnauthorizedException
import com.homecore.taskcart.data.repository.TaskCartRepository
import com.homecore.taskcart.notifications.ReminderScheduler
import com.homecore.taskcart.ui.theme.ThemeConfig
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

data class TaskCartUiState(
    val isCheckingSession: Boolean = true,
    val isAuthenticated: Boolean = false,
    val serverUrl: String = SessionPreferences.DEFAULT_SERVER_URL,
    val authToken: String? = null,
    val currentUser: TaskCartUser? = null,
    val users: List<TaskCartUser> = emptyList(),
    val items: List<TaskCartItem> = emptyList(),
    val reimbursements: List<TaskCartReimbursement> = emptyList(),
    val settings: TaskCartSettings = TaskCartSettings(),
    val themeConfig: ThemeConfig = ThemeConfig(),
    val isLoading: Boolean = false,
    val isSaving: Boolean = false,
    val isSyncing: Boolean = false,
    val isExchangingSso: Boolean = false,
    val pendingBrowserAuthUrl: String? = null,
    val errorMessage: String? = null,
    val snackbarMessage: String? = null
) {
    val usersById: Map<Long, TaskCartUser>
        get() = users.associateBy { it.id }

    val pendingItemsCount: Int
        get() = items.count { !it.completed }

    val completedItemsCount: Int
        get() = items.count { it.completed }

    val pendingShoppingCount: Int
        get() = items.count { it.kind == ItemKind.SHOPPING && !it.completed }

    val pendingTasksCount: Int
        get() = items.count { it.kind == ItemKind.TASK && !it.completed }
}

class TaskCartViewModel(
    private val repository: TaskCartRepository,
    private val reminderScheduler: ReminderScheduler? = null,
    private val enablePolling: Boolean = true,
    private val autoRestoreSession: Boolean = true,
    private val autoRedirectSso: Boolean = true
) : ViewModel() {

    private val _uiState = MutableStateFlow(TaskCartUiState())
    val uiState: StateFlow<TaskCartUiState> = _uiState.asStateFlow()

    private var lastItemsSyncIso: String? = null
    private var lastReimbursementsSyncIso: String? = null
    private var pollingJob: Job? = null
    private var autoRedirectSuppressed: Boolean = false
    private var handlingCallbackUri: String? = null

    init {
        if (autoRestoreSession) {
            restoreSession()
        }
    }

    fun restoreSession() {
        viewModelScope.launch {
            _uiState.update { it.copy(isCheckingSession = true, errorMessage = null) }
            val snapshot = repository.getStoredSession()
            val token = snapshot.token
            val user = snapshot.user
            if (token.isNullOrBlank() || user == null) {
                val pendingSso = repository.getPendingSso()
                _uiState.update {
                    it.copy(
                        isCheckingSession = false,
                        isAuthenticated = false,
                        serverUrl = snapshot.serverUrl,
                        settings = snapshot.settings,
                        themeConfig = snapshot.themeConfig
                    )
                }
                if (autoRedirectSso && !autoRedirectSuppressed && pendingSso == null && handlingCallbackUri == null) {
                    initiateBrowserSso(snapshot.serverUrl)
                }
                return@launch
            }

            _uiState.update {
                it.copy(
                    isCheckingSession = false,
                    isAuthenticated = true,
                    serverUrl = snapshot.serverUrl,
                    authToken = token,
                    currentUser = user,
                    settings = snapshot.settings,
                    themeConfig = snapshot.themeConfig
                )
            }
            refreshAll(showLoader = true)
            startPollingIfEnabled()
        }
    }

    fun initiateBrowserSso(serverUrl: String = _uiState.value.serverUrl) {
        val cleanUrl = normalizeServerUrl(serverUrl)
        autoRedirectSuppressed = false
        viewModelScope.launch {
            val session = PkceAuth.generatePkceSession(cleanUrl)
            repository.updateServerUrl(cleanUrl)
            repository.savePendingSso(session)
            val startUrl = PkceAuth.buildAuthStartUrl(session)
            _uiState.update {
                it.copy(
                    serverUrl = cleanUrl,
                    pendingBrowserAuthUrl = startUrl,
                    errorMessage = null
                )
            }
        }
    }

    fun consumeBrowserAuthUrl() {
        _uiState.update { it.copy(pendingBrowserAuthUrl = null) }
    }

    fun handleAuthCallback(uriString: String?) {
        val parsed = PkceAuth.parseCallbackUri(uriString) ?: return
        handlingCallbackUri = uriString
        autoRedirectSuppressed = true
        viewModelScope.launch {
            if (!parsed.error.isNullOrBlank()) {
                repository.clearPendingSso()
                handlingCallbackUri = null
                _uiState.update {
                    it.copy(
                        isCheckingSession = false,
                        isExchangingSso = false,
                        errorMessage = "Autenticação cancelada ou recusada (${parsed.error})."
                    )
                }
                return@launch
            }

            val code = parsed.code
            val stateParam = parsed.state
            val pending = repository.getPendingSso()
            if (code.isNullOrBlank() || stateParam.isNullOrBlank() || pending == null || pending.state != stateParam) {
                repository.clearPendingSso()
                handlingCallbackUri = null
                _uiState.update {
                    it.copy(
                        isCheckingSession = false,
                        isExchangingSso = false,
                        errorMessage = "Sessão de login inválida ou expirada. Tente entrar novamente."
                    )
                }
                return@launch
            }

            _uiState.update {
                it.copy(
                    isCheckingSession = false,
                    isExchangingSso = true,
                    pendingBrowserAuthUrl = null,
                    errorMessage = null
                )
            }
            runCatching {
                repository.exchangeAuthCode(
                    serverUrl = pending.serverUrl,
                    code = code,
                    codeVerifier = pending.codeVerifier,
                    redirectUri = TASKCART_CALLBACK_URI
                )
            }.onSuccess { (token, user) ->
                handlingCallbackUri = null
                lastItemsSyncIso = null
                lastReimbursementsSyncIso = null
                _uiState.update {
                    it.copy(
                        isCheckingSession = false,
                        isExchangingSso = false,
                        isAuthenticated = true,
                        serverUrl = pending.serverUrl,
                        authToken = token,
                        currentUser = user,
                        errorMessage = null
                    )
                }
                refreshAll(showLoader = true)
                startPollingIfEnabled()
            }.onFailure { err ->
                handlingCallbackUri = null
                repository.clearPendingSso()
                _uiState.update {
                    it.copy(
                        isCheckingSession = false,
                        isExchangingSso = false,
                        errorMessage = err.message?.takeIf { m -> m.isNotBlank() }
                            ?: "Falha ao concluir autenticação via kazooie.tplinkdns.com."
                    )
                }
            }
        }
    }

    fun login(serverUrl: String, email: String, password: String) {
        val cleanEmail = email.trim()
        if (cleanEmail.isBlank() || password.isBlank()) {
            _uiState.update { it.copy(errorMessage = "Informe e-mail e senha para entrar.") }
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, errorMessage = null) }
            runCatching {
                repository.login(serverUrl, cleanEmail, password)
            }.onSuccess { (token, user) ->
                lastItemsSyncIso = null
                lastReimbursementsSyncIso = null
                _uiState.update {
                    it.copy(
                        isCheckingSession = false,
                        isAuthenticated = true,
                        isLoading = false,
                        serverUrl = serverUrl.trim().trimEnd('/'),
                        authToken = token,
                        currentUser = user,
                        errorMessage = null
                    )
                }
                refreshAll(showLoader = true)
                startPollingIfEnabled()
            }.onFailure { err ->
                _uiState.update {
                    it.copy(
                        isLoading = false,
                        errorMessage = err.message?.takeIf { msg -> msg.isNotBlank() }
                            ?: "Falha ao autenticar no servidor HomeCore."
                    )
                }
            }
        }
    }

    fun logout() {
        pollingJob?.cancel()
        pollingJob = null
        lastItemsSyncIso = null
        lastReimbursementsSyncIso = null
        autoRedirectSuppressed = true
        viewModelScope.launch {
            repository.clearPendingSso()
            repository.logout()
            _uiState.update { state ->
                TaskCartUiState(
                    isCheckingSession = false,
                    isAuthenticated = false,
                    serverUrl = state.serverUrl,
                    themeConfig = state.themeConfig
                )
            }
        }
    }

    fun updateThemeConfig(config: ThemeConfig) {
        _uiState.update { it.copy(themeConfig = config) }
        viewModelScope.launch {
            repository.updateThemeConfig(config)
        }
    }

    fun updateServerUrl(newUrl: String) {
        val clean = newUrl.trim().trimEnd('/')
        if (clean.isBlank()) return
        viewModelScope.launch {
            repository.updateServerUrl(clean)
            _uiState.update { it.copy(serverUrl = clean, snackbarMessage = "Servidor atualizado") }
            if (_uiState.value.isAuthenticated) {
                lastItemsSyncIso = null
                lastReimbursementsSyncIso = null
                refreshAll(showLoader = true)
            }
        }
    }

    fun refreshAll(showLoader: Boolean = false) {
        val token = _uiState.value.authToken ?: return
        val serverUrl = _uiState.value.serverUrl
        viewModelScope.launch {
            if (showLoader) {
                _uiState.update { it.copy(isLoading = true, errorMessage = null) }
            } else {
                _uiState.update { it.copy(isSyncing = true) }
            }

            try {
                val (currentId, users) = repository.fetchUsers(serverUrl, token)
                val itemsDelta = repository.fetchItems(serverUrl, token, since = null)
                val reimbursementsDelta = repository.fetchReimbursements(serverUrl, token, since = null)
                val settings = repository.fetchSettings(serverUrl, token)

                val loadedItems = when (itemsDelta) {
                    is SyncDelta.Updates -> {
                        lastItemsSyncIso = itemsDelta.serverTime
                        itemsDelta.data
                    }
                    SyncDelta.NoChanges -> emptyList()
                }
                val loadedReimbursements = when (reimbursementsDelta) {
                    is SyncDelta.Updates -> {
                        lastReimbursementsSyncIso = reimbursementsDelta.serverTime
                        reimbursementsDelta.data
                    }
                    SyncDelta.NoChanges -> emptyList()
                }

                val resolvedUser = users.firstOrNull { it.id == currentId } ?: _uiState.value.currentUser
                _uiState.update {
                    it.copy(
                        isLoading = false,
                        isSyncing = false,
                        currentUser = resolvedUser,
                        users = users,
                        items = sortItems(loadedItems),
                        reimbursements = sortReimbursements(loadedReimbursements),
                        settings = settings,
                        errorMessage = null
                    )
                }
                syncNotificationSchedules()
                syncAllItemReminders(loadedItems)
            } catch (e: UnauthorizedException) {
                handleUnauthorized(e.message)
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(
                        isLoading = false,
                        isSyncing = false,
                        errorMessage = e.message ?: "Erro ao sincronizar com HomeCore"
                    )
                }
            }
        }
    }

    suspend fun pollUpdatesOnce() {
        val state = _uiState.value
        val token = state.authToken ?: return
        if (!state.isAuthenticated) return
        val serverUrl = state.serverUrl

        try {
            val (_, users) = repository.fetchUsers(serverUrl, token)
            val itemsDelta = repository.fetchItems(serverUrl, token, since = lastItemsSyncIso)
            val reimbDelta = repository.fetchReimbursements(serverUrl, token, since = lastReimbursementsSyncIso)

            val mergedItems = when (itemsDelta) {
                SyncDelta.NoChanges -> _uiState.value.items
                is SyncDelta.Updates -> {
                    lastItemsSyncIso = itemsDelta.serverTime
                    mergeById(_uiState.value.items, itemsDelta.data) { it.id }
                }
            }
            val mergedReimb = when (reimbDelta) {
                SyncDelta.NoChanges -> _uiState.value.reimbursements
                is SyncDelta.Updates -> {
                    lastReimbursementsSyncIso = reimbDelta.serverTime
                    mergeById(_uiState.value.reimbursements, reimbDelta.data) { it.id }
                }
            }

            val sortedMerged = sortItems(mergedItems)
            _uiState.update {
                it.copy(
                    users = users,
                    items = sortedMerged,
                    reimbursements = sortReimbursements(mergedReimb)
                )
            }
            if (itemsDelta is SyncDelta.Updates) {
                syncAllItemReminders(itemsDelta.data)
            }
        } catch (e: UnauthorizedException) {
            handleUnauthorized(e.message)
        } catch (_: Exception) {
            // Silent retry on next polling cycle
        }
    }

    fun createItem(
        kind: ItemKind,
        title: String,
        quantityOrSubtitle: String,
        notes: String,
        urgent: Boolean,
        alertAtSupermarket: Boolean,
        reminderTime: String?,
        reminderAt: String? = null,
        timerMinutes: Int?,
        assignedToUserId: Long?,
        onSuccess: () -> Unit
    ) {
        val state = _uiState.value
        val token = state.authToken ?: return
        val cleanTitle = title.trim()
        if (cleanTitle.isBlank()) {
            _uiState.update { it.copy(snackbarMessage = "Informe um título antes de salvar") }
            return
        }

        viewModelScope.launch {
            _uiState.update { it.copy(isSaving = true) }
            runCatching {
                repository.createItem(
                    state.serverUrl,
                    token,
                    CreateItemRequest(
                        kind = kind,
                        title = cleanTitle,
                        quantityOrSubtitle = quantityOrSubtitle.trim(),
                        notes = notes.trim().take(280),
                        urgent = urgent,
                        alertAtSupermarket = alertAtSupermarket,
                        reminderTime = reminderTime?.trim()?.takeIf { it.isNotBlank() },
                        reminderAt = reminderAt?.trim()?.takeIf { it.isNotBlank() },
                        timerMinutes = timerMinutes?.takeIf { it > 0 },
                        assignedToUserId = assignedToUserId
                    )
                )
            }.onSuccess { created ->
                _uiState.update {
                    it.copy(
                        isSaving = false,
                        items = sortItems(mergeById(it.items, listOf(created)) { item -> item.id }),
                        snackbarMessage = if (kind == ItemKind.SHOPPING) "Item adicionado" else "Tarefa adicionada"
                    )
                }
                syncItemReminder(created)
                syncNotificationSchedules()
                onSuccess()
            }.onFailure { err ->
                if (err is UnauthorizedException) {
                    handleUnauthorized(err.message)
                } else {
                    _uiState.update {
                        it.copy(isSaving = false, snackbarMessage = err.message ?: "Erro ao salvar item")
                    }
                }
            }
        }
    }

    fun updateItem(
        id: Long,
        title: String,
        quantityOrSubtitle: String,
        notes: String,
        urgent: Boolean,
        alertAtSupermarket: Boolean,
        reminderTime: String?,
        reminderAt: String? = null,
        timerMinutes: Int?,
        assignedToUserId: Long?,
        onSuccess: () -> Unit
    ) {
        val state = _uiState.value
        val token = state.authToken ?: return
        val cleanTitle = title.trim()
        if (cleanTitle.isBlank()) {
            _uiState.update { it.copy(snackbarMessage = "O nome do item não pode ficar vazio") }
            return
        }

        viewModelScope.launch {
            _uiState.update { it.copy(isSaving = true) }
            runCatching {
                repository.updateItem(
                    state.serverUrl,
                    token,
                    id,
                    UpdateItemRequest(
                        title = cleanTitle,
                        quantityOrSubtitle = quantityOrSubtitle.trim(),
                        notes = notes.trim().take(280),
                        urgent = urgent,
                        alertAtSupermarket = alertAtSupermarket,
                        reminderTime = reminderTime?.trim()?.takeIf { it.isNotBlank() },
                        reminderAt = reminderAt?.trim()?.takeIf { it.isNotBlank() },
                        timerMinutes = timerMinutes?.takeIf { it > 0 },
                        assignedToUserId = assignedToUserId
                    )
                )
            }.onSuccess { updated ->
                _uiState.update {
                    it.copy(
                        isSaving = false,
                        items = sortItems(mergeById(it.items, listOf(updated)) { item -> item.id }),
                        snackbarMessage = "Item atualizado"
                    )
                }
                syncItemReminder(updated)
                onSuccess()
            }.onFailure { err ->
                if (err is UnauthorizedException) {
                    handleUnauthorized(err.message)
                } else {
                    _uiState.update {
                        it.copy(isSaving = false, snackbarMessage = err.message ?: "Erro ao atualizar item")
                    }
                }
            }
        }
    }

    fun toggleItem(item: TaskCartItem) {
        val state = _uiState.value
        val token = state.authToken ?: return
        viewModelScope.launch {
            runCatching {
                repository.toggleItem(state.serverUrl, token, item.id)
            }.onSuccess { updated ->
                _uiState.update {
                    it.copy(items = sortItems(mergeById(it.items, listOf(updated)) { entry -> entry.id }))
                }
                syncItemReminder(updated)
                syncNotificationSchedules()
            }.onFailure { err ->
                if (err is UnauthorizedException) {
                    handleUnauthorized(err.message)
                } else {
                    _uiState.update { it.copy(snackbarMessage = err.message ?: "Erro ao atualizar status") }
                }
            }
        }
    }

    fun deleteItem(id: Long, onSuccess: () -> Unit) {
        val state = _uiState.value
        val token = state.authToken ?: return
        viewModelScope.launch {
            _uiState.update { it.copy(isSaving = true) }
            runCatching {
                repository.deleteItem(state.serverUrl, token, id)
            }.onSuccess {
                reminderScheduler?.cancelItemReminder(id)
                _uiState.update {
                    it.copy(
                        isSaving = false,
                        items = it.items.filterNot { item -> item.id == id },
                        snackbarMessage = "Item excluído"
                    )
                }
                syncNotificationSchedules()
                onSuccess()
            }.onFailure { err ->
                if (err is UnauthorizedException) {
                    handleUnauthorized(err.message)
                } else {
                    _uiState.update {
                        it.copy(isSaving = false, snackbarMessage = err.message ?: "Erro ao excluir item")
                    }
                }
            }
        }
    }

    fun createReimbursement(
        description: String,
        notes: String,
        recipientUserId: Long,
        receiptFilename: String,
        receiptMime: String?,
        receiptBase64: String,
        onSuccess: () -> Unit
    ) {
        val state = _uiState.value
        val token = state.authToken ?: return
        if (receiptBase64.isBlank()) {
            _uiState.update { it.copy(snackbarMessage = "Anexe a foto do comprovante") }
            return
        }

        viewModelScope.launch {
            _uiState.update { it.copy(isSaving = true) }
            runCatching {
                repository.createReimbursement(
                    state.serverUrl,
                    token,
                    CreateReimbursementRequest(
                        description = description.trim().takeIf { it.isNotBlank() },
                        notes = notes.trim().take(280).takeIf { it.isNotBlank() },
                        recipientUserId = recipientUserId,
                        receiptFilename = receiptFilename.ifBlank { "comprovante_nota.jpg" },
                        receiptMime = receiptMime,
                        receiptBase64 = receiptBase64
                    )
                )
            }.onSuccess { created ->
                _uiState.update {
                    it.copy(
                        isSaving = false,
                        reimbursements = sortReimbursements(
                            mergeById(it.reimbursements, listOf(created)) { entry -> entry.id }
                        ),
                        snackbarMessage = "Reembolso enviado"
                    )
                }
                onSuccess()
            }.onFailure { err ->
                if (err is UnauthorizedException) {
                    handleUnauthorized(err.message)
                } else {
                    _uiState.update {
                        it.copy(isSaving = false, snackbarMessage = err.message ?: "Erro ao enviar reembolso")
                    }
                }
            }
        }
    }

    fun updateReimbursementStatus(id: Long, status: ReimbursementStatus) {
        val state = _uiState.value
        val token = state.authToken ?: return
        viewModelScope.launch {
            runCatching {
                repository.updateReimbursementStatus(state.serverUrl, token, id, status)
            }.onSuccess { updated ->
                _uiState.update {
                    it.copy(
                        reimbursements = sortReimbursements(
                            mergeById(it.reimbursements, listOf(updated)) { entry -> entry.id }
                        ),
                        snackbarMessage = if (status == ReimbursementStatus.PAID) {
                            "Reembolso marcado como pago"
                        } else {
                            "Reembolso reaberto"
                        }
                    )
                }
            }.onFailure { err ->
                if (err is UnauthorizedException) {
                    handleUnauthorized(err.message)
                } else {
                    _uiState.update { it.copy(snackbarMessage = err.message ?: "Erro ao atualizar reembolso") }
                }
            }
        }
    }

    fun deleteReimbursement(id: Long) {
        val state = _uiState.value
        val token = state.authToken ?: return
        viewModelScope.launch {
            runCatching {
                repository.deleteReimbursement(state.serverUrl, token, id)
            }.onSuccess {
                _uiState.update {
                    it.copy(
                        reimbursements = it.reimbursements.filterNot { r -> r.id == id },
                        snackbarMessage = "Reembolso excluído"
                    )
                }
            }.onFailure { err ->
                if (err is UnauthorizedException) {
                    handleUnauthorized(err.message)
                } else {
                    _uiState.update { it.copy(snackbarMessage = err.message ?: "Erro ao excluir reembolso") }
                }
            }
        }
    }

    fun updateSettings(newSettings: TaskCartSettings) {
        val state = _uiState.value
        val token = state.authToken ?: return
        val previous = state.settings
        _uiState.update { it.copy(settings = newSettings) }
        viewModelScope.launch {
            runCatching {
                repository.updateSettings(state.serverUrl, token, newSettings)
            }.onSuccess { saved ->
                _uiState.update { it.copy(settings = saved) }
                syncNotificationSchedules()
            }.onFailure { err ->
                if (err is UnauthorizedException) {
                    handleUnauthorized(err.message)
                } else {
                    _uiState.update {
                        it.copy(
                            settings = previous,
                            snackbarMessage = err.message ?: "Erro ao salvar ajustes"
                        )
                    }
                }
            }
        }
    }

    fun receiptUrl(id: Long): String = repository.receiptImageUrl(_uiState.value.serverUrl, id)

    fun clearSnackbar() {
        _uiState.update { it.copy(snackbarMessage = null) }
    }

    fun clearError() {
        _uiState.update { it.copy(errorMessage = null) }
    }

    private fun startPollingIfEnabled() {
        if (!enablePolling) return
        pollingJob?.cancel()
        pollingJob = viewModelScope.launch {
            while (isActive) {
                delay(15_000L)
                pollUpdatesOnce()
            }
        }
    }

    private fun handleUnauthorized(message: String?) {
        pollingJob?.cancel()
        pollingJob = null
        lastItemsSyncIso = null
        lastReimbursementsSyncIso = null
        autoRedirectSuppressed = true
        viewModelScope.launch {
            repository.clearPendingSso()
            repository.logout()
            _uiState.update { state ->
                TaskCartUiState(
                    isCheckingSession = false,
                    isAuthenticated = false,
                    serverUrl = state.serverUrl,
                    themeConfig = state.themeConfig,
                    errorMessage = message?.takeIf { it.isNotBlank() } ?: "Sessão expirada. Entre novamente."
                )
            }
        }
    }

    private fun syncAllItemReminders(items: List<TaskCartItem>) {
        items.forEach { syncItemReminder(it) }
    }

    private fun syncItemReminder(item: TaskCartItem) {
        val scheduler = reminderScheduler ?: return
        val alertsEnabled = _uiState.value.settings.taskTimerAlertsEnabled
        if (item.completed || !alertsEnabled) {
            scheduler.cancelItemReminder(item.id)
            return
        }

        val scheduledInstant = parseIsoInstant(item.reminderAt)
        val triggerAtMillis = when {
            scheduledInstant != null -> {
                if (computeReminderDelayMillis(item.reminderAt) != null) {
                    scheduledInstant.toEpochMilli()
                } else {
                    null
                }
            }
            item.timerMinutes != null && item.timerMinutes > 0 -> {
                System.currentTimeMillis() + item.timerMinutes * 60_000L
            }
            else -> null
        }

        if (triggerAtMillis == null) {
            scheduler.cancelItemReminder(item.id)
            return
        }

        scheduler.scheduleItemReminder(
            itemId = item.id,
            kind = item.kind,
            title = item.title,
            subtitle = item.quantityOrSubtitle.ifBlank { item.notes },
            triggerAtMillis = triggerAtMillis
        )
    }

    private fun syncNotificationSchedules() {
        val state = _uiState.value
        reminderScheduler?.syncDailySummary(
            enabled = state.settings.dailyPushEnabled,
            pendingCount = state.pendingItemsCount
        )
        reminderScheduler?.syncBackgroundLocation(
            enabled = state.settings.backgroundGeofenceEnabled,
            radiusMeters = state.settings.supermarketRadiusMeters
        )
    }

    private fun <T> mergeById(existing: List<T>, incoming: List<T>, idSelector: (T) -> Long): List<T> {
        val map = LinkedHashMap<Long, T>(existing.size + incoming.size)
        existing.forEach { map[idSelector(it)] = it }
        incoming.forEach { map[idSelector(it)] = it }
        return map.values.toList()
    }

    private fun sortItems(items: List<TaskCartItem>): List<TaskCartItem> =
        items.sortedWith(
            compareBy<TaskCartItem> { it.completed }
                .thenByDescending { it.urgent }
                .thenByDescending { it.updatedAt }
                .thenByDescending { it.id }
        )

    private fun sortReimbursements(list: List<TaskCartReimbursement>): List<TaskCartReimbursement> =
        list.sortedWith(
            compareBy<TaskCartReimbursement> { it.status != ReimbursementStatus.PROCESSING }
                .thenByDescending { it.updatedAt }
                .thenByDescending { it.id }
        )
}
