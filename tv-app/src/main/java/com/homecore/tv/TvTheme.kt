package com.homecore.tv

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

object TvTokens {
    val Bg = Color(0xFF0A0B0F)
    val Surface = Color(0xFF11131A)
    val SurfaceElevated = Color(0xFF171923)
    val SurfaceHover = Color(0xFF222536)
    val BorderSubtle = Color(0x1FFFFFFF)
    val BorderStrong = Color(0x38FFFFFF)

    val Accent = Color(0xFF4F46E5)
    val AccentBright = Color(0xFF6366F1)
    val AccentSoft = Color(0xFFC7D2FE)
    val AccentGlow = Color(0x386366F1)
    val OnAccent = Color(0xFFFFFFFF)

    val TextPrimary = Color(0xFFF8FAFC)
    val TextSecondary = Color(0xFFCBD5E1)
    val TextMuted = Color(0xFF9CA3AF)

    val Success = Color(0xFF34D399)
    val Warning = Color(0xFFFBBF24)
    val Error = Color(0xFFF87171)

    const val FOCUS_ANIM_MS = 120
}

private val TvDarkColorScheme = darkColorScheme(
    primary = TvTokens.Accent,
    onPrimary = TvTokens.OnAccent,
    primaryContainer = TvTokens.AccentGlow,
    onPrimaryContainer = TvTokens.AccentSoft,
    secondary = TvTokens.AccentSoft,
    onSecondary = Color(0xFF1E1B4B),
    secondaryContainer = TvTokens.AccentGlow,
    onSecondaryContainer = TvTokens.AccentSoft,
    background = TvTokens.Bg,
    onBackground = TvTokens.TextPrimary,
    surface = TvTokens.Surface,
    onSurface = TvTokens.TextPrimary,
    surfaceVariant = TvTokens.SurfaceElevated,
    onSurfaceVariant = TvTokens.TextMuted,
    surfaceContainerLowest = TvTokens.Bg,
    surfaceContainerLow = TvTokens.Surface,
    surfaceContainer = TvTokens.SurfaceElevated,
    surfaceContainerHigh = TvTokens.SurfaceHover,
    surfaceContainerHighest = TvTokens.SurfaceHover,
    outline = Color(0xFF3F455C),
    outlineVariant = TvTokens.BorderSubtle,
    error = TvTokens.Error
)

private val TvTypography = Typography(
    displaySmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.ExtraBold,
        fontSize = 28.sp,
        lineHeight = 32.sp,
        letterSpacing = (-0.4).sp
    ),
    headlineMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Bold,
        fontSize = 22.sp,
        lineHeight = 26.sp,
        letterSpacing = (-0.25).sp
    ),
    headlineSmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Bold,
        fontSize = 18.sp,
        lineHeight = 22.sp
    ),
    titleLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Bold,
        fontSize = 16.sp,
        lineHeight = 21.sp
    ),
    titleMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 13.5.sp,
        lineHeight = 18.sp
    ),
    titleSmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 12.sp,
        lineHeight = 16.sp
    ),
    bodyLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 13.5.sp,
        lineHeight = 19.sp
    ),
    bodyMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 12.sp,
        lineHeight = 16.5.sp
    ),
    bodySmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 10.5.sp,
        lineHeight = 14.sp
    ),
    labelLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 12.5.sp,
        lineHeight = 16.sp
    ),
    labelMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 11.sp,
        lineHeight = 14.sp
    ),
    labelSmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 10.sp,
        lineHeight = 13.sp,
        letterSpacing = 0.3.sp
    )
)

private val TvShapes = Shapes(
    extraSmall = RoundedCornerShape(6.dp),
    small = RoundedCornerShape(8.dp),
    medium = RoundedCornerShape(12.dp),
    large = RoundedCornerShape(16.dp),
    extraLarge = RoundedCornerShape(22.dp)
)

@Composable
fun TvTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = TvDarkColorScheme,
        typography = TvTypography,
        shapes = TvShapes,
        content = content
    )
}
