package com.homecore.taskcart.media.ui

import android.app.Activity
import android.content.pm.ActivityInfo
import android.content.res.Configuration
import android.view.SurfaceHolder
import android.view.SurfaceView
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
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
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.PlaylistPlay
import androidx.compose.material.icons.filled.Audiotrack
import androidx.compose.material.icons.filled.Cast
import androidx.compose.material.icons.filled.CastConnected
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Forward10
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.FullscreenExit
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PictureInPictureAlt
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Replay10
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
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
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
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
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.IntOffset
import kotlin.math.roundToInt
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import coil.compose.AsyncImage
import com.homecore.taskcart.media.data.MediaConfigPatch
import com.homecore.taskcart.media.data.MediaEpisode
import com.homecore.taskcart.media.data.MediaStream
import com.homecore.taskcart.media.data.MediaTitleSummary
import com.homecore.taskcart.media.data.WatchHistoryEntry
import kotlinx.coroutines.delay

// Stitch Design System Tokens ("HomeCore Media")
private val BgObsidian = Color(0xFF0A0B0F)
private val SurfaceCard = Color(0xFF12141A)
private val SurfaceElevated = Color(0xFF1A1B22)
private val BorderSubtle = Color(0x14FFFFFF)
private val AccentIndigo = Color(0xFF4F46E5)
private val AccentIndigoBright = Color(0xFF6366F1)
private val AccentSoft = Color(0x2E6366F1)
private val TextPrimary = Color(0xFFE8E9F0)
private val TextMuted = Color(0xFF989DB2)

private val MediaDarkColorScheme = darkColorScheme(
    primary = AccentIndigoBright,
    onPrimary = Color.White,
    secondary = Color(0xFFA5B4FC),
    background = BgObsidian,
    surface = SurfaceCard,
    surfaceVariant = SurfaceElevated,
    onBackground = TextPrimary,
    onSurface = TextPrimary,
    onSurfaceVariant = TextMuted
)

