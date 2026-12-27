package com.homecore.tv

import android.view.SurfaceHolder
import android.view.SurfaceView
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Audiotrack
import androidx.compose.material.icons.filled.ClosedCaption
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.Source
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import kotlinx.coroutines.delay

@Composable
fun TvPlayerScreen(
    state: TvUiState,
    viewModel: TvViewModel
) {
    val engine = viewModel.playerEngine
    val snap = state.playerState
    val media = state.activeMedia
    val playBtnFocus = remember { FocusRequester() }

    // Auto-hide HUD after 5s of inactivity while playing and no drawer open.
    LaunchedEffect(state.hudVisible, state.hudInteractionTick, snap.isPlaying, state.playerDrawer) {
        if (state.hudVisible && snap.isPlaying && state.playerDrawer == TvPlayerDrawer.NONE) {
            delay(5_000L)
            viewModel.setHudVisible(false)
        }
    }

    // Move focus to Play/Pause whenever HUD becomes visible without a drawer.
    LaunchedEffect(state.hudVisible, state.playerDrawer) {
        if (state.hudVisible && state.playerDrawer == TvPlayerDrawer.NONE) {
            delay(60L)
            runCatching { playBtnFocus.requestFocus() }
        }
    }

    DisposableEffect(engine) {
        onDispose {
            engine.attachSurface(null)
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
    ) {
        AndroidView(
            factory = { ctx ->
                SurfaceView(ctx).apply {
                    holder.addCallback(object : SurfaceHolder.Callback {
                        override fun surfaceCreated(holder: SurfaceHolder) {
                            engine.attachSurface(holder.surface)
                        }

                        override fun surfaceChanged(
                            holder: SurfaceHolder,
                            format: Int,
                            width: Int,
                            height: Int
                        ) {
                            engine.attachSurface(holder.surface)
                            engine.updateSurfaceSize(width, height)
                        }

                        override fun surfaceDestroyed(holder: SurfaceHolder) {
                            engine.attachSurface(null)
                        }
                    })
                }
            },
            modifier = Modifier.fillMaxSize()
        )

        if (snap.isBuffering || !snap.statusMessage.isNullOrBlank()) {
            Column(
                modifier = Modifier.align(Alignment.Center),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (snap.isBuffering || snap.statusMessage?.contains("Carregando") == true) {
                    CircularProgressIndicator(color = TvTokens.AccentBright)
                }
                snap.statusMessage?.takeIf { it.isNotBlank() }?.let { msg ->
                    Surface(
                        color = Color(0xCC0A0B0F),
                        shape = RoundedCornerShape(8.dp)
                    ) {
                        Text(
                            text = msg,
                            style = MaterialTheme.typography.bodyMedium,
                            color = TvTokens.TextPrimary,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp)
                        )
                    }
                }
            }
        }

        // Transient seek flash indicator (-10s / +10s)
        AnimatedVisibility(
            visible = !state.seekFlashText.isNullOrBlank(),
            enter = fadeIn(tween(120)),
            exit = fadeOut(tween(150)),
            modifier = Modifier.align(Alignment.Center)
        ) {
            Surface(
                color = Color(0xD90A0B0F),
                border = BorderStroke(1.dp, TvTokens.AccentBright),
                shape = RoundedCornerShape(12.dp)
            ) {
                Text(
                    text = state.seekFlashText.orEmpty(),
                    style = MaterialTheme.typography.headlineMedium,
                    color = TvTokens.AccentSoft,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 10.dp)
                )
            }
        }

        // HUD Overlay
        AnimatedVisibility(
            visible = state.hudVisible,
            enter = fadeIn(tween(140)),
            exit = fadeOut(tween(160)),
            modifier = Modifier.fillMaxSize()
        ) {
            Box(modifier = Modifier.fillMaxSize()) {
                // Top gradient & metadata
                Row(
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .fillMaxWidth()
                        .background(
                            Brush.verticalGradient(
                                0f to Color(0xDD0A0B0F),
                                1f to Color.Transparent
                            )
                        )
                        .padding(horizontal = 28.dp, vertical = 18.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = media?.title.orEmpty().ifBlank { "HomeCore TV" },
                            style = MaterialTheme.typography.headlineSmall,
                            color = TvTokens.TextPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        val subMeta = buildList {
                            if (media?.season != null && media.episode != null) {
                                add("T${media.season}:E${media.episode}")
                            }
                            media?.episodeTitle?.takeIf { it.isNotBlank() }?.let { add(it) }
                            media?.streamLabel?.takeIf { it.isNotBlank() }?.let { add(it) }
                        }.joinToString(" · ")
                        if (subMeta.isNotBlank()) {
                            Text(
                                text = subMeta,
                                style = MaterialTheme.typography.bodySmall,
                                color = TvTokens.TextSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (state.subtitleOffsetMs != 0L) {
                            Surface(color = TvTokens.AccentGlow, shape = RoundedCornerShape(6.dp)) {
                                Text(
                                    text = "Sub ${formatOffsetLabel(state.subtitleOffsetMs)}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = TvTokens.AccentSoft,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                )
                            }
                        }
                        if (state.isSyncingSub) {
                            Surface(color = TvTokens.AccentGlow, shape = RoundedCornerShape(6.dp)) {
                                Text(
                                    text = "Sync...",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = TvTokens.AccentSoft,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                )
                            }
                        }
                    }
                }

                // Bottom gradient, progress bar & control row
                Column(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .background(
                            Brush.verticalGradient(
                                0f to Color.Transparent,
                                1f to Color(0xEE0A0B0F)
                            )
                        )
                        .padding(horizontal = 28.dp, vertical = 20.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    val progress = if (snap.durationMs > 0L) {
                        (snap.positionMs.toFloat() / snap.durationMs.toFloat()).coerceIn(0f, 1f)
                    } else 0f

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            text = formatTvTime(snap.positionMs),
                            style = MaterialTheme.typography.labelMedium,
                            color = TvTokens.TextPrimary
                        )
                        LinearProgressIndicator(
                            progress = { progress },
                            color = TvTokens.Accent,
                            trackColor = Color(0x42FFFFFF),
                            modifier = Modifier
                                .weight(1f)
                                .height(4.dp)
                        )
                        Text(
                            text = formatTvTime(snap.durationMs),
                            style = MaterialTheme.typography.labelMedium,
                            color = TvTokens.TextSecondary
                        )
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        TvFocusableButton(
                            text = if (snap.isPlaying) "Pausar" else "Play",
                            icon = if (snap.isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                            primary = true,
                            onClick = viewModel::togglePlayPause,
                            modifier = Modifier.focusRequester(playBtnFocus),
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp)
                        )
                        TvFocusableButton(
                            text = "Áudio",
                            icon = Icons.Filled.Audiotrack,
                            onClick = { viewModel.openPlayerDrawer(TvPlayerDrawer.AUDIO) },
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp)
                        )
                        TvFocusableButton(
                            text = "Legendas",
                            icon = Icons.Filled.ClosedCaption,
                            onClick = { viewModel.openPlayerDrawer(TvPlayerDrawer.SUBTITLES) },
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp)
                        )
                        TvFocusableButton(
                            text = "-250ms",
                            onClick = { viewModel.adjustSubtitleOffset(-250L) },
                            contentPadding = PaddingValues(horizontal = 11.dp, vertical = 8.dp)
                        )
                        TvFocusableButton(
                            text = "+250ms",
                            onClick = { viewModel.adjustSubtitleOffset(250L) },
                            contentPadding = PaddingValues(horizontal = 11.dp, vertical = 8.dp)
                        )
                        TvFocusableButton(
                            text = "Auto-Sync",
                            icon = Icons.Filled.Sync,
                            enabled = !state.isSyncingSub,
                            onClick = viewModel::triggerAutoSync,
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp)
                        )
                        TvFocusableButton(
                            text = "Fontes",
                            icon = Icons.Filled.Source,
                            onClick = { viewModel.openPlayerDrawer(TvPlayerDrawer.SOURCES) },
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp)
                        )
                        if (media?.mediaType.equals("series", ignoreCase = true)) {
                            TvFocusableButton(
                                text = "Próximo Ep",
                                icon = Icons.Filled.SkipNext,
                                onClick = viewModel::playNextEpisode,
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp)
                            )
                        }
                    }
                }
            }
        }

        // Inline Side Drawers (Audio / Subtitles / Sources)
        if (state.playerDrawer != TvPlayerDrawer.NONE) {
            TvPlayerSideDrawer(
                state = state,
                viewModel = viewModel,
                modifier = Modifier.align(Alignment.CenterEnd)
            )
        }

        // Transient info / error pill inside player
        val msg = state.errorMessage ?: state.infoMessage
        if (!msg.isNullOrBlank()) {
            LaunchedEffect(msg) {
                delay(3_500L)
                viewModel.clearMessages()
            }
            Surface(
                color = if (state.errorMessage != null) Color(0xEE4A1A1A) else Color(0xE6171923),
                border = BorderStroke(1.dp, if (state.errorMessage != null) TvTokens.Error else TvTokens.AccentBright),
                shape = RoundedCornerShape(8.dp),
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = 14.dp)
            ) {
                Text(
                    text = msg,
                    style = MaterialTheme.typography.bodySmall,
                    color = TvTokens.TextPrimary,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                )
            }
        }
    }
}

