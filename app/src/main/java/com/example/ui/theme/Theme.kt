package com.example.ui.theme

import android.app.Activity
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat

enum class ThemeMode(val key: String) {
    SYSTEM("system"),
    LIGHT("light"),
    DARK("dark");

    companion object {
        fun fromKey(key: String?): ThemeMode =
            entries.firstOrNull { it.key == key } ?: SYSTEM
    }
}

@Immutable
data class HangulExtendedColors(
    val ratingAgain: Color,
    val ratingHard: Color,
    val ratingGood: Color,
    val ratingEasy: Color,
    val masteryRed: Color,
    val masteryYellow: Color,
    val masteryGreen: Color,
    val sealRed: Color,
    val sealGold: Color,
    val strokeInk: Color,
    val strokeGuide: Color,
    val strokeActive: Color,
    val gridLine: Color
)

private val LightExtendedColors = HangulExtendedColors(
    ratingAgain = RatingAgainLight,
    ratingHard = RatingHardLight,
    ratingGood = RatingGoodLight,
    ratingEasy = RatingEasyLight,
    masteryRed = MasteryRedLight,
    masteryYellow = MasteryYellowLight,
    masteryGreen = MasteryGreenLight,
    sealRed = VermilionSecondaryLight,
    sealGold = OchreTertiaryLight,
    strokeInk = Color(0xFF19201E),
    strokeGuide = Color(0xFFD5CFC1),
    strokeActive = Color(0xFF1F6357),
    gridLine = Color(0xFFE0D9CA)
)

private val DarkExtendedColors = HangulExtendedColors(
    ratingAgain = RatingAgainDark,
    ratingHard = RatingHardDark,
    ratingGood = RatingGoodDark,
    ratingEasy = RatingEasyDark,
    masteryRed = MasteryRedDark,
    masteryYellow = MasteryYellowDark,
    masteryGreen = MasteryGreenDark,
    sealRed = VermilionSecondaryDark,
    sealGold = OchreTertiaryDark,
    strokeInk = Color(0xFFEAECE7),
    strokeGuide = Color(0xFF31403C),
    strokeActive = Color(0xFF72CCB8),
    gridLine = Color(0xFF283531)
)

val LocalHangulColors = staticCompositionLocalOf { LightExtendedColors }

private val LightColorScheme = lightColorScheme(
    primary = CeladonPrimaryLight,
    onPrimary = CeladonOnPrimaryLight,
    primaryContainer = CeladonPrimaryContainerLight,
    onPrimaryContainer = CeladonOnPrimaryContainerLight,
    secondary = VermilionSecondaryLight,
    onSecondary = VermilionOnSecondaryLight,
    secondaryContainer = VermilionSecondaryContainerLight,
    onSecondaryContainer = VermilionOnSecondaryContainerLight,
    tertiary = OchreTertiaryLight,
    onTertiary = OchreOnTertiaryLight,
    tertiaryContainer = OchreTertiaryContainerLight,
    onTertiaryContainer = OchreOnTertiaryContainerLight,
    background = HanjiBackgroundLight,
    onBackground = SumiOnSurfaceLight,
    surface = HanjiSurfaceLight,
    onSurface = SumiOnSurfaceLight,
    surfaceVariant = HanjiSurfaceVariantLight,
    onSurfaceVariant = SumiOnSurfaceVariantLight,
    surfaceContainerLow = HanjiSurfaceContainerLowLight,
    surfaceContainer = HanjiSurfaceContainerLight,
    surfaceContainerHigh = HanjiSurfaceContainerHighLight,
    outline = CeladonOutlineLight,
    outlineVariant = CeladonOutlineVariantLight,
    error = VermilionSecondaryLight,
    onError = VermilionOnSecondaryLight
)

private val DarkColorScheme = darkColorScheme(
    primary = CeladonPrimaryDark,
    onPrimary = CeladonOnPrimaryDark,
    primaryContainer = CeladonPrimaryContainerDark,
    onPrimaryContainer = CeladonOnPrimaryContainerDark,
    secondary = VermilionSecondaryDark,
    onSecondary = VermilionOnSecondaryDark,
    secondaryContainer = VermilionSecondaryContainerDark,
    onSecondaryContainer = VermilionOnSecondaryContainerDark,
    tertiary = OchreTertiaryDark,
    onTertiary = OchreOnTertiaryDark,
    tertiaryContainer = OchreTertiaryContainerDark,
    onTertiaryContainer = OchreOnTertiaryContainerDark,
    background = SumiBackgroundDark,
    onBackground = HanjiOnSurfaceDark,
    surface = SumiSurfaceDark,
    onSurface = HanjiOnSurfaceDark,
    surfaceVariant = SumiSurfaceVariantDark,
    onSurfaceVariant = HanjiOnSurfaceVariantDark,
    surfaceContainerLow = SumiSurfaceContainerLowDark,
    surfaceContainer = SumiSurfaceContainerDark,
    surfaceContainerHigh = SumiSurfaceContainerHighDark,
    outline = CeladonOutlineDark,
    outlineVariant = CeladonOutlineVariantDark,
    error = VermilionSecondaryDark,
    onError = VermilionOnSecondaryDark
)

val HangulInkShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(18.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(32.dp)
)

@Composable
fun HangulInkTheme(
    themeMode: ThemeMode = ThemeMode.SYSTEM,
    content: @Composable () -> Unit
) {
    val isDark = when (themeMode) {
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
    }

    val colorScheme = if (isDark) DarkColorScheme else LightColorScheme
    val extendedColors = if (isDark) DarkExtendedColors else LightExtendedColors

    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window
            if (window != null) {
                WindowCompat.getInsetsController(window, view).isAppearanceLightStatusBars = !isDark
                WindowCompat.getInsetsController(window, view).isAppearanceLightNavigationBars = !isDark
            }
        }
    }

    CompositionLocalProvider(LocalHangulColors provides extendedColors) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = HangulInkTypography,
            shapes = HangulInkShapes,
            content = content
        )
    }
}
