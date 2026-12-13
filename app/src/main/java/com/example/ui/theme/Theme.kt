package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

private val ClinicalLightColorScheme = lightColorScheme(
    primary = NavyPrimary,
    onPrimary = Color.White,
    primaryContainer = NavyContainer,
    onPrimaryContainer = OnNavyContainer,
    secondary = GoldAccent,
    onSecondary = Color.White,
    secondaryContainer = GoldSoftContainer,
    onSecondaryContainer = OnGoldContainer,
    tertiary = NavyTertiary,
    onTertiary = Color.White,
    background = ClinicalBackground,
    onBackground = TextPrimary,
    surface = ClinicalSurface,
    onSurface = TextPrimary,
    surfaceVariant = ClinicalSurfaceVariant,
    onSurfaceVariant = TextSecondary,
    outline = ClinicalOutline,
    error = ClinicalError,
    onError = Color.White,
    errorContainer = ClinicalErrorContainer,
    onErrorContainer = ClinicalError
)

private val ClinicalShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(14.dp),
    large = RoundedCornerShape(20.dp),
    extraLarge = RoundedCornerShape(24.dp)
)

@Composable
fun RTMustafaaTheme(
    isArabic: Boolean = true,
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = ClinicalLightColorScheme,
        typography = clinicalTypography(isArabic = isArabic),
        shapes = ClinicalShapes,
        content = content
    )
}
