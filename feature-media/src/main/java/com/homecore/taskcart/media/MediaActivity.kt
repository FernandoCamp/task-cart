package com.homecore.taskcart.media

import android.app.PictureInPictureParams
import android.app.RemoteAction
import android.content.Context
import android.content.res.Configuration
import android.graphics.Rect
import android.graphics.drawable.Icon
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.os.Build
import android.os.Bundle
import android.view.KeyEvent
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import com.homecore.taskcart.media.data.MediaApiClient
import com.homecore.taskcart.media.data.MediaWsClient
import com.homecore.taskcart.media.player.MediaPlaybackNotifier
import com.homecore.taskcart.media.player.MpvPlayerEngine
import com.homecore.taskcart.media.ui.MediaRootApp
import com.homecore.taskcart.media.ui.MediaScreen
import com.homecore.taskcart.media.ui.MediaUiState
import com.homecore.taskcart.media.ui.MediaViewModel
import kotlinx.coroutines.launch

class MediaActivity : ComponentActivity() {

    private var isInSystemPip by mutableStateOf(false)
    private var mediaNotifier: MediaPlaybackNotifier? = null
    private var videoSourceRect: Rect? = null
    private var lastPipSignature: PipSignature? = null
    private var connectivityManager: ConnectivityManager? = null
    private val networkCallback = object : ConnectivityManager.NetworkCallback() {
        override fun onAvailable(network: Network) {
            mediaViewModel.onNetworkAvailable()
        }
    }

    private data class PipSignature(
        val autoEnter: Boolean,
        val aspectNum: Int,
        val aspectDen: Int,
        val isPlaying: Boolean,
        val title: String,
        val subtitle: String,
        val left: Int,
        val top: Int,
        val right: Int,
        val bottom: Int
    )

    private val mediaViewModel: MediaViewModel by viewModels {
        val provider = MediaRuntime.authProvider ?: object : MediaAuthProvider {
            override suspend fun getCredentials(): MediaAuthCredentials {
                return MediaAuthCredentials(
                    serverUrl = "https://kazooie.tplinkdns.com",
                    token = null
                )
            }
        }
        val api = MediaApiClient(provider)
        val cm = getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
        val ws = MediaWsClient(
            authProvider = provider,
            isNetworkAvailable = {
                val active = cm?.activeNetwork ?: return@MediaWsClient false
                val caps = cm.getNetworkCapabilities(active) ?: return@MediaWsClient false
                caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
            }
        )
        val telemetry = com.homecore.taskcart.media.data.MediaTelemetryClient.create(
            api = api,
            deviceId = ws.deviceId,
            appVersion = "android-taskcart"
        )
        MediaViewModel.Factory(
            api = api,
            wsClient = ws,
            playerEngine = MpvPlayerEngine(),
            telemetry = telemetry
        )
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
        )
        mediaViewModel.initPlayer(applicationContext)
        connectivityManager = getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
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
                    (st.screen == MediaScreen.PLAYER || st.isMiniPlayer || isInSystemPip)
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

