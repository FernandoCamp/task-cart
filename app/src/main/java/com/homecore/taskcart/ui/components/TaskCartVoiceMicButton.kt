package com.homecore.taskcart.ui.components

import android.Manifest
import android.content.pm.PackageManager
import android.view.HapticFeedbackConstants
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.scale
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.homecore.taskcart.assist.VoiceCaptureRecorder
import com.homecore.taskcart.assist.VoiceCaptureResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private const val MIC_ANIMATION_MS = 150
private const val MIN_HOLD_MS = 400L

/**
 * Microfone flutuante "segurar para falar" no meio inferior da tela (na mesma linha do FAB +):
 * ao pressionar começa a ouvir (grava WAV 16 kHz mono), ao soltar entrega o áudio em [onCaptured].
 * O balão de status é posicionado de forma independente para o botão nunca se mover sob o dedo.
 */
@Composable
fun TaskCartVoiceMicButton(
    visible: Boolean,
    onCaptured: (VoiceCaptureResult) -> Unit,
    onMessage: (String) -> Unit,
    modifier: Modifier = Modifier,
    bottomPadding: Dp = 16.dp,
    isProcessing: Boolean = false,
    processingLabel: String? = null
) {
    val context = LocalContext.current
    val view = LocalView.current
    val scope = rememberCoroutineScope()
    val recorder = remember { VoiceCaptureRecorder(context.applicationContext) }
    val currentOnCaptured by rememberUpdatedState(onCaptured)
    val currentOnMessage by rememberUpdatedState(onMessage)
    val currentIsProcessing by rememberUpdatedState(isProcessing)

    var isListening by remember { mutableStateOf(false) }
    var level by remember { mutableFloatStateOf(0f) }
    var elapsedMs by remember { mutableLongStateOf(0L) }

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        currentOnMessage(
            if (granted) "Microfone liberado. Segure o botão para falar."
            else "Permissão de microfone negada."
        )
    }

    DisposableEffect(recorder) {
        onDispose { recorder.cancel() }
    }

    LaunchedEffect(visible) {
        if (!visible && isListening) {
            recorder.cancel()
            isListening = false
        }
    }

    LaunchedEffect(isListening) {
        if (!isListening) {
            elapsedMs = 0L
            return@LaunchedEffect
        }
        val startedAt = System.currentTimeMillis()
        while (true) {
            elapsedMs = System.currentTimeMillis() - startedAt
            delay(200)
        }
    }

    val containerColor by animateColorAsState(
        targetValue = if (isListening) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.secondaryContainer,
        animationSpec = tween(MIC_ANIMATION_MS),
        label = "micContainer"
    )
    val contentColor by animateColorAsState(
        targetValue = if (isListening) MaterialTheme.colorScheme.onError else MaterialTheme.colorScheme.onSecondaryContainer,
        animationSpec = tween(MIC_ANIMATION_MS),
        label = "micContent"
    )
    val micScale by animateFloatAsState(
        targetValue = if (isListening) 1.12f + level * 0.35f else 1f,
        animationSpec = tween(100),
        label = "micScale"
    )

    Box(modifier = modifier.fillMaxSize()) {
        AnimatedVisibility(
            visible = visible && (isListening || isProcessing),
            enter = fadeIn(tween(MIC_ANIMATION_MS)),
            exit = fadeOut(tween(MIC_ANIMATION_MS)),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(start = 16.dp, end = 16.dp, bottom = bottomPadding + 68.dp)
        ) {
            ListeningPill(
                elapsedMs = elapsedMs,
                isProcessing = isProcessing && !isListening,
                processingLabel = processingLabel
            )
        }

        AnimatedVisibility(
            visible = visible,
            enter = fadeIn(tween(MIC_ANIMATION_MS)),
            exit = fadeOut(tween(MIC_ANIMATION_MS)),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = bottomPadding)
        ) {
            Surface(
                shape = CircleShape,
                color = containerColor,
                contentColor = contentColor,
                shadowElevation = 6.dp,
                modifier = Modifier
                    .size(56.dp)
                    .scale(micScale)
                    .semantics { contentDescription = "Segure para falar" }
                    .pointerInput(recorder) {
                        awaitEachGesture {
                            val down = awaitFirstDown(requireUnconsumed = false)
                            if (currentIsProcessing) return@awaitEachGesture

                            val granted = ContextCompat.checkSelfPermission(
                                context, Manifest.permission.RECORD_AUDIO
                            ) == PackageManager.PERMISSION_GRANTED
                            if (!granted) {
                                permissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                                return@awaitEachGesture
                            }

                            down.consume()
                            val pressedAt = System.currentTimeMillis()
                            view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                            isListening = true
                            recorder.start(
                                onLevel = { level = it },
                                onFinished = { result ->
                                    scope.launch(Dispatchers.Main) {
                                        isListening = false
                                        if (result != null) currentOnCaptured(result)
                                    }
                                }
                            )

                            val pointerId = down.id
                            while (true) {
                                val event = awaitPointerEvent()
                                val change = event.changes.firstOrNull { it.id == pointerId }
                                if (change == null || !change.pressed) {
                                    change?.consume()
                                    break
                                }
                                change.consume()
                            }

                            val heldMs = System.currentTimeMillis() - pressedAt
                            if (heldMs < MIN_HOLD_MS) {
                                recorder.cancel()
                                currentOnMessage("Segure o botão para falar.")
                            } else {
                                recorder.stop()
                            }
                        }
                    }
            ) {
                Box(contentAlignment = Alignment.Center) {
                    if (isProcessing && !isListening) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(22.dp),
                            strokeWidth = 2.5.dp,
                            color = contentColor
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Filled.Mic,
                            contentDescription = null,
                            modifier = Modifier.size(24.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ListeningPill(
    elapsedMs: Long,
    isProcessing: Boolean,
    processingLabel: String?,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = CircleShape,
        color = MaterialTheme.colorScheme.surfaceContainerHighest,
        contentColor = MaterialTheme.colorScheme.onSurface,
        shadowElevation = 4.dp,
        modifier = modifier
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (isProcessing) {
                CircularProgressIndicator(
                    modifier = Modifier.size(12.dp),
                    strokeWidth = 2.dp,
                    color = MaterialTheme.colorScheme.primary
                )
                Text(
                    text = processingLabel ?: "Processando…",
                    style = MaterialTheme.typography.labelLarge,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            } else {
                Box(
                    modifier = Modifier
                        .size(8.dp)
                        .background(MaterialTheme.colorScheme.error, CircleShape)
                )
                val seconds = elapsedMs / 1000
                Text(
                    text = "Ouvindo… %d:%02d · solte para enviar".format(seconds / 60, seconds % 60),
                    style = MaterialTheme.typography.labelLarge,
                    maxLines = 1,
                    softWrap = false
                )
            }
        }
    }
}
