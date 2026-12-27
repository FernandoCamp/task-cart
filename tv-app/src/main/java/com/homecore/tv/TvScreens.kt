package com.homecore.tv

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Source
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.homecore.taskcart.media.data.MediaDeviceInfo
import com.homecore.taskcart.media.data.MediaEpisode
import com.homecore.taskcart.media.data.MediaStream
import com.homecore.taskcart.media.data.MediaTitleSummary
import com.homecore.taskcart.media.data.WatchHistoryEntry
import java.util.Locale
import kotlinx.coroutines.delay
import kotlin.math.abs

@Composable
fun TvRootShell(
    state: TvUiState,
    viewModel: TvViewModel
) {
    val wsStatus = resolveWsStatus(state.wsConnected, state.wsConnecting)

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(TvTokens.Bg)
    ) {
        when (state.screen) {
            TvScreen.PLAYER -> TvPlayerScreen(state = state, viewModel = viewModel)
            TvScreen.DETAIL -> TvDetailScreen(state = state, viewModel = viewModel)
            TvScreen.BROWSE -> {
                Row(modifier = Modifier.fillMaxSize()) {
                    TvNavRail(
                        activeTab = state.activeTab,
                        wsStatus = wsStatus,
                        onSelectTab = viewModel::selectTab
                    )
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                    ) {
                        when (state.activeTab) {
                            TvTab.HOME -> TvHomeContent(
                                state = state,
                                onPlayHero = { id, s, e -> viewModel.playHeroMedia(id, s, e) },
                                onOpenTitle = { id -> viewModel.openDetail(id) },
                                onOpenContinue = viewModel::openContinueEntry,
                                onRemoveHistory = viewModel::removeFromHistory,
                                onRetry = viewModel::loadHome
                            )
                            TvTab.SEARCH -> TvSearchContent(
                                state = state,
                                onQueryChange = viewModel::updateSearchQuery,
                                onTypeFilterChange = viewModel::setSearchTypeFilter,
                                onSubmit = viewModel::submitSearch,
                                onOpenTitle = { id -> viewModel.openDetail(id) }
                            )
                            TvTab.MOVIES -> TvCatalogContent(
                                heading = "Filmes",
                                items = state.moviesCatalog,
                                selectedGenre = state.catalogFilterGenre,
                                isLoading = state.isLoadingHome,
                                onSelectGenre = viewModel::selectCatalogGenre,
                                onOpenTitle = { id -> viewModel.openDetail(id) }
                            )
                            TvTab.SERIES -> TvCatalogContent(
                                heading = "Séries",
                                items = state.seriesCatalog,
                                selectedGenre = state.catalogFilterGenre,
                                isLoading = state.isLoadingHome,
                                onSelectGenre = viewModel::selectCatalogGenre,
                                onOpenTitle = { id -> viewModel.openDetail(id) }
                            )
                            TvTab.CAST -> TvCastContent(
                                state = state,
                                wsStatus = wsStatus,
                                onRefreshDevices = viewModel::refreshDevices,
                                onReconnectWs = { viewModel.reconnectWs(forceRebuild = false) },
                                onSaveConfig = viewModel::saveServerConfig
                            )
                            TvTab.SETTINGS -> TvSettingsContent(
                                state = state,
                                onPreviewSubtitleScale = viewModel::previewSubtitleScale,
                                onSavePreferences = viewModel::savePreferences
                            )
                        }
                    }
                }
            }
        }

        // Transient toast banner (non-intrusive, never steals D-pad focus)
        val bannerText = state.errorMessage ?: state.infoMessage
        val isError = state.errorMessage != null
        if (!bannerText.isNullOrBlank() && state.screen != TvScreen.PLAYER) {
            LaunchedEffect(bannerText) {
                delay(if (isError) 5_000L else 3_000L)
                viewModel.clearMessages()
            }
            Surface(
                color = if (isError) Color(0xEE4A1A1A) else Color(0xEE171923),
                border = BorderStroke(1.dp, if (isError) TvTokens.Error else TvTokens.AccentBright),
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(18.dp)
            ) {
                Text(
                    text = bannerText,
                    style = MaterialTheme.typography.bodyMedium,
                    color = TvTokens.TextPrimary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 9.dp)
                )
            }
        }
    }
}

private data class HeroPresentation(
    val imdbId: String,
    val eyebrow: String,
    val title: String,
    val backdropUrl: String?,
    val meta: String,
    val overview: String?,
    val primaryLabel: String,
    val season: Int? = null,
    val episode: Int? = null,
    val isContinue: Boolean = false
)

