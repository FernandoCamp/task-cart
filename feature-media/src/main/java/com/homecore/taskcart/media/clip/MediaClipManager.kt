package com.homecore.taskcart.media.clip

import android.content.Context
import android.os.SystemClock
import com.homecore.taskcart.media.data.MediaApiClient
import com.homecore.taskcart.media.download.MediaDownloadService
import java.util.concurrent.atomic.AtomicLong
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

internal fun isClipExportGenerationActive(currentGeneration: Long, taskGeneration: Long): Boolean =
    currentGeneration == taskGeneration

/**
 * Process-scoped clip export orchestrator backed by [MediaClipExportService].
 * Survives app backgrounding, screen lock, and ViewModel recreation.
 */
class MediaClipManager private constructor(context: Context) {

    private val appContext = context.applicationContext
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val _state = MutableStateFlow(ClipExportState())
    val state: StateFlow<ClipExportState> = _state.asStateFlow()

    private val exportGeneration = AtomicLong(0L)
    private var activeJob: Job? = null
    private var activeApi: MediaApiClient? = null
    @Volatile
    private var activeRemoteJobId: String? = null
    @Volatile
    private var lastNotifAtMs: Long = 0L

    fun startExport(api: MediaApiClient, params: ClipExportRequestParams) {
        val myGen = exportGeneration.incrementAndGet()
        val prevJobId = activeRemoteJobId
        activeJob?.cancel()
        activeRemoteJobId = null
        if (!prevJobId.isNullOrBlank()) {
            val prevApi = activeApi ?: api
            scope.launch { runCatching { prevApi.cancelClip(prevJobId) } }
        }
        activeApi = api

        val displayTitle = params.title?.takeIf { it.isNotBlank() } ?: "Vídeo"
        val durationLabel = formatClipDuration(params.selection.durationMs)
        val notifTitle = "Salvando trecho: $displayTitle"
        val notifSubText = if (params.burnSubtitles) "$durationLabel · Com legenda" else durationLabel

        // Start Foreground Service immediately while the app is still in the foreground (Android 15 FGS rule)
        publishProgress(
            generation = myGen,
            title = notifTitle,
            text = if (params.isHttp) "Enviando recorte ao servidor..." else "Recortando arquivo offline...",
            subText = notifSubText,
            progressPct = 3,
            force = true
        )

        activeJob = scope.launch {
            if (!params.isHttp) {
                runLocalExport(myGen, params, displayTitle, durationLabel, notifTitle, notifSubText)
            } else {
                runRemoteExport(myGen, api, params, displayTitle, durationLabel, notifTitle, notifSubText)
            }
        }
    }

    fun cancelExport() {
        exportGeneration.incrementAndGet()
        val jobId = activeRemoteJobId
        val api = activeApi
        activeRemoteJobId = null
        activeJob?.cancel()
        activeJob = null
        MediaClipExportService.stop(appContext)
        if (!jobId.isNullOrBlank() && api != null) {
            scope.launch { runCatching { api.cancelClip(jobId) } }
        }
        _state.value = ClipExportState()
    }

    fun resetState() {
        if (!_state.value.isBusy) {
            _state.value = ClipExportState()
        }
    }

    private suspend fun runLocalExport(
        generation: Long,
        params: ClipExportRequestParams,
        displayTitle: String,
        durationLabel: String,
        notifTitle: String,
        notifSubText: String
    ) {
        if (!isClipExportGenerationActive(exportGeneration.get(), generation)) return
        _state.value = ClipExportState(
            stage = ClipExportStage.ENCODING,
            progressFraction = 0.05f,
            statusText = "Recortando arquivo offline..."
        )
        runCatching {
            LocalClipExporter.exportToGallery(
                context = appContext,
                sourcePath = params.sourceUrl,
                startMs = params.selection.startMs,
                endMs = params.selection.endMs,
                fileName = params.fallbackFileName,
                audioIndex = params.audioIndex,
                onProgress = { frac ->
                    if (!isClipExportGenerationActive(exportGeneration.get(), generation)) return@exportToGallery
                    val clamped = frac.coerceIn(0f, 1f)
                    val pct = (clamped * 100f).toInt()
                    val statusText = if (clamped >= 0.92f) {
                        "Salvando na Galeria..."
                    } else {
                        "Recortando localmente ($pct%)..."
                    }
                    _state.value = _state.value.copy(
                        stage = if (clamped >= 0.92f) ClipExportStage.SAVING else ClipExportStage.ENCODING,
                        progressFraction = clamped,
                        statusText = statusText
                    )
                    publishProgress(
                        generation = generation,
                        title = notifTitle,
                        text = statusText,
                        subText = notifSubText,
                        progressPct = pct,
                        force = false
                    )
                }
            )
        }.onSuccess { saved ->
            if (!isClipExportGenerationActive(exportGeneration.get(), generation)) return@onSuccess
            MediaClipExportService.stop(appContext)
            _state.value = ClipExportState(
                stage = ClipExportStage.COMPLETED,
                progressFraction = 1f,
                statusText = saved.warning ?: "Salvo em Movies/HomeCore Clips",
                savedUriString = saved.uriString,
                savedFileName = saved.fileName,
                savedSizeBytes = saved.sizeBytes,
                burnedSubtitles = false,
                subtitleWarning = saved.warning
            )
            MediaClipExportService.notifyCompleted(
                context = appContext,
                title = displayTitle,
                durationLabel = durationLabel,
                saved = saved,
                burnedSubtitles = false,
                subtitleWarning = saved.warning
            )
        }.onFailure { err ->
            if (err is CancellationException) throw err
            if (!isClipExportGenerationActive(exportGeneration.get(), generation)) return@onFailure
            MediaClipExportService.stop(appContext)
            val msg = err.message ?: "Erro ao exportar trecho offline"
            _state.value = ClipExportState(
                stage = ClipExportStage.FAILED,
                statusText = "Falha ao recortar",
                errorMessage = msg
            )
            MediaClipExportService.notifyFailed(appContext, displayTitle, msg)
        }
    }

