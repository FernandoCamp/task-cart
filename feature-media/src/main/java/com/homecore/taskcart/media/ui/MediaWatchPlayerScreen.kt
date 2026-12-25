package com.homecore.taskcart.media.ui

import android.annotation.SuppressLint
import android.app.Activity
import android.content.pm.ActivityInfo
import android.content.res.Configuration
import android.view.SurfaceHolder
import android.view.SurfaceView
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.PlaylistPlay
import androidx.compose.material.icons.filled.Audiotrack
import androidx.compose.material.icons.filled.Cast
import androidx.compose.material.icons.filled.CastConnected
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.FastForward
import androidx.compose.material.icons.filled.FastRewind
import androidx.compose.material.icons.filled.Forward10
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.FullscreenExit
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PictureInPictureAlt
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Replay10
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Subtitles
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import coil.compose.AsyncImage
import com.homecore.taskcart.media.data.MediaEpisode
import com.homecore.taskcart.media.data.MediaStream
import kotlinx.coroutines.delay
import kotlin.math.abs

/**
 * Single persistent video stage supporting:
 * - Portrait 16:9 YouTube Watch Page (with scrollable details/episodes below)
 * - Immersive Fullscreen Landscape
 * - Docked YouTube Mini-Player Bar (tiny thumbnail)
 * - Android System PiP
 *
 * The AndroidView(SurfaceView) lives in ONE composition slot so libmpv never reloads.
 */
