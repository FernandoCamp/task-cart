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
