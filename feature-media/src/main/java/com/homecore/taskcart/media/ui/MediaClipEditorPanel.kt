package com.homecore.taskcart.media.ui

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.CenterFocusStrong
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCut
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material.icons.filled.SaveAlt
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Subtitles
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalViewConfiguration
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.homecore.taskcart.media.clip.ClipEndpoint
import com.homecore.taskcart.media.clip.ClipExportStage
import com.homecore.taskcart.media.clip.ClipExportState
import com.homecore.taskcart.media.clip.ClipSelection
import com.homecore.taskcart.media.clip.ClipStorageHelper
import com.homecore.taskcart.media.clip.ZOOM_PRESETS_MS
import com.homecore.taskcart.media.clip.centerZoomWindowAt
import com.homecore.taskcart.media.clip.centerZoomWindowOnSelection
import com.homecore.taskcart.media.clip.changeZoomWindow
import com.homecore.taskcart.media.clip.computeEdgeAutoPanDeltaMs
import com.homecore.taskcart.media.clip.computeRulerTicks
import com.homecore.taskcart.media.clip.formatClipDuration
import com.homecore.taskcart.media.clip.formatClipTimestamp
import com.homecore.taskcart.media.clip.nudgeActiveEndpoint
import com.homecore.taskcart.media.clip.panZoomWindow
import com.homecore.taskcart.media.clip.parseClipTimestamp
import com.homecore.taskcart.media.clip.snapEndpointToPosition
import com.homecore.taskcart.media.clip.updateClipEnd
import com.homecore.taskcart.media.clip.updateClipStart
import com.homecore.taskcart.media.download.MediaDownloadService
import kotlinx.coroutines.delay
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Multi-scale precision clip editor anchored directly beneath the live 16:9 video stage.
 * Designed for long movies (2h-4h+): combines a full-movie minimap, zoomable ruler
 * (15s / 1m / 3m / 10m) with edge auto-pan handles, fine-nudge step buttons, and manual
 * HH:MM:SS entry.
 */
