package com.example.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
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

enum class AppThemeMode(val label: String) {
    SYSTEM("Follow system"),
    LIGHT("Warm Linen"),
    DARK("Espresso Plum")
}

@Immutable
data class OurlyExtendedColors(
    val noteBlush: Color,
    val noteSand: Color,
    val noteSage: Color,
    val noteCream: Color,
    val mapWater: Color,
    val mapLand: Color,
    val mapGrid: Color,
    val subtleBorder: Color,
    val streakFlame: Color,
    val isDark: Boolean
)

val LocalOurlyColors = staticCompositionLocalOf {
    OurlyExtendedColors(
        noteBlush = NoteBlushLight,
        noteSand = NoteSandLight,
        noteSage = NoteSageLight,
        noteCream = NoteCreamLight,
        mapWater = MapWaterLight,
        mapLand = MapLandLight,
        mapGrid = MapGridLight,
        subtleBorder = LinenOutline,
        streakFlame = TerracottaRose,
        isDark = false
    )
}

private val LightColorScheme = lightColorScheme(
    primary = TerracottaRose,
    onPrimary = OnTerracottaRose,
    primaryContainer = PetalContainer,
    onPrimaryContainer = OnPetalContainer,
    secondary = WarmClay,
    onSecondary = OnWarmClay,
    secondaryContainer = SandContainer,
    onSecondaryContainer = OnSandContainer,
    tertiary = MutedSage,
    onTertiary = OnMutedSage,
    tertiaryContainer = SageContainer,
    onTertiaryContainer = OnSageContainer,
    background = LinenBackground,
    onBackground = CharcoalInk,
    surface = LinenSurface,
    onSurface = CharcoalInk,
    surfaceVariant = LinenSurfaceVariant,
    onSurfaceVariant = MauveMuted,
    surfaceContainerLowest = LinenSurface,
    surfaceContainerLow = Color(0xFFFDF9F6),
    surfaceContainer = LinenSurfaceVariant,
    surfaceContainerHigh = LinenSurfaceHigh,
    surfaceContainerHighest = Color(0xFFE5D7D0),
    outline = LinenOutline,
    outlineVariant = LinenOutlineVariant,
    error = WarmError,
    onError = Color.White,
    errorContainer = WarmErrorContainer,
    onErrorContainer = Color(0xFF410E0B)
)

private val DarkColorScheme = darkColorScheme(
    primary = VelvetRose,
    onPrimary = OnVelvetRose,
    primaryContainer = RoseWineContainer,
    onPrimaryContainer = OnRoseWineContainer,
    secondary = WarmSand,
    onSecondary = OnWarmSand,
    secondaryContainer = CocoaSandContainer,
    onSecondaryContainer = OnCocoaSandContainer,
    tertiary = SoftEucalyptus,
    onTertiary = OnSoftEucalyptus,
    tertiaryContainer = DeepSageContainer,
    onTertiaryContainer = OnDeepSageContainer,
    background = EspressoBackground,
    onBackground = SoftPearl,
    surface = VelvetSurface,
    onSurface = SoftPearl,
    surfaceVariant = PlumSurfaceVariant,
    onSurfaceVariant = DustyLavenderGray,
    surfaceContainerLowest = Color(0xFF120E10),
    surfaceContainerLow = VelvetSurface,
    surfaceContainer = PlumSurfaceVariant,
    surfaceContainerHigh = PlumSurfaceHigh,
    surfaceContainerHighest = Color(0xFF45363F),
    outline = PlumOutline,
    outlineVariant = PlumOutlineVariant,
    error = DarkWarmError,
    onError = Color(0xFF601410),
    errorContainer = DarkWarmErrorContainer,
    onErrorContainer = Color(0xFFF9DEDC)
)

private val LightExtendedColors = OurlyExtendedColors(
    noteBlush = NoteBlushLight,
    noteSand = NoteSandLight,
    noteSage = NoteSageLight,
    noteCream = NoteCreamLight,
    mapWater = MapWaterLight,
    mapLand = MapLandLight,
    mapGrid = MapGridLight,
    subtleBorder = LinenOutline,
    streakFlame = Color(0xFFD96B43),
    isDark = false
)

private val DarkExtendedColors = OurlyExtendedColors(
    noteBlush = NoteBlushDark,
    noteSand = NoteSandDark,
    noteSage = NoteSageDark,
    noteCream = NoteCreamDark,
    mapWater = MapWaterDark,
    mapLand = MapLandDark,
    mapGrid = MapGridDark,
    subtleBorder = PlumOutline,
    streakFlame = Color(0xFFF29F74),
    isDark = true
)

val OurlyShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(18.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(30.dp)
)

@Composable
fun OurlyTheme(
    themeMode: AppThemeMode = AppThemeMode.SYSTEM,
    content: @Composable () -> Unit
) {
    val systemDark = isSystemInDarkTheme()
    val useDark = when (themeMode) {
        AppThemeMode.SYSTEM -> systemDark
        AppThemeMode.LIGHT -> false
        AppThemeMode.DARK -> true
    }

    val colorScheme = if (useDark) DarkColorScheme else LightColorScheme
    val extendedColors = if (useDark) DarkExtendedColors else LightExtendedColors

    CompositionLocalProvider(LocalOurlyColors provides extendedColors) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = OurlyTypography,
            shapes = OurlyShapes,
            content = content
        )
    }
}
