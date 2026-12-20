package com.homecore.taskcart.update

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.firstOrNull

private val Context.updateDataStore by preferencesDataStore(name = "taskcart_updates")

internal class UpdatePreferences(private val context: Context) {

    private object Keys {
        val READY_VERSION_CODE = intPreferencesKey("ready_version_code")
        val READY_VERSION_NAME = stringPreferencesKey("ready_version_name")
        val READY_APK_PATH = stringPreferencesKey("ready_apk_path")
        val READY_SHA256 = stringPreferencesKey("ready_sha256")
        val LAST_CHECK_AT_MS = longPreferencesKey("last_check_at_ms")
    }

    suspend fun saveReadyUpdate(update: ReadyUpdate) {
        context.updateDataStore.edit { prefs ->
            prefs[Keys.READY_VERSION_CODE] = update.versionCode
            prefs[Keys.READY_VERSION_NAME] = update.versionName
            prefs[Keys.READY_APK_PATH] = update.apkPath
            prefs[Keys.READY_SHA256] = update.sha256
        }
    }

    suspend fun getReadyUpdate(): ReadyUpdate? {
        val prefs = context.updateDataStore.data.firstOrNull() ?: return null
        val versionCode = prefs[Keys.READY_VERSION_CODE] ?: return null
        val versionName = prefs[Keys.READY_VERSION_NAME] ?: return null
        val apkPath = prefs[Keys.READY_APK_PATH] ?: return null
        val sha256 = prefs[Keys.READY_SHA256] ?: return null
        return ReadyUpdate(
            versionCode = versionCode,
            versionName = versionName,
            apkPath = apkPath,
            sha256 = sha256
        )
    }

    suspend fun clearReadyUpdate() {
        context.updateDataStore.edit { prefs ->
            prefs.remove(Keys.READY_VERSION_CODE)
            prefs.remove(Keys.READY_VERSION_NAME)
            prefs.remove(Keys.READY_APK_PATH)
            prefs.remove(Keys.READY_SHA256)
        }
    }

    suspend fun setLastCheckAtMs(timestampMs: Long) {
        context.updateDataStore.edit { prefs ->
            prefs[Keys.LAST_CHECK_AT_MS] = timestampMs
        }
    }

    suspend fun getLastCheckAtMs(): Long {
        return context.updateDataStore.data.firstOrNull()?.get(Keys.LAST_CHECK_AT_MS) ?: 0L
    }
}
