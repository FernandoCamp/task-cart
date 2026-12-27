package com.homecore.taskcart

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.Color
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.OnBackPressedCallback
import androidx.activity.SystemBarStyle
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.scale
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import com.homecore.taskcart.assist.AssistJobTracker
import com.homecore.taskcart.assist.SilenceDetector
import com.homecore.taskcart.assist.VoiceCaptureRecorder
import com.homecore.taskcart.data.local.SessionPreferences
import com.homecore.taskcart.data.remote.TaskCartApiClient
import com.homecore.taskcart.data.repository.NetworkTaskCartRepository
import com.homecore.taskcart.ui.TaskCartViewModel
import com.homecore.taskcart.ui.theme.TaskCartTheme
import kotlinx.coroutines.delay

private const val OVERLAY_ANIMATION_MS = 150
private const val RESULT_VISIBLE_MS = 1_600L
private const val SUBMIT_TIMEOUT_MS = 35_000L

private enum class QuickCapturePhase { LISTENING, SUBMITTED, FINISHING }

/**
 * Popup de microfone rápido (mesmo visual do botão de voz do app), que aparece sobre a tela
 * de bloqueio. Pode ser atribuído ao atalho "Pressionar 2x a tecla lateral" da Samsung
 * (Configurações > Recursos avançados > Tecla lateral).
 *
 * Encerra sozinho após ~1,5 s de silêncio; o botão central do microfone envia e o botão à
 * esquerda cancela.
 */
class VoiceQuickCaptureActivity : ComponentActivity() {

    private val viewModel: TaskCartViewModel by viewModels {
        val appContext = applicationContext
        val repository = NetworkTaskCartRepository(
            api = TaskCartApiClient(),
            prefs = SessionPreferences(appContext)
        )
        object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T {
                return TaskCartViewModel(
                    repository = repository,
                    enablePolling = false,
                    autoRedirectSso = false,
                    onVoiceJobAccepted = { jobId -> AssistJobTracker.enqueueJobWatcher(appContext, jobId) }
                ) as T
            }
        }
    }

    private val recorder by lazy { VoiceCaptureRecorder(applicationContext) }
    private val detector = SilenceDetector()

    private var phase by mutableStateOf(QuickCapturePhase.LISTENING)
    private var level by mutableFloatStateOf(0f)
    private var elapsedMs by mutableLongStateOf(0L)
    private var started = false
    private var userCancelled = false
    private var resultMessage by mutableStateOf<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        configureLockScreenVisibility()
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT)
        )

        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() = cancelCapture()
        })

        setContent {
            val uiState by viewModel.uiState.collectAsState()
            val permissionLauncher = rememberLauncherForActivityResult(
                ActivityResultContracts.RequestPermission()
            ) { granted ->
                if (granted) startListening() else finishWithMessage("Permissão de microfone negada.")
            }

            LaunchedEffect(Unit) {
                if (hasMicPermission()) startListening()
                else permissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
            }

            // Cronômetro enquanto ouve.
            LaunchedEffect(phase) {
                if (phase != QuickCapturePhase.LISTENING) return@LaunchedEffect
                val startedAt = System.currentTimeMillis()
                while (true) {
                    elapsedMs = System.currentTimeMillis() - startedAt
                    delay(200)
                }
            }

            // Acompanha o envio: espera o processamento e mostra o resultado antes de fechar.
            var sawProcessing by remember { mutableStateOf(false) }
            LaunchedEffect(uiState.isProcessingVoice) {
                if (uiState.isProcessingVoice) sawProcessing = true
            }
            LaunchedEffect(phase, uiState.isProcessingVoice, uiState.snackbarMessage, sawProcessing) {
                if (phase != QuickCapturePhase.SUBMITTED) return@LaunchedEffect
                val message = uiState.snackbarMessage
                if (!uiState.isProcessingVoice && (sawProcessing || message != null)) {
                    finishWithMessage(message ?: "Comando enviado.")
                }
            }
            LaunchedEffect(phase) {
                if (phase != QuickCapturePhase.SUBMITTED) return@LaunchedEffect
                delay(SUBMIT_TIMEOUT_MS)
                finishWithMessage("Tempo esgotado ao processar o áudio.")
            }
            LaunchedEffect(phase, resultMessage) {
                if (phase == QuickCapturePhase.FINISHING) {
                    delay(RESULT_VISIBLE_MS)
                    finish()
                }
            }

            TaskCartTheme(themeConfig = uiState.themeConfig) {
                QuickCaptureOverlay(
                    phase = phase,
                    level = level,
                    elapsedMs = elapsedMs,
                    statusText = when (phase) {
                        QuickCapturePhase.LISTENING -> if (detector.hasSpeech) "Ouvindo…" else "Pode falar…"
                        QuickCapturePhase.SUBMITTED -> uiState.voiceStatusLabel ?: "Processando…"
                        QuickCapturePhase.FINISHING -> resultMessage.orEmpty()
                    },
                    onSend = ::sendCapture,
                    onCancel = ::cancelCapture
                )
            }
        }
    }

    private fun configureLockScreenVisibility() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            setShowWhenLocked(true)
            setTurnScreenOn(true)
        } else {
            @Suppress("DEPRECATION")
            window.addFlags(
                WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or
                    WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON
            )
        }
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
    }

    private fun hasMicPermission(): Boolean =
        ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) ==
            PackageManager.PERMISSION_GRANTED

    private fun startListening() {
        if (started) return
        started = true
        recorder.start(
            onLevel = { value ->
                runOnUiThread {
                    level = value
                    if (phase == QuickCapturePhase.LISTENING) {
                        when (detector.onLevel(value, System.currentTimeMillis())) {
                            SilenceDetector.Decision.STOP_SPEECH_ENDED,
                            SilenceDetector.Decision.STOP_MAX_DURATION -> recorder.stop()
                            SilenceDetector.Decision.CANCEL_NO_SPEECH -> recorder.cancel()
                            SilenceDetector.Decision.CONTINUE -> Unit
                        }
                    }
                }
            },
            onFinished = { result ->
                runOnUiThread {
                    when {
                        isFinishing || phase != QuickCapturePhase.LISTENING -> result?.file?.delete()
                        result != null -> {
                            phase = QuickCapturePhase.SUBMITTED
                            viewModel.submitVoiceCapture(result.file)
                        }
                        userCancelled -> finish()
                        else -> finishWithMessage("Não ouvi nada. Tente novamente.")
                    }
                }
            }
        )
    }

    private fun sendCapture() {
        if (phase == QuickCapturePhase.LISTENING) recorder.stop()
    }

    private fun cancelCapture() {
        when (phase) {
            QuickCapturePhase.LISTENING -> {
                userCancelled = true
                recorder.cancel()
                // Se a gravação nem chegou a iniciar, fecha imediatamente.
                if (!started) finish()
            }
            else -> finish()
        }
    }

    private fun finishWithMessage(message: String) {
        if (phase == QuickCapturePhase.FINISHING) return
        resultMessage = message
        phase = QuickCapturePhase.FINISHING
    }

    override fun onStop() {
        super.onStop()
        // Se o usuário sair do popup (ex.: bloqueou a tela / foi para outro app), descarta.
        if (!isChangingConfigurations && phase == QuickCapturePhase.LISTENING) {
            userCancelled = true
            recorder.cancel()
        }
    }

    override fun onDestroy() {
        if (isFinishing) recorder.cancel()
        super.onDestroy()
    }
}