@Composable
fun MediaClipEditorPanel(
    selection: ClipSelection,
    playheadMs: Long,
    exportState: ClipExportState,
    isCastRemoteMode: Boolean,
    isLoopPreviewing: Boolean,
    hasSubtitleOption: Boolean,
    subtitleLabel: String?,
    burnSubtitles: Boolean,
    onSelectionChange: (ClipSelection, Long?) -> Unit,
    onToggleLoopPreview: () -> Unit,
    onToggleBurnSubtitles: (Boolean) -> Unit,
    onExport: () -> Unit,
    onCancelExport: () -> Unit,
    onResetExport: () -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    var editingEndpoint by remember { mutableStateOf<ClipEndpoint?>(null) }

    val notifPermLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { _ ->
        onExport()
    }
    val triggerExportWithNotifPermission: () -> Unit = {
        val hasPerm = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.POST_NOTIFICATIONS
        ) == PackageManager.PERMISSION_GRANTED
        if (hasPerm) {
            onExport()
        } else {
            notifPermLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    val durationBadgeColor = if (selection.durationMs > 120_000L) {
        MediaTokens.Warning
    } else {
        MediaTokens.AccentTint
    }
    val durationBadgeBg = if (selection.durationMs > 120_000L) {
        Color(0x28FBBF24)
    } else {
        MediaTokens.AccentSoft
    }
    val durationBadgeBorder = if (selection.durationMs > 120_000L) {
        Color(0x66FBBF24)
    } else {
        Color(0x666366F1)
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MediaTokens.BgObsidian)
            .verticalScroll(rememberScrollState())
            .navigationBarsPadding()
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Header
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(32.dp)
                        .clip(CircleShape)
                        .background(MediaTokens.AccentSoft),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        Icons.Default.ContentCut,
                        contentDescription = null,
                        tint = MediaTokens.AccentTint,
                        modifier = Modifier.size(17.dp)
                    )
                }
                Text(
                    text = "Salvar trecho",
                    style = MaterialTheme.typography.titleLarge,
                    color = Color.White
                )
                MetaBadgePill(
                    text = formatClipDuration(selection.durationMs),
                    containerColor = durationBadgeBg,
                    borderColor = durationBadgeBorder,
                    textColor = durationBadgeColor
                )
            }
            IconButton(
                onClick = onClose,
                modifier = Modifier.size(36.dp)
            ) {
                Icon(Icons.Default.Close, contentDescription = "Fechar editor", tint = MediaTokens.TextMuted)
            }
        }

        if (isCastRemoteMode) {
            Surface(
                color = MediaTokens.SurfaceLow,
                shape = RoundedCornerShape(10.dp),
                border = BorderStroke(1.dp, Color(0x446366F1)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = "Recortando no servidor sem interromper a TV",
                    style = MaterialTheme.typography.bodySmall,
                    color = MediaTokens.AccentTint,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
                )
            }
        }

        // Layer 1: Full-movie Overview Minimap
        MovieOverviewMinimap(
            selection = selection,
            playheadMs = playheadMs,
            onJumpCenter = { centerMs ->
                onSelectionChange(centerZoomWindowAt(selection, centerMs), null)
            }
        )

        // Layer 2: Multi-scale Zoomable Ruler with Auto-Pan Handles
        ZoomedPrecisionTimeline(
            selection = selection,
            playheadMs = playheadMs,
            enabled = !exportState.isBusy,
            onSelectionChange = onSelectionChange,
            onSeekTap = { targetMs ->
                onSelectionChange(selection, targetMs)
            }
        )

        // Layer 3: Start / End Endpoint Cards
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            EndpointCard(
                label = "INÍCIO",
                timeMs = selection.startMs,
                isActive = selection.activeEndpoint == ClipEndpoint.START,
                enabled = !exportState.isBusy,
                onSelect = {
                    val focused = centerZoomWindowAt(
                        selection.copy(activeEndpoint = ClipEndpoint.START),
                        selection.startMs
                    )
                    onSelectionChange(
                        if (selection.startMs in selection.windowStartMs..selection.windowEndMs) {
                            selection.copy(activeEndpoint = ClipEndpoint.START)
                        } else {
                            focused
                        },
                        selection.startMs
                    )
                },
                onEditManual = { editingEndpoint = ClipEndpoint.START },
                onUseCurrent = {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    val updated = snapEndpointToPosition(selection, ClipEndpoint.START, playheadMs)
                    onSelectionChange(updated, playheadMs)
                },
                modifier = Modifier.weight(1f)
            )
            EndpointCard(
                label = "FIM",
                timeMs = selection.endMs,
                isActive = selection.activeEndpoint == ClipEndpoint.END,
                enabled = !exportState.isBusy,
                onSelect = {
                    val focused = centerZoomWindowAt(
                        selection.copy(activeEndpoint = ClipEndpoint.END),
                        selection.endMs
                    )
                    onSelectionChange(
                        if (selection.endMs in selection.windowStartMs..selection.windowEndMs) {
                            selection.copy(activeEndpoint = ClipEndpoint.END)
                        } else {
                            focused
                        },
                        selection.endMs
                    )
                },
                onEditManual = { editingEndpoint = ClipEndpoint.END },
                onUseCurrent = {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    val updated = snapEndpointToPosition(selection, ClipEndpoint.END, playheadMs)
                    onSelectionChange(updated, playheadMs)
                },
                modifier = Modifier.weight(1f)
            )
        }

        // Layer 3b: Fine-nudge Step Bar for Active Endpoint
        Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
            val activeLabel = if (selection.activeEndpoint == ClipEndpoint.START) "Início" else "Fim"
            Text(
                text = "Ajuste fino ($activeLabel)",
                style = MaterialTheme.typography.labelSmall,
                color = MediaTokens.TextMuted
            )
            val steps = listOf(
                -5_000L to "-5s",
                -1_000L to "-1s",
                -200L to "-0.2",
                200L to "+0.2",
                1_000L to "+1s",
                5_000L to "+5s"
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                steps.forEach { (deltaMs, label) ->
                    Surface(
                        color = MediaTokens.SurfaceCard,
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, MediaTokens.BorderSubtle),
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(10.dp))
                            .clickable(enabled = !exportState.isBusy) {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                val updated = nudgeActiveEndpoint(selection, deltaMs)
                                val seekTarget = if (updated.activeEndpoint == ClipEndpoint.START) {
                                    updated.startMs
                                } else {
                                    updated.endMs
                                }
                                onSelectionChange(updated, seekTarget)
                            }
                    ) {
                        Box(
                            modifier = Modifier.padding(vertical = 9.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = label,
                                fontFamily = FontFamily.Monospace,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = if (exportState.isBusy) MediaTokens.TextMuted else Color.White,
                                maxLines = 1
                            )
                        }
                    }
                }
            }
        }

        // Preview & Subtitle Option Row
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (!isCastRemoteMode) {
                val loopBg by animateColorAsState(
                    targetValue = if (isLoopPreviewing) MediaTokens.AccentIndigo else MediaTokens.SurfaceCard,
                    animationSpec = tween(MediaTokens.ANIM_MS),
                    label = "clip_loop_bg"
                )
                val loopBorder by animateColorAsState(
                    targetValue = if (isLoopPreviewing) MediaTokens.AccentIndigoBright else MediaTokens.BorderSubtle,
                    animationSpec = tween(MediaTokens.ANIM_MS),
                    label = "clip_loop_border"
                )
                Surface(
                    color = loopBg,
                    shape = CircleShape,
                    border = BorderStroke(1.dp, loopBorder),
                    modifier = Modifier
                        .clip(CircleShape)
                        .clickable(enabled = !exportState.isBusy, onClick = onToggleLoopPreview)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 9.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = if (isLoopPreviewing) Icons.Default.Stop else Icons.Default.Repeat,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = if (isLoopPreviewing) "Parar prévia" else "Prévia em loop",
                            style = MaterialTheme.typography.labelMedium,
                            color = Color.White,
                            maxLines = 1
                        )
                    }
                }
            }

            if (hasSubtitleOption) {
                val subBg by animateColorAsState(
                    targetValue = if (burnSubtitles) MediaTokens.AccentSoft else MediaTokens.SurfaceCard,
                    animationSpec = tween(MediaTokens.ANIM_MS),
                    label = "clip_sub_bg"
                )
                val subBorder by animateColorAsState(
                    targetValue = if (burnSubtitles) MediaTokens.AccentIndigoBright else MediaTokens.BorderSubtle,
                    animationSpec = tween(MediaTokens.ANIM_MS),
                    label = "clip_sub_border"
                )
                Surface(
                    color = subBg,
                    shape = CircleShape,
                    border = BorderStroke(1.dp, subBorder),
                    modifier = Modifier
                        .clip(CircleShape)
                        .clickable(enabled = !exportState.isBusy) {
                            onToggleBurnSubtitles(!burnSubtitles)
                        }
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 13.dp, vertical = 9.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Subtitles,
                            contentDescription = null,
                            tint = if (burnSubtitles) MediaTokens.AccentTint else MediaTokens.TextMuted,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = if (!subtitleLabel.isNullOrBlank()) "Com legenda ($subtitleLabel)" else "Com legenda",
                            style = MaterialTheme.typography.labelMedium,
                            color = if (burnSubtitles) MediaTokens.AccentTint else MediaTokens.TextSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }

        // Export Footer
        ClipExportFooter(
            selection = selection,
            exportState = exportState,
            onExport = triggerExportWithNotifPermission,
            onCancelExport = onCancelExport,
            onResetExport = onResetExport,
            onShare = { uri -> ClipStorageHelper.shareSavedClip(context, uri) },
            onOpen = { uri -> ClipStorageHelper.openSavedClip(context, uri) }
        )
    }

    editingEndpoint?.let { endpoint ->
        ManualTimestampDialog(
            endpoint = endpoint,
            initialMs = if (endpoint == ClipEndpoint.START) selection.startMs else selection.endMs,
            mediaDurationMs = selection.mediaDurationMs,
            onDismiss = { editingEndpoint = null },
            onConfirm = { parsedMs ->
                editingEndpoint = null
                val updated = if (endpoint == ClipEndpoint.START) {
                    updateClipStart(selection, parsedMs)
                } else {
                    updateClipEnd(selection, parsedMs)
                }
                val focus = if (endpoint == ClipEndpoint.START) updated.startMs else updated.endMs
                onSelectionChange(centerZoomWindowAt(updated, focus), focus)
            }
        )
    }
}

