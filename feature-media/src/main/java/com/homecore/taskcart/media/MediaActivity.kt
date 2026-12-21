package com.homecore.taskcart.media

import android.app.PictureInPictureParams
import android.os.Bundle
import android.util.Rational
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import com.homecore.taskcart.media.data.MediaApiClient
import com.homecore.taskcart.media.data.MediaWsClient
import com.homecore.taskcart.media.player.MpvPlayerEngine
import com.homecore.taskcart.media.ui.MediaRootApp
import com.homecore.taskcart.media.ui.MediaViewModel

class MediaActivity : ComponentActivity() {

    private val mediaViewModel: MediaViewModel by viewModels {
        val provider = MediaRuntime.authProvider ?: object : MediaAuthProvider {
            override suspend fun getCredentials(): MediaAuthCredentials {
                return MediaAuthCredentials(
                    serverUrl = "https://kazooie.tplinkdns.com",
                    token = null
                )
            }
        }
        MediaViewModel.Factory(
            api = MediaApiClient(provider),
            wsClient = MediaWsClient(provider),
            playerEngine = MpvPlayerEngine()
        )
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        mediaViewModel.initPlayer(applicationContext)
        val bounds = windowManager.maximumWindowMetrics.bounds
        mediaViewModel.setDeviceResolution(bounds.width(), bounds.height())

        setContent {
            MediaRootApp(
                viewModel = mediaViewModel,
                onEnterPip = { enterPipIfPlaying() }
            )
        }
    }

    override fun onUserLeaveHint() {
        super.onUserLeaveHint()
        enterPipIfPlaying()
    }

    private fun enterPipIfPlaying() {
        if (!mediaViewModel.uiState.value.playerState.isPlaying) return
        val params = PictureInPictureParams.Builder()
            .setAspectRatio(Rational(16, 9))
            .build()
        runCatching { enterPictureInPictureMode(params) }
    }
}
