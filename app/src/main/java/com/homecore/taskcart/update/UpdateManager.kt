package com.homecore.taskcart.update

import android.app.Activity
import android.app.PendingIntent
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.util.Log
import androidx.work.Constraints
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import com.homecore.taskcart.BuildConfig
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.IOException
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request

object UpdateManager {
    private const val TAG = "TaskCartUpdateManager"
    private const val UPDATES_SUBDIR = "updates"
    private const val PERIODIC_WORK_NAME = "taskcart_auto_update_check"
    private const val DOWNLOAD_BUFFER_BYTES = 16 * 1024
    private const val SAMSUNG_SETTINGS_PACKAGE = "com.android.settings"
    private const val SAMSUNG_SECURITY_PRIVACY_ACTIVITY =
        "com.android.settings.Settings\$SecurityAndPrivacySettingsActivity"

    const val EXTRA_INSTALL_READY_UPDATE = "com.homecore.taskcart.extra.INSTALL_READY_UPDATE"
    const val EXTRA_READY_VERSION_CODE = "com.homecore.taskcart.extra.READY_VERSION_CODE"

    private val checkMutex = Mutex()
    private val sessionIgnoreTracker = SessionIgnoreTracker()
    private val installScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val _installFailure = MutableStateFlow<UpdateInstallFailure?>(null)
    val installFailure: StateFlow<UpdateInstallFailure?> = _installFailure.asStateFlow()

    @Volatile
    private var lastAttemptedUpdate: ReadyUpdate? = null

    @Volatile
    private var isInstallInFlight: Boolean = false

