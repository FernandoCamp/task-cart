package com.homecore.taskcart.media.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Cast
import androidx.compose.material.icons.filled.CastConnected
import androidx.compose.material.icons.filled.Forward10
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Replay10
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Subtitles
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.homecore.taskcart.media.data.MediaConfigPatch
import com.homecore.taskcart.media.data.MediaEpisode
import com.homecore.taskcart.media.data.MediaStream
import com.homecore.taskcart.media.data.MediaTitleSummary
import com.homecore.taskcart.media.data.WatchHistoryEntry

private val MediaDarkColorScheme = darkColorScheme(
    primary = Color(0xFF7C9CFF),
    onPrimary = Color(0xFF0A1020),
    secondary = Color(0xFF4FD1C5),
    background = Color(0xFF0F1117),
    surface = Color(0xFF171B26),
    surfaceVariant = Color(0xFF212738),
    onBackground = Color(0xFFEAECEF),
    onSurface = Color(0xFFEAECEF),
    onSurfaceVariant = Color(0xFF9AA4B2)
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MediaRootApp(
    viewModel: MediaViewModel,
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

    MaterialTheme(colorScheme = MediaDarkColorScheme) {
        Scaffold(
            containerColor = MediaDarkColorScheme.background,
            snackbarHost = { SnackbarHost(snackbarHostState) },
            topBar = {
                TopAppBar(
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = MediaDarkColorScheme.background,
                        titleContentColor = MediaDarkColorScheme.onBackground
                    ),
                    title = {
                        Text(
                            text = when (state.screen) {
                                MediaScreen.HOME -> "HomeCore Media"
                                MediaScreen.DETAIL -> state.selectedTitle?.title ?: "Detalhes"
                                MediaScreen.STREAMS -> "Streams"
                                MediaScreen.PLAYER -> if (state.isCastRemoteMode) "Controle TV" else "Player"
                                MediaScreen.SETTINGS -> "Configurações"
                            },
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    },
                    navigationIcon = {
                        if (state.screen != MediaScreen.HOME) {
                            IconButton(onClick = viewModel::navigateBack) {
                                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Voltar")
                            }
                        }
                    },
                    actions = {
                        if (state.screen == MediaScreen.PLAYER) {
                            IconButton(onClick = viewModel::toggleCastToTv) {
                                Icon(
                                    imageVector = if (state.isCastRemoteMode) {
                                        Icons.Default.CastConnected
                                    } else {
                                        Icons.Default.Cast
                                    },
                                    contentDescription = "Cast TV"
                                )
                            }
                            OutlinedButton(
                                onClick = onEnterPip,
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                            ) {
                                Text("PiP", style = MaterialTheme.typography.labelMedium)
                            }
                        }
                        if (state.screen != MediaScreen.SETTINGS) {
                            IconButton(onClick = viewModel::openSettings) {
                                Icon(Icons.Default.Settings, contentDescription = "Configurações")
                            }
                        }
                    }
                )
            }
        ) { innerPadding ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                AnimatedContent(
                    targetState = state.screen,
                    transitionSpec = {
                        fadeIn(animationSpec = tween(150)) togetherWith fadeOut(animationSpec = tween(150))
                    },
                    label = "media_screen_transition"
                ) { screen ->
                    when (screen) {
                        MediaScreen.HOME -> MediaHomeScreen(
                            state = state,
                            onQueryChange = viewModel::updateSearchQuery,
                            onSearch = viewModel::runSearch,
                            onOpenHistory = viewModel::openHistoryEntry,
                            onOpenTitle = viewModel::openTitle
                        )
                        MediaScreen.DETAIL -> MediaDetailScreen(
                            state = state,
                            onSelectEpisode = { ep -> viewModel.loadStreams(ep) },
                            onLoadMovieStreams = { viewModel.loadStreams(null) }
                        )
                        MediaScreen.STREAMS -> MediaStreamsScreen(
                            streams = state.streams,
                            isLoading = state.isLoading,
                            onPlayStream = viewModel::playStream
                        )
                        MediaScreen.PLAYER -> MediaPlayerScreen(
                            state = state,
                            onAttachSurface = { surface -> viewModel.playerEngine.attachSurface(surface) },
                            onTogglePlayPause = viewModel::togglePlayPause,
                            onSeekBy = viewModel::seekBy,
                            onAdjustOffset = viewModel::adjustSubtitleOffset,
                            onAutoSync = viewModel::triggerAutoSync,
                            onSelectSubLang = { lang, next -> viewModel.selectSubtitleLanguage(lang, next) },
                            onDisableSubs = viewModel::disableSubtitles,
                            onToggleCast = viewModel::toggleCastToTv
                        )
                        MediaScreen.SETTINGS -> MediaSettingsScreen(
                            state = state,
                            onSave = viewModel::saveConfig
                        )
                    }
                }

                if (state.isLoading) {
                    LinearProgressIndicator(
                        modifier = Modifier
                            .fillMaxWidth()
                            .align(Alignment.TopCenter)
                    )
                }
            }
        }
    }
}

