package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

private val VoxDarkColorScheme = darkColorScheme(
    primary = CoralAmber,
    onPrimary = ObsidianBackground,
    primaryContainer = CoralAmberSoft,
    onPrimaryContainer = CoralAmberText,
    secondary = MintTeal,
    onSecondary = ObsidianBackground,
    secondaryContainer = MintTealSoft,
    onSecondaryContainer = MintTealText,
    tertiary = WarmAmber,
    onTertiary = ObsidianBackground,
    tertiaryContainer = WarmAmberSoft,
    onTertiaryContainer = WarmAmber,
    background = ObsidianBackground,
    onBackground = AlabasterText,
    surface = SlateSurface,
    onSurface = AlabasterText,
    surfaceVariant = SlateSurfaceHigh,
    onSurfaceVariant = PewterText,
    surfaceContainerLowest = ObsidianBackground,
    surfaceContainerLow = SlateSurface,
    surfaceContainer = SlateSurfaceHigh,
    surfaceContainerHigh = SlateSurfaceHighest,
    surfaceContainerHighest = SlateOutline,
    outline = SlateOutline,
    outlineVariant = SlateOutlineSubtle,
    error = MutedRose,
    onError = ObsidianBackground,
    errorContainer = MutedRoseSoft,
    onErrorContainer = MutedRose
)

private val VoxLightColorScheme = lightColorScheme(
    primary = TerracottaPrimary,
    onPrimary = IvorySurface,
    primaryContainer = TerracottaSoft,
    onPrimaryContainer = TerracottaDeep,
    secondary = DeepTealSecondary,
    onSecondary = IvorySurface,
    secondaryContainer = DeepTealSoft,
    onSecondaryContainer = DeepTealInk,
    tertiary = WarmAmber,
    onTertiary = CharcoalText,
    tertiaryContainer = WarmAmberSoft,
    onTertiaryContainer = CharcoalText,
    background = PaperBackground,
    onBackground = CharcoalText,
    surface = IvorySurface,
    onSurface = CharcoalText,
    surfaceVariant = SandSurfaceHigh,
    onSurfaceVariant = StoneText,
    surfaceContainerLowest = IvorySurface,
    surfaceContainerLow = PaperBackground,
    surfaceContainer = SandSurfaceHigh,
    surfaceContainerHigh = SandSurfaceHighest,
    surfaceContainerHighest = WarmOutline,
    outline = WarmOutline,
    outlineVariant = SandSurfaceHighest,
    error = CrimsonError,
    onError = IvorySurface,
    errorContainer = CrimsonSoft,
    onErrorContainer = CrimsonError
)

private val VoxShapes = Shapes(
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(20.dp),
    large = RoundedCornerShape(28.dp),
    extraLarge = RoundedCornerShape(36.dp)
)

@Composable
fun VoxTheme(
    darkTheme: Boolean = true,
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) VoxDarkColorScheme else VoxLightColorScheme

    MaterialTheme(
        colorScheme = colorScheme,
        typography = VoxTypography,
        shapes = VoxShapes,
        content = content
    )
}
