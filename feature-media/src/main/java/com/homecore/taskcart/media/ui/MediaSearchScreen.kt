package com.homecore.taskcart.media.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.homecore.taskcart.media.data.MediaTitleSummary

@Composable
fun MediaSearchScreen(
    state: MediaUiState,
    onQueryChange: (String) -> Unit,
    onClearSearch: () -> Unit,
    onSelectTypeFilter: (String?) -> Unit,
    onSearch: () -> Unit,
    onOpenTitle: (String) -> Unit
) {
    val focusRequester = remember { FocusRequester() }
    val keyboardController = LocalSoftwareKeyboardController.current
    val listState = rememberLazyListState()

    LaunchedEffect(Unit) {
        if (state.searchQuery.isBlank()) {
            focusRequester.requestFocus()
            keyboardController?.show()
        }
    }

    LaunchedEffect(listState.isScrollInProgress) {
        if (listState.isScrollInProgress) {
            keyboardController?.hide()
        }
    }

    val filterCategories = remember {
        listOf("all" to "Todos", "movie" to "Filmes", "series" to "Séries")
    }
    val activeFilterId = state.searchTypeFilter ?: "all"
    val hasQuery = state.searchQuery.trim().isNotEmpty()

    LazyColumn(
        state = listState,
        modifier = Modifier
            .fillMaxSize()
            .background(MediaTokens.BgObsidian)
            .statusBarsPadding(),
        contentPadding = PaddingValues(top = 12.dp, bottom = 110.dp)
    ) {
        item(key = "header") {
            Text(
                text = "Buscar",
                style = MaterialTheme.typography.headlineMedium,
                color = Color.White,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)
            )
            OutlinedTextField(
                value = state.searchQuery,
                onValueChange = onQueryChange,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 6.dp)
                    .focusRequester(focusRequester),
                placeholder = { Text("Filmes, séries, animes...", color = MediaTokens.TextMuted) },
                leadingIcon = {
                    Icon(Icons.Default.Search, contentDescription = null, tint = MediaTokens.TextMuted)
                },
                trailingIcon = {
                    if (state.searchQuery.isNotBlank()) {
                        IconButton(onClick = onClearSearch) {
                            Icon(Icons.Default.Close, contentDescription = "Limpar", tint = MediaTokens.TextMuted)
                        }
                    }
                },
                singleLine = true,
                shape = CircleShape,
                colors = OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = MediaTokens.SurfaceHigh,
                    unfocusedContainerColor = MediaTokens.SurfaceCard,
                    focusedBorderColor = MediaTokens.AccentIndigoBright,
                    unfocusedBorderColor = MediaTokens.BorderSubtle,
                    focusedTextColor = Color.White,
                    unfocusedTextColor = Color.White
                ),
                keyboardOptions = KeyboardOptions(
                    capitalization = KeyboardCapitalization.Sentences,
                    imeAction = ImeAction.Search
                ),
                keyboardActions = KeyboardActions(onSearch = {
                    keyboardController?.hide()
                    onSearch()
                })
            )
            MediaCategoryChipRow(
                categories = filterCategories,
                selectedId = activeFilterId,
                onSelect = { id -> onSelectTypeFilter(if (id == "all") null else id) },
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp)
            )
        }

        if (!hasQuery) {
            if (state.recentSearches.isNotEmpty()) {
                item(key = "recent_header") {
                    SectionHeader(title = "Buscas recentes")
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 16.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(state.recentSearches, key = { "rec-$it" }) { q ->
                            Surface(
                                color = MediaTokens.SurfaceCard,
                                shape = CircleShape,
                                border = BorderStroke(1.dp, MediaTokens.BorderSubtle),
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .clickable {
                                        onQueryChange(q)
                                        onSearch()
                                    }
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Icon(
                                        Icons.Default.History,
                                        contentDescription = null,
                                        tint = MediaTokens.TextMuted,
                                        modifier = Modifier.size(15.dp)
                                    )
                                    Text(q, style = MaterialTheme.typography.labelMedium, color = MediaTokens.TextPrimary)
                                }
                            }
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                }
            }

            item(key = "discover_header") {
                SectionHeader(title = "Sugestões para explorar")
            }
            val discoverPool = when (state.searchTypeFilter) {
                "movie" -> state.moviesCatalog.ifEmpty { state.catalog.filter { it.type.equals("movie", true) } }
                "series" -> state.seriesCatalog.ifEmpty { state.catalog.filter { it.type.equals("series", true) } }
                else -> state.catalog
            }
            val rows = discoverPool.chunked(3)
            items(rows.size, key = { idx -> "disc-$idx-${rows[idx].firstOrNull()?.id.orEmpty()}" }) { idx ->
                PosterGridRow(rowItems = rows[idx], onOpenTitle = onOpenTitle)
            }
        } else if (state.isLoading && state.searchResults.isEmpty()) {
            item(key = "shimmer") {
                Spacer(Modifier.height(8.dp))
                ShimmerSearchSkeleton()
            }
        } else if (state.searchResults.isEmpty()) {
            item(key = "empty") {
                Text(
                    text = "Nenhum resultado para \"${state.searchQuery.trim()}\".",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MediaTokens.TextMuted,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 28.dp)
                )
            }
        } else {
            item(key = "count") {
                Text(
                    text = "${state.searchResults.size} resultado(s)",
                    style = MaterialTheme.typography.labelSmall,
                    color = MediaTokens.TextMuted,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)
                )
            }
            items(state.searchResults, key = { "sr-${it.id}" }) { item ->
                SearchResultCard(
                    item = item,
                    onClick = { onOpenTitle(item.id) }
                )
            }
        }
    }
}

@Composable
private fun SearchResultCard(
    item: MediaTitleSummary,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 5.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(MediaTokens.SurfaceLow)
            .border(1.dp, MediaTokens.BorderSubtle, RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .padding(10.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .width(74.dp)
                .aspectRatio(2f / 3f)
                .clip(RoundedCornerShape(9.dp))
                .background(Brush.linearGradient(listOf(Color(0xFF1B1E2E), Color(0xFF11131A))))
        ) {
            AsyncImage(
                model = item.posterUrl,
                contentDescription = item.title,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        }
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
                text = item.title,
                style = MaterialTheme.typography.titleMedium,
                color = Color.White,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                MetaBadgePill(
                    text = if (item.type.equals("series", ignoreCase = true)) "Série" else "Filme",
                    containerColor = MediaTokens.AccentSoft,
                    borderColor = Color(0x556366F1),
                    textColor = MediaTokens.AccentTint
                )
                item.year?.let {
                    Text(it.toString(), style = MaterialTheme.typography.bodySmall, color = MediaTokens.TextMuted)
                }
                if (item.rating != null && item.rating > 0.0) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                        Icon(Icons.Default.Star, contentDescription = null, tint = MediaTokens.Warning, modifier = Modifier.size(12.dp))
                        Text("%.1f".format(item.rating), fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold, color = MediaTokens.Warning)
                    }
                }
            }
            item.overview?.takeIf { it.isNotBlank() }?.let { ov ->
                Text(
                    text = ov,
                    style = MaterialTheme.typography.bodySmall,
                    color = MediaTokens.TextMuted,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}
