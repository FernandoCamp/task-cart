package com.homecore.taskcart.media.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.Measurable
import androidx.compose.ui.layout.MeasureResult
import androidx.compose.ui.layout.MeasureScope
import androidx.compose.ui.node.LayoutModifierNode
import androidx.compose.ui.node.ModifierNodeElement
import androidx.compose.ui.platform.InspectorInfo
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/**
 * Google Stitch "Obsidian Cinema" + Material 3 Expressive tokens for HomeCore Media.
 */
object MediaTokens {
    val BgCanvas = Color(0xFF08090D)
    val BgObsidian = Color(0xFF0A0B0F)
    val SurfaceLow = Color(0xFF11131A)
    val SurfaceCard = Color(0xFF171923)
    val SurfaceHigh = Color(0xFF1F2230)
    val SurfaceHighest = Color(0xFF282C3D)

    val BorderSubtle = Color(0x14FFFFFF)
    val BorderStrong = Color(0x26FFFFFF)

    val AccentIndigo = Color(0xFF4F46E5)
    val AccentIndigoBright = Color(0xFF6366F1)
    val AccentSoft = Color(0x306366F1)
    val AccentTint = Color(0xFFC7D2FE)

    val TextPrimary = Color(0xFFF1F2F7)
    val TextSecondary = Color(0xFFCFD3E4)
    val TextMuted = Color(0xFF9BA2B8)

    val Success = Color(0xFF34D399)
    val Warning = Color(0xFFFBBF24)
    val Error = Color(0xFFF87171)

    const val ANIM_MS = 150
}

object MediaMotion {
    val SpringSnappy = spring<Float>(dampingRatio = 0.78f, stiffness = Spring.StiffnessMedium)
    val SpringSmooth = spring<Float>(dampingRatio = 0.85f, stiffness = Spring.StiffnessMediumLow)
    val SpringDpSmooth = spring<Dp>(dampingRatio = 0.84f, stiffness = Spring.StiffnessMediumLow)
    val SpringDpSnappy = spring<Dp>(dampingRatio = 0.78f, stiffness = Spring.StiffnessMedium)
}

fun Modifier.pressScale(
    interactionSource: InteractionSource,
    pressedScale: Float = 0.96f
): Modifier = this then PressScaleElement(interactionSource, pressedScale)

private class PressScaleElement(
    private val interactionSource: InteractionSource,
    private val pressedScale: Float
) : ModifierNodeElement<PressScaleNode>() {
    override fun create(): PressScaleNode = PressScaleNode(interactionSource, pressedScale)

    override fun update(node: PressScaleNode) {
        node.updateParams(interactionSource, pressedScale)
    }

    override fun InspectorInfo.inspectableProperties() {
        name = "pressScale"
        properties["interactionSource"] = interactionSource
        properties["pressedScale"] = pressedScale
    }

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is PressScaleElement) return false
        return interactionSource == other.interactionSource && pressedScale == other.pressedScale
    }

    override fun hashCode(): Int {
        var result = interactionSource.hashCode()
        result = 31 * result + pressedScale.hashCode()
        return result
    }
}

private class PressScaleNode(
    private var interactionSource: InteractionSource,
    private var pressedScale: Float
) : Modifier.Node(), LayoutModifierNode {
    private val scale = Animatable(1f)
    private var collectJob: Job? = null
    private var animJob: Job? = null

    override fun onAttach() {
        startCollecting()
    }

    override fun onDetach() {
        animJob?.cancel()
        animJob = null
        collectJob?.cancel()
        collectJob = null
    }

    fun updateParams(newSource: InteractionSource, newPressedScale: Float) {
        pressedScale = newPressedScale
        if (interactionSource != newSource) {
            interactionSource = newSource
            if (isAttached) {
                startCollecting()
            }
        }
    }

    private fun startCollecting() {
        collectJob?.cancel()
        animJob?.cancel()
        val source = interactionSource
        collectJob = coroutineScope.launch {
            if (scale.value != 1f) {
                scale.snapTo(1f)
            }
            var pressCount = 0
            source.interactions.collect { interaction ->
                when (interaction) {
                    is PressInteraction.Press -> pressCount++
                    is PressInteraction.Release, is PressInteraction.Cancel -> {
                        pressCount = (pressCount - 1).coerceAtLeast(0)
                    }
                }
                animJob?.cancel()
                animJob = launch {
                    scale.animateTo(
                        targetValue = if (pressCount > 0) pressedScale else 1f,
                        animationSpec = MediaMotion.SpringSnappy
                    )
                }
            }
        }
    }

    override fun MeasureScope.measure(
        measurable: Measurable,
        constraints: Constraints
    ): MeasureResult {
        val placeable = measurable.measure(constraints)
        return layout(placeable.width, placeable.height) {
            placeable.placeWithLayer(0, 0) {
                val s = scale.value
                scaleX = s
                scaleY = s
            }
        }
    }
}

