package com.homecore.taskcart.media.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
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
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.DownloadDone
import androidx.compose.material.icons.filled.Downloading
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.homecore.taskcart.media.data.MediaEpisode
import com.homecore.taskcart.media.data.MediaStream
import com.homecore.taskcart.media.download.DownloadStatus
import com.homecore.taskcart.media.download.buildDownloadId

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MediaDetailScreen(
    state: MediaUiState,
    onBack: () -> Unit,
    onPlayBest: (MediaEpisode?) -> Unit,
    onLoadStreamsInPlace: (MediaEpisode?) -> Unit,
    onPlayStream: (MediaStream, MediaEpisode?) -> Unit,
    onDownload: (MediaEpisode?) -> Unit = {},
    onRateTitle: (String, Int) -> Unit = { _, _ -> },
    onClearRating: (String) -> Unit = {}
) {
    val detail = state.browsingTitle ?: return
    key(detail.id) {
        val isSeries = detail.type.equals("series", ignoreCase = true) || detail.episodes.isNotEmpty()
        val seasons = remember(detail.episodes) {
            detail.episodes.map { it.season }.distinct().sorted()
        }
        val playingSameTitle = state.selectedTitle?.id == detail.id
        val initialEp = if (playingSameTitle && state.selectedEpisode != null) {
            state.selectedEpisode
        } else {
            state.browsingEpisode?.takeIf { ep ->
                ep.id.startsWith("${detail.id}:") || (seasons.isNotEmpty() && ep.season in seasons)
            }
        }
        var activeSeason by remember(detail.id, seasons, initialEp?.season) {
            mutableIntStateOf(resolveDetailActiveSeason(seasons, initialEp))
        }
        var manualEpisode by remember(detail.id, activeSeason, initialEp?.season, initialEp?.episode) {
            val preferred = if (initialEp?.season == activeSeason) initialEp.episode.takeIf { it > 0 } else null
            val firstInSeason = detail.episodes.firstOrNull { it.season == activeSeason }?.episode
            mutableIntStateOf(preferred ?: firstInSeason ?: 1)
        }
        var overviewExpanded by remember(detail.id) { mutableStateOf(false) }
        var showSourcesSheet by remember(detail.id) { mutableStateOf(false) }

        val seasonEpisodes = remember(detail.episodes, activeSeason) {
            detail.episodes.filter { it.season == activeSeason }
        }
        val detailListState = rememberLazyListState()
        val seasonRowState = rememberLazyListState()

        LaunchedEffect(seasons, activeSeason) {
            val sIdx = seasons.indexOf(activeSeason)
            if (sIdx >= 0) seasonRowState.scrollToItem(sIdx)
        }
        LaunchedEffect(detail.id, activeSeason, initialEp?.season, initialEp?.episode) {
            if (initialEp?.season == activeSeason) {
                val epIdx = seasonEpisodes.indexOfFirst { it.episode == initialEp.episode }
                if (epIdx > 1) detailListState.scrollToItem((epIdx + 2).coerceAtLeast(0))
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

    Box(modifier = Modifier.fillMaxSize().background(MediaTokens.BgObsidian)) {
        LazyColumn(
            state = detailListState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(bottom = 110.dp)
        ) {
            item(key = "hero") {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(310.dp)
                        .clipToBounds()
                ) {
                    AsyncImage(
                        model = detail.backdropUrl ?: detail.posterUrl,
                        contentDescription = detail.title,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .fillMaxSize()
                            .graphicsLayer {
                                translationY = if (detailListState.firstVisibleItemIndex == 0) {
                                    (detailListState.firstVisibleItemScrollOffset * 0.28f).coerceIn(0f, 160f)
                                } else {
                                    0f
                                }
                            }
                            .background(MediaTokens.SurfaceLow)
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(
                                Brush.verticalGradient(
                                    0.0f to Color(0x880A0B0F),
                                    0.48f to Color(0x330A0B0F),
                                    1.0f to MediaTokens.BgObsidian
                                )
                            )
                    )
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier
                            .statusBarsPadding()
                            .padding(12.dp)
                            .clip(CircleShape)
                            .background(Color(0x990A0B0F))
                            .border(1.dp, MediaTokens.BorderStrong, CircleShape)
                    ) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Voltar", tint = Color.White)
                    }
                }
            }

            item(key = "info") {
                Column(
                    modifier = Modifier.padding(horizontal = 18.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                        verticalAlignment = Alignment.Bottom
                    ) {
                        AsyncImage(
                            model = detail.posterUrl,
                            contentDescription = detail.title,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .width(86.dp)
                                .aspectRatio(2f / 3f)
                                .clip(RoundedCornerShape(12.dp))
                                .background(MediaTokens.SurfaceCard)
                                .border(1.dp, MediaTokens.BorderStrong, RoundedCornerShape(12.dp))
                        )
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            MetaBadgePill(
                                text = if (isSeries) "SÉRIE" else "FILME",
                                containerColor = MediaTokens.AccentSoft,
                                borderColor = Color(0x666366F1),
                                textColor = MediaTokens.AccentTint
                            )
                            Text(
                                text = detail.title,
                                style = MaterialTheme.typography.headlineSmall,
                                color = Color.White,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        detail.year?.let { MetaBadgePill(it.toString()) }
                        detail.rating?.takeIf { it > 0.0 }?.let { r ->
                            MetaBadgePill(
                                text = "★ %.1f".format(r),
                                containerColor = Color(0x22FBBF24),
                                borderColor = Color(0x55FBBF24),
                                textColor = MediaTokens.Warning
                            )
                        }
                        detail.originalLanguage?.takeIf { it.isNotBlank() }?.let { lang ->
                            MetaBadgePill("Orig. ${lang.uppercase()}")
                        }
                        detail.genres.take(3).forEach { g -> MetaBadgePill(g) }
                    }

                    detail.overview?.takeIf { it.isNotBlank() }?.let { ov ->
                        Text(
                            text = ov,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MediaTokens.TextSecondary,
                            maxLines = if (overviewExpanded) Int.MAX_VALUE else 3,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier
                                .animateContentSize(
                                    animationSpec = spring(dampingRatio = 0.85f, stiffness = Spring.StiffnessMediumLow)
                                )
                                .clickable { overviewExpanded = !overviewExpanded }
                        )
                    }

                    if (isSeries && detail.episodes.isEmpty()) {
                        if (state.isLoading) {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(18.dp),
                                    strokeWidth = 2.dp,
                                    color = MediaTokens.AccentIndigoBright
                                )
                                Text(
                                    text = "Carregando episódios...",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MediaTokens.TextMuted
                                )
                            }
                        } else {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                OutlinedButton(
                                    onClick = { if (activeSeason > 1) activeSeason-- },
                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                    shape = CircleShape
                                ) { Text("T-") }
                                Text("T$activeSeason", color = Color.White, fontWeight = FontWeight.Bold)
                                OutlinedButton(
                                    onClick = { activeSeason++ },
                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                    shape = CircleShape
                                ) { Text("T+") }
                                Spacer(Modifier.width(6.dp))
                                OutlinedButton(
                                    onClick = { if (manualEpisode > 1) manualEpisode-- },
                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                    shape = CircleShape
                                ) { Text("E-") }
                                Text("E$manualEpisode", color = Color.White, fontWeight = FontWeight.Bold)
                                OutlinedButton(
                                    onClick = { manualEpisode++ },
                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                    shape = CircleShape
                                ) { Text("E+") }
                            }
                        }
                    }

                    Spacer(Modifier.height(2.dp))
                    val targetDownloadId = buildDownloadId(detail.id, targetEpisode?.season, targetEpisode?.episode)
                    val targetDownload = state.downloads.firstOrNull { it.id == targetDownloadId }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Button(
                            onClick = { onPlayBest(targetEpisode) },
                            modifier = Modifier.weight(1f).height(48.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = MediaTokens.AccentIndigo),
                            shape = CircleShape
                        ) {
                            Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(19.dp))
                            Spacer(Modifier.width(6.dp))
                            val label = targetEpisode?.let { "Assistir T${it.season}:E${it.episode}" } ?: "Assistir agora"
                            Text(label, style = MaterialTheme.typography.labelLarge, maxLines = 1)
                        }
                        OutlinedButton(
                            onClick = { onDownload(targetEpisode) },
                            modifier = Modifier.height(48.dp),
                            shape = CircleShape,
                            border = BorderStroke(
                                1.dp,
                                if (targetDownload?.status == DownloadStatus.COMPLETED) MediaTokens.Success else MediaTokens.BorderStrong
                            ),
                            colors = ButtonDefaults.outlinedButtonColors(
                                containerColor = if (targetDownload?.status == DownloadStatus.COMPLETED) Color(0x2234D399) else MediaTokens.SurfaceCard,
                                contentColor = if (targetDownload?.status == DownloadStatus.COMPLETED) MediaTokens.Success else Color.White
                            ),
                            contentPadding = PaddingValues(horizontal = 14.dp)
                        ) {
                            val icon = when (targetDownload?.status) {
                                DownloadStatus.COMPLETED -> Icons.Default.DownloadDone
                                DownloadStatus.DOWNLOADING, DownloadStatus.QUEUED -> Icons.Default.Downloading
                                else -> Icons.Default.Download
                            }
                            Icon(icon, contentDescription = "Baixar", modifier = Modifier.size(18.dp))
                            if (targetDownload?.status == DownloadStatus.DOWNLOADING) {
                                Spacer(Modifier.width(4.dp))
                                Text("${targetDownload.progressPercent}%", style = MaterialTheme.typography.labelMedium)
                            }
                        }
                        OutlinedButton(
                            onClick = {
                                onLoadStreamsInPlace(targetEpisode)
                                showSourcesSheet = true
                            },
                            modifier = Modifier.height(48.dp),
                            shape = CircleShape,
                            border = BorderStroke(1.dp, MediaTokens.BorderStrong),
                            colors = ButtonDefaults.outlinedButtonColors(
                                containerColor = MediaTokens.SurfaceCard,
                                contentColor = Color.White
                            ),
                            contentPadding = PaddingValues(horizontal = 14.dp)
                        ) {
                            Icon(Icons.Default.Tune, contentDescription = "Fontes", modifier = Modifier.size(18.dp))
                        }
                    }

                    Text(
                        text = "Download offline: ${state.downloadCodecCapabilities.ruleSummary}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MediaTokens.TextMuted
                    )

                    StarRatingBar(
                        rating = state.userRatings[detail.id],
                        onRate = { stars -> onRateTitle(detail.id, stars) },
                        onClear = { onClearRating(detail.id) }
                    )
                }
            }

            if (detail.episodes.isNotEmpty()) {
                item(key = "season_bar") {
                    Spacer(Modifier.height(16.dp))
                    if (seasons.size > 1) {
                        LazyRow(
                            state = seasonRowState,
                            contentPadding = PaddingValues(horizontal = 18.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            items(seasons, key = { "s-$it" }) { s ->
                                val isSel = s == activeSeason
                                val seasonBg by animateColorAsState(
                                    targetValue = if (isSel) MediaTokens.AccentSoft else MediaTokens.SurfaceCard,
                                    animationSpec = tween(160),
                                    label = "season_bg_$s"
                                )
                                val seasonBorder by animateColorAsState(
                                    targetValue = if (isSel) MediaTokens.AccentIndigoBright else MediaTokens.BorderSubtle,
                                    animationSpec = tween(160),
                                    label = "season_border_$s"
                                )
                                val seasonText by animateColorAsState(
                                    targetValue = if (isSel) MediaTokens.AccentTint else MediaTokens.TextMuted,
                                    animationSpec = tween(160),
                                    label = "season_text_$s"
                                )
                                val seasonInteraction = remember { MutableInteractionSource() }
                                androidx.compose.material3.Surface(
                                    onClick = { activeSeason = s },
                                    interactionSource = seasonInteraction,
                                    color = seasonBg,
                                    shape = CircleShape,
                                    border = BorderStroke(1.dp, seasonBorder),
                                    modifier = Modifier.pressScale(seasonInteraction, pressedScale = 0.94f)
                                ) {
                                    Text(
                                        text = "Temporada $s",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = seasonText,
                                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
                                    )
                                }
                            }
                        }
                        Spacer(Modifier.height(10.dp))
                    } else {
                        SectionHeader("Episódios")
                    }
                }

                items(seasonEpisodes, key = { "ep-${it.season}-${it.episode}" }) { ep ->
                    val isCurrent = playingSameTitle &&
                        state.selectedEpisode?.season == ep.season &&
                        state.selectedEpisode?.episode == ep.episode
                    Box(modifier = Modifier.animateItem()) {
                        EpisodeCard(
                            episode = ep,
                            fallbackImageUrl = detail.backdropUrl ?: detail.posterUrl,
                            isCurrent = isCurrent,
                            onClick = { onPlayBest(ep) },
                            modifier = Modifier.padding(horizontal = 18.dp, vertical = 5.dp)
                        )
                    }
                }
            }
        }
    }

    if (showSourcesSheet) {
        SourcesBottomSheet(
            streams = state.browsingStreams,
            isLoading = state.isLoadingBrowsingStreams,
            activeUrl = if (playingSameTitle) {
                if (state.isCastRemoteMode) {
                    state.castStreamUrl ?: state.remotePlaybackState?.streamUrl
                } else {
                    state.playerState.activeUrl
                }
            } else {
                null
            },
            onDismiss = { showSourcesSheet = false },
            onSelectStream = { stream -> onPlayStream(stream, targetEpisode) }
        )
    }
    }
}

