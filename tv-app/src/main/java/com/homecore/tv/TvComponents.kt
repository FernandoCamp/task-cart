package com.homecore.tv

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Cast
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.LiveTv
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
fun TvFocusableCard(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(12.dp),
    containerColor: Color = TvTokens.Surface,
    focusedScale: Float = 1.05f,
    onFocused: (() -> Unit)? = null,
    content: @Composable BoxScope.(focused: Boolean) -> Unit
) {
    var focused by remember { mutableStateOf(false) }
    val scale by animateFloatAsState(
        targetValue = if (focused) focusedScale else 1f,
        animationSpec = tween(durationMillis = TvTokens.FOCUS_ANIM_MS),
        label = "tv_card_scale"
    )
    Surface(
        onClick = onClick,
        shape = shape,
        color = if (focused) TvTokens.SurfaceHover else containerColor,
        border = BorderStroke(
            width = if (focused) 2.5.dp else 1.dp,
            color = if (focused) TvTokens.AccentBright else TvTokens.BorderSubtle
        ),
        shadowElevation = if (focused) 10.dp else 0.dp,
        modifier = modifier
            .onFocusChanged {
                focused = it.isFocused
                if (it.isFocused) onFocused?.invoke()
            }
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
    ) {
        Box {
            content(focused)
        }
    }
}

@Composable
fun TvFocusableButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    primary: Boolean = false,
    ghost: Boolean = false,
    enabled: Boolean = true,
    contentPadding: PaddingValues = PaddingValues(horizontal = 16.dp, vertical = 9.dp)
) {
    var focused by remember { mutableStateOf(false) }
    val scale by animateFloatAsState(
        targetValue = if (focused && enabled) 1.05f else 1f,
        animationSpec = tween(durationMillis = TvTokens.FOCUS_ANIM_MS),
        label = "tv_btn_scale"
    )
    val bgColor = when {
        !enabled -> TvTokens.SurfaceElevated.copy(alpha = 0.5f)
        primary && focused -> TvTokens.AccentBright
        primary -> TvTokens.Accent
        ghost && focused -> TvTokens.SurfaceHover
        ghost -> Color(0x14FFFFFF)
        focused -> TvTokens.SurfaceHover
        else -> TvTokens.SurfaceElevated
    }
    val fgColor = when {
        !enabled -> TvTokens.TextMuted
        primary -> TvTokens.OnAccent
        ghost && focused -> TvTokens.TextPrimary
        ghost -> TvTokens.TextSecondary
        focused -> TvTokens.TextPrimary
        else -> TvTokens.TextPrimary
    }
    val border = when {
        focused && primary -> BorderStroke(2.5.dp, Color.White)
        focused -> BorderStroke(2.dp, TvTokens.AccentBright)
        primary -> BorderStroke(1.dp, TvTokens.AccentSoft.copy(alpha = 0.35f))
        ghost -> BorderStroke(1.dp, TvTokens.BorderSubtle)
        else -> BorderStroke(1.dp, TvTokens.BorderStrong)
    }

    Surface(
        onClick = onClick,
        enabled = enabled,
        shape = RoundedCornerShape(12.dp),
        color = bgColor,
        contentColor = fgColor,
        border = border,
        modifier = modifier
            .onFocusChanged { focused = it.isFocused }
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
    ) {
        Row(
            modifier = Modifier.padding(contentPadding),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(7.dp)
        ) {
            if (icon != null) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp)
                )
            }
            Text(
                text = text,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = if (primary || focused) FontWeight.Bold else FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
fun TvFocusableChip(
    text: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    var focused by remember { mutableStateOf(false) }
    val scale by animateFloatAsState(
        targetValue = if (focused) 1.05f else 1f,
        animationSpec = tween(durationMillis = TvTokens.FOCUS_ANIM_MS),
        label = "tv_chip_scale"
    )
    val bgColor = when {
        focused -> TvTokens.Accent
        selected -> TvTokens.AccentGlow
        else -> TvTokens.SurfaceElevated
    }
    val fgColor = when {
        focused -> TvTokens.OnAccent
        selected -> TvTokens.AccentSoft
        else -> TvTokens.TextSecondary
    }
    val borderColor = when {
        focused -> Color.White
        selected -> TvTokens.AccentBright
        else -> TvTokens.BorderSubtle
    }
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(20.dp),
        color = bgColor,
        contentColor = fgColor,
        border = BorderStroke(if (focused) 2.dp else 1.dp, borderColor),
        modifier = modifier
            .onFocusChanged { focused = it.isFocused }
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = if (selected || focused) FontWeight.Bold else FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)
        )
    }
}

