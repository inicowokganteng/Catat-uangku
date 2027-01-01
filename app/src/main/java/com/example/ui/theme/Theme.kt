package com.example.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.unit.dp

enum class ThemePreference { SYSTEM, LIGHT, DARK }

enum class VisualStyle(
    val displayName: String,
    val shortLabel: String,
    val description: String,
) {
    EXECUTIVE_NAVY(
        displayName = "Executive Navy",
        shortLabel = "Executive",
        description = "Biru navy & slate maskulin profesional ala perbankan premium",
    ),
    CARBON_PRO(
        displayName = "Carbon Pro",
        shortLabel = "Carbon",
        description = "Karbon & emerald tegas, maskulin modern tanpa karakter anime",
    ),
    CLASSIC(
        displayName = "Klasik Bersih",
        shortLabel = "Klasik",
        description = "Minimalis rapi tanpa ilustrasi maskot",
    ),
    FINTECH_ANIME(
        displayName = "Modern Fintech Anime",
        shortLabel = "Fintech",
        description = "Gradien hijau-teal tegas dengan maskot anime modern",
    ),
    COZY_KAWAII(
        displayName = "Cozy Kawaii",
        shortLabel = "Cozy",
        description = "Nuansa pastel mint-krim hangat dengan maskot chibi imut",
    ),
}

private val ClassicLightColorScheme = lightColorScheme(
    primary = PrimaryLight,
    onPrimary = OnPrimaryLight,
    primaryContainer = PrimaryContainerLight,
    onPrimaryContainer = OnPrimaryContainerLight,
    secondary = SecondaryLight,
    onSecondary = OnSecondaryLight,
    secondaryContainer = SecondaryContainerLight,
    onSecondaryContainer = OnSecondaryContainerLight,
    tertiary = TertiaryLight,
    onTertiary = OnTertiaryLight,
    tertiaryContainer = TertiaryContainerLight,
    onTertiaryContainer = OnTertiaryContainerLight,
    error = ErrorLight,
    onError = OnErrorLight,
    errorContainer = ErrorContainerLight,
    onErrorContainer = OnErrorContainerLight,
    background = BackgroundLight,
    onBackground = OnBackgroundLight,
    surface = SurfaceLight,
    onSurface = OnSurfaceLight,
    surfaceVariant = SurfaceVariantLight,
    onSurfaceVariant = OnSurfaceVariantLight,
    outline = OutlineLight,
    outlineVariant = OutlineVariantLight,
    surfaceContainerLowest = SurfaceContainerLowestLight,
    surfaceContainerLow = SurfaceContainerLowLight,
    surfaceContainer = SurfaceContainerLight,
    surfaceContainerHigh = SurfaceContainerHighLight,
    surfaceContainerHighest = SurfaceContainerHighestLight,
)

private val ClassicDarkColorScheme = darkColorScheme(
    primary = PrimaryDark,
    onPrimary = OnPrimaryDark,
    primaryContainer = PrimaryContainerDark,
    onPrimaryContainer = OnPrimaryContainerDark,
    secondary = SecondaryDark,
    onSecondary = OnSecondaryDark,
    secondaryContainer = SecondaryContainerDark,
    onSecondaryContainer = OnSecondaryContainerDark,
    tertiary = TertiaryDark,
    onTertiary = OnTertiaryDark,
    tertiaryContainer = TertiaryContainerDark,
    onTertiaryContainer = OnTertiaryContainerDark,
    error = ErrorDark,
    onError = OnErrorDark,
    errorContainer = ErrorContainerDark,
    onErrorContainer = OnErrorContainerDark,
    background = BackgroundDark,
    onBackground = OnBackgroundDark,
    surface = SurfaceDark,
    onSurface = OnSurfaceDark,
    surfaceVariant = SurfaceVariantDark,
    onSurfaceVariant = OnSurfaceVariantDark,
    outline = OutlineDark,
    outlineVariant = OutlineVariantDark,
    surfaceContainerLowest = SurfaceContainerLowestDark,
    surfaceContainerLow = SurfaceContainerLowDark,
    surfaceContainer = SurfaceContainerDark,
    surfaceContainerHigh = SurfaceContainerHighDark,
    surfaceContainerHighest = SurfaceContainerHighestDark,
)

private val FintechLightColorScheme = ClassicLightColorScheme.copy(
    primary = FintechPrimaryLight,
    onPrimary = FintechOnPrimaryLight,
    primaryContainer = FintechPrimaryContainerLight,
    onPrimaryContainer = FintechOnPrimaryContainerLight,
    background = FintechBackgroundLight,
    surface = FintechBackgroundLight,
    surfaceVariant = FintechSurfaceVariantLight,
    surfaceContainerLow = FintechSurfaceContainerLowLight,
    surfaceContainer = FintechSurfaceContainerLight,
    surfaceContainerHigh = FintechSurfaceContainerHighLight,
    surfaceContainerHighest = FintechSurfaceContainerHighestLight,
)