@Composable
fun MediaStreamsScreen(
    streams: List<MediaStream>,
    isLoading: Boolean,
    onBack: () -> Unit,
    onPlayStream: (MediaStream) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MediaTokens.BgObsidian)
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
            Text("Escolher fonte", style = MaterialTheme.typography.titleLarge, color = Color.White)
        }
        if (isLoading && streams.isEmpty()) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(color = MediaTokens.AccentIndigoBright)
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
                    Text("Nenhuma fonte disponível para este título.", color = MediaTokens.TextMuted)
                }
            } else {
                items(streams, key = { it.id.ifBlank { it.title + (it.infoHash ?: "") } }) { stream ->
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(MediaTokens.SurfaceLow)
                            .border(1.dp, MediaTokens.BorderSubtle, RoundedCornerShape(14.dp))
                            .clickable { onPlayStream(stream) }
                            .padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            if (stream.cached == true || !stream.url.isNullOrBlank()) {
                                MetaBadgePill(
                                    text = "RD+",
                                    containerColor = Color(0x2234D399),
                                    borderColor = Color(0x5534D399),
                                    textColor = MediaTokens.Success
                                )
                            }
                            stream.quality?.let {
                                MetaBadgePill(
                                    text = it,
                                    containerColor = MediaTokens.AccentSoft,
                                    borderColor = Color(0x556366F1),
                                    textColor = MediaTokens.AccentTint
                                )
                            }
                            stream.size?.let { MetaBadgePill(it) }
                        }
                        Text(
                            text = stream.title.ifBlank { stream.name ?: "Stream" },
                            style = MaterialTheme.typography.bodySmall,
                            color = Color.White,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}
