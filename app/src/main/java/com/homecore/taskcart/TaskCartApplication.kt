package com.homecore.taskcart

import android.app.Application
import com.homecore.taskcart.data.local.SessionPreferences
import com.homecore.taskcart.media.MediaAuthCredentials
import com.homecore.taskcart.media.MediaAuthProvider
import com.homecore.taskcart.media.MediaRuntime
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

class TaskCartApplication : Application() {

    override fun onCreate() {
        super.onCreate()
        val sessionPreferences = SessionPreferences(applicationContext)
        MediaRuntime.authProvider = object : MediaAuthProvider {
            override suspend fun getCredentials(): MediaAuthCredentials {
                val snapshot = sessionPreferences.getSnapshot()
                return MediaAuthCredentials(
                    serverUrl = snapshot.serverUrl,
                    token = snapshot.token,
                    userId = snapshot.user?.id,
                    displayName = snapshot.user?.displayName
                )
            }

            override fun credentialsFlow(): Flow<MediaAuthCredentials> {
                return sessionPreferences.sessionFlow.map { session ->
                    MediaAuthCredentials(
                        serverUrl = session.serverUrl,
                        token = session.token,
                        userId = session.user?.id,
                        displayName = session.user?.displayName
                    )
                }
            }
        }
    }
}