@Composable
private fun TvHomeContent(
    state: TvUiState,
    onPlayHero: (imdbId: String, season: Int?, episode: Int?) -> Unit,
    onOpenTitle: (String) -> Unit,
    onOpenContinue: (WatchHistoryEntry) -> Unit,
    onRemoveHistory: (String) -> Unit,
    onRetry: () -> Unit
) {
    val allCatalog = remember(state.moviesCatalog, state.seriesCatalog) {
        (state.moviesCatalog + state.seriesCatalog).distinctBy { it.imdbId ?: it.id }
    }
    val hero = remember(state.continueWatching, state.recommendations, allCatalog) {
        val cont = state.continueWatching.firstOrNull()
        if (cont != null) {
            val match = allCatalog.firstOrNull { (it.imdbId ?: it.id) == cont.titleId }
                ?: state.recommendations.flatMap { it.items }.firstOrNull { (it.imdbId ?: it.id) == cont.titleId }
            val remMin = if (cont.durationMs > cont.positionMs && cont.durationMs > 0L) {
                ((cont.durationMs - cont.positionMs) / 60_000L).coerceAtLeast(1L)
            } else 0L
            val meta = buildList {
                if (cont.season != null && cont.episode != null) add("T${cont.season}:E${cont.episode}")
                if (cont.positionMs > 0L) add("Em ${formatTvTime(cont.positionMs)}")
                if (remMin > 0L) add("${remMin} min rest.")
                match?.year?.let { add(it.toString()) }
            }.joinToString("  •  ")
            HeroPresentation(
                imdbId = cont.titleId,
                eyebrow = "CONTINUAR ASSISTINDO",
                title = cont.title,
                backdropUrl = cont.backdropUrl ?: match?.backdropUrl ?: cont.posterUrl ?: match?.posterUrl,
                meta = meta,
                overview = match?.overview,
                primaryLabel = "Continuar",
                season = cont.season,
                episode = cont.episode,
                isContinue = true
            )
        } else {
            val featured = state.recommendations.firstOrNull()?.items?.firstOrNull()
                ?: state.moviesCatalog.firstOrNull()
                ?: state.seriesCatalog.firstOrNull()
            featured?.let { item ->
                val meta = buildList {
                    item.year?.let { add(it.toString()) }
                    item.rating?.takeIf { it > 0.0 }?.let { add("★ ${String.format(Locale.US, "%.1f", it)}") }
                    if (item.genres.isNotEmpty()) add(item.genres.take(2).joinToString(" · "))
                }.joinToString("  •  ")
                HeroPresentation(
                    imdbId = item.imdbId ?: item.id,
                    eyebrow = "DESTAQUE",
                    title = item.title,
                    backdropUrl = item.backdropUrl ?: item.posterUrl,
                    meta = meta,
                    overview = item.overview,
                    primaryLabel = "Assistir agora",
                    isContinue = false
                )
            }
        }
    }

    val forYouItems = remember(state.recommendations, allCatalog) {
        val recItems = state.recommendations.flatMap { it.items }.distinctBy { it.imdbId ?: it.id }
        if (recItems.isNotEmpty()) recItems.take(20) else allCatalog.take(20)
    }

    if (state.isLoadingHome && hero == null && state.continueWatching.isEmpty()) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            CircularProgressIndicator(color = TvTokens.AccentBright)
        }
        return
    }

    if (hero == null && state.continueWatching.isEmpty() && !state.errorMessage.isNullOrBlank()) {
        Column(
            modifier = Modifier.fillMaxSize().padding(32.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = "Sem conexão com o servidor HomeCore",
                style = MaterialTheme.typography.headlineSmall,
                color = TvTokens.TextPrimary
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = state.errorMessage,
                style = MaterialTheme.typography.bodyMedium,
                color = TvTokens.TextMuted
            )
            Spacer(modifier = Modifier.height(16.dp))
            TvFocusableButton(
                text = "Tentar novamente",
                icon = Icons.Filled.Refresh,
                primary = true,
                onClick = onRetry
            )
        }
        return
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = 26.dp),
        verticalArrangement = Arrangement.spacedBy(20.dp)
    ) {
        if (hero != null) {
            item(key = "hero") {
                TvHeroBanner(
                    hero = hero,
                    isRemovingHistory = state.isRemovingHistory,
                    onPlay = { onPlayHero(hero.imdbId, hero.season, hero.episode) },
                    onDetails = {
                        if (hero.isContinue) {
                            val entry = state.continueWatching.firstOrNull { it.titleId == hero.imdbId }
                            if (entry != null) onOpenContinue(entry) else onOpenTitle(hero.imdbId)
                        } else {
                            onOpenTitle(hero.imdbId)
                        }
                    },
                    onRemoveHistory = { onRemoveHistory(hero.imdbId) }
                )
            }
        }

        if (state.continueWatching.isNotEmpty()) {
            item(key = "continue") {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    ShelfTitle("Continuar assistindo")
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 24.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        items(state.continueWatching, key = { it.id }) { entry ->
                            TvContinueCard(
                                entry = entry,
                                onClick = { onOpenContinue(entry) }
                            )
                        }
                    }
                }
            }
        }

        if (state.moviesCatalog.isNotEmpty()) {
            item(key = "movies") {
                TvPosterShelf(
                    title = "Filmes em alta",
                    items = state.moviesCatalog.take(20),
                    onOpenTitle = onOpenTitle
                )
            }
        }

        if (state.seriesCatalog.isNotEmpty()) {
            item(key = "series") {
                TvPosterShelf(
                    title = "Séries em alta",
                    items = state.seriesCatalog.take(20),
                    onOpenTitle = onOpenTitle
                )
            }
        }

        if (forYouItems.isNotEmpty()) {
            item(key = "for_you") {
                TvPosterShelf(
                    title = "Para Você",
                    items = forYouItems,
                    onOpenTitle = onOpenTitle
                )
            }
        }
    }
}

