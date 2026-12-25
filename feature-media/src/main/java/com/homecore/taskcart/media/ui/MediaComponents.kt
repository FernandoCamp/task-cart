package com.homecore.taskcart.media.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.homecore.taskcart.media.data.MediaEpisode
import com.homecore.taskcart.media.data.MediaStream
import com.homecore.taskcart.media.data.MediaTitleSummary
import com.homecore.taskcart.media.data.WatchHistoryEntry
import kotlin.math.roundToInt

@Composable
fun MediaBottomBar(
    current: MediaScreen,
    onHome: () -> Unit,
    onSearch: () -> Unit,
    onSettings: () -> Unit,
    modifier: Modifier = Modifier,
    activeDownloadCount: Int = 0,
    onDownloads: () -> Unit = {}
) {
    Surface(
        color = Color(0xF20A0B0F),
        tonalElevation = 0.dp,
        modifier = modifier.fillMaxWidth()
    ) {
        Column {
            HorizontalDivider(color = MediaTokens.BorderSubtle, thickness = 1.dp)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 8.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically
            ) {
                MediaBottomNavItem(
                    label = "Início",
                    selectedIcon = Icons.Filled.Home,
                    unselectedIcon = Icons.Outlined.Home,
                    isSelected = current == MediaScreen.HOME || current == MediaScreen.DETAIL || current == MediaScreen.STREAMS,
                    onClick = onHome,
                    modifier = Modifier.weight(1f)
                )
                MediaBottomNavItem(
                    label = "Buscar",
                    selectedIcon = Icons.Filled.Search,
                    unselectedIcon = Icons.Outlined.Search,
                    isSelected = current == MediaScreen.SEARCH,
                    onClick = onSearch,
                    modifier = Modifier.weight(1f)
                )
                MediaBottomNavItem(
                    label = if (activeDownloadCount > 0) "Baix. ($activeDownloadCount)" else "Baixados",
                    selectedIcon = Icons.Filled.Download,
                    unselectedIcon = Icons.Outlined.Download,
                    isSelected = current == MediaScreen.DOWNLOADS,
                    onClick = onDownloads,
                    modifier = Modifier.weight(1f)
                )
                MediaBottomNavItem(
                    label = "Config",
                    selectedIcon = Icons.Filled.Settings,
                    unselectedIcon = Icons.Outlined.Settings,
                    isSelected = current == MediaScreen.SETTINGS,
                    onClick = onSettings,
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}

@Composable
private fun MediaBottomNavItem(
    label: String,
    selectedIcon: ImageVector,
    unselectedIcon: ImageVector,
    isSelected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val pillColor by animateColorAsState(
        targetValue = if (isSelected) MediaTokens.AccentSoft else Color.Transparent,
        animationSpec = tween(durationMillis = 150),
        label = "media_bnav_pill"
    )
    val pillWidth by animateDpAsState(
        targetValue = if (isSelected) 56.dp else 0.dp,
        animationSpec = MediaMotion.SpringDpSnappy,
        label = "media_bnav_pill_w"
    )
    val iconScale by animateFloatAsState(
        targetValue = if (isSelected) 1.1f else 1f,
        animationSpec = MediaMotion.SpringSnappy,
        label = "media_bnav_icon_scale"
    )
    val iconTint by animateColorAsState(
        targetValue = if (isSelected) MediaTokens.AccentTint else MediaTokens.TextMuted,
        animationSpec = tween(durationMillis = 150),
        label = "media_bnav_icon_tint"
    )
    val labelColor by animateColorAsState(
        targetValue = if (isSelected) MediaTokens.TextPrimary else MediaTokens.TextMuted,
        animationSpec = tween(durationMillis = 150),
        label = "media_bnav_label_color"
    )

    val interactionSource = remember { MutableInteractionSource() }

    Column(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .clickable(
                interactionSource = interactionSource,
                indication = LocalIndication.current,
                role = Role.Tab,
                onClick = onClick
            )
            .pressScale(interactionSource, pressedScale = 0.92f)
            .semantics { selected = isSelected }
            .padding(vertical = 3.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(3.dp)
    ) {
        Box(
            modifier = Modifier
                .width(56.dp)
                .height(28.dp),
            contentAlignment = Alignment.Center
        ) {
            Box(
                modifier = Modifier
                    .width(pillWidth.coerceAtLeast(0.dp))
                    .height(28.dp)
                    .clip(CircleShape)
                    .background(pillColor)
            )
            Icon(
                imageVector = if (isSelected) selectedIcon else unselectedIcon,
                contentDescription = null,
                tint = iconTint,
                modifier = Modifier
                    .size(20.dp)
                    .graphicsLayer {
                        scaleX = iconScale
                        scaleY = iconScale
                    }
            )
        }
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = labelColor,
            maxLines = 1,
            softWrap = false
        )
    }
}

@Composable
fun MediaCategoryChipRow(
    categories: List<Pair<String, String>>,
    selectedId: String,
    onSelect: (String) -> Unit,
    modifier: Modifier = Modifier,
    contentPadding: PaddingValues = PaddingValues(horizontal = 16.dp, vertical = 10.dp)
) {
    LazyRow(
        modifier = modifier.fillMaxWidth(),
        contentPadding = contentPadding,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        items(categories, key = { it.first }) { (id, label) ->
            val isSelected = id == selectedId
            val bg by animateColorAsState(
                targetValue = if (isSelected) MediaTokens.AccentIndigoBright else MediaTokens.SurfaceCard,
                animationSpec = tween(MediaTokens.ANIM_MS),
                label = "chip_bg"
            )
            val borderColor by animateColorAsState(
                targetValue = if (isSelected) MediaTokens.AccentIndigoBright else MediaTokens.BorderSubtle,
                animationSpec = tween(MediaTokens.ANIM_MS),
                label = "chip_border"
            )
            val textColor by animateColorAsState(
                targetValue = if (isSelected) Color.White else MediaTokens.TextSecondary,
                animationSpec = tween(MediaTokens.ANIM_MS),
                label = "chip_text"
            )
            val interactionSource = remember { MutableInteractionSource() }
            Surface(
                onClick = { onSelect(id) },
                interactionSource = interactionSource,
                color = bg,
                shape = CircleShape,
                border = BorderStroke(1.dp, borderColor),
                modifier = Modifier.pressScale(interactionSource, pressedScale = 0.94f)
            ) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelMedium,
                    color = textColor,
                    maxLines = 1,
                    modifier = Modifier.padding(horizontal = 15.dp, vertical = 8.dp)
                )
            }
        }
    }
}

@Composable
fun SectionHeader(
    title: String,
    modifier: Modifier = Modifier,
    actionLabel: String? = null,
    onActionClick: (() -> Unit)? = null
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleLarge,
            color = Color.White
        )
        if (!actionLabel.isNullOrBlank() && onActionClick != null) {
            Text(
                text = actionLabel,
                style = MaterialTheme.typography.labelMedium,
                color = MediaTokens.AccentTint,
                modifier = Modifier
                    .clip(CircleShape)
                    .clickable(onClick = onActionClick)
                    .padding(horizontal = 10.dp, vertical = 4.dp)
            )
        }
    }
}

