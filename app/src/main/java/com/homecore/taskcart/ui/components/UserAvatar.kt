package com.homecore.taskcart.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowForward
import androidx.compose.material.icons.outlined.Groups
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.homecore.taskcart.data.model.TaskCartUser

@Composable
private fun avatarColorsForUserId(userId: Long): Pair<Color, Color> {
    val scheme = MaterialTheme.colorScheme
    return when ((userId % 3L).toInt()) {
        0 -> scheme.secondaryContainer to scheme.onSecondaryContainer
        1 -> scheme.tertiaryContainer to scheme.onTertiaryContainer
        else -> scheme.primaryContainer to scheme.onPrimaryContainer
    }
}

@Composable
fun UserInitialAvatar(
    user: TaskCartUser?,
    fallbackName: String = "?",
    size: Dp = 24.dp,
    fontSize: TextUnit = 11.sp,
    contentDesc: String? = null,
    bordered: Boolean = false
) {
    val initial = user?.initial?.takeIf { it.isNotBlank() }
        ?: fallbackName.trim().take(1).uppercase().ifBlank { "?" }
    val (bg, fg) = avatarColorsForUserId(user?.id ?: 0L)
    val baseMod = Modifier
        .size(size)
        .clip(CircleShape)
        .background(bg)
        .let { m ->
            if (bordered) {
                m.border(1.dp, MaterialTheme.colorScheme.outlineVariant, CircleShape)
            } else {
                m
            }
        }
        .let { m ->
            if (contentDesc != null) m.semantics { contentDescription = contentDesc } else m
        }

    Box(
        modifier = baseMod,
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = initial,
            style = MaterialTheme.typography.labelSmall.copy(fontSize = fontSize),
            color = fg
        )
    }
}

@Composable
fun EveryoneAvatar(
    size: Dp = 24.dp,
    iconSize: Dp = 14.dp,
    contentDesc: String = "Atribuído para todo mundo"
) {
    Box(
        modifier = Modifier
            .size(size)
            .clip(CircleShape)
            .background(MaterialTheme.colorScheme.primaryContainer)
            .semantics { contentDescription = contentDesc },
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = Icons.Outlined.Groups,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onPrimaryContainer,
            modifier = Modifier.size(iconSize)
        )
    }
}

@Composable
fun AssignmentFlowBadge(
    creator: TaskCartUser?,
    assignee: TaskCartUser?,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        UserInitialAvatar(
            user = creator,
            contentDesc = "Criado por ${creator?.displayName ?: "Usuário"}",
            size = 24.dp
        )
        Icon(
            imageVector = Icons.AutoMirrored.Outlined.ArrowForward,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(14.dp)
        )
        if (assignee != null) {
            UserInitialAvatar(
                user = assignee,
                contentDesc = "Atribuído para ${assignee.displayName}",
                size = 24.dp
            )
        } else {
            EveryoneAvatar(size = 24.dp, iconSize = 14.dp)
        }
    }
}