    private val httpClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .followRedirects(true)
            .followSslRedirects(true)
            .connectTimeout(20, TimeUnit.SECONDS)
            .readTimeout(60, TimeUnit.SECONDS)
            .writeTimeout(60, TimeUnit.SECONDS)
            .build()
    }

    @Volatile
    private var isAppInForeground: Boolean = false

    @Volatile
    private var awaitingUnknownSourcesPermission: Boolean = false

    @Volatile
    private var pendingInstallAfterPermission: ReadyUpdate? = null

    @Volatile
    private var awaitingInstallerReturnVersionCode: Int? = null

    fun setForeground(inForeground: Boolean) {
        isAppInForeground = inForeground
    }

    fun isInForeground(): Boolean = isAppInForeground

    fun getUpdatesDir(context: Context): File {
        val dir = File(context.cacheDir, UPDATES_SUBDIR)
        if (!dir.exists()) {
            dir.mkdirs()
        }
        return dir
    }

    fun schedulePeriodicCheck(context: Context) {
        UpdateNotifier.ensureChannel(context)
        val constraints = Constraints.Builder()
            .setRequiredNetworkType(NetworkType.CONNECTED)
            .build()
        val request = PeriodicWorkRequestBuilder<UpdateCheckWorker>(6, TimeUnit.HOURS)
            .setConstraints(constraints)
            .build()
        WorkManager.getInstance(context).enqueueUniquePeriodicWork(
            PERIODIC_WORK_NAME,
            ExistingPeriodicWorkPolicy.KEEP,
            request
        )
    }

    /**
     * Checks version.json on GitHub Releases, downloads and verifies the APK when newer,
     * persists ready status in DataStore, and posts a notification if running in background.
     */
    suspend fun checkAndDownload(
        context: Context,
        isBackground: Boolean,
        versionUrl: String = BuildConfig.UPDATE_VERSION_URL,
        currentVersionCode: Int = BuildConfig.VERSION_CODE
    ): UpdateCheckResult = withContext(Dispatchers.IO) {
        if (!checkMutex.tryLock()) {
            return@withContext UpdateCheckResult.Failed("Update check already in progress")
        }
        try {
            val prefs = UpdatePreferences(context)
            prefs.setLastCheckAtMs(System.currentTimeMillis())

            val remote = fetchRemoteVersion(versionUrl)
                ?: return@withContext UpdateCheckResult.Failed("Failed to fetch or parse version.json")

            if (!UpdateVerifier.isNewerVersion(remote.versionCode, currentVersionCode)) {
                clearObsoleteCacheIfNeeded(context, prefs, currentVersionCode)
                return@withContext UpdateCheckResult.UpToDate
            }

            if (!isBackground && sessionIgnoreTracker.isIgnored(remote.versionCode)) {
                Log.i(TAG, "Update v${remote.versionCode} ignored for current session")
                return@withContext UpdateCheckResult.IgnoredInSession(remote.versionCode)
            }

            val updatesDir = getUpdatesDir(context)
            val targetApk = File(updatesDir, apkFileName(remote.versionCode))

            // Reuse already-downloaded APK if valid
            if (targetApk.exists() && UpdateVerifier.verifySha256(targetApk, remote.sha256)) {
                UpdateVerifier.cleanOldUpdates(updatesDir, keepFileName = targetApk.name)
                val ready = ReadyUpdate(
                    versionCode = remote.versionCode,
                    versionName = remote.versionName,
                    apkPath = targetApk.absolutePath,
                    sha256 = remote.sha256
                )
                prefs.saveReadyUpdate(ready)
                if (isBackground || !isAppInForeground) {
                    UpdateNotifier.showUpdateReadyNotification(context, ready)
                }
                return@withContext UpdateCheckResult.ReadyToInstall(ready, downloadedNow = false)
            }

            // Delete older APKs before downloading
            UpdateVerifier.cleanOldUpdates(updatesDir, keepFileName = null)

            val downloaded = downloadAndVerifyApk(
                updatesDir = updatesDir,
                targetApk = targetApk,
                remote = remote
            ) ?: return@withContext UpdateCheckResult.Failed("Download or SHA-256 verification failed")

            val ready = ReadyUpdate(
                versionCode = remote.versionCode,
                versionName = remote.versionName,
                apkPath = downloaded.absolutePath,
                sha256 = remote.sha256
            )
            prefs.saveReadyUpdate(ready)

            if (isBackground || !isAppInForeground) {
                UpdateNotifier.showUpdateReadyNotification(context, ready)
            }

            UpdateCheckResult.ReadyToInstall(ready, downloadedNow = true)
        } catch (t: Throwable) {
            Log.e(TAG, "Unexpected error during update check/download", t)
            UpdateCheckResult.Failed(t.message ?: "Unexpected error", t)
        } finally {
            checkMutex.unlock()
        }
    }

    /**
     * Returns a previously downloaded update that is still newer than BuildConfig.VERSION_CODE
     * and passes SHA-256 integrity validation.
     */
    suspend fun getValidReadyUpdate(
        context: Context,
        currentVersionCode: Int = BuildConfig.VERSION_CODE
    ): ReadyUpdate? = withContext(Dispatchers.IO) {
        val prefs = UpdatePreferences(context)
        val ready = prefs.getReadyUpdate() ?: return@withContext null
        if (!UpdateVerifier.isNewerVersion(ready.versionCode, currentVersionCode)) {
            clearObsoleteCacheIfNeeded(context, prefs, currentVersionCode)
            return@withContext null
        }
        val file = File(ready.apkPath)
        if (!file.exists() || !UpdateVerifier.verifySha256(file, ready.sha256)) {
            Log.w(TAG, "Cached update APK missing or failed SHA-256; cleaning up")
            runCatching { file.delete() }
            prefs.clearReadyUpdate()
            UpdateNotifier.cancelUpdateReadyNotification(context)
            return@withContext null
        }
        ready
    }

    /**
     * Handles Activity.onResume lifecycle:
     * 1) Marks previously opened installer version as ignored if user returned without installing.
     * 2) Resumes install if returning from Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES with permission granted.
     */
    suspend fun onActivityResumed(activity: Activity): Boolean {
        val awaitingVersion = awaitingInstallerReturnVersionCode
        if (awaitingVersion != null) {
            awaitingInstallerReturnVersionCode = null
            isInstallInFlight = false
            if (UpdateVerifier.isNewerVersion(awaitingVersion, BuildConfig.VERSION_CODE)) {
                Log.i(TAG, "User returned from installer; ignoring v$awaitingVersion for this session")
                sessionIgnoreTracker.markIgnored(awaitingVersion)
            }
            return false
        }

        if (awaitingUnknownSourcesPermission) {
            awaitingUnknownSourcesPermission = false
            val pending = pendingInstallAfterPermission
            pendingInstallAfterPermission = null
            if (pending != null && activity.packageManager.canRequestPackageInstalls()) {
                return promptInstallIfAllowed(activity, pending, forceFromNotification = true)
            } else if (pending != null) {
                Log.i(TAG, "Install unknown apps permission still denied; ignoring v${pending.versionCode} in session")
                sessionIgnoreTracker.markIgnored(pending.versionCode)
            }
            return false
        }

        val ready = getValidReadyUpdate(activity.applicationContext) ?: return false
        return promptInstallIfAllowed(activity, ready, forceFromNotification = false)
    }

    /**
     * Commits the verified APK via PackageInstaller if unknown-sources permission is granted.
     * Results (success, cancel, block, signature mismatch) are delivered through
     * [UpdateInstallResultReceiver] to avoid loops and show targeted guidance.
     */
    fun promptInstallIfAllowed(
        activity: Activity,
        update: ReadyUpdate,
        forceFromNotification: Boolean = false
    ): Boolean {
        if (!UpdateVerifier.isNewerVersion(update.versionCode, BuildConfig.VERSION_CODE)) {
            return false
        }
        if (!forceFromNotification && sessionIgnoreTracker.isIgnored(update.versionCode)) {
            Log.i(TAG, "Skipping install prompt for v${update.versionCode} (ignored in current session)")
            return false
        }
        if (isInstallInFlight) {
            Log.i(TAG, "Install session already in progress; skipping duplicate request")
            return false
        }

        val apkFile = File(update.apkPath)
        if (!apkFile.exists()) {
            Log.w(TAG, "APK file missing when attempting install: ${update.apkPath}")
            return false
        }

        if (!activity.packageManager.canRequestPackageInstalls()) {
            Log.i(TAG, "Requesting unknown app sources permission for ${activity.packageName}")
            awaitingUnknownSourcesPermission = true
            pendingInstallAfterPermission = update
            return runCatching {
                val settingsIntent = Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES).apply {
                    data = Uri.parse("package:${activity.packageName}")
                }
                activity.startActivity(settingsIntent)
                true
            }.onFailure { err ->
                awaitingUnknownSourcesPermission = false
                pendingInstallAfterPermission = null
                Log.e(TAG, "Failed to open ACTION_MANAGE_UNKNOWN_APP_SOURCES", err)
            }.getOrDefault(false)
        }

        val appContext = activity.applicationContext
        _installFailure.value = null
        lastAttemptedUpdate = update
        isInstallInFlight = true
        awaitingInstallerReturnVersionCode = update.versionCode
        UpdateNotifier.cancelUpdateReadyNotification(appContext)

        installScope.launch {
            commitPackageInstallerSession(
                appContext = appContext,
                update = update,
                apkFile = apkFile
            )
        }
        return true
    }

    private fun commitPackageInstallerSession(
        appContext: Context,
        update: ReadyUpdate,
        apkFile: File
    ) {
        val packageInstaller = appContext.packageManager.packageInstaller
        var sessionId: Int? = null
        try {
            val params = PackageInstaller.SessionParams(
                PackageInstaller.SessionParams.MODE_FULL_INSTALL
            ).apply {
                setAppPackageName(appContext.packageName)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    setRequireUserAction(PackageInstaller.SessionParams.USER_ACTION_REQUIRED)
                }
            }

            sessionId = packageInstaller.createSession(params)
            packageInstaller.openSession(sessionId).use { session ->
                session.openWrite("taskcart-update.apk", 0, apkFile.length()).use { out ->
                    FileInputStream(apkFile).use { input ->
                        input.copyTo(out)
                    }
                    session.fsync(out)
                }

                val resultIntent = Intent(appContext, UpdateInstallResultReceiver::class.java).apply {
                    action = UpdateInstallResultReceiver.ACTION_INSTALL_RESULT
                    putExtra(EXTRA_READY_VERSION_CODE, update.versionCode)
                }
                val flags = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE
                } else {
                    PendingIntent.FLAG_UPDATE_CURRENT
                }
                val pendingIntent = PendingIntent.getBroadcast(
                    appContext,
                    update.versionCode,
                    resultIntent,
                    flags
                )
                session.commit(pendingIntent.intentSender)
            }
            Log.i(TAG, "Committed PackageInstaller session $sessionId for TaskCart v${update.versionName} (${update.versionCode})")
        } catch (err: Throwable) {
            Log.e(TAG, "Failed to commit PackageInstaller session", err)
            if (sessionId != null) {
                runCatching { packageInstaller.abandonSession(sessionId) }
            }
            isInstallInFlight = false
            awaitingInstallerReturnVersionCode = null
            sessionIgnoreTracker.markIgnored(update.versionCode)
            _installFailure.value = UpdateInstallFailure(
                update = update,
                reason = UpdateInstallFailureReason.AUTO_BLOCKER_OR_SYSTEM,
                statusCode = PackageInstaller.STATUS_FAILURE,
                statusMessage = err.message
            )
        }
    }

    internal fun onPackageInstallResult(
        context: Context,
        versionCode: Int,
        status: Int,
        legacyStatus: Int,
        statusMessage: String?
    ) {
        isInstallInFlight = false
        awaitingInstallerReturnVersionCode = null

        if (status == PackageInstaller.STATUS_SUCCESS) {
            Log.i(TAG, "PackageInstaller reported STATUS_SUCCESS for v$versionCode")
            _installFailure.value = null
            lastAttemptedUpdate = null
            UpdateNotifier.cancelUpdateReadyNotification(context)
            return
        }

        val reason = UpdateInstallFailureClassifier.classify(
            status = status,
            legacyStatus = legacyStatus,
            statusMessage = statusMessage
        ) ?: return

        val failedVersionCode = versionCode.takeIf { it > 0 } ?: lastAttemptedUpdate?.versionCode
        if (failedVersionCode != null) {
            sessionIgnoreTracker.markIgnored(failedVersionCode)
        }

        val update = lastAttemptedUpdate
            ?.takeIf { failedVersionCode == null || it.versionCode == failedVersionCode }
        if (update != null) {
            Log.w(
                TAG,
                "Install failed for v${update.versionCode} (reason=$reason, status=$status, legacy=$legacyStatus, msg=$statusMessage)"
            )
            _installFailure.value = UpdateInstallFailure(
                update = update,
                reason = reason,
                statusCode = status,
                statusMessage = statusMessage
            )
            return
        }

        installScope.launch {
            val storedUpdate = getValidReadyUpdate(context) ?: return@launch
            sessionIgnoreTracker.markIgnored(storedUpdate.versionCode)
            _installFailure.value = UpdateInstallFailure(
                update = storedUpdate,
                reason = reason,
                statusCode = status,
                statusMessage = statusMessage
            )
        }
    }

    fun dismissInstallFailure() {
        val current = _installFailure.value
        if (current != null) {
            sessionIgnoreTracker.markIgnored(current.update.versionCode)
        }
        _installFailure.value = null
    }

    fun retryFailedInstall(activity: Activity): Boolean {
        val failed = _installFailure.value ?: return false
        _installFailure.value = null
        return promptInstallIfAllowed(
            activity = activity,
            update = failed.update,
            forceFromNotification = true
        )
    }

    /**
     * Opens Security / Auto Blocker settings with safe fallbacks so ActivityNotFoundException
     * never crashes the app.
     */
    fun openSecuritySettings(context: Context): Boolean {
        val candidates = listOf(
            Intent().apply {
                setClassName(SAMSUNG_SETTINGS_PACKAGE, SAMSUNG_SECURITY_PRIVACY_ACTIVITY)
            },
            Intent(Settings.ACTION_SECURITY_SETTINGS),
            Intent(Settings.ACTION_SETTINGS)
        )

        val packageManager = context.packageManager
        for (intent in candidates) {
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            try {
                if (intent.resolveActivity(packageManager) != null) {
                    context.startActivity(intent)
                    return true
                }
            } catch (e: ActivityNotFoundException) {
                Log.w(TAG, "Settings activity not found for intent: $intent", e)
            } catch (e: SecurityException) {
                Log.w(TAG, "Permission denied opening settings intent: $intent", e)
            } catch (e: Exception) {
                Log.w(TAG, "Failed opening settings intent: $intent", e)
            }
        }

        Log.e(TAG, "No security or settings activity could be opened")
        return false
    }

    fun markIgnoredInSession(versionCode: Int) {
        sessionIgnoreTracker.markIgnored(versionCode)
    }

    private fun fetchRemoteVersion(versionUrl: String): RemoteVersionInfo? {
        val request = Request.Builder()
            .url(versionUrl)
            .header("Accept", "application/json")
            .header("Cache-Control", "no-cache")
            .get()
            .build()

        return runCatching {
            httpClient.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    Log.w(TAG, "version.json request failed with HTTP ${response.code}")
                    return null
                }
                val body = response.body?.string().orEmpty()
                val parsed = UpdateVerifier.parseVersionJson(body)
                if (parsed == null) {
                    Log.w(TAG, "Invalid version.json payload")
                }
                parsed
            }
        }.onFailure { err ->
            Log.w(TAG, "Network error fetching version.json: ${err.message}")
        }.getOrNull()
    }

    private fun downloadAndVerifyApk(
        updatesDir: File,
        targetApk: File,
        remote: RemoteVersionInfo
    ): File? {
        val partFile = File(updatesDir, "${targetApk.name}.part")
        if (partFile.exists()) {
            runCatching { partFile.delete() }
        }

        val request = Request.Builder()
            .url(remote.apkUrl)
            .header("Cache-Control", "no-cache")
            .get()
            .build()

        return runCatching {
            httpClient.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    Log.w(TAG, "APK download failed with HTTP ${response.code}")
                    return null
                }
                val body = response.body ?: run {
                    Log.w(TAG, "APK download returned empty body")
                    return null
                }

                val contentLength = body.contentLength()
                if (!UpdateVerifier.hasEnoughSpace(updatesDir, contentLength)) {
                    Log.w(TAG, "Insufficient storage space to download update APK (need ~${contentLength} bytes)")
                    return null
                }

                val buffer = ByteArray(DOWNLOAD_BUFFER_BYTES)
                body.byteStream().use { input ->
                    FileOutputStream(partFile).use { output ->
                        while (true) {
                            val read = input.read(buffer)
                            if (read <= 0) break
                            output.write(buffer, 0, read)
                        }
                        output.fd.sync()
                    }
                }

                if (!UpdateVerifier.verifySha256(partFile, remote.sha256)) {
                    Log.e(TAG, "SHA-256 mismatch for downloaded APK v${remote.versionCode}; deleting file")
                    runCatching { partFile.delete() }
                    return null
                }

                if (targetApk.exists()) {
                    runCatching { targetApk.delete() }
                }
                if (!partFile.renameTo(targetApk)) {
                    Log.e(TAG, "Failed to rename verified APK part file to ${targetApk.name}")
                    runCatching { partFile.delete() }
                    return null
                }

                Log.i(TAG, "Downloaded and verified TaskCart v${remote.versionName} (${remote.versionCode})")
                targetApk
            }
        }.onFailure { err ->
            runCatching { partFile.delete() }
            if (err is IOException) {
                Log.w(TAG, "IO error downloading APK: ${err.message}")
            } else {
                Log.e(TAG, "Unexpected error downloading APK", err)
            }
        }.getOrNull()
    }

    private suspend fun clearObsoleteCacheIfNeeded(
        context: Context,
        prefs: UpdatePreferences,
        currentVersionCode: Int
    ) {
        val ready = prefs.getReadyUpdate()
        if (ready == null || ready.versionCode <= currentVersionCode) {
            UpdateVerifier.cleanOldUpdates(getUpdatesDir(context), keepFileName = null)
            prefs.clearReadyUpdate()
            UpdateNotifier.cancelUpdateReadyNotification(context)
        }
    }

    private fun apkFileName(versionCode: Int): String = "app-release-v$versionCode.apk"
}