@Composable
fun TvWsStatusDot(
    status: TvWsStatus,
    modifier: Modifier = Modifier
) {
    val dotColor = when (status) {
        TvWsStatus.CONNECTED -> TvTokens.Success
        TvWsStatus.CONNECTING -> TvTokens.Warning
        TvWsStatus.OFFLINE -> TvTokens.Error
    }
    Box(
        modifier = modifier
            .size(8.dp)
            .clip(CircleShape)
            .background(dotColor)
    )
}

@Composable
fun TvNavRail(
    activeTab: TvTab,
    wsStatus: TvWsStatus,
    onSelectTab: (TvTab) -> Unit,
    modifier: Modifier = Modifier
) {
    Row(modifier = modifier.fillMaxHeight()) {
        Column(
            modifier = Modifier
                .width(164.dp)
                .fillMaxHeight()
                .background(
                    Brush.verticalGradient(
                        0f to TvTokens.Surface,
                        1f to TvTokens.Bg
                    )
                )
                .padding(vertical = 18.dp, horizontal = 10.dp),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 6.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(32.dp)
                            .clip(RoundedCornerShape(9.dp))
                            .background(TvTokens.Accent),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Filled.PlayArrow,
                            contentDescription = null,
                            tint = TvTokens.OnAccent,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    Column {
                        Text(
                            text = "HomeCore",
                            style = MaterialTheme.typography.titleSmall,
                            color = TvTokens.TextPrimary,
                            fontWeight = FontWeight.ExtraBold,
                            maxLines = 1
                        )
                        Text(
                            text = "TV",
                            fontSize = 9.sp,
                            letterSpacing = 1.4.sp,
                            fontWeight = FontWeight.Bold,
                            color = TvTokens.AccentSoft
                        )
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                TvTab.entries.forEach { tab ->
                    val icon = when (tab) {
                        TvTab.HOME -> Icons.Filled.Home
                        TvTab.SEARCH -> Icons.Filled.Search
                        TvTab.MOVIES -> Icons.Filled.Movie
                        TvTab.SERIES -> Icons.Filled.LiveTv
                        TvTab.CAST -> Icons.Filled.Cast
                        TvTab.SETTINGS -> Icons.Filled.Settings
                    }
                    TvNavRailItem(
                        label = tab.label,
                        icon = icon,
                        selected = activeTab == tab,
                        onClick = { onSelectTab(tab) }
                    )
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 10.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                TvWsStatusDot(status = wsStatus)
                Text(
                    text = wsStatus.label,
                    style = MaterialTheme.typography.labelSmall,
                    color = when (wsStatus) {
                        TvWsStatus.CONNECTED -> TvTokens.TextSecondary
                        TvWsStatus.CONNECTING -> TvTokens.Warning
                        TvWsStatus.OFFLINE -> TvTokens.TextMuted
                    },
                    maxLines = 1
                )
            }
        }
        Box(
            modifier = Modifier
                .width(1.dp)
                .fillMaxHeight()
                .background(Color(0x14FFFFFF))
        )
    }
}

@Composable
private fun TvNavRailItem(
    label: String,
    icon: ImageVector,
    selected: Boolean,
    onClick: () -> Unit
) {
    var focused by remember { mutableStateOf(false) }
    val scale by animateFloatAsState(
        targetValue = if (focused) 1.04f else 1f,
        animationSpec = tween(durationMillis = TvTokens.FOCUS_ANIM_MS),
        label = "tv_rail_scale"
    )
    val bgColor = when {
        focused -> TvTokens.SurfaceHover
        selected -> TvTokens.Accent.copy(alpha = 0.22f)
        else -> Color.Transparent
    }
    val contentColor = when {
        selected -> TvTokens.AccentSoft
        focused -> TvTokens.TextPrimary
        else -> TvTokens.TextMuted
    }
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(11.dp),
        color = bgColor,
        contentColor = contentColor,
        border = if (focused) BorderStroke(2.dp, TvTokens.AccentBright) else null,
        modifier = Modifier
            .fillMaxWidth()
            .onFocusChanged { focused = it.isFocused }
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 11.dp, vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                modifier = Modifier.size(18.dp)
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = if (selected || focused) FontWeight.Bold else FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
