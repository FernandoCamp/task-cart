package com.homecore.taskcart.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

@Immutable
data class TaskCartExtraColors(
    val success: Color = Success,
    val onSuccess: Color = OnSuccess,
    val successContainer: Color = SuccessContainer,
    val onSuccessContainer: Color = OnSuccessContainer,
    val warning: Color = Warning,
    val onWarning: Color = OnWarning,
    val warningContainer: Color = WarningContainer,
    val onWarningContainer: Color = OnWarningContainer
)

val LocalTaskCartExtraColors = staticCompositionLocalOf { TaskCartExtraColors() }

private val TaskCartDarkColorScheme = darkColorScheme(
    primary = Primary,
    onPrimary = OnPrimary,
    primaryContainer = PrimaryContainer,
    onPrimaryContainer = OnPrimaryContainer,
    secondary = Secondary,
    onSecondary = OnSecondary,
    secondaryContainer = SecondaryContainer,
    onSecondaryContainer = OnSecondaryContainer,
    tertiary = Tertiary,
    onTertiary = OnTertiary,
    tertiaryContainer = TertiaryContainer,
    onTertiaryContainer = OnTertiaryContainer,
    error = ErrorColor,
    onError = OnErrorColor,
    errorContainer = ErrorContainerColor,
    onErrorContainer = OnErrorContainerColor,
    background = SurfaceDark,
    onBackground = OnSurfaceDark,
    surface = SurfaceDark,
    onSurface = OnSurfaceDark,
    onSurfaceVariant = OnSurfaceVariantDark,
    surfaceContainerLowest = SurfaceDark,
    surfaceContainerLow = SurfaceContainerLow,
    surfaceContainer = SurfaceContainer,
    surfaceContainerHigh = SurfaceContainerHigh,
    surfaceContainerHighest = SurfaceContainerHighest,
    outline = OutlineDark,
    outlineVariant = OutlineVariantDark
)

object TaskCartTheme {
    val extraColors: TaskCartExtraColors
        @Composable get() = LocalTaskCartExtraColors.current
}

@Composable
fun TaskCartTheme(content: @Composable () -> Unit) {
    CompositionLocalProvider(LocalTaskCartExtraColors provides TaskCartExtraColors()) {
        MaterialTheme(
            colorScheme = TaskCartDarkColorScheme,
            typography = TaskCartTypography,
            content = content
        )
    }
}