                syncPipParams(st)
            }
        }

        setContent {
            MediaRootApp(
                viewModel = mediaViewModel,
                isInSystemPip = isInSystemPip,
                onEnterPip = { enterPipManual() },
                onVideoStageBoundsChanged = { rect ->
                    if (!isInSystemPip && videoSourceRect != rect) {
                        videoSourceRect = Rect(rect)
                        syncPipParams(mediaViewModel.uiState.value)
                    }
                }
            )
        }
    }

    override fun onPictureInPictureModeChanged(
        isInPictureInPictureMode: Boolean,
        newConfig: Configuration
    ) {
        super.onPictureInPictureModeChanged(isInPictureInPictureMode, newConfig)
        isInSystemPip = isInPictureInPictureMode
        if (!isInPictureInPictureMode) {
            if (!lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) {
                mediaViewModel.onSystemPipDismissed()
            } else if (mediaViewModel.uiState.value.isMiniPlayer) {
                mediaViewModel.expandMiniPlayer()
            }
        }
        syncPipParams(mediaViewModel.uiState.value)
    }

    override fun onStart() {
        super.onStart()
        runCatching { connectivityManager?.registerDefaultNetworkCallback(networkCallback) }
    }

    override fun onResume() {
        super.onResume()
        isInSystemPip = isInPictureInPictureMode
        mediaViewModel.onAppForegrounded()
        syncPipParams(mediaViewModel.uiState.value)
    }

    override fun onStop() {
        runCatching { connectivityManager?.unregisterNetworkCallback(networkCallback) }
        mediaViewModel.onAppBackgrounded(inPip = isInPictureInPictureMode)
        super.onStop()
    }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        if (event.keyCode == KeyEvent.KEYCODE_VOLUME_UP || event.keyCode == KeyEvent.KEYCODE_VOLUME_DOWN) {
            val st = mediaViewModel.uiState.value
            val routeToTv = com.homecore.taskcart.media.ui.shouldRouteHardwareVolumeToTv(
                isCastRemoteMode = st.isCastRemoteMode,
                tvOnline = st.tvOnline,
                hasLocalPlayback = !st.playerState.activeUrl.isNullOrBlank()
            )
            if (routeToTv) {
                if (event.action == KeyEvent.ACTION_DOWN) {
                    mediaViewModel.adjustTvVolume(up = event.keyCode == KeyEvent.KEYCODE_VOLUME_UP)
                }
                return true
            }
        }
        return super.dispatchKeyEvent(event)
    }

    override fun onDestroy() {
        mediaNotifier?.release()
        mediaNotifier = null
        super.onDestroy()
    }

    private fun buildPipParams(st: MediaUiState, includeAutoEnter: Boolean): PictureInPictureParams {
        val snap = st.playerState
        val aspect = clampPipAspectRatio(snap.videoWidth, snap.videoHeight)
        val title = st.selectedTitle?.title ?: "HomeCore Media"
        val subtitle = st.selectedEpisode?.let { "T${it.season}:E${it.episode} · ${it.title}" }.orEmpty()

        val builder = PictureInPictureParams.Builder()
            .setAspectRatio(aspect)
            .setAutoEnterEnabled(includeAutoEnter)
            .setSeamlessResizeEnabled(true)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            builder.setTitle(title)
            builder.setSubtitle(subtitle)
        }

        videoSourceRect?.takeIf { !it.isEmpty }?.let { rect ->
            builder.setSourceRectHint(rect)
        }

        val notifier = mediaNotifier
        if (notifier != null) {
            val actions = listOf(
                RemoteAction(
                    Icon.createWithResource(applicationContext, android.R.drawable.ic_media_rew),
                    "Voltar 10s",
                    "Voltar 10 segundos",
                    notifier.rewindPendingIntent()
                ),
                RemoteAction(
                    Icon.createWithResource(
                        applicationContext,
                        if (snap.isPlaying) android.R.drawable.ic_media_pause else android.R.drawable.ic_media_play
                    ),
                    if (snap.isPlaying) "Pausar" else "Play",
                    if (snap.isPlaying) "Pausar reprodução" else "Retomar reprodução",
                    notifier.playPausePendingIntent(snap.isPlaying)
                ),
                RemoteAction(
                    Icon.createWithResource(applicationContext, android.R.drawable.ic_media_ff),
                    "Avançar 10s",
                    "Avançar 10 segundos",
                    notifier.forwardPendingIntent()
                )
            )
            builder.setActions(actions)
        }

        return builder.build()
    }

    private fun syncPipParams(st: MediaUiState) {
        val snap = st.playerState
        val autoEnter = shouldAutoEnterPip(
            screen = st.screen,
            isMiniPlayer = st.isMiniPlayer,
            isCastRemoteMode = st.isCastRemoteMode,
            isPlaying = snap.isPlaying,
            hasActiveUrl = !snap.activeUrl.isNullOrBlank()
        )
        val aspect = clampPipAspectRatio(snap.videoWidth, snap.videoHeight)
        val title = st.selectedTitle?.title ?: "HomeCore Media"
        val subtitle = st.selectedEpisode?.let { "T${it.season}:E${it.episode} · ${it.title}" }.orEmpty()
        val playerOpen = st.screen == MediaScreen.PLAYER || st.isMiniPlayer || isInSystemPip
        if (!playerOpen) {
            videoSourceRect = null
        }
        val rect = videoSourceRect
        val sig = PipSignature(
            autoEnter = autoEnter,
            aspectNum = aspect.numerator,
            aspectDen = aspect.denominator,
            isPlaying = snap.isPlaying,
            title = title,
            subtitle = subtitle,
            left = rect?.left ?: 0,
            top = rect?.top ?: 0,
            right = rect?.right ?: 0,
            bottom = rect?.bottom ?: 0
        )
        if (sig == lastPipSignature) return
        lastPipSignature = sig
        runCatching { setPictureInPictureParams(buildPipParams(st, includeAutoEnter = autoEnter)) }
    }

    private fun enterPipManual() {
        val st = mediaViewModel.uiState.value
        if (st.isCastRemoteMode) return
        val snap = st.playerState
        val playerOpen = st.screen == MediaScreen.PLAYER || st.isMiniPlayer
        if (!playerOpen || snap.activeUrl.isNullOrBlank()) return
        val entered = runCatching {
            enterPictureInPictureMode(buildPipParams(st, includeAutoEnter = true))
        }.getOrDefault(false)
        if (!entered) {
            mediaViewModel.minimizeToMiniPlayer()
        }
    }
}