@SuppressLint("SourceLockedOrientationActivity")
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PersistentVideoStage(
    state: MediaUiState,
    isMiniPlayer: Boolean,
    isInSystemPip: Boolean,
    isFullscreen: Boolean,
    nextEpisode: MediaEpisode?,
    onSetFullscreen: (Boolean) -> Unit,
    onMinimize: () -> Unit,
    onExpand: () -> Unit,
    onEnterPip: () -> Unit,
    onAttachSurface: (android.view.Surface?) -> Unit,
    onSurfaceSizeChanged: (Int, Int) -> Unit,
    onTogglePlayPause: () -> Unit,
    onSeekBy: (Long) -> Unit,
    onSeekTo: (Long) -> Unit,
    onSetSpeed: (Float) -> Unit,
    onSelectAudioTrack: (Int) -> Unit,
    onRefreshAudioTracks: () -> Unit,
    onAdjustOffset: (Long) -> Unit,
    onAutoSync: () -> Unit,
    onSelectEmbeddedSub: (Int) -> Unit,
    onSelectSubLang: (String, Boolean) -> Unit,
    onDisableSubs: () -> Unit,
    onSelectEpisode: (MediaEpisode) -> Unit,
    onPlayNextEpisode: () -> Unit,
    onLoadStreamsInPlace: () -> Unit,
    onPlayStream: (MediaStream) -> Unit,
    onToggleCast: () -> Unit,
    showAudioSheetExternal: Boolean,
    onDismissAudioSheetExternal: () -> Unit,
    showSubsSheetExternal: Boolean,
    onDismissSubsSheetExternal: () -> Unit,
    showSpeedSheetExternal: Boolean,
    onDismissSpeedSheetExternal: () -> Unit,
    showSourcesSheetExternal: Boolean,
    onDismissSourcesSheetExternal: () -> Unit
) {
    val context = LocalContext.current
    val view = LocalView.current
    val haptic = LocalHapticFeedback.current
    val configuration = LocalConfiguration.current
    val isPhysicalLandscape = configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
    val isInPip = isInSystemPip || isMiniPlayer
    val activeFullscreen = !isInPip && !state.isCastRemoteMode && (isFullscreen || isPhysicalLandscape)
    var forcePortraitTick by remember { mutableIntStateOf(0) }

    val handleExitFullscreen: () -> Unit = {
        onSetFullscreen(false)
        if (isPhysicalLandscape) {
            forcePortraitTick++
        }
    }

    // Smooth YouTube unlock when user exits fullscreen while phone is held in landscape
    LaunchedEffect(forcePortraitTick) {
        if (forcePortraitTick == 0) return@LaunchedEffect
        val activity = context as? Activity ?: return@LaunchedEffect
        val controller = WindowCompat.getInsetsController(activity.window, view)
        controller.show(WindowInsetsCompat.Type.systemBars())
        activity.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
        delay(2000L)
        if (state.screen == MediaScreen.PLAYER && !isFullscreen) {
            activity.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        }
    }

    // Sync system bars and requested orientation cleanly
    LaunchedEffect(state.screen, isMiniPlayer, isInSystemPip, isFullscreen) {
        val activity = context as? Activity ?: return@LaunchedEffect
        val controller = WindowCompat.getInsetsController(activity.window, view)
        if (state.screen != MediaScreen.PLAYER || isMiniPlayer || isInSystemPip) {
            controller.show(WindowInsetsCompat.Type.systemBars())
            activity.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
            return@LaunchedEffect
        }
        if (isFullscreen) {
            controller.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            controller.hide(WindowInsetsCompat.Type.systemBars())
            activity.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
        } else {
            controller.show(WindowInsetsCompat.Type.systemBars())
            if (forcePortraitTick == 0) {
                activity.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
            }
        }
    }

    LaunchedEffect(isPhysicalLandscape, state.screen, isFullscreen) {
        if (state.screen != MediaScreen.PLAYER) return@LaunchedEffect
        val activity = context as? Activity ?: return@LaunchedEffect
        val controller = WindowCompat.getInsetsController(activity.window, view)
        if (isPhysicalLandscape) {
            controller.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            controller.hide(WindowInsetsCompat.Type.systemBars())
        } else if (!isFullscreen) {
            controller.show(WindowInsetsCompat.Type.systemBars())
        }
    }

    DisposableEffect(view) {
        onDispose {
            val activity = view.context as? Activity
            activity?.let { act ->
                WindowCompat.getInsetsController(act.window, view).show(WindowInsetsCompat.Type.systemBars())
                act.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
            }
        }
    }

    val positionMs = if (state.isCastRemoteMode) {
        state.remotePlaybackState?.positionMs ?: state.playerState.positionMs
    } else {
        state.playerState.positionMs
    }
    val durationMs = if (state.isCastRemoteMode) {
        state.remotePlaybackState?.durationMs ?: state.playerState.durationMs
    } else {
        state.playerState.durationMs
    }
    val isPlaying = if (state.isCastRemoteMode) {
        state.remotePlaybackState?.isPlaying == true
    } else {
        state.playerState.isPlaying
    }

    var controlsVisible by remember { mutableStateOf(true) }
    var isLocked by remember { mutableStateOf(false) }
    var showRemaining by remember { mutableStateOf(false) }
    var interactionTick by remember { mutableLongStateOf(0L) }
    var isScrubbing by remember { mutableStateOf(false) }
    var scrubPositionMs by remember { mutableLongStateOf(0L) }

    // Accumulating double-tap seek state
    var seekRippleSide by remember { mutableIntStateOf(0) } // -1 left, 1 right, 0 hidden
    var seekRippleAccumSec by remember { mutableIntStateOf(0) }
    var seekRippleTick by remember { mutableLongStateOf(0L) }

    LaunchedEffect(seekRippleTick) {
        if (seekRippleSide != 0) {
            delay(720L)
            seekRippleSide = 0
            seekRippleAccumSec = 0
        }
    }

    // Hold-to-2x speed boost state
    var speedBoostActive by remember { mutableStateOf(false) }
    var speedBeforeBoost by remember { mutableFloatStateOf(1.0f) }

    // Live vertical drag follow for swipe-to-minimize / swipe-to-fullscreen
    var verticalDragOffset by remember { mutableFloatStateOf(0f) }
    var isVerticalDragging by remember { mutableStateOf(false) }
    val displayVerticalDrag by animateFloatAsState(
        targetValue = verticalDragOffset,
        animationSpec = if (isVerticalDragging) snap() else MediaMotion.SpringSnappy,
        label = "video_v_drag"
    )

    // Spring rotation kicks for -10s / +10s buttons
    var rewKick by remember { mutableIntStateOf(0) }
    var fwdKick by remember { mutableIntStateOf(0) }
    var rewAngleTarget by remember { mutableFloatStateOf(0f) }
    var fwdAngleTarget by remember { mutableFloatStateOf(0f) }
    val rewRotation by animateFloatAsState(rewAngleTarget, MediaMotion.SpringSnappy, label = "rew_rot")
    val fwdRotation by animateFloatAsState(fwdAngleTarget, MediaMotion.SpringSnappy, label = "fwd_rot")
    LaunchedEffect(rewKick) {
        if (rewKick == 0) return@LaunchedEffect
        rewAngleTarget = -28f
        delay(120L)
        rewAngleTarget = 0f
    }
    LaunchedEffect(fwdKick) {
        if (fwdKick == 0) return@LaunchedEffect
        fwdAngleTarget = 28f
        delay(120L)
        fwdAngleTarget = 0f
    }

    // Sheets
    var showAudioSheet by remember { mutableStateOf(false) }
    var showSubsSheet by remember { mutableStateOf(false) }
    var showSpeedSheet by remember { mutableStateOf(false) }
    var showSourcesSheet by remember { mutableStateOf(false) }
    var showEpisodesSheet by remember { mutableStateOf(false) }

    val anySheetOpen = showAudioSheet || showSubsSheet || showSpeedSheet || showSourcesSheet || showEpisodesSheet ||
        showAudioSheetExternal || showSubsSheetExternal || showSpeedSheetExternal || showSourcesSheetExternal

    LaunchedEffect(state.isCastRemoteMode) {
        if (state.isCastRemoteMode) controlsVisible = true
    }

    LaunchedEffect(controlsVisible, isPlaying, state.isCastRemoteMode, interactionTick, isScrubbing, anySheetOpen) {
        if (controlsVisible && isPlaying && !state.isCastRemoteMode && !isScrubbing && !anySheetOpen && !isInPip) {
            delay(3200L)
            controlsVisible = false
        }
    }

    // Auto-play next episode countdown & seamless auto-advance when near end
    var nextEpDismissedForUrl by remember { mutableStateOf<String?>(null) }
    var autoAdvancedForUrl by remember { mutableStateOf<String?>(null) }
    val activeMediaUrl = if (state.isCastRemoteMode) {
        state.castStreamUrl ?: state.remotePlaybackState?.streamUrl
    } else {
        state.playerState.activeUrl
    }
    val remainingMs = (durationMs - positionMs).coerceAtLeast(0L)
    val showNextEpCountdown = !isInPip &&
        nextEpisode != null &&
        durationMs > 60_000L &&
        remainingMs in 1L..12_000L &&
        nextEpDismissedForUrl != activeMediaUrl

    LaunchedEffect(state.config.autoPlayNext, state.isCastRemoteMode, nextEpisode?.id, activeMediaUrl, remainingMs, durationMs) {
        if (state.isCastRemoteMode) return@LaunchedEffect
        val url = activeMediaUrl ?: return@LaunchedEffect
        if (state.config.autoPlayNext &&
            nextEpisode != null &&
            durationMs > 60_000L &&
            remainingMs in 1L..1_500L &&
            nextEpDismissedForUrl != url &&
            autoAdvancedForUrl != url
        ) {
            autoAdvancedForUrl = url
            onPlayNextEpisode()
        }
    }

    val effectivePos = if (isScrubbing) scrubPositionMs else positionMs
    val effectiveRemaining = (durationMs - effectivePos).coerceAtLeast(0L)

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
            .pointerInput(isLocked, isInPip, isMiniPlayer, activeFullscreen, state.isCastRemoteMode) {
                if (isMiniPlayer) {
                    detectTapGestures(onTap = { onExpand() })
                    return@pointerInput
                }
                detectTapGestures(
                    onTap = {
                        if (!state.isCastRemoteMode) {
                            controlsVisible = !controlsVisible
                        }
                        interactionTick++
                    },
                    onDoubleTap = { offset ->
                        if (isLocked || isInPip) return@detectTapGestures
                        val side = if (offset.x < size.width / 2f) -1 else 1
                        onSeekBy(side * 10_000L)
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        if (seekRippleSide == side) seekRippleAccumSec += 10
                        else {
                            seekRippleSide = side
                            seekRippleAccumSec = 10
                        }
                        seekRippleTick++
                        interactionTick++
                    },
                    onLongPress = {
                        if (state.isCastRemoteMode || isLocked || isInPip || !isPlaying) return@detectTapGestures
                        speedBeforeBoost = state.playerState.speed
                        speedBoostActive = true
                        onSetSpeed(2.0f)
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    },
                    onPress = {
                        tryAwaitRelease()
                        if (!state.isCastRemoteMode && speedBoostActive) {
                            speedBoostActive = false
                            onSetSpeed(speedBeforeBoost)
                        }
                    }
                )
            }
            .graphicsLayer {
                if (!isInPip && !isLocked && abs(displayVerticalDrag) > 0.5f) {
                    translationY = (displayVerticalDrag * 0.45f).coerceIn(-60f, 110f)
                    val s = (1f - (abs(displayVerticalDrag) / 2200f)).coerceIn(0.93f, 1f)
                    scaleX = s
                    scaleY = s
                }
            }
            .pointerInput(isLocked, isInPip, isMiniPlayer, activeFullscreen, state.isCastRemoteMode) {
                if (isLocked || isInPip || isMiniPlayer) return@pointerInput
                var accumY = 0f
                var triggered = false
                detectVerticalDragGestures(
                    onDragStart = {
                        accumY = 0f
                        triggered = false
                        isVerticalDragging = true
                    },
                    onDragEnd = {
                        isVerticalDragging = false
                        verticalDragOffset = 0f
                    },
                    onDragCancel = {
                        isVerticalDragging = false
                        verticalDragOffset = 0f
                    },
                    onVerticalDrag = { _, dragAmount ->
                        accumY += dragAmount
                        verticalDragOffset = accumY.coerceIn(-140f, 180f)
                        if (!triggered) {
                            if (accumY < -95f && !activeFullscreen && !state.isCastRemoteMode) {
                                triggered = true
                                isVerticalDragging = false
                                verticalDragOffset = 0f
                                onSetFullscreen(true)
                            } else if (accumY > 95f) {
                                triggered = true
                                isVerticalDragging = false
                                verticalDragOffset = 0f
                                if (activeFullscreen) {
                                    handleExitFullscreen()
                                } else {
                                    if (!state.isCastRemoteMode) controlsVisible = false
                                    onMinimize()
                                }
                            }
                        }
                    }
                )
            }
    ) {
        // Persistent Video Surface
        if (!state.isCastRemoteMode) {
            AndroidView(
                modifier = Modifier.fillMaxSize(),
                factory = { ctx ->
                    SurfaceView(ctx).apply {
                        addOnLayoutChangeListener { _, left, top, right, bottom, oldLeft, oldTop, oldRight, oldBottom ->
                            val w = right - left
                            val h = bottom - top
                            if (w > 0 && h > 0 && (w != oldRight - oldLeft || h != oldBottom - oldTop)) {
                                onSurfaceSizeChanged(w, h)
                            }
                        }
                        holder.addCallback(object : SurfaceHolder.Callback {
                            override fun surfaceCreated(holder: SurfaceHolder) {
                                onAttachSurface(holder.surface)
                                val frame = holder.surfaceFrame
                                if (frame.width() > 0 && frame.height() > 0) {
                                    onSurfaceSizeChanged(frame.width(), frame.height())
                                }
                            }
                            override fun surfaceChanged(holder: SurfaceHolder, format: Int, width: Int, height: Int) {
                                onAttachSurface(holder.surface)
                                onSurfaceSizeChanged(width, height)
                            }
                            override fun surfaceDestroyed(holder: SurfaceHolder) = onAttachSurface(null)
                        })
                    }
                }
            )
        } else {
            val artUrl = state.selectedTitle?.backdropUrl ?: state.selectedTitle?.posterUrl
            Box(modifier = Modifier.fillMaxSize().background(MediaTokens.BgObsidian)) {
                if (!artUrl.isNullOrBlank()) {
                    AsyncImage(
                        model = artUrl,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                }
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                0f to Color(0x9908090D),
                                0.5f to Color(0xB308090D),
                                1f to Color(0xEC08090D)
                            )
                        )
                )
                if (isMiniPlayer) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.Center)
                            .size(38.dp)
                            .clip(CircleShape)
                            .background(Color(0xAA08090D))
                            .border(1.dp, MediaTokens.AccentIndigoBright, CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            Icons.Default.CastConnected,
                            contentDescription = "Na TV",
                            tint = MediaTokens.AccentIndigoBright,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }
        }

        // Loading / Error Status
        if (!isInPip && !state.playerState.statusMessage.isNullOrBlank()) {
            Surface(
                color = Color(0xCC0A0B0F),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.align(Alignment.Center)
            ) {
                Text(
                    state.playerState.statusMessage,
                    color = Color.White,
                    fontSize = 13.sp,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp)
                )
            }
        } else if (!isInPip && !state.isCastRemoteMode && state.playerState.activeUrl != null && durationMs <= 0L) {
            CircularProgressIndicator(
                color = MediaTokens.AccentIndigoBright,
                strokeWidth = 3.dp,
                modifier = Modifier.align(Alignment.Center).size(40.dp)
            )
        }

        // Hold-to-2x Speed Pill
        AnimatedVisibility(
            visible = speedBoostActive && !isInPip,
            enter = slideInVertically(
                animationSpec = spring(dampingRatio = 0.78f, stiffness = Spring.StiffnessMedium)
            ) { -it } + fadeIn(tween(110)),
            exit = slideOutVertically(tween(110)) { -it } + fadeOut(tween(100)),
            modifier = Modifier.align(Alignment.TopCenter).padding(top = 18.dp)
        ) {
            Surface(
                color = Color(0xD80A0B0F),
                shape = CircleShape,
                border = BorderStroke(1.dp, MediaTokens.AccentIndigoBright)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text("2x Velocidade", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    Icon(Icons.Default.FastForward, contentDescription = null, tint = MediaTokens.AccentTint, modifier = Modifier.size(15.dp))
                }
            }
        }

        // Double-Tap Accumulating Ripple Overlay
        AnimatedVisibility(
            visible = seekRippleSide != 0 && !isInPip,
            enter = fadeIn(tween(100)) + scaleIn(initialScale = 0.85f, animationSpec = tween(140)),
            exit = fadeOut(tween(150)) + scaleOut(targetScale = 1.06f, animationSpec = tween(150)),
            modifier = Modifier
                .align(if (seekRippleSide < 0) Alignment.CenterStart else Alignment.CenterEnd)
                .fillMaxWidth(0.38f)
                .fillMaxHeight()
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.radialGradient(
                            colors = listOf(Color(0x45FFFFFF), Color(0x14FFFFFF), Color.Transparent)
                        )
                    ),
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(
                        imageVector = if (seekRippleSide < 0) Icons.Default.FastRewind else Icons.Default.FastForward,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(28.dp)
                    )
                    AnimatedContent(
                        targetState = seekRippleAccumSec,
                        transitionSpec = {
                            (scaleIn(initialScale = 0.75f, animationSpec = tween(110)) + fadeIn(tween(100))) togetherWith
                                (scaleOut(targetScale = 1.15f, animationSpec = tween(90)) + fadeOut(tween(80)))
                        },
                        label = "seek_accum_pop"
                    ) { sec ->
                        Text(
                            text = if (seekRippleSide < 0) "-${sec}s" else "+${sec}s",
                            color = Color.White,
                            fontWeight = FontWeight.Bold,
                            fontSize = 13.sp
                        )
                    }
                }
            }
        }

        // Auto-Play Next Episode Pill
        AnimatedVisibility(
            visible = showNextEpCountdown,
            enter = slideInVertically(
                animationSpec = spring(dampingRatio = 0.82f, stiffness = Spring.StiffnessMediumLow)
            ) { it / 2 } + fadeIn(tween(180)),
            exit = slideOutVertically(tween(150)) { it / 2 } + fadeOut(tween(150)),
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(end = 14.dp, bottom = if (controlsVisible) 86.dp else 20.dp)
        ) {
            nextEpisode?.let { next ->
                Surface(
                    color = Color(0xE811131A),
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.dp, MediaTokens.AccentIndigoBright)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Column {
                            Text(
                                if (state.isNextEpisodePreloaded) "A seguir · Pronto" else "A seguir",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (state.isNextEpisodePreloaded) MediaTokens.Success else MediaTokens.AccentTint
                            )
                            Text(
                                "T${next.season}:E${next.episode} (${(remainingMs / 1000L)}s)",
                                style = MaterialTheme.typography.labelMedium,
                                color = Color.White
                            )
                        }
                        IconButton(
                            onClick = { nextEpDismissedForUrl = state.playerState.activeUrl },
                            modifier = Modifier.size(28.dp)
                        ) {
                            Icon(Icons.Default.Close, contentDescription = "Cancelar", tint = MediaTokens.TextMuted, modifier = Modifier.size(16.dp))
                        }
                        Button(
                            onClick = onPlayNextEpisode,
                            shape = CircleShape,
                            colors = ButtonDefaults.buttonColors(containerColor = MediaTokens.AccentIndigo),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp)
                        ) {
                            Text("Ver agora", fontSize = 12.sp)
                        }
                    }
                }
            }
        }

        // Main Unlocked Controls Overlay
        AnimatedVisibility(
            visible = controlsVisible && !isLocked && !isInPip,
            enter = fadeIn(tween(MediaTokens.ANIM_MS)),
            exit = fadeOut(tween(MediaTokens.ANIM_MS)),
            modifier = Modifier.fillMaxSize()
        ) {
            Box(modifier = Modifier.fillMaxSize()) {
                // Top Scrim Bar
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .align(Alignment.TopCenter)
                        .background(Brush.verticalGradient(0f to Color(0xCC000000), 1f to Color.Transparent))
                        .then(if (activeFullscreen) Modifier.statusBarsPadding() else Modifier)
                        .padding(horizontal = 8.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = {
                        if (activeFullscreen) handleExitFullscreen() else onMinimize()
                    }) {
                        Icon(
                            Icons.Default.ExpandMore,
                            contentDescription = if (activeFullscreen) "Sair da tela cheia" else "Minimizar",
                            tint = Color.White,
                            modifier = Modifier.size(28.dp)
                        )
                    }
                    if (activeFullscreen) {
                        Column(modifier = Modifier.weight(1f).padding(horizontal = 6.dp)) {
                            Text(
                                text = state.selectedTitle?.title ?: "HomeCore",
                                color = Color.White,
                                fontWeight = FontWeight.Bold,
                                fontSize = 14.5.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            state.selectedEpisode?.let { ep ->
                                Text(
                                    text = "T${ep.season}:E${ep.episode} · ${ep.title}",
                                    color = Color(0xCCFFFFFF),
                                    fontSize = 11.5.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    } else if (state.isCastRemoteMode) {
                        Spacer(Modifier.weight(1f))
                        Surface(
                            color = Color(0xCC0D1018),
                            shape = CircleShape,
                            border = BorderStroke(1.dp, MediaTokens.AccentIndigoBright)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(7.dp)
                                        .clip(CircleShape)
                                        .background(if (durationMs > 0L) MediaTokens.Success else MediaTokens.AccentIndigoBright)
                                )
                                Text(
                                    text = if (durationMs > 0L) "Transmitindo na TV" else "Conectando à TV...",
                                    color = Color.White,
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1
                                )
                            }
                        }
                        Spacer(Modifier.weight(1f))
                    } else {
                        Spacer(Modifier.weight(1f))
                    }
                    IconButton(onClick = onToggleCast) {
                        Icon(
                            imageVector = if (state.isCastRemoteMode) Icons.Default.CastConnected else Icons.Default.Cast,
                            contentDescription = "TV",
                            tint = if (state.isCastRemoteMode) MediaTokens.AccentIndigoBright else Color.White,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    if (activeFullscreen && !state.isCastRemoteMode) {
                        IconButton(onClick = { isLocked = true; controlsVisible = true }) {
                            Icon(Icons.Default.LockOpen, contentDescription = "Bloquear", tint = Color.White, modifier = Modifier.size(20.dp))
                        }
                    }
                    if (!state.isCastRemoteMode) {
                        IconButton(onClick = onEnterPip) {
                            Icon(Icons.Default.PictureInPictureAlt, contentDescription = "PiP", tint = Color.White, modifier = Modifier.size(20.dp))
                        }
                    }
                }

                // Refined Translucent Center Controls
                val rewInteraction = remember { MutableInteractionSource() }
                val playInteraction = remember { MutableInteractionSource() }
                val fwdInteraction = remember { MutableInteractionSource() }
                Row(
                    modifier = Modifier.align(Alignment.Center),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(if (activeFullscreen) 36.dp else 20.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(if (activeFullscreen) 52.dp else 44.dp)
                            .clip(CircleShape)
                            .clickable(
                                interactionSource = rewInteraction,
                                indication = LocalIndication.current
                            ) {
                                rewKick++
                                onSeekBy(-10_000L)
                                interactionTick++
                            }
                            .pressScale(rewInteraction, pressedScale = 0.88f)
                            .clip(CircleShape)
                            .background(Color(0x6608090D)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            Icons.Default.Replay10,
                            contentDescription = "-10s",
                            tint = Color.White,
                            modifier = Modifier
                                .size(if (activeFullscreen) 28.dp else 24.dp)
                                .graphicsLayer { rotationZ = rewRotation }
                        )
                    }
                    Box(
                        modifier = Modifier
                            .size(if (activeFullscreen) 66.dp else if (state.isCastRemoteMode) 62.dp else 56.dp)
                            .clip(CircleShape)
                            .clickable(
                                interactionSource = playInteraction,
                                indication = LocalIndication.current
                            ) {
                                onTogglePlayPause()
                                interactionTick++
                            }
                            .pressScale(playInteraction, pressedScale = 0.90f)
                            .clip(CircleShape)
                            .background(if (state.isCastRemoteMode) Color(0xCC11131A) else Color(0xB808090D))
                            .border(
                                if (state.isCastRemoteMode) 2.dp else 1.5.dp,
                                if (state.isCastRemoteMode) MediaTokens.AccentIndigoBright else Color(0x55FFFFFF),
                                CircleShape
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        if (state.isCastRemoteMode && state.isLoading) {
                            CircularProgressIndicator(
                                color = MediaTokens.AccentIndigoBright,
                                strokeWidth = 2.5.dp,
                                modifier = Modifier.size(26.dp)
                            )
                        } else {
                            AnimatedContent(
                                targetState = isPlaying,
                                transitionSpec = {
                                    (scaleIn(initialScale = 0.65f, animationSpec = tween(140)) + fadeIn(tween(130))) togetherWith
                                        (scaleOut(targetScale = 0.65f, animationSpec = tween(110)) + fadeOut(tween(100)))
                                },
                                label = "center_play_morph"
                            ) { playing ->
                                Icon(
                                    imageVector = if (playing) Icons.Default.Pause else Icons.Default.PlayArrow,
                                    contentDescription = if (playing) "Pausar" else "Play",
                                    tint = Color.White,
                                    modifier = Modifier.size(if (activeFullscreen) 34.dp else 32.dp)
                                )
                            }
                        }
                    }
                    Box(
                        modifier = Modifier
                            .size(if (activeFullscreen) 52.dp else 44.dp)
                            .clip(CircleShape)
                            .clickable(
                                interactionSource = fwdInteraction,
                                indication = LocalIndication.current
                            ) {
                                fwdKick++
                                onSeekBy(10_000L)
                                interactionTick++
                            }
                            .pressScale(fwdInteraction, pressedScale = 0.88f)
                            .clip(CircleShape)
                            .background(Color(0x6608090D)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            Icons.Default.Forward10,
                            contentDescription = "+10s",
                            tint = Color.White,
                            modifier = Modifier
                                .size(if (activeFullscreen) 28.dp else 24.dp)
                                .graphicsLayer { rotationZ = fwdRotation }
                        )
                    }
                    if (state.isCastRemoteMode && nextEpisode != null) {
                        IconButton(
                            onClick = { onPlayNextEpisode(); interactionTick++ },
                            modifier = Modifier
                                .size(40.dp)
                                .clip(CircleShape)
                                .background(Color(0x6608090D))
                        ) {
                            Icon(Icons.Default.SkipNext, contentDescription = "Próximo episódio", tint = Color.White, modifier = Modifier.size(22.dp))
                        }
                    }
                }

                // Bottom Chrome: Seekbar + Timestamp + Fullscreen Controls
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .align(Alignment.BottomCenter)
                        .background(Brush.verticalGradient(0f to Color.Transparent, 0.4f to Color(0xB3000000), 1f to Color(0xE8000000)))
                        .then(if (activeFullscreen) Modifier.navigationBarsPadding() else Modifier)
                        .padding(horizontal = 12.dp, vertical = 6.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = if (durationMs > 0L) {
                                if (showRemaining) "-${formatMediaTime(effectiveRemaining)} / ${formatMediaTime(durationMs)}"
                                else "${formatMediaTime(effectivePos)} / ${formatMediaTime(durationMs)}"
                            } else formatMediaTime(effectivePos),
                            fontFamily = FontFamily.Monospace,
                            fontSize = 11.5.sp,
                            color = Color.White,
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .clickable { showRemaining = !showRemaining }
                                .padding(horizontal = 4.dp, vertical = 2.dp)
                        )
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            if (activeFullscreen) {
                                if (nextEpisode != null) {
                                    IconButton(onClick = onPlayNextEpisode, modifier = Modifier.size(34.dp)) {
                                        Icon(Icons.Default.SkipNext, contentDescription = "Próximo", tint = Color.White, modifier = Modifier.size(20.dp))
                                    }
                                }
                                IconButton(
                                    onClick = { onRefreshAudioTracks(); showAudioSheet = true },
                                    modifier = Modifier.size(34.dp)
                                ) {
                                    Icon(Icons.Default.Audiotrack, contentDescription = "Áudio", tint = Color.White, modifier = Modifier.size(19.dp))
                                }
                                IconButton(
                                    onClick = { showSubsSheet = true },
                                    modifier = Modifier.size(34.dp)
                                ) {
                                    Icon(Icons.Default.Subtitles, contentDescription = "Legendas", tint = Color.White, modifier = Modifier.size(19.dp))
                                }
                                IconButton(
                                    onClick = { showSpeedSheet = true },
                                    modifier = Modifier.size(34.dp)
                                ) {
                                    Icon(Icons.Default.Speed, contentDescription = "Velocidade", tint = Color.White, modifier = Modifier.size(19.dp))
                                }
                                if (state.selectedTitle?.episodes?.isNotEmpty() == true) {
                                    IconButton(
                                        onClick = { showEpisodesSheet = true },
                                        modifier = Modifier.size(34.dp)
                                    ) {
                                        Icon(Icons.AutoMirrored.Filled.PlaylistPlay, contentDescription = "Episódios", tint = Color.White, modifier = Modifier.size(21.dp))
                                    }
                                }
                                IconButton(
                                    onClick = { onLoadStreamsInPlace(); showSourcesSheet = true },
                                    modifier = Modifier.size(34.dp)
                                ) {
                                    Icon(Icons.Default.Tune, contentDescription = "Fontes", tint = Color.White, modifier = Modifier.size(19.dp))
                                }
                            }
                            if (!state.isCastRemoteMode) {
                                IconButton(
                                    onClick = {
                                        if (activeFullscreen) handleExitFullscreen() else onSetFullscreen(true)
                                        interactionTick++
                                    },
                                    modifier = Modifier.size(34.dp)
                                ) {
                                    Icon(
                                        imageVector = if (activeFullscreen) Icons.Default.FullscreenExit else Icons.Default.Fullscreen,
                                        contentDescription = if (activeFullscreen) "Sair" else "Tela cheia",
                                        tint = Color.White,
                                        modifier = Modifier.size(22.dp)
                                    )
                                }
                            }
                        }
                    }

                    YoutubeSeekBar(
                        positionMs = effectivePos,
                        durationMs = durationMs,
                        onSeekTo = { target ->
                            onSeekTo(target)
                            interactionTick++
                        },
                        onScrubChange = { scrubbing, pos ->
                            isScrubbing = scrubbing
                            scrubPositionMs = pos
                            interactionTick++
                        }
                    )
                }
            }
        }

        // Locked Controls Unlock Pill
        AnimatedVisibility(
            visible = isLocked && controlsVisible && !isInPip,
            enter = fadeIn(tween(120)),
            exit = fadeOut(tween(150)),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(bottom = 26.dp)
        ) {
            Surface(
                color = Color(0xE011131A),
                shape = CircleShape,
                border = BorderStroke(1.dp, MediaTokens.BorderStrong),
                modifier = Modifier.clickable { isLocked = false; controlsVisible = true; interactionTick++ }
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 18.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(Icons.Default.Lock, contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp))
                    Text("Toque para desbloquear", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }

    // Audio Sheet
    if (showAudioSheet || showAudioSheetExternal) {
        val dismiss = { showAudioSheet = false; onDismissAudioSheetExternal() }
        ModalBottomSheet(
            onDismissRequest = dismiss,
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = MediaTokens.SurfaceLow
        ) {
            Column(
                modifier = Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 18.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text("Faixa de Áudio", style = MaterialTheme.typography.titleLarge, color = Color.White)
                val sheetAudioTracks = if (state.isCastRemoteMode) state.castAudioTracks else state.playerState.audioTracks
                val sheetSelectedAudioId = if (state.isCastRemoteMode) state.castSelectedAudioTrackId else state.playerState.selectedAudioTrackId
                if (sheetAudioTracks.isEmpty()) {
                    Text(
                        text = if (state.isCastRemoteMode) {
                            "Carregando faixas de áudio da transmissão na TV..."
                        } else {
                            "Áudio automático ativo (Original → Inglês → Português)."
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = MediaTokens.TextMuted,
                        modifier = Modifier.padding(vertical = 12.dp)
                    )
                } else {
                    sheetAudioTracks.forEach { track ->
                        val active = track.selected || track.id == sheetSelectedAudioId
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(if (active) MediaTokens.AccentSoft else MediaTokens.SurfaceCard)
                                .border(1.dp, if (active) MediaTokens.AccentIndigoBright else MediaTokens.BorderSubtle, RoundedCornerShape(12.dp))
                                .clickable { onSelectAudioTrack(track.id); dismiss() }
                                .padding(14.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            val label = listOfNotNull(
                                track.lang?.uppercase() ?: "Faixa ${track.id}",
                                track.title?.takeIf { it.isNotBlank() }
                            ).joinToString(" · ")
                            Text(label, color = Color.White, fontWeight = FontWeight.SemiBold)
                            if (active) Icon(Icons.Default.Check, contentDescription = null, tint = MediaTokens.AccentTint)
                        }
                    }
                }
                Spacer(Modifier.height(10.dp))
            }
        }
    }

    // Subtitles & Sync Sheet
    if (showSubsSheet || showSubsSheetExternal) {
        val dismiss = { showSubsSheet = false; onDismissSubsSheetExternal() }
        ModalBottomSheet(
            onDismissRequest = dismiss,
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = MediaTokens.SurfaceLow
        ) {
            Column(
                modifier = Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 18.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text("Legendas", style = MaterialTheme.typography.titleLarge, color = Color.White)

                val embeddedList = if (state.isCastRemoteMode) state.castEmbeddedSubTracks else state.playerState.embeddedSubTracks
                val activeEmbeddedSubId = if (state.isCastRemoteMode) state.castActiveEmbeddedSubId else state.playerState.activeEmbeddedSubId
                if (embeddedList.isNotEmpty()) {
                    Text("EMBUTIDAS NO VÍDEO (SYNC EXATO)", style = MaterialTheme.typography.labelSmall, color = MediaTokens.AccentTint)
                    embeddedList.forEach { sub ->
                        val active = activeEmbeddedSubId == sub.id
                        val langLabel = when (sub.lang?.lowercase()) {
                            "eng", "en" -> "Inglês"
                            "por", "pob", "pt" -> "Português"
                            else -> sub.lang?.uppercase() ?: "Faixa ${sub.id}"
                        }
                        val detailText = listOfNotNull(sub.title?.takeIf { it.isNotBlank() }, sub.codec?.uppercase()).joinToString(" · ")
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(if (active) MediaTokens.AccentSoft else MediaTokens.SurfaceCard)
                                .border(1.dp, if (active) MediaTokens.AccentIndigoBright else MediaTokens.BorderSubtle, RoundedCornerShape(12.dp))
                                .clickable { onSelectEmbeddedSub(sub.id); dismiss() }
                                .padding(horizontal = 14.dp, vertical = 12.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("$langLabel (embutida)", color = Color.White, fontWeight = FontWeight.SemiBold)
                                if (detailText.isNotBlank()) Text(detailText, style = MaterialTheme.typography.bodySmall, color = MediaTokens.TextMuted)
                            }
                            if (active) Icon(Icons.Default.Check, contentDescription = null, tint = MediaTokens.AccentTint)
                        }
                    }
                    if (state.subtitleGroups.isNotEmpty()) {
                        Text("EXTERNAS (ONLINE)", style = MaterialTheme.typography.labelSmall, color = MediaTokens.TextMuted, modifier = Modifier.padding(top = 4.dp))
                    }
                }

                if (embeddedList.isEmpty() && state.subtitleGroups.isEmpty()) {
                    Text(
                        text = "Nenhuma legenda em Inglês ou Português encontrada.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MediaTokens.TextMuted
                    )
                }

                state.subtitleGroups.keys.forEach { normLang ->
                    val list = state.subtitleGroups[normLang].orEmpty()
                    val idx = state.subtitleGroupIdx[normLang] ?: 0
                    val selected = activeEmbeddedSubId == null && state.activeSubNormLang == normLang && state.activeSubtitle != null
                    val name = when (normLang) { "en" -> "Inglês"; "pt" -> "Português"; else -> normLang.uppercase() }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(if (selected) MediaTokens.AccentSoft else MediaTokens.SurfaceCard)
                            .border(1.dp, if (selected) MediaTokens.AccentIndigoBright else MediaTokens.BorderSubtle, RoundedCornerShape(12.dp))
                            .clickable { onSelectSubLang(normLang, false) }
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text(name, color = Color.White, fontWeight = FontWeight.SemiBold)
                            if (list.size > 1) Text("Versão ${idx + 1}/${list.size}", style = MaterialTheme.typography.bodySmall, color = MediaTokens.TextMuted)
                        }
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            if (selected && list.size > 1) {
                                OutlinedButton(
                                    onClick = { onSelectSubLang(normLang, true) },
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                                    shape = CircleShape
                                ) {
                                    Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(14.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Outra", fontSize = 11.sp)
                                }
                            }
                            if (selected) Icon(Icons.Default.Check, contentDescription = null, tint = MediaTokens.AccentTint)
                        }
                    }
                }

                val isOff = state.activeSubtitle == null && activeEmbeddedSubId == null
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(if (isOff) MediaTokens.AccentSoft else MediaTokens.SurfaceCard)
                        .border(1.dp, if (isOff) MediaTokens.AccentIndigoBright else MediaTokens.BorderSubtle, RoundedCornerShape(12.dp))
                        .clickable { onDisableSubs(); dismiss() }
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Desligada", color = Color.White, fontWeight = FontWeight.SemiBold)
                    if (isOff) Icon(Icons.Default.Check, contentDescription = null, tint = MediaTokens.AccentTint)
                }

                HorizontalDivider(color = MediaTokens.BorderSubtle)

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text("Sincronia", color = Color.White, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                        Text(
                            "${if (state.subtitleOffsetMs >= 0) "+" else ""}${state.subtitleOffsetMs} ms",
                            fontFamily = FontFamily.Monospace,
                            fontSize = 12.sp,
                            color = MediaTokens.TextMuted
                        )
                    }
                    Button(
                        onClick = onAutoSync,
                        enabled = !state.isSyncingSub && state.activeSubtitle != null,
                        colors = ButtonDefaults.buttonColors(containerColor = MediaTokens.AccentIndigo),
                        shape = CircleShape,
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp)
                    ) {
                        Text(if (state.isSyncingSub) "Sincronizando..." else "Auto-Sync", fontSize = 12.sp)
                    }
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(-250L, -100L, 100L, 250L).forEach { delta ->
                        OutlinedButton(
                            onClick = { onAdjustOffset(delta) },
                            modifier = Modifier.weight(1f),
                            shape = CircleShape,
                            contentPadding = PaddingValues(0.dp)
                        ) {
                            Text("${if (delta > 0) "+" else ""}$delta", fontSize = 11.5.sp)
                        }
                    }
                }
                Spacer(Modifier.height(10.dp))
            }
        }
    }

    // Speed Sheet
    if (showSpeedSheet || showSpeedSheetExternal) {
        val dismiss = { showSpeedSheet = false; onDismissSpeedSheetExternal() }
        val speeds = listOf(0.5f, 0.75f, 1.0f, 1.25f, 1.5f, 2.0f)
        ModalBottomSheet(
            onDismissRequest = dismiss,
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = MediaTokens.SurfaceLow
        ) {
            Column(
                modifier = Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 18.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text("Velocidade de reprodução", style = MaterialTheme.typography.titleLarge, color = Color.White)
                speeds.forEach { sp ->
                    val active = abs(state.playerState.speed - sp) < 0.04f
                    val label = if (sp == 1.0f) "1.0x (Normal)" else "${sp}x"
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(if (active) MediaTokens.AccentSoft else MediaTokens.SurfaceCard)
                            .border(1.dp, if (active) MediaTokens.AccentIndigoBright else MediaTokens.BorderSubtle, RoundedCornerShape(12.dp))
                            .clickable { onSetSpeed(sp); dismiss() }
                            .padding(14.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(label, color = Color.White, fontWeight = FontWeight.SemiBold, fontFamily = FontFamily.Monospace)
                        if (active) Icon(Icons.Default.Check, contentDescription = null, tint = MediaTokens.AccentTint)
                    }
                }
                Spacer(Modifier.height(10.dp))
            }
        }
    }

    // Sources Sheet
    if (showSourcesSheet || showSourcesSheetExternal) {
        SourcesBottomSheet(
            streams = state.streams,
            isLoading = state.isLoadingStreams,
            activeUrl = if (state.isCastRemoteMode) {
                state.castStreamUrl ?: state.remotePlaybackState?.streamUrl
            } else {
                state.playerState.activeUrl
            },
            onDismiss = { showSourcesSheet = false; onDismissSourcesSheetExternal() },
            onSelectStream = onPlayStream
        )
    }

    // Landscape Episodes Switcher Sheet
    if (showEpisodesSheet) {
        val allEpisodes = state.selectedTitle?.episodes.orEmpty()
        val seasons = remember(allEpisodes) { allEpisodes.map { it.season }.distinct().sorted() }
        val currentSeason = state.selectedEpisode?.season?.takeIf { it in seasons } ?: seasons.firstOrNull() ?: 1
        var sheetSeason by remember(state.selectedTitle?.id, seasons, currentSeason) { mutableIntStateOf(currentSeason) }
        val seasonEpisodes = remember(allEpisodes, sheetSeason) { allEpisodes.filter { it.season == sheetSeason } }
        val seasonRowState = rememberLazyListState()
        val epListState = rememberLazyListState()

        LaunchedEffect(seasons, sheetSeason) {
            val sIdx = seasons.indexOf(sheetSeason)
            if (sIdx >= 0) seasonRowState.scrollToItem(sIdx)
        }
        LaunchedEffect(showEpisodesSheet, sheetSeason, state.selectedEpisode?.episode) {
            if (state.selectedEpisode?.season == sheetSeason) {
                val epIdx = seasonEpisodes.indexOfFirst { it.episode == state.selectedEpisode.episode }
                if (epIdx > 0) epListState.scrollToItem(epIdx)
            }
        }

        ModalBottomSheet(
            onDismissRequest = { showEpisodesSheet = false },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = MediaTokens.SurfaceLow
        ) {
            Column(modifier = Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 18.dp, vertical = 8.dp)) {
                Text(
                    text = state.selectedTitle?.title?.let { "$it · Temporada $sheetSeason" } ?: "Episódios",
                    style = MaterialTheme.typography.titleLarge,
                    color = Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (seasons.size > 1) {
                    Spacer(Modifier.height(10.dp))
                    LazyRow(state = seasonRowState, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(seasons, key = { "ls-$it" }) { s ->
                            FilterChip(
                                selected = s == sheetSeason,
                                onClick = { sheetSeason = s },
                                label = { Text("T$s") },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = MediaTokens.AccentSoft,
                                    selectedLabelColor = MediaTokens.AccentTint
                                )
                            )
                        }
                    }
                }
                Spacer(Modifier.height(10.dp))
                LazyColumn(
                    state = epListState,
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.height(320.dp)
                ) {
                    items(seasonEpisodes, key = { "ep-${it.season}-${it.episode}" }) { ep ->
                        val active = state.selectedEpisode?.season == ep.season && state.selectedEpisode?.episode == ep.episode
                        EpisodeCard(
                            episode = ep,
                            fallbackImageUrl = state.selectedTitle?.backdropUrl ?: state.selectedTitle?.posterUrl,
                            isCurrent = active,
                            onClick = { onSelectEpisode(ep); showEpisodesSheet = false }
                        )
                    }
                }
            }
        }
    }
}