private val FintechDarkColorScheme = ClassicDarkColorScheme.copy(
    primary = FintechPrimaryDark,
    onPrimary = FintechOnPrimaryDark,
    primaryContainer = FintechPrimaryContainerDark,
    onPrimaryContainer = FintechOnPrimaryContainerDark,
    background = FintechBackgroundDark,
    surface = FintechBackgroundDark,
    surfaceVariant = FintechSurfaceVariantDark,
    surfaceContainerLowest = FintechSurfaceContainerLowestDark,
    surfaceContainerLow = FintechSurfaceContainerLowDark,
    surfaceContainer = FintechSurfaceContainerDark,
    surfaceContainerHigh = FintechSurfaceContainerHighDark,
    surfaceContainerHighest = FintechSurfaceContainerHighestDark,
)

private val CozyLightColorScheme = lightColorScheme(
    primary = CozyPrimaryLight,
    onPrimary = CozyOnPrimaryLight,
    primaryContainer = CozyPrimaryContainerLight,
    onPrimaryContainer = CozyOnPrimaryContainerLight,
    secondary = CozySecondaryLight,
    onSecondary = CozyOnSecondaryLight,
    secondaryContainer = CozySecondaryContainerLight,
    onSecondaryContainer = CozyOnSecondaryContainerLight,
    tertiary = TertiaryLight,
    onTertiary = OnTertiaryLight,
    tertiaryContainer = TertiaryContainerLight,
    onTertiaryContainer = OnTertiaryContainerLight,
    error = ErrorLight,
    onError = OnErrorLight,
    errorContainer = ErrorContainerLight,
    onErrorContainer = OnErrorContainerLight,
    background = CozyBackgroundLight,
    onBackground = CozyOnBackgroundLight,
    surface = CozyBackgroundLight,
    onSurface = CozyOnBackgroundLight,
    surfaceVariant = CozySurfaceVariantLight,
    onSurfaceVariant = CozyOnSurfaceVariantLight,
    outline = CozyOutlineLight,
    outlineVariant = CozyOutlineVariantLight,
    surfaceContainerLowest = CozySurfaceContainerLowestLight,
    surfaceContainerLow = CozySurfaceContainerLowLight,
    surfaceContainer = CozySurfaceContainerLight,
    surfaceContainerHigh = CozySurfaceContainerHighLight,
    surfaceContainerHighest = CozySurfaceContainerHighestLight,
)

private val CozyDarkColorScheme = darkColorScheme(
    primary = CozyPrimaryDark,
    onPrimary = CozyOnPrimaryDark,
    primaryContainer = CozyPrimaryContainerDark,
    onPrimaryContainer = CozyOnPrimaryContainerDark,
    secondary = CozySecondaryDark,
    onSecondary = CozyOnSecondaryDark,
    secondaryContainer = CozySecondaryContainerDark,
    onSecondaryContainer = CozyOnSecondaryContainerDark,
    tertiary = TertiaryDark,
    onTertiary = OnTertiaryDark,
    tertiaryContainer = TertiaryContainerDark,
    onTertiaryContainer = OnTertiaryContainerDark,
    error = ErrorDark,
    onError = OnErrorDark,
    errorContainer = ErrorContainerDark,
    onErrorContainer = OnErrorContainerDark,
    background = CozyBackgroundDark,
    onBackground = CozyOnBackgroundDark,
    surface = CozyBackgroundDark,
    onSurface = CozyOnBackgroundDark,
    surfaceVariant = CozySurfaceVariantDark,
    onSurfaceVariant = CozyOnSurfaceVariantDark,
    outline = CozyOutlineDark,
    outlineVariant = CozyOutlineVariantDark,
    surfaceContainerLowest = CozySurfaceContainerLowestDark,
    surfaceContainerLow = CozySurfaceContainerLowDark,
    surfaceContainer = CozySurfaceContainerDark,
    surfaceContainerHigh = CozySurfaceContainerHighDark,
    surfaceContainerHighest = CozySurfaceContainerHighestDark,
)

private val ExecutiveLightColorScheme = ClassicLightColorScheme.copy(
    primary = ExecutivePrimaryLight,
    onPrimary = ExecutiveOnPrimaryLight,
    primaryContainer = ExecutivePrimaryContainerLight,
    onPrimaryContainer = ExecutiveOnPrimaryContainerLight,
    background = ExecutiveBackgroundLight,
    surface = ExecutiveBackgroundLight,
    surfaceVariant = ExecutiveSurfaceVariantLight,
    surfaceContainerLow = ExecutiveSurfaceContainerLowLight,
    surfaceContainer = ExecutiveSurfaceContainerLight,
    surfaceContainerHigh = ExecutiveSurfaceContainerHighLight,
    surfaceContainerHighest = ExecutiveSurfaceContainerHighestLight,
)

