package com.homecore.taskcart.assist

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.homecore.taskcart.data.local.SessionPreferences

class LocalModelDownloadWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        if (LocalModelManager.getInstalledModelFile(applicationContext) != null) {
            LocalModelManager.refreshState(applicationContext)
            return Result.success()
        }

        val snapshot = SessionPreferences(applicationContext).getSnapshot()
        val forceNow = inputData.getBoolean(KEY_FORCE_NOW, false)
        if (!snapshot.assistAutoDownloadModel && !forceNow) {
            return Result.success()
        }

        val outcome = LocalModelManager.downloadModel(applicationContext, snapshot.assistModelUrl)
        if (outcome.isSuccess) {
            return Result.success()
        }

        val exc = outcome.exceptionOrNull()
        return if (exc is IllegalArgumentException || runAttemptCount >= 4) {
            Result.failure()
        } else {
            Result.retry()
        }
    }

    companion object {
        const val KEY_FORCE_NOW = "force_now"
    }
}