@Composable
private fun TvHeroBanner(
    hero: HeroPresentation,
    isRemovingHistory: Boolean,
    onPlay: () -> Unit,
    onDetails: () -> Unit,
    onRemoveHistory: () -> Unit
) {
    val ctx = LocalContext.current
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(252.dp)
            .background(TvTokens.Surface)
    ) {
        if (!hero.backdropUrl.isNullOrBlank()) {
            AsyncImage(
                model = ImageRequest.Builder(ctx).data(hero.backdropUrl).crossfade(false).build(),
                contentDescription = hero.title,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxWidth(0.84f)
                    .fillMaxHeight()
                    .align(Alignment.CenterEnd)
            )
        }
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.horizontalGradient(
                        0f to TvTokens.Bg,
                        0.28f to TvTokens.Bg,
                        0.58f to TvTokens.Bg.copy(alpha = 0.72f),
                        1f to TvTokens.Bg.copy(alpha = 0.14f)
                    )
                )
        )
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        0f to Color.Transparent,
                        0.52f to Color.Transparent,
                        0.82f to TvTokens.Bg.copy(alpha = 0.7f),
                        1f to TvTokens.Bg
                    )
                )
        )
        Column(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .fillMaxWidth(0.74f)
                .padding(horizontal = 24.dp, vertical = 20.dp),
            verticalArrangement = Arrangement.spacedBy(7.dp)
        ) {
            Surface(
                color = TvTokens.Accent.copy(alpha = 0.28f),
                border = BorderStroke(1.dp, TvTokens.AccentSoft.copy(alpha = 0.35f)),
                shape = RoundedCornerShape(999.dp)
            ) {
                Text(
                    text = hero.eyebrow,
                    style = MaterialTheme.typography.labelSmall,
                    color = TvTokens.AccentSoft,
                    fontWeight = FontWeight.ExtraBold,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp)
                )
            }
            Text(
                text = hero.title,
                style = MaterialTheme.typography.displaySmall,
                color = TvTokens.TextPrimary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            if (hero.meta.isNotBlank()) {
                Text(
                    text = hero.meta,
                    style = MaterialTheme.typography.labelMedium,
                    color = TvTokens.TextSecondary
                )
            }
            if (!hero.overview.isNullOrBlank()) {
                Text(
                    text = hero.overview,
                    style = MaterialTheme.typography.bodySmall,
                    color = TvTokens.TextMuted,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Spacer(modifier = Modifier.height(4.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                TvFocusableButton(
                    text = hero.primaryLabel,
                    icon = Icons.Filled.PlayArrow,
                    primary = true,
                    onClick = onPlay
                )
                TvFocusableButton(
                    text = "Detalhes e Episódios",
                    icon = Icons.Filled.Info,
                    onClick = onDetails
                )
                if (hero.isContinue) {
                    TvFocusableButton(
                        text = "Remover do histórico",
                        icon = Icons.Filled.DeleteOutline,
                        ghost = true,
                        enabled = !isRemovingHistory,
                        onClick = onRemoveHistory
                    )
                }
            }
        }
    }
}

@Composable
private fun ShelfTitle(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.titleLarge,
        color = TvTokens.TextPrimary,
        modifier = Modifier.padding(horizontal = 24.dp)
    )
}

@Composable
private fun TvContinueCard(
    entry: WatchHistoryEntry,
    onClick: () -> Unit
) {
    val ctx = LocalContext.current
    val progress = if (entry.durationMs > 0L) {
        (entry.positionMs.toFloat() / entry.durationMs.toFloat()).coerceIn(0f, 1f)
    } else 0f

    Column(
        modifier = Modifier.width(196.dp),
        verticalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        TvFocusableCard(
            onClick = onClick,
            modifier = Modifier
                .fillMaxWidth()
                .height(110.dp)
        ) {
            val img = entry.backdropUrl ?: entry.posterUrl
            if (!img.isNullOrBlank()) {
                AsyncImage(
                    model = ImageRequest.Builder(ctx).data(img).crossfade(false).build(),
                    contentDescription = entry.title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            }
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            0f to Color.Transparent,
                            0.6f to Color.Transparent,
                            1f to TvTokens.Bg.copy(alpha = 0.88f)
                        )
                    )
            )
            if (entry.season != null && entry.episode != null) {
                Surface(
                    color = Color(0xCC0A0B0F),
                    border = BorderStroke(1.dp, TvTokens.AccentSoft.copy(alpha = 0.25f)),
                    shape = RoundedCornerShape(6.dp),
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(6.dp)
                ) {
                    Text(
                        text = "T${entry.season}:E${entry.episode}",
                        style = MaterialTheme.typography.labelSmall,
                        color = TvTokens.AccentSoft,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                    )
                }
            }
            LinearProgressIndicator(
                progress = { progress },
                color = TvTokens.AccentBright,
                trackColor = Color(0x42FFFFFF),
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .height(3.5.dp)
            )
        }
        Text(
            text = entry.title,
            style = MaterialTheme.typography.titleSmall,
            color = TvTokens.TextPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun TvPosterShelf(
    title: String,
    items: List<MediaTitleSummary>,
    onOpenTitle: (String) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        ShelfTitle(title)
        LazyRow(
            contentPadding = PaddingValues(horizontal = 24.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            items(items, key = { it.imdbId ?: it.id }) { item ->
                TvPosterCard(
                    item = item,
                    onClick = { onOpenTitle(item.imdbId ?: item.id) },
                    modifier = Modifier.width(106.dp)
                )
            }
        }
    }
}

@Composable
private fun TvPosterCard(
    item: MediaTitleSummary,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val ctx = LocalContext.current
    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        TvFocusableCard(
            onClick = onClick,
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(2f / 3f)
        ) {
            val img = item.posterUrl ?: item.backdropUrl
            if (!img.isNullOrBlank()) {
                AsyncImage(
                    model = ImageRequest.Builder(ctx).data(img).crossfade(false).build(),
                    contentDescription = item.title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                Box(
                    modifier = Modifier.fillMaxSize().background(TvTokens.SurfaceElevated),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = item.title.take(2).uppercase(),
                        style = MaterialTheme.typography.titleLarge,
                        color = TvTokens.AccentSoft
                    )
                }
            }
            item.rating?.takeIf { it > 0.0 }?.let { rating ->
                Surface(
                    color = Color(0xCC0A0B0F),
                    shape = RoundedCornerShape(5.dp),
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(5.dp)
                ) {
                    Text(
                        text = String.format(Locale.US, "%.1f", rating),
                        style = MaterialTheme.typography.labelSmall,
                        color = TvTokens.Warning,
                        modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp)
                    )
                }
            }
        }
        Text(
            text = item.title,
            style = MaterialTheme.typography.bodySmall,
            color = TvTokens.TextPrimary,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun TvCatalogContent(
    heading: String,
    items: List<MediaTitleSummary>,
    selectedGenre: String?,
    isLoading: Boolean,
    onSelectGenre: (String?) -> Unit,
    onOpenTitle: (String) -> Unit
) {
    val genres = remember(items) {
        items.flatMap { it.genres }.distinct().sorted()
    }
    val filtered = remember(items, selectedGenre) {
        if (selectedGenre.isNullOrBlank()) items
        else items.filter { it.genres.any { g -> g.equals(selectedGenre, ignoreCase = true) } }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 24.dp, vertical = 18.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(
            verticalAlignment = Alignment.Bottom,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = heading,
                style = MaterialTheme.typography.headlineMedium,
                color = TvTokens.TextPrimary
            )
            Text(
                text = if (filtered.size == 1) "1 título" else "${filtered.size} títulos",
                style = MaterialTheme.typography.bodyMedium,
                color = TvTokens.TextMuted,
                modifier = Modifier.padding(bottom = 2.dp)
            )
        }
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            item {
                TvFocusableChip(
                    text = "Todos",
                    selected = selectedGenre == null,
                    onClick = { onSelectGenre(null) }
                )
            }
            items(genres) { genre ->
                TvFocusableChip(
                    text = genre,
                    selected = selectedGenre.equals(genre, ignoreCase = true),
                    onClick = { onSelectGenre(genre) }
                )
            }
        }

        if (isLoading && items.isEmpty()) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(color = TvTokens.AccentBright)
            }
        } else if (filtered.isEmpty()) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text(
                    text = "Nenhum título encontrado",
                    style = MaterialTheme.typography.bodyLarge,
                    color = TvTokens.TextMuted
                )
            }
        } else {
            LazyVerticalGrid(
                columns = GridCells.Fixed(5),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
                contentPadding = PaddingValues(bottom = 24.dp),
                modifier = Modifier.fillMaxSize()
            ) {
                items(filtered, key = { it.imdbId ?: it.id }) { item ->
                    TvPosterCard(
                        item = item,
                        onClick = { onOpenTitle(item.imdbId ?: item.id) }
                    )
                }
            }
        }
    }
}

