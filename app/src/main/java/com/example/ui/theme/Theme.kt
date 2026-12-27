package com.example.ui.theme

import android.app.Activity
import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow

internal val AppDarkColorScheme = darkColorScheme(
    primary = DarkPrimary,
    onPrimary = DarkOnPrimary,
    primaryContainer = DarkPrimaryContainer,
    onPrimaryContainer = DarkOnPrimaryContainer,
    secondary = DarkSecondary,
    onSecondary = DarkOnSecondary,
    secondaryContainer = DarkSecondaryContainer,
    onSecondaryContainer = DarkOnSecondaryContainer,
    tertiary = DarkTertiary,
    onTertiary = DarkOnTertiary,
    tertiaryContainer = DarkTertiaryContainer,
    onTertiaryContainer = DarkOnTertiaryContainer,
    background = DarkBackground,
    onBackground = DarkOnBackground,
    surface = DarkSurface,
    onSurface = DarkOnSurface,
    surfaceVariant = DarkSurfaceVariant,
    onSurfaceVariant = DarkOnSurfaceVariant,
    surfaceContainerLowest = DarkSurfaceContainerLowest,
    surfaceContainerLow = DarkSurfaceContainerLow,
    surfaceContainer = DarkSurfaceContainer,
    surfaceContainerHigh = DarkSurfaceContainerHigh,
    surfaceContainerHighest = DarkSurfaceContainerHighest,
    outline = DarkOutline,
    outlineVariant = DarkOutlineVariant,
    error = DarkError,
    onError = DarkOnError,
    errorContainer = DarkErrorContainer,
    onErrorContainer = DarkOnErrorContainer
)

internal val AppLightColorScheme = lightColorScheme(
    primary = LightPrimary,
    onPrimary = LightOnPrimary,
    primaryContainer = LightPrimaryContainer,
    onPrimaryContainer = LightOnPrimaryContainer,
    secondary = LightSecondary,
    onSecondary = LightOnSecondary,
    secondaryContainer = LightSecondaryContainer,
    onSecondaryContainer = LightOnSecondaryContainer,
    tertiary = LightTertiary,
    onTertiary = LightOnTertiary,
    tertiaryContainer = LightTertiaryContainer,
    onTertiaryContainer = LightOnTertiaryContainer,
    background = LightBackground,
    onBackground = LightOnBackground,
    surface = LightSurface,
    onSurface = LightOnSurface,
    surfaceVariant = LightSurfaceVariant,
    onSurfaceVariant = LightOnSurfaceVariant,
    surfaceContainerLowest = LightSurfaceContainerLowest,
    surfaceContainerLow = LightSurfaceContainerLow,
    surfaceContainer = LightSurfaceContainer,
    surfaceContainerHigh = LightSurfaceContainerHigh,
    surfaceContainerHighest = LightSurfaceContainerHighest,
    outline = LightOutline,
    outlineVariant = LightOutlineVariant,
    error = LightError,
    onError = LightOnError,
    errorContainer = LightErrorContainer,
    onErrorContainer = LightOnErrorContainer
)

private val AppHighContrastDarkColorScheme = darkColorScheme(
    primary = HighContrastDarkPrimary,
    onPrimary = HighContrastDarkOnPrimary,
    primaryContainer = HighContrastDarkPrimaryContainer,
    onPrimaryContainer = HighContrastDarkOnPrimaryContainer,
    secondary = HighContrastDarkSecondary,
    onSecondary = HighContrastDarkOnSecondary,
    secondaryContainer = HighContrastDarkSecondaryContainer,
    onSecondaryContainer = HighContrastDarkOnSecondaryContainer,
    tertiary = HighContrastDarkPrimary,
    onTertiary = HighContrastDarkOnPrimary,
    tertiaryContainer = HighContrastDarkPrimaryContainer,
    onTertiaryContainer = HighContrastDarkOnPrimaryContainer,
    background = HighContrastDarkBackground,
    onBackground = HighContrastDarkOnSurface,
    surface = HighContrastDarkSurface,
    onSurface = HighContrastDarkOnSurface,
    surfaceVariant = HighContrastDarkContainer,
    onSurfaceVariant = HighContrastDarkOnSurfaceVariant,
    surfaceContainerLowest = HighContrastDarkBackground,
    surfaceContainerLow = HighContrastDarkSurface,
    surfaceContainer = HighContrastDarkContainer,
    surfaceContainerHigh = HighContrastDarkContainerHigh,
    surfaceContainerHighest = HighContrastDarkContainerHigh,
    outline = HighContrastDarkOutline,
    outlineVariant = HighContrastDarkOutlineVariant,
    error = DarkError,
    onError = DarkOnError,
    errorContainer = DarkErrorContainer,
    onErrorContainer = DarkOnErrorContainer
)

