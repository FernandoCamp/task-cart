package com.homecore.taskcart.data.remote

import com.homecore.taskcart.data.local.normalizeServerUrl
import com.homecore.taskcart.data.model.ApiErrorResponse
import com.homecore.taskcart.data.model.CreateItemRequest
import com.homecore.taskcart.data.model.CreateReimbursementRequest
import com.homecore.taskcart.data.model.ReimbursementStatus
import com.homecore.taskcart.data.model.TaskCartExchangeRequest
import com.homecore.taskcart.data.model.TaskCartItem
import com.homecore.taskcart.data.model.TaskCartItemResponse
import com.homecore.taskcart.data.model.TaskCartItemsResponse
import com.homecore.taskcart.data.model.TaskCartLoginRequest
import com.homecore.taskcart.data.model.TaskCartLoginResponse
import com.homecore.taskcart.data.model.TaskCartReimbursement
import com.homecore.taskcart.data.model.TaskCartReimbursementResponse
import com.homecore.taskcart.data.model.TaskCartReimbursementsResponse
import com.homecore.taskcart.data.model.TaskCartSettings
import com.homecore.taskcart.data.model.TaskCartSettingsResponse
import com.homecore.taskcart.data.model.TaskCartUsersResponse
import com.homecore.taskcart.data.model.UpdateItemRequest
import com.homecore.taskcart.data.model.UpdateReimbursementStatusRequest
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.IOException
import java.util.concurrent.TimeUnit

class UnauthorizedException(message: String = "Sessão expirada") : IOException(message)

class ApiHttpException(val statusCode: Int, message: String) : IOException(message)

sealed interface SyncDelta<out T> {
    data object NoChanges : SyncDelta<Nothing>
    data class Updates<T>(val data: List<T>, val serverTime: String) : SyncDelta<T>
}

