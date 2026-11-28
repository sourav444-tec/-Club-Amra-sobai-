package com.example.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

private val LightColorScheme = lightColorScheme(
    primary = Terracotta,
    onPrimary = Color.White,
    primaryContainer = TerracottaLight,
    onPrimaryContainer = TerracottaDark,
    secondary = DeepIndigo,
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFE3DEFA),
    onSecondaryContainer = DeepIndigo,
    tertiary = SageTeal,
    onTertiary = Color.White,
    tertiaryContainer = SageContainer,
    onTertiaryContainer = SageDeep,
    background = WarmParchment,
    onBackground = EspressoInk,
    surface = WarmParchment,
    onSurface = EspressoInk,
    surfaceVariant = SoftClay,
    onSurfaceVariant = MutedUmber,
    surfaceContainerLow = SoftClay,
    surfaceContainer = ClayCard,
    outline = WarmOutline,
    outlineVariant = Color(0xFFE5DACB),
    error = Color(0xFFBA1A1A),
    onError = Color.White
)

private val DarkColorScheme = darkColorScheme(
    primary = Color(0xFFFFB4A3),
    onPrimary = Color(0xFF631404),
    primaryContainer = TerracottaDark,
    onPrimaryContainer = TerracottaLight,
    secondary = SaffronGold,
    onSecondary = SaffronDeep,
    secondaryContainer = IndigoSurface,
    onSecondaryContainer = SaffronContainer,
    tertiary = Color(0xFF8CD5CE),
    onTertiary = SageDeep,
    tertiaryContainer = Color(0xFF14524E),
    onTertiaryContainer = SageContainer,
    background = DarkCanvas,
    onBackground = LightParchmentInk,
    surface = DarkCanvas,
    onSurface = LightParchmentInk,
    surfaceVariant = DarkSurfaceCard,
    onSurfaceVariant = Color(0xFFC9C1D8),
    surfaceContainerLow = IndigoNight,
    surfaceContainer = DarkSurfaceCard,
    outline = DarkOutline,
    outlineVariant = Color(0xFF342D4F),
    error = Color(0xFFFFB4AB),
    onError = Color(0xFF690005)
)

val MosaicShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(32.dp)
)

@Composable
fun MosaicClubTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit,
) {
    val colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme
    MaterialTheme(
        colorScheme = colorScheme,
        typography = Typography,
        shapes = MosaicShapes,
        content = content
    )
}