private val MediaDarkColorScheme = darkColorScheme(
    primary = MediaTokens.AccentIndigoBright,
    onPrimary = Color.White,
    primaryContainer = MediaTokens.AccentIndigo,
    onPrimaryContainer = MediaTokens.AccentTint,
    secondary = MediaTokens.AccentTint,
    onSecondary = Color(0xFF1E1B4B),
    secondaryContainer = MediaTokens.AccentSoft,
    onSecondaryContainer = MediaTokens.AccentTint,
    background = MediaTokens.BgObsidian,
    onBackground = MediaTokens.TextPrimary,
    surface = MediaTokens.SurfaceLow,
    onSurface = MediaTokens.TextPrimary,
    surfaceVariant = MediaTokens.SurfaceCard,
    onSurfaceVariant = MediaTokens.TextMuted,
    surfaceContainerLowest = MediaTokens.BgCanvas,
    surfaceContainerLow = MediaTokens.SurfaceLow,
    surfaceContainer = MediaTokens.SurfaceCard,
    surfaceContainerHigh = MediaTokens.SurfaceHigh,
    surfaceContainerHighest = MediaTokens.SurfaceHighest,
    outline = Color(0xFF3F455C),
    outlineVariant = MediaTokens.BorderSubtle,
    error = MediaTokens.Error
)

private val MediaTypography = Typography(
    displaySmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.ExtraBold,
        fontSize = 32.sp,
        lineHeight = 36.sp,
        letterSpacing = (-0.5).sp
    ),
    headlineMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.ExtraBold,
        fontSize = 26.sp,
        lineHeight = 30.sp,
        letterSpacing = (-0.3).sp
    ),
    headlineSmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Bold,
        fontSize = 22.sp,
        lineHeight = 26.sp,
        letterSpacing = (-0.2).sp
    ),
    titleLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Bold,
        fontSize = 18.sp,
        lineHeight = 24.sp,
        letterSpacing = (-0.15).sp
    ),
    titleMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 15.sp,
        lineHeight = 20.sp
    ),
    titleSmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 13.5.sp,
        lineHeight = 18.sp
    ),
    bodyLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 15.sp,
        lineHeight = 22.sp
    ),
    bodyMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 13.5.sp,
        lineHeight = 19.sp
    ),
    bodySmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 12.sp,
        lineHeight = 16.sp
    ),
    labelLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 13.5.sp,
        lineHeight = 18.sp
    ),
    labelMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 12.sp,
        lineHeight = 16.sp
    ),
    labelSmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 10.5.sp,
        lineHeight = 14.sp,
        letterSpacing = 0.4.sp
    )
)

private val MediaShapes = Shapes(
    extraSmall = RoundedCornerShape(6.dp),
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(14.dp),
    large = RoundedCornerShape(20.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun MediaTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = MediaDarkColorScheme,
        typography = MediaTypography,
        shapes = MediaShapes,
        content = content
    )
}

@Composable
fun rememberShimmerBrush(): Brush {
    val transition = rememberInfiniteTransition(label = "shimmer")
    val translateAnim = transition.animateFloat(
        initialValue = 0f,
        targetValue = 900f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1100, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "shimmer_x"
    )
    return Brush.linearGradient(
        colors = listOf(
            MediaTokens.SurfaceLow,
            MediaTokens.SurfaceCard,
            MediaTokens.SurfaceHigh,
            MediaTokens.SurfaceCard,
            MediaTokens.SurfaceLow
        ),
        start = Offset(translateAnim.value - 300f, 0f),
        end = Offset(translateAnim.value, 200f)
    )
}

fun formatMediaTime(positionMs: Long): String {
    val totalSeconds = (positionMs / 1000L).coerceAtLeast(0L)
    val hours = totalSeconds / 3600L
    val minutes = (totalSeconds % 3600L) / 60L
    val seconds = totalSeconds % 60L
    return if (hours > 0L) {
        "%d:%02d:%02d".format(hours, minutes, seconds)
    } else {
        "%02d:%02d".format(minutes, seconds)
    }
}

fun formatRemainingLabel(positionMs: Long, durationMs: Long): String {
    if (durationMs <= 0L) return ""
    val remMin = ((durationMs - positionMs).coerceAtLeast(0L) / 60_000L)
    return when {
        remMin >= 60L -> "${remMin / 60L}h ${remMin % 60L}m rest."
        remMin >= 1L -> "$remMin min rest."
        else -> ""
    }
}