private val AppHighContrastLightColorScheme = lightColorScheme(
    primary = HighContrastLightPrimary,
    onPrimary = HighContrastLightOnPrimary,
    primaryContainer = HighContrastLightPrimaryContainer,
    onPrimaryContainer = HighContrastLightOnPrimaryContainer,
    secondary = HighContrastLightSecondary,
    onSecondary = HighContrastLightOnSecondary,
    secondaryContainer = HighContrastLightSecondaryContainer,
    onSecondaryContainer = HighContrastLightOnSecondaryContainer,
    tertiary = HighContrastLightPrimary,
    onTertiary = HighContrastLightOnPrimary,
    tertiaryContainer = HighContrastLightPrimaryContainer,
    onTertiaryContainer = HighContrastLightOnPrimaryContainer,
    background = HighContrastLightBackground,
    onBackground = HighContrastLightOnSurface,
    surface = HighContrastLightSurface,
    onSurface = HighContrastLightOnSurface,
    surfaceVariant = HighContrastLightContainer,
    onSurfaceVariant = HighContrastLightOnSurfaceVariant,
    surfaceContainerLowest = HighContrastLightBackground,
    surfaceContainerLow = HighContrastLightContainer,
    surfaceContainer = HighContrastLightContainer,
    surfaceContainerHigh = HighContrastLightContainerHigh,
    surfaceContainerHighest = HighContrastLightContainerHigh,
    outline = HighContrastLightOutline,
    outlineVariant = HighContrastLightOutlineVariant,
    error = LightError,
    onError = LightOnError,
    errorContainer = LightErrorContainer,
    onErrorContainer = LightOnErrorContainer
)

private val EmeraldLightColorScheme = lightColorScheme(
    primary = Color(0xFF0B6B46),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFCDEEE0),
    onPrimaryContainer = Color(0xFF042618),
    secondary = Color(0xFF2B5B4E),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFD9EAE4),
    onSecondaryContainer = Color(0xFF0D2820),
    tertiary = Color(0xFF7A5616),
    onTertiary = Color(0xFFFFFFFF),
    tertiaryContainer = Color(0xFFF5E6C8),
    onTertiaryContainer = Color(0xFF2A1C03),
    background = Color(0xFFF4F8F6),
    onBackground = Color(0xFF0E1B16),
    surface = Color(0xFFFFFFFF),
    onSurface = Color(0xFF0E1B16),
    surfaceVariant = Color(0xFFE3ECE7),
    onSurfaceVariant = Color(0xFF3E4F47),
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFEDF4F0),
    surfaceContainer = Color(0xFFE6EFEA),
    surfaceContainerHigh = Color(0xFFDCE8E2),
    surfaceContainerHighest = Color(0xFFD2E0D9),
    outline = Color(0xFF5D7067),
    outlineVariant = Color(0xFFC2D4CB),
    error = LightError,
    onError = LightOnError,
    errorContainer = LightErrorContainer,
    onErrorContainer = LightOnErrorContainer
)

private val EmeraldDarkColorScheme = darkColorScheme(
    primary = Color(0xFF5CD6A0),
    onPrimary = Color(0xFF032919),
    primaryContainer = Color(0xFF103A29),
    onPrimaryContainer = Color(0xFFBCEFD6),
    secondary = Color(0xFF9AC2B3),
    onSecondary = Color(0xFF0C261D),
    secondaryContainer = Color(0xFF17332A),
    onSecondaryContainer = Color(0xFFCFE8DF),
    tertiary = Color(0xFFDAB978),
    onTertiary = Color(0xFF261A04),
    tertiaryContainer = Color(0xFF332712),
    onTertiaryContainer = Color(0xFFF6E3BE),
    background = Color(0xFF081410),
    onBackground = Color(0xFFEDF5F1),
    surface = Color(0xFF0D1C17),
    onSurface = Color(0xFFEDF5F1),
    surfaceVariant = Color(0xFF162922),
    onSurfaceVariant = Color(0xFFB0C4BB),
    surfaceContainerLowest = Color(0xFF050D0A),
    surfaceContainerLow = Color(0xFF0C1A15),
    surfaceContainer = Color(0xFF11221B),
    surfaceContainerHigh = Color(0xFF182C24),
    surfaceContainerHighest = Color(0xFF20362D),
    outline = Color(0xFF5E776C),
    outlineVariant = Color(0xFF243B32),
    error = DarkError,
    onError = DarkOnError,
    errorContainer = DarkErrorContainer,
    onErrorContainer = DarkOnErrorContainer
)

