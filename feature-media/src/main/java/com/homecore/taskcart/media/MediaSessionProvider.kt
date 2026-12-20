package com.homecore.taskcart.media

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow

data class MediaAuthCredentials(
    val serverUrl: String,
    val token: String?,
    val userId: Long? = null,
    val displayName: String? = null
)

interface MediaAuthProvider {
    suspend fun getCredentials(): MediaAuthCredentials
    fun credentialsFlow(): Flow<MediaAuthCredentials> = emptyFlow()
}

object MediaRuntime {
    @Volatile
    var authProvider: MediaAuthProvider? = null
}
