package com.homecore.taskcart

import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewmodel.compose.viewModel
import com.homecore.taskcart.data.local.SessionPreferences
import com.homecore.taskcart.data.remote.TaskCartApiClient
import com.homecore.taskcart.data.repository.NetworkTaskCartRepository
import com.homecore.taskcart.notifications.ReminderChannels
import com.homecore.taskcart.notifications.WorkManagerReminderScheduler
import com.homecore.taskcart.ui.TaskCartApp
import com.homecore.taskcart.ui.TaskCartViewModel
import com.homecore.taskcart.ui.theme.TaskCartTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT)
        )
        ReminderChannels.ensureCreated(applicationContext)

        val repository = NetworkTaskCartRepository(
            api = TaskCartApiClient(),
            prefs = SessionPreferences(applicationContext)
        )
        val scheduler = WorkManagerReminderScheduler(applicationContext)

        setContent {
            val taskCartViewModel: TaskCartViewModel = viewModel(
                factory = object : ViewModelProvider.Factory {
                    @Suppress("UNCHECKED_CAST")
                    override fun <T : ViewModel> create(modelClass: Class<T>): T {
                        return TaskCartViewModel(
                            repository = repository,
                            reminderScheduler = scheduler
                        ) as T
                    }
                }
            )
            TaskCartTheme {
                TaskCartApp(viewModel = taskCartViewModel)
            }
        }
    }
}
