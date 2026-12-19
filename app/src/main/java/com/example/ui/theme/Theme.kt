package com.example.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

private val LightColorScheme = lightColorScheme(
    primary = NusaTeal,
    onPrimary = SurfaceIvory,
    primaryContainer = NusaTealContainer,
    onPrimaryContainer = OnNusaTealContainer,
    secondary = Terracotta,
    onSecondary = SurfaceIvory,
    secondaryContainer = TerracottaContainer,
    onSecondaryContainer = OnTerracottaContainer,
    tertiary = OchreGold,
    onTertiary = SurfaceIvory,
    tertiaryContainer = OchreContainer,
    onTertiaryContainer = OnOchreContainer,
    background = AlabasterBg,
    onBackground = InkEspresso,
    surface = SurfaceIvory,
    onSurface = InkEspresso,
    surfaceVariant = SurfaceParchment,
    onSurfaceVariant = InkWarmSlate,
    surfaceContainerLowest = SurfaceIvory,
    surfaceContainerLow = SurfaceParchmentLow,
    surfaceContainer = SurfaceParchment,
    surfaceContainerHigh = SurfaceParchmentHigh,
    surfaceContainerHighest = OutlineSand,
    outline = OutlineSand,
    outlineVariant = OutlineSandSubtle,
    error = ErrorClay,
    onError = SurfaceIvory,
    errorContainer = ErrorClayContainer,
    onErrorContainer = InkEspresso
)

private val ColorOnDarkTeal = androidx.compose.ui.graphics.Color(0xFF00373A)
private val ColorOnDarkTerracotta = androidx.compose.ui.graphics.Color(0xFF471504)

private val DarkColorScheme = darkColorScheme(
    primary = DarkTeal,
    onPrimary = ColorOnDarkTeal,
    primaryContainer = DarkTealContainer,
    onPrimaryContainer = DarkOnTealContainer,
    secondary = DarkTerracotta,
    onSecondary = ColorOnDarkTerracotta,
    secondaryContainer = DarkTerracottaContainer,
    onSecondaryContainer = DarkOnTerracottaContainer,
    tertiary = DarkOchre,
    onTertiary = DarkBg,
    tertiaryContainer = DarkOchreContainer,
    onTertiaryContainer = DarkOnOchreContainer,
    background = DarkBg,
    onBackground = DarkInk,
    surface = DarkSurface,
    onSurface = DarkInk,
    surfaceVariant = DarkSurfaceHigh,
    onSurfaceVariant = DarkInkMuted,
    surfaceContainerLowest = DarkBg,
    surfaceContainerLow = DarkSurfaceLow,
    surfaceContainer = DarkSurface,
    surfaceContainerHigh = DarkSurfaceHigh,
    surfaceContainerHighest = DarkSurfaceHighest,
    outline = DarkOutline,
    outlineVariant = DarkOutlineSubtle,
    error = ErrorClayContainer,
    onError = ErrorClay
)

val SuaraNusaShapes = Shapes(
    extraSmall = RoundedCornerShape(6.dp),
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun SuaraNusaTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme

    MaterialTheme(
        colorScheme = colorScheme,
        typography = Typography,
        shapes = SuaraNusaShapes,
        content = content
    )
}