    private suspend fun runRemoteExport(
        generation: Long,
        api: MediaApiClient,
        params: ClipExportRequestParams,
        displayTitle: String,
        durationLabel: String,
        notifTitle: String,
        notifSubText: String
    ) {
        if (!isClipExportGenerationActive(exportGeneration.get(), generation)) return
        _state.value = ClipExportState(
            stage = ClipExportStage.PREPARING,
            progressFraction = 0.03f,
            statusText = "Enviando recorte ao servidor..."
        )
        var createdJobId: String? = null
        try {
            val created = api.createClip(
                CreateClipApiRequest(
                    url = params.sourceUrl,
                    startMs = params.selection.startMs,
                    endMs = params.selection.endMs,
                    audioIndex = params.audioIndex,
                    title = params.title,
                    season = params.season,
                    episode = params.episode,
                    burnSubtitles = params.burnSubtitles,
                    subtitleUrl = params.subtitleUrl,
                    subtitleOffsetMs = params.subtitleOffsetMs,
                    embeddedSubIndex = params.embeddedSubIndex,
                    maxHeight = 1080
                )
            )
            createdJobId = created.jobId
            if (!isClipExportGenerationActive(exportGeneration.get(), generation)) {
                scope.launch { runCatching { api.cancelClip(created.jobId) } }
                return
            }
            activeRemoteJobId = created.jobId

            var current = created
            var lastStage = current.status
            var transientFailures = 0

            _state.value = ClipExportState(
                stage = ClipExportStage.PREPARING,
                progressFraction = 0.05f,
                statusText = current.stage.ifBlank { "Preparando..." },
                jobId = created.jobId
            )

            while (current.status == "preparing" || current.status == "encoding") {
                delay(600L)
                if (!isClipExportGenerationActive(exportGeneration.get(), generation)) return
                val polled = runCatching { api.getClipStatus(created.jobId) }
                if (polled.isFailure) {
                    val cause = polled.exceptionOrNull()
                    if (cause is CancellationException) throw cause
                    transientFailures += 1
                    if (transientFailures > MAX_POLL_FAILURES) {
                        throw cause ?: IllegalStateException("Perda de conexão com o servidor")
                    }
                    delay(1_500L)
                    continue
                }
                transientFailures = 0
                current = polled.getOrThrow()
                if (!isClipExportGenerationActive(exportGeneration.get(), generation)) return

                val mappedStage = if (current.status == "encoding") {
                    ClipExportStage.ENCODING
                } else {
                    ClipExportStage.PREPARING
                }
                val serverPct = current.progressPct.coerceIn(0, 100)
                val overallFrac = ((serverPct / 100f) * 0.85f).coerceIn(0.03f, 0.85f)
                val overallPct = (overallFrac * 100f).toInt()
                val statusText = current.stage.ifBlank { "Processando no servidor..." }

                _state.value = ClipExportState(
                    stage = mappedStage,
                    progressFraction = overallFrac,
                    statusText = statusText,
                    jobId = created.jobId,
                    burnedSubtitles = current.burnedSubtitles,
                    subtitleWarning = current.subtitleWarning
                )

                val stageChanged = current.status != lastStage
                lastStage = current.status
                publishProgress(
                    generation = generation,
                    title = notifTitle,
                    text = statusText,
                    subText = notifSubText,
                    progressPct = overallPct,
                    force = stageChanged
                )
            }

            if (current.status != "ready") {
                val msg = current.error?.takeIf { it.isNotBlank() }
                    ?: if (current.status == "cancelled") "Recorte cancelado" else "Falha ao gerar trecho"
                throw IllegalStateException(msg)
            }

            if (!isClipExportGenerationActive(exportGeneration.get(), generation)) return
            val dlStageText = "Baixando para a Galeria..."
            _state.value = ClipExportState(
                stage = ClipExportStage.DOWNLOADING,
                progressFraction = 0.85f,
                statusText = dlStageText,
                jobId = created.jobId,
                burnedSubtitles = current.burnedSubtitles,
                subtitleWarning = current.subtitleWarning
            )
            publishProgress(
                generation = generation,
                title = notifTitle,
                text = dlStageText,
                subText = notifSubText,
                progressPct = 85,
                force = true
            )

            val saved = api.downloadClipToGallery(
                context = appContext,
                jobId = created.jobId,
                fallbackFileName = current.filename.ifBlank { params.fallbackFileName },
                onProgress = { written, total ->
                    if (!isClipExportGenerationActive(exportGeneration.get(), generation)) return@downloadClipToGallery
                    val dlFrac = if (total > 0L) (written.toFloat() / total.toFloat()).coerceIn(0f, 1f) else 0.5f
                    val overallFrac = (0.85f + dlFrac * 0.15f).coerceIn(0.85f, 1f)
                    val overallPct = (overallFrac * 100f).toInt()
                    val sizeProgress = if (total > 0L) {
                        "Baixando ${MediaDownloadService.formatBytes(written)} / ${MediaDownloadService.formatBytes(total)}"
                    } else {
                        "Baixando ${MediaDownloadService.formatBytes(written)}"
                    }
                    _state.value = _state.value.copy(
                        stage = ClipExportStage.DOWNLOADING,
                        progressFraction = overallFrac,
                        statusText = sizeProgress
                    )
                    publishProgress(
                        generation = generation,
                        title = notifTitle,
                        text = sizeProgress,
                        subText = notifSubText,
                        progressPct = overallPct,
                        force = false
                    )
                }
            )

            if (!isClipExportGenerationActive(exportGeneration.get(), generation)) return
            activeRemoteJobId = null
            MediaClipExportService.stop(appContext)
            _state.value = ClipExportState(
                stage = ClipExportStage.COMPLETED,
                progressFraction = 1f,
                statusText = "Salvo em Movies/HomeCore Clips",
                jobId = created.jobId,
                savedUriString = saved.uriString,
                savedFileName = saved.fileName,
                savedSizeBytes = saved.sizeBytes,
                burnedSubtitles = current.burnedSubtitles,
                subtitleWarning = current.subtitleWarning
            )
            MediaClipExportService.notifyCompleted(
                context = appContext,
                title = displayTitle,
                durationLabel = durationLabel,
                saved = saved,
                burnedSubtitles = current.burnedSubtitles,
                subtitleWarning = current.subtitleWarning
            )
        } catch (err: CancellationException) {
            createdJobId?.let { jid ->
                scope.launch { runCatching { api.cancelClip(jid) } }
            }
            if (isClipExportGenerationActive(exportGeneration.get(), generation)) {
                MediaClipExportService.stop(appContext)
            }
            throw err
        } catch (err: Exception) {
            if (!isClipExportGenerationActive(exportGeneration.get(), generation)) return
            activeRemoteJobId = null
            MediaClipExportService.stop(appContext)
            val msg = err.message ?: "Erro ao recortar trecho"
            _state.value = ClipExportState(
                stage = ClipExportStage.FAILED,
                statusText = "Falha ao salvar trecho",
                jobId = createdJobId,
                errorMessage = msg
            )
            MediaClipExportService.notifyFailed(appContext, displayTitle, msg)
        }
    }

    private fun publishProgress(
        generation: Long,
        title: String,
        text: String,
        subText: String,
        progressPct: Int,
        force: Boolean
    ) {
        if (!isClipExportGenerationActive(exportGeneration.get(), generation)) return
        val now = SystemClock.elapsedRealtime()
        if (!force && (now - lastNotifAtMs) < 650L) return
        lastNotifAtMs = now
        MediaClipExportService.updateProgress(
            context = appContext,
            title = title,
            text = text,
            subText = subText,
            progressPercent = progressPct
        )
    }

    companion object {
        private const val MAX_POLL_FAILURES = 5

        @Volatile
        private var instance: MediaClipManager? = null

        fun getInstance(context: Context): MediaClipManager {
            return instance ?: synchronized(this) {
                instance ?: MediaClipManager(context.applicationContext).also { instance = it }
            }
        }
    }
}