@Composable
private fun QuickCaptureOverlay(
    phase: QuickCapturePhase,
    level: Float,
    elapsedMs: Long,
    statusText: String,
    onSend: () -> Unit,
    onCancel: () -> Unit
) {
    val pulse by animateFloatAsState(
        targetValue = 1f + level.coerceIn(0f, 1f) * 0.35f,
        animationSpec = tween(OVERLAY_ANIMATION_MS),
        label = "quickCaptureMicPulse"
    )
    val listening = phase == QuickCapturePhase.LISTENING

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color_Scrim)
    ) {
        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 24.dp, vertical = 32.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(24.dp)
        ) {
            Surface(
                shape = MaterialTheme.shapes.extraLarge,
                color = MaterialTheme.colorScheme.surfaceContainerHighest,
                contentColor = MaterialTheme.colorScheme.onSurface,
                shadowElevation = 4.dp
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    when (phase) {
                        QuickCapturePhase.LISTENING -> {
                            Box(
                                modifier = Modifier
                                    .size(8.dp)
                                    .background(MaterialTheme.colorScheme.error, CircleShape)
                            )
                            val seconds = elapsedMs / 1000
                            Text(
                                text = "%s · %d:%02d".format(statusText, seconds / 60, seconds % 60),
                                style = MaterialTheme.typography.labelLarge
                            )
                        }
                        QuickCapturePhase.SUBMITTED -> {
                            CircularProgressIndicator(
                                modifier = Modifier.size(14.dp),
                                strokeWidth = 2.dp,
                                color = MaterialTheme.colorScheme.primary
                            )
                            Text(
                                text = statusText,
                                style = MaterialTheme.typography.labelLarge,
                                maxLines = 2
                            )
                        }
                        QuickCapturePhase.FINISHING -> Text(
                            text = statusText,
                            style = MaterialTheme.typography.labelLarge,
                            textAlign = TextAlign.Center,
                            maxLines = 3
                        )
                    }
                }
            }

            if (phase != QuickCapturePhase.FINISHING) {
                // Microfone (enviar) no centro; cancelar à esquerda dele.
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center
                ) {
                    FilledTonalIconButton(
                        onClick = onCancel,
                        modifier = Modifier.size(56.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Close,
                            contentDescription = "Cancelar"
                        )
                    }
                    Spacer(Modifier.width(40.dp))
                    FilledIconButton(
                        onClick = onSend,
                        enabled = listening,
                        modifier = Modifier
                            .size(72.dp)
                            .scale(if (listening) pulse else 1f),
                        colors = IconButtonDefaults.filledIconButtonColors(
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = MaterialTheme.colorScheme.onPrimary,
                            disabledContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                            disabledContentColor = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Mic,
                            contentDescription = "Enviar",
                            modifier = Modifier.size(32.dp)
                        )
                    }
                    // Espaçador simétrico (cancelar + gap) para manter o microfone centralizado.
                    Spacer(Modifier.width(56.dp + 40.dp))
                }
            }
        }
    }
}

private val Color_Scrim = androidx.compose.ui.graphics.Color(0x99000000)
