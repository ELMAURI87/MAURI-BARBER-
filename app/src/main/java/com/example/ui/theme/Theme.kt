package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

private val MauriBarberDarkScheme = darkColorScheme(
    primary = BurnishedGold,
    onPrimary = OnGoldDark,
    primaryContainer = AntiqueGoldContainer,
    onPrimaryContainer = ChampagneGold,
    secondary = WarmCopper,
    onSecondary = OnCopperDark,
    secondaryContainer = CopperContainer,
    onSecondaryContainer = CopperHighlight,
    tertiary = EmeraldOnline,
    onTertiary = ObsidianVoid,
    tertiaryContainer = EmeraldContainer,
    onTertiaryContainer = IvoryWhite,
    background = ObsidianVoid,
    onBackground = IvoryWhite,
    surface = CharcoalDeep,
    onSurface = IvoryWhite,
    surfaceVariant = CharcoalMid,
    onSurfaceVariant = WarmPewter,
    surfaceContainerLowest = ObsidianVoid,
    surfaceContainerLow = CharcoalLow,
    surfaceContainer = CharcoalMid,
    surfaceContainerHigh = CharcoalHigh,
    surfaceContainerHighest = CharcoalHighest,
    outline = HairlineSlate,
    outlineVariant = HairlineCopper,
    error = CrimsonError,
    onError = ObsidianVoid,
    errorContainer = CrimsonContainer,
    onErrorContainer = IvoryWhite
)

val MauriBarberShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun MauriBarberTheme(
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = MauriBarberDarkScheme,
        typography = MauriBarberTypography,
        shapes = MauriBarberShapes,
        content = content
    )
}

@Composable
fun MyApplicationTheme(
    content: @Composable () -> Unit
) = MauriBarberTheme(content = content)