private val ExecutiveDarkColorScheme = ClassicDarkColorScheme.copy(
    primary = ExecutivePrimaryDark,
    onPrimary = ExecutiveOnPrimaryDark,
    primaryContainer = ExecutivePrimaryContainerDark,
    onPrimaryContainer = ExecutiveOnPrimaryContainerDark,
    background = ExecutiveBackgroundDark,
    surface = ExecutiveBackgroundDark,
    surfaceVariant = ExecutiveSurfaceVariantDark,
    surfaceContainerLowest = ExecutiveSurfaceContainerLowestDark,
    surfaceContainerLow = ExecutiveSurfaceContainerLowDark,
    surfaceContainer = ExecutiveSurfaceContainerDark,
    surfaceContainerHigh = ExecutiveSurfaceContainerHighDark,
    surfaceContainerHighest = ExecutiveSurfaceContainerHighestDark,
)

private val CarbonLightColorScheme = ClassicLightColorScheme.copy(
    primary = CarbonPrimaryLight,
    onPrimary = CarbonOnPrimaryLight,
    primaryContainer = CarbonPrimaryContainerLight,
    onPrimaryContainer = CarbonOnPrimaryContainerLight,
    background = CarbonBackgroundLight,
    surface = CarbonBackgroundLight,
    surfaceVariant = CarbonSurfaceVariantLight,
    surfaceContainerLow = CarbonSurfaceContainerLowLight,
    surfaceContainer = CarbonSurfaceContainerLight,
    surfaceContainerHigh = CarbonSurfaceContainerHighLight,
    surfaceContainerHighest = CarbonSurfaceContainerHighestLight,
)

private val CarbonDarkColorScheme = ClassicDarkColorScheme.copy(
    primary = CarbonPrimaryDark,
    onPrimary = CarbonOnPrimaryDark,
    primaryContainer = CarbonPrimaryContainerDark,
    onPrimaryContainer = CarbonOnPrimaryContainerDark,
    background = CarbonBackgroundDark,
    surface = CarbonBackgroundDark,
    surfaceVariant = CarbonSurfaceVariantDark,
    surfaceContainerLowest = CarbonSurfaceContainerLowestDark,
    surfaceContainerLow = CarbonSurfaceContainerLowDark,
    surfaceContainer = CarbonSurfaceContainerDark,
    surfaceContainerHigh = CarbonSurfaceContainerHighDark,
    surfaceContainerHighest = CarbonSurfaceContainerHighestDark,
)

val CatatShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp),
)

val CozyShapes = Shapes(
    small = RoundedCornerShape(14.dp),
    medium = RoundedCornerShape(20.dp),
    large = RoundedCornerShape(26.dp),
    extraLarge = RoundedCornerShape(32.dp),
)

object CatatTheme {
    val semantic: CatatSemanticColors
        @Composable
        @ReadOnlyComposable
        get() = LocalSemanticColors.current
}

@Composable
fun CatatUangkuTheme(
    themePreference: ThemePreference = ThemePreference.SYSTEM,
    visualStyle: VisualStyle = VisualStyle.FINTECH_ANIME,
    content: @Composable () -> Unit,
) {
    val darkTheme = when (themePreference) {
        ThemePreference.SYSTEM -> isSystemInDarkTheme()
        ThemePreference.LIGHT -> false
        ThemePreference.DARK -> true
    }

    val colorScheme = when (visualStyle) {
        VisualStyle.EXECUTIVE_NAVY -> if (darkTheme) ExecutiveDarkColorScheme else ExecutiveLightColorScheme
        VisualStyle.CARBON_PRO -> if (darkTheme) CarbonDarkColorScheme else CarbonLightColorScheme
        VisualStyle.CLASSIC -> if (darkTheme) ClassicDarkColorScheme else ClassicLightColorScheme
        VisualStyle.FINTECH_ANIME -> if (darkTheme) FintechDarkColorScheme else FintechLightColorScheme
        VisualStyle.COZY_KAWAII -> if (darkTheme) CozyDarkColorScheme else CozyLightColorScheme
    }

    val semanticColors = when (visualStyle) {
        VisualStyle.EXECUTIVE_NAVY -> if (darkTheme) ExecutiveDarkSemanticColors else ExecutiveLightSemanticColors
        VisualStyle.CARBON_PRO -> if (darkTheme) CarbonDarkSemanticColors else CarbonLightSemanticColors
        VisualStyle.CLASSIC -> if (darkTheme) DarkSemanticColors else LightSemanticColors
        VisualStyle.FINTECH_ANIME -> if (darkTheme) FintechDarkSemanticColors else FintechLightSemanticColors
        VisualStyle.COZY_KAWAII -> if (darkTheme) CozyDarkSemanticColors else CozyLightSemanticColors
    }

    val shapes = if (visualStyle == VisualStyle.COZY_KAWAII) CozyShapes else CatatShapes

    CompositionLocalProvider(LocalSemanticColors provides semanticColors) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = CatatTypography,
            shapes = shapes,
            content = content,
        )
    }
}
