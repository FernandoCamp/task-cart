package com.homecore.taskcart.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.homecore.taskcart.assist.AssistFlowRouter
import com.homecore.taskcart.assist.AssistJobTracker
import com.homecore.taskcart.assist.AssistResultFormatter
import com.homecore.taskcart.data.local.SessionPreferences
import com.homecore.taskcart.data.local.isAllowedServerUrl
import com.homecore.taskcart.data.local.normalizeServerUrl
import com.homecore.taskcart.data.model.AssistIngestRequest
import com.homecore.taskcart.data.model.CreateItemRequest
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
import com.homecore.taskcart.data.model.computeReminderDelayMillis
import com.homecore.taskcart.data.model.parseIsoInstant
import com.homecore.taskcart.data.remote.PkceAuth
import com.homecore.taskcart.data.remote.SyncDelta
import com.homecore.taskcart.data.remote.TASKCART_CALLBACK_URI
import com.homecore.taskcart.data.remote.UnauthorizedException
import com.homecore.taskcart.data.repository.TaskCartRepository
import com.homecore.taskcart.notifications.ReminderScheduler
import com.homecore.taskcart.ui.theme.ThemeConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.TimeZone

data class PendingAssistReimbursement(
    val evidence: String,
    val missingFields: List<String>
)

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
    val assistDefaultHour: Int = SessionPreferences.DEFAULT_ASSIST_HOUR,
    val assistModelUrl: String = SessionPreferences.DEFAULT_ASSIST_MODEL_URL,
    val assistAutoDownloadModel: Boolean = true,
    val assistServerOnline: Boolean? = null,
    val assistServerModel: String? = null,
    val pendingAssistReimbursement: PendingAssistReimbursement? = null,
    val isLoading: Boolean = false,
    val isSaving: Boolean = false,
    val isSyncing: Boolean = false,
    val isProcessingVoice: Boolean = false,
    val voiceStatusLabel: String? = null,
    val isRedirectingSso: Boolean = false,
    val isExchangingSso: Boolean = false,
    val pendingBrowserAuthUrl: String? = null,
    val errorMessage: String? = null,
    val snackbarMessage: String? = null
) {
    val usersById: Map<Long, TaskCartUser> by lazy(LazyThreadSafetyMode.PUBLICATION) {
        users.associateBy { it.id }
    }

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
    private val autoRedirectSso: Boolean = true,
    private val onVoiceJobAccepted: ((String) -> Unit)? = null,
    private val onVoiceJobDelivered: ((String) -> Unit)? = null
) : ViewModel() {

    private val _uiState = MutableStateFlow(TaskCartUiState())
    val uiState: StateFlow<TaskCartUiState> = _uiState.asStateFlow()

    private var lastItemsSyncIso: String? = null
    private var lastReimbursementsSyncIso: String? = null
    private var streamJob: Job? = null
    private var activeCategory: TaskCartStreamCategory = TaskCartStreamCategory.TASKS
    private var isAppInForeground: Boolean = true
    private var autoRedirectSuppressed: Boolean = false
    private var handlingCallbackUri: String? = null
    private data class ReminderSignature(
        val triggerAtMillis: Long,
        val kind: ItemKind,
        val title: String,
        val subtitle: String
    )
    private val scheduledReminderSignatures = mutableMapOf<Long, ReminderSignature>()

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
                val shouldAutoRedirect = autoRedirectSso && !autoRedirectSuppressed && handlingCallbackUri == null
                _uiState.update {
                    it.copy(
                        isCheckingSession = false,
                        isAuthenticated = false,
                        isRedirectingSso = shouldAutoRedirect,
                        serverUrl = snapshot.serverUrl,
                        settings = snapshot.settings,
                        themeConfig = snapshot.themeConfig,
                        assistDefaultHour = snapshot.assistDefaultHour,
                        assistModelUrl = snapshot.assistModelUrl,
                        assistAutoDownloadModel = snapshot.assistAutoDownloadModel
                    )
                }
                if (shouldAutoRedirect) {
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
                    themeConfig = snapshot.themeConfig,
                    assistDefaultHour = snapshot.assistDefaultHour,
                    assistModelUrl = snapshot.assistModelUrl,
                    assistAutoDownloadModel = snapshot.assistAutoDownloadModel
                )
            }
            refreshAll(showLoader = true)
            restartLiveStream()
        }
    }

    fun initiateBrowserSso(serverUrl: String = _uiState.value.serverUrl) {
        val cleanUrl = normalizeServerUrl(serverUrl)
        autoRedirectSuppressed = false
        _uiState.update {
            it.copy(
                isRedirectingSso = true,
                errorMessage = null
            )
        }
        viewModelScope.launch {
            val session = PkceAuth.generatePkceSession(cleanUrl)
            repository.updateServerUrl(cleanUrl)
            repository.savePendingSso(session)
            val startUrl = PkceAuth.buildAuthStartUrl(session)
            _uiState.update {
                it.copy(
                    serverUrl = cleanUrl,
                    isRedirectingSso = true,
                    pendingBrowserAuthUrl = startUrl,
                    errorMessage = null
                )
            }
        }
    }

    fun consumeBrowserAuthUrl() {
        _uiState.update { it.copy(pendingBrowserAuthUrl = null) }
    }

    fun onBrowserAuthCancelledByUser() {
        val state = _uiState.value
        if (!state.isAuthenticated && state.isRedirectingSso && !state.isExchangingSso && handlingCallbackUri == null) {
            autoRedirectSuppressed = true
            _uiState.update {
                it.copy(
                    isRedirectingSso = false
                )
            }
        }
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
                        isRedirectingSso = false,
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
                        isRedirectingSso = false,
                        isExchangingSso = false,
                        errorMessage = "Sessão de login inválida ou expirada. Tente entrar novamente."
                    )
                }
                return@launch
            }

            _uiState.update {
                it.copy(
                    isCheckingSession = false,
                    isRedirectingSso = false,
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
                        isRedirectingSso = false,
                        isExchangingSso = false,
                        isAuthenticated = true,
                        serverUrl = pending.serverUrl,
                        authToken = token,
                        currentUser = user,
                        errorMessage = null
                    )
                }
                refreshAll(showLoader = true)
                restartLiveStream()
            }.onFailure { err ->
                handlingCallbackUri = null
                repository.clearPendingSso()
                _uiState.update {
                    it.copy(
                        isCheckingSession = false,
                        isRedirectingSso = false,
                        isExchangingSso = false,
                        errorMessage = err.message?.takeIf { m -> m.isNotBlank() }
                            ?: "Falha ao concluir autenticação via Google OAuth."
                    )
                }
            }
        }
    }

    fun logout() {
        streamJob?.cancel()
        streamJob = null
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

    fun openAssistReimbursement(evidence: String, missingFields: List<String>) {
        if (evidence.isBlank()) return
        _uiState.update {
            it.copy(
                pendingAssistReimbursement = PendingAssistReimbursement(
                    evidence = evidence.trim(),
                    missingFields = missingFields
                )
            )
        }
    }

    fun consumeAssistReimbursement() {
        _uiState.update { it.copy(pendingAssistReimbursement = null) }
    }

    fun updateAssistDefaultHour(hour: Int) {
        val safeHour = hour.coerceIn(0, 23)
        _uiState.update { it.copy(assistDefaultHour = safeHour) }
        viewModelScope.launch {
            repository.updateAssistDefaultHour(safeHour)
        }
    }

    fun updateAssistModelUrl(url: String) {
        val clean = url.trim().ifBlank { SessionPreferences.DEFAULT_ASSIST_MODEL_URL }
        _uiState.update { it.copy(assistModelUrl = clean, snackbarMessage = "URL do modelo atualizada") }
        viewModelScope.launch {
            repository.updateAssistModelUrl(clean)
        }
    }

    fun updateAssistAutoDownload(enabled: Boolean) {
        _uiState.update { it.copy(assistAutoDownloadModel = enabled) }
        viewModelScope.launch {
            repository.updateAssistAutoDownload(enabled)
        }
    }

    fun refreshAssistHealth() {
        val state = _uiState.value
        val token = state.authToken ?: return
        viewModelScope.launch {
            val health = repository.checkAssistHealth(state.serverUrl, token)
            _uiState.update {
                it.copy(
                    assistServerOnline = health?.llamaServerOnline ?: false,
                    assistServerModel = health?.model?.takeIf { m -> m.isNotBlank() }
                )
            }
        }
    }

    fun updateServerUrl(newUrl: String) {
        val clean = newUrl.trim().trimEnd('/')
        if (clean.isBlank()) return
        if (!isAllowedServerUrl(clean)) {
            _uiState.update {
                it.copy(snackbarMessage = "URL inválida. Use HTTPS ou servidor local permitido.")
            }
            return
        }
        viewModelScope.launch {
            repository.updateServerUrl(clean)
            _uiState.update { it.copy(serverUrl = clean, snackbarMessage = "Servidor atualizado") }
            if (_uiState.value.isAuthenticated) {
                lastItemsSyncIso = null
                lastReimbursementsSyncIso = null
                refreshAll(showLoader = true)
                restartLiveStream()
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
        val cleanTitle = title.trim().take(200)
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
                        quantityOrSubtitle = quantityOrSubtitle.trim().take(200),
                        notes = notes.trim().take(280),
                        urgent = urgent,
                        alertAtSupermarket = alertAtSupermarket,
                        reminderTime = reminderTime?.trim()?.takeIf { it.isNotBlank() },
                        reminderAt = reminderAt?.trim()?.takeIf { it.isNotBlank() },
                        timerMinutes = timerMinutes?.takeIf { it in 1..10_080 },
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
        val cleanTitle = title.trim().take(200)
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
                        quantityOrSubtitle = quantityOrSubtitle.trim().take(200),
                        notes = notes.trim().take(280),
                        urgent = urgent,
                        alertAtSupermarket = alertAtSupermarket,
                        reminderTime = reminderTime?.trim()?.takeIf { it.isNotBlank() },
                        reminderAt = reminderAt?.trim()?.takeIf { it.isNotBlank() },
                        timerMinutes = timerMinutes?.takeIf { it in 1..10_080 },
                        assignedToUserId = assignedToUserId
                    )
                )
            }.onSuccess { updated ->
                _uiState.update {
                    it.copy(
                        isSaving = false,
                        items = sortItems(mergeById(it.items, listOf(updated)) { item -> item.id }),
                        snackbarMessage = if (updated.kind == ItemKind.SHOPPING) "Item atualizado" else "Tarefa atualizada"
                    )
                }
                syncItemReminder(updated)
                syncNotificationSchedules()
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

    fun submitVoiceCapture(wavFile: File) {
        val state = _uiState.value
        val token = state.authToken
        if (token.isNullOrBlank()) {
            wavFile.delete()
            _uiState.update { it.copy(snackbarMessage = "Faça login para usar o comando de voz.") }
            return
        }
        if (state.isProcessingVoice) {
            wavFile.delete()
            return
        }

        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isProcessingVoice = true,
                    voiceStatusLabel = "Enviando áudio…"
                )
            }
            var finalMessage: String? = null
            var unauthorizedMessage: String? = null
            try {
                val wavBytes = withContext(Dispatchers.IO) {
                    wavFile.readBytes()
                }
                val tzOffsetMinutes = TimeZone.getDefault().getOffset(System.currentTimeMillis()) / 60_000
                val accepted = repository.submitVoiceAsync(
                    serverUrl = state.serverUrl,
                    token = token,
                    wavBytes = wavBytes,
                    defaultHour = state.assistDefaultHour,
                    timezoneOffsetMinutes = tzOffsetMinutes
                )

                if (accepted.ok && accepted.jobId.isNotBlank()) {
                    onVoiceJobAccepted?.invoke(accepted.jobId)
                    finalMessage = if (enablePolling) {
                        "Áudio enviado! Processando em segundo plano…"
                    } else {
                        "Áudio enviado! Você será avisado ao concluir."
                    }
                } else {
                    finalMessage = "Falha ao enfileirar áudio no servidor."
                }
            } catch (err: Throwable) {
                if (err is CancellationException) throw err
                if (err is UnauthorizedException) {
                    unauthorizedMessage = err.message ?: ""
                } else {
                    finalMessage = err.message ?: "Erro ao processar áudio"
                }
            } finally {
                withContext(NonCancellable + Dispatchers.IO) {
                    runCatching { wavFile.delete() }
                }
            }

            if (unauthorizedMessage != null) {
                _uiState.update { it.copy(isProcessingVoice = false, voiceStatusLabel = null) }
                handleUnauthorized(unauthorizedMessage)
            } else {
                _uiState.update {
                    it.copy(
                        isProcessingVoice = false,
                        voiceStatusLabel = null,
                        snackbarMessage = finalMessage
                    )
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

    fun setActiveCategory(category: TaskCartStreamCategory) {
        if (activeCategory == category && streamJob?.isActive == true) return
        activeCategory = category
        restartLiveStream()
    }

    fun setAppForeground(inForeground: Boolean) {
        if (isAppInForeground == inForeground) return
        isAppInForeground = inForeground
        if (inForeground) {
            restartLiveStream()
        } else {
            streamJob?.cancel()
            streamJob = null
        }
    }

    override fun onCleared() {
        super.onCleared()
        streamJob?.cancel()
        streamJob = null
    }

    private fun restartLiveStream() {
        streamJob?.cancel()
        streamJob = null
        if (!enablePolling || !isAppInForeground) return
        val state = _uiState.value
        val token = state.authToken
        if (!state.isAuthenticated || token.isNullOrBlank()) return

        val serverUrl = state.serverUrl
        val category = activeCategory
        streamJob = viewModelScope.launch {
            var retryDelayMs = 1_000L
            while (isActive) {
                try {
                    repository.observeCategoryStream(serverUrl, token, category).collect { event ->
                        retryDelayMs = 1_000L
                        applyStreamEvent(event)
                    }
                    if (!isActive) break
                } catch (e: CancellationException) {
                    throw e
                } catch (e: UnauthorizedException) {
                    handleUnauthorized(e.message)
                    break
                } catch (_: Exception) {
                    // Exponential backoff reconnect below
                }
                if (!isActive) break
                delay(retryDelayMs)
                retryDelayMs = (retryDelayMs * 2L).coerceAtMost(10_000L)
            }
        }
    }

    private suspend fun applyStreamEvent(event: TaskCartStreamEvent) {
        val assist = event.assistResult
        if (assist != null && assist.jobId.isNotBlank() && AssistJobTracker.markDelivered(assist.jobId)) {
            onVoiceJobDelivered?.invoke(assist.jobId)
            val touchedItems = assist.createdItems + assist.updatedItems + assist.resolvedItems
            val formatted = AssistResultFormatter.format(assist)
            _uiState.update { current ->
                val mergedItems = if (touchedItems.isNotEmpty()) {
                    sortItems(mergeById(current.items, touchedItems) { it.id })
                } else {
                    current.items
                }
                current.copy(items = mergedItems, snackbarMessage = formatted.bannerMessage)
            }
            assist.resolvedItems.forEach { reminderScheduler?.cancelItemReminder(it.id) }
            if (touchedItems.isNotEmpty()) {
                syncAllItemReminders(assist.createdItems + assist.updatedItems)
                syncNotificationSchedules()
            }
        }

        if (event.category != activeCategory.queryValue) return

        val incomingUsers = event.users
        if (incomingUsers != null) {
            _uiState.update { state ->
                val resolvedId = event.currentUserId ?: state.currentUser?.id
                val resolvedUser = resolvedId?.let { id ->
                    incomingUsers.firstOrNull { it.id == id }
                } ?: state.currentUser
                state.copy(users = incomingUsers, currentUser = resolvedUser)
            }
        }

        when (event.category) {
            TaskCartStreamCategory.TASKS.queryValue,
            TaskCartStreamCategory.SHOPPING.queryValue -> {
                val targetKind = if (event.category == TaskCartStreamCategory.TASKS.queryValue) {
                    ItemKind.TASK
                } else {
                    ItemKind.SHOPPING
                }
                val incomingItems = event.items
                val deletedIds = event.deletedItemIds.orEmpty()
                if (incomingItems != null || deletedIds.isNotEmpty()) {
                    val removedIds = mutableListOf<Long>()
                    _uiState.update { state ->
                        val updatedItems = if (event.incremental == false) {
                            val newList = incomingItems.orEmpty()
                            val newIdSet = newList.mapTo(HashSet(newList.size)) { it.id }
                            state.items
                                .filter { it.kind == targetKind && it.id !in newIdSet }
                                .forEach { removedIds.add(it.id) }
                            val preservedOther = state.items.filter { it.kind != targetKind }
                            sortItems(preservedOther + newList)
                        } else {
                            val deleteSet = deletedIds.toHashSet()
                            removedIds.addAll(deletedIds)
                            val remaining = if (deleteSet.isEmpty()) {
                                state.items
                            } else {
                                state.items.filterNot { it.id in deleteSet }
                            }
                            sortItems(mergeById(remaining, incomingItems.orEmpty()) { it.id })
                        }
                        state.copy(items = updatedItems)
                    }
                    lastItemsSyncIso = event.serverTime
                    removedIds.forEach { reminderScheduler?.cancelItemReminder(it) }
                    syncAllItemReminders(incomingItems.orEmpty())
                    syncNotificationSchedules()
                }
            }

            TaskCartStreamCategory.REIMBURSEMENTS.queryValue -> {
                val incomingReimb = event.reimbursements
                val deletedIds = event.deletedReimbursementIds.orEmpty()
                if (incomingReimb != null || deletedIds.isNotEmpty()) {
                    _uiState.update { state ->
                        val updatedReimb = if (event.incremental == false) {
                            sortReimbursements(incomingReimb.orEmpty())
                        } else {
                            val deleteSet = deletedIds.toHashSet()
                            val remaining = if (deleteSet.isEmpty()) {
                                state.reimbursements
                            } else {
                                state.reimbursements.filterNot { it.id in deleteSet }
                            }
                            sortReimbursements(mergeById(remaining, incomingReimb.orEmpty()) { it.id })
                        }
                        state.copy(reimbursements = updatedReimb)
                    }
                    lastReimbursementsSyncIso = event.serverTime
                }
            }

            TaskCartStreamCategory.SETTINGS.queryValue -> {
                val incomingSettings = event.settings
                if (incomingSettings != null) {
                    _uiState.update { it.copy(settings = incomingSettings) }
                    repository.cacheSettings(incomingSettings)
                    syncNotificationSchedules()
                }
            }
        }
    }

    private fun handleUnauthorized(message: String?) {
        streamJob?.cancel()
        streamJob = null
        lastItemsSyncIso = null
        lastReimbursementsSyncIso = null
        viewModelScope.launch {
            val serverUrl = _uiState.value.serverUrl
            repository.clearPendingSso()
            repository.logout()
            _uiState.update { state ->
                TaskCartUiState(
                    isCheckingSession = false,
                    isAuthenticated = false,
                    isRedirectingSso = autoRedirectSso,
                    serverUrl = state.serverUrl,
                    themeConfig = state.themeConfig,
                    errorMessage = if (autoRedirectSso) null else (message?.takeIf { it.isNotBlank() } ?: "Sessão expirada. Entre novamente.")
                )
            }
            if (autoRedirectSso) {
                initiateBrowserSso(serverUrl)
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
            scheduledReminderSignatures.remove(item.id)
            scheduler.cancelItemReminder(item.id)
            return
        }

        val triggerAtMillis = computeItemReminderTriggerAtMillis(item)
        if (triggerAtMillis == null) {
            scheduledReminderSignatures.remove(item.id)
            scheduler.cancelItemReminder(item.id)
            return
        }

        val subtitle = item.quantityOrSubtitle.ifBlank { item.notes }
        val signature = ReminderSignature(
            triggerAtMillis = triggerAtMillis,
            kind = item.kind,
            title = item.title,
            subtitle = subtitle
        )
        if (scheduledReminderSignatures[item.id] == signature) {
            return
        }
        scheduledReminderSignatures[item.id] = signature
        scheduler.scheduleItemReminder(
            itemId = item.id,
            kind = item.kind,
            title = item.title,
            subtitle = subtitle,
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

internal fun computeItemReminderTriggerAtMillis(
    item: TaskCartItem,
    nowMillis: Long = System.currentTimeMillis()
): Long? {
    val scheduledInstant = parseIsoInstant(item.reminderAt)
    if (scheduledInstant != null) {
        val trigger = scheduledInstant.toEpochMilli()
        return trigger.takeIf { it > nowMillis }
    }
    val minutes = item.timerMinutes
    if (minutes != null && minutes > 0) {
        val anchor = parseIsoInstant(item.updatedAt) ?: parseIsoInstant(item.createdAt)
        val anchorMs = anchor?.toEpochMilli() ?: return null
        val trigger = anchorMs + minutes * 60_000L
        return trigger.takeIf { it > nowMillis }
    }
    return null
}
