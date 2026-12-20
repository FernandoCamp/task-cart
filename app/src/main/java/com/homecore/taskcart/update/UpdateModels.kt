package com.homecore.taskcart.update

import kotlinx.serialization.Serializable

@Serializable
data class RemoteVersionInfo(
    val versionCode: Int,
    val versionName: String,
    val apkUrl: String,
    val sha256: String
)

data class ReadyUpdate(
    val versionCode: Int,
    val versionName: String,
    val apkPath: String,
    val sha256: String
)

sealed interface UpdateCheckResult {
    data object UpToDate : UpdateCheckResult
    data class ReadyToInstall(val update: ReadyUpdate, val downloadedNow: Boolean) : UpdateCheckResult
    data class IgnoredInSession(val versionCode: Int) : UpdateCheckResult
    data class Failed(val reason: String, val cause: Throwable? = null) : UpdateCheckResult
}

enum class UpdateInstallFailureReason {
    AUTO_BLOCKER_OR_SYSTEM,
    SIGNATURE_MISMATCH
}

data class UpdateInstallFailure(
    val update: ReadyUpdate,
    val reason: UpdateInstallFailureReason,
    val statusCode: Int? = null,
    val statusMessage: String? = null
)

internal object UpdateInstallFailureClassifier {
    // android.content.pm.PackageInstaller constants kept numeric for JVM unit testing.
    const val STATUS_PENDING_USER_ACTION = -1
    const val STATUS_SUCCESS = 0
    const val STATUS_FAILURE = 1
    const val STATUS_FAILURE_BLOCKED = 2
    const val STATUS_FAILURE_ABORTED = 3
    const val STATUS_FAILURE_INVALID = 4
    const val STATUS_FAILURE_CONFLICT = 5
    const val STATUS_FAILURE_STORAGE = 6
    const val STATUS_FAILURE_INCOMPATIBLE = 7
    const val LEGACY_STATUS_UPDATE_INCOMPATIBLE = -7

    fun classify(
        status: Int,
        legacyStatus: Int = 0,
        statusMessage: String? = null
    ): UpdateInstallFailureReason? {
        if (status == STATUS_SUCCESS || status == STATUS_PENDING_USER_ACTION) {
            return null
        }

        val normalizedMessage = statusMessage.orEmpty()
        val isSignatureMismatch = legacyStatus == LEGACY_STATUS_UPDATE_INCOMPATIBLE ||
            normalizedMessage.contains("INSTALL_FAILED_UPDATE_INCOMPATIBLE", ignoreCase = true) ||
            normalizedMessage.contains("UPDATE_INCOMPATIBLE", ignoreCase = true)

        return if (isSignatureMismatch) {
            UpdateInstallFailureReason.SIGNATURE_MISMATCH
        } else {
            UpdateInstallFailureReason.AUTO_BLOCKER_OR_SYSTEM
        }
    }
}
