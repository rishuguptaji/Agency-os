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

@Immutable
data class AgencyStatusColors(
    val warning: Color,
    val warningContainer: Color,
    val success: Color,
    val successContainer: Color,
    val error: Color,
    val errorContainer: Color,
    val info: Color,
    val infoContainer: Color,
    val heroScrimStart: Color,
    val heroScrimEnd: Color,
    val onHero: Color
)

val LocalAgencyStatusColors = staticCompositionLocalOf {
    AgencyStatusColors(
        warning = AmberWarning,
        warningContainer = AmberContainerLight,
        success = EmeraldSuccess,
        successContainer = EmeraldContainerLight,
        error = CrimsonError,
        errorContainer = CrimsonContainerLight,
        info = SlateInfo,
        infoContainer = SlateContainerLight,
        heroScrimStart = MidnightSlate,
        heroScrimEnd = MidnightSlate.copy(alpha = 0.72f),
        onHero = PureSurface
    )
}

private val LightColorScheme = lightColorScheme(
    primary = ElectricCobalt,
    onPrimary = PureSurface,
    primaryContainer = ElectricCobaltContainerLight,
    onPrimaryContainer = MidnightSlate,
    secondary = MidnightSlate,
    onSecondary = PureSurface,
    secondaryContainer = SoftSlateSurface,
    onSecondaryContainer = InkPrimary,
    tertiary = AmberWarning,
    onTertiary = PureSurface,
    background = WarmPaper,
    onBackground = InkPrimary,
    surface = PureSurface,
    onSurface = InkPrimary,
    surfaceVariant = SoftSlateSurface,
    onSurfaceVariant = InkSecondary,
    outline = BorderLight,
    outlineVariant = BorderLight.copy(alpha = 0.7f),
    error = CrimsonError,
    onError = PureSurface,
    errorContainer = CrimsonContainerLight,
    onErrorContainer = CrimsonError
)

private val DarkColorScheme = darkColorScheme(
    primary = ElectricCobaltBright,
    onPrimary = MidnightSlateDeep,
    primaryContainer = ElectricCobaltContainerDark,
    onPrimaryContainer = DarkInkPrimary,
    secondary = DarkInkSecondary,
    onSecondary = MidnightSlateDeep,
    secondaryContainer = MidnightSlateSurfaceHigh,
    onSecondaryContainer = DarkInkPrimary,
    tertiary = AmberOnDark,
    onTertiary = MidnightSlateDeep,
    background = MidnightSlateDeep,
    onBackground = DarkInkPrimary,
    surface = MidnightSlateElevated,
    onSurface = DarkInkPrimary,
    surfaceVariant = MidnightSlateSurfaceHigh,
    onSurfaceVariant = DarkInkSecondary,
    outline = BorderDark,
    outlineVariant = BorderDark.copy(alpha = 0.75f),
    error = CrimsonOnDark,
    onError = MidnightSlateDeep,
    errorContainer = CrimsonContainerDark,
    onErrorContainer = CrimsonOnDark
)

val AgencyShapes = Shapes(
    small = RoundedCornerShape(8.dp),
    medium = RoundedCornerShape(12.dp),
    large = RoundedCornerShape(16.dp),
    extraLarge = RoundedCornerShape(20.dp)
)

@Composable
fun AgencyOSTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme
    val statusColors = if (darkTheme) {
        AgencyStatusColors(
            warning = AmberOnDark,
            warningContainer = AmberContainerDark,
            success = EmeraldOnDark,
            successContainer = EmeraldContainerDark,
            error = CrimsonOnDark,
            errorContainer = CrimsonContainerDark,
            info = DarkInkSecondary,
            infoContainer = SlateContainerDark,
            heroScrimStart = MidnightSlateDeep,
            heroScrimEnd = MidnightSlate.copy(alpha = 0.78f),
            onHero = DarkInkPrimary
        )
    } else {
        AgencyStatusColors(
            warning = AmberWarning,
            warningContainer = AmberContainerLight,
            success = EmeraldSuccess,
            successContainer = EmeraldContainerLight,
            error = CrimsonError,
            errorContainer = CrimsonContainerLight,
            info = SlateInfo,
            infoContainer = SlateContainerLight,
            heroScrimStart = MidnightSlate,
            heroScrimEnd = MidnightSlate.copy(alpha = 0.70f),
            onHero = PureSurface
        )
    }

    CompositionLocalProvider(LocalAgencyStatusColors provides statusColors) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = AgencyTypography,
            shapes = AgencyShapes,
            content = content
        )
    }
}
