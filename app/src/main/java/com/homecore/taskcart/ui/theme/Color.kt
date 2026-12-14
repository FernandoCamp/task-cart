package com.homecore.taskcart.ui.theme

import androidx.compose.ui.graphics.Color

// Shared semantic accents
val Success = Color(0xFF8DD8A1)
val OnSuccess = Color(0xFF00391B)
val SuccessContainer = Color(0xFF00522B)
val OnSuccessContainer = Color(0xFFA8F5BC)

val Warning = Color(0xFFF5BF48)
val OnWarning = Color(0xFF402D00)
val WarningContainer = Color(0xFF5C4200)
val OnWarningContainer = Color(0xFFFFDF99)

val SuccessLight = Color(0xFF1F6E3D)
val OnSuccessLight = Color(0xFFFFFFFF)
val SuccessContainerLight = Color(0xFFC8F3D4)
val OnSuccessContainerLight = Color(0xFF00210D)

val WarningLight = Color(0xFF855400)
val OnWarningLight = Color(0xFFFFFFFF)
val WarningContainerLight = Color(0xFFFFE0A6)
val OnWarningContainerLight = Color(0xFF2B1800)

// Keep legacy top-level names for compatibility
val Primary = Color(0xFFD0BCFF)
val OnPrimary = Color(0xFF381E72)
val PrimaryContainer = Color(0xFF4F378B)
val OnPrimaryContainer = Color(0xFFEADDFF)
val Secondary = Color(0xFFCCC2DC)
val OnSecondary = Color(0xFF332D41)
val SecondaryContainer = Color(0xFF4A4458)
val OnSecondaryContainer = Color(0xFFE8DEF8)
val Tertiary = Color(0xFFEFB8C8)
val OnTertiary = Color(0xFF492532)
val TertiaryContainer = Color(0xFF633B48)
val OnTertiaryContainer = Color(0xFFFFD8E4)
val ErrorColor = Color(0xFFF2B8B5)
val OnErrorColor = Color(0xFF601410)
val ErrorContainerColor = Color(0xFF8C1D18)
val OnErrorContainerColor = Color(0xFFF9DEDC)
val SurfaceDark = Color(0xFF141218)
val OnSurfaceDark = Color(0xFFE6E0E9)
val OnSurfaceVariantDark = Color(0xFFCAC4D0)
val SurfaceContainerLow = Color(0xFF1D1B20)
val SurfaceContainer = Color(0xFF211F26)
val SurfaceContainerHigh = Color(0xFF2B2930)
val SurfaceContainerHighest = Color(0xFF36343B)
val OutlineDark = Color(0xFF938F99)
val OutlineVariantDark = Color(0xFF49454F)

data class SurfaceTokens(
    val background: Color,
    val onBackground: Color,
    val surface: Color,
    val onSurface: Color,
    val onSurfaceVariant: Color,
    val surfaceContainerLowest: Color,
    val surfaceContainerLow: Color,
    val surfaceContainer: Color,
    val surfaceContainerHigh: Color,
    val surfaceContainerHighest: Color,
    val outline: Color,
    val outlineVariant: Color,
    val error: Color,
    val onError: Color,
    val errorContainer: Color,
    val onErrorContainer: Color
)

data class AccentTokens(
    val primary: Color,
    val onPrimary: Color,
    val primaryContainer: Color,
    val onPrimaryContainer: Color,
    val secondary: Color,
    val onSecondary: Color,
    val secondaryContainer: Color,
    val onSecondaryContainer: Color,
    val tertiary: Color,
    val onTertiary: Color,
    val tertiaryContainer: Color,
    val onTertiaryContainer: Color
)

