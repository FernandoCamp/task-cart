package com.homecore.taskcart.data.remote

import com.homecore.taskcart.data.local.normalizeServerUrl
import com.homecore.taskcart.data.model.ApiErrorResponse
import com.homecore.taskcart.data.model.AssistHealthResponse
import com.homecore.taskcart.data.model.AssistIngestRequest
import com.homecore.taskcart.data.model.AssistIngestResponse
import com.homecore.taskcart.data.model.CreateItemRequest
import com.homecore.taskcart.data.model.CreateReimbursementRequest
import com.homecore.taskcart.data.model.ReimbursementStatus
import com.homecore.taskcart.data.model.TaskCartExchangeRequest
import com.homecore.taskcart.data.model.TaskCartItem
import com.homecore.taskcart.data.model.TaskCartItemResponse
import com.homecore.taskcart.data.model.TaskCartItemsResponse
import com.homecore.taskcart.data.model.TaskCartLoginResponse
import com.homecore.taskcart.data.model.TaskCartReimbursement
import com.homecore.taskcart.data.model.TaskCartReimbursementResponse
import com.homecore.taskcart.data.model.TaskCartReimbursementsResponse
import com.homecore.taskcart.data.model.TaskCartSettings
import com.homecore.taskcart.data.model.TaskCartSettingsResponse
import com.homecore.taskcart.data.model.TaskCartStreamCategory
import com.homecore.taskcart.data.model.TaskCartStreamEvent
import com.homecore.taskcart.data.model.TaskCartUsersResponse
import com.homecore.taskcart.data.model.UpdateItemRequest
import com.homecore.taskcart.data.model.UpdateReimbursementStatusRequest
import com.homecore.taskcart.data.model.VoiceAsyncAcceptedResponse
import com.homecore.taskcart.data.model.VoiceTranscribeResponse
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okio.BufferedSource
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
        .followSslRedirects(false)
        .build()
) {
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    private val sseClient: OkHttpClient = client.newBuilder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .writeTimeout(15, TimeUnit.SECONDS)
        .callTimeout(0, TimeUnit.MILLISECONDS)
        .followSslRedirects(false)
        .retryOnConnectionFailure(true)
        .build()

    private val assistClient: OkHttpClient = client.newBuilder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(180, TimeUnit.SECONDS)
        .writeTimeout(30, TimeUnit.SECONDS)
        .followSslRedirects(false)
        .build()

    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()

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

    suspend fun ingestAssistCapture(
        baseUrl: String,
        token: String,
        payload: AssistIngestRequest
    ): AssistIngestResponse {
        val body = json.encodeToString(payload)
        val request = authenticatedBuilder("${normalizeServerUrl(baseUrl)}/api/taskcart/assist/ingest", token)
            .post(body.toRequestBody(jsonMediaType))
            .build()
        return withContext(Dispatchers.IO) {
            assistClient.newCall(request).execute().use { response ->
                val rawBody = response.body?.string().orEmpty()
                if (!response.isSuccessful) {
                    handleErrorIfNeeded(response.code, rawBody)
                }
                json.decodeFromString<AssistIngestResponse>(rawBody)
            }
        }
    }

    suspend fun checkAssistHealth(baseUrl: String, token: String): AssistHealthResponse {
        val request = authenticatedBuilder("${normalizeServerUrl(baseUrl)}/api/taskcart/assist/health", token)
            .get()
            .build()
        return executeJson(request)
    }

    suspend fun transcribeVoice(
        baseUrl: String,
        token: String,
        wavBytes: ByteArray
    ): VoiceTranscribeResponse {
        val wavMediaType = "audio/wav".toMediaType()
        val request = authenticatedBuilder("${normalizeServerUrl(baseUrl)}/api/taskcart/assist/voice", token)
            .post(wavBytes.toRequestBody(wavMediaType))
            .build()
        return withContext(Dispatchers.IO) {
            assistClient.newCall(request).execute().use { response ->
                val rawBody = response.body?.string().orEmpty()
                if (!response.isSuccessful) {
                    handleErrorIfNeeded(response.code, rawBody)
                }
                json.decodeFromString<VoiceTranscribeResponse>(rawBody)
            }
        }
    }

    suspend fun submitVoiceAsync(
        baseUrl: String,
        token: String,
        wavBytes: ByteArray,
        defaultHour: Int,
        timezoneOffsetMinutes: Int
    ): VoiceAsyncAcceptedResponse {
        val urlBuilder = "${normalizeServerUrl(baseUrl)}/api/taskcart/assist/voice"
            .toHttpUrlOrNull()
            ?.newBuilder()
            ?: throw IOException("URL do servidor inválida")
        urlBuilder
            .addQueryParameter("async", "1")
            .addQueryParameter("defaultHour", defaultHour.toString())
            .addQueryParameter("timezoneOffsetMinutes", timezoneOffsetMinutes.toString())
            .addQueryParameter("autoCreate", "true")
            .addQueryParameter("intent", "indefinido")
        val wavMediaType = "audio/wav".toMediaType()
        val request = authenticatedBuilder(urlBuilder.build().toString(), token)
            .post(wavBytes.toRequestBody(wavMediaType))
            .build()
        return withContext(Dispatchers.IO) {
            client.newCall(request).execute().use { response ->
                val rawBody = response.body?.string().orEmpty()
                if (!response.isSuccessful) {
                    handleErrorIfNeeded(response.code, rawBody)
                }
                json.decodeFromString<VoiceAsyncAcceptedResponse>(rawBody)
            }
        }
    }

    fun streamCategory(
        baseUrl: String,
        token: String,
        category: TaskCartStreamCategory,
        jobId: String? = null
    ): Flow<TaskCartStreamEvent> = flow {
        val urlBuilder = "${normalizeServerUrl(baseUrl)}/api/taskcart/stream"
            .toHttpUrlOrNull()
            ?.newBuilder()
            ?: throw IOException("URL do servidor inválida")
        urlBuilder.addQueryParameter("category", category.queryValue)
        if (!jobId.isNullOrBlank()) {
            urlBuilder.addQueryParameter("jobId", jobId)
        }

        val request = Request.Builder()
            .url(urlBuilder.build())
            .header("Authorization", "Bearer $token")
            .header("Accept", "text/event-stream")
            .header("Cache-Control", "no-cache")
            .get()
            .build()

        val call = sseClient.newCall(request)
        val cancelHandle = currentCoroutineContext()[Job]?.invokeOnCompletion {
            call.cancel()
        }
        try {
            call.execute().use { response ->
                if (!response.isSuccessful) {
                    val rawBody = response.body?.string().orEmpty()
                    handleErrorIfNeeded(response.code, rawBody)
                }
                val source = response.body?.source() ?: throw IOException("Corpo SSE vazio")
                readSseFrames(source) { event, data ->
                    if (event == "unauthorized") {
                        val errorMsg = runCatching {
                            json.decodeFromString<ApiErrorResponse>(data).error
                        }.getOrDefault("").ifBlank { "Sessão expirada" }
                        throw UnauthorizedException(errorMsg)
                    }
                    if (event == "taskcart" && data.isNotBlank()) {
                        val parsed = runCatching {
                            json.decodeFromString<TaskCartStreamEvent>(data)
                        }.getOrNull()
                        if (parsed != null) {
                            emit(parsed)
                        }
                    }
                }
            }
        } catch (e: IOException) {
            if (!currentCoroutineContext().isActive) {
                throw CancellationException("SSE cancelled", e)
            }
            throw e
        } finally {
            cancelHandle?.dispose()
        }
    }.flowOn(Dispatchers.IO)

    internal fun decodeStreamEvent(rawJson: String): TaskCartStreamEvent =
        json.decodeFromString(rawJson)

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

internal const val MAX_SSE_LINE_BYTES = 256L * 1024L
internal const val MAX_SSE_FRAME_BYTES = 1024 * 1024

internal suspend fun readSseFrames(
    source: BufferedSource,
    onFrame: suspend (event: String, data: String) -> Unit
) {
    var eventName: String? = null
    val dataLines = mutableListOf<String>()
    var frameBytes = 0

    while (currentCoroutineContext().isActive) {
        if (source.exhausted()) break
        val line = source.readUtf8LineStrict(MAX_SSE_LINE_BYTES)
        if (line.isEmpty()) {
            if (dataLines.isNotEmpty()) {
                val payload = dataLines.joinToString("\n")
                val resolvedEvent = eventName ?: "message"
                eventName = null
                dataLines.clear()
                frameBytes = 0
                onFrame(resolvedEvent, payload)
            } else {
                eventName = null
                frameBytes = 0
            }
            continue
        }
        if (line.startsWith(':')) {
            continue
        }
        val colonIndex = line.indexOf(':')
        val field: String
        val rawValue: String
        if (colonIndex >= 0) {
            field = line.substring(0, colonIndex)
            val afterColon = line.substring(colonIndex + 1)
            rawValue = if (afterColon.startsWith(' ')) afterColon.substring(1) else afterColon
        } else {
            field = line
            rawValue = ""
        }
        when (field) {
            "event" -> eventName = rawValue
            "data" -> {
                frameBytes += rawValue.length + 1
                if (frameBytes > MAX_SSE_FRAME_BYTES) {
                    throw IOException("Frame SSE excedeu o limite permitido")
                }
                dataLines.add(rawValue)
            }
        }
    }
}