@Composable
fun MetaBadgePill(
    text: String,
    containerColor: Color = Color(0x1FFFFFFF),
    borderColor: Color = MediaTokens.BorderStrong,
    textColor: Color = MediaTokens.TextSecondary
) {
    Surface(
        color = containerColor,
        shape = CircleShape,
        border = BorderStroke(1.dp, borderColor)
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            color = textColor,
            maxLines = 1,
            modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp)
        )
    }
}

@Composable
fun HeroSpotlightCard(
    badge: String,
    title: String,
    imageUrl: String?,
    hasLandscapeBackdrop: Boolean,
    year: Int?,
    mediaType: String,
    rating: Double?,
    seasonEpisodeLabel: String?,
    progressFraction: Float?,
    overview: String?,
    onPlayClick: () -> Unit,
    onDetailClick: () -> Unit,
    backdropParallaxPx: () -> Float = { 0f }
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(440.dp)
            .clipToBounds()
            .background(MediaTokens.BgCanvas)
    ) {
        AsyncImage(
            model = imageUrl,
            contentDescription = title,
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer { translationY = backdropParallaxPx() }
                .then(if (!hasLandscapeBackdrop) Modifier.blur(26.dp) else Modifier)
        )
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        0.0f to Color(0xB30A0B0F),
                        0.32f to Color(0x330A0B0F),
                        0.70f to Color(0xD90A0B0F),
                        1.0f to MediaTokens.BgObsidian
                    )
                )
        )
        Column(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .fillMaxWidth()
                .padding(horizontal = 18.dp, vertical = 18.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            MetaBadgePill(
                text = badge,
                containerColor = Color(0x474F46E5),
                borderColor = Color(0x736366F1),
                textColor = MediaTokens.AccentTint
            )
            Text(
                text = title,
                style = MaterialTheme.typography.displaySmall,
                color = Color.White,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (year != null) MetaBadgePill(year.toString())
                MetaBadgePill(
                    text = if (mediaType.equals("series", ignoreCase = true)) "Série" else "Filme",
                    containerColor = MediaTokens.AccentSoft,
                    borderColor = Color(0x556366F1),
                    textColor = MediaTokens.AccentTint
                )
                if (rating != null && rating > 0.0) {
                    MetaBadgePill(
                        text = "★ %.1f".format(rating),
                        containerColor = Color(0x22FBBF24),
                        borderColor = Color(0x55FBBF24),
                        textColor = MediaTokens.Warning
                    )
                }
                if (!seasonEpisodeLabel.isNullOrBlank()) {
                    MetaBadgePill(seasonEpisodeLabel)
                }
            }
            if (progressFraction != null && progressFraction > 0.01f) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.fillMaxWidth(0.72f)
                ) {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(4.dp)
                            .clip(CircleShape)
                            .background(Color(0x38FFFFFF))
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(progressFraction.coerceIn(0f, 1f))
                                .fillMaxHeight()
                                .background(MediaTokens.AccentIndigoBright)
                        )
                    }
                    Text(
                        text = "${(progressFraction * 100).toInt()}%",
                        style = MaterialTheme.typography.labelSmall,
                        color = MediaTokens.TextSecondary
                    )
                }
            }
            if (!overview.isNullOrBlank()) {
                Text(
                    text = overview,
                    style = MaterialTheme.typography.bodyMedium,
                    color = Color(0xD6F1F2F7),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Spacer(Modifier.height(2.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Button(
                    onClick = onPlayClick,
                    shape = CircleShape,
                    colors = ButtonDefaults.buttonColors(containerColor = MediaTokens.AccentIndigo),
                    contentPadding = PaddingValues(horizontal = 22.dp, vertical = 11.dp)
                ) {
                    Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = if (progressFraction != null && progressFraction > 0.01f) "Continuar" else "Assistir",
                        style = MaterialTheme.typography.labelLarge
                    )
                }
                OutlinedButton(
                    onClick = onDetailClick,
                    shape = CircleShape,
                    border = BorderStroke(1.dp, MediaTokens.BorderStrong),
                    colors = ButtonDefaults.outlinedButtonColors(
                        containerColor = Color(0x28FFFFFF),
                        contentColor = Color.White
                    ),
                    contentPadding = PaddingValues(horizontal = 18.dp, vertical = 11.dp)
                ) {
                    Icon(Icons.Default.Info, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Detalhes", style = MaterialTheme.typography.labelLarge)
                }
            }
        }
    }
}

