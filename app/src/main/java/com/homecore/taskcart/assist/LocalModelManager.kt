package com.homecore.taskcart.assist

import android.content.Context
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.workDataOf
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.job
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.net.URI
import java.util.concurrent.TimeUnit

sealed interface ModelDownloadState {
    data object NotInstalled : ModelDownloadState
    data class Downloading(
        val progress: Float,
        val bytesDownloaded: Long,
        val totalBytes: Long
    ) : ModelDownloadState

    data class Installed(
        val fileName: String,
        val sizeBytes: Long
    ) : ModelDownloadState

    data class Error(val message: String) : ModelDownloadState
}

object LocalModelManager {

    private const val MODELS_DIR_NAME = "llm_models"
    private const val DEFAULT_MODEL_FILENAME = "taskcart_local_llm.task"
    private const val MIN_VALID_MODEL_BYTES = 1024L * 1024L
    const val WORK_NAME = "taskcart_local_llm_download"

    private val downloadMutex = Mutex()

    private val _state = MutableStateFlow<ModelDownloadState>(ModelDownloadState.NotInstalled)
    val state: StateFlow<ModelDownloadState> = _state.asStateFlow()

    private val downloadClient = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(120, TimeUnit.SECONDS)
        .followRedirects(true)
        .followSslRedirects(true)
        .build()

    fun refreshState(context: Context) {
        if (_state.value is ModelDownloadState.Downloading) return
        val file = getInstalledModelFile(context)
        _state.value = if (file != null) {
            ModelDownloadState.Installed(fileName = file.name, sizeBytes = file.length())
        } else {
            ModelDownloadState.NotInstalled
        }
    }

    fun getInstalledModelFile(context: Context): File? {
        val dir = File(context.filesDir, MODELS_DIR_NAME)
        if (!dir.exists() || !dir.isDirectory) return null
        return dir.listFiles()
            ?.filter { file ->
                file.isFile &&
                    (file.name.endsWith(".task", ignoreCase = true) ||
                        file.name.endsWith(".litertlm", ignoreCase = true)) &&
                    file.length() >= MIN_VALID_MODEL_BYTES
            }
            ?.maxByOrNull { it.lastModified() }
    }

    fun enqueueAutoDownload(context: Context, forceNow: Boolean = false) {
        if (getInstalledModelFile(context) != null) {
            refreshState(context)
            return
        }
        val constraints = Constraints.Builder()
            .setRequiredNetworkType(if (forceNow) NetworkType.CONNECTED else NetworkType.UNMETERED)
            .setRequiresStorageNotLow(true)
            .build()

        val request = OneTimeWorkRequestBuilder<LocalModelDownloadWorker>()
            .setConstraints(constraints)
            .setInputData(workDataOf(LocalModelDownloadWorker.KEY_FORCE_NOW to forceNow))
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30, TimeUnit.SECONDS)
            .build()