/**
 * YouTube Portrait Watch Content rendered directly below the pinned 16:9 video stage.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun WatchPortraitDetailsColumn(
    state: MediaUiState,
    nextEpisode: MediaEpisode?,
    onPlayEpisode: (MediaEpisode) -> Unit,
    onPlayNextEpisode: () -> Unit,
    onOpenAudio: () -> Unit,
    onOpenSubs: () -> Unit,
    onOpenSpeed: () -> Unit,
    onOpenSources: () -> Unit,
    onToggleCast: () -> Unit,
    onEnterPip: () -> Unit,
    onEnterFullscreen: () -> Unit,
    onOpenTitle: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val detail = state.selectedTitle
    val isSeries = detail?.type.equals("series", ignoreCase = true) || !detail?.episodes.isNullOrEmpty()
    val allEpisodes = detail?.episodes.orEmpty()
    val seasons = remember(allEpisodes) { allEpisodes.map { it.season }.distinct().sorted() }
    var activeSeason by remember(detail?.id, seasons, state.selectedEpisode) {
        mutableIntStateOf(state.selectedEpisode?.season?.takeIf { it in seasons } ?: seasons.firstOrNull() ?: 1)
    }
    var descExpanded by remember(detail?.id) { mutableStateOf(false) }

    val seasonEpisodes = remember(allEpisodes, activeSeason) {
        allEpisodes.filter { it.season == activeSeason }
    }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .background(MediaTokens.BgObsidian),
        contentPadding = PaddingValues(top = 14.dp, bottom = 48.dp)
    ) {
        item(key = "watch_header") {
            Column(
                modifier = Modifier.padding(horizontal = 16.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = detail?.title ?: "Reproduzindo",
                    style = MaterialTheme.typography.headlineSmall,
                    color = Color.White,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                val metaParts = buildList {
                    state.selectedEpisode?.let { add("T${it.season}:E${it.episode} · ${it.title}") }
                    detail?.year?.let { add(it.toString()) }
                    detail?.rating?.takeIf { it > 0.0 }?.let { add("★ %.1f".format(it)) }
                }
                if (metaParts.isNotEmpty()) {
                    Text(
                        text = metaParts.joinToString(" • "),
                        style = MaterialTheme.typography.bodySmall,
                        color = MediaTokens.TextMuted
                    )
                }
            }
            Spacer(Modifier.height(12.dp))
        }

        // Scrollable YouTube Action Pills
        item(key = "action_pills") {
            LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (nextEpisode != null) {
                    item {
                        WatchActionPill(
                            icon = Icons.Default.SkipNext,
                            label = if (state.isNextEpisodePreloaded) "Próximo ep. · Pronto" else "Próximo ep.",
                            highlighted = true,
                            onClick = onPlayNextEpisode
                        )
                    }
                }
                item { WatchActionPill(Icons.Default.Audiotrack, "Áudio", onClick = onOpenAudio) }
                item { WatchActionPill(Icons.Default.Subtitles, "Legendas", onClick = onOpenSubs) }
                if (!state.isCastRemoteMode) {
                    item {
                        val spdLabel = if (state.playerState.speed % 1f == 0f) "${state.playerState.speed.toInt()}.0x" else "${state.playerState.speed}x"
                        WatchActionPill(Icons.Default.Speed, spdLabel, onClick = onOpenSpeed)
                    }
                }
                item { WatchActionPill(Icons.Default.Tune, "Fontes", onClick = onOpenSources) }
                item {
                    WatchActionPill(
                        icon = if (state.isCastRemoteMode) Icons.Default.CastConnected else Icons.Default.Cast,
                        label = if (state.isCastRemoteMode) "TV · Conectada" else "TV",
                        highlighted = state.isCastRemoteMode,
                        onClick = onToggleCast
                    )
                }
                if (!state.isCastRemoteMode) {
                    item { WatchActionPill(Icons.Default.PictureInPictureAlt, "PiP", onClick = onEnterPip) }
                    item { WatchActionPill(Icons.Default.Fullscreen, "Tela cheia", onClick = onEnterFullscreen) }
                }
            }
            Spacer(Modifier.height(14.dp))
        }

        // Collapsible Stitch Description Card
        item(key = "desc_card") {
            Surface(
                color = MediaTokens.SurfaceLow,
                shape = RoundedCornerShape(16.dp),
                border = BorderStroke(1.dp, MediaTokens.BorderSubtle),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
                    .animateContentSize(
                        animationSpec = spring(dampingRatio = 0.85f, stiffness = Spring.StiffnessMediumLow)
                    )
                    .clip(RoundedCornerShape(16.dp))
                    .clickable { descExpanded = !descExpanded }
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        detail?.let {
                            MetaBadgePill(
                                text = if (isSeries) "Série" else "Filme",
                                containerColor = MediaTokens.AccentSoft,
                                borderColor = Color(0x556366F1),
                                textColor = MediaTokens.AccentTint
                            )
                            it.originalLanguage?.takeIf { l -> l.isNotBlank() }?.let { l -> MetaBadgePill("Orig. ${l.uppercase()}") }
                            it.genres.take(3).forEach { g -> MetaBadgePill(g) }
                        }
                    }
                    val ov = state.selectedEpisode?.overview?.takeIf { it.isNotBlank() }
                        ?: detail?.overview?.takeIf { it.isNotBlank() }
                        ?: "Sem sinopse disponível."
                    Text(
                        text = ov,
                        style = MaterialTheme.typography.bodySmall,
                        color = MediaTokens.TextSecondary,
                        maxLines = if (descExpanded) Int.MAX_VALUE else 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            Spacer(Modifier.height(14.dp))
        }

        // Episodes (for series) or Recommendations (for movies)
        if (allEpisodes.isNotEmpty()) {
            item(key = "ep_header") {
                SectionHeader(title = "Episódios")
                if (seasons.size > 1) {
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 16.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(seasons, key = { "ws-$it" }) { s ->
                            val isSel = s == activeSeason
                            Surface(
                                color = if (isSel) MediaTokens.AccentSoft else MediaTokens.SurfaceCard,
                                shape = CircleShape,
                                border = BorderStroke(
                                    1.dp,
                                    if (isSel) MediaTokens.AccentIndigoBright else MediaTokens.BorderSubtle
                                ),
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .clickable { activeSeason = s }
                            ) {
                                Text(
                                    text = "T$s",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = if (isSel) MediaTokens.AccentTint else MediaTokens.TextMuted,
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp)
                                )
                            }
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                }
            }
            items(seasonEpisodes, key = { "ep-${it.season}-${it.episode}" }) { ep ->
                val isCurrent = state.selectedEpisode?.season == ep.season && state.selectedEpisode?.episode == ep.episode
                EpisodeCard(
                    episode = ep,
                    fallbackImageUrl = detail?.backdropUrl ?: detail?.posterUrl,
                    isCurrent = isCurrent,
                    onClick = { onPlayEpisode(ep) },
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 5.dp)
                )
            }
        } else {
            val recs = state.catalog.filter { it.id != detail?.id }.take(12)
            if (recs.isNotEmpty()) {
                item(key = "recs_header") {
                    SectionHeader(title = "A seguir")
                }
                val rows = recs.chunked(3)
                items(rows.size, key = { idx -> "rec-row-$idx" }) { idx ->
                    PosterGridRow(rowItems = rows[idx], onOpenTitle = onOpenTitle)
                }
            }
        }
    }
}

@Composable
private fun WatchActionPill(
    icon: ImageVector,
    label: String,
    highlighted: Boolean = false,
    onClick: () -> Unit
) {
    val bgColor by animateColorAsState(
        targetValue = if (highlighted) MediaTokens.AccentIndigo else MediaTokens.SurfaceCard,
        animationSpec = tween(160),
        label = "watch_pill_bg"
    )
    val borderColor by animateColorAsState(
        targetValue = if (highlighted) MediaTokens.AccentIndigoBright else MediaTokens.BorderSubtle,
        animationSpec = tween(160),
        label = "watch_pill_border"
    )
    val interactionSource = remember { MutableInteractionSource() }
    Surface(
        onClick = onClick,
        interactionSource = interactionSource,
        color = bgColor,
        shape = CircleShape,
        border = BorderStroke(1.dp, borderColor),
        modifier = Modifier.pressScale(interactionSource, pressedScale = 0.94f)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 13.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Icon(icon, contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp))
            Text(label, style = MaterialTheme.typography.labelMedium, color = Color.White, maxLines = 1)
        }
    }
}
