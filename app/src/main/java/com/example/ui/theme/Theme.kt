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

enum class ThemeMode {
    DARK,
    LIGHT,
    SYSTEM
}

private val HaDarkColorScheme = darkColorScheme(
    primary = SignalEmerald,
    onPrimary = Color(0xFF022C22),
    primaryContainer = SignalEmeraldContainerDark,
    onPrimaryContainer = Color(0xFFA7F3D0),
    secondary = TelecomCobalt,
    onSecondary = Color.White,
    secondaryContainer = TelecomCobaltContainerDark,
    onSecondaryContainer = Color(0xFFDBEAFE),
    tertiary = SimAmber,
    onTertiary = Color(0xFF271700),
    tertiaryContainer = SimAmberContainerDark,
    onTertiaryContainer = Color(0xFFFEF3C7),
    background = ObsidianBg,
    onBackground = ObsidianOnSurface,
    surface = ObsidianSurface,
    onSurface = ObsidianOnSurface,
    surfaceVariant = ObsidianElevated,
    onSurfaceVariant = ObsidianOnSurfaceMuted,
    surfaceContainerLowest = ObsidianBg,
    surfaceContainerLow = ObsidianSurface,
    surfaceContainer = ObsidianElevated,
    surfaceContainerHigh = ObsidianSurfaceHighest,
    outline = ObsidianOutline,
    error = CrimsonAlert,
    onError = Color.White,
    errorContainer = CrimsonAlertContainerDark,
    onErrorContainer = Color(0xFFFECACA)
)

private val HaLightColorScheme = lightColorScheme(
    primary = SignalEmeraldDeep,
    onPrimary = Color.White,
    primaryContainer = SignalEmeraldContainerLight,
    onPrimaryContainer = Color(0xFF064E3B),
    secondary = TelecomCobaltDeep,
    onSecondary = Color.White,
    secondaryContainer = TelecomCobaltContainerLight,
    onSecondaryContainer = Color(0xFF1E3A8A),
    tertiary = SimAmberDeep,
    onTertiary = Color.White,
    tertiaryContainer = SimAmberContainerLight,
    onTertiaryContainer = Color(0xFF78350F),
    background = PorcelainBg,
    onBackground = PorcelainOnSurface,
    surface = PorcelainSurface,
    onSurface = PorcelainOnSurface,
    surfaceVariant = PorcelainElevated,
    onSurfaceVariant = PorcelainOnSurfaceMuted,
    surfaceContainerLowest = PorcelainSurface,
    surfaceContainerLow = PorcelainBg,
    surfaceContainer = PorcelainElevated,
    surfaceContainerHigh = PorcelainSurfaceHighest,
    outline = PorcelainOutline,
    error = CrimsonAlert,
    onError = Color.White,
    errorContainer = CrimsonAlertContainerLight,
    onErrorContainer = Color(0xFF7F1D1D)
)

val HaCallingShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun HaCallingTheme(
    themeMode: ThemeMode = ThemeMode.DARK,
    content: @Composable () -> Unit
) {
    val useDark = when (themeMode) {
        ThemeMode.DARK -> true
        ThemeMode.LIGHT -> false
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
    }
    val colorScheme = if (useDark) HaDarkColorScheme else HaLightColorScheme

    MaterialTheme(
        colorScheme = colorScheme,
        typography = HaCallingTypography,
        shapes = HaCallingShapes,
        content = content
    )
}
