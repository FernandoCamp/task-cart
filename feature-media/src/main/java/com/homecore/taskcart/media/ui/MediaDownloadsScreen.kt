package com.homecore.taskcart.media.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.DownloadDone
import androidx.compose.material.icons.filled.Downloading
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material.icons.filled.Subtitles
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.homecore.taskcart.media.download.DeviceCodecCapabilities
import com.homecore.taskcart.media.download.DownloadItem
import com.homecore.taskcart.media.download.DownloadStatus
import com.homecore.taskcart.media.download.MediaDownloadService

@Composable
fun MediaDownloadsScreen(
    downloads: List<DownloadItem>,
    codecCapabilities: DeviceCodecCapabilities,
    onPlayOffline: (DownloadItem) -> Unit,
    onCancelDownload: (String) -> Unit,
    onRetryDownload: (String) -> Unit,
    onDeleteDownload: (String) -> Unit,
    onOpenTitleDetail: (String, Int?, Int?) -> Unit
) {
    var pendingDelete by remember { mutableStateOf<DownloadItem?>(null) }

    val activeItems = remember(downloads) {
        downloads
            .filter { it.status == DownloadStatus.DOWNLOADING || it.status == DownloadStatus.QUEUED }
            .sortedWith(compareBy<DownloadItem> { if (it.status == DownloadStatus.DOWNLOADING) 0 else 1 }.thenBy { it.queueOrder })
    }
    val completedItems = remember(downloads) {
        downloads
            .filter { it.status == DownloadStatus.COMPLETED }
            .sortedByDescending { it.completedAtMs ?: it.createdAtMs }
    }
    val failedItems = remember(downloads) {
        downloads
            .filter { it.status == DownloadStatus.FAILED || it.status == DownloadStatus.CANCELLED }
            .sortedByDescending { it.createdAtMs }
    }
    val totalStorageBytes = remember(completedItems) {
        completedItems.sumOf { it.downloadedBytes.takeIf { b -> b > 0L } ?: it.expectedBytes }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MediaTokens.BgObsidian)
            .statusBarsPadding()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = "Baixados",
                style = MaterialTheme.typography.headlineSmall,
                color = Color.White,
                fontWeight = FontWeight.Bold
            )
            if (completedItems.isNotEmpty()) {
                Surface(
                    color = MediaTokens.SurfaceCard,
                    shape = CircleShape,
                    border = BorderStroke(1.dp, MediaTokens.BorderSubtle)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Icon(
                            Icons.Default.Storage,
                            contentDescription = null,
                            tint = MediaTokens.AccentTint,
                            modifier = Modifier.size(14.dp)
                        )
                        Text(
                            text = MediaDownloadService.formatBytes(totalStorageBytes),
                            style = MaterialTheme.typography.labelSmall,
                            color = MediaTokens.TextSecondary
                        )
                    }
                }
            }
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 110.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item(key = "codec_policy") {
                Surface(
                    color = MediaTokens.SurfaceLow,
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.dp, MediaTokens.BorderSubtle),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = "Regra do dispositivo (${codecCapabilities.modelName})",
                            style = MaterialTheme.typography.labelMedium,
                            color = MediaTokens.AccentTint,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = "Prioridade: ${codecCapabilities.ruleSummary}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MediaTokens.TextSecondary
                        )
                        Text(
                            text = "Fila FIFO com uso adaptativo de banda restante + legenda automática.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MediaTokens.TextMuted
                        )
                    }
                }
            }

            if (activeItems.isNotEmpty()) {
                item(key = "header_active") {
                    Text(
                        text = "Em andamento (${activeItems.size})",
                        style = MaterialTheme.typography.titleMedium,
                        color = Color.White,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(top = 6.dp)
                    )
                }
                items(activeItems, key = { "act-${it.id}" }) { item ->
                    val queuePos = activeItems.indexOfFirst { it.id == item.id } + 1
                    Box(modifier = Modifier.animateItem()) {
                        ActiveDownloadCard(
                            item = item,
                            queuePosition = queuePos,
                            onCancel = { onCancelDownload(item.id) }
                        )
                    }
                }
            }

            if (completedItems.isNotEmpty()) {
                item(key = "header_completed") {
                    Text(
                        text = "Disponíveis offline (${completedItems.size})",
                        style = MaterialTheme.typography.titleMedium,
                        color = Color.White,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(top = 6.dp)
                    )
                }
                items(completedItems, key = { "done-${it.id}" }) { item ->
                    Box(modifier = Modifier.animateItem()) {
                        CompletedDownloadCard(
                            item = item,
                            onPlay = { onPlayOffline(item) },
                            onOpenDetail = { onOpenTitleDetail(item.titleId, item.season, item.episode) },
                            onDelete = { pendingDelete = item }
                        )
                    }
                }
            }

            if (failedItems.isNotEmpty()) {
                item(key = "header_failed") {
                    Text(
                        text = "Interrompidos (${failedItems.size})",
                        style = MaterialTheme.typography.titleMedium,
                        color = MediaTokens.TextMuted,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(top = 6.dp)
                    )
                }
                items(failedItems, key = { "fail-${it.id}" }) { item ->
                    Box(modifier = Modifier.animateItem()) {
                        FailedDownloadCard(
                            item = item,
                            onRetry = { onRetryDownload(item.id) },
                            onDelete = { pendingDelete = item }
                        )
                    }
                }
            }

            if (downloads.isEmpty()) {
                item(key = "empty") {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 48.dp, horizontal = 24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            Icons.Default.DownloadDone,
                            contentDescription = null,
                            tint = MediaTokens.TextMuted,
                            modifier = Modifier.size(44.dp)
                        )
                        Text(
                            text = "Nenhum filme baixado ainda",
                            style = MaterialTheme.typography.titleMedium,
                            color = Color.White,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = "Abra qualquer filme ou série e toque em Baixar para assistir offline com a legenda ideal.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MediaTokens.TextMuted
                        )
                    }
                }
            }
        }
    }

    pendingDelete?.let { target ->
        AlertDialog(
            onDismissRequest = { pendingDelete = null },
            containerColor = MediaTokens.SurfaceLow,
            titleContentColor = Color.White,
            textContentColor = MediaTokens.TextSecondary,
            title = { Text("Excluir download?") },
            text = {
                val sz = MediaDownloadService.formatBytes(target.downloadedBytes.takeIf { it > 0L } ?: target.expectedBytes)
                Text("Remover \"${target.title}\" ($sz) e sua legenda deste celular?")
            },
            dismissButton = {
                TextButton(onClick = { pendingDelete = null }) {
                    Text("Cancelar", color = MediaTokens.TextMuted)
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        pendingDelete = null
                        onDeleteDownload(target.id)
                    }
                ) {
                    Text("Excluir", color = Color(0xFFF87171), fontWeight = FontWeight.SemiBold)
                }
            }
        )
    }
}

