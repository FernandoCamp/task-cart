package com.homecore.taskcart.ui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext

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

object TaskCartTheme {
    val extraColors: TaskCartExtraColors
        @Composable get() = LocalTaskCartExtraColors.current
}

@Composable
fun resolveIsDarkTheme(mode: AppThemeMode): Boolean = when (mode) {
    AppThemeMode.DARK -> true
    AppThemeMode.LIGHT -> false
    AppThemeMode.SYSTEM -> isSystemInDarkTheme()
}

private fun buildSchemeFromTokens(
    isDark: Boolean,
    accents: AccentTokens,
    surfaces: SurfaceTokens
): ColorScheme {
    return if (isDark) {
        darkColorScheme(
            primary = accents.primary,
            onPrimary = accents.onPrimary,
            primaryContainer = accents.primaryContainer,
            onPrimaryContainer = accents.onPrimaryContainer,
            secondary = accents.secondary,
            onSecondary = accents.onSecondary,
            secondaryContainer = accents.secondaryContainer,
            onSecondaryContainer = accents.onSecondaryContainer,
            tertiary = accents.tertiary,
            onTertiary = accents.onTertiary,
            tertiaryContainer = accents.tertiaryContainer,
            onTertiaryContainer = accents.onTertiaryContainer,
            error = surfaces.error,
            onError = surfaces.onError,
            errorContainer = surfaces.errorContainer,
            onErrorContainer = surfaces.onErrorContainer,
            background = surfaces.background,
            onBackground = surfaces.onBackground,
            surface = surfaces.surface,
            onSurface = surfaces.onSurface,
            onSurfaceVariant = surfaces.onSurfaceVariant,
            surfaceContainerLowest = surfaces.surfaceContainerLowest,
            surfaceContainerLow = surfaces.surfaceContainerLow,
            surfaceContainer = surfaces.surfaceContainer,
            surfaceContainerHigh = surfaces.surfaceContainerHigh,
            surfaceContainerHighest = surfaces.surfaceContainerHighest,
            outline = surfaces.outline,
            outlineVariant = surfaces.outlineVariant
        )
    } else {
        lightColorScheme(
            primary = accents.primary,
            onPrimary = accents.onPrimary,
            primaryContainer = accents.primaryContainer,
            onPrimaryContainer = accents.onPrimaryContainer,
            secondary = accents.secondary,
            onSecondary = accents.onSecondary,
            secondaryContainer = accents.secondaryContainer,
            onSecondaryContainer = accents.onSecondaryContainer,
            tertiary = accents.tertiary,
            onTertiary = accents.onTertiary,
            tertiaryContainer = accents.tertiaryContainer,
            onTertiaryContainer = accents.onTertiaryContainer,
            error = surfaces.error,
            onError = surfaces.onError,
            errorContainer = surfaces.errorContainer,
            onErrorContainer = surfaces.onErrorContainer,
            background = surfaces.background,
            onBackground = surfaces.onBackground,
            surface = surfaces.surface,
            onSurface = surfaces.onSurface,
            onSurfaceVariant = surfaces.onSurfaceVariant,
            surfaceContainerLowest = surfaces.surfaceContainerLowest,
            surfaceContainerLow = surfaces.surfaceContainerLow,
            surfaceContainer = surfaces.surfaceContainer,
            surfaceContainerHigh = surfaces.surfaceContainerHigh,
            surfaceContainerHighest = surfaces.surfaceContainerHighest,
            outline = surfaces.outline,
            outlineVariant = surfaces.outlineVariant
        )
    }
}

@Composable
fun TaskCartTheme(
    themeConfig: ThemeConfig = ThemeConfig(),
    content: @Composable () -> Unit
) {
    val isDark = resolveIsDarkTheme(themeConfig.mode)
    val context = LocalContext.current

    val surfaces = when (themeConfig.style) {
        AppThemeStyle.MATERIAL_3 -> if (isDark) Material3DarkSurfaces else Material3LightSurfaces
        AppThemeStyle.HEARTH -> if (isDark) HearthDarkSurfaces else HearthLightSurfaces
    }

    val colorScheme = if (themeConfig.color == AppThemeColor.DYNAMIC && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        val dynamic = if (isDark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        if (themeConfig.style == AppThemeStyle.MATERIAL_3) {
            dynamic
        } else {
            val dynamicAccents = AccentTokens(
                primary = dynamic.primary,
                onPrimary = dynamic.onPrimary,
                primaryContainer = dynamic.primaryContainer,
                onPrimaryContainer = dynamic.onPrimaryContainer,
                secondary = dynamic.secondary,
                onSecondary = dynamic.onSecondary,
                secondaryContainer = dynamic.secondaryContainer,
                onSecondaryContainer = dynamic.onSecondaryContainer,
                tertiary = dynamic.tertiary,
                onTertiary = dynamic.onTertiary,
                tertiaryContainer = dynamic.tertiaryContainer,
                onTertiaryContainer = dynamic.onTertiaryContainer
            )
            buildSchemeFromTokens(isDark = isDark, accents = dynamicAccents, surfaces = surfaces)
        }
    } else {
        val accents = accentTokensFor(themeConfig.color, isDark)
        buildSchemeFromTokens(isDark = isDark, accents = accents, surfaces = surfaces)
    }

    val extraColors = if (isDark) {
        TaskCartExtraColors()
    } else {
        TaskCartExtraColors(
            success = SuccessLight,
            onSuccess = OnSuccessLight,
            successContainer = SuccessContainerLight,
            onSuccessContainer = OnSuccessContainerLight,
            warning = WarningLight,
            onWarning = OnWarningLight,
            warningContainer = WarningContainerLight,
            onWarningContainer = OnWarningContainerLight
        )
    }

    val shapes = if (themeConfig.style == AppThemeStyle.HEARTH) {
        HearthTaskCartShapes
    } else {
        Material3TaskCartShapes
    }

    val typography = if (themeConfig.style == AppThemeStyle.HEARTH) {
        HearthTypography
    } else {
        TaskCartTypography
    }

    CompositionLocalProvider(LocalTaskCartExtraColors provides extraColors) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = typography,
            shapes = shapes,
            content = content
        )
    }
}