@Composable
fun MediaRootApp(
    viewModel: MediaViewModel,
    isInSystemPip: Boolean = false,
    onEnterPip: () -> Unit = {}
) {
    val state by viewModel.uiState.collectAsState()
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(state.errorMessage, state.infoMessage) {
        val msg = state.errorMessage ?: state.infoMessage
        if (!msg.isNullOrBlank()) {
            snackbarHostState.showSnackbar(msg)
            viewModel.clearMessages()
        }
    }

    val isPlayerLoaded = state.playerState.activeUrl != null || state.isCastRemoteMode
    val isFullscreenPlayer = state.screen == MediaScreen.PLAYER || (isInSystemPip && isPlayerLoaded)
    val showMiniPlayer = state.isMiniPlayer && !isFullscreenPlayer && isPlayerLoaded
    val showBottomBar = !isFullscreenPlayer && (
        state.screen == MediaScreen.HOME ||
            state.screen == MediaScreen.SEARCH ||
            state.screen == MediaScreen.SETTINGS
        )

    BackHandler(enabled = state.screen != MediaScreen.HOME && !isInSystemPip) {
        viewModel.navigateBack()
    }

    MaterialTheme(colorScheme = MediaDarkColorScheme) {
        Scaffold(
            containerColor = BgObsidian,
            snackbarHost = { SnackbarHost(snackbarHostState) },
            bottomBar = {
                if (showBottomBar) {
                    MediaBottomBar(
                        current = state.screen,
                        onHome = viewModel::openHome,
                        onSearch = viewModel::openSearch,
                        onSettings = viewModel::openSettings
                    )
                }
            }
        ) { innerPadding ->
            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(bottom = if (showBottomBar) innerPadding.calculateBottomPadding() else 0.dp)
            ) {
                val density = LocalDensity.current
                val containerWidthPx = with(density) { maxWidth.toPx() }
                val containerHeightPx = with(density) { maxHeight.toPx() }
                val miniWidthDp = 216.dp
                val miniHeightDp = 121.5.dp
                val marginPx = with(density) { 12.dp.toPx() }
                val topSafePx = with(density) { 48.dp.toPx() }
                val bottomSafePx = with(density) { 16.dp.toPx() }
                val miniWidthPx = with(density) { miniWidthDp.toPx() }
                val miniHeightPx = with(density) { miniHeightDp.toPx() }

                val minX = marginPx
                val maxX = (containerWidthPx - miniWidthPx - marginPx).coerceAtLeast(minX)
                val minY = topSafePx
                val maxY = (containerHeightPx - miniHeightPx - bottomSafePx).coerceAtLeast(minY)

                // Default corner: bottom-right (stored as fractions so rotation keeps it snapped cleanly)
                var snapRight by remember { mutableStateOf(true) }
                var snapBottom by remember { mutableStateOf(true) }
                var isDraggingMini by remember { mutableStateOf(false) }
                var dragOffsetX by remember { mutableFloatStateOf(0f) }
                var dragOffsetY by remember { mutableFloatStateOf(0f) }

                val targetX = if (isDraggingMini) dragOffsetX else if (snapRight) maxX else minX
                val targetY = if (isDraggingMini) dragOffsetY else if (snapBottom) maxY else minY
                val animX by animateFloatAsState(
                    targetValue = targetX,
                    animationSpec = if (isDraggingMini) spring(stiffness = Spring.StiffnessHigh) else spring(dampingRatio = 0.82f, stiffness = Spring.StiffnessMediumLow),
                    label = "mini_pip_x"
                )
                val animY by animateFloatAsState(
                    targetValue = targetY,
                    animationSpec = if (isDraggingMini) spring(stiffness = Spring.StiffnessHigh) else spring(dampingRatio = 0.82f, stiffness = Spring.StiffnessMediumLow),
                    label = "mini_pip_y"
                )

                if (!isFullscreenPlayer) {
                    AnimatedContent(
                        targetState = if (state.screen == MediaScreen.PLAYER) MediaScreen.HOME else state.screen,
                        transitionSpec = {
                            fadeIn(animationSpec = tween(150)) togetherWith fadeOut(animationSpec = tween(150))
                        },
                        label = "media_screen_transition"
                    ) { screen ->
                        when (screen) {
                            MediaScreen.HOME -> MediaHomeScreen(
                                state = state,
                                onSearchClick = viewModel::openSearch,
                                onCastClick = viewModel::toggleCastToTv,
                                onOpenHistory = viewModel::openHistoryEntry,
                                onOpenTitle = viewModel::openTitle,
                                onQuickPlayTitle = { id ->
                                    val h = state.continueWatching.firstOrNull { it.titleId == id }
                                    if (h != null) {
                                        viewModel.openHistoryEntry(h)
                                    } else {
                                        viewModel.openTitle(id)
                                    }
                                }
                            )
                            MediaScreen.SEARCH -> MediaSearchScreen(
                                state = state,
                                onQueryChange = viewModel::updateSearchQuery,
                                onSearch = viewModel::runSearch,
                                onOpenTitle = viewModel::openTitle
                            )
                            MediaScreen.DETAIL -> MediaDetailScreen(
                                state = state,
                                onBack = viewModel::navigateBack,
                                onPlayBest = { ep -> viewModel.playBestStream(ep) },
                                onOpenManualStreams = { ep -> viewModel.loadStreams(ep) }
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

                    if (state.isLoading) {
                        LinearProgressIndicator(
                            modifier = Modifier
                                .fillMaxWidth()
                                .align(Alignment.TopCenter),
                            color = AccentIndigoBright,
                            trackColor = Color.Transparent
                        )
                    }
                }

                // Single persistent player container for seamless Fullscreen <-> Draggable In-App Mini-Player <-> System PiP
                if (isFullscreenPlayer || showMiniPlayer) {
                    val containerModifier = if (isFullscreenPlayer) {
                        Modifier.fillMaxSize()
                    } else {
                        Modifier
                            .offset { IntOffset(animX.roundToInt(), animY.roundToInt()) }
                            .width(miniWidthDp)
                            .aspectRatio(16f / 9f)
                            .shadow(16.dp, RoundedCornerShape(14.dp))
                            .clip(RoundedCornerShape(14.dp))
                            .border(1.dp, Color(0x33FFFFFF), RoundedCornerShape(14.dp))
                            .pointerInput(maxX, maxY) {
                                detectDragGestures(
                                    onDragStart = {
                                        isDraggingMini = true
                                        dragOffsetX = if (snapRight) maxX else minX
                                        dragOffsetY = if (snapBottom) maxY else minY
                                    },
                                    onDragEnd = {
                                        isDraggingMini = false
                                        val centerX = dragOffsetX + miniWidthPx / 2f
                                        val centerY = dragOffsetY + miniHeightPx / 2f
                                        snapRight = centerX >= containerWidthPx / 2f
                                        snapBottom = centerY >= containerHeightPx / 2f
                                    },
                                    onDragCancel = {
                                        isDraggingMini = false
                                    },
                                    onDrag = { change, dragAmount ->
                                        change.consume()
                                        dragOffsetX = (dragOffsetX + dragAmount.x).coerceIn(minX, maxX)
                                        dragOffsetY = (dragOffsetY + dragAmount.y).coerceIn(minY, maxY)
                                    }
                                )
                            }
                    }

                    Box(modifier = containerModifier.background(Color.Black)) {
                        MediaPlayerScreen(
                            state = state,
                            isMiniPlayer = showMiniPlayer,
                            isInSystemPip = isInSystemPip,
                            onMinimize = viewModel::minimizeToMiniPlayer,
                            onExpand = viewModel::expandMiniPlayer,
                            onCloseMini = viewModel::closeMiniPlayer,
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
                            onToggleCast = viewModel::toggleCastToTv
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun MediaBottomBar(
    current: MediaScreen,
    onHome: () -> Unit,
    onSearch: () -> Unit,
    onSettings: () -> Unit
) {
    Surface(
        color = Color(0xF00A0B0F),
        tonalElevation = 0.dp,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column {
            HorizontalDivider(color = BorderSubtle, thickness = 1.dp)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .height(62.dp),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically
            ) {
                BottomNavItem(
                    icon = Icons.Default.Home,
                    label = "Início",
                    selected = current == MediaScreen.HOME,
                    onClick = onHome
                )
                BottomNavItem(
                    icon = Icons.Default.Search,
                    label = "Buscar",
                    selected = current == MediaScreen.SEARCH,
                    onClick = onSearch
                )
                BottomNavItem(
                    icon = Icons.Default.Settings,
                    label = "Config",
                    selected = current == MediaScreen.SETTINGS,
                    onClick = onSettings
                )
            }
        }
    }
}

@Composable
private fun BottomNavItem(
    icon: ImageVector,
    label: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    val tint = if (selected) Color(0xFFA5B4FC) else TextMuted
    Column(
        modifier = Modifier
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 24.dp, vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        Icon(icon, contentDescription = label, tint = tint, modifier = Modifier.size(22.dp))
        Text(label, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = tint)
    }
}

@Composable
private fun MediaHomeScreen(
    state: MediaUiState,
    onSearchClick: () -> Unit,
    onCastClick: () -> Unit,
    onOpenHistory: (WatchHistoryEntry) -> Unit,
    onOpenTitle: (String) -> Unit,
    onQuickPlayTitle: (String) -> Unit
) {
    val heroHistory = state.continueWatching.firstOrNull()
    val heroCatalog = state.catalog.firstOrNull()
    val dedupedContinue = remember(state.continueWatching) {
        state.continueWatching.distinctBy { it.titleId.ifBlank { it.title } }
    }

    Box(modifier = Modifier.fillMaxSize().background(BgObsidian)) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(bottom = 28.dp)
        ) {
            // Hero Banner
            item {
                val heroImg = heroHistory?.backdropUrl ?: heroHistory?.posterUrl
                    ?: heroCatalog?.posterUrl
                val heroTitle = heroHistory?.title ?: heroCatalog?.title
                val heroId = heroHistory?.titleId ?: heroCatalog?.id
                if (!heroTitle.isNullOrBlank() && !heroId.isNullOrBlank()) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(430.dp)
                    ) {
                        AsyncImage(
                            model = heroImg,
                            contentDescription = heroTitle,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize().background(SurfaceCard)
                        )
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(
                                    Brush.verticalGradient(
                                        0.0f to Color(0x990A0B0F),
                                        0.35f to Color(0x220A0B0F),
                                        0.72f to Color(0xCC0A0B0F),
                                        1.0f to BgObsidian
                                    )
                                )
                        )
                        Column(
                            modifier = Modifier
                                .align(Alignment.BottomStart)
                                .padding(horizontal = 18.dp, vertical = 20.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Surface(
                                color = Color(0x454F46E5),
                                shape = RoundedCornerShape(999.dp),
                                modifier = Modifier.border(1.dp, Color(0x666366F1), RoundedCornerShape(999.dp))
                            ) {
                                Text(
                                    text = if (heroHistory != null) "CONTINUAR ASSISTINDO" else "EM DESTAQUE",
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold,
                                    letterSpacing = 1.sp,
                                    color = Color(0xFFC7D2FE),
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                )
                            }
                            Text(
                                text = heroTitle,
                                fontSize = 30.sp,
                                lineHeight = 34.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = Color.White,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                            val meta = if (heroHistory != null) {
                                val pct = if (heroHistory.durationMs > 0L) {
                                    ((heroHistory.positionMs * 100L) / heroHistory.durationMs).coerceIn(0L, 100L)
                                } else 0L
                                buildString {
                                    if (heroHistory.season != null && heroHistory.episode != null) {
                                        append("T${heroHistory.season}E${heroHistory.episode} • ")
                                    }
                                    append("$pct% assistido")
                                }
                            } else {
                                listOfNotNull(heroCatalog?.year?.toString(), heroCatalog?.type?.uppercase())
                                    .joinToString(" • ")
                            }
                            if (meta.isNotBlank()) {
                                Text(meta, fontSize = 13.sp, color = Color(0xCCFFFFFF))
                            }
                            Spacer(Modifier.height(4.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                Button(
                                    onClick = { onQuickPlayTitle(heroId) },
                                    colors = ButtonDefaults.buttonColors(containerColor = AccentIndigo),
                                    shape = RoundedCornerShape(12.dp),
                                    contentPadding = PaddingValues(horizontal = 20.dp, vertical = 11.dp)
                                ) {
                                    Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Assistir", fontWeight = FontWeight.SemiBold)
                                }
                                OutlinedButton(
                                    onClick = {
                                        if (heroHistory != null) onOpenHistory(heroHistory)
                                        else onOpenTitle(heroId)
                                    },
                                    shape = RoundedCornerShape(12.dp),
                                    border = androidx.compose.foundation.BorderStroke(1.dp, Color(0x33FFFFFF)),
                                    colors = ButtonDefaults.outlinedButtonColors(
                                        containerColor = Color(0x28FFFFFF),
                                        contentColor = Color.White
                                    ),
                                    contentPadding = PaddingValues(horizontal = 18.dp, vertical = 11.dp)
                                ) {
                                    Icon(Icons.Default.Info, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Detalhes", fontWeight = FontWeight.SemiBold)
                                }
                            }
                        }
                    }
                } else {
                    Spacer(Modifier.statusBarsPadding().height(64.dp))
                }
            }

            // Continue Watching Row
            if (dedupedContinue.isNotEmpty()) {
                item {
                    SectionHeader(title = "Continuar assistindo")
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 16.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        items(dedupedContinue, key = { it.id.ifBlank { it.titleId } }) { entry ->
                            ContinueWatchingCard(entry = entry, onClick = { onOpenHistory(entry) })
                        }
                    }
                    Spacer(Modifier.height(22.dp))
                }
            }

            // Poster Grid (3 columns)
            item {
                SectionHeader(title = "Em alta")
            }

            if (state.catalog.isEmpty() && !state.isLoading) {
                item {
                    Text(
                        text = "Use a aba Buscar para encontrar filmes e séries.",
                        color = TextMuted,
                        modifier = Modifier.padding(horizontal = 16.dp)
                    )
                }
            } else {
                val rows = state.catalog.chunked(3)
                items(rows) { rowItems ->
                    PosterGridRow(rowItems = rowItems, onOpenTitle = onOpenTitle)
                }
            }
        }

        // Translucent Top Overlay Bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(
                    Brush.verticalGradient(
                        0f to Color(0xCC0A0B0F),
                        1f to Color.Transparent
                    )
                )
                .statusBarsPadding()
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(28.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(Brush.linearGradient(listOf(AccentIndigo, AccentIndigoBright))),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Default.PlayArrow, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
                }
                Text("HomeCore", fontWeight = FontWeight.ExtraBold, fontSize = 18.sp, color = Color.White)
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onSearchClick) {
                    Icon(Icons.Default.Search, contentDescription = "Buscar", tint = Color.White)
                }
                IconButton(onClick = onCastClick) {
                    Icon(
                        imageVector = if (state.isCastRemoteMode) Icons.Default.CastConnected else Icons.Default.Cast,
                        contentDescription = "TV",
                        tint = if (state.isCastRemoteMode) AccentIndigoBright else Color.White
                    )
                }
            }
        }
    }
}

@Composable
private fun MediaSearchScreen(
    state: MediaUiState,
    onQueryChange: (String) -> Unit,
    onSearch: () -> Unit,
    onOpenTitle: (String) -> Unit
) {
    val focusRequester = remember { FocusRequester() }
    val keyboardController = LocalSoftwareKeyboardController.current

    LaunchedEffect(Unit) {
        focusRequester.requestFocus()
        keyboardController?.show()
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(BgObsidian)
            .statusBarsPadding(),
        contentPadding = PaddingValues(top = 14.dp, bottom = 28.dp)
    ) {
        item {
            Text(
                text = "Buscar",
                fontSize = 26.sp,
                fontWeight = FontWeight.ExtraBold,
                color = Color.White,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)
            )
            OutlinedTextField(
                value = state.searchQuery,
                onValueChange = onQueryChange,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp)
                    .focusRequester(focusRequester),
                placeholder = { Text("Filmes, séries, animes...", color = TextMuted) },
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, tint = TextMuted) },
                trailingIcon = {
                    if (state.searchQuery.isNotBlank()) {
                        IconButton(onClick = { onQueryChange("") }) {
                            Icon(Icons.Default.Close, contentDescription = "Limpar", tint = TextMuted)
                        }
                    }
                },
                singleLine = true,
                shape = RoundedCornerShape(999.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = SurfaceElevated,
                    unfocusedContainerColor = SurfaceCard,
                    focusedBorderColor = AccentIndigoBright,
                    unfocusedBorderColor = BorderSubtle,
                    focusedTextColor = Color.White,
                    unfocusedTextColor = Color.White
                ),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { onSearch() })
            )
            Spacer(Modifier.height(10.dp))
        }

        if (state.catalog.isEmpty() && !state.isLoading) {
            item {
                Text(
                    text = "Nenhum resultado encontrado.",
                    color = TextMuted,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 20.dp)
                )
            }
        } else {
            val rows = state.catalog.chunked(3)
            items(rows) { rowItems ->
                PosterGridRow(rowItems = rowItems, onOpenTitle = onOpenTitle)
            }
        }
    }
}