private val TurquoiseLightColorScheme = lightColorScheme(
    primary = Color(0xFF006778),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFC7ECF3),
    onPrimaryContainer = Color(0xFF00232A),
    secondary = Color(0xFF2C5569),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFD9EAF2),
    onSecondaryContainer = Color(0xFF0D2430),
    tertiary = Color(0xFF36558F),
    onTertiary = Color(0xFFFFFFFF),
    tertiaryContainer = Color(0xFFDDE6F8),
    onTertiaryContainer = Color(0xFF0F2142),
    background = Color(0xFFF3F8FA),
    onBackground = Color(0xFF0D1A1F),
    surface = Color(0xFFFFFFFF),
    onSurface = Color(0xFF0D1A1F),
    surfaceVariant = Color(0xFFE2ECEF),
    onSurfaceVariant = Color(0xFF3E4E55),
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFECF4F7),
    surfaceContainer = Color(0xFFE4EEF2),
    surfaceContainerHigh = Color(0xFFDCE8ED),
    surfaceContainerHighest = Color(0xFFD2E0E6),
    outline = Color(0xFF5B6F78),
    outlineVariant = Color(0xFFC0D3DB),
    error = LightError,
    onError = LightOnError,
    errorContainer = LightErrorContainer,
    onErrorContainer = LightOnErrorContainer
)

private val TurquoiseDarkColorScheme = darkColorScheme(
    primary = Color(0xFF5AD2E6),
    onPrimary = Color(0xFF00272E),
    primaryContainer = Color(0xFF0D3842),
    onPrimaryContainer = Color(0xFFBDEFF7),
    secondary = Color(0xFF9AC0D1),
    onSecondary = Color(0xFF0C232E),
    secondaryContainer = Color(0xFF162F3B),
    onSecondaryContainer = Color(0xFFCFE6F0),
    tertiary = Color(0xFFA2BFF2),
    onTertiary = Color(0xFF0F203D),
    tertiaryContainer = Color(0xFF1C2C4A),
    onTertiaryContainer = Color(0xFFDCE7FA),
    background = Color(0xFF071318),
    onBackground = Color(0xFFECF5F8),
    surface = Color(0xFF0C1B21),
    onSurface = Color(0xFFECF5F8),
    surfaceVariant = Color(0xFF15272F),
    onSurfaceVariant = Color(0xFFADC2CA),
    surfaceContainerLowest = Color(0xFF050D10),
    surfaceContainerLow = Color(0xFF0B181E),
    surfaceContainer = Color(0xFF102028),
    surfaceContainerHigh = Color(0xFF162A33),
    surfaceContainerHighest = Color(0xFF1E343F),
    outline = Color(0xFF5D7680),
    outlineVariant = Color(0xFF223942),
    error = DarkError,
    onError = DarkOnError,
    errorContainer = DarkErrorContainer,
    onErrorContainer = DarkOnErrorContainer
)

private val RoseLightColorScheme = lightColorScheme(
    primary = Color(0xFF8E3B56),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFFBD9E3),
    onPrimaryContainer = Color(0xFF350B1A),
    secondary = Color(0xFF6B4C58),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFF0E1E7),
    onSecondaryContainer = Color(0xFF28171E),
    tertiary = Color(0xFF7D5438),
    onTertiary = Color(0xFFFFFFFF),
    tertiaryContainer = Color(0xFFF5E5DA),
    onTertiaryContainer = Color(0xFF2D190B),
    background = Color(0xFFFAF6F7),
    onBackground = Color(0xFF1F1317),
    surface = Color(0xFFFFFFFF),
    onSurface = Color(0xFF1F1317),
    surfaceVariant = Color(0xFFF1E6EA),
    onSurfaceVariant = Color(0xFF56444B),
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFF6EEF1),
    surfaceContainer = Color(0xFFF0E7EA),
    surfaceContainerHigh = Color(0xFFE9DEE2),
    surfaceContainerHighest = Color(0xFFE1D4D9),
    outline = Color(0xFF7D666F),
    outlineVariant = Color(0xFFD9C7CE),
    error = LightError,
    onError = LightOnError,
    errorContainer = LightErrorContainer,
    onErrorContainer = LightOnErrorContainer
)