@Composable
private fun TvSearchContent(
    state: TvUiState,
    onQueryChange: (String) -> Unit,
    onTypeFilterChange: (String?) -> Unit,
    onSubmit: () -> Unit,
    onOpenTitle: (String) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 24.dp, vertical = 18.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Text(
            text = "Buscar",
            style = MaterialTheme.typography.headlineMedium,
            color = TvTokens.TextPrimary
        )

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            OutlinedTextField(
                value = state.searchQuery,
                onValueChange = onQueryChange,
                placeholder = { Text("Digite para buscar filmes ou séries...", color = TvTokens.TextMuted) },
                leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null, tint = TvTokens.AccentSoft) },
                singleLine = true,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { onSubmit() }),
                colors = tvTextFieldColors(),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.weight(1f)
            )
            TvFocusableChip(
                text = "Todos",
                selected = state.searchTypeFilter == null,
                onClick = { onTypeFilterChange(null) }
            )
            TvFocusableChip(
                text = "Filmes",
                selected = state.searchTypeFilter == "movie",
                onClick = { onTypeFilterChange("movie") }
            )
            TvFocusableChip(
                text = "Séries",
                selected = state.searchTypeFilter == "series",
                onClick = { onTypeFilterChange("series") }
            )
        }

        if (state.isSearching) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(color = TvTokens.AccentBright)
            }
        } else if (state.searchResults.isEmpty()) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text(
                    text = if (state.searchQuery.isBlank()) {
                        "Use o teclado ou voz do controle para buscar"
                    } else {
                        "Nenhum resultado para \"${state.searchQuery}\""
                    },
                    style = MaterialTheme.typography.bodyLarge,
                    color = TvTokens.TextMuted
                )
            }
        } else {
            LazyVerticalGrid(
                columns = GridCells.Fixed(4),
                horizontalArrangement = Arrangement.spacedBy(14.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
                contentPadding = PaddingValues(bottom = 24.dp),
                modifier = Modifier.fillMaxSize()
            ) {
                items(state.searchResults, key = { it.imdbId ?: it.id }) { item ->
                    TvPosterCard(
                        item = item,
                        onClick = { onOpenTitle(item.imdbId ?: item.id) }
                    )
                }
            }
        }
    }
}