@Composable
private fun SectionHeader(title: String) {
    Text(
        text = title,
        fontSize = 17.sp,
        fontWeight = FontWeight.Bold,
        color = Color.White,
        modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp)
    )
}

@Composable
private fun ContinueWatchingCard(
    entry: WatchHistoryEntry,
    onClick: () -> Unit
) {
    val progress = if (entry.durationMs > 0L) {
        (entry.positionMs.toFloat() / entry.durationMs.toFloat()).coerceIn(0f, 1f)
    } else 0f

    Column(
        modifier = Modifier
            .width(216.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(SurfaceCard)
            .border(1.dp, BorderSubtle, RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(16f / 9f)
                .background(SurfaceElevated)
        ) {
            AsyncImage(
                model = entry.backdropUrl ?: entry.posterUrl,
                contentDescription = entry.title,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(3.dp)
                    .align(Alignment.BottomCenter)
                    .background(Color(0x44FFFFFF))
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(progress)
                        .fillMaxHeight()
                        .background(AccentIndigoBright)
                )
            }
        }
        Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)) {
            Text(
                text = entry.title,
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
                color = Color.White,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            val subtitle = buildString {
                if (entry.season != null && entry.episode != null) {
                    append("T${entry.season}E${entry.episode} · ")
                }
                append("${(progress * 100).toInt()}% assistido")
            }
            Text(subtitle, fontSize = 11.sp, color = TextMuted)
        }
    }
}