@Composable
fun ContinueWatchingCard(
    entry: WatchHistoryEntry,
    onPlayClick: () -> Unit,
    onDetailClick: () -> Unit,
    onRemoveClick: () -> Unit
) {
    val progress = if (entry.durationMs > 0L) {
        (entry.positionMs.toFloat() / entry.durationMs.toFloat()).coerceIn(0f, 1f)
    } else 0f
    val animatedProgress by animateFloatAsState(
        targetValue = progress,
        animationSpec = MediaMotion.SpringSmooth,
        label = "cw_progress"
    )
    val remaining = formatRemainingLabel(entry.positionMs, entry.durationMs)
    val interactionSource = remember { MutableInteractionSource() }

    Column(
        modifier = Modifier
            .width(236.dp)
            .clip(RoundedCornerShape(14.dp))
            .clickable(
                interactionSource = interactionSource,
                indication = LocalIndication.current,
                onClick = onPlayClick
            )
            .pressScale(interactionSource, pressedScale = 0.97f)
            .clip(RoundedCornerShape(14.dp))
            .background(MediaTokens.SurfaceLow)
            .border(1.dp, MediaTokens.BorderSubtle, RoundedCornerShape(14.dp))
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(16f / 9f)
                .background(MediaTokens.SurfaceCard)
        ) {
            AsyncImage(
                model = entry.backdropUrl ?: entry.posterUrl,
                contentDescription = entry.title,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Brush.verticalGradient(0.4f to Color.Transparent, 1f to Color(0x9908090D)))
            )
            Box(
                modifier = Modifier
                    .align(Alignment.Center)
                    .size(38.dp)
                    .clip(CircleShape)
                    .background(Color(0xB808090D))
                    .border(1.dp, Color(0x44FFFFFF), CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Default.PlayArrow, contentDescription = null, tint = Color.White, modifier = Modifier.size(22.dp))
            }
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(6.dp)
                    .size(28.dp)
                    .clip(CircleShape)
                    .background(Color(0xB808090D))
                    .border(1.dp, Color(0x38FFFFFF), CircleShape)
                    .clickable(onClick = onRemoveClick),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    Icons.Default.Close,
                    contentDescription = "Remover do histórico",
                    tint = Color(0xE6FFFFFF),
                    modifier = Modifier.size(15.dp)
                )
            }
            if (remaining.isNotBlank()) {
                Surface(
                    color = Color(0xCC08090D),
                    shape = RoundedCornerShape(6.dp),
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(end = 8.dp, bottom = 9.dp)
                ) {
                    Text(
                        text = remaining,
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.White,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                    )
                }
            }
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(3.5.dp)
                    .align(Alignment.BottomCenter)
                    .background(Color(0x40FFFFFF))
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(animatedProgress)
                        .fillMaxHeight()
                        .background(MediaTokens.AccentIndigoBright)
                )
            }
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 10.dp, end = 4.dp, top = 8.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = entry.title,
                    style = MaterialTheme.typography.titleSmall,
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
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MediaTokens.TextMuted)
            }
            IconButton(
                onClick = onDetailClick,
                modifier = Modifier.size(32.dp)
            ) {
                Icon(
                    Icons.Outlined.Info,
                    contentDescription = "Detalhes",
                    tint = MediaTokens.TextMuted,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}

@Composable
fun PosterCard(
    item: MediaTitleSummary,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val interactionSource = remember { MutableInteractionSource() }
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .clickable(
                interactionSource = interactionSource,
                indication = LocalIndication.current,
                onClick = onClick
            )
            .pressScale(interactionSource, pressedScale = 0.96f)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(2f / 3f)
                .clip(RoundedCornerShape(12.dp))
                .background(
                    Brush.linearGradient(listOf(Color(0xFF1B1E2E), Color(0xFF11131A), Color(0xFF1C1936)))
                )
                .border(1.dp, MediaTokens.BorderSubtle, RoundedCornerShape(12.dp))
        ) {
            val initials = remember(item.title) {
                item.title.split(" ").filter { it.isNotBlank() }.take(2)
                    .joinToString("") { it.first().uppercase() }.ifBlank { "?" }
            }
            if (item.posterUrl.isNullOrBlank()) {
                Text(
                    text = initials,
                    fontSize = 24.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = MediaTokens.AccentTint,
                    modifier = Modifier.align(Alignment.Center)
                )
            } else {
                AsyncImage(
                    model = item.posterUrl,
                    contentDescription = item.title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            }
            if (item.rating != null && item.rating > 0.0) {
                Surface(
                    color = Color(0xCC08090D),
                    shape = CircleShape,
                    border = BorderStroke(1.dp, Color(0x4DFBBF24)),
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(6.dp)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Icon(
                            Icons.Default.Star,
                            contentDescription = null,
                            tint = MediaTokens.Warning,
                            modifier = Modifier.size(10.dp)
                        )
                        Text(
                            text = "%.1f".format(item.rating),
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            color = MediaTokens.Warning
                        )
                    }
                }
            }
        }
        Spacer(Modifier.height(6.dp))
        Text(
            text = item.title,
            style = MaterialTheme.typography.titleSmall.copy(fontSize = 12.5.sp),
            color = MediaTokens.TextPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        val sub = listOfNotNull(
            item.year?.toString(),
            if (item.type.equals("series", ignoreCase = true)) "Série" else null
        ).joinToString(" · ")
        if (sub.isNotBlank()) {
            Text(sub, style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.sp), color = MediaTokens.TextMuted)
        }
    }
}