@Composable
private fun MovieOverviewMinimap(
    selection: ClipSelection,
    playheadMs: Long,
    onJumpCenter: (Long) -> Unit
) {
    val currentSel by rememberUpdatedState(selection)
    val currentJump by rememberUpdatedState(onJumpCenter)
    val mediaDur = selection.mediaDurationMs.coerceAtLeast(1L)

    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = "00:00",
                fontFamily = FontFamily.Monospace,
                fontSize = 10.sp,
                color = MediaTokens.TextMuted
            )
            Text(
                text = "FILME COMPLETO",
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.5.sp),
                color = MediaTokens.TextMuted
            )
            Text(
                text = formatMediaTime(mediaDur),
                fontFamily = FontFamily.Monospace,
                fontSize = 10.sp,
                color = MediaTokens.TextMuted
            )
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(26.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(MediaTokens.SurfaceLow)
                .border(1.dp, MediaTokens.BorderSubtle, RoundedCornerShape(8.dp))
                .pointerInput(Unit) {
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        val w = size.width.toFloat().coerceAtLeast(1f)
                        val jumpFromX: (Float) -> Unit = { x ->
                            val frac = (x / w).coerceIn(0f, 1f)
                            currentJump((frac * currentSel.mediaDurationMs).toLong())
                        }
                        jumpFromX(down.position.x)
                        down.consume()
                        while (true) {
                            val event = awaitPointerEvent()
                            val change = event.changes.firstOrNull { it.id == down.id } ?: break
                            if (!change.pressed) break
                            jumpFromX(change.position.x)
                            change.consume()
                        }
                    }
                }
        ) {
            Canvas(modifier = Modifier.fillMaxSize().padding(horizontal = 4.dp, vertical = 5.dp)) {
                val trackH = size.height
                val w = size.width.coerceAtLeast(1f)
                val dur = currentSel.mediaDurationMs.coerceAtLeast(1L).toFloat()

                // Base bar
                drawRoundRect(
                    color = Color(0x28FFFFFF),
                    topLeft = Offset(0f, trackH * 0.25f),
                    size = Size(w, trackH * 0.5f),
                    cornerRadius = CornerRadius(4.dp.toPx(), 4.dp.toPx())
                )

                // Visible zoom window highlight
                val winLeft = (currentSel.windowStartMs / dur).coerceIn(0f, 1f) * w
                val winRight = (currentSel.windowEndMs / dur).coerceIn(0f, 1f) * w
                val winW = (winRight - winLeft).coerceAtLeast(6.dp.toPx())
                drawRoundRect(
                    color = Color(0x38FFFFFF),
                    topLeft = Offset(winLeft.coerceAtMost(w - winW), 0f),
                    size = Size(winW, trackH),
                    cornerRadius = CornerRadius(4.dp.toPx(), 4.dp.toPx())
                )
                drawRoundRect(
                    color = Color(0x88FFFFFF),
                    topLeft = Offset(winLeft.coerceAtMost(w - winW), 0f),
                    size = Size(winW, trackH),
                    cornerRadius = CornerRadius(4.dp.toPx(), 4.dp.toPx()),
                    style = Stroke(width = 1.dp.toPx())
                )

                // Selected clip span
                val selLeft = (currentSel.startMs / dur).coerceIn(0f, 1f) * w
                val selRight = (currentSel.endMs / dur).coerceIn(0f, 1f) * w
                val selW = (selRight - selLeft).coerceAtLeast(4.dp.toPx())
                drawRoundRect(
                    color = MediaTokens.AccentIndigoBright,
                    topLeft = Offset(selLeft.coerceAtMost(w - selW), trackH * 0.1f),
                    size = Size(selW, trackH * 0.8f),
                    cornerRadius = CornerRadius(3.dp.toPx(), 3.dp.toPx())
                )

                // Playhead marker
                val playX = (playheadMs.coerceIn(0L, currentSel.mediaDurationMs) / dur) * w
                drawLine(
                    color = Color.White,
                    start = Offset(playX, -2.dp.toPx()),
                    end = Offset(playX, trackH + 2.dp.toPx()),
                    strokeWidth = 1.8.dp.toPx()
                )
            }
        }
    }
}