private val RoseDarkColorScheme = darkColorScheme(
    primary = Color(0xFFF0A2BA),
    onPrimary = Color(0xFF3B0E1D),
    primaryContainer = Color(0xFF471F2C),
    onPrimaryContainer = Color(0xFFFFD9E4),
    secondary = Color(0xFFD4B5C0),
    onSecondary = Color(0xFF2B1820),
    secondaryContainer = Color(0xFF38232C),
    onSecondaryContainer = Color(0xFFF2DDE5),
    tertiary = Color(0xFFE5BA9E),
    onTertiary = Color(0xFF2E1A0C),
    tertiaryContainer = Color(0xFF3C281B),
    onTertiaryContainer = Color(0xFFF9E4D5),
    background = Color(0xFF160D11),
    onBackground = Color(0xFFF7EEF1),
    surface = Color(0xFF1E1317),
    onSurface = Color(0xFFF7EEF1),
    surfaceVariant = Color(0xFF2B1C22),
    onSurfaceVariant = Color(0xFFCDB9C0),
    surfaceContainerLowest = Color(0xFF0E080B),
    surfaceContainerLow = Color(0xFF1B1015),
    surfaceContainer = Color(0xFF24171C),
    surfaceContainerHigh = Color(0xFF2E1E24),
    surfaceContainerHighest = Color(0xFF38262D),
    outline = Color(0xFF836A73),
    outlineVariant = Color(0xFF3F2B33),
    error = DarkError,
    onError = DarkOnError,
    errorContainer = DarkErrorContainer,
    onErrorContainer = DarkOnErrorContainer
)

private val OceanLightColorScheme = lightColorScheme(
    primary = Color(0xFF155AA8),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFD5E5FB),
    onPrimaryContainer = Color(0xFF062040),
    secondary = Color(0xFF3D5675),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFDFE8F4),
    onSecondaryContainer = Color(0xFF142438),
    tertiary = Color(0xFF0E6973),
    onTertiary = Color(0xFFFFFFFF),
    tertiaryContainer = Color(0xFFCFECEF),
    onTertiaryContainer = Color(0xFF052429),
    background = Color(0xFFF4F7FB),
    onBackground = Color(0xFF0E1724),
    surface = Color(0xFFFFFFFF),
    onSurface = Color(0xFF0E1724),
    surfaceVariant = Color(0xFFE4EBF5),
    onSurfaceVariant = Color(0xFF424F61),
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFEEF3FA),
    surfaceContainer = Color(0xFFE7EEF7),
    surfaceContainerHigh = Color(0xFFDFE7F2),
    surfaceContainerHighest = Color(0xFFD5DFEC),
    outline = Color(0xFF607085),
    outlineVariant = Color(0xFFC5D2E3),
    error = LightError,
    onError = LightOnError,
    errorContainer = LightErrorContainer,
    onErrorContainer = LightOnErrorContainer
)

private val OceanDarkColorScheme = darkColorScheme(
    primary = Color(0xFF7CB8FF),
    onPrimary = Color(0xFF062142),
    primaryContainer = Color(0xFF123259),
    onPrimaryContainer = Color(0xFFD6E8FF),
    secondary = Color(0xFFA4BEDF),
    onSecondary = Color(0xFF112236),
    secondaryContainer = Color(0xFF1B2E45),
    onSecondaryContainer = Color(0xFFD9E6F7),
    tertiary = Color(0xFF6CD2DE),
    onTertiary = Color(0xFF042529),
    tertiaryContainer = Color(0xFF11353B),
    onTertiaryContainer = Color(0xFFCBEFF4),
    background = Color(0xFF08111D),
    onBackground = Color(0xFFEDF3FA),
    surface = Color(0xFF0E1A2B),
    onSurface = Color(0xFFEDF3FA),
    surfaceVariant = Color(0xFF18273D),
    onSurfaceVariant = Color(0xFFB0C0D6),
    surfaceContainerLowest = Color(0xFF050B14),
    surfaceContainerLow = Color(0xFF0D1726),
    surfaceContainer = Color(0xFF121F33),
    surfaceContainerHigh = Color(0xFF192840),
    surfaceContainerHighest = Color(0xFF21324D),
    outline = Color(0xFF60748E),
    outlineVariant = Color(0xFF243752),
    error = DarkError,
    onError = DarkOnError,
    errorContainer = DarkErrorContainer,
    onErrorContainer = DarkOnErrorContainer
)