@Composable
private fun TvCastContent(
    state: TvUiState,
    wsStatus: TvWsStatus,
    onRefreshDevices: () -> Unit,
    onReconnectWs: () -> Unit,
    onSaveConfig: (serverUrl: String, newTokenInput: String, deviceId: String) -> Unit
) {
    var serverUrl by remember(state.config.serverUrl) { mutableStateOf(state.config.serverUrl) }
    var deviceId by remember(state.config.deviceId) { mutableStateOf(state.config.deviceId) }
    var newTokenInput by remember { mutableStateOf("") }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 24.dp, vertical = 18.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Text(
            text = "Cast & TV",
            style = MaterialTheme.typography.headlineMedium,
            color = TvTokens.TextPrimary
        )

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(IntrinsicSize.Max),
            horizontalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Left card: Status do Receptor
            Surface(
                color = TvTokens.Surface,
                shape = RoundedCornerShape(16.dp),
                border = BorderStroke(1.dp, TvTokens.BorderSubtle),
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
            ) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = "Status do Receptor",
                        style = MaterialTheme.typography.titleLarge,
                        color = TvTokens.TextPrimary
                    )
                    CastStatRow(label = "WebSocket") {
                        TvStatusPill(status = wsStatus)
                    }
                    HorizontalDivider(color = Color(0x14FFFFFF))
                    CastStatRow(label = "Device ID") {
                        Text(
                            text = state.config.deviceId,
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = TvTokens.TextPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    HorizontalDivider(color = Color(0x14FFFFFF))
                    CastStatRow(label = "Servidor") {
                        Text(
                            text = state.config.serverUrl,
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.SemiBold,
                            color = TvTokens.TextPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    HorizontalDivider(color = Color(0x14FFFFFF))
                    CastStatRow(label = "Engine de vídeo") {
                        Text(
                            text = "libmpv (MediaCodec)",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = TvTokens.AccentSoft
                        )
                    }
                    Text(
                        text = "Envie qualquer filme ou episódio pelo celular (TaskCart) ou Web (/media/) tocando no ícone Cast.",
                        style = MaterialTheme.typography.bodySmall,
                        color = TvTokens.TextSecondary
                    )
                    Spacer(modifier = Modifier.weight(1f))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        TvFocusableButton(
                            text = "Atualizar dispositivos",
                            icon = Icons.Filled.Refresh,
                            enabled = !state.isLoadingDevices,
                            onClick = onRefreshDevices,
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp)
                        )
                        TvFocusableButton(
                            text = "Reconectar WS",
                            ghost = true,
                            onClick = onReconnectWs,
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp)
                        )
                    }
                }
            }

            // Right card: Dispositivos conectados
            Surface(
                color = TvTokens.Surface,
                shape = RoundedCornerShape(16.dp),
                border = BorderStroke(1.dp, TvTokens.BorderSubtle),
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
            ) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = "Dispositivos conectados",
                        style = MaterialTheme.typography.titleLarge,
                        color = TvTokens.TextPrimary
                    )
                    when {
                        state.isLoadingDevices && state.devices.isEmpty() -> {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 24.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                CircularProgressIndicator(
                                    color = TvTokens.AccentBright,
                                    modifier = Modifier.size(26.dp)
                                )
                            }
                        }
                        state.devices.isEmpty() -> {
                            Text(
                                text = "Nenhum dispositivo conectado no momento.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = TvTokens.TextMuted,
                                modifier = Modifier.padding(vertical = 12.dp)
                            )
                        }
                        else -> {
                            state.devices.forEach { device ->
                                CastDeviceRow(device = device)
                            }
                        }
                    }
                }
            }
        }

        // Wide card below: Configuração do Servidor & Token
        Surface(
            color = TvTokens.Surface,
            shape = RoundedCornerShape(16.dp),
            border = BorderStroke(1.dp, TvTokens.BorderSubtle),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Configuração do Servidor & Token",
                        style = MaterialTheme.typography.titleLarge,
                        color = TvTokens.TextPrimary
                    )
                    val configured = state.config.tvToken.isNotBlank()
                    Surface(
                        color = if (configured) Color(0x2834D399) else Color(0x28F87171),
                        border = BorderStroke(1.dp, if (configured) TvTokens.Success else TvTokens.Error),
                        shape = RoundedCornerShape(999.dp)
                    ) {
                        Text(
                            text = "TV_TOKEN: ${tokenStatusLabel(state.config.tvToken)}",
                            style = MaterialTheme.typography.labelSmall,
                            color = if (configured) TvTokens.Success else TvTokens.Error,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                        )
                    }
                }

                val textColors = tvTextFieldColors()
                Row(
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    OutlinedTextField(
                        value = serverUrl,
                        onValueChange = { serverUrl = it },
                        label = { Text("Server URL") },
                        singleLine = true,
                        colors = textColors,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.weight(1.4f)
                    )
                    OutlinedTextField(
                        value = deviceId,
                        onValueChange = { deviceId = it },
                        label = { Text("Device ID") },
                        singleLine = true,
                        colors = textColors,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.weight(1f)
                    )
                }

                Row(
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    OutlinedTextField(
                        value = newTokenInput,
                        onValueChange = { newTokenInput = it },
                        label = { Text("Atualizar TV_TOKEN (deixe vazio para manter)") },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        colors = textColors,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.weight(1f)
                    )
                    TvFocusableButton(
                        text = "Salvar",
                        icon = Icons.Filled.Save,
                        primary = true,
                        onClick = {
                            onSaveConfig(serverUrl, newTokenInput, deviceId)
                            newTokenInput = ""
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun CastStatRow(
    label: String,
    value: @Composable () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = TvTokens.TextMuted
        )
        Spacer(modifier = Modifier.width(10.dp))
        value()
    }
}

@Composable
private fun TvStatusPill(status: TvWsStatus) {
    val bg = when (status) {
        TvWsStatus.CONNECTED -> Color(0x2834D399)
        TvWsStatus.CONNECTING -> Color(0x28FBBF24)
        TvWsStatus.OFFLINE -> Color(0x28F87171)
    }
    val fg = when (status) {
        TvWsStatus.CONNECTED -> TvTokens.Success
        TvWsStatus.CONNECTING -> TvTokens.Warning
        TvWsStatus.OFFLINE -> TvTokens.Error
    }
    Surface(
        color = bg,
        border = BorderStroke(1.dp, fg.copy(alpha = 0.65f)),
        shape = RoundedCornerShape(999.dp)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            TvWsStatusDot(status = status)
            Text(
                text = status.label,
                style = MaterialTheme.typography.labelSmall,
                color = fg,
                fontWeight = FontWeight.Bold
            )
        }
    }
}

