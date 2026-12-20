package com.homecore.taskcart.update

import android.content.Context
import android.util.Log
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters

class UpdateCheckWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        return when (val result = UpdateManager.checkAndDownload(applicationContext, isBackground = true)) {
            is UpdateCheckResult.UpToDate,
            is UpdateCheckResult.IgnoredInSession,
            is UpdateCheckResult.ReadyToInstall -> Result.success()

            is UpdateCheckResult.Failed -> {
                Log.w("UpdateCheckWorker", "Background update check failed: ${result.reason}")
                if (runAttemptCount < 2) Result.retry() else Result.success()
            }
        }
    }
}