        val policy = if (forceNow) ExistingWorkPolicy.REPLACE else ExistingWorkPolicy.KEEP
        WorkManager.getInstance(context).enqueueUniqueWork(WORK_NAME, policy, request)
    }

    fun cancelScheduledDownload(context: Context) {
        WorkManager.getInstance(context).cancelUniqueWork(WORK_NAME)
    }

    private val PRIVATE_192_168_REGEX =
        Regex("^192\\.168\\.(25[0-5]|2[0-4]\\d|1\\d\\d|[1-9]?\\d)\\.(25[0-5]|2[0-4]\\d|1\\d\\d|[1-9]?\\d)$")

    internal fun isAllowedModelUrl(raw: String): Boolean {
        val clean = raw.trim()
        val uri = runCatching { URI(clean) }.getOrNull() ?: return false
        val scheme = uri.scheme?.lowercase() ?: return false
        val host = uri.host?.lowercase() ?: return false
        if (host.isBlank()) return false
        return when (scheme) {
            "https" -> true
            "http" -> PRIVATE_192_168_REGEX.matches(host)
            else -> false
        }
    }

    suspend fun downloadModel(context: Context, modelUrl: String): Result<File> = withContext(Dispatchers.IO) {
        downloadMutex.withLock {
            val cleanUrl = modelUrl.trim()
            if (!isAllowedModelUrl(cleanUrl)) {
                val err = "URL de modelo inválida (use HTTPS ou LAN local)."
                _state.value = ModelDownloadState.Error(err)
                return@withLock Result.failure(IllegalArgumentException(err))
            }

            val dir = File(context.filesDir, MODELS_DIR_NAME).apply { mkdirs() }
            val targetName = cleanUrl.substringAfterLast('/').substringBefore('?')
                .takeIf { it.endsWith(".task", true) || it.endsWith(".litertlm", true) }
                ?: DEFAULT_MODEL_FILENAME
            val tmpFile = File(dir, "$targetName.tmp")
            val finalFile = File(dir, targetName)

            if (finalFile.exists() && finalFile.length() >= MIN_VALID_MODEL_BYTES) {
                _state.value = ModelDownloadState.Installed(finalFile.name, finalFile.length())
                return@withLock Result.success(finalFile)
            }

            val existingTmpBytes = if (tmpFile.exists()) tmpFile.length() else 0L
            _state.value = ModelDownloadState.Downloading(0f, existingTmpBytes, -1L)

            val coroutineCtx = currentCoroutineContext()
            var cancelHandle: kotlinx.coroutines.DisposableHandle? = null
            try {
                val requestBuilder = Request.Builder().url(cleanUrl).get()
                if (existingTmpBytes > 0L) {
                    requestBuilder.header("Range", "bytes=$existingTmpBytes-")
                }

                val call = downloadClient.newCall(requestBuilder.build())
                cancelHandle = coroutineCtx.job.invokeOnCompletion { call.cancel() }
                call.execute().use { response ->
                    if (response.code == 416 && existingTmpBytes > 0L) {
                        tmpFile.delete()
                        throw IOException("Range inválido, tentando novamente do início.")
                    }
                    if (!response.isSuccessful) {
                        throw IOException("Falha no download (HTTP ${response.code})")
                    }

                    val body = response.body ?: throw IOException("Resposta vazia do servidor")
                    val isResumed = response.code == 206 && existingTmpBytes > 0L
                    val baseBytes = if (isResumed) existingTmpBytes else 0L
                    val contentLength = body.contentLength()
                    val totalBytes = if (contentLength > 0L) baseBytes + contentLength else -1L

                    body.byteStream().use { input ->
                        FileOutputStream(tmpFile, isResumed).use { output ->
                            val buffer = ByteArray(64 * 1024)
                            var downloaded = baseBytes
                            var lastEmitMs = 0L
                            while (coroutineCtx.isActive) {
                                coroutineCtx.ensureActive()
                                val read = input.read(buffer)
                                if (read == -1) break
                                output.write(buffer, 0, read)
                                downloaded += read
                                val now = System.currentTimeMillis()
                                if (now - lastEmitMs >= 150L) {
                                    lastEmitMs = now
                                    val progress = if (totalBytes > 0L) {
                                        (downloaded.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f)
                                    } else {
                                        0f
                                    }
                                    _state.value = ModelDownloadState.Downloading(progress, downloaded, totalBytes)
                                }
                            }
                            coroutineCtx.ensureActive()
                            output.flush()
                        }
                    }
                }

                if (tmpFile.length() < MIN_VALID_MODEL_BYTES) {
                    tmpFile.delete()
                    throw IOException("Arquivo baixado é muito pequeno para ser um modelo válido.")
                }

                dir.listFiles()?.forEach { existing ->
                    if (existing.isFile && existing != tmpFile &&
                        (existing.name.endsWith(".task", true) || existing.name.endsWith(".litertlm", true))
                    ) {
                        existing.delete()
                    }
                }

                if (finalFile.exists()) finalFile.delete()
                if (!tmpFile.renameTo(finalFile)) {
                    throw IOException("Não foi possível salvar o arquivo do modelo.")
                }

                _state.value = ModelDownloadState.Installed(finalFile.name, finalFile.length())
                Result.success(finalFile)
            } catch (exc: CancellationException) {
                throw exc
            } catch (exc: Exception) {
                val msg = exc.message ?: "Erro ao baixar modelo local"
                _state.value = ModelDownloadState.Error(msg)
                Result.failure(exc)
            } finally {
                cancelHandle?.dispose()
            }
        }
    }

    fun deleteModel(context: Context) {
        cancelScheduledDownload(context)
        val dir = File(context.filesDir, MODELS_DIR_NAME)
        if (dir.exists() && dir.isDirectory) {
            dir.listFiles()?.forEach { it.delete() }
        }
        _state.value = ModelDownloadState.NotInstalled
    }
}