@Composable
private fun CastDeviceRow(device: MediaDeviceInfo) {
    val roleLabel = when (device.role.lowercase(Locale.ROOT)) {
        "tv" -> "TV"
        "mobile" -> "Mobile"
        "web" -> "Web"
        else -> device.role.replaceFirstChar { it.uppercase() }
    }
    val activeTitle = device.playback?.title?.takeIf {
        it.isNotBlank() && !device.playback?.streamUrl.isNullOrBlank()
    } ?: "Em espera"

    Surface(
        color = TvTokens.SurfaceElevated,
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(1.dp, Color(0x14FFFFFF)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = device.deviceId,
                    style = MaterialTheme.typography.titleSmall,
                    color = TvTokens.TextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = activeTitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = TvTokens.TextMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Spacer(modifier = Modifier.width(8.dp))
            Surface(
                color = TvTokens.AccentGlow,
                border = BorderStroke(1.dp, TvTokens.AccentBright.copy(alpha = 0.4f)),
                shape = RoundedCornerShape(999.dp)
            ) {
                Text(
                    text = roleLabel,
                    style = MaterialTheme.typography.labelSmall,
                    color = TvTokens.AccentSoft,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp)
                )
            }
        }
    }
}

@Composable
private fun TvSettingsContent(
    state: TvUiState,
    onPreviewSubtitleScale: (Float) -> Unit,
    onSavePreferences: (
        preferredAudioLang: String,
        preferredSubtitleLang: String,
        subtitleScale: Float,
        autoPlayNext: Boolean
    ) -> Unit
) {
    var audioLang by remember(state.config.preferredAudioLang) { mutableStateOf(state.config.preferredAudioLang) }
    var subLang by remember(state.config.preferredSubtitleLang) { mutableStateOf(state.config.preferredSubtitleLang) }
    var subtitleScale by remember(state.config.subtitleScale) { mutableFloatStateOf(state.config.subtitleScale) }
    var autoPlayNext by remember(state.config.autoPlayNext) { mutableStateOf(state.config.autoPlayNext) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 24.dp, vertical = 18.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Text(
            text = "Ajustes",
            style = MaterialTheme.typography.headlineMedium,
            color = TvTokens.TextPrimary
        )

        SettingOptionCard(
            title = "Áudio Preferido",
            description = "Prioriza faixa de áudio ao iniciar filmes e séries"
        ) {
            listOf("original" to "Original", "pt-BR" to "PT-BR", "en" to "EN").forEach { (code, label) ->
                TvFocusableChip(
                    text = label,
                    selected = audioLang == code,
                    onClick = { audioLang = code }
                )
            }
        }

        SettingOptionCard(
            title = "Legenda Preferida",
            description = "Selecionada automaticamente ao iniciar a reprodução"
        ) {
            listOf("pt-BR" to "PT-BR", "en" to "EN", "off" to "Desligada").forEach { (code, label) ->
                TvFocusableChip(
                    text = label,
                    selected = subLang == code,
                    onClick = { subLang = code }
                )
            }
        }

        SettingOptionCard(
            title = "Tamanho da Legenda",
            description = "Ajusta a escala das legendas para a distância da TV"
        ) {
            listOf(
                TvConfig.SUBTITLE_SCALE_SMALL to "Pequena",
                TvConfig.SUBTITLE_SCALE_MEDIUM to "Média",
                TvConfig.SUBTITLE_SCALE_LARGE to "Grande"
            ).forEach { (scale, label) ->
                TvFocusableChip(
                    text = label,
                    selected = abs(subtitleScale - scale) < 0.05f,
                    onClick = {
                        subtitleScale = scale
                        onPreviewSubtitleScale(scale)
                    }
                )
            }
        }

        TvFocusableCard(
            onClick = { autoPlayNext = !autoPlayNext },
            focusedScale = 1.01f,
            shape = RoundedCornerShape(14.dp),
            containerColor = TvTokens.Surface,
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 18.dp, vertical = 14.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = "Auto-play próximo episódio",
                        style = MaterialTheme.typography.titleMedium,
                        color = TvTokens.TextPrimary
                    )
                    Text(
                        text = "Avança automaticamente ao finalizar um episódio",
                        style = MaterialTheme.typography.bodySmall,
                        color = TvTokens.TextMuted
                    )
                }
                Switch(
                    checked = autoPlayNext,
                    onCheckedChange = null,
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = TvTokens.OnAccent,
                        checkedTrackColor = TvTokens.Accent,
                        uncheckedThumbColor = TvTokens.TextSecondary,
                        uncheckedTrackColor = TvTokens.SurfaceElevated
                    )
                )
            }
        }

        Spacer(modifier = Modifier.height(2.dp))

        TvFocusableButton(
            text = "Salvar preferências",
            icon = Icons.Filled.Save,
            primary = true,
            onClick = {
                onSavePreferences(audioLang, subLang, subtitleScale, autoPlayNext)
            }
        )
    }
}

