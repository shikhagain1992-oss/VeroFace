package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

private val VeroFaceLightColorScheme = lightColorScheme(
    primary = SkyBluePrimary,
    onPrimary = CardSurface,
    primaryContainer = SkyBlueContainer,
    onPrimaryContainer = CharcoalInk,
    secondary = SkyBlueHighlight,
    onSecondary = CharcoalInk,
    secondaryContainer = SkyBlueHighlight,
    onSecondaryContainer = SkyBluePrimary,
    tertiary = VerifiedGreen,
    onTertiary = CardSurface,
    tertiaryContainer = VerifiedGreenContainer,
    onTertiaryContainer = VerifiedGreen,
    background = AppBackground,
    onBackground = CharcoalInk,
    surface = CardSurface,
    onSurface = CharcoalInk,
    surfaceVariant = CardSurfaceSubtle,
    onSurfaceVariant = SlateMuted,
    outline = DividerHairline,
    outlineVariant = DividerHairline,
    error = DestructiveRed,
    onError = CardSurface,
    errorContainer = DestructiveRedContainer,
    onErrorContainer = DestructiveRed
)

val VeroFaceShapes = Shapes(
    extraSmall = RoundedCornerShape(10.dp),
    small = RoundedCornerShape(14.dp),
    medium = RoundedCornerShape(20.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun VeroFaceTheme(
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = VeroFaceLightColorScheme,
        typography = VeroFaceTypography,
        shapes = VeroFaceShapes,
        content = content
    )
}
