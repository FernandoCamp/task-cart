package com.homecore.taskcart.update

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.os.Build
import android.util.Log

class UpdateInstallResultReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != ACTION_INSTALL_RESULT) return

        val status = intent.getIntExtra(
            PackageInstaller.EXTRA_STATUS,
            PackageInstaller.STATUS_FAILURE
        )
        val statusMessage = intent.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE)
        val legacyStatus = intent.getIntExtra(EXTRA_LEGACY_STATUS, 0)
        val versionCode = intent.getIntExtra(UpdateManager.EXTRA_READY_VERSION_CODE, -1)

        if (status == PackageInstaller.STATUS_PENDING_USER_ACTION) {
            val confirmationIntent = extractConfirmationIntent(intent)
            if (confirmationIntent != null) {
                confirmationIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                runCatching {
                    context.startActivity(confirmationIntent)
                }.onFailure { err ->
                    Log.e(TAG, "Failed to launch PackageInstaller confirmation intent", err)
                    UpdateManager.onPackageInstallResult(
                        context = context.applicationContext,
                        versionCode = versionCode,
                        status = PackageInstaller.STATUS_FAILURE,
                        legacyStatus = legacyStatus,
                        statusMessage = err.message
                    )
                }
            } else {
                Log.w(TAG, "STATUS_PENDING_USER_ACTION received without EXTRA_INTENT")
                UpdateManager.onPackageInstallResult(
                    context = context.applicationContext,
                    versionCode = versionCode,
                    status = PackageInstaller.STATUS_FAILURE,
                    legacyStatus = legacyStatus,
                    statusMessage = "Missing installer confirmation intent"
                )
            }
            return
        }

        UpdateManager.onPackageInstallResult(
            context = context.applicationContext,
            versionCode = versionCode,
            status = status,
            legacyStatus = legacyStatus,
            statusMessage = statusMessage
        )
    }

    private fun extractConfirmationIntent(intent: Intent): Intent? {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            intent.getParcelableExtra(Intent.EXTRA_INTENT, Intent::class.java)
        } else {
            @Suppress("DEPRECATION")
            intent.getParcelableExtra(Intent.EXTRA_INTENT)
        }
    }

    companion object {
        private const val TAG = "UpdateInstallReceiver"
        const val ACTION_INSTALL_RESULT = "com.homecore.taskcart.action.UPDATE_INSTALL_RESULT"
        private const val EXTRA_LEGACY_STATUS = "android.content.pm.extra.LEGACY_STATUS"
    }
}
