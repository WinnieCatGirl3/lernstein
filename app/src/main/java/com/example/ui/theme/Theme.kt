package com.example.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.shape.RoundedCornerShape

@Immutable
data class BrickSemanticColors(
    val notLearnedFill: Color,
    val notLearnedBevel: Color,
    val notLearnedAccent: Color,
    val notLearnedText: Color,
    val inProgressFill: Color,
    val inProgressBevel: Color,
    val inProgressAccent: Color,
    val inProgressText: Color,
    val masteredFill: Color,
    val masteredBevel: Color,
    val masteredAccent: Color,
    val masteredText: Color,
    val mortarBackground: Color
)

private val LightBrickColors = BrickSemanticColors(
    notLearnedFill = BrickNotLearnedFillLight,
    notLearnedBevel = BrickNotLearnedBevelLight,
    notLearnedAccent = BrickNotLearnedAccentLight,
    notLearnedText = BrickNotLearnedTextLight,
    inProgressFill = BrickInProgressFillLight,
    inProgressBevel = BrickInProgressBevelLight,
    inProgressAccent = BrickInProgressAccentLight,
    inProgressText = BrickInProgressTextLight,
    masteredFill = BrickMasteredFillLight,
    masteredBevel = BrickMasteredBevelLight,
    masteredAccent = BrickMasteredAccentLight,
    masteredText = BrickMasteredTextLight,
    mortarBackground = WarmMortar
)

private val DarkBrickColors = BrickSemanticColors(
    notLearnedFill = BrickNotLearnedFillDark,
    notLearnedBevel = BrickNotLearnedBevelDark,
    notLearnedAccent = BrickNotLearnedAccentDark,
    notLearnedText = BrickNotLearnedTextDark,
    inProgressFill = BrickInProgressFillDark,
    inProgressBevel = BrickInProgressBevelDark,
    inProgressAccent = BrickInProgressAccentDark,
    inProgressText = BrickInProgressTextDark,
    masteredFill = BrickMasteredFillDark,
    masteredBevel = BrickMasteredBevelDark,
    masteredAccent = BrickMasteredAccentDark,
    masteredText = BrickMasteredTextDark,
    mortarBackground = NightElevated
)

val LocalBrickColors = staticCompositionLocalOf { LightBrickColors }

private val LightColorScheme = lightColorScheme(
    primary = TerracottaPrimary,
    onPrimary = Color.White,
    primaryContainer = TerracottaContainer,
    onPrimaryContainer = DeepTerracotta,
    secondary = CobaltSecondary,
    onSecondary = Color.White,
    secondaryContainer = CobaltContainer,
    onSecondaryContainer = SlateInk,
    background = SandstoneCanvas,
    onBackground = SlateInk,
    surface = AlabasterCard,
    onSurface = SlateInk,
    surfaceVariant = WarmMortar,
    onSurfaceVariant = MutedSlate,
    outline = OutlineStone,
    error = BrickNotLearnedAccentLight,
    onError = Color.White
)

private val DarkColorScheme = darkColorScheme(
    primary = NightTerracotta,
    onPrimary = NightSlateBg,
    primaryContainer = NightTerracottaContainer,
    onPrimaryContainer = NightText,
    secondary = NightCobalt,
    onSecondary = NightSlateBg,
    secondaryContainer = NightCobaltContainer,
    onSecondaryContainer = NightText,
    background = NightSlateBg,
    onBackground = NightText,
    surface = NightCard,
    onSurface = NightText,
    surfaceVariant = NightElevated,
    onSurfaceVariant = NightMuted,
    outline = NightOutline,
    error = BrickNotLearnedAccentDark,
    onError = NightSlateBg
)

private val LernsteinShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun LernsteinTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme
    val brickColors = if (darkTheme) DarkBrickColors else LightBrickColors

    CompositionLocalProvider(LocalBrickColors provides brickColors) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = LernsteinTypography,
            shapes = LernsteinShapes,
            content = content
        )
    }
}