@Composable
private fun ActiveDownloadCard(
    item: DownloadItem,
    queuePosition: Int,
    onCancel: () -> Unit
) {
    val isDownloading = item.status == DownloadStatus.DOWNLOADING
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(MediaTokens.SurfaceLow)
            .border(1.dp, MediaTokens.BorderSubtle, RoundedCornerShape(14.dp))
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(38.dp)
                    .clip(CircleShape)
                    .background(MediaTokens.AccentSoft),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    Icons.Default.Downloading,
                    contentDescription = null,
                    tint = if (isDownloading) MediaTokens.AccentIndigoBright else MediaTokens.TextMuted,
                    modifier = Modifier.size(20.dp)
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = item.displayEpisodeTag?.let { "${item.title} · $it" } ?: item.title,
                    style = MaterialTheme.typography.titleSmall,
                    color = Color.White,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                val statusLabel = if (isDownloading) {
                    val speed = MediaDownloadService.formatSpeed(item.speedBytesPerSec)
                    "#${queuePosition} · ${item.progressPercent}% · $speed"
                } else {
                    "#${queuePosition} na fila · aguardando banda"
                }
                Text(
                    text = statusLabel,
                    style = MaterialTheme.typography.bodySmall,
                    color = if (isDownloading) MediaTokens.AccentTint else MediaTokens.TextMuted
                )
            }
            IconButton(onClick = onCancel) {
                Icon(Icons.Default.Close, contentDescription = "Cancelar download", tint = MediaTokens.TextMuted)
            }
        }

        if (isDownloading) {
            if (item.expectedBytes > 0L) {
                val smoothProgress by animateFloatAsState(
                    targetValue = item.progressFraction.coerceIn(0f, 1f),
                    animationSpec = tween(280),
                    label = "dl_progress_${item.id}"
                )
                LinearProgressIndicator(
                    progress = { smoothProgress },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(5.dp)
                        .clip(CircleShape),
                    color = MediaTokens.AccentIndigoBright,
                    trackColor = Color(0x33FFFFFF)
                )
            } else {
                LinearProgressIndicator(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(5.dp)
                        .clip(CircleShape),
                    color = MediaTokens.AccentIndigoBright,
                    trackColor = Color(0x33FFFFFF)
                )
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            item.codec?.let {
                MetaBadgePill(
                    text = it,
                    containerColor = MediaTokens.AccentSoft,
                    borderColor = Color(0x556366F1),
                    textColor = MediaTokens.AccentTint
                )
            }
            item.resolution?.let { MetaBadgePill(it) }
            val sizeText = if (item.expectedBytes > 0L) {
                "${MediaDownloadService.formatBytes(item.downloadedBytes)} / ${MediaDownloadService.formatBytes(item.expectedBytes)}"
            } else {
                MediaDownloadService.formatBytes(item.downloadedBytes)
            }
            MetaBadgePill(sizeText)
            if (!item.localSubtitlePath.isNullOrBlank()) {
                MetaBadgePill(
                    text = "Leg. ${item.subtitleLang ?: "SRT"}",
                    containerColor = Color(0x2234D399),
                    borderColor = Color(0x5534D399),
                    textColor = MediaTokens.Success
                )
            }
        }
    }
}

