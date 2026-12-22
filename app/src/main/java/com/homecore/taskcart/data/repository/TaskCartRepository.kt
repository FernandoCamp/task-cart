package com.homecore.taskcart.data.repository

import com.homecore.taskcart.data.local.SessionPreferences
import com.homecore.taskcart.data.local.StoredSession
import com.homecore.taskcart.data.local.normalizeServerUrl
import com.homecore.taskcart.data.model.AssistHealthResponse
import com.homecore.taskcart.data.model.AssistIngestRequest
import com.homecore.taskcart.data.model.AssistIngestResponse
import com.homecore.taskcart.data.model.CreateItemRequest
import com.homecore.taskcart.data.model.VoiceAsyncAcceptedResponse
import com.homecore.taskcart.data.model.VoiceTranscribeResponse
import com.homecore.taskcart.data.model.CreateReimbursementRequest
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
import com.homecore.taskcart.data.remote.TaskCartApiClient
import com.homecore.taskcart.ui.theme.ThemeConfig
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow

data class RestoredAuth(
    val serverUrl: String,
    val token: String,
    val user: TaskCartUser,
    val settings: TaskCartSettings
)

interface TaskCartRepository {
    val sessionFlow: Flow<StoredSession>

    suspend fun getStoredSession(): StoredSession
    suspend fun savePendingSso(session: PkceSession)
    suspend fun getPendingSso(): PkceSession?
    suspend fun clearPendingSso()
    suspend fun exchangeAuthCode(
        serverUrl: String,
        code: String,
        codeVerifier: String,
        redirectUri: String
    ): Pair<String, TaskCartUser>
    suspend fun logout()
    suspend fun updateServerUrl(serverUrl: String)
    suspend fun fetchUsers(serverUrl: String, token: String): Pair<Long, List<TaskCartUser>>
    suspend fun fetchItems(serverUrl: String, token: String, since: String? = null): SyncDelta<TaskCartItem>
    suspend fun createItem(serverUrl: String, token: String, request: CreateItemRequest): TaskCartItem
    suspend fun updateItem(serverUrl: String, token: String, id: Long, request: UpdateItemRequest): TaskCartItem
    suspend fun toggleItem(serverUrl: String, token: String, id: Long): TaskCartItem
    suspend fun deleteItem(serverUrl: String, token: String, id: Long)
    suspend fun fetchReimbursements(
        serverUrl: String,
        token: String,
        since: String? = null
    ): SyncDelta<TaskCartReimbursement>

    suspend fun createReimbursement(
        serverUrl: String,
        token: String,
        request: CreateReimbursementRequest
    ): TaskCartReimbursement

    suspend fun updateReimbursementStatus(
        serverUrl: String,
        token: String,
        id: Long,
        status: ReimbursementStatus
    ): TaskCartReimbursement

    suspend fun deleteReimbursement(serverUrl: String, token: String, id: Long)
    suspend fun fetchSettings(serverUrl: String, token: String): TaskCartSettings
    suspend fun updateSettings(serverUrl: String, token: String, settings: TaskCartSettings): TaskCartSettings
    suspend fun updateThemeConfig(config: ThemeConfig)
    fun receiptImageUrl(serverUrl: String, id: Long): String
    fun observeCategoryStream(
        serverUrl: String,
        token: String,
        category: TaskCartStreamCategory
    ): Flow<TaskCartStreamEvent> = emptyFlow()
    suspend fun cacheSettings(settings: TaskCartSettings) = Unit
    suspend fun updateAssistDefaultHour(hour: Int) = Unit
    suspend fun updateAssistModelUrl(url: String) = Unit
    suspend fun updateAssistAutoDownload(enabled: Boolean) = Unit
    suspend fun checkAssistHealth(serverUrl: String, token: String): AssistHealthResponse? = null
    suspend fun transcribeVoice(serverUrl: String, token: String, wavBytes: ByteArray): VoiceTranscribeResponse =
        VoiceTranscribeResponse(ok = false, text = "")
    suspend fun submitVoiceAsync(
        serverUrl: String,
        token: String,
        wavBytes: ByteArray,
        defaultHour: Int,
        timezoneOffsetMinutes: Int
    ): VoiceAsyncAcceptedResponse = throw UnsupportedOperationException("submitVoiceAsync not implemented")
    suspend fun ingestAssistCapture(
        serverUrl: String,
        token: String,
        payload: AssistIngestRequest
    ): AssistIngestResponse = throw UnsupportedOperationException("ingestAssistCapture not implemented")
}

