package com.homecore.taskcart.media.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.homecore.taskcart.media.data.MediaConfigPatch

@Composable
fun MediaSettingsScreen(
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

    val saveCurrent: () -> Unit = {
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
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(MediaTokens.BgObsidian)
            .statusBarsPadding(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 110.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Text("Configurações", style = MaterialTheme.typography.headlineMedium, color = Color.White)
            Spacer(Modifier.height(4.dp))
            Text("Reprodução, idioma e ajustes avançados.", style = MaterialTheme.typography.bodyMedium, color = MediaTokens.TextMuted)
            Spacer(Modifier.height(14.dp))
            Text("REPRODUÇÃO E IDIOMA", style = MaterialTheme.typography.labelSmall, letterSpacing = 1.sp, color = MediaTokens.TextMuted)
        }

        item {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(20.dp))
                    .background(MediaTokens.SurfaceLow)
                    .border(1.dp, MediaTokens.BorderSubtle, RoundedCornerShape(20.dp))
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
                        Text("Prioridade automática", color = MediaTokens.TextMuted, fontSize = 12.sp)
                    }
                    MetaBadgePill(
                        text = "Original → EN → PT",
                        containerColor = MediaTokens.AccentSoft,
                        borderColor = Color(0x556366F1),
                        textColor = MediaTokens.AccentTint
                    )
                }

                HorizontalDivider(color = MediaTokens.BorderSubtle)

                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Legenda preferida", color = Color.White, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(
                            selected = !subLang.lowercase().startsWith("pt"),
                            onClick = { subLang = "en"; saveCurrent() },
                            label = { Text("Inglês") },
                            shape = CircleShape,
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = MediaTokens.AccentIndigo,
                                selectedLabelColor = Color.White
                            )
                        )
                        FilterChip(
                            selected = subLang.lowercase().startsWith("pt"),
                            onClick = { subLang = "pt-BR"; saveCurrent() },
                            label = { Text("Português") },
                            shape = CircleShape,
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = MediaTokens.AccentIndigo,
                                selectedLabelColor = Color.White
                            )
                        )
                    }
                }

                HorizontalDivider(color = MediaTokens.BorderSubtle)

                SettingSwitchRow(
                    title = "Ativar legenda automaticamente",
                    subtitle = "Seleciona e sincroniza a mais compatível",
                    checked = autoSync,
                    onCheckedChange = { autoSync = it; saveCurrent() }
                )

                HorizontalDivider(color = MediaTokens.BorderSubtle)

                SettingSwitchRow(
                    title = "Próximo episódio automático",
                    subtitle = "Continua séries sem interrupção",
                    checked = autoPlayNext,
                    onCheckedChange = { autoPlayNext = it; saveCurrent() }
                )
            }
        }

        item {
            Spacer(Modifier.height(4.dp))
            Text("VÍDEO", style = MaterialTheme.typography.labelSmall, letterSpacing = 1.sp, color = MediaTokens.TextMuted)
        }

        item {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(20.dp))
                    .background(MediaTokens.SurfaceLow)
                    .border(1.dp, MediaTokens.BorderSubtle, RoundedCornerShape(20.dp))
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text("Qualidade preferida", color = Color.White, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                val deviceResLabel = if (state.deviceResolutionTier >= 2160) "4K" else "${state.deviceResolutionTier}p"
                Text(
                    text = "No modo Automática, tenta $deviceResLabel → 4K e desce.",
                    color = MediaTokens.TextMuted,
                    fontSize = 12.sp
                )
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(listOf("auto", "4k", "1440p", "1080p", "720p")) { q ->
                        FilterChip(
                            selected = quality.equals(q, ignoreCase = true) || (q == "auto" && quality.isBlank()),
                            onClick = { quality = q; saveCurrent() },
                            shape = CircleShape,
                            label = { Text(if (q == "auto") "Auto ($deviceResLabel)" else q.uppercase()) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = MediaTokens.AccentSoft,
                                selectedLabelColor = MediaTokens.AccentTint
                            )
                        )
                    }
                }
            }
        }

        item {
            Spacer(Modifier.height(4.dp))
            Text("AVANÇADO", style = MaterialTheme.typography.labelSmall, letterSpacing = 1.sp, color = MediaTokens.TextMuted)
        }

        item {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(20.dp))
                    .background(MediaTokens.SurfaceLow)
                    .border(1.dp, MediaTokens.BorderSubtle, RoundedCornerShape(20.dp))
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().clickable { advancedExpanded = !advancedExpanded },
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Avançado e Diagnóstico", color = Color.White, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                        Text("ID da TV, idioma override e conexão WebSocket", color = MediaTokens.TextMuted, fontSize = 12.sp)
                    }
                    Icon(
                        imageVector = if (advancedExpanded) Icons.Default.ExpandMore else Icons.Default.ChevronRight,
                        contentDescription = null,
                        tint = MediaTokens.TextMuted
                    )
                }

                AnimatedVisibility(
                    visible = advancedExpanded,
                    enter = fadeIn(tween(MediaTokens.ANIM_MS)) + expandVertically(tween(MediaTokens.ANIM_MS)),
                    exit = fadeOut(tween(MediaTokens.ANIM_MS)) + shrinkVertically(tween(MediaTokens.ANIM_MS))
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        HorizontalDivider(color = MediaTokens.BorderSubtle)
                        OutlinedTextField(
                            value = tvDeviceId,
                            onValueChange = { tvDeviceId = it },
                            label = { Text("ID do dispositivo TV") },
                            modifier = Modifier.fillMaxWidth(),
                            singleLine = true,
                            shape = RoundedCornerShape(12.dp)
                        )
                        OutlinedTextField(
                            value = audioLang,
                            onValueChange = { audioLang = it },
                            label = { Text("Idioma de áudio (override)") },
                            modifier = Modifier.fillMaxWidth(),
                            singleLine = true,
                            shape = RoundedCornerShape(12.dp)
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            MetaBadgePill(
                                text = if (state.wsConnected) "WS conectado" else "WS offline",
                                containerColor = if (state.wsConnected) Color(0x2234D399) else MediaTokens.SurfaceCard,
                                borderColor = if (state.wsConnected) Color(0x5534D399) else MediaTokens.BorderSubtle,
                                textColor = if (state.wsConnected) MediaTokens.Success else MediaTokens.TextMuted
                            )
                            Button(
                                onClick = saveCurrent,
                                shape = CircleShape,
                                colors = ButtonDefaults.buttonColors(containerColor = MediaTokens.AccentIndigo)
                            ) {
                                Text("Salvar")
                            }
                        }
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
            Text(subtitle, color = MediaTokens.TextMuted, fontSize = 12.sp)
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = Color.White,
                checkedTrackColor = MediaTokens.AccentIndigoBright,
                uncheckedThumbColor = MediaTokens.TextMuted,
                uncheckedTrackColor = MediaTokens.SurfaceHighest
            )
        )
    }
}
