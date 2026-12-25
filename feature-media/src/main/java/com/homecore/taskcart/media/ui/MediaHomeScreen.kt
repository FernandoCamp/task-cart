package com.homecore.taskcart.media.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.material.icons.filled.Cast
import androidx.compose.material.icons.filled.CastConnected
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.homecore.taskcart.media.data.MediaTitleSummary
import com.homecore.taskcart.media.data.WatchHistoryEntry

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MediaHomeScreen(
    state: MediaUiState,
    onRefresh: () -> Unit,
    onSelectCategory: (String) -> Unit,
    onSearchClick: () -> Unit,
    onCastClick: () -> Unit,
    onOpenHistory: (WatchHistoryEntry) -> Unit,
    onRemoveHistory: (WatchHistoryEntry) -> Unit,
    onOpenTitleDetail: (String, Int?, Int?) -> Unit,
    onQuickPlayTitle: (String) -> Unit,
    onSyncRecommendations: () -> Unit = {}
) {
    var pendingRemoveEntry by remember { mutableStateOf<WatchHistoryEntry?>(null) }
    val listState = rememberLazyListState()
    var lastCategory by remember { mutableStateOf(state.selectedHomeCategory) }
    LaunchedEffect(state.selectedHomeCategory) {
        if (state.selectedHomeCategory != lastCategory) {
            lastCategory = state.selectedHomeCategory
            listState.scrollToItem(0)
        }
    }
    val isScrolled by remember {
        derivedStateOf { listState.firstVisibleItemIndex > 0 || listState.firstVisibleItemScrollOffset > 60 }
    }
    val topBarBg by animateColorAsState(
        targetValue = if (isScrolled) Color(0xE80A0B0F) else Color.Transparent,
        animationSpec = tween(MediaTokens.ANIM_MS),
        label = "home_topbar_bg"
    )

    val categories = remember(state.catalog) {
        val genreCounts = linkedMapOf<String, Int>()
        state.catalog.forEach { title ->
            title.genres.forEach { g ->
                val clean = g.trim()
                if (clean.isNotEmpty()) {
                    genreCounts[clean] = (genreCounts[clean] ?: 0) + 1
                }
            }
        }
        val topGenres = genreCounts.entries
            .sortedByDescending { it.value }
            .take(8)
            .map { "genre:${it.key}" to it.key }
        listOf("all" to "Tudo", "movie" to "Filmes", "series" to "Séries") + topGenres
    }

    val dedupedContinue = remember(state.continueWatching) {
        state.continueWatching.distinctBy { it.titleId.ifBlank { it.title } }
    }
    val dedupedWatched = remember(state.watchedHistory) {
        state.watchedHistory.distinctBy { it.titleId.ifBlank { it.title } }
    }
    val heroHistory = dedupedContinue.firstOrNull()
    val heroCatalog = state.catalog.firstOrNull()

    val isAll = state.selectedHomeCategory == "all"
    val filteredItems = remember(state.selectedHomeCategory, state.catalog, state.moviesCatalog, state.seriesCatalog) {
        when {
            state.selectedHomeCategory == "movie" ->
                state.moviesCatalog.ifEmpty { state.catalog.filter { it.type.equals("movie", ignoreCase = true) } }
            state.selectedHomeCategory == "series" ->
                state.seriesCatalog.ifEmpty { state.catalog.filter { it.type.equals("series", ignoreCase = true) } }
            state.selectedHomeCategory.startsWith("genre:") -> {
                val g = state.selectedHomeCategory.removePrefix("genre:")
                state.catalog.filter { it.genres.any { itemGenre -> itemGenre.equals(g, ignoreCase = true) } }
            }
            else -> state.catalog
        }
    }

    Box(modifier = Modifier.fillMaxSize().background(MediaTokens.BgObsidian)) {
        PullToRefreshBox(
            isRefreshing = state.isRefreshing,
            onRefresh = onRefresh,
            modifier = Modifier.fillMaxSize()
        ) {
            if (state.isLoading && state.catalog.isEmpty() && dedupedContinue.isEmpty()) {
                ShimmerHomeSkeleton()
            } else {
                LazyColumn(
                    state = listState,
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(bottom = 110.dp)
                ) {
                    // Hero Spotlight (only on "all" overview)
                    if (isAll) {
                        item(key = "hero") {
                            val heroParallax: () -> Float = {
                                if (listState.firstVisibleItemIndex == 0) {
                                    (listState.firstVisibleItemScrollOffset * 0.28f).coerceIn(0f, 180f)
                                } else {
                                    0f
                                }
                            }
                            if (heroHistory != null) {
                                val pct = if (heroHistory.durationMs > 0L) {
                                    (heroHistory.positionMs.toFloat() / heroHistory.durationMs.toFloat()).coerceIn(0f, 1f)
                                } else null
                                val seLabel = if (heroHistory.season != null && heroHistory.episode != null) {
                                    "T${heroHistory.season}E${heroHistory.episode}"
                                } else null
                                HeroSpotlightCard(
                                    badge = "CONTINUAR ASSISTINDO",
                                    title = heroHistory.title,
                                    imageUrl = heroHistory.backdropUrl ?: heroHistory.posterUrl,
                                    hasLandscapeBackdrop = !heroHistory.backdropUrl.isNullOrBlank(),
                                    year = null,
                                    mediaType = heroHistory.type,
                                    rating = null,
                                    seasonEpisodeLabel = seLabel,
                                    progressFraction = pct,
                                    overview = heroHistory.episodeTitle?.takeIf { it.isNotBlank() }
                                        ?: "Retome exatamente de onde você parou.",
                                    onPlayClick = { onOpenHistory(heroHistory) },
                                    onDetailClick = {
                                        onOpenTitleDetail(heroHistory.titleId, heroHistory.season, heroHistory.episode)
                                    },
                                    backdropParallaxPx = heroParallax
                                )
                            } else if (heroCatalog != null) {
                                HeroSpotlightCard(
                                    badge = if (heroCatalog.type.equals("series", ignoreCase = true)) "SÉRIE EM DESTAQUE" else "FILME EM DESTAQUE",
                                    title = heroCatalog.title,
                                    imageUrl = heroCatalog.backdropUrl ?: heroCatalog.posterUrl,
                                    hasLandscapeBackdrop = !heroCatalog.backdropUrl.isNullOrBlank(),
                                    year = heroCatalog.year,
                                    mediaType = heroCatalog.type,
                                    rating = heroCatalog.rating,
                                    seasonEpisodeLabel = null,
                                    progressFraction = null,
                                    overview = heroCatalog.overview,
                                    onPlayClick = { onQuickPlayTitle(heroCatalog.id) },
                                    onDetailClick = { onOpenTitleDetail(heroCatalog.id, null, null) },
                                    backdropParallaxPx = heroParallax
                                )
                            } else {
                                Spacer(Modifier.statusBarsPadding().height(64.dp))
                            }
                        }
                    } else {
                        item(key = "top_spacer") {
                            Spacer(Modifier.statusBarsPadding().height(62.dp))
                        }
                    }

                    // YouTube Category Chips Row
                    item(key = "chips") {
                        MediaCategoryChipRow(
                            categories = categories,
                            selectedId = state.selectedHomeCategory,
                            onSelect = onSelectCategory
                        )
                    }

                    // Continue Watching Shelf
                    if (isAll && dedupedContinue.isNotEmpty()) {
                        item(key = "continue") {
                            SectionHeader(title = "Continuar assistindo")
                            LazyRow(
                                contentPadding = PaddingValues(horizontal = 16.dp),
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                items(dedupedContinue, key = { "cw-${it.id.ifBlank { it.titleId }}" }) { entry ->
                                    Box(modifier = Modifier.animateItem()) {
                                        ContinueWatchingCard(
                                            entry = entry,
                                            onPlayClick = { onOpenHistory(entry) },
                                            onDetailClick = { onOpenTitleDetail(entry.titleId, entry.season, entry.episode) },
                                            onRemoveClick = { pendingRemoveEntry = entry }
                                        )
                                    }
                                }
                            }
                            Spacer(Modifier.height(14.dp))
                        }
                    }

                    // Watched ("Assistidos") Shelf
                    if (isAll && dedupedWatched.isNotEmpty()) {
                        item(key = "watched") {
                            SectionHeader(title = "Assistidos")
                            LazyRow(
                                contentPadding = PaddingValues(horizontal = 16.dp),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                items(dedupedWatched, key = { "wt-${it.id.ifBlank { it.titleId }}" }) { entry ->
                                    val userStars = state.userRatings[entry.titleId] ?: entry.userRating
                                    Box(modifier = Modifier.animateItem()) {
                                        PosterCard(
                                            item = MediaTitleSummary(
                                                id = entry.titleId,
                                                imdbId = entry.titleId,
                                                type = entry.type,
                                                title = entry.title,
                                                posterUrl = entry.posterUrl,
                                                backdropUrl = entry.backdropUrl,
                                                rating = userStars?.toDouble()
                                            ),
                                            onClick = { onOpenTitleDetail(entry.titleId, entry.season, entry.episode) },
                                            modifier = Modifier.width(122.dp)
                                        )
                                    }
                                }
                            }
                            Spacer(Modifier.height(14.dp))
                        }
                    }

                    // Personalized Recommendation Shelves (based on 1..5 star ratings)
                    if (isAll && state.recommendations.isNotEmpty()) {
                        items(state.recommendations, key = { "rec-${it.id}" }) { shelf ->
                            SectionHeader(
                                title = shelf.title,
                                actionLabel = if (shelf.id == "for_you") {
                                    if (state.isSyncingRecommendations) "Atualizando..." else "Atualizar"
                                } else null,
                                onActionClick = if (shelf.id == "for_you") onSyncRecommendations else null
                            )
                            shelf.subtitle?.takeIf { it.isNotBlank() }?.let { sub ->
                                Text(
                                    text = sub,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MediaTokens.TextMuted,
                                    modifier = Modifier.padding(horizontal = 16.dp).padding(bottom = 8.dp)
                                )
                            }
                            HorizontalPosterShelf(
                                items = shelf.items.take(15),
                                onOpenTitle = { id -> onOpenTitleDetail(id, null, null) }
                            )
                            Spacer(Modifier.height(14.dp))
                        }
                    }

                    // Movies Horizontal Shelf (only on "all")
                    if (isAll && state.moviesCatalog.isNotEmpty()) {
                        item(key = "movies_shelf") {
                            SectionHeader(
                                title = "Filmes em alta",
                                actionLabel = "Ver todos",
                                onActionClick = { onSelectCategory("movie") }
                            )
                            HorizontalPosterShelf(
                                items = state.moviesCatalog.take(15),
                                onOpenTitle = { id -> onOpenTitleDetail(id, null, null) }
                            )
                            Spacer(Modifier.height(14.dp))
                        }
                    }

                    // Series Horizontal Shelf (only on "all")
                    if (isAll && state.seriesCatalog.isNotEmpty()) {
                        item(key = "series_shelf") {
                            SectionHeader(
                                title = "Séries em alta",
                                actionLabel = "Ver todas",
                                onActionClick = { onSelectCategory("series") }
                            )
                            HorizontalPosterShelf(
                                items = state.seriesCatalog.take(15),
                                onOpenTitle = { id -> onOpenTitleDetail(id, null, null) }
                            )
                            Spacer(Modifier.height(14.dp))
                        }
                    }

                    // Catalog / Filtered Grid Header
                    item(key = "grid_header") {
                        val heading = when {
                            state.selectedHomeCategory == "movie" -> "Filmes em alta"
                            state.selectedHomeCategory == "series" -> "Séries em alta"
                            state.selectedHomeCategory.startsWith("genre:") -> state.selectedHomeCategory.removePrefix("genre:")
                            else -> "Explorar catálogo"
                        }
                        SectionHeader(title = heading)
                    }

                    if (filteredItems.isEmpty() && !state.isLoading) {
                        item(key = "empty") {
                            Text(
                                text = "Nenhum título encontrado nesta categoria.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MediaTokens.TextMuted,
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 18.dp)
                            )
                        }
                    } else {
                        val rows = filteredItems.chunked(3)
                        items(rows.size, key = { idx -> "row-$idx-${rows[idx].firstOrNull()?.id.orEmpty()}" }) { idx ->
                            PosterGridRow(
                                rowItems = rows[idx],
                                onOpenTitle = { id -> onOpenTitleDetail(id, null, null) }
                            )
                        }
                    }
                }
            }
        }

        // Translucent Top Overlay Bar (fades to frosted obsidian on scroll)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(
                    if (isScrolled) Brush.verticalGradient(listOf(topBarBg, topBarBg))
                    else Brush.verticalGradient(listOf(Color(0xC80A0B0F), Color.Transparent))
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
                        .size(30.dp)
                        .clip(RoundedCornerShape(9.dp))
                        .background(Brush.linearGradient(listOf(MediaTokens.AccentIndigo, MediaTokens.AccentIndigoBright))),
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
                if (state.isCastRemoteMode) {
                    Surface(
                        color = MediaTokens.AccentSoft,
                        shape = CircleShape,
                        border = BorderStroke(1.dp, MediaTokens.AccentIndigoBright),
                        modifier = Modifier
                            .clip(CircleShape)
                            .clickable(onClick = onCastClick)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(7.dp)
                                    .clip(CircleShape)
                                    .background(if (state.tvOnline || state.wsConnected) MediaTokens.Success else MediaTokens.TextMuted)
                            )
                            Icon(
                                imageVector = Icons.Default.CastConnected,
                                contentDescription = "TV conectada",
                                tint = MediaTokens.AccentIndigoBright,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = "TV",
                                color = MediaTokens.AccentTint,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                } else {
                    Box {
                        IconButton(onClick = onCastClick) {
                            Icon(
                                imageVector = Icons.Default.Cast,
                                contentDescription = "TV",
                                tint = Color.White
                            )
                        }
                        Box(
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .padding(top = 10.dp, end = 10.dp)
                                .size(8.dp)
                                .clip(CircleShape)
                                .background(if (state.tvOnline) MediaTokens.Success else if (state.wsConnected) MediaTokens.AccentIndigoBright else MediaTokens.TextMuted)
                                .border(1.5.dp, MediaTokens.BgObsidian, CircleShape)
                        )
                    }
                }
            }
        }
    }

    pendingRemoveEntry?.let { target ->
        AlertDialog(
            onDismissRequest = { pendingRemoveEntry = null },
            containerColor = MediaTokens.SurfaceLow,
            titleContentColor = Color.White,
            textContentColor = MediaTokens.TextSecondary,
            title = { Text("Remover do histórico?") },
            text = { Text("Remover \"${target.title}\" do Continuar assistindo e do histórico de reprodução?") },
            dismissButton = {
                TextButton(onClick = { pendingRemoveEntry = null }) {
                    Text("Cancelar", color = MediaTokens.TextMuted)
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        pendingRemoveEntry = null
                        onRemoveHistory(target)
                    }
                ) {
                    Text("Remover", color = Color(0xFFF87171), fontWeight = FontWeight.SemiBold)
                }
            }
        )
    }
}

@Composable
private fun HorizontalPosterShelf(
    items: List<MediaTitleSummary>,
    onOpenTitle: (String) -> Unit
) {
    LazyRow(
        contentPadding = PaddingValues(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        items(items, key = { it.id }) { item ->
            Box(modifier = Modifier.animateItem()) {
                PosterCard(
                    item = item,
                    onClick = { onOpenTitle(item.id) },
                    modifier = Modifier.width(122.dp)
                )
            }
        }
    }
}

@Composable
fun PosterGridRow(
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
                PosterCard(
                    item = item,
                    onClick = { onOpenTitle(item.id) },
                    modifier = Modifier.weight(1f)
                )
            } else {
                Spacer(Modifier.weight(1f))
            }
        }
    }
}