private val MinimalLightColorScheme = lightColorScheme(
    primary = Color(0xFF333942),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFE2E6EC),
    onPrimaryContainer = Color(0xFF14181E),
    secondary = Color(0xFF515863),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFE8EBF0),
    onSecondaryContainer = Color(0xFF1E2228),
    tertiary = Color(0xFF5D534A),
    onTertiary = Color(0xFFFFFFFF),
    tertiaryContainer = Color(0xFFEBE6E0),
    onTertiaryContainer = Color(0xFF221D18),
    background = Color(0xFFF7F7F8),
    onBackground = Color(0xFF121316),
    surface = Color(0xFFFFFFFF),
    onSurface = Color(0xFF121316),
    surfaceVariant = Color(0xFFEBECEF),
    onSurfaceVariant = Color(0xFF474C54),
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFF3F4F6),
    surfaceContainer = Color(0xFFECEEF1),
    surfaceContainerHigh = Color(0xFFE4E6EA),
    surfaceContainerHighest = Color(0xFFDCDFE4),
    outline = Color(0xFF686E78),
    outlineVariant = Color(0xFFCCCED4),
    error = LightError,
    onError = LightOnError,
    errorContainer = LightErrorContainer,
    onErrorContainer = LightOnErrorContainer
)

private val MinimalDarkColorScheme = darkColorScheme(
    primary = Color(0xFFD2D7DF),
    onPrimary = Color(0xFF181B20),
    primaryContainer = Color(0xFF2B2F36),
    onPrimaryContainer = Color(0xFFF1F3F6),
    secondary = Color(0xFFB0B6C0),
    onSecondary = Color(0xFF1A1D22),
    secondaryContainer = Color(0xFF262A30),
    onSecondaryContainer = Color(0xFFE2E5EA),
    tertiary = Color(0xFFC4BBB1),
    onTertiary = Color(0xFF211C17),
    tertiaryContainer = Color(0xFF2E2A25),
    onTertiaryContainer = Color(0xFFEDE8E2),
    background = Color(0xFF101114),
    onBackground = Color(0xFFF2F3F5),
    surface = Color(0xFF17191D),
    onSurface = Color(0xFFF2F3F5),
    surfaceVariant = Color(0xFF23262C),
    onSurfaceVariant = Color(0xFFB8BDC7),
    surfaceContainerLowest = Color(0xFF0A0B0D),
    surfaceContainerLow = Color(0xFF14161A),
    surfaceContainer = Color(0xFF1C1E24),
    surfaceContainerHigh = Color(0xFF24272E),
    surfaceContainerHighest = Color(0xFF2D313A),
    outline = Color(0xFF6E7480),
    outlineVariant = Color(0xFF31353E),
    error = DarkError,
    onError = DarkOnError,
    errorContainer = DarkErrorContainer,
    onErrorContainer = DarkOnErrorContainer
)

fun applyAmoledBlack(scheme: ColorScheme): ColorScheme = scheme.copy(
    background = Color(0xFF000000),
    surface = Color(0xFF000000),
    surfaceContainerLowest = Color(0xFF000000),
    surfaceContainerLow = Color(0xFF09090C),
    surfaceContainer = Color(0xFF111116),
    surfaceContainerHigh = Color(0xFF18181F),
    surfaceContainerHighest = Color(0xFF21212A),
    surfaceVariant = Color(0xFF15151C),
    outlineVariant = Color(0xFF2C2C36)
)

