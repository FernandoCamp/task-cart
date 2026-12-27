package com.homecore.taskcart.media.ui

import android.content.res.Configuration
import android.os.SystemClock
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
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
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CastConnected
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.LinkOff
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PhoneAndroid
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.homecore.taskcart.media.clip.ClipSelection
import com.homecore.taskcart.media.clip.createInitialClipSelection
import kotlinx.coroutines.delay
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Root coordinator implementing the Stitch Obsidian Cinema + YouTube-Fluid shell:
 * - Single Scaffold(contentWindowInsets = WindowInsets(0, 0, 0, 0))
 * - Auto-hiding M3 pill bottom bar on vertical scroll (150 ms)
 * - Portrait 16:9 YouTube Watch Page <-> Fullscreen Landscape <-> Docked Mini-Player Bar <-> System PiP
 *   all backed by ONE persistent SurfaceView instance so libmpv playback never resets.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MediaRootApp(
    viewModel: MediaViewModel,
    isInSystemPip: Boolean = false,
    onEnterPip: () -> Unit = {},
    onVideoStageBoundsChanged: (android.graphics.Rect) -> Unit = {}
) {
    val state by viewModel.uiState.collectAsState()
    val snackbarHostState = remember { SnackbarHostState() }
    val density = LocalDensity.current
    val configuration = LocalConfiguration.current
    val isPhysicalLandscape = configuration.orientation == Configuration.ORIENTATION_LANDSCAPE

    LaunchedEffect(state.errorMessage, state.infoMessage) {
        val msg = state.errorMessage ?: state.infoMessage
        if (!msg.isNullOrBlank()) {
            snackbarHostState.showSnackbar(msg)
            viewModel.clearMessages()
        }
    }

    val isPlayerLoaded = state.playerState.activeUrl != null || state.hasActiveCastPlayback
    val isWatchOpen = state.screen == MediaScreen.PLAYER || (isInSystemPip && isPlayerLoaded)
    val isFullscreenWatch = isWatchOpen && !state.isCastRemoteMode && (isInSystemPip || state.isFullscreenLandscape || isPhysicalLandscape)
    val showMiniPlayerBar = state.isMiniPlayer && !isWatchOpen && isPlayerLoaded
    val showBottomBarChrome = !isWatchOpen && (
        state.screen == MediaScreen.HOME ||
            state.screen == MediaScreen.SEARCH ||
            state.screen == MediaScreen.DOWNLOADS ||
            state.screen == MediaScreen.SETTINGS ||
            state.screen == MediaScreen.DETAIL
        )

    var showCastActionSheet by remember { mutableStateOf(false) }
    val onCastButtonClick: () -> Unit = {
        when {
            !state.isCastRemoteMode -> viewModel.activateCastMode()
            state.hasActiveCastPlayback -> showCastActionSheet = true
            else -> viewModel.deactivateCastMode()
        }
    }

    // External sheet triggers opened from Portrait Watch action pills
    var showAudioSheetExt by remember { mutableStateOf(false) }
    var showSubsSheetExt by remember { mutableStateOf(false) }
    var showSpeedSheetExt by remember { mutableStateOf(false) }
    var showSourcesSheetExt by remember { mutableStateOf(false) }

    // YouTube auto-hide bottom bar on scroll
    var bottomBarVisible by remember { mutableStateOf(true) }
    var bottomBarHeightPx by remember { mutableIntStateOf(0) }
    var accumulatedDy by remember { mutableFloatStateOf(0f) }
    val scrollThresholdPx = with(density) { 12.dp.toPx() }
    val navBarBottomDp = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val statusBarTopDp = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()

    LaunchedEffect(state.screen) {
        bottomBarVisible = true
        accumulatedDy = 0f
    }

    val canAutoHide by rememberUpdatedState(showBottomBarChrome)
    val bottomBarScrollConnection = remember(scrollThresholdPx) {
        object : NestedScrollConnection {
            override fun onPostScroll(
                consumed: Offset,
                available: Offset,
                source: NestedScrollSource
            ): Offset {
                if (!canAutoHide) return Offset.Zero
                val dy = consumed.y
                if ((dy < 0f && accumulatedDy > 0f) || (dy > 0f && accumulatedDy < 0f)) {
                    accumulatedDy = 0f
                }
                accumulatedDy += dy
                if (accumulatedDy <= -scrollThresholdPx) {
                    bottomBarVisible = false
                    accumulatedDy = 0f
                } else if (accumulatedDy >= scrollThresholdPx || (available.y >= scrollThresholdPx && dy >= 0f)) {
                    bottomBarVisible = true
                    accumulatedDy = 0f
                }
                return Offset.Zero
            }
        }
    }

    val measuredBottomBarDp = with(density) { bottomBarHeightPx.toDp() }
    val effectiveBottomBarDp = if (measuredBottomBarDp > 0.dp) measuredBottomBarDp else 70.dp + navBarBottomDp
    val animatedBottomInset by animateDpAsState(
        targetValue = if (showBottomBarChrome && bottomBarVisible) effectiveBottomBarDp else navBarBottomDp,
        animationSpec = tween(durationMillis = MediaTokens.ANIM_MS),
        label = "media_bottom_inset"
    )

    val nextEpisode = remember(state.selectedTitle, state.selectedEpisode) {
        viewModel.getNextEpisode(state)
    }

    // Precision clip editor state (anchored beneath live 16:9 video stage)
    var isClipEditorOpen by remember { mutableStateOf(false) }
    var clipSelection by remember { mutableStateOf<ClipSelection?>(null) }
    var isClipLoopPreviewing by remember { mutableStateOf(false) }
    var burnSubtitles by remember { mutableStateOf(false) }
    var lastClipSeekAtMs by remember { mutableLongStateOf(0L) }
    var lastLoopSeekAtMs by remember { mutableLongStateOf(0L) }
    var clipPendingSeekMs by remember { mutableStateOf<Long?>(null) }

    val activeClipMediaUrl = if (state.isCastRemoteMode) {
        state.castStreamUrl ?: state.remotePlaybackState?.streamUrl
    } else {
        state.playerState.activeUrl
    }
    val activePlayheadMs = if (state.isCastRemoteMode) {
        state.remotePlaybackState?.positionMs ?: state.playerState.positionMs
    } else {
        state.playerState.positionMs
    }
    val activeDurationMs = if (state.isCastRemoteMode) {
        state.remotePlaybackState?.durationMs ?: state.playerState.durationMs
    } else {
        state.playerState.durationMs
    }
    val isHttpClipSource = activeClipMediaUrl?.startsWith("http://") == true ||
        activeClipMediaUrl?.startsWith("https://") == true
    val activeEmbList = if (state.isCastRemoteMode) state.castEmbeddedSubTracks else state.playerState.embeddedSubTracks
    val activeEmbId = if (state.isCastRemoteMode) state.castActiveEmbeddedSubId else state.playerState.activeEmbeddedSubId
    val activeEmbTrack = activeEmbId?.let { id -> activeEmbList.firstOrNull { it.id == id } }
    val hasEmbeddedSub = activeEmbTrack != null
    val hasExternalHttpSub = activeEmbTrack == null &&
        (state.activeSubtitle?.url?.startsWith("http://") == true ||
            state.activeSubtitle?.url?.startsWith("https://") == true)
    val hasClipSubtitleOption = isHttpClipSource && (hasEmbeddedSub || hasExternalHttpSub)
    val clipSubtitleLabel = when {
        hasEmbeddedSub -> {
            val lang = activeEmbTrack?.lang?.uppercase()?.takeIf { it.isNotBlank() } ?: "EMB"
            val codecRaw = activeEmbTrack?.codec?.lowercase().orEmpty()
            val shortCodec = when {
                codecRaw.contains("pgs") -> "PGS"
                codecRaw.contains("dvd") || codecRaw.contains("vob") -> "VOB"
                codecRaw.contains("ass") || codecRaw.contains("ssa") -> "ASS"
                codecRaw.contains("subrip") || codecRaw.contains("srt") -> "SRT"
                codecRaw.contains("vtt") -> "VTT"
                else -> "embutida"
            }
            "$lang · $shortCodec"
        }
        hasExternalHttpSub -> state.activeSubtitle?.lang?.uppercase()?.takeIf { it.isNotBlank() }
        else -> null
    }

    val closeClipEditor: () -> Unit = {
        isClipLoopPreviewing = false
        clipPendingSeekMs = null
        isClipEditorOpen = false
        if (!state.clipExportState.isBusy) {
            viewModel.resetClipExportState()
        }
    }

    val openClipEditor: () -> Unit = {
        if (activeDurationMs > 0L) {
            clipSelection = createInitialClipSelection(activePlayheadMs, activeDurationMs)
            burnSubtitles = hasClipSubtitleOption
            isClipLoopPreviewing = false
            clipPendingSeekMs = null
            isClipEditorOpen = true
            if (!state.isCastRemoteMode && state.playerState.isPlaying) {
                viewModel.playerEngine.pause()
            }
            if (!state.clipExportState.isBusy) {
                viewModel.resetClipExportState()
            }
        }
    }

    LaunchedEffect(activeClipMediaUrl, state.selectedTitle?.id, isWatchOpen) {
        if (!isWatchOpen || activeClipMediaUrl == null) {
            isClipLoopPreviewing = false
            clipPendingSeekMs = null
            isClipEditorOpen = false
            clipSelection = null
        }
    }
    var lastClipSourceKey by remember { mutableStateOf<String?>(null) }
    val currentClipSourceKey = "${state.selectedTitle?.id.orEmpty()}|${activeClipMediaUrl.orEmpty()}"
    LaunchedEffect(currentClipSourceKey) {
        if (lastClipSourceKey != null && lastClipSourceKey != currentClipSourceKey && isClipEditorOpen) {
            isClipLoopPreviewing = false
            clipPendingSeekMs = null
            isClipEditorOpen = false
            clipSelection = null
            if (!state.clipExportState.isBusy) {
                viewModel.resetClipExportState()
            }
        }
        lastClipSourceKey = currentClipSourceKey
    }

    LaunchedEffect(clipPendingSeekMs) {
        val target = clipPendingSeekMs ?: return@LaunchedEffect
        if (state.isCastRemoteMode) {
            clipPendingSeekMs = null
            return@LaunchedEffect
        }
        val elapsed = SystemClock.elapsedRealtime() - lastClipSeekAtMs
        if (elapsed < 140L) {
            delay(140L - elapsed)
        }
        lastClipSeekAtMs = SystemClock.elapsedRealtime()
        viewModel.seekTo(target)
        clipPendingSeekMs = null
    }

    LaunchedEffect(
        isClipLoopPreviewing,
        state.isCastRemoteMode,
        clipSelection?.startMs,
        clipSelection?.endMs,
        state.playerState.positionMs
    ) {
        val sel = clipSelection
        if (!isClipLoopPreviewing || state.isCastRemoteMode || sel == null || !isClipEditorOpen) return@LaunchedEffect
        val now = SystemClock.elapsedRealtime()
        if (state.playerState.positionMs >= sel.endMs - 120L && now - lastLoopSeekAtMs >= 400L) {
            lastLoopSeekAtMs = now
            viewModel.seekTo(sel.startMs)
        }
    }

    BackHandler(enabled = state.screen != MediaScreen.HOME && !isInSystemPip) {
        viewModel.navigateBack()
    }
    BackHandler(enabled = isClipEditorOpen && isWatchOpen && !isInSystemPip) {
        closeClipEditor()
    }

    MediaTheme {
        Scaffold(
            containerColor = MediaTokens.BgObsidian,
            contentWindowInsets = WindowInsets(0, 0, 0, 0),
            snackbarHost = {
                SnackbarHost(
                    hostState = snackbarHostState,
                    modifier = Modifier.padding(
                        bottom = animatedBottomInset + if (showMiniPlayerBar) 74.dp else 8.dp
                    )
                )
            }
        ) { outerPadding ->
            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(outerPadding)
                    .nestedScroll(bottomBarScrollConnection)
            ) {
                val screenWidthDp = maxWidth
                val screenHeightDp = maxHeight
                val portraitVideoHeightDp = (screenWidthDp * 9f / 16f).coerceAtMost(320.dp)

                // LAYER 1: Browsing Screens with directional transitions
                if (!isFullscreenWatch) {
                    AnimatedContent(
                        targetState = if (state.screen == MediaScreen.PLAYER) state.previousScreen else state.screen,
                        transitionSpec = {
                            fadeIn(animationSpec = tween(MediaTokens.ANIM_MS)) togetherWith
                                fadeOut(animationSpec = tween(MediaTokens.ANIM_MS))
                        },
                        label = "media_browse_transition"
                    ) { screen ->
                        when (screen) {
                            MediaScreen.HOME -> MediaHomeScreen(
                                state = state,
                                onRefresh = viewModel::refreshHome,
                                onSelectCategory = viewModel::selectHomeCategory,
                                onSearchClick = viewModel::openSearch,
                                onCastClick = onCastButtonClick,
                                onOpenHistory = viewModel::openHistoryEntry,
                                onRemoveHistory = viewModel::removeFromContinueWatching,
                                onOpenTitleDetail = { id, s, e -> viewModel.openTitleDetailOnly(id, s, e) },
                                onQuickPlayTitle = viewModel::quickPlayTitle,
                                onSyncRecommendations = viewModel::syncRecommendationMetadata
                            )
                            MediaScreen.SEARCH -> MediaSearchScreen(
                                state = state,
                                onQueryChange = viewModel::updateSearchQuery,
                                onClearSearch = viewModel::clearSearch,
                                onSelectTypeFilter = viewModel::setSearchTypeFilter,
                                onSearch = { viewModel.runSearch(recordHistory = true) },
                                onOpenTitle = { id -> viewModel.openTitleDetailOnly(id) }
                            )
                            MediaScreen.DOWNLOADS -> MediaDownloadsScreen(
                                downloads = state.downloads,
                                codecCapabilities = state.downloadCodecCapabilities,
                                onPlayOffline = viewModel::playDownloaded,
                                onCancelDownload = viewModel::cancelDownload,
                                onRetryDownload = viewModel::retryDownload,
                                onDeleteDownload = viewModel::deleteDownload,
                                onOpenTitleDetail = { id, s, e -> viewModel.openTitleDetailOnly(id, s, e) }
                            )
                            MediaScreen.DETAIL -> MediaDetailScreen(
                                state = state,
                                onBack = viewModel::navigateBack,
                                onPlayBest = { ep -> viewModel.playBestFromDetail(ep) },
                                onLoadStreamsInPlace = { ep -> viewModel.loadDetailStreams(ep) },
                                onPlayStream = { stream, ep -> viewModel.playDetailStream(stream, ep) },
                                onDownload = { ep ->
                                    state.browsingTitle?.let { detail ->
                                        viewModel.enqueueDownload(detail, ep)
                                    }
                                },
                                onRateTitle = viewModel::rateTitle,
                                onClearRating = viewModel::clearRating
                            )
                            MediaScreen.STREAMS -> MediaStreamsScreen(
                                streams = state.streams,
                                isLoading = state.isLoading,
                                onBack = viewModel::navigateBack,
                                onPlayStream = viewModel::playStream
                            )
                            MediaScreen.SETTINGS -> MediaSettingsScreen(
                                state = state,
                                onSave = viewModel::saveConfig
                            )
                            MediaScreen.PLAYER -> Unit
                        }
                    }

                    if (state.isLoading && (state.screen != MediaScreen.HOME || state.catalog.isNotEmpty())) {
                        LinearProgressIndicator(
                            modifier = Modifier
                                .fillMaxWidth()
                                .align(Alignment.TopCenter),
                            color = MediaTokens.AccentIndigoBright,
                            trackColor = Color.Transparent
                        )
                    }
                }

                // LAYER 2: Portrait Watch Below-Video Details & Episodes (or Precision Clip Editor)
                if (isWatchOpen && !isFullscreenWatch) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(Color.Black)
                    ) {
                        val showClipPanel = isClipEditorOpen && clipSelection != null
                        AnimatedContent(
                            targetState = showClipPanel,
                            transitionSpec = {
                                fadeIn(animationSpec = tween(MediaTokens.ANIM_MS)) togetherWith
                                    fadeOut(animationSpec = tween(MediaTokens.ANIM_MS))
                            },
                            label = "watch_below_video_panel",
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(top = statusBarTopDp + portraitVideoHeightDp)
                        ) { editingClip ->
                            val currentSel = clipSelection
                            if (editingClip && currentSel != null) {
                                MediaClipEditorPanel(
                                    selection = currentSel,
                                    playheadMs = activePlayheadMs,
                                    exportState = state.clipExportState,
                                    isCastRemoteMode = state.isCastRemoteMode,
                                    isLoopPreviewing = isClipLoopPreviewing,
                                    hasSubtitleOption = hasClipSubtitleOption,
                                    subtitleLabel = clipSubtitleLabel,
                                    burnSubtitles = burnSubtitles,
                                    onSelectionChange = { updated, seekTargetMs ->
                                        clipSelection = updated
                                        if (seekTargetMs != null && !state.isCastRemoteMode) {
                                            if (isClipLoopPreviewing) {
                                                isClipLoopPreviewing = false
                                                viewModel.playerEngine.pause()
                                            }
                                            clipPendingSeekMs = seekTargetMs
                                        }
                                    },
                                    onToggleLoopPreview = {
                                        val sel = clipSelection
                                        if (!state.isCastRemoteMode && sel != null) {
                                            if (isClipLoopPreviewing) {
                                                isClipLoopPreviewing = false
                                                viewModel.playerEngine.pause()
                                            } else {
                                                lastLoopSeekAtMs = SystemClock.elapsedRealtime()
                                                viewModel.seekTo(sel.startMs)
                                                viewModel.playerEngine.play()
                                                isClipLoopPreviewing = true
                                            }
                                        }
                                    },
                                    onToggleBurnSubtitles = { burnSubtitles = it },
                                    onExport = {
                                        val sel = clipSelection ?: return@MediaClipEditorPanel
                                        if (isClipLoopPreviewing) {
                                            isClipLoopPreviewing = false
                                            if (!state.isCastRemoteMode) viewModel.playerEngine.pause()
                                        }
                                        viewModel.startClipExport(sel, burnSubtitles)
                                    },
                                    onCancelExport = viewModel::cancelClipExport,
                                    onResetExport = viewModel::resetClipExportState,
                                    onClose = closeClipEditor
                                )
                            } else {
                                WatchPortraitDetailsColumn(
                                    state = state,
                                    nextEpisode = nextEpisode,
                                    onPlayEpisode = { ep -> viewModel.playBestStream(ep) },
                                    onPlayNextEpisode = viewModel::playNextEpisode,
                                    onOpenAudio = {
                                        viewModel.refreshAudioTracks()
                                        showAudioSheetExt = true
                                    },
                                    onOpenSubs = { showSubsSheetExt = true },
                                    onOpenSpeed = { showSpeedSheetExt = true },
                                    onOpenSources = {
                                        viewModel.loadStreamsInPlace()
                                        showSourcesSheetExt = true
                                    },
                                    onToggleCast = onCastButtonClick,
                                    onEnterPip = onEnterPip,
                                    onEnterFullscreen = { viewModel.setFullscreenLandscape(true) },
                                    onOpenClipEditor = openClipEditor,
                                    onOpenTitle = { id -> viewModel.openTitleDetailOnly(id) }
                                )
                            }
                        }
                    }
                }

                // LAYER 3: Docked YouTube Mini-Player Bar (background & controls; video thumbnail sits cleanly on left via Layer 4)
                val miniHeightDp = 64.dp
                val miniBottomMarginDp = animatedBottomInset + 8.dp
                val miniHorizontalMarginDp = 10.dp
                var miniDragX by remember { mutableFloatStateOf(0f) }
                var miniDragY by remember { mutableFloatStateOf(0f) }
                var isDraggingMini by remember { mutableStateOf(false) }

                LaunchedEffect(showMiniPlayerBar) {
                    if (!showMiniPlayerBar) {
                        miniDragX = 0f
                        miniDragY = 0f
                        isDraggingMini = false
                    }
                }

                val displayMiniDragX by animateFloatAsState(
                    targetValue = miniDragX,
                    animationSpec = if (isDraggingMini) snap() else MediaMotion.SpringSnappy,
                    label = "mini_drag_x"
                )
                val displayMiniDragY by animateFloatAsState(
                    targetValue = miniDragY,
                    animationSpec = if (isDraggingMini) snap() else MediaMotion.SpringSnappy,
                    label = "mini_drag_y"
                )
                val miniAlpha = (1f - (abs(displayMiniDragX) / 360f)).coerceIn(0.25f, 1f)
                val miniScale = (1f - (abs(displayMiniDragX) / 2400f)).coerceIn(0.95f, 1f)

                AnimatedVisibility(
                    visible = showMiniPlayerBar,
                    enter = slideInVertically(
                        animationSpec = spring(dampingRatio = 0.82f, stiffness = Spring.StiffnessMediumLow)
                    ) { it } + fadeIn(tween(150)),
                    exit = slideOutVertically(tween(150)) { it } + fadeOut(tween(140)),
                    modifier = Modifier.align(Alignment.BottomCenter)
                ) {
                    val isPlaying = if (state.isCastRemoteMode) state.remotePlaybackState?.isPlaying == true else state.playerState.isPlaying
                    val posMs = if (state.isCastRemoteMode) state.remotePlaybackState?.positionMs ?: 0L else state.playerState.positionMs
                    val durMs = if (state.isCastRemoteMode) state.remotePlaybackState?.durationMs ?: 0L else state.playerState.durationMs
                    val rawProgress = if (durMs > 0L) (posMs.toFloat() / durMs.toFloat()).coerceIn(0f, 1f) else 0f
                    val animatedProgress by animateFloatAsState(
                        targetValue = rawProgress,
                        animationSpec = tween(150),
                        label = "mini_progress"
                    )

                    Surface(
                        color = MediaTokens.SurfaceLow,
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(
                            1.dp,
                            if (state.isCastRemoteMode) Color(0x776366F1) else MediaTokens.BorderStrong
                        ),
                        modifier = Modifier
                            .padding(horizontal = miniHorizontalMarginDp)
                            .padding(bottom = miniBottomMarginDp)
                            .offset { IntOffset(displayMiniDragX.roundToInt(), displayMiniDragY.roundToInt()) }
                            .graphicsLayer {
                                alpha = miniAlpha
                                scaleX = miniScale
                                scaleY = miniScale
                            }
                            .fillMaxWidth()
                            .height(miniHeightDp)
                            .shadow(16.dp, RoundedCornerShape(14.dp))
                            .pointerInput(Unit) {
                                var axis = 0 // 0 = undecided, 1 = horizontal, 2 = vertical
                                detectDragGestures(
                                    onDragStart = {
                                        axis = 0
                                        isDraggingMini = true
                                    },
                                    onDragEnd = {
                                        isDraggingMini = false
                                        when {
                                            axis == 1 && abs(miniDragX) > 220f -> viewModel.closeMiniPlayer()
                                            axis == 2 && miniDragY < -90f -> viewModel.expandMiniPlayer()
                                        }
                                        miniDragX = 0f
                                        miniDragY = 0f
                                        axis = 0
                                    },
                                    onDragCancel = {
                                        isDraggingMini = false
                                        miniDragX = 0f
                                        miniDragY = 0f
                                        axis = 0
                                    },
                                    onDrag = { change, dragAmount ->
                                        change.consume()
                                        if (axis == 0) {
                                            axis = if (abs(dragAmount.x) >= abs(dragAmount.y)) 1 else 2
                                        }
                                        if (axis == 1) {
                                            miniDragX += dragAmount.x
                                        } else {
                                            miniDragY = (miniDragY + dragAmount.y).coerceIn(-180f, 18f)
                                        }
                                    }
                                )
                            }
                            .clickable { viewModel.expandMiniPlayer() }
                    ) {
                        Box(modifier = Modifier.fillMaxSize()) {
                            // Top slim progress line
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(2.5.dp)
                                    .align(Alignment.TopCenter)
                                    .background(Color(0x28FFFFFF))
                            ) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth(animatedProgress)
                                        .fillMaxHeight()
                                        .background(MediaTokens.AccentIndigoBright)
                                )
                            }
                            Row(
                                modifier = Modifier.fillMaxSize(),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                // Reserve exact thumbnail slot for persistent SurfaceView in Layer 4
                                Spacer(Modifier.width(114.dp))
                                Column(
                                    modifier = Modifier.weight(1f).padding(horizontal = 10.dp),
                                    verticalArrangement = Arrangement.spacedBy(1.dp)
                                ) {
                                    Text(
                                        text = state.selectedTitle?.title
                                            ?: state.remotePlaybackState?.title?.takeIf { it.isNotBlank() }
                                            ?: if (state.isCastRemoteMode) "TV Samsung" else "Reproduzindo",
                                        style = MaterialTheme.typography.titleSmall,
                                        color = Color.White,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    val baseSub = state.selectedEpisode?.let { "T${it.season}E${it.episode} · ${it.title}" }
                                        ?: if (isPlaying) "Reproduzindo" else "Pausado"
                                    val sub = if (state.isCastRemoteMode) "Na TV · $baseSub" else baseSub
                                    Text(
                                        text = sub,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MediaTokens.TextMuted,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                IconButton(onClick = viewModel::togglePlayPause) {
                                    AnimatedContent(
                                        targetState = isPlaying,
                                        transitionSpec = {
                                            (scaleIn(initialScale = 0.7f, animationSpec = tween(130)) + fadeIn(tween(130))) togetherWith
                                                (scaleOut(targetScale = 0.7f, animationSpec = tween(100)) + fadeOut(tween(100)))
                                        },
                                        label = "mini_play_icon"
                                    ) { playing ->
                                        Icon(
                                            imageVector = if (playing) Icons.Default.Pause else Icons.Default.PlayArrow,
                                            contentDescription = if (playing) "Pausar" else "Play",
                                            tint = Color.White
                                        )
                                    }
                                }
                                IconButton(onClick = viewModel::closeMiniPlayer) {
                                    Icon(
                                        imageVector = Icons.Default.Close,
                                        contentDescription = "Fechar",
                                        tint = MediaTokens.TextMuted
                                    )
                                }
                            }
                        }
                    }
                }

                // LAYER 4: ONE Persistent Video Surface container with spring morph (Fullscreen <-> Portrait Watch <-> Mini Thumbnail <-> PiP)
                if (isWatchOpen || showMiniPlayerBar) {
                    val snapStage = isInSystemPip || isPhysicalLandscape
                    val targetStageX = when {
                        isFullscreenWatch || isWatchOpen -> 0.dp
                        else -> miniHorizontalMarginDp
                    }
                    val targetStageY = when {
                        isFullscreenWatch -> 0.dp
                        isWatchOpen -> statusBarTopDp
                        else -> (screenHeightDp - miniBottomMarginDp - miniHeightDp).coerceAtLeast(0.dp)
                    }
                    val targetStageW = when {
                        isFullscreenWatch || isWatchOpen -> screenWidthDp
                        else -> 114.dp
                    }
                    val targetStageH = when {
                        isFullscreenWatch -> screenHeightDp
                        isWatchOpen -> portraitVideoHeightDp
                        else -> miniHeightDp
                    }
                    val targetStageCorner = if (isFullscreenWatch || isWatchOpen) 0.dp else 14.dp
                    val stageAnimSpec = if (snapStage) snap() else MediaMotion.SpringDpSmooth

                    val stageX by animateDpAsState(targetStageX, stageAnimSpec, label = "stage_x")
                    val stageY by animateDpAsState(targetStageY, stageAnimSpec, label = "stage_y")
                    val stageW by animateDpAsState(targetStageW, stageAnimSpec, label = "stage_w")
                    val stageH by animateDpAsState(targetStageH, stageAnimSpec, label = "stage_h")
                    val stageCorner by animateDpAsState(targetStageCorner, stageAnimSpec, label = "stage_corner")

                    val safeStageW = stageW.coerceAtLeast(1.dp)
                    val safeStageH = stageH.coerceAtLeast(1.dp)
                    val safeStageCorner = stageCorner.coerceAtLeast(0.dp)

                    val stageShape = if (isFullscreenWatch || isWatchOpen) {
                        RoundedCornerShape(safeStageCorner)
                    } else {
                        RoundedCornerShape(topStart = safeStageCorner, bottomStart = safeStageCorner)
                    }

                    var latestStageRect by remember { mutableStateOf<android.graphics.Rect?>(null) }
                    val isStageAnimating = stageX != targetStageX ||
                        stageY != targetStageY ||
                        stageW != targetStageW ||
                        stageH != targetStageH
                    LaunchedEffect(latestStageRect, isDraggingMini, isStageAnimating, isInSystemPip, showMiniPlayerBar) {
                        val rect = latestStageRect ?: return@LaunchedEffect
                        if (isInSystemPip || isDraggingMini || isStageAnimating || showMiniPlayerBar) return@LaunchedEffect
                        delay(120L)
                        onVideoStageBoundsChanged(rect)
                    }

                    val stageModifier = Modifier
                        .offset {
                            val extraX = if (showMiniPlayerBar) displayMiniDragX.roundToInt() else 0
                            val extraY = if (showMiniPlayerBar) displayMiniDragY.roundToInt() else 0
                            IntOffset(stageX.roundToPx() + extraX, stageY.roundToPx() + extraY)
                        }
                        .width(safeStageW)
                        .height(safeStageH)
                        .graphicsLayer {
                            if (showMiniPlayerBar) {
                                alpha = miniAlpha
                                scaleX = miniScale
                                scaleY = miniScale
                            }
                        }
                        .clip(stageShape)
                        .onGloballyPositioned { coords ->
                            if (!isInSystemPip && !isDraggingMini && !showMiniPlayerBar && coords.isAttached) {
                                val bounds = coords.boundsInWindow()
                                val rect = android.graphics.Rect(
                                    bounds.left.roundToInt(),
                                    bounds.top.roundToInt(),
                                    bounds.right.roundToInt(),
                                    bounds.bottom.roundToInt()
                                )
                                if (!rect.isEmpty && rect != latestStageRect) {
                                    latestStageRect = rect
                                }
                            }
                        }

                    Box(modifier = stageModifier.background(Color.Black)) {
                        PersistentVideoStage(
                            state = state,
                            isMiniPlayer = showMiniPlayerBar,
                            isInSystemPip = isInSystemPip,
                            isFullscreen = isFullscreenWatch,
                            nextEpisode = nextEpisode,
                            onSetFullscreen = viewModel::setFullscreenLandscape,
                            onMinimize = viewModel::minimizeToMiniPlayer,
                            onExpand = viewModel::expandMiniPlayer,
                            onEnterPip = onEnterPip,
                            onAttachSurface = { surface -> viewModel.playerEngine.attachSurface(surface) },
                            onSurfaceSizeChanged = { w, h -> viewModel.playerEngine.updateSurfaceSize(w, h) },
                            onTogglePlayPause = viewModel::togglePlayPause,
                            onSeekBy = viewModel::seekBy,
                            onSeekTo = viewModel::seekTo,
                            onSetSpeed = viewModel::setPlaybackSpeed,
                            onSelectAudioTrack = viewModel::selectAudioTrack,
                            onRefreshAudioTracks = viewModel::refreshAudioTracks,
                            onAdjustOffset = viewModel::adjustSubtitleOffset,
                            onAutoSync = viewModel::triggerAutoSync,
                            onSelectEmbeddedSub = viewModel::selectEmbeddedSubTrack,
                            onSelectSubLang = { lang, next -> viewModel.selectSubtitleLanguage(lang, next) },
                            onDisableSubs = viewModel::disableSubtitles,
                            onSelectEpisode = { ep -> viewModel.playBestStream(ep) },
                            onPlayNextEpisode = viewModel::playNextEpisode,
                            onLoadStreamsInPlace = { viewModel.loadStreamsInPlace() },
                            onPlayStream = viewModel::playStream,
                            onToggleCast = onCastButtonClick,
                            onOpenClipEditor = openClipEditor,
                            showAudioSheetExternal = showAudioSheetExt,
                            onDismissAudioSheetExternal = { showAudioSheetExt = false },
                            showSubsSheetExternal = showSubsSheetExt,
                            onDismissSubsSheetExternal = { showSubsSheetExt = false },
                            showSpeedSheetExternal = showSpeedSheetExt,
                            onDismissSpeedSheetExternal = { showSpeedSheetExt = false },
                            showSourcesSheetExternal = showSourcesSheetExt,
                            onDismissSourcesSheetExternal = { showSourcesSheetExt = false }
                        )
                    }
                }

                // LAYER 5: Auto-hiding M3 Pill Bottom Navigation
                AnimatedVisibility(
                    visible = showBottomBarChrome && bottomBarVisible,
                    enter = slideInVertically(animationSpec = tween(MediaTokens.ANIM_MS)) { it },
                    exit = slideOutVertically(animationSpec = tween(MediaTokens.ANIM_MS)) { it },
                    modifier = Modifier.align(Alignment.BottomCenter)
                ) {
                    MediaBottomBar(
                        current = state.screen,
                        activeDownloadCount = state.downloads.count { it.isActive },
                        onHome = viewModel::openHome,
                        onSearch = viewModel::openSearch,
                        onDownloads = viewModel::openDownloads,
                        onSettings = viewModel::openSettings,
                        modifier = Modifier.onSizeChanged { size ->
                            if (size.height > 0) bottomBarHeightPx = size.height
                        }
                    )
                }

                var lastCastStatus by remember { mutableStateOf("") }
                LaunchedEffect(state.castStatusMessage) {
                    state.castStatusMessage?.takeIf { it.isNotBlank() }?.let { lastCastStatus = it }
                }
                AnimatedVisibility(
                    visible = !state.castStatusMessage.isNullOrBlank(),
                    enter = slideInVertically(
                        animationSpec = spring(dampingRatio = 0.8f, stiffness = Spring.StiffnessMedium)
                    ) { -it } + fadeIn(tween(150)),
                    exit = slideOutVertically(tween(150)) { -it } + fadeOut(tween(130)),
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .padding(top = statusBarTopDp + 12.dp, start = 16.dp, end = 16.dp)
                ) {
                    Surface(
                        color = Color(0xEE181A24),
                        shape = RoundedCornerShape(999.dp),
                        border = BorderStroke(1.dp, MediaTokens.AccentIndigoBright)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            androidx.compose.material3.CircularProgressIndicator(
                                modifier = Modifier.size(16.dp),
                                strokeWidth = 2.dp,
                                color = MediaTokens.AccentIndigoBright
                            )
                            Text(
                                text = state.castStatusMessage?.takeIf { it.isNotBlank() } ?: lastCastStatus,
                                color = Color.White,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }

            if (showCastActionSheet) {
                val remotePos = state.remotePlaybackState?.positionMs ?: 0L
                val remoteDur = state.remotePlaybackState?.durationMs ?: 0L
                val castTitle = state.selectedTitle?.title
                    ?: state.remotePlaybackState?.title?.takeIf { it.isNotBlank() }
                    ?: "Reprodução na TV"
                val timeText = if (remoteDur > 0L) {
                    "${formatMediaTime(remotePos)} / ${formatMediaTime(remoteDur)}"
                } else {
                    formatMediaTime(remotePos)
                }
                ModalBottomSheet(
                    onDismissRequest = { showCastActionSheet = false },
                    sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
                    containerColor = MediaTokens.SurfaceLow
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .navigationBarsPadding()
                            .padding(horizontal = 18.dp, vertical = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                Icons.Default.CastConnected,
                                contentDescription = null,
                                tint = MediaTokens.AccentIndigoBright,
                                modifier = Modifier.size(22.dp)
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Transmitindo na TV Samsung",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = Color.White,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = "$castTitle · $timeText",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MediaTokens.TextMuted,
                                    fontFamily = FontFamily.Monospace,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }

                        Surface(
                            color = MediaTokens.SurfaceCard,
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, MediaTokens.BorderSubtle),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .clickable {
                                    showCastActionSheet = false
                                    viewModel.resumeCastOnPhone()
                                }
                        ) {
                            Row(
                                modifier = Modifier.padding(14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Icon(Icons.Default.PhoneAndroid, contentDescription = null, tint = MediaTokens.AccentTint)
                                Text("Retomar no celular", color = Color.White, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                            }
                        }

                        Surface(
                            color = MediaTokens.SurfaceCard,
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, MediaTokens.BorderSubtle),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .clickable {
                                    showCastActionSheet = false
                                    viewModel.stopTvPlayback()
                                }
                        ) {
                            Row(
                                modifier = Modifier.padding(14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Icon(Icons.Default.Stop, contentDescription = null, tint = Color(0xFFFF6B6B))
                                Text("Parar reprodução na TV", color = Color.White, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                            }
                        }

                        Surface(
                            color = MediaTokens.SurfaceCard,
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, MediaTokens.BorderSubtle),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .clickable {
                                    showCastActionSheet = false
                                    viewModel.disconnectCastKeepTvPlaying()
                                }
                        ) {
                            Row(
                                modifier = Modifier.padding(14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Icon(Icons.Default.LinkOff, contentDescription = null, tint = MediaTokens.TextMuted)
                                Text("Desconectar controle (deixar na TV)", color = Color.White, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                            }
                        }

                        Spacer(Modifier.height(8.dp))
                    }
                }
            }
        }
    }
}
