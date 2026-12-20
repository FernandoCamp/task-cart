package com.homecore.taskcart.media.data

import com.homecore.taskcart.media.MediaAuthProvider
import java.io.IOException
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.decodeFromJsonElement
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody

class MediaApiException(
    val statusCode: Int,
    override val message: String
) : IOException(message)

class MediaApiClient(
    private val authProvider: MediaAuthProvider,
    val httpClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(25, TimeUnit.SECONDS)
        .writeTimeout(20, TimeUnit.SECONDS)
        .build(),
    val json: Json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
        explicitNulls = false
    }
) {
    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()

    suspend fun getContinueWatching(): List<WatchHistoryEntry> = withContext(Dispatchers.IO) {
        val body = execute(path = "/api/media/watch-history", method = "GET")
        decodeList(body, "items", "history", "results")
    }

    suspend fun updateWatchHistory(update: WatchProgressUpdate) = withContext(Dispatchers.IO) {
        val payload = json.encodeToString(update)
        execute(path = "/api/media/watch-history", method = "POST", bodyJson = payload)
    }

    suspend fun getCatalog(query: String? = null, type: String? = null): List<MediaTitleSummary> =
        withContext(Dispatchers.IO) {
            val params = buildMap {
                if (!query.isNullOrBlank()) put("q", query.trim())
                if (!type.isNullOrBlank()) put("type", type.trim())
            }
            val body = execute(path = "/api/media/catalog", method = "GET", queryParams = params)
            decodeList(body, "items", "results", "titles")
        }

    suspend fun searchTitles(query: String): List<MediaTitleSummary> = withContext(Dispatchers.IO) {
        val body = execute(
            path = "/api/media/search",
            method = "GET",
            queryParams = mapOf("q" to query.trim())
        )
        decodeList(body, "items", "results", "titles")
    }

    suspend fun getTitleDetail(titleId: String): MediaTitleDetail = withContext(Dispatchers.IO) {
        val body = execute(path = "/api/media/titles/$titleId", method = "GET")
        json.decodeFromString<MediaTitleDetail>(body)
    }

    suspend fun getStreams(
        titleId: String,
        season: Int? = null,
        episode: Int? = null
    ): List<MediaStream> = withContext(Dispatchers.IO) {
        val params = buildMap {
            season?.let { put("season", it.toString()) }
            episode?.let { put("episode", it.toString()) }
        }
        val body = execute(
            path = "/api/media/titles/$titleId/streams",
            method = "GET",
            queryParams = params
        )
        decodeList(body, "streams", "items", "results")
    }

    suspend fun resolveStream(request: MediaResolveRequest): MediaResolveResponse =
        withContext(Dispatchers.IO) {
            val payload = json.encodeToString(request)
            val body = execute(path = "/api/media/resolve", method = "POST", bodyJson = payload)
            json.decodeFromString<MediaResolveResponse>(body)
        }

    suspend fun getSubtitles(
        titleId: String,
        season: Int? = null,
        episode: Int? = null,
        lang: String? = null
    ): List<MediaSubtitle> = withContext(Dispatchers.IO) {
        val params = buildMap {
            season?.let { put("season", it.toString()) }
            episode?.let { put("episode", it.toString()) }
            if (!lang.isNullOrBlank()) put("lang", lang)
        }
        val body = execute(
            path = "/api/media/titles/$titleId/subtitles",
            method = "GET",
            queryParams = params
        )
        decodeList(body, "subtitles", "items", "results")
    }

    suspend fun getConfig(): MediaConfig = withContext(Dispatchers.IO) {
        val body = execute(path = "/api/media/config", method = "GET")
        json.decodeFromString<MediaConfig>(body)
    }

    suspend fun patchConfig(patch: MediaConfigPatch): MediaConfig = withContext(Dispatchers.IO) {
        val payload = json.encodeToString(patch)
        val body = execute(path = "/api/media/config", method = "PATCH", bodyJson = payload)
        json.decodeFromString<MediaConfig>(body)
    }

    private suspend fun execute(
        path: String,
        method: String,
        queryParams: Map<String, String> = emptyMap(),
        bodyJson: String? = null
    ): String {
        val creds = authProvider.getCredentials()
        val baseUrl = creds.serverUrl.trimEnd('/')
        val urlBuilder = "$baseUrl$path".toHttpUrlOrNull()?.newBuilder()
            ?: throw MediaApiException(0, "URL do servidor inválida: $baseUrl")
        queryParams.forEach { (k, v) -> urlBuilder.addQueryParameter(k, v) }

        val requestBuilder = Request.Builder()
            .url(urlBuilder.build())
            .header("Accept", "application/json")

        creds.token?.takeIf { it.isNotBlank() }?.let { token ->
            requestBuilder.header("Authorization", "Bearer $token")
        }

        val requestBody = bodyJson?.toRequestBody(jsonMediaType)
        when (method.uppercase()) {
            "GET" -> requestBuilder.get()
            "POST" -> requestBuilder.post(requestBody ?: "".toRequestBody(jsonMediaType))
            "PATCH" -> requestBuilder.patch(requestBody ?: "{}".toRequestBody(jsonMediaType))
            "PUT" -> requestBuilder.put(requestBody ?: "{}".toRequestBody(jsonMediaType))
            "DELETE" -> requestBuilder.delete(requestBody)
            else -> requestBuilder.method(method.uppercase(), requestBody)
        }

        httpClient.newCall(requestBuilder.build()).execute().use { response ->
            val rawBody = response.body?.string().orEmpty()
            if (!response.isSuccessful) {
                throw MediaApiException(
                    statusCode = response.code,
                    message = rawBody.ifBlank { "HTTP ${response.code} em $path" }
                )
            }
            return rawBody
        }
    }

    private inline fun <reified T> decodeList(raw: String, vararg wrapperKeys: String): List<T> {
        if (raw.isBlank()) return emptyList()
        val element = json.parseToJsonElement(raw)
        return when (element) {
            is JsonArray -> json.decodeFromJsonElement<List<T>>(element)
            is JsonObject -> {
                val array = wrapperKeys.firstNotNullOfOrNull { key -> element[key] as? JsonArray }
                if (array != null) {
                    json.decodeFromJsonElement<List<T>>(array)
                } else {
                    emptyList()
                }
            }
            else -> emptyList()
        }
    }
}