val Material3DarkSurfaces = SurfaceTokens(
    background = Color(0xFF141218),
    onBackground = Color(0xFFE6E0E9),
    surface = Color(0xFF141218),
    onSurface = Color(0xFFE6E0E9),
    onSurfaceVariant = Color(0xFFCAC4D0),
    surfaceContainerLowest = Color(0xFF0F0D13),
    surfaceContainerLow = Color(0xFF1D1B20),
    surfaceContainer = Color(0xFF211F26),
    surfaceContainerHigh = Color(0xFF2B2930),
    surfaceContainerHighest = Color(0xFF36343B),
    outline = Color(0xFF938F99),
    outlineVariant = Color(0xFF49454F),
    error = Color(0xFFF2B8B5),
    onError = Color(0xFF601410),
    errorContainer = Color(0xFF8C1D18),
    onErrorContainer = Color(0xFFF9DEDC)
)

val Material3LightSurfaces = SurfaceTokens(
    background = Color(0xFFFEF7FF),
    onBackground = Color(0xFF1D1B20),
    surface = Color(0xFFFEF7FF),
    onSurface = Color(0xFF1D1B20),
    onSurfaceVariant = Color(0xFF49454F),
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFF7F2FA),
    surfaceContainer = Color(0xFFF3EDF7),
    surfaceContainerHigh = Color(0xFFECE6F0),
    surfaceContainerHighest = Color(0xFFE6E0E9),
    outline = Color(0xFF79747E),
    outlineVariant = Color(0xFFCAC4D0),
    error = Color(0xFFB3261E),
    onError = Color(0xFFFFFFFF),
    errorContainer = Color(0xFFF9DEDC),
    onErrorContainer = Color(0xFF410E0B)
)

val HearthDarkSurfaces = SurfaceTokens(
    background = Color(0xFF191512),
    onBackground = Color(0xFFF3EAE0),
    surface = Color(0xFF191512),
    onSurface = Color(0xFFF3EAE0),
    onSurfaceVariant = Color(0xFFCBBFB3),
    surfaceContainerLowest = Color(0xFF130F0D),
    surfaceContainerLow = Color(0xFF221D19),
    surfaceContainer = Color(0xFF29231E),
    surfaceContainerHigh = Color(0xFF332B25),
    surfaceContainerHighest = Color(0xFF3E352E),
    outline = Color(0xFF9A8D80),
    outlineVariant = Color(0xFF4F443B),
    error = Color(0xFFF5B4A8),
    onError = Color(0xFF601910),
    errorContainer = Color(0xFF87291E),
    onErrorContainer = Color(0xFFFFDAD4)
)

val HearthLightSurfaces = SurfaceTokens(
    background = Color(0xFFFAF6F0),
    onBackground = Color(0xFF241C16),
    surface = Color(0xFFFAF6F0),
    onSurface = Color(0xFF241C16),
    onSurfaceVariant = Color(0xFF5E5248),
    surfaceContainerLowest = Color(0xFFFFFCF8),
    surfaceContainerLow = Color(0xFFF5EFE6),
    surfaceContainer = Color(0xFFEFE8DC),
    surfaceContainerHigh = Color(0xFFE8DFD0),
    surfaceContainerHighest = Color(0xFFDFD4C2),
    outline = Color(0xFF8B7E72),
    outlineVariant = Color(0xFFD5C8B8),
    error = Color(0xFFBA2B1D),
    onError = Color(0xFFFFFFFF),
    errorContainer = Color(0xFFFFDAD4),
    onErrorContainer = Color(0xFF410903)
)