@Composable
fun EpisodeCard(
    episode: MediaEpisode,
    fallbackImageUrl: String?,
    isCurrent: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val bgColor by animateColorAsState(
        targetValue = if (isCurrent) MediaTokens.AccentSoft else MediaTokens.SurfaceLow,
        animationSpec = tween(180),
        label = "ep_bg"
    )
    val borderColor by animateColorAsState(
        targetValue = if (isCurrent) MediaTokens.AccentIndigoBright else MediaTokens.BorderSubtle,
        animationSpec = tween(180),
        label = "ep_border"
    )
    val interactionSource = remember { MutableInteractionSource() }
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .clickable(
                interactionSource = interactionSource,
                indication = LocalIndication.current,
                onClick = onClick
            )
            .pressScale(interactionSource, pressedScale = 0.97f)
            .clip(RoundedCornerShape(14.dp))
            .background(bgColor)
            .border(1.dp, borderColor, RoundedCornerShape(14.dp))
            .padding(10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Box(
            modifier = Modifier
                .width(124.dp)
                .aspectRatio(16f / 9f)
                .clip(RoundedCornerShape(9.dp))
                .background(MediaTokens.SurfaceCard),
            contentAlignment = Alignment.Center
        ) {
            AsyncImage(
                model = episode.thumbnailUrl ?: fallbackImageUrl,
                contentDescription = episode.title,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
            Box(
                modifier = Modifier
                    .size(32.dp)
                    .clip(CircleShape)
                    .background(if (isCurrent) MediaTokens.AccentIndigo else Color(0xA608090D))
                    .border(1.dp, Color(0x33FFFFFF), CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Default.PlayArrow, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
            }
        }
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(
                text = "${episode.episode}. ${episode.title}",
                style = MaterialTheme.typography.titleSmall,
                color = Color.White,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (isCurrent) {
                Text(
                    text = "Reproduzindo agora",
                    style = MaterialTheme.typography.labelSmall,
                    color = MediaTokens.AccentTint
                )
            } else {
                episode.airDate?.takeIf { it.isNotBlank() }?.let { date ->
                    Text(date, style = MaterialTheme.typography.labelSmall, color = MediaTokens.AccentTint)
                }
            }
            episode.overview?.takeIf { it.isNotBlank() }?.let { ov ->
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

@Composable
fun YoutubeSeekBar(
    positionMs: Long,
    durationMs: Long,
    onSeekTo: (Long) -> Unit,
    modifier: Modifier = Modifier,
    onScrubChange: (Boolean, Long) -> Unit = { _, _ -> }
) {
    val haptic = LocalHapticFeedback.current
    val density = LocalDensity.current
    var isDragging by remember { mutableStateOf(false) }
    var dragFraction by remember { mutableFloatStateOf(0f) }

    val activeFraction = if (isDragging) {
        dragFraction
    } else if (durationMs > 0L) {
        (positionMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f)
    } else 0f

    val trackHeight by animateDpAsState(
        targetValue = if (isDragging) 6.dp else 3.5.dp,
        animationSpec = MediaMotion.SpringDpSnappy,
        label = "seek_track_h"
    )
    val thumbSize by animateDpAsState(
        targetValue = if (isDragging) 16.dp else 12.dp,
        animationSpec = MediaMotion.SpringDpSnappy,
        label = "seek_thumb_sz"
    )

    BoxWithConstraints(
        modifier = modifier
            .fillMaxWidth()
            .height(28.dp)
            .pointerInput(durationMs) {
                if (durationMs <= 0L) return@pointerInput
                detectTapGestures { offset ->
                    val frac = (offset.x / size.width.toFloat()).coerceIn(0f, 1f)
                    onSeekTo((frac * durationMs).toLong())
                }
            }
            .pointerInput(durationMs) {
                if (durationMs <= 0L) return@pointerInput
                detectHorizontalDragGestures(
                    onDragStart = { offset ->
                        isDragging = true
                        dragFraction = (offset.x / size.width.toFloat()).coerceIn(0f, 1f)
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onScrubChange(true, (dragFraction * durationMs).toLong())
                    },
                    onHorizontalDrag = { change, _ ->
                        change.consume()
                        dragFraction = (change.position.x / size.width.toFloat()).coerceIn(0f, 1f)
                        onScrubChange(true, (dragFraction * durationMs).toLong())
                    },
                    onDragEnd = {
                        val target = (dragFraction * durationMs).toLong()
                        isDragging = false
                        onScrubChange(false, target)
                        onSeekTo(target)
                    },
                    onDragCancel = {
                        isDragging = false
                        onScrubChange(false, positionMs)
                    }
                )
            },
        contentAlignment = Alignment.CenterStart
    ) {
        val widthPx = with(density) { maxWidth.toPx() }.coerceAtLeast(1f)
        val thumbOffsetPx = (activeFraction * widthPx - with(density) { thumbSize.toPx() } / 2f)
            .coerceIn(0f, (widthPx - with(density) { thumbSize.toPx() }).coerceAtLeast(0f))

        val tipWidthPx = with(density) { 58.dp.toPx() }
        val tipX = (activeFraction * widthPx - tipWidthPx / 2f).coerceIn(0f, (widthPx - tipWidthPx).coerceAtLeast(0f))
        AnimatedVisibility(
            visible = isDragging && durationMs > 0L,
            enter = fadeIn(tween(110)) + scaleIn(initialScale = 0.85f, animationSpec = tween(120)),
            exit = fadeOut(tween(100)) + scaleOut(targetScale = 0.85f, animationSpec = tween(100)),
            modifier = Modifier
                .align(Alignment.TopStart)
                .offset { IntOffset(tipX.roundToInt(), with(density) { (-28).dp.toPx() }.roundToInt()) }
        ) {
            Surface(
                color = MediaTokens.SurfaceHigh,
                shape = RoundedCornerShape(8.dp),
                border = BorderStroke(1.dp, MediaTokens.BorderStrong)
            ) {
                Text(
                    text = formatMediaTime((activeFraction * durationMs).toLong()),
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 11.sp,
                    color = Color.White,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                )
            }
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(trackHeight)
                .clip(CircleShape)
                .background(Color(0x45FFFFFF))
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(activeFraction)
                    .fillMaxHeight()
                    .background(MediaTokens.AccentIndigoBright)
            )
        }

        Box(
            modifier = Modifier
                .offset { IntOffset(thumbOffsetPx.roundToInt(), 0) }
                .size(thumbSize)
                .clip(CircleShape)
                .background(Color.White)
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SourcesBottomSheet(
    streams: List<MediaStream>,
    isLoading: Boolean,
    activeUrl: String?,
    onDismiss: () -> Unit,
    onSelectStream: (MediaStream) -> Unit
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = MediaTokens.SurfaceLow
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 18.dp, vertical = 8.dp)
        ) {
            Text(
                text = "Fontes disponíveis",
                style = MaterialTheme.typography.titleLarge,
                color = Color.White
            )
            Text(
                text = "Ordenadas pela resolução ideal do seu dispositivo.",
                style = MaterialTheme.typography.bodySmall,
                color = MediaTokens.TextMuted
            )
            Spacer(Modifier.height(12.dp))
            if (isLoading && streams.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(180.dp),
                    contentAlignment = Alignment.Center
                ) {
                    CircularProgressIndicator(color = MediaTokens.AccentIndigoBright)
                }
            } else if (streams.isEmpty()) {
                Text(
                    text = "Nenhuma fonte disponível para este título.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MediaTokens.TextMuted,
                    modifier = Modifier.padding(vertical = 24.dp)
                )
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(380.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    contentPadding = PaddingValues(bottom = 16.dp)
                ) {
                    items(streams, key = { it.id.ifBlank { it.title + (it.infoHash ?: "") } }) { stream ->
                        val isActive = !activeUrl.isNullOrBlank() && stream.url == activeUrl
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .background(if (isActive) MediaTokens.AccentSoft else MediaTokens.SurfaceCard)
                                .border(
                                    1.dp,
                                    if (isActive) MediaTokens.AccentIndigoBright else MediaTokens.BorderSubtle,
                                    RoundedCornerShape(14.dp)
                                )
                                .clickable {
                                    onSelectStream(stream)
                                    onDismiss()
                                }
                                .padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                if (stream.cached == true || !stream.url.isNullOrBlank()) {
                                    MetaBadgePill(
                                        text = "RD+",
                                        containerColor = Color(0x2234D399),
                                        borderColor = Color(0x5534D399),
                                        textColor = MediaTokens.Success
                                    )
                                }
                                stream.quality?.takeIf { it.isNotBlank() }?.let { q ->
                                    MetaBadgePill(
                                        text = q,
                                        containerColor = MediaTokens.AccentSoft,
                                        borderColor = Color(0x556366F1),
                                        textColor = MediaTokens.AccentTint
                                    )
                                }
                                stream.size?.let { sz -> MetaBadgePill(sz) }
                                stream.seeders?.let { sd -> MetaBadgePill("$sd seeds") }
                            }
                            Text(
                                text = stream.title.ifBlank { stream.name ?: "Stream" },
                                style = MaterialTheme.typography.bodySmall,
                                color = MediaTokens.TextPrimary,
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
fun ShimmerHomeSkeleton() {
    val brush = rememberShimmerBrush()
    Column(verticalArrangement = Arrangement.spacedBy(18.dp)) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(380.dp)
                .background(brush)
        )
        Row(
            modifier = Modifier.padding(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            repeat(2) {
                Box(
                    modifier = Modifier
                        .width(220.dp)
                        .height(124.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(brush)
                )
            }
        }
        Row(
            modifier = Modifier.padding(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            repeat(3) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .aspectRatio(2f / 3f)
                        .clip(RoundedCornerShape(12.dp))
                        .background(brush)
                )
            }
        }
    }
}

@Composable
fun ShimmerSearchSkeleton() {
    val brush = rememberShimmerBrush()
    Column(
        modifier = Modifier.padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        repeat(5) {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .width(72.dp)
                        .aspectRatio(2f / 3f)
                        .clip(RoundedCornerShape(10.dp))
                        .background(brush)
                )
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Box(modifier = Modifier.fillMaxWidth(0.75f).height(16.dp).clip(CircleShape).background(brush))
                    Box(modifier = Modifier.fillMaxWidth(0.45f).height(12.dp).clip(CircleShape).background(brush))
                    Box(modifier = Modifier.fillMaxWidth(0.95f).height(12.dp).clip(CircleShape).background(brush))
                }
            }
        }
    }
}

fun starRatingLabel(rating: Int?): String = when (rating) {
    1 -> "Odiei"
    2 -> "Não gostei"
    3 -> "Ok"
    4 -> "Gostei"
    5 -> "Gostei muito"
    else -> "Toque para avaliar"
}

@Composable
fun StarRatingBar(
    rating: Int?,
    onRate: (Int) -> Unit,
    onClear: () -> Unit,
    modifier: Modifier = Modifier
) {
    val haptic = LocalHapticFeedback.current
    var bouncedStar by remember { mutableIntStateOf(0) }
    var bounceTick by remember { mutableIntStateOf(0) }
    LaunchedEffect(bounceTick) {
        if (bouncedStar != 0) {
            kotlinx.coroutines.delay(140L)
            bouncedStar = 0
        }
    }

    Surface(
        color = MediaTokens.SurfaceLow,
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.dp, MediaTokens.BorderSubtle),
        modifier = modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = "Sua avaliação",
                    style = MaterialTheme.typography.labelMedium,
                    color = Color.White,
                    fontWeight = FontWeight.SemiBold
                )
                AnimatedContent(
                    targetState = rating,
                    transitionSpec = {
                        fadeIn(tween(140)) togetherWith fadeOut(tween(100))
                    },
                    label = "star_label"
                ) { r ->
                    Text(
                        text = starRatingLabel(r),
                        style = MaterialTheme.typography.bodySmall,
                        color = if (r != null) MediaTokens.Warning else MediaTokens.TextMuted
                    )
                }
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                for (star in 1..5) {
                    val selected = rating != null && star <= rating
                    val tint by animateColorAsState(
                        targetValue = if (selected) MediaTokens.Warning else Color(0x44FFFFFF),
                        animationSpec = tween(150),
                        label = "star_tint_$star"
                    )
                    val scale by animateFloatAsState(
                        targetValue = if (bouncedStar == star) 1.28f else if (selected) 1.06f else 1f,
                        animationSpec = MediaMotion.SpringSnappy,
                        label = "star_scale_$star"
                    )
                    IconButton(
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            bouncedStar = star
                            bounceTick++
                            if (rating == star) onClear() else onRate(star)
                        },
                        modifier = Modifier.size(34.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Star,
                            contentDescription = "$star estrelas",
                            tint = tint,
                            modifier = Modifier
                                .size(22.dp)
                                .graphicsLayer {
                                    scaleX = scale
                                    scaleY = scale
                                }
                        )
                    }
                }
            }
        }
    }
}