@Composable
private fun ZoomedPrecisionTimeline(
    selection: ClipSelection,
    playheadMs: Long,
    enabled: Boolean,
    onSelectionChange: (ClipSelection, Long?) -> Unit,
    onSeekTap: (Long) -> Unit
) {
    val density = LocalDensity.current
    val haptic = LocalHapticFeedback.current
    val viewConfig = LocalViewConfiguration.current
    val textMeasurer = rememberTextMeasurer()

    val currentSel by rememberUpdatedState(selection)
    val currentOnChange by rememberUpdatedState(onSelectionChange)
    val currentOnSeekTap by rememberUpdatedState(onSeekTap)
    val currentEnabled by rememberUpdatedState(enabled)

    var draggingHandle by remember { mutableStateOf<ClipEndpoint?>(null) }
    var dragHandleFraction by remember { mutableFloatStateOf(0.5f) }
    var lastHapticBucket by remember { mutableLongStateOf(Long.MIN_VALUE) }

    // Smooth auto-pan when handle is held within 10% of the left or right ruler edge
    LaunchedEffect(draggingHandle) {
        val handle = draggingHandle ?: return@LaunchedEffect
        while (draggingHandle == handle) {
            delay(45L)
            val sel = currentSel
            val panDelta = computeEdgeAutoPanDeltaMs(dragHandleFraction, sel.windowDurationMs)
            if (panDelta == 0L) continue
            val panned = panZoomWindow(sel, panDelta)
            if (panned.windowStartMs == sel.windowStartMs) continue
            val targetMs = panned.windowStartMs + (dragHandleFraction * panned.windowDurationMs).toLong()
            val updated = if (handle == ClipEndpoint.START) {
                updateClipStart(panned, targetMs)
            } else {
                updateClipEnd(panned, targetMs)
            }
            val actualMs = if (handle == ClipEndpoint.START) updated.startMs else updated.endMs
            currentOnChange(updated, actualMs)
        }
    }

    val selOffLeft = selection.endMs < selection.windowStartMs
    val selOffRight = selection.startMs > selection.windowEndMs

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        // Zoom Presets + Back-to-selection pill
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                ZOOM_PRESETS_MS.forEach { presetMs ->
                    val label = when (presetMs) {
                        15_000L -> "15s"
                        60_000L -> "1m"
                        180_000L -> "3m"
                        else -> "10m"
                    }
                    val active = abs(selection.windowDurationMs - presetMs) <= 1_000L ||
                        (selection.mediaDurationMs < presetMs && presetMs == ZOOM_PRESETS_MS.firstOrNull {
                            it >= selection.mediaDurationMs
                        })
                    val bg by animateColorAsState(
                        targetValue = if (active) MediaTokens.AccentSoft else MediaTokens.SurfaceCard,
                        animationSpec = tween(MediaTokens.ANIM_MS),
                        label = "zoom_bg_$label"
                    )
                    val border by animateColorAsState(
                        targetValue = if (active) MediaTokens.AccentIndigoBright else MediaTokens.BorderSubtle,
                        animationSpec = tween(MediaTokens.ANIM_MS),
                        label = "zoom_border_$label"
                    )
                    Surface(
                        color = bg,
                        shape = CircleShape,
                        border = BorderStroke(1.dp, border),
                        modifier = Modifier
                            .clip(CircleShape)
                            .clickable(enabled = enabled) {
                                currentOnChange(changeZoomWindow(selection, presetMs), null)
                            }
                    ) {
                        Text(
                            text = label,
                            fontFamily = FontFamily.Monospace,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = if (active) MediaTokens.AccentTint else MediaTokens.TextMuted,
                            modifier = Modifier.padding(horizontal = 11.dp, vertical = 5.dp)
                        )
                    }
                }
            }

            if (selOffLeft || selOffRight) {
                Surface(
                    color = MediaTokens.AccentIndigo,
                    shape = CircleShape,
                    modifier = Modifier
                        .clip(CircleShape)
                        .clickable(enabled = enabled) {
                            currentOnChange(centerZoomWindowOnSelection(selection), null)
                        }
                ) {
                    Text(
                        text = if (selOffLeft) "← Seleção" else "Seleção →",
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.White,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                    )
                }
            } else {
                IconButton(
                    onClick = { currentOnChange(centerZoomWindowOnSelection(selection), null) },
                    enabled = enabled,
                    modifier = Modifier.size(30.dp)
                ) {
                    Icon(
                        Icons.Default.CenterFocusStrong,
                        contentDescription = "Centralizar seleção",
                        tint = MediaTokens.TextMuted,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }

        // Ruler + Handles Canvas
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxWidth()
                .height(82.dp)
        ) {
            val widthPx = with(density) { maxWidth.toPx() }.coerceAtLeast(1f)
            val handleHitPx = with(density) { 26.dp.toPx() }
            val handleVisualW = with(density) { 14.dp.toPx() }
            val rulerTopPx = with(density) { 20.dp.toPx() }
            val labelStyle = TextStyle(
                color = MediaTokens.TextMuted,
                fontSize = 9.5.sp,
                fontFamily = FontFamily.Monospace
            )

            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .clip(RoundedCornerShape(12.dp))
                    .background(MediaTokens.SurfaceLow)
                    .border(1.dp, MediaTokens.BorderSubtle, RoundedCornerShape(12.dp))
                    .pointerInput(Unit) {
                        awaitEachGesture {
                            if (!currentEnabled) return@awaitEachGesture
                            val down = awaitFirstDown(requireUnconsumed = false)
                            val sel0 = currentSel
                            val w = size.width.toFloat().coerceAtLeast(1f)
                            val winDur = sel0.windowDurationMs.coerceAtLeast(1L).toFloat()

                            val startX = ((sel0.startMs - sel0.windowStartMs) / winDur) * w
                            val endX = ((sel0.endMs - sel0.windowStartMs) / winDur) * w
                            val distStart = if (sel0.startMs in sel0.windowStartMs..sel0.windowEndMs) {
                                abs(down.position.x - startX)
                            } else Float.MAX_VALUE
                            val distEnd = if (sel0.endMs in sel0.windowStartMs..sel0.windowEndMs) {
                                abs(down.position.x - endX)
                            } else Float.MAX_VALUE

                            val picked = when {
                                distStart <= handleHitPx && distEnd <= handleHitPx -> {
                                    if (distStart <= distEnd) ClipEndpoint.START else ClipEndpoint.END
                                }
                                distStart <= handleHitPx -> ClipEndpoint.START
                                distEnd <= handleHitPx -> ClipEndpoint.END
                                else -> null
                            }

                            draggingHandle = picked
                            lastHapticBucket = Long.MIN_VALUE
                            if (picked != null) {
                                dragHandleFraction = (down.position.x / w).coerceIn(0f, 1f)
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                down.consume()
                            }

                            val downX = down.position.x
                            var lastX = downX
                            var moved = false

                            while (true) {
                                val event = awaitPointerEvent()
                                val change = event.changes.firstOrNull { it.id == down.id } ?: break
                                if (!change.pressed) {
                                    val finalSel = currentSel
                                    if (picked != null) {
                                        val finalTarget = if (picked == ClipEndpoint.START) {
                                            finalSel.startMs
                                        } else {
                                            finalSel.endMs
                                        }
                                        currentOnChange(finalSel, finalTarget)
                                    } else if (!moved) {
                                        val frac = (downX / w).coerceIn(0f, 1f)
                                        val tapMs = finalSel.windowStartMs +
                                            (frac * finalSel.windowDurationMs).toLong()
                                        currentOnSeekTap(tapMs.coerceIn(0L, finalSel.mediaDurationMs))
                                    }
                                    draggingHandle = null
                                    break
                                }

                                val dx = change.position.x - lastX
                                lastX = change.position.x
                                if (abs(change.position.x - downX) > viewConfig.touchSlop) {
                                    moved = true
                                }

                                val selNow = currentSel
                                val nowDur = selNow.windowDurationMs.coerceAtLeast(1L).toFloat()
                                if (picked != null) {
                                    change.consume()
                                    val frac = (change.position.x / w).coerceIn(0f, 1f)
                                    dragHandleFraction = frac
                                    val rawTargetMs = selNow.windowStartMs + (frac * nowDur).toLong()
                                    val updated = if (picked == ClipEndpoint.START) {
                                        updateClipStart(selNow, rawTargetMs)
                                    } else {
                                        updateClipEnd(selNow, rawTargetMs)
                                    }
                                    val actualMs = if (picked == ClipEndpoint.START) {
                                        updated.startMs
                                    } else {
                                        updated.endMs
                                    }
                                    val stepSize = if (selNow.windowDurationMs <= 20_000L) 200L else 1_000L
                                    val bucket = actualMs / stepSize
                                    if (bucket != lastHapticBucket) {
                                        lastHapticBucket = bucket
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    }
                                    currentOnChange(updated, actualMs)
                                } else if (moved) {
                                    change.consume()
                                    val deltaMs = -((dx / w) * nowDur).toLong()
                                    currentOnChange(panZoomWindow(selNow, deltaMs), null)
                                }
                            }
                        }
                    }
            ) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val w = size.width.coerceAtLeast(1f)
                    val h = size.height
                    val bodyTop = rulerTopPx + 2.dp.toPx()
                    val bodyH = (h - bodyTop - 6.dp.toPx()).coerceAtLeast(12.dp.toPx())
                    val winStart = selection.windowStartMs
                    val winDur = selection.windowDurationMs.coerceAtLeast(1L).toFloat()

                    // Ruler ticks + major labels
                    val ticks = computeRulerTicks(winStart, selection.windowDurationMs)
                    ticks.forEach { tick ->
                        val x = ((tick.timeMs - winStart) / winDur) * w
                        if (x < -1f || x > w + 1f) return@forEach
                        drawLine(
                            color = if (tick.isMajor) Color(0x66FFFFFF) else Color(0x2BFFFFFF),
                            start = Offset(x, if (tick.isMajor) 2.dp.toPx() else rulerTopPx - 5.dp.toPx()),
                            end = Offset(x, rulerTopPx),
                            strokeWidth = if (tick.isMajor) 1.3.dp.toPx() else 1.dp.toPx()
                        )
                        val lbl = tick.label
                        if (lbl != null) {
                            val measured = textMeasurer.measure(lbl, style = labelStyle)
                            val tx = (x - measured.size.width / 2f)
                                .coerceIn(4.dp.toPx(), (w - measured.size.width - 4.dp.toPx()).coerceAtLeast(4.dp.toPx()))
                            drawText(
                                textLayoutResult = measured,
                                topLeft = Offset(tx, 3.dp.toPx())
                            )
                        }
                    }

                    // Body lane background
                    drawRoundRect(
                        color = MediaTokens.SurfaceCard,
                        topLeft = Offset(0f, bodyTop),
                        size = Size(w, bodyH),
                        cornerRadius = CornerRadius(6.dp.toPx(), 6.dp.toPx())
                    )

                    val rawSelLeft = ((selection.startMs - winStart) / winDur) * w
                    val rawSelRight = ((selection.endMs - winStart) / winDur) * w
                    val clampedLeft = rawSelLeft.coerceIn(0f, w)
                    val clampedRight = rawSelRight.coerceIn(0f, w)

                    // Dimmed masks outside selection
                    if (clampedLeft > 0f) {
                        drawRect(
                            color = Color(0x8808090D),
                            topLeft = Offset(0f, bodyTop),
                            size = Size(clampedLeft, bodyH)
                        )
                    }
                    if (clampedRight < w) {
                        drawRect(
                            color = Color(0x8808090D),
                            topLeft = Offset(clampedRight, bodyTop),
                            size = Size(w - clampedRight, bodyH)
                        )
                    }

                    // Selection fill & frame when visible
                    if (clampedRight > clampedLeft) {
                        drawRect(
                            color = MediaTokens.AccentSoft,
                            topLeft = Offset(clampedLeft, bodyTop),
                            size = Size(clampedRight - clampedLeft, bodyH)
                        )
                        drawLine(
                            color = MediaTokens.AccentIndigoBright,
                            start = Offset(clampedLeft, bodyTop + 1.5.dp.toPx()),
                            end = Offset(clampedRight, bodyTop + 1.5.dp.toPx()),
                            strokeWidth = 3.dp.toPx()
                        )
                        drawLine(
                            color = MediaTokens.AccentIndigoBright,
                            start = Offset(clampedLeft, bodyTop + bodyH - 1.5.dp.toPx()),
                            end = Offset(clampedRight, bodyTop + bodyH - 1.5.dp.toPx()),
                            strokeWidth = 3.dp.toPx()
                        )
                    }

                    // Playhead line
                    if (playheadMs in winStart..selection.windowEndMs) {
                        val playX = ((playheadMs - winStart) / winDur) * w
                        drawLine(
                            color = Color.White,
                            start = Offset(playX, rulerTopPx),
                            end = Offset(playX, h - 2.dp.toPx()),
                            strokeWidth = 2.dp.toPx()
                        )
                    }

                    // Start handle
                    if (rawSelLeft in -handleVisualW..(w + handleVisualW)) {
                        val hx = (rawSelLeft - handleVisualW / 2f).coerceIn(0f, w - handleVisualW)
                        val isActive = selection.activeEndpoint == ClipEndpoint.START ||
                            draggingHandle == ClipEndpoint.START
                        drawRoundRect(
                            color = if (isActive) MediaTokens.AccentIndigoBright else MediaTokens.AccentIndigo,
                            topLeft = Offset(hx, bodyTop),
                            size = Size(handleVisualW, bodyH),
                            cornerRadius = CornerRadius(6.dp.toPx(), 6.dp.toPx())
                        )
                        val gripX = hx + handleVisualW / 2f
                        drawLine(
                            color = Color.White,
                            start = Offset(gripX, bodyTop + bodyH * 0.28f),
                            end = Offset(gripX, bodyTop + bodyH * 0.72f),
                            strokeWidth = 2.dp.toPx()
                        )
                    }

                    // End handle
                    if (rawSelRight in -handleVisualW..(w + handleVisualW)) {
                        val hx = (rawSelRight - handleVisualW / 2f).coerceIn(0f, w - handleVisualW)
                        val isActive = selection.activeEndpoint == ClipEndpoint.END ||
                            draggingHandle == ClipEndpoint.END
                        drawRoundRect(
                            color = if (isActive) MediaTokens.AccentIndigoBright else MediaTokens.AccentIndigo,
                            topLeft = Offset(hx, bodyTop),
                            size = Size(handleVisualW, bodyH),
                            cornerRadius = CornerRadius(6.dp.toPx(), 6.dp.toPx())
                        )
                        val gripX = hx + handleVisualW / 2f
                        drawLine(
                            color = Color.White,
                            start = Offset(gripX, bodyTop + bodyH * 0.28f),
                            end = Offset(gripX, bodyTop + bodyH * 0.72f),
                            strokeWidth = 2.dp.toPx()
                        )
                    }
                }
            }

            // Floating timestamp tooltip while dragging a handle
            val activeHandle = draggingHandle
            val tooltipTimeMs = if (activeHandle == ClipEndpoint.START) selection.startMs else selection.endMs
            val tooltipFrac = ((tooltipTimeMs - selection.windowStartMs).toFloat() /
                selection.windowDurationMs.coerceAtLeast(1L).toFloat()).coerceIn(0f, 1f)
            val tipWidthPx = with(density) { 126.dp.toPx() }
            val tipOffsetX = (tooltipFrac * widthPx - tipWidthPx / 2f)
                .coerceIn(0f, (widthPx - tipWidthPx).coerceAtLeast(0f))
            androidx.compose.animation.AnimatedVisibility(
                visible = activeHandle != null,
                enter = fadeIn(tween(100)),
                exit = fadeOut(tween(100)),
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .offset { IntOffset(tipOffsetX.roundToInt(), with(density) { (-30).dp.toPx() }.roundToInt()) }
            ) {
                val epLabel = if (activeHandle == ClipEndpoint.START) "Início" else "Fim"
                Surface(
                    color = MediaTokens.SurfaceHigh,
                    shape = RoundedCornerShape(8.dp),
                    border = BorderStroke(1.dp, MediaTokens.AccentIndigoBright)
                ) {
                    Text(
                        text = "${formatClipTimestamp(tooltipTimeMs)} · $epLabel",
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.Bold,
                        fontSize = 11.sp,
                        color = Color.White,
                        maxLines = 1,
                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun EndpointCard(
    label: String,
    timeMs: Long,
    isActive: Boolean,
    enabled: Boolean,
    onSelect: () -> Unit,
    onEditManual: () -> Unit,
    onUseCurrent: () -> Unit,
    modifier: Modifier = Modifier
) {
    val bg by animateColorAsState(
        targetValue = if (isActive) MediaTokens.AccentSoft else MediaTokens.SurfaceLow,
        animationSpec = tween(MediaTokens.ANIM_MS),
        label = "ep_card_bg_$label"
    )
    val border by animateColorAsState(
        targetValue = if (isActive) MediaTokens.AccentIndigoBright else MediaTokens.BorderSubtle,
        animationSpec = tween(MediaTokens.ANIM_MS),
        label = "ep_card_border_$label"
    )

    Surface(
        color = bg,
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.dp, border),
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .clickable(enabled = enabled, onClick = onSelect)
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelSmall,
                    color = if (isActive) MediaTokens.AccentTint else MediaTokens.TextMuted,
                    fontWeight = FontWeight.Bold
                )
                Icon(
                    imageVector = Icons.Default.Edit,
                    contentDescription = "Digitar tempo",
                    tint = if (isActive) MediaTokens.AccentTint else MediaTokens.TextMuted,
                    modifier = Modifier
                        .size(16.dp)
                        .clip(CircleShape)
                        .clickable(enabled = enabled, onClick = onEditManual)
                )
            }
            Text(
                text = formatClipTimestamp(timeMs),
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.Bold,
                fontSize = 18.sp,
                color = Color.White,
                maxLines = 1
            )
            Surface(
                color = Color(0x1FFFFFFF),
                shape = CircleShape,
                modifier = Modifier
                    .clip(CircleShape)
                    .clickable(enabled = enabled, onClick = onUseCurrent)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Icon(
                        Icons.Default.MyLocation,
                        contentDescription = null,
                        tint = MediaTokens.TextSecondary,
                        modifier = Modifier.size(12.dp)
                    )
                    Text(
                        text = "Usar atual",
                        fontSize = 10.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = MediaTokens.TextSecondary,
                        maxLines = 1
                    )
                }
            }
        }
    }
}

