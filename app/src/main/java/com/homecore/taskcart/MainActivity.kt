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
import androidx.lifecycle.lifecycleScope
import com.homecore.taskcart.assist.AssistFlowRouter
import com.homecore.taskcart.assist.AssistJobTracker
import com.homecore.taskcart.assist.LocalModelManager
import com.homecore.taskcart.data.local.SessionPreferences
import com.homecore.taskcart.data.remote.PkceAuth
import com.homecore.taskcart.data.remote.TaskCartApiClient
import com.homecore.taskcart.data.repository.NetworkTaskCartRepository
import com.homecore.taskcart.notifications.ReminderChannels
import com.homecore.taskcart.notifications.WorkManagerReminderScheduler
import com.homecore.taskcart.ui.TaskCartApp
import com.homecore.taskcart.ui.TaskCartViewModel
import com.homecore.taskcart.ui.theme.TaskCartTheme
import com.homecore.taskcart.ui.theme.resolveIsDarkTheme
import com.homecore.taskcart.update.UpdateCheckResult
import com.homecore.taskcart.update.UpdateInstallFailureDialog
import com.homecore.taskcart.update.UpdateManager
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {

    private var launchedBrowserAuth = false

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
                    reminderScheduler = scheduler,
                    onVoiceJobAccepted = { jobId -> AssistJobTracker.enqueueJobWatcher(appContext, jobId) },
                    onVoiceJobDelivered = { jobId -> AssistJobTracker.cancelJobWatcher(appContext, jobId) }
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
        UpdateManager.schedulePeriodicCheck(applicationContext)
        LocalModelManager.refreshState(applicationContext)
        if (LocalModelManager.getInstalledModelFile(applicationContext) == null) {
            LocalModelManager.enqueueAutoDownload(applicationContext, forceNow = false)
        }
        taskCartViewModel.handleAuthCallback(intent?.dataString)
        dispatchAssistIntent(intent)
        handleUpdateIntent(intent)
        checkForAppUpdateInForeground()

        setContent {
            val uiState by taskCartViewModel.uiState.collectAsState()
            val installFailure by UpdateManager.installFailure.collectAsState()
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
                installFailure?.let { failure ->
                    UpdateInstallFailureDialog(
                        failure = failure,
                        onOpenSecurity = {
                            UpdateManager.openSecuritySettings(this@MainActivity)
                        },
                        onRetry = {
                            UpdateManager.retryFailedInstall(this@MainActivity)
                        },
                        onDismiss = {
                            UpdateManager.dismissInstallFailure()
                        }
                    )
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        if (PkceAuth.parseCallbackUri(intent.dataString) != null) {
            launchedBrowserAuth = false
        }
        taskCartViewModel.handleAuthCallback(intent.dataString)
        dispatchAssistIntent(intent)
        handleUpdateIntent(intent)
    }

    override fun onStart() {
        super.onStart()
        UpdateManager.setForeground(true)
    }

    override fun onStop() {
        UpdateManager.setForeground(false)
        super.onStop()
    }

    private fun checkForAppUpdateInForeground() {
        lifecycleScope.launch {
            val result = UpdateManager.checkAndDownload(
                context = applicationContext,
                isBackground = false
            )
            if (result is UpdateCheckResult.ReadyToInstall && UpdateManager.isInForeground()) {
                UpdateManager.promptInstallIfAllowed(
                    activity = this@MainActivity,
                    update = result.update,
                    forceFromNotification = false
                )
            }
        }
    }

    private fun handleUpdateIntent(intent: Intent?) {
        if (intent == null) return
        val fromUpdateNotification = intent.getBooleanExtra(UpdateManager.EXTRA_INSTALL_READY_UPDATE, false)
        if (!fromUpdateNotification) return
        intent.removeExtra(UpdateManager.EXTRA_INSTALL_READY_UPDATE)
        lifecycleScope.launch {
            val ready = UpdateManager.getValidReadyUpdate(applicationContext) ?: return@launch
            UpdateManager.promptInstallIfAllowed(
                activity = this@MainActivity,
                update = ready,
                forceFromNotification = true
            )
        }
    }

    private fun dispatchAssistIntent(intent: Intent?) {
        if (intent == null) return
        val action = intent.getStringExtra(AssistFlowRouter.EXTRA_ASSIST_ACTION)
        if (action == AssistFlowRouter.ACTION_OPEN_REIMBURSEMENT) {
            val evidence = intent.getStringExtra(AssistFlowRouter.EXTRA_ASSIST_EVIDENCE).orEmpty()
            val missing = intent.getStringArrayListExtra(AssistFlowRouter.EXTRA_ASSIST_MISSING_FIELDS)
                ?.toList()
                .orEmpty()
            taskCartViewModel.openAssistReimbursement(evidence, missing)
            intent.removeExtra(AssistFlowRouter.EXTRA_ASSIST_ACTION)
        }
    }

    override fun onResume() {
        super.onResume()
        if (launchedBrowserAuth && PkceAuth.parseCallbackUri(intent?.dataString) == null) {
            launchedBrowserAuth = false
            taskCartViewModel.onBrowserAuthCancelledByUser()
        }
        lifecycleScope.launch {
            UpdateManager.onActivityResumed(this@MainActivity)
        }
    }

    private fun openBrowserSso(url: String) {
        launchedBrowserAuth = true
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