class TaskCartApiClient(
    private val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .writeTimeout(30, TimeUnit.SECONDS)
        .build()
) {
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()

    suspend fun login(baseUrl: String, email: String, password: String): TaskCartLoginResponse {
        val body = json.encodeToString(TaskCartLoginRequest(email = email, password = password))
        val request = Request.Builder()
            .url("${normalizeServerUrl(baseUrl)}/api/taskcart/login")
            .post(body.toRequestBody(jsonMediaType))
            .build()
        return executeJson(request)
    }

    suspend fun exchangeAuthCode(
        baseUrl: String,
        code: String,
        codeVerifier: String,
        redirectUri: String
    ): TaskCartLoginResponse {
        val body = json.encodeToString(
            TaskCartExchangeRequest(
                code = code,
                codeVerifier = codeVerifier,
                redirectUri = redirectUri
            )
        )
        val request = Request.Builder()
            .url("${normalizeServerUrl(baseUrl)}/api/taskcart/auth/exchange")
            .post(body.toRequestBody(jsonMediaType))
            .build()
        return executeJson(request)
    }

    suspend fun listUsers(baseUrl: String, token: String): TaskCartUsersResponse {
        val request = authenticatedBuilder("${normalizeServerUrl(baseUrl)}/api/taskcart/users", token)
            .get()
            .build()
        return executeJson(request)
    }

    suspend fun listItems(
        baseUrl: String,
        token: String,
        since: String? = null
    ): SyncDelta<TaskCartItem> {
        val urlBuilder = "${normalizeServerUrl(baseUrl)}/api/taskcart/items"
            .toHttpUrlOrNull()
            ?.newBuilder()
            ?: throw IOException("URL do servidor inválida")
        if (!since.isNullOrBlank()) {
            urlBuilder.addQueryParameter("since", since)
        }
        val request = authenticatedBuilder(urlBuilder.build().toString(), token)
            .get()
            .build()
        return executeOptionalSync(request) { bodyText ->
            val parsed = json.decodeFromString<TaskCartItemsResponse>(bodyText)
            SyncDelta.Updates(parsed.items, parsed.serverTime)
        }
    }

    suspend fun createItem(baseUrl: String, token: String, payload: CreateItemRequest): TaskCartItem {
        val body = json.encodeToString(payload)
        val request = authenticatedBuilder("${normalizeServerUrl(baseUrl)}/api/taskcart/items", token)
            .post(body.toRequestBody(jsonMediaType))
            .build()
        return executeJson<TaskCartItemResponse>(request).item
    }

    suspend fun updateItem(baseUrl: String, token: String, id: Long, payload: UpdateItemRequest): TaskCartItem {
        val body = json.encodeToString(payload)
        val request = authenticatedBuilder("${normalizeServerUrl(baseUrl)}/api/taskcart/items/$id", token)
            .put(body.toRequestBody(jsonMediaType))
            .build()
        return executeJson<TaskCartItemResponse>(request).item
    }

    suspend fun toggleItem(baseUrl: String, token: String, id: Long): TaskCartItem {
        val request = authenticatedBuilder("${normalizeServerUrl(baseUrl)}/api/taskcart/items/$id/toggle", token)
            .patch("{}".toRequestBody(jsonMediaType))
            .build()
        return executeJson<TaskCartItemResponse>(request).item
    }

    suspend fun deleteItem(baseUrl: String, token: String, id: Long) {
        val request = authenticatedBuilder("${normalizeServerUrl(baseUrl)}/api/taskcart/items/$id", token)
            .delete()
            .build()
        executeUnit(request)
    }

    suspend fun listReimbursements(
        baseUrl: String,
        token: String,
        since: String? = null
    ): SyncDelta<TaskCartReimbursement> {
        val urlBuilder = "${normalizeServerUrl(baseUrl)}/api/taskcart/reimbursements"
            .toHttpUrlOrNull()
            ?.newBuilder()
            ?: throw IOException("URL do servidor inválida")
        if (!since.isNullOrBlank()) {
            urlBuilder.addQueryParameter("since", since)
        }
        val request = authenticatedBuilder(urlBuilder.build().toString(), token)
            .get()
            .build()
        return executeOptionalSync(request) { bodyText ->
            val parsed = json.decodeFromString<TaskCartReimbursementsResponse>(bodyText)
            SyncDelta.Updates(parsed.reimbursements, parsed.serverTime)
        }
    }

    suspend fun createReimbursement(
        baseUrl: String,
        token: String,
        payload: CreateReimbursementRequest
    ): TaskCartReimbursement {
        val body = json.encodeToString(payload)
        val request = authenticatedBuilder("${normalizeServerUrl(baseUrl)}/api/taskcart/reimbursements", token)
            .post(body.toRequestBody(jsonMediaType))
            .build()
        return executeJson<TaskCartReimbursementResponse>(request).reimbursement
    }

    suspend fun updateReimbursementStatus(
        baseUrl: String,
        token: String,
        id: Long,
        status: ReimbursementStatus
    ): TaskCartReimbursement {
        val body = json.encodeToString(UpdateReimbursementStatusRequest(status))
        val request = authenticatedBuilder(
            "${normalizeServerUrl(baseUrl)}/api/taskcart/reimbursements/$id/status",
            token
        )
            .patch(body.toRequestBody(jsonMediaType))
            .build()
        return executeJson<TaskCartReimbursementResponse>(request).reimbursement
    }

    suspend fun deleteReimbursement(baseUrl: String, token: String, id: Long) {
        val request = authenticatedBuilder(
            "${normalizeServerUrl(baseUrl)}/api/taskcart/reimbursements/$id",
            token
        )
            .delete()
            .build()
        executeUnit(request)
    }

    suspend fun getSettings(baseUrl: String, token: String): TaskCartSettings {
        val request = authenticatedBuilder("${normalizeServerUrl(baseUrl)}/api/taskcart/settings", token)
            .get()
            .build()
        return executeJson<TaskCartSettingsResponse>(request).settings
    }

    suspend fun updateSettings(baseUrl: String, token: String, settings: TaskCartSettings): TaskCartSettings {
        val body = json.encodeToString(settings)
        val request = authenticatedBuilder("${normalizeServerUrl(baseUrl)}/api/taskcart/settings", token)
            .put(body.toRequestBody(jsonMediaType))
            .build()
        return executeJson<TaskCartSettingsResponse>(request).settings
    }

    fun receiptImageUrl(baseUrl: String, id: Long): String =
        "${normalizeServerUrl(baseUrl)}/api/taskcart/reimbursements/$id/receipt"

    private fun authenticatedBuilder(url: String, token: String): Request.Builder =
        Request.Builder()
            .url(url)
            .header("Authorization", "Bearer $token")
            .header("Accept", "application/json")

    private suspend inline fun <reified T> executeJson(request: Request): T = withContext(Dispatchers.IO) {
        client.newCall(request).execute().use { response ->
            val rawBody = response.body?.string().orEmpty()
            handleErrorIfNeeded(response.code, rawBody)
            json.decodeFromString<T>(rawBody)
        }
    }

    private suspend fun <T> executeOptionalSync(
        request: Request,
        parser: (String) -> SyncDelta<T>
    ): SyncDelta<T> = withContext(Dispatchers.IO) {
        client.newCall(request).execute().use { response ->
            val rawBody = response.body?.string().orEmpty()
            handleErrorIfNeeded(response.code, rawBody)
            if (rawBody.isBlank()) {
                SyncDelta.NoChanges
            } else {
                parser(rawBody)
            }
        }
    }

    private suspend fun executeUnit(request: Request) = withContext(Dispatchers.IO) {
        client.newCall(request).execute().use { response ->
            val rawBody = response.body?.string().orEmpty()
            handleErrorIfNeeded(response.code, rawBody)
        }
    }

    private fun handleErrorIfNeeded(code: Int, rawBody: String) {
        if (code in 200..299) return
        val errorMsg = runCatching {
            json.decodeFromString<ApiErrorResponse>(rawBody).error
        }.getOrDefault("").ifBlank { "Erro HTTP $code" }
        if (code == 401 || code == 403) {
            throw UnauthorizedException(errorMsg)
        }
        throw ApiHttpException(code, errorMsg)
    }
}
