package com.homecore.taskcart.media

import android.app.PictureInPictureParams
import android.content.res.Configuration
import android.os.Bundle
import android.util.Rational
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.lifecycleScope
import com.homecore.taskcart.media.data.MediaApiClient
import com.homecore.taskcart.media.data.MediaWsClient
import com.homecore.taskcart.media.player.MediaPlaybackNotifier
import com.homecore.taskcart.media.player.MpvPlayerEngine
import com.homecore.taskcart.media.ui.MediaRootApp
import com.homecore.taskcart.media.ui.MediaViewModel
import kotlinx.coroutines.launch

class MediaActivity : ComponentActivity() {

    private var isInSystemPip by mutableStateOf(false)
    private var mediaNotifier: MediaPlaybackNotifier? = null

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
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
        )
        mediaViewModel.initPlayer(applicationContext)
        val bounds = windowManager.maximumWindowMetrics.bounds
        mediaViewModel.setDeviceResolution(bounds.width(), bounds.height())

        mediaNotifier = MediaPlaybackNotifier(
            context = applicationContext,
            onPlay = {
                val st = mediaViewModel.uiState.value
                val playing = if (st.isCastRemoteMode) st.remotePlaybackState?.isPlaying == true else st.playerState.isPlaying
                if (!playing) mediaViewModel.togglePlayPause()
            },
            onPause = {
                val st = mediaViewModel.uiState.value
                val playing = if (st.isCastRemoteMode) st.remotePlaybackState?.isPlaying == true else st.playerState.isPlaying
                if (playing) mediaViewModel.togglePlayPause()
            },
            onSeekBy = { delta -> mediaViewModel.seekBy(delta) },
            onSeekTo = { pos -> mediaViewModel.seekTo(pos) },
            onStop = { mediaViewModel.closeMiniPlayer() }
        )

        lifecycleScope.launch {
            mediaViewModel.uiState.collect { st ->
                val snap = st.playerState
                val active = (!snap.activeUrl.isNullOrBlank() || st.hasActiveCastPlayback) &&
                    (st.screen == com.homecore.taskcart.media.ui.MediaScreen.PLAYER || st.isMiniPlayer || isInSystemPip)
                val isPlaying = if (st.isCastRemoteMode) st.remotePlaybackState?.isPlaying == true else snap.isPlaying

                // Keep screen awake whenever video is actively playing locally on the phone
                if (active && isPlaying && !st.isCastRemoteMode) {
                    window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                } else {
                    window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                }

                // Publish playback state to Android OS Media Controls & notification shade
                val title = st.selectedTitle?.title ?: st.remotePlaybackState?.title.orEmpty()
                val rawSubtitle = st.selectedEpisode?.let { "T${it.season}:E${it.episode} · ${it.title}" }.orEmpty()
                val subtitle = if (st.isCastRemoteMode) {
                    if (rawSubtitle.isNotBlank()) "Na TV · $rawSubtitle" else "Na TV Samsung"
                } else {
                    rawSubtitle
                }
                val posMs = if (st.isCastRemoteMode) st.remotePlaybackState?.positionMs ?: 0L else snap.positionMs
                val durMs = if (st.isCastRemoteMode) st.remotePlaybackState?.durationMs ?: 0L else snap.durationMs
                mediaNotifier?.update(
                    active = active,
                    title = title,
                    subtitle = subtitle,
                    isPlaying = isPlaying,
                    positionMs = posMs,
                    durationMs = durMs,
                    speed = if (st.isCastRemoteMode) 1.0f else snap.speed
                )
            }
        }

        setContent {
            MediaRootApp(
                viewModel = mediaViewModel,
                isInSystemPip = isInSystemPip,
                onEnterPip = { enterPipIfPlaying(force = true) }
            )
        }
    }

    override fun onPictureInPictureModeChanged(
        isInPictureInPictureMode: Boolean,
        newConfig: Configuration
    ) {
        super.onPictureInPictureModeChanged(isInPictureInPictureMode, newConfig)
        isInSystemPip = isInPictureInPictureMode
    }

    override fun onResume() {
        super.onResume()
        mediaViewModel.onAppForegrounded()
    }

    override fun onDestroy() {
        mediaNotifier?.release()
        mediaNotifier = null
        super.onDestroy()
    }

    override fun onUserLeaveHint() {
        super.onUserLeaveHint()
        enterPipIfPlaying()
    }

    private fun enterPipIfPlaying(force: Boolean = false) {
        val st = mediaViewModel.uiState.value
        if (st.isCastRemoteMode) return
        val snap = st.playerState
        val playerOpen = st.screen == com.homecore.taskcart.media.ui.MediaScreen.PLAYER || st.isMiniPlayer
        if (!playerOpen) return
        if (!force && !snap.isPlaying) return
        if (snap.activeUrl.isNullOrBlank()) return
        val ratio = if (snap.videoWidth > 0 && snap.videoHeight > 0) {
            Rational(snap.videoWidth, snap.videoHeight)
        } else {
            Rational(16, 9)
        }
        val params = PictureInPictureParams.Builder()
            .setAspectRatio(ratio)
            .build()
        val entered = runCatching { enterPictureInPictureMode(params) }.getOrDefault(false)
        if (entered || force) {
            mediaViewModel.minimizeToMiniPlayer()
        }
    }
}