fun buildStaticColorScheme(
    theme: AppColorTheme,
    darkTheme: Boolean,
    amoledBlack: Boolean = false,
    highContrast: Boolean = false
): ColorScheme {
    val base = when {
        highContrast -> if (darkTheme) AppHighContrastDarkColorScheme else AppHighContrastLightColorScheme
        theme == AppColorTheme.NIGHT_GOLD -> if (darkTheme) AppDarkColorScheme else AppLightColorScheme
        theme == AppColorTheme.EMERALD -> if (darkTheme) EmeraldDarkColorScheme else EmeraldLightColorScheme
        theme == AppColorTheme.TURQUOISE -> if (darkTheme) TurquoiseDarkColorScheme else TurquoiseLightColorScheme
        theme == AppColorTheme.ROSE -> if (darkTheme) RoseDarkColorScheme else RoseLightColorScheme
        theme == AppColorTheme.OCEAN -> if (darkTheme) OceanDarkColorScheme else OceanLightColorScheme
        theme == AppColorTheme.MINIMAL -> if (darkTheme) MinimalDarkColorScheme else MinimalLightColorScheme
        else -> if (darkTheme) AppDarkColorScheme else AppLightColorScheme
    }
    return if (darkTheme && amoledBlack) applyAmoledBlack(base) else base
}

data class ThemeSwatchPreview(
    val primary: Color,
    val background: Color,
    val accentContainer: Color
)

fun themePreviewSwatches(theme: AppColorTheme, darkTheme: Boolean): ThemeSwatchPreview {
    val scheme = buildStaticColorScheme(theme = theme, darkTheme = darkTheme)
    return ThemeSwatchPreview(
        primary = scheme.primary,
        background = scheme.background,
        accentContainer = scheme.primaryContainer
    )
}

object ThemeColorContrast {
    fun relativeLuminance(color: Color): Double {
        fun channel(v: Float): Double {
            val d = v.toDouble()
            return if (d <= 0.03928) d / 12.92 else ((d + 0.055) / 1.055).pow(2.4)
        }
        return 0.2126 * channel(color.red) + 0.7152 * channel(color.green) + 0.0722 * channel(color.blue)
    }

    fun contrastRatio(foreground: Color, background: Color): Double {
        val l1 = relativeLuminance(foreground)
        val l2 = relativeLuminance(background)
        val lighter = max(l1, l2)
        val darker = min(l1, l2)
        return (lighter + 0.05) / (darker + 0.05)
    }
}

val AppShapes = Shapes(
    extraSmall = RoundedCornerShape(12.dp),
    small = RoundedCornerShape(16.dp),
    medium = RoundedCornerShape(24.dp),
    large = RoundedCornerShape(28.dp),
    extraLarge = RoundedCornerShape(32.dp)
)

@Composable
fun MyApplicationTheme(
    darkTheme: Boolean? = null,
    content: @Composable () -> Unit,
) {
    val context = LocalContext.current
    ThemePreferences.ensureInitialized(context)
    val appearance by ThemePreferences.settings.collectAsStateWithLifecycle()

    val systemDark = isSystemInDarkTheme()
    val useDarkTheme = darkTheme ?: when (appearance.themeMode) {
        ThemeMode.SYSTEM -> systemDark
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
    }

    val colorScheme = when {
        appearance.highContrastEnabled -> {
            buildStaticColorScheme(
                theme = appearance.colorTheme,
                darkTheme = useDarkTheme,
                amoledBlack = appearance.amoledBlackEnabled,
                highContrast = true
            )
        }
        appearance.dynamicColorEnabled && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
            val dynamic = if (useDarkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
            if (useDarkTheme && appearance.amoledBlackEnabled) applyAmoledBlack(dynamic) else dynamic
        }
        else -> {
            buildStaticColorScheme(
                theme = appearance.colorTheme,
                darkTheme = useDarkTheme,
                amoledBlack = appearance.amoledBlackEnabled,
                highContrast = false
            )
        }
    }

    val typography = if (appearance.highContrastEnabled) {
        AppTypography.withHighContrastMinimum()
    } else {
        AppTypography
    }

    val reducedMotion = rememberSystemReducedMotion()

    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val activity = view.context as? Activity
            if (activity != null) {
                val controller = WindowCompat.getInsetsController(activity.window, view)
                controller.isAppearanceLightStatusBars = !useDarkTheme
                controller.isAppearanceLightNavigationBars = !useDarkTheme
            }
        }
    }

    CompositionLocalProvider(
        LocalReducedMotion provides reducedMotion,
        LocalHighContrastMode provides appearance.highContrastEnabled
    ) {
        MaterialTheme(
            colorScheme = colorScheme,
            shapes = AppShapes,
            typography = typography
        ) {
            CompositionLocalProvider(
                LocalContentColor provides colorScheme.onBackground,
                content = content
            )
        }
    }
}
