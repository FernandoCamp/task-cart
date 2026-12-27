package com.homecore.tv

import android.content.Context
import android.content.Intent
import android.net.ConnectivityManager
import android.net.Network
import android.os.Bundle
import android.view.KeyEvent
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.launch

class TvMainActivity : ComponentActivity() {

    private lateinit var prefs: TvPreferences
    private var connectivityManager: ConnectivityManager? = null
    private var lastConsumedDownKeyCode: Int = KeyEvent.KEYCODE_UNKNOWN

    private val networkCallback = object : ConnectivityManager.NetworkCallback() {
        override fun onAvailable(network: Network) {
            tvViewModel.onNetworkAvailable()
        }
    }

    private val tvViewModel: TvViewModel by viewModels {
        TvViewModel.Factory(applicationContext, prefs)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        prefs = TvPreferences(applicationContext)
        prefs.applyProvisioningExtras(intent)
        connectivityManager = getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager

        lifecycleScope.launch {
            tvViewModel.uiState.collect { st ->
                val keepAwake = st.screen == TvScreen.PLAYER && st.playerState.isPlaying
                if (keepAwake) {
                    window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                } else {
                    window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                }
            }
        }

        setContent {
            TvTheme {
                val state by tvViewModel.uiState.collectAsState()
                TvRootShell(state = state, viewModel = tvViewModel)
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        if (prefs.applyProvisioningExtras(intent)) {
            tvViewModel.onProvisioningExtrasApplied()
        }
    }

    override fun onStart() {
        super.onStart()
        runCatching { connectivityManager?.registerDefaultNetworkCallback(networkCallback) }
        tvViewModel.onAppForegrounded()
    }

    override fun onStop() {
        runCatching { connectivityManager?.unregisterNetworkCallback(networkCallback) }
        tvViewModel.onAppBackgrounded()
        super.onStop()
    }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        val state = tvViewModel.uiState.value
        if (state.screen != TvScreen.PLAYER) {
            if (event.action == KeyEvent.ACTION_DOWN &&
                event.keyCode == KeyEvent.KEYCODE_BACK &&
                state.screen == TvScreen.DETAIL
            ) {
                if (state.showSourcesDialog) {
                    tvViewModel.closeSourcesPicker()
                } else {
                    tvViewModel.navigateBackFromDetail()
                }
                return true
            }
            return super.dispatchKeyEvent(event)
        }

        if (event.action == KeyEvent.ACTION_UP && event.keyCode == lastConsumedDownKeyCode) {
            lastConsumedDownKeyCode = KeyEvent.KEYCODE_UNKNOWN
            return true
        }

        if (event.action == KeyEvent.ACTION_DOWN) {
            val handled = handlePlayerKeyDown(event.keyCode, state)
            if (handled) {
                lastConsumedDownKeyCode = event.keyCode
                return true
            }
        }
        return super.dispatchKeyEvent(event)
    }

    private fun handlePlayerKeyDown(keyCode: Int, state: TvUiState): Boolean {
        return when (keyCode) {
            KeyEvent.KEYCODE_BACK -> {
                when {
                    state.playerDrawer != TvPlayerDrawer.NONE -> tvViewModel.closePlayerDrawer()
                    state.hudVisible -> tvViewModel.setHudVisible(false)
                    else -> tvViewModel.exitPlayer()
                }
                true
            }
            KeyEvent.KEYCODE_CAPTIONS -> {
                if (state.playerDrawer == TvPlayerDrawer.SUBTITLES) {
                    tvViewModel.closePlayerDrawer()
                } else {
                    tvViewModel.openPlayerDrawer(TvPlayerDrawer.SUBTITLES)
                }
                true
            }
            KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE -> {
                tvViewModel.togglePlayPause()
                true
            }
            KeyEvent.KEYCODE_MEDIA_PLAY -> {
                tvViewModel.playerEngine.play()
                tvViewModel.touchHud()
                true
            }
            KeyEvent.KEYCODE_MEDIA_PAUSE -> {
                tvViewModel.playerEngine.pause()
                tvViewModel.touchHud()
                true
            }
            KeyEvent.KEYCODE_MEDIA_STOP -> {
                tvViewModel.exitPlayer()
                true
            }
            KeyEvent.KEYCODE_MEDIA_NEXT -> {
                tvViewModel.playNextEpisode()
                true
            }
            KeyEvent.KEYCODE_MEDIA_REWIND -> {
                tvViewModel.seekBy(-10_000L)
                true
            }
            KeyEvent.KEYCODE_MEDIA_FAST_FORWARD -> {
                tvViewModel.seekBy(10_000L)
                true
            }
            else -> {
                if (state.playerDrawer != TvPlayerDrawer.NONE) {
                    tvViewModel.touchHud()
                    false
                } else if (!state.hudVisible) {
                    when (keyCode) {
                        KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER -> {
                            tvViewModel.togglePlayPause()
                            true
                        }
                        KeyEvent.KEYCODE_DPAD_LEFT -> {
                            tvViewModel.seekBy(-10_000L)
                            true
                        }
                        KeyEvent.KEYCODE_DPAD_RIGHT -> {
                            tvViewModel.seekBy(10_000L)
                            true
                        }
                        KeyEvent.KEYCODE_DPAD_UP, KeyEvent.KEYCODE_DPAD_DOWN -> {
                            tvViewModel.touchHud()
                            true
                        }
                        else -> false
                    }
                } else {
                    tvViewModel.touchHud()
                    false
                }
            }
        }
    }
}