@Composable
private fun PosterGridRow(
    rowItems: List<MediaTitleSummary>,
    onOpenTitle: (String) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        for (i in 0 until 3) {
            val item = rowItems.getOrNull(i)
            if (item != null) {
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .clickable { onOpenTitle(item.id) }
                ) {
                    AsyncImage(
                        model = item.posterUrl,
                        contentDescription = item.title,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .fillMaxWidth()
                            .aspectRatio(2f / 3f)
                            .clip(RoundedCornerShape(10.dp))
                            .background(SurfaceCard)
                            .border(1.dp, BorderSubtle, RoundedCornerShape(10.dp))
                    )
                    Spacer(Modifier.height(5.dp))
                    Text(
                        text = item.title,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                        color = TextPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    item.year?.let {
                        Text(it.toString(), fontSize = 10.5.sp, color = TextMuted)
                    }
                }
            } else {
                Spacer(Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun MediaDetailScreen(
    state: MediaUiState,
    onBack: () -> Unit,
    onPlayBest: (MediaEpisode?) -> Unit,
    onOpenManualStreams: (MediaEpisode?) -> Unit
) {
    val detail = state.selectedTitle ?: return
    val isSeries = detail.type.equals("series", ignoreCase = true) || detail.episodes.isNotEmpty()
    val seasons = remember(detail.episodes) {
        detail.episodes.map { it.season }.distinct().sorted()
    }
    var activeSeason by remember(detail.id, seasons, state.selectedEpisode) {
        mutableIntStateOf(state.selectedEpisode?.season?.takeIf { it > 0 } ?: seasons.firstOrNull() ?: 1)
    }
    var manualEpisode by remember(detail.id, state.selectedEpisode) {
        mutableIntStateOf(state.selectedEpisode?.episode?.takeIf { it > 0 } ?: 1)
    }
    val seasonEpisodes = remember(detail.episodes, activeSeason) {
        detail.episodes.filter { it.season == activeSeason }
    }
    val detailListState = rememberLazyListState()
    val seasonRowState = rememberLazyListState()
    LaunchedEffect(seasons, activeSeason) {
        val sIdx = seasons.indexOf(activeSeason)
        if (sIdx >= 0) {
            seasonRowState.scrollToItem(sIdx)
        }
    }
    LaunchedEffect(detail.id, activeSeason, state.selectedEpisode?.season, state.selectedEpisode?.episode) {
        if (state.selectedEpisode?.season == activeSeason) {
            val epIdx = seasonEpisodes.indexOfFirst { it.episode == state.selectedEpisode.episode }
            if (epIdx > 1) {
                detailListState.scrollToItem((epIdx + 2).coerceAtLeast(0))
            }
        }
    }
    val targetEpisode = remember(detail.id, isSeries, detail.episodes, activeSeason, manualEpisode) {
        if (!isSeries) null
        else detail.episodes.firstOrNull { it.season == activeSeason && it.episode == manualEpisode }
            ?: MediaEpisode(
                id = "${detail.id}:$activeSeason:$manualEpisode",
                season = activeSeason,
                episode = manualEpisode,
                title = "Episódio $manualEpisode"
            )
    }

    Box(modifier = Modifier.fillMaxSize().background(BgObsidian)) {
        LazyColumn(
            state = detailListState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(bottom = 36.dp)
        ) {
            item {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(310.dp)
                ) {
                    AsyncImage(
                        model = detail.backdropUrl ?: detail.posterUrl,
                        contentDescription = detail.title,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize().background(SurfaceCard)
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(
                                Brush.verticalGradient(
                                    0.0f to Color(0x660A0B0F),
                                    0.55f to Color(0x440A0B0F),
                                    1.0f to BgObsidian
                                )
                            )
                    )
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier
                            .statusBarsPadding()
                            .padding(12.dp)
                            .clip(CircleShape)
                            .background(Color(0x880A0B0F))
                    ) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Voltar", tint = Color.White)
                    }
                }
            }

            item {
                Column(
                    modifier = Modifier.padding(horizontal = 18.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Surface(
                        color = Color(0x384F46E5),
                        shape = RoundedCornerShape(999.dp)
                    ) {
                        Text(
                            text = if (isSeries) "SÉRIE" else "FILME",
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 1.sp,
                            color = Color(0xFFC7D2FE),
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                        )
                    }
                    Text(
                        text = detail.title,
                        fontSize = 28.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = Color.White
                    )
                    val meta = listOfNotNull(
                        detail.year?.toString(),
                        detail.originalLanguage?.uppercase()?.let { "Orig. $it" }
                    ).joinToString(" • ")
                    if (meta.isNotBlank()) {
                        Text(meta, fontSize = 12.5.sp, color = TextMuted)
                    }
                    detail.overview?.takeIf { it.isNotBlank() }?.let {
                        Text(it, fontSize = 13.5.sp, lineHeight = 20.sp, color = Color(0xFFD1D5E6))
                    }

                    Spacer(Modifier.height(4.dp))
                    if (isSeries && detail.episodes.isEmpty()) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            OutlinedButton(
                                onClick = { if (activeSeason > 1) activeSeason-- },
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                shape = RoundedCornerShape(10.dp)
                            ) { Text("T-") }
                            Text("T$activeSeason", color = Color.White, fontWeight = FontWeight.Bold)
                            OutlinedButton(
                                onClick = { activeSeason++ },
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                shape = RoundedCornerShape(10.dp)
                            ) { Text("T+") }
                            Spacer(Modifier.width(8.dp))
                            OutlinedButton(
                                onClick = { if (manualEpisode > 1) manualEpisode-- },
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                shape = RoundedCornerShape(10.dp)
                            ) { Text("E-") }
                            Text("E$manualEpisode", color = Color.White, fontWeight = FontWeight.Bold)
                            OutlinedButton(
                                onClick = { manualEpisode++ },
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                shape = RoundedCornerShape(10.dp)
                            ) { Text("E+") }
                        }
                    }
                    Button(
                        onClick = { onPlayBest(targetEpisode) },
                        modifier = Modifier.fillMaxWidth().height(48.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = AccentIndigo),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Icon(Icons.Default.PlayArrow, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        val playLabel = targetEpisode?.let { "Assistir T${it.season}:E${it.episode}" } ?: "Assistir agora"
                        Text(playLabel, fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
                    }
                    Text(
                        text = "Áudio: Original → EN → PT • Legenda automática • Melhor fonte",
                        fontSize = 11.5.sp,
                        color = TextMuted
                    )
                    OutlinedButton(
                        onClick = { onOpenManualStreams(targetEpisode) },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp),
                        border = androidx.compose.foundation.BorderStroke(1.dp, BorderSubtle),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = TextMuted)
                    ) {
                        Icon(Icons.Default.Tune, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Escolher fonte manualmente", fontSize = 13.sp)
                    }
                }
            }

            if (detail.episodes.isNotEmpty()) {
                item {
                    Spacer(Modifier.height(18.dp))
                    if (seasons.size > 1) {
                        LazyRow(
                            state = seasonRowState,
                            contentPadding = PaddingValues(horizontal = 18.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            items(seasons) { s ->
                                FilterChip(
                                    selected = s == activeSeason,
                                    onClick = { activeSeason = s },
                                    label = { Text("Temporada $s") },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = AccentSoft,
                                        selectedLabelColor = Color(0xFFC7D2FE)
                                    )
                                )
                            }
                        }
                        Spacer(Modifier.height(8.dp))
                    } else {
                        SectionHeader("Episódios")
                    }
                }

                items(seasonEpisodes, key = { it.id.ifBlank { "${it.season}-${it.episode}" } }) { ep ->
                    val isCurrentEp = state.selectedEpisode?.season == ep.season && state.selectedEpisode?.episode == ep.episode
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 18.dp, vertical = 6.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(SurfaceCard)
                            .border(
                                1.dp,
                                if (isCurrentEp) AccentIndigoBright else BorderSubtle,
                                RoundedCornerShape(12.dp)
                            )
                            .clickable { onPlayBest(ep) }
                            .padding(10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .width(124.dp)
                                .aspectRatio(16f / 9f)
                                .clip(RoundedCornerShape(8.dp))
                                .background(SurfaceElevated),
                            contentAlignment = Alignment.Center
                        ) {
                            AsyncImage(
                                model = ep.thumbnailUrl ?: detail.backdropUrl ?: detail.posterUrl,
                                contentDescription = ep.title,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize()
                            )
                            Box(
                                modifier = Modifier
                                    .size(32.dp)
                                    .clip(CircleShape)
                                    .background(Color(0x990A0B0F)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(Icons.Default.PlayArrow, contentDescription = null, tint = Color.White, modifier = Modifier.size(20.dp))
                            }
                        }
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            Text(
                                text = "${ep.episode}. ${ep.title}",
                                fontSize = 14.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = Color.White,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            ep.airDate?.takeIf { it.isNotBlank() }?.let { date ->
                                Text(date, fontSize = 10.5.sp, color = Color(0xFFA5B4FC))
                            }
                            ep.overview?.takeIf { it.isNotBlank() }?.let {
                                Text(
                                    text = it,
                                    fontSize = 11.5.sp,
                                    lineHeight = 16.sp,
                                    color = TextMuted,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MediaStreamsScreen(
    streams: List<MediaStream>,
    isLoading: Boolean,
    onBack: () -> Unit,
    onPlayStream: (MediaStream) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(BgObsidian)
            .statusBarsPadding()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Voltar", tint = Color.White)
            }
            Text("Escolher fonte", fontSize = 18.sp, fontWeight = FontWeight.Bold, color = Color.White)
        }
        if (isLoading && streams.isEmpty()) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(color = AccentIndigoBright)
            }
            return
        }
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (streams.isEmpty()) {
                item {
                    Text("Nenhuma fonte disponível para este título.", color = TextMuted)
                }
            } else {
                items(streams, key = { it.id.ifBlank { it.title + (it.infoHash ?: "") } }) { stream ->
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(SurfaceCard)
                            .border(1.dp, BorderSubtle, RoundedCornerShape(12.dp))
                            .clickable { onPlayStream(stream) }
                            .padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = stream.title.ifBlank { stream.name ?: "Stream" },
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = Color.White,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                        val details = listOfNotNull(
                            stream.quality,
                            stream.size,
                            stream.seeders?.let { "S:$it" },
                            if (stream.cached == true) "RD+" else null
                        ).joinToString(" • ")
                        if (details.isNotBlank()) {
                            Text(details, fontSize = 11.5.sp, color = Color(0xFFA5B4FC))
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun MediaPlayerScreen(
    state: MediaUiState,
    isMiniPlayer: Boolean,
    isInSystemPip: Boolean,
    onMinimize: () -> Unit,
    onExpand: () -> Unit,
    onCloseMini: () -> Unit,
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
    onToggleCast: () -> Unit
) {
    val context = LocalContext.current
    val view = LocalView.current
    val configuration = LocalConfiguration.current
    val isLandscape = configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
    val isInPip = isInSystemPip || isMiniPlayer

    var userOverrodeOrientation by remember(state.playerState.activeUrl) { mutableStateOf(false) }

    val toggleOrientation: (Boolean) -> Unit = { toLandscape ->
        userOverrodeOrientation = true
        val activity = context as? Activity
        activity?.requestedOrientation = if (toLandscape) {
            ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
        } else {
            ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
        }
    }

    LaunchedEffect(isMiniPlayer, isInSystemPip, state.playerState.activeUrl, state.playerState.videoWidth, state.playerState.videoHeight) {
        val activity = context as? Activity ?: return@LaunchedEffect
        val window = activity.window
        val controller = WindowCompat.getInsetsController(window, view)
        if (isMiniPlayer && !isInSystemPip) {
            controller.show(WindowInsetsCompat.Type.systemBars())
            activity.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
            return@LaunchedEffect
        }
        controller.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        controller.hide(WindowInsetsCompat.Type.systemBars())
        if (isInSystemPip || userOverrodeOrientation) return@LaunchedEffect
        val w = state.playerState.videoWidth
        val h = state.playerState.videoHeight
        val isVerticalVideo = w > 0 && h > 0 && h > w
        activity.requestedOrientation = if (isVerticalVideo) {
            ActivityInfo.SCREEN_ORIENTATION_SENSOR_PORTRAIT
        } else {
            ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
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
    var interactionTick by remember { mutableLongStateOf(0L) }

    var showAudioSheet by remember { mutableStateOf(false) }
    var showSubsSheet by remember { mutableStateOf(false) }
    var showEpisodesSheet by remember { mutableStateOf(false) }

    var isScrubbing by remember { mutableStateOf(false) }
    var scrubPositionMs by remember { mutableLongStateOf(0L) }

    LaunchedEffect(controlsVisible, isPlaying, interactionTick, isScrubbing, showAudioSheet, showSubsSheet, showEpisodesSheet) {
        if (controlsVisible && isPlaying && !isScrubbing && !showAudioSheet && !showSubsSheet && !showEpisodesSheet) {
            delay(3500L)
            controlsVisible = false
        }
    }

    val effectivePos = if (isScrubbing) scrubPositionMs else positionMs
    val remainingMs = (durationMs - effectivePos).coerceAtLeast(0L)
    val speedOptions = listOf(1.0f, 1.25f, 1.5f, 2.0f, 0.75f)

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
            .pointerInput(isLocked, isLandscape, isInPip, isMiniPlayer) {
                if (isMiniPlayer) {
                    detectTapGestures(onTap = { onExpand() })
                    return@pointerInput
                }
                detectTapGestures(
                    onTap = {
                        controlsVisible = !controlsVisible
                        interactionTick++
                    },
                    onDoubleTap = { offset ->
                        if (isLocked || isInPip) return@detectTapGestures
                        if (offset.x < size.width / 2f) onSeekBy(-10_000L)
                        else onSeekBy(10_000L)
                        controlsVisible = true
                        interactionTick++
                    }
                )
            }
            .pointerInput(isLocked, isLandscape, isInPip, isMiniPlayer) {
                if (isLocked || isInPip || isMiniPlayer) return@pointerInput
                var accumY = 0f
                var triggered = false
                detectVerticalDragGestures(
                    onDragStart = {
                        accumY = 0f
                        triggered = false
                    },
                    onVerticalDrag = { _, dragAmount ->
                        accumY += dragAmount
                        if (!triggered) {
                            if (accumY > 110f) {
                                triggered = true
                                controlsVisible = false
                                onMinimize()
                            } else if (!isLandscape && accumY < -110f) {
                                triggered = true
                                toggleOrientation(true)
                            }
                        }
                    }
                )
            }
    ) {
        // Video Surface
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
            Column(
                modifier = Modifier.align(Alignment.Center),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(Icons.Default.CastConnected, contentDescription = null, tint = AccentIndigoBright, modifier = Modifier.size(48.dp))
                Text("Reproduzindo na TV", color = Color.White, fontWeight = FontWeight.SemiBold)
                Text(formatTime(positionMs), fontSize = 28.sp, fontWeight = FontWeight.Bold, color = Color(0xFFA5B4FC))
            }
        }

        // Status / Loading Indicator
        if (!isInPip && !state.playerState.statusMessage.isNullOrBlank()) {
            Box(
                modifier = Modifier
                    .align(Alignment.Center)
                    .clip(RoundedCornerShape(12.dp))
                    .background(Color(0xCC0A0B0F))
                    .padding(horizontal = 16.dp, vertical = 10.dp)
            ) {
                Text(state.playerState.statusMessage, color = Color.White, fontSize = 13.sp)
            }
        } else if (!isInPip && !state.isCastRemoteMode && state.playerState.activeUrl != null && durationMs <= 0L) {
            CircularProgressIndicator(
                color = AccentIndigoBright,
                modifier = Modifier.align(Alignment.Center).size(42.dp)
            )
        }

        if (isMiniPlayer && !isInSystemPip) {
            Box(modifier = Modifier.fillMaxSize()) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(6.dp)
                        .size(26.dp)
                        .clip(CircleShape)
                        .background(Color(0xBB0A0B0F))
                        .clickable { onCloseMini() },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Default.Close, contentDescription = "Fechar", tint = Color.White, modifier = Modifier.size(16.dp))
                }
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(start = 6.dp, bottom = 8.dp)
                        .size(28.dp)
                        .clip(CircleShape)
                        .background(Color(0xBB0A0B0F))
                        .clickable { onTogglePlayPause() },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = if (isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                        contentDescription = if (isPlaying) "Pausar" else "Play",
                        tint = Color.White,
                        modifier = Modifier.size(18.dp)
                    )
                }
                val miniProg = if (durationMs > 0L) (positionMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f) else 0f
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(3.dp)
                        .align(Alignment.BottomCenter)
                        .background(Color(0x44FFFFFF))
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(miniProg)
                            .fillMaxHeight()
                            .background(AccentIndigoBright)
                    )
                }
            }
        }

        // Unlocked Overlay Controls (hidden automatically inside PiP window & mini-player)
        AnimatedVisibility(
            visible = controlsVisible && !isLocked && !isInPip,
            enter = fadeIn(tween(150)),
            exit = fadeOut(tween(150)),
            modifier = Modifier.fillMaxSize()
        ) {
            Box(modifier = Modifier.fillMaxSize()) {
                // Top scrim + bar
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .align(Alignment.TopCenter)
                        .background(Brush.verticalGradient(0f to Color(0xDD000000), 1f to Color.Transparent))
                        .statusBarsPadding()
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = onMinimize) {
                        Icon(Icons.Default.ExpandMore, contentDescription = "Minimizar", tint = Color.White, modifier = Modifier.size(28.dp))
                    }
                    Column(modifier = Modifier.weight(1f).padding(horizontal = 6.dp)) {
                        Text(
                            text = state.selectedTitle?.title ?: "HomeCore Player",
                            color = Color.White,
                            fontWeight = FontWeight.Bold,
                            fontSize = 15.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        state.selectedEpisode?.let { ep ->
                            Text(
                                text = "T${ep.season}:E${ep.episode} · ${ep.title}",
                                color = Color(0xCCFFFFFF),
                                fontSize = 12.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                    IconButton(onClick = onToggleCast) {
                        Icon(
                            imageVector = if (state.isCastRemoteMode) Icons.Default.CastConnected else Icons.Default.Cast,
                            contentDescription = "TV",
                            tint = if (state.isCastRemoteMode) AccentIndigoBright else Color.White
                        )
                    }
                    IconButton(onClick = { isLocked = true; controlsVisible = true }) {
                        Icon(Icons.Default.LockOpen, contentDescription = "Bloquear", tint = Color.White)
                    }
                    IconButton(onClick = onEnterPip) {
                        Icon(Icons.Default.PictureInPictureAlt, contentDescription = "PiP", tint = Color.White)
                    }
                }

                // Center Netflix-style touch controls
                Row(
                    modifier = Modifier.align(Alignment.Center),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(32.dp)
                ) {
                    IconButton(
                        onClick = { onSeekBy(-10_000L); interactionTick++ },
                        modifier = Modifier
                            .size(56.dp)
                            .clip(CircleShape)
                            .background(Color(0x660A0B0F))
                    ) {
                        Icon(Icons.Default.Replay10, contentDescription = "-10s", tint = Color.White, modifier = Modifier.size(32.dp))
                    }
                    Box(
                        modifier = Modifier
                            .size(72.dp)
                            .clip(CircleShape)
                            .background(Color(0xDD4F46E5))
                            .clickable { onTogglePlayPause(); interactionTick++ },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = if (isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                            contentDescription = if (isPlaying) "Pausar" else "Play",
                            tint = Color.White,
                            modifier = Modifier.size(38.dp)
                        )
                    }
                    IconButton(
                        onClick = { onSeekBy(10_000L); interactionTick++ },
                        modifier = Modifier
                            .size(56.dp)
                            .clip(CircleShape)
                            .background(Color(0x660A0B0F))
                    ) {
                        Icon(Icons.Default.Forward10, contentDescription = "+10s", tint = Color.White, modifier = Modifier.size(32.dp))
                    }
                }

                // Bottom scrim + seekbar + action buttons
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .align(Alignment.BottomCenter)
                        .background(Brush.verticalGradient(0f to Color.Transparent, 0.35f to Color(0xBB000000), 1f to Color(0xF0000000)))
                        .navigationBarsPadding()
                        .padding(horizontal = 16.dp, vertical = 12.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(formatTime(effectivePos), fontSize = 12.sp, color = Color.White)
                        Slider(
                            value = if (durationMs > 0L) (effectivePos.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f) else 0f,
                            onValueChange = { frac ->
                                isScrubbing = true
                                scrubPositionMs = (frac * durationMs).toLong()
                                interactionTick++
                            },
                            onValueChangeFinished = {
                                if (durationMs > 0L) onSeekTo(scrubPositionMs)
                                isScrubbing = false
                                interactionTick++
                            },
                            modifier = Modifier.weight(1f),
                            colors = SliderDefaults.colors(
                                thumbColor = Color.White,
                                activeTrackColor = AccentIndigoBright,
                                inactiveTrackColor = Color(0x44FFFFFF)
                            )
                        )
                        Text(
                            text = if (durationMs > 0L) "-${formatTime(remainingMs)}" else "--:--",
                            fontSize = 12.sp,
                            color = Color(0xCCFFFFFF)
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
                        horizontalArrangement = Arrangement.SpaceEvenly,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        PlayerActionButton(Icons.Default.Audiotrack, "Áudio") {
                            onRefreshAudioTracks()
                            showAudioSheet = true
                        }
                        PlayerActionButton(Icons.Default.Subtitles, "Legendas") {
                            showSubsSheet = true
                        }
                        val speedLabel = if (state.playerState.speed % 1f == 0f) {
                            "${state.playerState.speed.toInt()}.0x"
                        } else {
                            "${state.playerState.speed}x"
                        }
                        PlayerActionButton(Icons.Default.Speed, speedLabel) {
                            val idx = speedOptions.indexOfFirst { kotlin.math.abs(it - state.playerState.speed) < 0.05f }
                            val next = speedOptions[(idx + 1) % speedOptions.size]
                            onSetSpeed(next)
                            interactionTick++
                        }
                        if (state.selectedTitle?.episodes?.isNotEmpty() == true) {
                            PlayerActionButton(Icons.AutoMirrored.Filled.PlaylistPlay, "Episódios") {
                                showEpisodesSheet = true
                            }
                        }
                        PlayerActionButton(
                            icon = if (isLandscape) Icons.Default.FullscreenExit else Icons.Default.Fullscreen,
                            label = if (isLandscape) "Sair" else "Tela cheia"
                        ) {
                            toggleOrientation(!isLandscape)
                            interactionTick++
                        }
                    }
                }
            }
        }

        // Locked Controls Pill
        AnimatedVisibility(
            visible = isLocked && controlsVisible,
            enter = fadeIn(tween(120)),
            exit = fadeOut(tween(150)),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(bottom = 32.dp)
        ) {
            Surface(
                color = Color(0xDD12141A),
                shape = RoundedCornerShape(999.dp),
                modifier = Modifier
                    .border(1.dp, Color(0x44FFFFFF), RoundedCornerShape(999.dp))
                    .clickable { isLocked = false; controlsVisible = true; interactionTick++ }
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 18.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(Icons.Default.Lock, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
                    Text("Toque para desbloquear", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }

    // Audio Sheet
    if (showAudioSheet) {
        ModalBottomSheet(
            onDismissRequest = { showAudioSheet = false },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = SurfaceCard
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 18.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text("Faixa de Áudio", fontSize = 18.sp, fontWeight = FontWeight.Bold, color = Color.White)
                if (state.playerState.audioTracks.isEmpty()) {
                    Text(
                        text = "Áudio automático ativo (Original → Inglês → Português).",
                        color = TextMuted,
                        fontSize = 13.sp,
                        modifier = Modifier.padding(vertical = 12.dp)
                    )
                } else {
                    state.playerState.audioTracks.forEach { track ->
                        val active = track.selected || track.id == state.playerState.selectedAudioTrackId
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(if (active) AccentSoft else SurfaceElevated)
                                .border(1.dp, if (active) AccentIndigoBright else BorderSubtle, RoundedCornerShape(12.dp))
                                .clickable { onSelectAudioTrack(track.id); showAudioSheet = false }
                                .padding(14.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column {
                                val label = listOfNotNull(
                                    track.lang?.uppercase() ?: "Faixa ${track.id}",
                                    track.title?.takeIf { it.isNotBlank() }
                                ).joinToString(" · ")
                                Text(label, color = Color.White, fontWeight = FontWeight.SemiBold)
                            }
                            if (active) Icon(Icons.Default.Check, contentDescription = null, tint = Color(0xFFA5B4FC))
                        }
                    }
                }
                Spacer(Modifier.height(10.dp))
            }
        }
    }

    // Subtitles & Sync Sheet
    if (showSubsSheet) {
        ModalBottomSheet(
            onDismissRequest = { showSubsSheet = false },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = SurfaceCard
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 18.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text("Legendas", fontSize = 18.sp, fontWeight = FontWeight.Bold, color = Color.White)

                // Embedded MKV subtitles (100% synced natively to this release!)
                val embeddedList = state.playerState.embeddedSubTracks
                if (embeddedList.isNotEmpty()) {
                    Text("EMBEDIDAS NO VÍDEO (SYNC EXATO)", fontSize = 10.5.sp, fontWeight = FontWeight.Bold, color = Color(0xFFA5B4FC))
                    embeddedList.forEach { sub ->
                        val active = state.playerState.activeEmbeddedSubId == sub.id
                        val langLabel = when (sub.lang?.lowercase()) {
                            "eng", "en" -> "Inglês"
                            "por", "pob", "pt" -> "Português"
                            else -> sub.lang?.uppercase() ?: "Faixa ${sub.id}"
                        }
                        val detailText = listOfNotNull(
                            sub.title?.takeIf { it.isNotBlank() },
                            sub.codec?.uppercase()
                        ).joinToString(" · ")
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(if (active) AccentSoft else SurfaceElevated)
                                .border(1.dp, if (active) AccentIndigoBright else BorderSubtle, RoundedCornerShape(12.dp))
                                .clickable { onSelectEmbeddedSub(sub.id); showSubsSheet = false }
                                .padding(horizontal = 14.dp, vertical = 12.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("$langLabel (embutida)", color = Color.White, fontWeight = FontWeight.SemiBold)
                                if (detailText.isNotBlank()) {
                                    Text(detailText, fontSize = 11.sp, color = TextMuted)
                                }
                            }
                            if (active) Icon(Icons.Default.Check, contentDescription = null, tint = Color(0xFFA5B4FC))
                        }
                    }
                    if (state.subtitleGroups.isNotEmpty()) {
                        Text("EXTERNAS (ONLINE)", fontSize = 10.5.sp, fontWeight = FontWeight.Bold, color = TextMuted, modifier = Modifier.padding(top = 4.dp))
                    }
                }

                if (embeddedList.isEmpty() && state.subtitleGroups.isEmpty()) {
                    Text(
                        text = "Nenhuma legenda em Inglês ou Português encontrada para este episódio.",
                        color = TextMuted,
                        fontSize = 13.sp,
                        modifier = Modifier.padding(vertical = 8.dp)
                    )
                }

                state.subtitleGroups.keys.forEach { normLang ->
                    val list = state.subtitleGroups[normLang].orEmpty()
                    val idx = state.subtitleGroupIdx[normLang] ?: 0
                    val selected = state.playerState.activeEmbeddedSubId == null && state.activeSubNormLang == normLang && state.activeSubtitle != null
                    val name = when (normLang) {
                        "en" -> "Inglês"
                        "pt" -> "Português"
                        else -> normLang.uppercase()
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(if (selected) AccentSoft else SurfaceElevated)
                            .border(1.dp, if (selected) AccentIndigoBright else BorderSubtle, RoundedCornerShape(12.dp))
                            .clickable { onSelectSubLang(normLang, false) }
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text(name, color = Color.White, fontWeight = FontWeight.SemiBold)
                            if (list.size > 1) {
                                Text("Versão ${idx + 1}/${list.size}", fontSize = 11.sp, color = TextMuted)
                            }
                        }
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            if (selected && list.size > 1) {
                                OutlinedButton(
                                    onClick = { onSelectSubLang(normLang, true) },
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                                    shape = RoundedCornerShape(999.dp)
                                ) {
                                    Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(14.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Outra", fontSize = 11.sp)
                                }
                            }
                            if (selected) Icon(Icons.Default.Check, contentDescription = null, tint = Color(0xFFA5B4FC))
                        }
                    }
                }

                // Off option
                val isOff = state.activeSubtitle == null && state.playerState.activeEmbeddedSubId == null
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(if (isOff) AccentSoft else SurfaceElevated)
                        .border(1.dp, if (isOff) AccentIndigoBright else BorderSubtle, RoundedCornerShape(12.dp))
                        .clickable { onDisableSubs(); showSubsSheet = false }
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Desligada", color = Color.White, fontWeight = FontWeight.SemiBold)
                    if (isOff) Icon(Icons.Default.Check, contentDescription = null, tint = Color(0xFFA5B4FC))
                }

                HorizontalDivider(color = BorderSubtle)

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text("Sincronia", color = Color.White, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                        Text("${if (state.subtitleOffsetMs >= 0) "+" else ""}${state.subtitleOffsetMs} ms", fontSize = 12.sp, color = TextMuted)
                    }
                    Button(
                        onClick = onAutoSync,
                        enabled = !state.isSyncingSub && state.activeSubtitle != null,
                        colors = ButtonDefaults.buttonColors(containerColor = AccentIndigo),
                        shape = RoundedCornerShape(999.dp),
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp)
                    ) {
                        Text(if (state.isSyncingSub) "Sincronizando..." else "Auto-Sync", fontSize = 12.sp)
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(onClick = { onAdjustOffset(-250L) }, modifier = Modifier.weight(1f), contentPadding = PaddingValues(0.dp)) { Text("-250ms", fontSize = 12.sp) }
                    OutlinedButton(onClick = { onAdjustOffset(-100L) }, modifier = Modifier.weight(1f), contentPadding = PaddingValues(0.dp)) { Text("-100ms", fontSize = 12.sp) }
                    OutlinedButton(onClick = { onAdjustOffset(100L) }, modifier = Modifier.weight(1f), contentPadding = PaddingValues(0.dp)) { Text("+100ms", fontSize = 12.sp) }
                    OutlinedButton(onClick = { onAdjustOffset(250L) }, modifier = Modifier.weight(1f), contentPadding = PaddingValues(0.dp)) { Text("+250ms", fontSize = 12.sp) }
                }
                Spacer(Modifier.height(10.dp))
            }
        }
    }

    // Episodes Quick Switcher Sheet (opens directly with current season preselected)
    if (showEpisodesSheet) {
        val allEpisodes = state.selectedTitle?.episodes.orEmpty()
        val seasons = remember(allEpisodes) {
            allEpisodes.map { it.season }.distinct().sorted()
        }
        val currentSeason = state.selectedEpisode?.season?.takeIf { it in seasons } ?: seasons.firstOrNull() ?: 1
        var sheetSeason by remember(state.selectedTitle?.id, seasons, currentSeason) {
            mutableIntStateOf(currentSeason)
        }
        val seasonEpisodes = remember(allEpisodes, sheetSeason) {
            allEpisodes.filter { it.season == sheetSeason }
        }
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
            containerColor = SurfaceCard
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 18.dp, vertical = 10.dp)
            ) {
                Text(
                    text = state.selectedTitle?.title?.let { "$it · Temporada $sheetSeason" } ?: "Episódios",
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (seasons.size > 1) {
                    Spacer(Modifier.height(10.dp))
                    LazyRow(
                        state = seasonRowState,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(seasons) { s ->
                            FilterChip(
                                selected = s == sheetSeason,
                                onClick = { sheetSeason = s },
                                label = { Text("Temporada $s") },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = AccentSoft,
                                    selectedLabelColor = Color(0xFFC7D2FE)
                                )
                            )
                        }
                    }
                }
                Spacer(Modifier.height(12.dp))
                LazyColumn(
                    state = epListState,
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.height(380.dp)
                ) {
                    items(seasonEpisodes, key = { it.id.ifBlank { "${it.season}-${it.episode}" } }) { ep ->
                        val active = state.selectedEpisode?.season == ep.season && state.selectedEpisode?.episode == ep.episode
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(if (active) AccentSoft else SurfaceElevated)
                                .border(1.dp, if (active) AccentIndigoBright else BorderSubtle, RoundedCornerShape(12.dp))
                                .clickable { onSelectEpisode(ep); showEpisodesSheet = false }
                                .padding(10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .width(104.dp)
                                    .aspectRatio(16f / 9f)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(SurfaceCard),
                                contentAlignment = Alignment.Center
                            ) {
                                AsyncImage(
                                    model = ep.thumbnailUrl ?: state.selectedTitle?.backdropUrl ?: state.selectedTitle?.posterUrl,
                                    contentDescription = ep.title,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize()
                                )
                                Box(
                                    modifier = Modifier
                                        .size(28.dp)
                                        .clip(CircleShape)
                                        .background(Color(0x990A0B0F)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(Icons.Default.PlayArrow, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
                                }
                            }
                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(
                                    text = "${ep.episode}. ${ep.title}",
                                    color = Color.White,
                                    fontSize = 13.5.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                if (active) {
                                    Text(
                                        text = "Assistindo agora",
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = Color(0xFFA5B4FC)
                                    )
                                } else {
                                    ep.overview?.takeIf { it.isNotBlank() }?.let { ov ->
                                        Text(
                                            text = ov,
                                            fontSize = 11.sp,
                                            lineHeight = 15.sp,
                                            color = TextMuted,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PlayerActionButton(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit
) {
    Column(
        modifier = Modifier
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(3.dp)
    ) {
        Icon(icon, contentDescription = label, tint = Color.White, modifier = Modifier.size(21.dp))
        Text(label, fontSize = 11.sp, color = Color(0xDDFFFFFF), fontWeight = FontWeight.Medium)
    }
}

@Composable
private fun MediaSettingsScreen(
    state: MediaUiState,
    onSave: (MediaConfigPatch) -> Unit
) {
    var quality by remember(state.config) { mutableStateOf(state.config.preferredQuality) }
    var audioLang by remember(state.config) { mutableStateOf(state.config.preferredAudioLang) }
    var subLang by remember(state.config) { mutableStateOf(state.config.preferredSubtitleLang) }
    var autoPlayNext by remember(state.config) { mutableStateOf(state.config.autoPlayNext) }
    var autoSync by remember(state.config) { mutableStateOf(state.config.subtitleAutoSync) }
    var tvDeviceId by remember(state.config) { mutableStateOf(state.config.tvDeviceId.orEmpty()) }
    var advancedExpanded by remember { mutableStateOf(false) }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(BgObsidian)
            .statusBarsPadding(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Text("Configurações", fontSize = 28.sp, fontWeight = FontWeight.ExtraBold, color = Color.White)
            Spacer(Modifier.height(4.dp))
            Text("Reprodução, idioma e ajustes avançados.", fontSize = 13.sp, color = TextMuted)
            Spacer(Modifier.height(14.dp))
            Text("REPRODUÇÃO E IDIOMA", fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp, color = TextMuted)
        }

        item {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(SurfaceCard)
                    .border(1.dp, BorderSubtle, RoundedCornerShape(16.dp))
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Áudio padrão", color = Color.White, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                        Text("Prioridade automática", color = TextMuted, fontSize = 12.sp)
                    }
                    Text("Original → EN → PT", color = Color(0xFFA5B4FC), fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                }

                HorizontalDivider(color = BorderSubtle)

                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Legenda preferida", color = Color.White, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(
                            selected = !subLang.lowercase().startsWith("pt"),
                            onClick = { subLang = "en" },
                            label = { Text("Inglês") },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = AccentIndigo,
                                selectedLabelColor = Color.White
                            )
                        )
                        FilterChip(
                            selected = subLang.lowercase().startsWith("pt"),
                            onClick = { subLang = "pt-BR" },
                            label = { Text("Português") },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = AccentIndigo,
                                selectedLabelColor = Color.White
                            )
                        )
                    }
                }

                HorizontalDivider(color = BorderSubtle)

                SettingSwitchRow(
                    title = "Ativar legenda automaticamente",
                    subtitle = "Seleciona e sincroniza a mais compatível",
                    checked = autoSync,
                    onCheckedChange = { autoSync = it }
                )

                HorizontalDivider(color = BorderSubtle)

                SettingSwitchRow(
                    title = "Próximo episódio automático",
                    subtitle = "Continua séries sem interrupção",
                    checked = autoPlayNext,
                    onCheckedChange = { autoPlayNext = it }
                )

                Button(
                    onClick = {
                        onSave(
                            MediaConfigPatch(
                                preferredQuality = quality.trim(),
                                preferredAudioLang = audioLang.trim(),
                                preferredSubtitleLang = subLang.trim(),
                                autoPlayNext = autoPlayNext,
                                subtitleAutoSync = autoSync,
                                tvDeviceId = tvDeviceId.trim().ifBlank { null }
                            )
                        )
                    },
                    modifier = Modifier.fillMaxWidth().height(46.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = AccentIndigo),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Text("Salvar preferências", fontWeight = FontWeight.SemiBold)
                }
            }
        }

        item {
            Spacer(Modifier.height(6.dp))
            Text("VÍDEO", fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp, color = TextMuted)
        }

        item {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(SurfaceCard)
                    .border(1.dp, BorderSubtle, RoundedCornerShape(16.dp))
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text("Qualidade preferida", color = Color.White, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                val deviceResLabel = if (state.deviceResolutionTier >= 2160) "4K" else "${state.deviceResolutionTier}p"
                Text(
                    text = "No modo Automática, tenta $deviceResLabel → 4K e desce.",
                    color = TextMuted,
                    fontSize = 12.sp
                )
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(listOf("auto", "4k", "1440p", "1080p", "720p")) { q ->
                        FilterChip(
                            selected = quality.equals(q, ignoreCase = true) || (q == "auto" && quality.isBlank()),
                            onClick = { quality = q },
                            label = { Text(if (q == "auto") "Automática ($deviceResLabel)" else q.uppercase()) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = AccentSoft,
                                selectedLabelColor = Color(0xFFC7D2FE)
                            )
                        )
                    }
                }
            }
        }

        item {
            Spacer(Modifier.height(6.dp))
            Text("AVANÇADO", fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp, color = TextMuted)
        }

        // Collapsed Advanced & Diagnostics accordion
        item {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(SurfaceCard)
                    .border(1.dp, BorderSubtle, RoundedCornerShape(16.dp))
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { advancedExpanded = !advancedExpanded },
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Avançado e Diagnóstico", color = Color.White, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                        Text("ID da TV, idioma override e status de conexão", color = TextMuted, fontSize = 12.sp)
                    }
                    Icon(
                        imageVector = if (advancedExpanded) Icons.Default.ExpandMore else Icons.Default.ChevronRight,
                        contentDescription = null,
                        tint = TextMuted
                    )
                }

                AnimatedVisibility(visible = advancedExpanded) {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        HorizontalDivider(color = BorderSubtle)
                        OutlinedTextField(
                            value = tvDeviceId,
                            onValueChange = { tvDeviceId = it },
                            label = { Text("ID do dispositivo TV") },
                            modifier = Modifier.fillMaxWidth(),
                            singleLine = true
                        )
                        OutlinedTextField(
                            value = audioLang,
                            onValueChange = { audioLang = it },
                            label = { Text("Idioma de áudio (override)") },
                            modifier = Modifier.fillMaxWidth(),
                            singleLine = true
                        )
                        Text(
                            text = "WebSocket: ${if (state.wsConnected) "conectado" else "desconectado"}",
                            fontSize = 12.sp,
                            color = if (state.wsConnected) Color(0xFF34D399) else TextMuted
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SettingSwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
            Text(title, color = Color.White, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
            Text(subtitle, color = TextMuted, fontSize = 12.sp)
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = Color.White,
                checkedTrackColor = AccentIndigoBright
            )
        )
    }
}

private fun formatTime(positionMs: Long): String {
    val totalSeconds = (positionMs / 1000L).coerceAtLeast(0L)
    val hours = totalSeconds / 3600L
    val minutes = (totalSeconds % 3600L) / 60L
    val seconds = totalSeconds % 60L
    return if (hours > 0L) {
        "%d:%02d:%02d".format(hours, minutes, seconds)
    } else {
        "%02d:%02d".format(minutes, seconds)
    }
}