class NetworkTaskCartRepository(
    private val api: TaskCartApiClient,
    private val prefs: SessionPreferences
) : TaskCartRepository {

    override val sessionFlow: Flow<StoredSession> = prefs.sessionFlow

    override suspend fun getStoredSession(): StoredSession = prefs.getSnapshot()

    override suspend fun savePendingSso(session: PkceSession) {
        prefs.savePendingSso(session)
    }

    override suspend fun getPendingSso(): PkceSession? = prefs.getPendingSso()

    override suspend fun clearPendingSso() {
        prefs.clearPendingSso()
    }

    override suspend fun exchangeAuthCode(
        serverUrl: String,
        code: String,
        codeVerifier: String,
        redirectUri: String
    ): Pair<String, TaskCartUser> {
        val normalized = normalizeServerUrl(serverUrl)
        val res = api.exchangeAuthCode(normalized, code, codeVerifier, redirectUri)
        prefs.saveLogin(normalized, res.token, res.user)
        prefs.clearPendingSso()
        return res.token to res.user
    }

    override suspend fun logout() {
        prefs.clearAuth()
    }

    override suspend fun updateServerUrl(serverUrl: String) {
        prefs.saveServerUrl(serverUrl)
    }

    override suspend fun fetchUsers(serverUrl: String, token: String): Pair<Long, List<TaskCartUser>> {
        val res = api.listUsers(serverUrl, token)
        return res.currentUserId to res.users
    }

    override suspend fun fetchItems(
        serverUrl: String,
        token: String,
        since: String?
    ): SyncDelta<TaskCartItem> = api.listItems(serverUrl, token, since)

    override suspend fun createItem(
        serverUrl: String,
        token: String,
        request: CreateItemRequest
    ): TaskCartItem = api.createItem(serverUrl, token, request)

    override suspend fun updateItem(
        serverUrl: String,
        token: String,
        id: Long,
        request: UpdateItemRequest
    ): TaskCartItem = api.updateItem(serverUrl, token, id, request)

    override suspend fun toggleItem(
        serverUrl: String,
        token: String,
        id: Long
    ): TaskCartItem = api.toggleItem(serverUrl, token, id)

    override suspend fun deleteItem(serverUrl: String, token: String, id: Long) {
        api.deleteItem(serverUrl, token, id)
    }

    override suspend fun fetchReimbursements(
        serverUrl: String,
        token: String,
        since: String?
    ): SyncDelta<TaskCartReimbursement> = api.listReimbursements(serverUrl, token, since)

    override suspend fun createReimbursement(
        serverUrl: String,
        token: String,
        request: CreateReimbursementRequest
    ): TaskCartReimbursement = api.createReimbursement(serverUrl, token, request)

    override suspend fun updateReimbursementStatus(
        serverUrl: String,
        token: String,
        id: Long,
        status: ReimbursementStatus
    ): TaskCartReimbursement = api.updateReimbursementStatus(serverUrl, token, id, status)

    override suspend fun deleteReimbursement(serverUrl: String, token: String, id: Long) {
        api.deleteReimbursement(serverUrl, token, id)
    }

    override suspend fun fetchSettings(serverUrl: String, token: String): TaskCartSettings {
        val settings = api.getSettings(serverUrl, token)
        prefs.saveSettings(settings)
        return settings
    }

    override suspend fun updateSettings(
        serverUrl: String,
        token: String,
        settings: TaskCartSettings
    ): TaskCartSettings {
        val updated = api.updateSettings(serverUrl, token, settings)
        prefs.saveSettings(updated)
        return updated
    }

    override suspend fun updateThemeConfig(config: ThemeConfig) {
        prefs.saveThemeConfig(config)
    }

    override fun receiptImageUrl(serverUrl: String, id: Long): String = api.receiptImageUrl(serverUrl, id)

    override fun observeCategoryStream(
        serverUrl: String,
        token: String,
        category: TaskCartStreamCategory
    ): Flow<TaskCartStreamEvent> = api.streamCategory(serverUrl, token, category)

    override suspend fun cacheSettings(settings: TaskCartSettings) {
        prefs.saveSettings(settings)
    }

    override suspend fun updateAssistDefaultHour(hour: Int) {
        prefs.saveAssistDefaultHour(hour)
    }

    override suspend fun updateAssistModelUrl(url: String) {
        prefs.saveAssistModelUrl(url)
    }

    override suspend fun updateAssistAutoDownload(enabled: Boolean) {
        prefs.saveAssistAutoDownload(enabled)
    }

    override suspend fun checkAssistHealth(serverUrl: String, token: String): AssistHealthResponse? =
        runCatching { api.checkAssistHealth(serverUrl, token) }.getOrNull()

    override suspend fun transcribeVoice(
        serverUrl: String,
        token: String,
        wavBytes: ByteArray
    ): VoiceTranscribeResponse = api.transcribeVoice(serverUrl, token, wavBytes)

    override suspend fun submitVoiceAsync(
        serverUrl: String,
        token: String,
        wavBytes: ByteArray,
        defaultHour: Int,
        timezoneOffsetMinutes: Int
    ): VoiceAsyncAcceptedResponse =
        api.submitVoiceAsync(serverUrl, token, wavBytes, defaultHour, timezoneOffsetMinutes)

    override suspend fun ingestAssistCapture(
        serverUrl: String,
        token: String,
        payload: AssistIngestRequest
    ): AssistIngestResponse = api.ingestAssistCapture(serverUrl, token, payload)
}