@Composable
private fun MediaHomeScreen(
    state: MediaUiState,
    onQueryChange: (String) -> Unit,
    onSearch: () -> Unit,
    onOpenHistory: (WatchHistoryEntry) -> Unit,
    onOpenTitle: (String) -> Unit
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = state.searchQuery,
                    onValueChange = onQueryChange,
                    modifier = Modifier.weight(1f),
                    placeholder = { Text("Buscar filmes ou séries...") },
                    singleLine = true,
                    leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) }
                )
                Button(onClick = onSearch) {
                    Text("Buscar")
                }
            }
        }

        if (state.continueWatching.isNotEmpty()) {
            item {
                Text(
                    text = "Continuar assistindo",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold
                )
                Spacer(Modifier.height(8.dp))
                LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    items(state.continueWatching, key = { it.id.ifBlank { it.titleId } }) { entry ->
                        ContinueWatchingCard(entry = entry, onClick = { onOpenHistory(entry) })
                    }
                }
            }
        }

        item {
            Text(
                text = if (state.searchQuery.isBlank()) "Catálogo" else "Resultados",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold
            )
        }

        if (state.catalog.isEmpty() && !state.isLoading) {
            item {
                Text(
                    text = "Nenhum título encontrado ainda.",
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        } else {
            items(state.catalog, key = { it.id.ifBlank { it.title } }) { title ->
                TitleRowCard(title = title, onClick = { onOpenTitle(title.id) })
            }
        }
    }
}