@Composable
private fun ClipExportFooter(
    selection: ClipSelection,
    exportState: ClipExportState,
    onExport: () -> Unit,
    onCancelExport: () -> Unit,
    onResetExport: () -> Unit,
    onShare: (String) -> Unit,
    onOpen: (String) -> Unit
) {
    when {
        exportState.isBusy -> {
            val animProgress by animateFloatAsState(
                targetValue = exportState.progressFraction.coerceIn(0f, 1f),
                animationSpec = tween(MediaTokens.ANIM_MS),
                label = "clip_export_progress"
            )
            Surface(
                color = MediaTokens.SurfaceLow,
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, MediaTokens.AccentIndigoBright),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = exportState.statusText.ifBlank { "Gerando trecho..." },
                            style = MaterialTheme.typography.titleSmall,
                            color = Color.White,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = "${(animProgress * 100f).toInt()}%",
                            fontFamily = FontFamily.Monospace,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            color = MediaTokens.AccentTint
                        )
                    }
                    LinearProgressIndicator(
                        progress = { animProgress },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(6.dp)
                            .clip(CircleShape),
                        color = MediaTokens.AccentIndigoBright,
                        trackColor = Color(0x33FFFFFF)
                    )
                    Text(
                        text = "Continua em segundo plano — avisaremos na notificação quando terminar.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MediaTokens.TextMuted
                    )
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                        TextButton(onClick = onCancelExport) {
                            Text("Cancelar", color = MediaTokens.TextMuted)
                        }
                    }
                }
            }
        }

        exportState.stage == ClipExportStage.COMPLETED -> {
            val uri = exportState.savedUriString
            Surface(
                color = Color(0x1F34D399),
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, Color(0x6634D399)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            Icons.Default.CheckCircle,
                            contentDescription = null,
                            tint = MediaTokens.Success,
                            modifier = Modifier.size(20.dp)
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Trecho salvo na Galeria",
                                style = MaterialTheme.typography.titleSmall,
                                color = Color.White,
                                fontWeight = FontWeight.Bold
                            )
                            val meta = listOfNotNull(
                                exportState.savedFileName,
                                exportState.savedSizeBytes.takeIf { it > 0L }?.let {
                                    MediaDownloadService.formatBytes(it)
                                }
                            ).joinToString(" · ")
                            Text(
                                text = meta.ifBlank { "Movies/HomeCore Clips" },
                                style = MaterialTheme.typography.bodySmall,
                                color = MediaTokens.TextSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            if (exportState.burnedSubtitles) {
                                Spacer(Modifier.height(4.dp))
                                MetaBadgePill(
                                    text = "Com legenda",
                                    containerColor = MediaTokens.AccentSoft,
                                    borderColor = Color(0x666366F1),
                                    textColor = MediaTokens.AccentTint
                                )
                            } else if (!exportState.subtitleWarning.isNullOrBlank()) {
                                Spacer(Modifier.height(2.dp))
                                Text(
                                    text = exportState.subtitleWarning,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MediaTokens.Warning,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        if (!uri.isNullOrBlank()) {
                            Button(
                                onClick = { onShare(uri) },
                                shape = CircleShape,
                                colors = ButtonDefaults.buttonColors(containerColor = MediaTokens.AccentIndigo),
                                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Compartilhar", fontSize = 12.sp, maxLines = 1)
                            }
                            OutlinedButton(
                                onClick = { onOpen(uri) },
                                shape = CircleShape,
                                border = BorderStroke(1.dp, MediaTokens.BorderStrong),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp)
                            ) {
                                Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Abrir", color = Color.White, fontSize = 12.sp)
                            }
                        }
                        OutlinedButton(
                            onClick = onResetExport,
                            shape = CircleShape,
                            border = BorderStroke(1.dp, MediaTokens.BorderStrong),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp)
                        ) {
                            Text("Novo", color = Color.White, fontSize = 12.sp)
                        }
                    }
                }
            }
        }

        exportState.stage == ClipExportStage.FAILED -> {
            Surface(
                color = Color(0x1FF87171),
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, Color(0x66F87171)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            Icons.Default.ErrorOutline,
                            contentDescription = null,
                            tint = MediaTokens.Error,
                            modifier = Modifier.size(20.dp)
                        )
                        Text(
                            text = exportState.errorMessage ?: "Falha ao salvar trecho",
                            style = MaterialTheme.typography.bodySmall,
                            color = Color.White,
                            maxLines = 3,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Button(
                        onClick = onExport,
                        shape = CircleShape,
                        colors = ButtonDefaults.buttonColors(containerColor = MediaTokens.AccentIndigo),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Tentar novamente", style = MaterialTheme.typography.labelLarge)
                    }
                }
            }
        }

        else -> {
            Button(
                onClick = onExport,
                shape = CircleShape,
                colors = ButtonDefaults.buttonColors(containerColor = MediaTokens.AccentIndigo),
                contentPadding = PaddingValues(vertical = 13.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(Icons.Default.SaveAlt, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text(
                    text = "Salvar na Galeria · ${formatClipDuration(selection.durationMs)}",
                    style = MaterialTheme.typography.labelLarge
                )
            }
        }
    }
}