@Composable
private fun SettingOptionCard(
    title: String,
    description: String,
    chips: @Composable () -> Unit
) {
    Surface(
        color = TvTokens.Surface,
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.dp, TvTokens.BorderSubtle),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp, vertical = 14.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    color = TvTokens.TextPrimary
                )
                Text(
                    text = description,
                    style = MaterialTheme.typography.bodySmall,
                    color = TvTokens.TextMuted
                )
            }
            Spacer(modifier = Modifier.width(14.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                chips()
            }
        }
    }
}

@Composable
private fun tvTextFieldColors() = OutlinedTextFieldDefaults.colors(
    focusedBorderColor = TvTokens.AccentBright,
    unfocusedBorderColor = TvTokens.BorderSubtle,
    focusedTextColor = TvTokens.TextPrimary,
    unfocusedTextColor = TvTokens.TextPrimary,
    focusedLabelColor = TvTokens.AccentSoft,
    unfocusedLabelColor = TvTokens.TextMuted,
    cursorColor = TvTokens.AccentBright,
    focusedContainerColor = TvTokens.SurfaceElevated,
    unfocusedContainerColor = TvTokens.SurfaceElevated
)

@Composable
private fun TvDetailScreen(
    state: TvUiState,
    viewModel: TvViewModel
) {
    val detail = state.selectedTitle
    val ctx = LocalContext.current

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(TvTokens.Bg)
    ) {
        val backdrop = detail?.backdropUrl ?: detail?.posterUrl
        if (!backdrop.isNullOrBlank()) {
            AsyncImage(
                model = ImageRequest.Builder(ctx).data(backdrop).crossfade(false).build(),
                contentDescription = detail?.title,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        }
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.horizontalGradient(
                        0f to TvTokens.Bg.copy(alpha = 0.96f),
                        0.65f to TvTokens.Bg.copy(alpha = 0.85f),
                        1f to TvTokens.Bg.copy(alpha = 0.6f)
                    )
                )
        )

        if (state.isLoadingDetail && detail == null) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(color = TvTokens.AccentBright)
            }
        } else if (detail != null) {
            val isSeries = detail.type.equals("series", ignoreCase = true)
            val seasons = remember(detail.episodes) {
                detail.episodes.map { it.season }.distinct().sorted()
            }
            val episodesInSeason = remember(detail.episodes, state.selectedSeason) {
                detail.episodes.filter { it.season == state.selectedSeason }.sortedBy { it.episode }
            }
            val imdbId = detail.imdbId ?: detail.id
            val resumeEntry = state.continueWatching.firstOrNull {
                it.titleId == imdbId &&
                    (!isSeries || (it.season == state.selectedEpisode?.season && it.episode == state.selectedEpisode?.episode))
            }
            val playLabel = if ((resumeEntry?.positionMs ?: 0L) > 15_000L) {
                "Continuar (${formatTvTime(resumeEntry!!.positionMs)})"
            } else {
                "Assistir"
            }

            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(horizontal = 32.dp, vertical = 22.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                item {
                    TvFocusableButton(
                        text = "Voltar",
                        icon = Icons.AutoMirrored.Filled.ArrowBack,
                        ghost = true,
                        onClick = viewModel::navigateBackFromDetail,
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                    )
                }

                item {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(22.dp),
                        verticalAlignment = Alignment.Top
                    ) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = TvTokens.Surface,
                            border = BorderStroke(1.dp, TvTokens.BorderSubtle),
                            modifier = Modifier.width(136.dp).aspectRatio(2f / 3f)
                        ) {
                            val poster = detail.posterUrl ?: detail.backdropUrl
                            if (!poster.isNullOrBlank()) {
                                AsyncImage(
                                    model = ImageRequest.Builder(ctx).data(poster).crossfade(false).build(),
                                    contentDescription = detail.title,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize()
                                )
                            }
                        }

                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = detail.title,
                                style = MaterialTheme.typography.displaySmall,
                                color = TvTokens.TextPrimary,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                detail.year?.let {
                                    Text(it.toString(), style = MaterialTheme.typography.labelLarge, color = TvTokens.TextSecondary)
                                }
                                detail.rating?.takeIf { it > 0.0 }?.let { r ->
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                                        Icon(Icons.Filled.Star, contentDescription = null, tint = TvTokens.Warning, modifier = Modifier.size(14.dp))
                                        Text(
                                            String.format(Locale.US, "%.1f", r),
                                            style = MaterialTheme.typography.labelLarge,
                                            color = TvTokens.Warning
                                        )
                                    }
                                }
                                detail.runtimeMinutes?.let { min ->
                                    Text("${min} min", style = MaterialTheme.typography.labelLarge, color = TvTokens.TextSecondary)
                                }
                                if (detail.genres.isNotEmpty()) {
                                    Text(
                                        detail.genres.take(3).joinToString(" · "),
                                        style = MaterialTheme.typography.labelMedium,
                                        color = TvTokens.TextMuted
                                    )
                                }
                            }
                            if (!detail.overview.isNullOrBlank()) {
                                Text(
                                    text = detail.overview.orEmpty(),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = TvTokens.TextSecondary,
                                    maxLines = 4,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Spacer(modifier = Modifier.height(6.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                TvFocusableButton(
                                    text = if (state.isLoadingStreams && !state.showSourcesDialog) "Carregando..." else playLabel,
                                    icon = Icons.Filled.PlayArrow,
                                    primary = true,
                                    enabled = !state.isLoadingStreams,
                                    onClick = { viewModel.playFromDetail() }
                                )
                                TvFocusableButton(
                                    text = "Fontes",
                                    icon = Icons.Filled.Source,
                                    onClick = viewModel::openSourcesPicker
                                )
                            }
                        }
                    }
                }

                if (isSeries && seasons.isNotEmpty()) {
                    item {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(
                                text = "Temporadas",
                                style = MaterialTheme.typography.titleMedium,
                                color = TvTokens.TextPrimary
                            )
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                items(seasons) { season ->
                                    TvFocusableChip(
                                        text = "T$season",
                                        selected = season == state.selectedSeason,
                                        onClick = { viewModel.selectSeason(season) }
                                    )
                                }
                            }
                        }
                    }
                }

                if (isSeries && episodesInSeason.isNotEmpty()) {
                    item {
                        Text(
                            text = "Episódios · Temporada ${state.selectedSeason}",
                            style = MaterialTheme.typography.titleMedium,
                            color = TvTokens.TextPrimary
                        )
                    }
                    items(episodesInSeason, key = { it.id }) { ep ->
                        TvEpisodeRow(
                            episode = ep,
                            onPlay = { viewModel.playFromDetail(episodeOverride = ep) }
                        )
                    }
                }
            }
        }

        if (state.showSourcesDialog) {
            TvSourcesOverlayDialog(
                streams = state.streams,
                isLoading = state.isLoadingStreams,
                onSelect = { stream -> viewModel.playFromDetail(chosenStream = stream) },
                onClose = viewModel::closeSourcesPicker
            )
        }
    }
}

