package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

private val StudioDarkColorScheme = darkColorScheme(
    primary = GirlPink,
    onPrimary = TextPrimary,
    primaryContainer = GirlPinkDark,
    onPrimaryContainer = TextPrimary,
    secondary = BoyBlue,
    onSecondary = TextPrimary,
    secondaryContainer = BoyBlueDark,
    onSecondaryContainer = TextPrimary,
    tertiary = ThirdMint,
    onTertiary = StudioBg,
    tertiaryContainer = ThirdMintDark,
    onTertiaryContainer = TextPrimary,
    background = StudioBg,
    onBackground = TextPrimary,
    surface = StudioSurface,
    onSurface = TextPrimary,
    surfaceVariant = StudioSurfaceHigh,
    onSurfaceVariant = TextSecondary,
    outline = StudioBorder,
    error = RecordRed,
    onError = TextPrimary
)

val StudioShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(14.dp),
    large = RoundedCornerShape(20.dp),
    extraLarge = RoundedCornerShape(26.dp)
)

@Composable
fun FunnyShortStudioTheme(
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = StudioDarkColorScheme,
        typography = AppTypography,
        shapes = StudioShapes,
        content = content
    )
}