fun accentTokensFor(color: AppThemeColor, isDark: Boolean): AccentTokens {
    return when (color) {
        AppThemeColor.DYNAMIC,
        AppThemeColor.VIOLET -> if (isDark) {
            AccentTokens(
                primary = Color(0xFFD0BCFF),
                onPrimary = Color(0xFF381E72),
                primaryContainer = Color(0xFF4F378B),
                onPrimaryContainer = Color(0xFFEADDFF),
                secondary = Color(0xFFCCC2DC),
                onSecondary = Color(0xFF332D41),
                secondaryContainer = Color(0xFF4A4458),
                onSecondaryContainer = Color(0xFFE8DEF8),
                tertiary = Color(0xFFEFB8C8),
                onTertiary = Color(0xFF492532),
                tertiaryContainer = Color(0xFF633B48),
                onTertiaryContainer = Color(0xFFFFD8E4)
            )
        } else {
            AccentTokens(
                primary = Color(0xFF6750A4),
                onPrimary = Color(0xFFFFFFFF),
                primaryContainer = Color(0xFFEADDFF),
                onPrimaryContainer = Color(0xFF21005D),
                secondary = Color(0xFF625B71),
                onSecondary = Color(0xFFFFFFFF),
                secondaryContainer = Color(0xFFE8DEF8),
                onSecondaryContainer = Color(0xFF1D192B),
                tertiary = Color(0xFF7D5260),
                onTertiary = Color(0xFFFFFFFF),
                tertiaryContainer = Color(0xFFFFD8E4),
                onTertiaryContainer = Color(0xFF31111D)
            )
        }

        AppThemeColor.TERRACOTTA -> if (isDark) {
            AccentTokens(
                primary = Color(0xFFFFB59D),
                onPrimary = Color(0xFF5D1D08),
                primaryContainer = Color(0xFF85351A),
                onPrimaryContainer = Color(0xFFFFDBD0),
                secondary = Color(0xFFA7D4B4),
                onSecondary = Color(0xFF153824),
                secondaryContainer = Color(0xFF2C4F39),
                onSecondaryContainer = Color(0xFFC2F0CF),
                tertiary = Color(0xFFF3C66E),
                onTertiary = Color(0xFF422C00),
                tertiaryContainer = Color(0xFF5E4100),
                onTertiaryContainer = Color(0xFFFFE0A2)
            )
        } else {
            AccentTokens(
                primary = Color(0xFFC85A32),
                onPrimary = Color(0xFFFFFFFF),
                primaryContainer = Color(0xFFFFDBD0),
                onPrimaryContainer = Color(0xFF3E1002),
                secondary = Color(0xFF4F7B62),
                onSecondary = Color(0xFFFFFFFF),
                secondaryContainer = Color(0xFFD0EAD9),
                onSecondaryContainer = Color(0xFF0E2C1B),
                tertiary = Color(0xFFA87018),
                onTertiary = Color(0xFFFFFFFF),
                tertiaryContainer = Color(0xFFFFE3B0),
                onTertiaryContainer = Color(0xFF331F00)
            )
        }

        AppThemeColor.SAGE -> if (isDark) {
            AccentTokens(
                primary = Color(0xFFA4D6B4),
                onPrimary = Color(0xFF0E3820),
                primaryContainer = Color(0xFF265037),
                onPrimaryContainer = Color(0xFFC0F2CF),
                secondary = Color(0xFFF0BEAA),
                onSecondary = Color(0xFF4B2518),
                secondaryContainer = Color(0xFF663B2C),
                onSecondaryContainer = Color(0xFFFFDBD0),
                tertiary = Color(0xFFE7C77A),
                onTertiary = Color(0xFF3D2E00),
                tertiaryContainer = Color(0xFF584304),
                onTertiaryContainer = Color(0xFFFFE199)
            )
        } else {
            AccentTokens(
                primary = Color(0xFF3D6F52),
                onPrimary = Color(0xFFFFFFFF),
                primaryContainer = Color(0xFFC6ECD2),
                onPrimaryContainer = Color(0xFF052915),
                secondary = Color(0xFF9C533B),
                onSecondary = Color(0xFFFFFFFF),
                secondaryContainer = Color(0xFFFFDBD0),
                onSecondaryContainer = Color(0xFF381207),
                tertiary = Color(0xFF866316),
                onTertiary = Color(0xFFFFFFFF),
                tertiaryContainer = Color(0xFFFFE29E),
                onTertiaryContainer = Color(0xFF291C00)
            )
        }

        AppThemeColor.OCEAN -> if (isDark) {
            AccentTokens(
                primary = Color(0xFF98CEFF),
                onPrimary = Color(0xFF003352),
                primaryContainer = Color(0xFF0C4B73),
                onPrimaryContainer = Color(0xFFCFE6FF),
                secondary = Color(0xFFB3CBD9),
                onSecondary = Color(0xFF1D3340),
                secondaryContainer = Color(0xFF344A57),
                onSecondaryContainer = Color(0xFFCFE7F5),
                tertiary = Color(0xFF9ED5CB),
                onTertiary = Color(0xFF093731),
                tertiaryContainer = Color(0xFF214E47),
                onTertiaryContainer = Color(0xFFB9F2E7)
            )
        } else {
            AccentTokens(
                primary = Color(0xFF22638F),
                onPrimary = Color(0xFFFFFFFF),
                primaryContainer = Color(0xFFD0E6FA),
                onPrimaryContainer = Color(0xFF001E33),
                secondary = Color(0xFF4B6372),
                onSecondary = Color(0xFFFFFFFF),
                secondaryContainer = Color(0xFFD1E7F6),
                onSecondaryContainer = Color(0xFF071E2A),
                tertiary = Color(0xFF2A6A62),
                onTertiary = Color(0xFFFFFFFF),
                tertiaryContainer = Color(0xFFB5EDE4),
                onTertiaryContainer = Color(0xFF02211D)
            )
        }

        AppThemeColor.HONEY -> if (isDark) {
            AccentTokens(
                primary = Color(0xFFF6C262),
                onPrimary = Color(0xFF432C00),
                primaryContainer = Color(0xFF614100),
                onPrimaryContainer = Color(0xFFFFDFAA),
                secondary = Color(0xFFDEC39B),
                onSecondary = Color(0xFF3E2E14),
                secondaryContainer = Color(0xFF564428),
                onSecondaryContainer = Color(0xFFFBDFA9),
                tertiary = Color(0xFFF0B296),
                onTertiary = Color(0xFF4C210F),
                tertiaryContainer = Color(0xFF673722),
                onTertiaryContainer = Color(0xFFFFDBCC)
            )
        } else {
            AccentTokens(
                primary = Color(0xFFA96E0B),
                onPrimary = Color(0xFFFFFFFF),
                primaryContainer = Color(0xFFFFE1AD),
                onPrimaryContainer = Color(0xFF2F1D00),
                secondary = Color(0xFF6D5A3D),
                onSecondary = Color(0xFFFFFFFF),
                secondaryContainer = Color(0xFFF6DFBD),
                onSecondaryContainer = Color(0xFF251A07),
                tertiary = Color(0xFFA25236),
                onTertiary = Color(0xFFFFFFFF),
                tertiaryContainer = Color(0xFFFFDBC9),
                onTertiaryContainer = Color(0xFF381003)
            )
        }

        AppThemeColor.ROSE -> if (isDark) {
            AccentTokens(
                primary = Color(0xFFFFB2C3),
                onPrimary = Color(0xFF5F112A),
                primaryContainer = Color(0xFF7D2A42),
                onPrimaryContainer = Color(0xFFFFD9E1),
                secondary = Color(0xFFE3BDC6),
                onSecondary = Color(0xFF432930),
                secondaryContainer = Color(0xFF5B3F46),
                onSecondaryContainer = Color(0xFFFFD9E1),
                tertiary = Color(0xFFF3BA9A),
                onTertiary = Color(0xFF4D2612),
                tertiaryContainer = Color(0xFF673B25),
                onTertiaryContainer = Color(0xFFFFDBCA)
            )
        } else {
            AccentTokens(
                primary = Color(0xFFAD3B5B),
                onPrimary = Color(0xFFFFFFFF),
                primaryContainer = Color(0xFFFFD9E2),
                onPrimaryContainer = Color(0xFF3E0018),
                secondary = Color(0xFF75575F),
                onSecondary = Color(0xFFFFFFFF),
                secondaryContainer = Color(0xFFFFD9E2),
                onSecondaryContainer = Color(0xFF2B151C),
                tertiary = Color(0xFF8C5535),
                onTertiary = Color(0xFFFFFFFF),
                tertiaryContainer = Color(0xFFFFDBC8),
                onTertiaryContainer = Color(0xFF331302)
            )
        }
    }
}
