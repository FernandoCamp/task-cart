package com.homecore.taskcart.update

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import android.util.Log
import androidx.core.content.FileProvider
import androidx.work.Constraints
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import com.homecore.taskcart.BuildConfig
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request

object UpdateManager {
    private const val TAG = "TaskCartUpdateManager"
    private const val UPDATES_SUBDIR = "updates"
    private const val PERIODIC_WORK_NAME = "taskcart_auto_update_check"
    private const val APK_MIME_TYPE = "application/vnd.android.package-archive"
    private const val DOWNLOAD_BUFFER_BYTES = 16 * 1024

    const val EXTRA_INSTALL_READY_UPDATE = "com.homecore.taskcart.extra.INSTALL_READY_UPDATE"
    const val EXTRA_READY_VERSION_CODE = "com.homecore.taskcart.extra.READY_VERSION_CODE"

    private val checkMutex = Mutex()
    private val sessionIgnoreTracker = SessionIgnoreTracker()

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
     * Opens the Android package installer via FileProvider if permission is granted.
     * Otherwise redirects to Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES and resumes on return.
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

        return runCatching {
            val contentUri = FileProvider.getUriForFile(
                activity,
                "${activity.packageName}.fileprovider",
                apkFile
            )
            val installIntent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(contentUri, APK_MIME_TYPE)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            UpdateNotifier.cancelUpdateReadyNotification(activity.applicationContext)
            awaitingInstallerReturnVersionCode = update.versionCode
            activity.startActivity(installIntent)
            Log.i(TAG, "Launched package installer for TaskCart v${update.versionName} (${update.versionCode})")
            true
        }.onFailure { err ->
            awaitingInstallerReturnVersionCode = null
            Log.e(TAG, "Failed to launch package installer", err)
        }.getOrDefault(false)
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