@Composable
private fun ContinueWatchingCard(
    entry: WatchHistoryEntry,
    onClick: () -> Unit
) {
    val progress = if (entry.durationMs > 0L) {
        (entry.positionMs.toFloat() / entry.durationMs.toFloat()).coerceIn(0f, 1f)
    } else 0f

    Card(
        modifier = Modifier
            .width(200.dp)
            .clickable(onClick = onClick),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column {
            AsyncImage(
                model = entry.backdropUrl ?: entry.posterUrl,
                contentDescription = entry.title,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(105.dp)
                    .background(MaterialTheme.colorScheme.surfaceVariant)
            )
            LinearProgressIndicator(
                progress = { progress },
                modifier = Modifier.fillMaxWidth()
            )
            Column(modifier = Modifier.padding(10.dp)) {
                Text(
                    text = entry.title,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                val subtitle = if (entry.season != null && entry.episode != null) {
                    "T${entry.season}E${entry.episode}"
                } else {
                    "Retomar"
                }
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun TitleRowCard(
    title: MediaTitleSummary,
    onClick: () -> Unit
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            AsyncImage(
                model = title.posterUrl,
                contentDescription = title.title,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .size(width = 64.dp, height = 96.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant)
            )
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = title.title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                val meta = listOfNotNull(title.year?.toString(), title.type.uppercase()).joinToString(" • ")
                if (meta.isNotBlank()) {
                    Text(
                        text = meta,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                title.overview?.takeIf { it.isNotBlank() }?.let { overview ->
                    Text(
                        text = overview,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

@Composable
private fun MediaDetailScreen(
    state: MediaUiState,
    onSelectEpisode: (MediaEpisode) -> Unit,
    onLoadMovieStreams: () -> Unit
) {
    val detail = state.selectedTitle ?: return
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            AsyncImage(
                model = detail.backdropUrl ?: detail.posterUrl,
                contentDescription = detail.title,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(16f / 9f)
                    .clip(RoundedCornerShape(12.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant)
            )
            Spacer(Modifier.height(12.dp))
            Text(
                text = detail.title,
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold
            )
            detail.overview?.takeIf { it.isNotBlank() }?.let {
                Spacer(Modifier.height(6.dp))
                Text(
                    text = it,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        if (detail.episodes.isEmpty()) {
            item {
                Button(
                    onClick = onLoadMovieStreams,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Default.PlayArrow, contentDescription = null)
                    Spacer(Modifier.width(6.dp))
                    Text("Listar streams")
                }
            }
        } else {
            item {
                Text(
                    text = "Episódios",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold
                )
            }
            items(detail.episodes, key = { it.id.ifBlank { "${it.season}-${it.episode}" } }) { ep ->
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onSelectEpisode(ep) },
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                ) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Text(
                            text = "T${ep.season}E${ep.episode} — ${ep.title}",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Medium
                        )
                        ep.overview?.takeIf { it.isNotBlank() }?.let {
                            Spacer(Modifier.height(4.dp))
                            Text(
                                text = it,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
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

@Composable
private fun MediaStreamsScreen(
    streams: List<MediaStream>,
    isLoading: Boolean,
    onPlayStream: (MediaStream) -> Unit
) {
    if (isLoading && streams.isEmpty()) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            CircularProgressIndicator()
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
                Text(
                    text = "Nenhum stream disponível para este título.",
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        } else {
            items(streams, key = { it.id.ifBlank { it.title + (it.infoHash ?: "") } }) { stream ->
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onPlayStream(stream) },
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                ) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            text = stream.title.ifBlank { stream.name ?: "Stream" },
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                        val details = listOfNotNull(
                            stream.quality,
                            stream.size,
                            stream.seeders?.let { "S:$it" },
                            if (stream.cached == true) "CACHED" else null
                        ).joinToString(" • ")
                        if (details.isNotBlank()) {
                            Text(
                                text = details,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.secondary
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MediaPlayerScreen(
    state: MediaUiState,
    onAttachSurface: (android.view.Surface?) -> Unit,
    onTogglePlayPause: () -> Unit,
    onSeekBy: (Long) -> Unit,
    onAdjustOffset: (Long) -> Unit,
    onAutoSync: () -> Unit,
    onSelectSubLang: (String, Boolean) -> Unit,
    onDisableSubs: () -> Unit,
    onToggleCast: () -> Unit
) {
    val positionMs = if (state.isCastRemoteMode) {
        state.remotePlaybackState?.positionMs ?: state.playerState.positionMs
    } else {
        state.playerState.positionMs
    }
    val isPlaying = if (state.isCastRemoteMode) {
        state.remotePlaybackState?.isPlaying == true
    } else {
        state.playerState.isPlaying
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(16f / 9f)
                .clip(RoundedCornerShape(12.dp))
                .background(Color.Black),
            contentAlignment = Alignment.Center
        ) {
            if (!state.isCastRemoteMode) {
                androidx.compose.ui.viewinterop.AndroidView(
                    modifier = Modifier.fillMaxSize(),
                    factory = { ctx ->
                        android.view.SurfaceView(ctx).apply {
                            holder.addCallback(object : android.view.SurfaceHolder.Callback {
                                override fun surfaceCreated(holder: android.view.SurfaceHolder) {
                                    onAttachSurface(holder.surface)
                                }
                                override fun surfaceChanged(
                                    holder: android.view.SurfaceHolder,
                                    format: Int,
                                    width: Int,
                                    height: Int
                                ) {
                                    onAttachSurface(holder.surface)
                                }
                                override fun surfaceDestroyed(holder: android.view.SurfaceHolder) {
                                    onAttachSurface(null)
                                }
                            })
                        }
                    }
                )
            }
            if (state.isCastRemoteMode || state.playerState.statusMessage != null) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = if (state.isCastRemoteMode) {
                            "Reproduzindo na TV (Controle Remoto)"
                        } else {
                            state.playerState.statusMessage.orEmpty()
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = Color.White
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = formatTime(positionMs),
                        style = MaterialTheme.typography.headlineMedium,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = { onSeekBy(-10_000L) }) {
                Icon(Icons.Default.Replay10, contentDescription = "-10s", modifier = Modifier.size(32.dp))
            }
            Button(onClick = onTogglePlayPause) {
                Icon(
                    imageVector = if (isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                    contentDescription = if (isPlaying) "Pausar" else "Reproduzir"
                )
                Spacer(Modifier.width(6.dp))
                Text(if (isPlaying) "Pausar" else "Play")
            }
            IconButton(onClick = { onSeekBy(10_000L) }) {
                Icon(Icons.Default.Forward10, contentDescription = "+10s", modifier = Modifier.size(32.dp))
            }
        }

        Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
        ) {
            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(Icons.Default.Subtitles, contentDescription = null)
                        Text("Sincronia: ${if (state.subtitleOffsetMs >= 0) "+" else ""}${state.subtitleOffsetMs} ms")
                    }
                    Button(
                        onClick = onAutoSync,
                        enabled = !state.isSyncingSub && state.activeSubtitle != null,
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp)
                    ) {
                        Text(if (state.isSyncingSub) "Sincronizando..." else "Auto-Sync")
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    OutlinedButton(onClick = { onAdjustOffset(-500L) }, contentPadding = PaddingValues(horizontal = 10.dp)) { Text("-500") }
                    OutlinedButton(onClick = { onAdjustOffset(-100L) }, contentPadding = PaddingValues(horizontal = 10.dp)) { Text("-100") }
                    OutlinedButton(onClick = { onAdjustOffset(100L) }, contentPadding = PaddingValues(horizontal = 10.dp)) { Text("+100") }
                    OutlinedButton(onClick = { onAdjustOffset(500L) }, contentPadding = PaddingValues(horizontal = 10.dp)) { Text("+500") }
                }
                if (state.subtitleGroups.isNotEmpty()) {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(state.subtitleGroups.keys.toList(), key = { it }) { normLang ->
                            val list = state.subtitleGroups[normLang].orEmpty()
                            val idx = state.subtitleGroupIdx[normLang] ?: 0
                            val selected = state.activeSubNormLang == normLang && state.activeSubtitle != null
                            val name = if (normLang == "en") "Inglês" else if (normLang == "pt") "Português" else normLang.uppercase()
                            val suffix = if (list.size > 1) " (${idx + 1}/${list.size})" else ""
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                FilterChip(
                                    selected = selected,
                                    onClick = { onSelectSubLang(normLang, false) },
                                    label = { Text("$name$suffix") }
                                )
                                if (selected && list.size > 1) {
                                    OutlinedButton(
                                        onClick = { onSelectSubLang(normLang, true) },
                                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp)
                                    ) {
                                        Text("↻ Outra")
                                    }
                                }
                            }
                        }
                        item(key = "sub_off") {
                            FilterChip(
                                selected = state.activeSubtitle == null,
                                onClick = onDisableSubs,
                                label = { Text("Desligada") }
                            )
                        }
                    }
                }
            }
        }

        OutlinedButton(
            onClick = onToggleCast,
            modifier = Modifier.fillMaxWidth()
        ) {
            Icon(
                imageVector = if (state.isCastRemoteMode) Icons.Default.CastConnected else Icons.Default.Cast,
                contentDescription = null
            )
            Spacer(Modifier.width(8.dp))
            Text(
                if (state.isCastRemoteMode) "Voltar para o celular" else "Enviar para TV (Cast)"
            )
        }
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

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            OutlinedTextField(
                value = quality,
                onValueChange = { quality = it },
                label = { Text("Qualidade preferida") },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true
            )
        }
        item {
            OutlinedTextField(
                value = audioLang,
                onValueChange = { audioLang = it },
                label = { Text("Idioma de áudio") },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true
            )
        }
        item {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("Idioma preferido de legenda", style = MaterialTheme.typography.labelLarge)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = !subLang.lowercase().startsWith("pt"),
                        onClick = { subLang = "en" },
                        label = { Text("Inglês (en)") }
                    )
                    FilterChip(
                        selected = subLang.lowercase().startsWith("pt"),
                        onClick = { subLang = "pt-BR" },
                        label = { Text("Português (pt-BR)") }
                    )
                }
                Text(
                    "Áudio padrão: idioma original → Inglês → Português",
                    style = MaterialTheme.typography.bodySmall
                )
            }
        }
        item {
            OutlinedTextField(
                value = tvDeviceId,
                onValueChange = { tvDeviceId = it },
                label = { Text("ID do dispositivo TV") },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true
            )
        }
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Reproduzir próximo episódio")
                Switch(checked = autoPlayNext, onCheckedChange = { autoPlayNext = it })
            }
        }
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Ativar legenda automaticamente por padrão")
                Switch(checked = autoSync, onCheckedChange = { autoSync = it })
            }
        }
        item {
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
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("Salvar configurações")
            }
        }
        item {
            Text(
                text = "WebSocket: ${if (state.wsConnected) "conectado" else "desconectado"}",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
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