@Composable
private fun TvPlayerSideDrawer(
    state: TvUiState,
    viewModel: TvViewModel,
    modifier: Modifier = Modifier
) {
    val closeFocus = remember { FocusRequester() }
    LaunchedEffect(state.playerDrawer) {
        delay(60L)
        runCatching { closeFocus.requestFocus() }
    }

    val snap = state.playerState
    val title = when (state.playerDrawer) {
        TvPlayerDrawer.AUDIO -> "Faixas de Áudio"
        TvPlayerDrawer.SUBTITLES -> "Legendas"
        TvPlayerDrawer.SOURCES -> "Fontes (RD+)"
        TvPlayerDrawer.NONE -> ""
    }

    Surface(
        color = Color(0xF211131A),
        border = BorderStroke(1.dp, TvTokens.BorderStrong),
        modifier = modifier
            .width(340.dp)
            .fillMaxHeight()
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleLarge,
                    color = TvTokens.TextPrimary
                )
                TvFocusableButton(
                    text = "Fechar",
                    icon = Icons.Filled.Close,
                    onClick = viewModel::closePlayerDrawer,
                    modifier = Modifier.focusRequester(closeFocus),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 5.dp)
                )
            }

            when (state.playerDrawer) {
                TvPlayerDrawer.AUDIO -> {
                    if (snap.audioTracks.isEmpty()) {
                        Text("Nenhuma faixa detectada ainda", style = MaterialTheme.typography.bodyMedium, color = TvTokens.TextMuted)
                    } else {
                        LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            items(snap.audioTracks, key = { it.id }) { track ->
                                val selected = track.selected || track.id == snap.selectedAudioTrackId
                                TvDrawerOptionRow(
                                    label = listOfNotNull(
                                        track.title?.takeIf { it.isNotBlank() },
                                        track.lang?.uppercase()?.takeIf { it.isNotBlank() },
                                        "Faixa ${track.id}"
                                    ).joinToString(" · "),
                                    selected = selected,
                                    onClick = { viewModel.selectAudioTrack(track.id) }
                                )
                            }
                        }
                    }
                }
                TvPlayerDrawer.SUBTITLES -> {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        TvFocusableButton(
                            text = "-250ms",
                            onClick = { viewModel.adjustSubtitleOffset(-250L) },
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 5.dp)
                        )
                        TvFocusableButton(
                            text = "+250ms",
                            onClick = { viewModel.adjustSubtitleOffset(250L) },
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 5.dp)
                        )
                        TvFocusableButton(
                            text = "Sync",
                            icon = Icons.Filled.Sync,
                            enabled = !state.isSyncingSub,
                            onClick = viewModel::triggerAutoSync,
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 5.dp)
                        )
                    }
                    Text(
                        text = "Offset atual: ${formatOffsetLabel(state.subtitleOffsetMs)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = TvTokens.AccentSoft
                    )
                    LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        item {
                            TvDrawerOptionRow(
                                label = "Desligada",
                                selected = snap.activeEmbeddedSubId == null && state.activeSubtitle == null,
                                onClick = viewModel::disableSubtitles
                            )
                        }
                        if (snap.embeddedSubTracks.isNotEmpty()) {
                            item {
                                Text("Embutidas", style = MaterialTheme.typography.labelMedium, color = TvTokens.TextMuted)
                            }
                            items(snap.embeddedSubTracks, key = { "emb_${it.id}" }) { sub ->
                                TvDrawerOptionRow(
                                    label = listOfNotNull(
                                        sub.lang?.uppercase()?.takeIf { it.isNotBlank() },
                                        sub.title?.takeIf { it.isNotBlank() },
                                        sub.codec?.uppercase()
                                    ).joinToString(" · ").ifBlank { "Legenda #${sub.id}" },
                                    selected = snap.activeEmbeddedSubId == sub.id,
                                    onClick = { viewModel.selectEmbeddedSubtitle(sub.id) }
                                )
                            }
                        }
                        if (state.subtitles.isNotEmpty()) {
                            item {
                                Spacer(modifier = Modifier.height(4.dp))
                                Text("Externas", style = MaterialTheme.typography.labelMedium, color = TvTokens.TextMuted)
                            }
                            items(state.subtitles.take(25), key = { "ext_${it.id}" }) { sub ->
                                TvDrawerOptionRow(
                                    label = "${sub.lang} · ${sub.label ?: sub.source.orEmpty()}",
                                    selected = state.activeSubtitle?.id == sub.id,
                                    onClick = { viewModel.selectExternalSubtitle(sub) }
                                )
                            }
                        }
                    }
                }
                TvPlayerDrawer.SOURCES -> {
                    if (state.isLoadingStreams) {
                        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            CircularProgressIndicator(color = TvTokens.AccentBright)
                        }
                    } else if (state.streams.isEmpty()) {
                        Text("Nenhuma fonte encontrada", style = MaterialTheme.typography.bodyMedium, color = TvTokens.TextMuted)
                    } else {
                        LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(state.streams, key = { it.id }) { stream ->
                                TvStreamOptionRow(
                                    stream = stream,
                                    onClick = { viewModel.switchActiveStream(stream) }
                                )
                            }
                        }
                    }
                }
                TvPlayerDrawer.NONE -> Unit
            }
        }
    }
}

@Composable
private fun TvDrawerOptionRow(
    label: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    TvFocusableCard(
        onClick = onClick,
        focusedScale = 1.02f,
        containerColor = if (selected) TvTokens.AccentGlow else TvTokens.SurfaceElevated,
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 9.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.bodyMedium,
                color = if (selected) TvTokens.AccentSoft else TvTokens.TextPrimary,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            if (selected) {
                Text("●", color = TvTokens.AccentBright)
            }
        }
    }
}