@Composable
private fun CompletedDownloadCard(
    item: DownloadItem,
    onPlay: () -> Unit,
    onOpenDetail: () -> Unit,
    onDelete: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(MediaTokens.SurfaceLow)
            .border(1.dp, MediaTokens.BorderSubtle, RoundedCornerShape(14.dp))
            .clickable(onClick = onPlay)
            .padding(10.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        AsyncImage(
            model = item.posterUrl ?: item.backdropUrl,
            contentDescription = item.title,
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .width(56.dp)
                .aspectRatio(2f / 3f)
                .clip(RoundedCornerShape(9.dp))
                .background(MediaTokens.SurfaceCard)
                .clickable(onClick = onOpenDetail)
        )
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Text(
                text = item.displayEpisodeTag?.let { "${item.title} · $it" } ?: item.title,
                style = MaterialTheme.typography.titleSmall,
                color = Color.White,
                fontWeight = FontWeight.SemiBold,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            Row(
                horizontalArrangement = Arrangement.spacedBy(5.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                item.codec?.let {
                    MetaBadgePill(
                        text = it,
                        containerColor = MediaTokens.AccentSoft,
                        borderColor = Color(0x556366F1),
                        textColor = MediaTokens.AccentTint
                    )
                }
                item.resolution?.let { MetaBadgePill(it) }
                MetaBadgePill(MediaDownloadService.formatBytes(item.downloadedBytes.takeIf { it > 0L } ?: item.expectedBytes))
            }
            if (!item.localSubtitlePath.isNullOrBlank()) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Icon(
                        Icons.Default.Subtitles,
                        contentDescription = null,
                        tint = MediaTokens.Success,
                        modifier = Modifier.size(13.dp)
                    )
                    Text(
                        text = "Legenda ${item.subtitleLang ?: "embutida"} salva",
                        fontSize = 11.sp,
                        color = MediaTokens.Success
                    )
                }
            }
        }
        IconButton(onClick = onPlay) {
            Icon(Icons.Default.PlayArrow, contentDescription = "Assistir offline", tint = Color.White)
        }
        IconButton(onClick = onDelete) {
            Icon(Icons.Default.DeleteOutline, contentDescription = "Excluir download", tint = Color(0xFFF87171))
        }
    }
}

@Composable
private fun FailedDownloadCard(
    item: DownloadItem,
    onRetry: () -> Unit,
    onDelete: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(MediaTokens.SurfaceLow)
            .border(1.dp, MediaTokens.BorderSubtle, RoundedCornerShape(14.dp))
            .padding(12.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(
                text = item.displayEpisodeTag?.let { "${item.title} · $it" } ?: item.title,
                style = MaterialTheme.typography.titleSmall,
                color = Color.White,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            val reason = when (item.status) {
                DownloadStatus.CANCELLED -> "Cancelado"
                else -> item.errorMessage?.takeIf { it.isNotBlank() } ?: "Falha no download"
            }
            Text(
                text = reason,
                style = MaterialTheme.typography.bodySmall,
                color = Color(0xFFF87171),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        IconButton(onClick = onRetry) {
            Icon(Icons.Default.Refresh, contentDescription = "Tentar novamente", tint = MediaTokens.AccentTint)
        }
        IconButton(onClick = onDelete) {
            Icon(Icons.Default.DeleteOutline, contentDescription = "Remover", tint = MediaTokens.TextMuted)
        }
    }
}
