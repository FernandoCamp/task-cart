package com.homecore.taskcart

import android.content.Intent
import android.graphics.Color
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.browser.customtabs.CustomTabsIntent
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import com.homecore.taskcart.data.local.SessionPreferences
import com.homecore.taskcart.data.remote.TaskCartApiClient
import com.homecore.taskcart.data.repository.NetworkTaskCartRepository
import com.homecore.taskcart.notifications.ReminderChannels
import com.homecore.taskcart.notifications.WorkManagerReminderScheduler
import com.homecore.taskcart.ui.TaskCartApp
import com.homecore.taskcart.ui.TaskCartViewModel
import com.homecore.taskcart.ui.theme.TaskCartTheme
import com.homecore.taskcart.ui.theme.resolveIsDarkTheme

class MainActivity : ComponentActivity() {

    private val taskCartViewModel: TaskCartViewModel by viewModels {
        val appContext = applicationContext
        val repository = NetworkTaskCartRepository(
            api = TaskCartApiClient(),
            prefs = SessionPreferences(appContext)
        )
        val scheduler = WorkManagerReminderScheduler(appContext)
        object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T {
                return TaskCartViewModel(
                    repository = repository,
                    reminderScheduler = scheduler
                ) as T
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT)
        )
        ReminderChannels.ensureCreated(applicationContext)
        taskCartViewModel.handleAuthCallback(intent?.dataString)

        setContent {
            val uiState by taskCartViewModel.uiState.collectAsState()
            val isDark = resolveIsDarkTheme(uiState.themeConfig.mode)
            SideEffect {
                val barStyle = if (isDark) {
                    SystemBarStyle.dark(Color.TRANSPARENT)
                } else {
                    SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
                }
                enableEdgeToEdge(
                    statusBarStyle = barStyle,
                    navigationBarStyle = barStyle
                )
            }
            LaunchedEffect(uiState.pendingBrowserAuthUrl) {
                val url = uiState.pendingBrowserAuthUrl ?: return@LaunchedEffect
                taskCartViewModel.consumeBrowserAuthUrl()
                openBrowserSso(url)
            }
            TaskCartTheme(themeConfig = uiState.themeConfig) {
                TaskCartApp(viewModel = taskCartViewModel)
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        taskCartViewModel.handleAuthCallback(intent.dataString)
    }

    private fun openBrowserSso(url: String) {
        val uri = Uri.parse(url)
        val launched = runCatching {
            val customTabsIntent = CustomTabsIntent.Builder()
                .setShowTitle(true)
                .build()
            customTabsIntent.launchUrl(this, uri)
        }.isSuccess

        if (!launched) {
            runCatching {
                startActivity(Intent(Intent.ACTION_VIEW, uri))
            }
        }
    }
}
