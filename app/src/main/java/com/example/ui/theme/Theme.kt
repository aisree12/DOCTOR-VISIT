package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp
import com.example.domain.model.AppLanguage

private val DoctorVisitLightColorScheme = lightColorScheme(
    primary = DeepTeal,
    onPrimary = PureWhite,
    primaryContainer = TealTint,
    onPrimaryContainer = DeepTeal,
    secondary = MutedSage,
    onSecondary = PureWhite,
    secondaryContainer = SageTint,
    onSecondaryContainer = DeepTeal,
    tertiary = SoftBrass,
    onTertiary = DarkCharcoal,
    tertiaryContainer = BrassTint,
    onTertiaryContainer = DarkCharcoal,
    error = RestrainedCoral,
    onError = PureWhite,
    errorContainer = CoralTint,
    onErrorContainer = RestrainedCoral,
    background = WarmIvory,
    onBackground = DarkCharcoal,
    surface = PureWhite,
    onSurface = DarkCharcoal,
    surfaceVariant = IvorySurfaceVariant,
    onSurfaceVariant = SecondaryInk,
    outline = SubtleDivider,
    outlineVariant = SubtleDivider
)

val DoctorVisitShapes = Shapes(
    extraSmall = RoundedCornerShape(6.dp),
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun DoctorVisitTheme(
    language: AppLanguage = AppLanguage.ENGLISH,
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = DoctorVisitLightColorScheme,
        typography = typographyForLanguage(language),
        shapes = DoctorVisitShapes,
        content = content
    )
}