@Composable
private fun TvEpisodeRow(
    episode: MediaEpisode,
    onPlay: () -> Unit
) {
    val ctx = LocalContext.current
    TvFocusableCard(
        onClick = onPlay,
        focusedScale = 1.02f,
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(10.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .width(124.dp)
                    .height(70.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(TvTokens.SurfaceElevated),
                contentAlignment = Alignment.Center
            ) {
                if (!episode.thumbnailUrl.isNullOrBlank()) {
                    AsyncImage(
                        model = ImageRequest.Builder(ctx).data(episode.thumbnailUrl).crossfade(false).build(),
                        contentDescription = episode.title,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                }
                Surface(color = Color(0xCC0A0B0F), shape = CircleShape) {
                    Icon(
                        imageVector = Icons.Filled.PlayArrow,
                        contentDescription = null,
                        tint = TvTokens.AccentSoft,
                        modifier = Modifier.padding(4.dp).size(18.dp)
                    )
                }
            }
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                Text(
                    text = "E${episode.episode} · ${episode.title}",
                    style = MaterialTheme.typography.titleSmall,
                    color = TvTokens.TextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (!episode.overview.isNullOrBlank()) {
                    Text(
                        text = episode.overview.orEmpty(),
                        style = MaterialTheme.typography.bodySmall,
                        color = TvTokens.TextMuted,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            episode.runtimeMinutes?.let { min ->
                Text(
                    text = "${min}m",
                    style = MaterialTheme.typography.labelSmall,
                    color = TvTokens.TextMuted
                )
            }
        }
    }
}

@Composable
private fun TvSourcesOverlayDialog(
    streams: List<MediaStream>,
    isLoading: Boolean,
    onSelect: (MediaStream) -> Unit,
    onClose: () -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xB8050609))
            .clickable(onClick = onClose),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            color = TvTokens.Surface,
            shape = RoundedCornerShape(16.dp),
            border = BorderStroke(1.dp, TvTokens.BorderStrong),
            modifier = Modifier
                .fillMaxWidth(0.76f)
                .fillMaxHeight(0.8f)
                .clickable(enabled = false) {}
        ) {
            Column(
                modifier = Modifier.padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Fontes Disponíveis (RD+)",
                        style = MaterialTheme.typography.headlineSmall,
                        color = TvTokens.TextPrimary
                    )
                    TvFocusableButton(
                        text = "Fechar",
                        icon = Icons.Filled.Close,
                        ghost = true,
                        onClick = onClose,
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)
                    )
                }
                if (isLoading) {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(color = TvTokens.AccentBright)
                    }
                } else if (streams.isEmpty()) {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Text(
                            text = "Nenhuma fonte encontrada para este título.",
                            style = MaterialTheme.typography.bodyLarge,
                            color = TvTokens.TextMuted
                        )
                    }
                } else {
                    LazyColumn(
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxSize()
                    ) {
                        items(streams, key = { it.id }) { stream ->
                            TvStreamOptionRow(stream = stream, onClick = { onSelect(stream) })
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun TvStreamOptionRow(
    stream: MediaStream,
    onClick: () -> Unit
) {
    TvFocusableCard(
        onClick = onClick,
        focusedScale = 1.02f,
        containerColor = TvTokens.SurfaceElevated,
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = stream.title.ifBlank { stream.name.orEmpty() },
                    style = MaterialTheme.typography.bodyMedium,
                    color = TvTokens.TextPrimary,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                val meta = listOfNotNull(
                    stream.quality,
                    stream.size,
                    stream.seeders?.takeIf { it > 0 }?.let { "$it seeds" },
                    stream.source
                ).joinToString(" · ")
                if (meta.isNotBlank()) {
                    Text(
                        text = meta,
                        style = MaterialTheme.typography.bodySmall,
                        color = TvTokens.TextMuted,
                        maxLines = 1
                    )
                }
            }
            if (stream.cached == true || !stream.url.isNullOrBlank()) {
                Spacer(modifier = Modifier.width(8.dp))
                Surface(color = TvTokens.AccentGlow, shape = RoundedCornerShape(6.dp)) {
                    Text(
                        text = "RD+",
                        style = MaterialTheme.typography.labelSmall,
                        color = TvTokens.AccentSoft,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                    )
                }
            }
        }
    }
}
