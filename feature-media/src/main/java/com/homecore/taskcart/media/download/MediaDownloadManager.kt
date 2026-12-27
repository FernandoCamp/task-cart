package com.homecore.taskcart.media.download

import android.content.Context
import android.os.SystemClock
import android.util.Log
import java.io.File
import java.io.FileOutputStream
import java.io.RandomAccessFile
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicLong
import java.util.concurrent.atomic.AtomicReference
import com.homecore.taskcart.media.ui.isTorrentioPlaceholderUrl
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import okhttp3.Call
import okhttp3.OkHttpClient
import okhttp3.Request

/**
 * Persistent offline media download manager with:
 * - FIFO arrival priority + adaptive bandwidth-aware concurrency ([DownloadScheduler])
 * - HTTP Range resume for interrupted `.part` files
 * - Bundled ideal subtitle (`.srt`) stored alongside video
 * - Live progress notifications via [MediaDownloadService]
 * - Atomic metadata persistence in `downloads.json`
 */
class MediaDownloadManager private constructor(context: Context) {

    private val appContext = context.applicationContext
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val stateMutex = Mutex()
    private val queueOrderCounter = AtomicLong(1L)

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
        prettyPrint = false
    }

    private val httpClient = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(45, TimeUnit.SECONDS)
        .writeTimeout(20, TimeUnit.SECONDS)
        .followRedirects(true)
        .followSslRedirects(true)
        .build()

    private val downloadsDir: File by lazy {
        val base = appContext.getExternalFilesDir("media_downloads") ?: File(appContext.filesDir, "media_downloads")
        base.apply { mkdirs() }
    }
    private val metadataFile: File by lazy { File(downloadsDir, "downloads.json") }

    private val _downloads = MutableStateFlow<List<DownloadItem>>(emptyList())
    val downloads: StateFlow<List<DownloadItem>> = _downloads.asStateFlow()

    private val activeJobs = ConcurrentHashMap<String, Job>()
    private val activeStartMs = ConcurrentHashMap<String, Long>()
    private val activeSpeedBps = ConcurrentHashMap<String, Long>()

    @Volatile
    private var estimatedCapacityBps: Long = DownloadScheduler.DEFAULT_INITIAL_CAPACITY_BPS

    @Volatile
    private var lastNotificationAtMs: Long = 0L

    init {
        scope.launch {
            loadFromDisk()
            startSchedulerLoop()
        }
    }

    fun hasActiveDownloads(): Boolean = _downloads.value.any { it.isActive }

    private fun safeFileBase(id: String): String {
        return id.replace(Regex("[^a-zA-Z0-9_-]"), "_")
    }

    private fun inferExtension(url: String, filename: String?): String {
        val candidate = (filename ?: url).substringBefore('?').lowercase()
        return when {
            candidate.endsWith(".mp4") -> "mp4"
            candidate.endsWith(".webm") -> "webm"
            candidate.endsWith(".avi") -> "avi"
            candidate.endsWith(".mov") -> "mov"
            else -> "mkv"
        }
    }

    private fun loadFromDisk() {
        runCatching {
            if (!metadataFile.exists()) return
            val raw = metadataFile.readText(Charsets.UTF_8)
            val parsed = json.decodeFromString<List<DownloadItem>>(raw)
            var maxOrder = 0L
            val restored = parsed.map { item ->
                if (item.queueOrder > maxOrder) maxOrder = item.queueOrder
                when {
                    item.status == DownloadStatus.COMPLETED && File(item.localVideoPath).exists() -> item
                    item.status == DownloadStatus.DOWNLOADING -> item.copy(
                        status = DownloadStatus.QUEUED,
                        speedBytesPerSec = 0L
                    )
                    item.status == DownloadStatus.COMPLETED && !File(item.localVideoPath).exists() -> item.copy(
                        status = DownloadStatus.FAILED,
                        errorMessage = "Arquivo local não encontrado"
                    )
                    else -> item
                }
            }
            queueOrderCounter.set(maxOrder + 1L)
            _downloads.value = restored.sortedByDescending { it.createdAtMs }
        }.onFailure { err ->
            Log.w(TAG, "Failed to load downloads.json: ${err.message}")
        }
    }

    private fun persistToDisk(items: List<DownloadItem>) {
        runCatching {
            val tmp = File(downloadsDir, "downloads.json.tmp")
            tmp.writeText(json.encodeToString(items), Charsets.UTF_8)
            if (!tmp.renameTo(metadataFile)) {
                metadataFile.writeText(json.encodeToString(items), Charsets.UTF_8)
                tmp.delete()
            }
        }.onFailure { err ->
            Log.w(TAG, "Failed to persist downloads.json: ${err.message}")
        }
    }

    /**
     * Enqueues a movie or episode download in FIFO arrival order.
     */
    fun enqueue(
        titleId: String,
        title: String,
        mediaType: String,
        season: Int?,
        episode: Int?,
        episodeTitle: String?,
        posterUrl: String?,
        backdropUrl: String?,
        streamTitle: String,
        streamUrl: String,
        codec: String?,
        resolution: String?,
        expectedBytes: Long,
        subtitleSourceUrl: String?,
        subtitleLocalCachePath: String?,
        subtitleLang: String?,
        subtitleLabel: String?
    ): DownloadItem {
        require(!isTorrentioPlaceholderUrl(streamUrl)) {
            "Fonte ainda baixando no Real-Debrid — tente outra fonte"
        }
        val id = buildDownloadId(titleId, season, episode)
        val base = safeFileBase(id)
        val ext = inferExtension(streamUrl, streamTitle)
        val videoFile = File(downloadsDir, "$base.$ext")
        val subFile = File(downloadsDir, "$base.srt")

        val item = DownloadItem(
            id = id,
            titleId = titleId,
            title = title,
            mediaType = mediaType,
            season = season,
            episode = episode,
            episodeTitle = episodeTitle,
            posterUrl = posterUrl,
            backdropUrl = backdropUrl,
            streamTitle = streamTitle,
            streamUrl = streamUrl,
            codec = codec,
            resolution = resolution,
            expectedBytes = expectedBytes.coerceAtLeast(0L),
            downloadedBytes = 0L,
            localVideoPath = videoFile.absolutePath,
            localSubtitlePath = null,
            subtitleLang = subtitleLang,
            subtitleLabel = subtitleLabel,
            status = DownloadStatus.QUEUED,
            errorMessage = null,
            queueOrder = queueOrderCounter.getAndIncrement(),
            speedBytesPerSec = 0L,
            createdAtMs = System.currentTimeMillis(),
            completedAtMs = null
        )

        scope.launch {
            val localSubPath = if (!subtitleLocalCachePath.isNullOrBlank()) {
                val src = File(subtitleLocalCachePath)
                if (src.exists()) {
                    runCatching {
                        src.copyTo(subFile, overwrite = true)
                        subFile.absolutePath
                    }.getOrNull()
                } else {
                    null
                }
            } else {
                null
            }
            val preparedItem = if (localSubPath != null) item.copy(localSubtitlePath = localSubPath) else item

            stateMutex.withLock {
                // Cancel previous job for same ID if replacing
                activeJobs.remove(id)?.cancel()
                activeStartMs.remove(id)
                activeSpeedBps.remove(id)
                val partFile = File("${videoFile.absolutePath}.part")
                if (partFile.exists()) partFile.delete()
                if (videoFile.exists()) videoFile.delete()

                val updated = listOf(preparedItem) + _downloads.value.filterNot { it.id == id }
                _downloads.value = updated
                persistToDisk(updated)
            }

            // If subtitle wasn't pre-cached yet, download it immediately in parallel
            if (localSubPath == null && !subtitleSourceUrl.isNullOrBlank()) {
                val downloadedSub = downloadSubtitleFile(subtitleSourceUrl, subFile)
                if (downloadedSub != null) {
                    updateItem(id) { it.copy(localSubtitlePath = downloadedSub) }
                }
            }

            evaluateScheduler()
        }
        return item
    }

    fun cancelDownload(id: String) {
        scope.launch {
            activeJobs.remove(id)?.cancel()
            activeStartMs.remove(id)
            activeSpeedBps.remove(id)
            updateItem(id) {
                it.copy(
                    status = DownloadStatus.CANCELLED,
                    speedBytesPerSec = 0L
                )
            }
            evaluateScheduler()
            publishNotification(force = true)
        }
    }

    fun cancelAllActive() {
        scope.launch {
            val ids = stateMutex.withLock {
                val activeIds = _downloads.value.filter { it.isActive }.map { it.id }
                activeIds.forEach { id ->
                    activeJobs.remove(id)?.cancel()
                    activeStartMs.remove(id)
                    activeSpeedBps.remove(id)
                }
                val updated = _downloads.value.map { item ->
                    if (item.isActive) {
                        item.copy(status = DownloadStatus.CANCELLED, speedBytesPerSec = 0L)
                    } else {
                        item
                    }
                }
                _downloads.value = updated
                persistToDisk(updated)
                activeIds
            }
            if (ids.isNotEmpty()) {
                MediaDownloadService.stop(appContext)
            }
        }
    }

    fun retryDownload(id: String) {
        scope.launch {
            updateItem(id) {
                it.copy(
                    status = DownloadStatus.QUEUED,
                    errorMessage = null,
                    speedBytesPerSec = 0L,
                    queueOrder = queueOrderCounter.getAndIncrement()
                )
            }
            evaluateScheduler()
        }
    }

    fun deleteDownload(id: String) {
        scope.launch {
            val target = stateMutex.withLock {
                activeJobs.remove(id)?.cancel()
                activeStartMs.remove(id)
                activeSpeedBps.remove(id)
                val existing = _downloads.value.firstOrNull { it.id == id }
                val updated = _downloads.value.filterNot { it.id == id }
                _downloads.value = updated
                persistToDisk(updated)
                existing
            }
            if (target != null) {
                runCatching {
                    val v = File(target.localVideoPath)
                    if (v.exists()) v.delete()
                    val part = File("${target.localVideoPath}.part")
                    if (part.exists()) part.delete()
                    target.localSubtitlePath?.let { sp ->
                        val sf = File(sp)
                        if (sf.exists()) sf.delete()
                    }
                }
            }
            publishNotification(force = true)
            evaluateScheduler()
        }
    }

    private fun startSchedulerLoop() {
        scope.launch {
            while (isActive) {
                val hasPending = _downloads.value.any { it.isActive }
                if (hasPending) {
                    evaluateScheduler()
                    publishNotification(force = false)
                }
                delay(1_200L)
            }
        }
    }

    private suspend fun evaluateScheduler() {
        val now = SystemClock.elapsedRealtime()
        val toStart = stateMutex.withLock {
            val current = _downloads.value
            val activeItems = current.filter { activeJobs.containsKey(it.id) }
            val aggregateSpeed = activeItems.sumOf { activeSpeedBps[it.id] ?: 0L }
            if (aggregateSpeed > 0L) {
                estimatedCapacityBps = DownloadScheduler.updateCapacityEstimate(
                    previousCapacityBps = estimatedCapacityBps,
                    aggregateSpeedBps = aggregateSpeed
                )
            }

            val activeMetrics = activeItems.map { item ->
                DownloadScheduler.ActiveMetric(
                    id = item.id,
                    elapsedMs = (now - (activeStartMs[item.id] ?: now)).coerceAtLeast(0L),
                    speedBytesPerSec = activeSpeedBps[item.id] ?: 0L
                )
            }
            val queued = current
                .filter { it.status == DownloadStatus.QUEUED && !activeJobs.containsKey(it.id) }
                .map { DownloadScheduler.PendingEntry(id = it.id, queueOrder = it.queueOrder) }

            val promoteIds = DownloadScheduler.selectPromotions(
                activeMetrics = activeMetrics,
                queued = queued,
                estimatedCapacityBps = estimatedCapacityBps
            )
            promoteIds.mapNotNull { pid -> current.firstOrNull { it.id == pid } }
        }

        for (item in toStart) {
            launchDownloadJob(item)
        }
    }

    private suspend fun launchDownloadJob(item: DownloadItem) {
        val callRef = AtomicReference<Call?>(null)
        val job = stateMutex.withLock {
            if (activeJobs.containsKey(item.id)) return
            val startElapsed = SystemClock.elapsedRealtime()
            activeStartMs[item.id] = startElapsed
            activeSpeedBps[item.id] = 0L

            val createdJob = scope.launch(start = CoroutineStart.LAZY) {
                updateItem(item.id) {
                    it.copy(status = DownloadStatus.DOWNLOADING, errorMessage = null, speedBytesPerSec = 0L)
                }
                publishNotification(force = true)

                val videoFile = File(item.localVideoPath)
                val partFile = File("${item.localVideoPath}.part")
                val existingBytes = if (partFile.exists()) partFile.length() else 0L

                try {
                    val reqBuilder = Request.Builder()
                        .url(item.streamUrl)
                        .header("User-Agent", "Mozilla/5.0 (Linux; Android 15) HomeCoreMedia/1.0")
                    if (existingBytes > 0L) {
                        reqBuilder.header("Range", "bytes=$existingBytes-")
                    }

                    val call = httpClient.newCall(reqBuilder.build())
                    callRef.set(call)
                    call.execute().use { response ->
                        if (response.code == 416) {
                            if (partFile.exists()) partFile.delete()
                            throw IllegalStateException("HTTP 416 (arquivo parcial removido)")
                        }
                        if (!response.isSuccessful) {
                            throw IllegalStateException("HTTP ${response.code}")
                        }
                        val isPartial = response.code == 206 && existingBytes > 0L
                        val body = response.body ?: throw IllegalStateException("Resposta vazia")
                        val contentLen = body.contentLength()
                        val totalBytes = when {
                            isPartial && contentLen > 0L -> existingBytes + contentLen
                            contentLen > 0L -> contentLen
                            else -> item.expectedBytes
                        }

                        var downloaded = if (isPartial) existingBytes else 0L
                        if (!isPartial && partFile.exists()) {
                            partFile.delete()
                        }

                        updateItem(item.id) {
                            it.copy(downloadedBytes = downloaded, expectedBytes = maxOf(it.expectedBytes, totalBytes))
                        }

                        val input = body.byteStream()
                        val buffer = ByteArray(64 * 1024)
                        var windowBytes = 0L
                        var lastSampleAt = SystemClock.elapsedRealtime()
                        var lastPersistAt = lastSampleAt

                        val output = if (isPartial) {
                            RandomAccessFile(partFile, "rw").apply { seek(existingBytes) }
                        } else {
                            null
                        }
                        val fos = if (!isPartial) FileOutputStream(partFile, false) else null

                        try {
                            while (isActive) {
                                val read = input.read(buffer)
                                if (read == -1) break
                                if (output != null) {
                                    output.write(buffer, 0, read)
                                } else {
                                    fos?.write(buffer, 0, read)
                                }
                                downloaded += read
                                windowBytes += read

                                val now = SystemClock.elapsedRealtime()
                                val elapsed = now - lastSampleAt
                                if (elapsed >= 700L) {
                                    val speed = (windowBytes * 1000L) / elapsed.coerceAtLeast(1L)
                                    activeSpeedBps[item.id] = speed
                                    windowBytes = 0L
                                    lastSampleAt = now
                                    updateItem(
                                        id = item.id,
                                        persist = (now - lastPersistAt) >= 4_000L
                                    ) { cur ->
                                        cur.copy(
                                            downloadedBytes = downloaded,
                                            expectedBytes = maxOf(cur.expectedBytes, totalBytes),
                                            speedBytesPerSec = speed
                                        )
                                    }
                                    if (now - lastPersistAt >= 4_000L) lastPersistAt = now
                                    publishNotification(force = false)
                                }
                            }
                        } finally {
                            runCatching { output?.close() }
                            runCatching { fos?.close() }
                        }

                        if (!isActive) return@launch

                        if (videoFile.exists()) videoFile.delete()
                        if (!partFile.renameTo(videoFile)) {
                            partFile.copyTo(videoFile, overwrite = true)
                            partFile.delete()
                        }

                        val completedItem = updateItem(item.id) { cur ->
                            cur.copy(
                                status = DownloadStatus.COMPLETED,
                                downloadedBytes = videoFile.length(),
                                expectedBytes = videoFile.length(),
                                speedBytesPerSec = 0L,
                                completedAtMs = System.currentTimeMillis(),
                                errorMessage = null
                            )
                        }
                        if (completedItem != null) {
                            MediaDownloadService.notifyCompleted(appContext, completedItem)
                        }
                    }
                } catch (_: CancellationException) {
                    // Handled by cancel/delete
                } catch (e: Exception) {
                    Log.w(TAG, "Download failed for ${item.id}: ${e.message}")
                    updateItem(item.id) { cur ->
                        cur.copy(
                            status = DownloadStatus.FAILED,
                            speedBytesPerSec = 0L,
                            errorMessage = e.message?.take(120) ?: "Falha no download"
                        )
                    }
                } finally {
                    withContext(NonCancellable) {
                        activeJobs.remove(item.id)
                        activeStartMs.remove(item.id)
                        activeSpeedBps.remove(item.id)
                        evaluateScheduler()
                        publishNotification(force = true)
                    }
                }
            }
            createdJob.invokeOnCompletion {
                callRef.get()?.cancel()
            }
            activeJobs[item.id] = createdJob
            createdJob
        }
        job.start()
    }

    private suspend fun updateItem(
        id: String,
        persist: Boolean = true,
        transform: (DownloadItem) -> DownloadItem
    ): DownloadItem? {
        return stateMutex.withLock {
            var updatedTarget: DownloadItem? = null
            val list = _downloads.value.map { item ->
                if (item.id == id) {
                    val next = transform(item)
                    updatedTarget = next
                    next
                } else {
                    item
                }
            }
            _downloads.value = list
            if (persist) persistToDisk(list)
            updatedTarget
        }
    }

    private fun publishNotification(force: Boolean) {
        val now = SystemClock.elapsedRealtime()
        if (!force && (now - lastNotificationAtMs) < 750L) return
        lastNotificationAtMs = now

        val list = _downloads.value
        val active = list.filter { it.status == DownloadStatus.DOWNLOADING }
        val queued = list.filter { it.status == DownloadStatus.QUEUED }

        if (active.isEmpty() && queued.isEmpty()) {
            MediaDownloadService.stop(appContext)
            return
        }

        val totalSpeed = active.sumOf { it.speedBytesPerSec }
        val totalExpected = active.sumOf { it.expectedBytes }
        val totalDownloaded = active.sumOf { it.downloadedBytes }
        val pct = if (totalExpected > 0L) {
            ((totalDownloaded * 100L) / totalExpected).toInt().coerceIn(0, 100)
        } else {
            -1
        }

        val title = when {
            active.size == 1 -> {
                val item = active.first()
                val ep = item.displayEpisodeTag?.let { " $it" }.orEmpty()
                "Baixando: ${item.title}$ep"
            }
            active.size > 1 -> "Baixando ${active.size} itens"
            else -> "Preparando ${queued.size} download(s)..."
        }

        val text = buildString {
            if (totalExpected > 0L) {
                append("${MediaDownloadService.formatBytes(totalDownloaded)} / ${MediaDownloadService.formatBytes(totalExpected)}")
                if (pct >= 0) append(" ($pct%)")
            } else {
                append(MediaDownloadService.formatBytes(totalDownloaded))
            }
            if (totalSpeed > 0L) {
                append(" · ${MediaDownloadService.formatSpeed(totalSpeed)}")
            }
        }

        MediaDownloadService.updateNotification(
            context = appContext,
            title = title,
            text = text,
            progressPercent = pct,
            activeCount = maxOf(active.size, 1),
            queuedCount = queued.size
        )
    }

    private fun downloadSubtitleFile(url: String, dest: File): String? {
        if (!url.startsWith("http://") && !url.startsWith("https://")) return null
        return runCatching {
            val req = Request.Builder()
                .url(url)
                .header("User-Agent", "Mozilla/5.0 (Linux; Android 15) HomeCoreMedia/1.0")
                .get()
                .build()
            httpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@runCatching null
                val bytes = resp.body?.bytes() ?: return@runCatching null
                if (bytes.size < 32) return@runCatching null
                dest.writeBytes(bytes)
                dest.absolutePath
            }
        }.getOrNull()
    }

    companion object {
        private const val TAG = "MediaDownloadManager"

        @Volatile
        private var instance: MediaDownloadManager? = null

        fun getInstance(context: Context): MediaDownloadManager {
            return instance ?: synchronized(this) {
                instance ?: MediaDownloadManager(context.applicationContext).also { instance = it }
            }
        }
    }
}