@Composable
private fun ManualTimestampDialog(
    endpoint: ClipEndpoint,
    initialMs: Long,
    mediaDurationMs: Long,
    onDismiss: () -> Unit,
    onConfirm: (Long) -> Unit
) {
    val label = if (endpoint == ClipEndpoint.START) "Início" else "Fim"
    var text by remember(initialMs) { mutableStateOf(formatClipTimestamp(initialMs)) }
    val parsed = remember(text) { parseClipTimestamp(text) }
    val isValid = parsed != null && parsed in 0L..mediaDurationMs

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MediaTokens.SurfaceLow,
        titleContentColor = Color.White,
        textContentColor = MediaTokens.TextSecondary,
        title = { Text("Definir $label") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "Use HH:MM:SS ou MM:SS.d (máx. ${formatMediaTime(mediaDurationMs)})",
                    style = MaterialTheme.typography.bodySmall,
                    color = MediaTokens.TextMuted
                )
                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it },
                    singleLine = true,
                    isError = text.isNotBlank() && !isValid,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Ascii),
                    textStyle = TextStyle(
                        fontFamily = FontFamily.Monospace,
                        fontSize = 16.sp,
                        color = Color.White
                    ),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = MediaTokens.AccentIndigoBright,
                        unfocusedBorderColor = MediaTokens.BorderStrong,
                        errorBorderColor = MediaTokens.Error,
                        cursorColor = MediaTokens.AccentIndigoBright
                    ),
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancelar", color = MediaTokens.TextMuted)
            }
        },
        confirmButton = {
            TextButton(
                enabled = isValid,
                onClick = { parsed?.let(onConfirm) }
            ) {
                Text(
                    "Aplicar",
                    color = if (isValid) MediaTokens.AccentTint else MediaTokens.TextMuted,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }
    )
}
