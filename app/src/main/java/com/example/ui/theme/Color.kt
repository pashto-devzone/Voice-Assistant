package com.example.ui.theme

import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

// Light Palette: Quiet Precision (Warm Alabaster + Deep Forest Teal + Slate Ink)
val LightPrimary = Color(0xFF0F5C53)
val LightOnPrimary = Color(0xFFFFFFFF)
val LightPrimaryContainer = Color(0xFFCBEBE5)
val LightOnPrimaryContainer = Color(0xFF062E29)

val LightSecondary = Color(0xFF3E524E)
val LightOnSecondary = Color(0xFFFFFFFF)
val LightSecondaryContainer = Color(0xFFDCE5E2)
val LightOnSecondaryContainer = Color(0xFF1A2B28)

val LightTertiary = Color(0xFF8F520E)
val LightOnTertiary = Color(0xFFFFFFFF)
val LightTertiaryContainer = Color(0xFFFDE6C8)
val LightOnTertiaryContainer = Color(0xFF311900)

val LightError = Color(0xFFBA1A1A)
val LightOnError = Color(0xFFFFFFFF)
val LightErrorContainer = Color(0xFFFFDAD6)
val LightOnErrorContainer = Color(0xFF410002)

val LightBackground = Color(0xFFF7F8F6)
val LightOnBackground = Color(0xFF161C1B)
val LightSurface = Color(0xFFFCFDFB)
val LightOnSurface = Color(0xFF161C1B)
val LightSurfaceVariant = Color(0xFFE7ECE9)
val LightOnSurfaceVariant = Color(0xFF434E4B)
val LightSurfaceContainerLowest = Color(0xFFFFFFFF)
val LightSurfaceContainerLow = Color(0xFFF2F4F1)
val LightSurfaceContainer = Color(0xFFECEFEA)
val LightSurfaceContainerHigh = Color(0xFFE5EAE4)
val LightSurfaceContainerHighest = Color(0xFFDFE4DE)
val LightOutline = Color(0xFF727D7A)
val LightOutlineVariant = Color(0xFFCBD4CE)

// Dark Palette: Charcoal Slate + Crisp Mint Teal
val DarkPrimary = Color(0xFF6ED6C6)
val DarkOnPrimary = Color(0xFF003730)
val DarkPrimaryContainer = Color(0xFF005046)
val DarkOnPrimaryContainer = Color(0xFF95F2E2)

val DarkSecondary = Color(0xFFB3C7C2)
val DarkOnSecondary = Color(0xFF1F312E)
val DarkSecondaryContainer = Color(0xFF354744)
val DarkOnSecondaryContainer = Color(0xFFCFE3DE)

val DarkTertiary = Color(0xFFF2BA78)
val DarkOnTertiary = Color(0xFF4A2800)
val DarkTertiaryContainer = Color(0xFF6A3B00)
val DarkOnTertiaryContainer = Color(0xFFFFDDB8)

val DarkError = Color(0xFFFFB4AB)
val DarkOnError = Color(0xFF690005)
val DarkErrorContainer = Color(0xFF93000A)
val DarkOnErrorContainer = Color(0xFFFFDAD6)

val DarkBackground = Color(0xFF0E1413)
val DarkOnBackground = Color(0xFFE1E6E3)
val DarkSurface = Color(0xFF121918)
val DarkOnSurface = Color(0xFFE1E6E3)
val DarkSurfaceVariant = Color(0xFF283330)
val DarkOnSurfaceVariant = Color(0xFFBAC5C1)
val DarkSurfaceContainerLowest = Color(0xFF090E0D)
val DarkSurfaceContainerLow = Color(0xFF161E1D)
val DarkSurfaceContainer = Color(0xFF1B2423)
val DarkSurfaceContainerHigh = Color(0xFF242F2D)
val DarkSurfaceContainerHighest = Color(0xFF2E3A37)
val DarkOutline = Color(0xFF83908C)
val DarkOutlineVariant = Color(0xFF384744)

val VoiceAgentLightColorScheme = lightColorScheme(
    primary = LightPrimary,
    onPrimary = LightOnPrimary,
    primaryContainer = LightPrimaryContainer,
    onPrimaryContainer = LightOnPrimaryContainer,
    secondary = LightSecondary,
    onSecondary = LightOnSecondary,
    secondaryContainer = LightSecondaryContainer,
    onSecondaryContainer = LightOnSecondaryContainer,
    tertiary = LightTertiary,
    onTertiary = LightOnTertiary,
    tertiaryContainer = LightTertiaryContainer,
    onTertiaryContainer = LightOnTertiaryContainer,
    error = LightError,
    onError = LightOnError,
    errorContainer = LightErrorContainer,
    onErrorContainer = LightOnErrorContainer,
    background = LightBackground,
    onBackground = LightOnBackground,
    surface = LightSurface,
    onSurface = LightOnSurface,
    surfaceVariant = LightSurfaceVariant,
    onSurfaceVariant = LightOnSurfaceVariant,
    surfaceContainerLowest = LightSurfaceContainerLowest,
    surfaceContainerLow = LightSurfaceContainerLow,
    surfaceContainer = LightSurfaceContainer,
    surfaceContainerHigh = LightSurfaceContainerHigh,
    surfaceContainerHighest = LightSurfaceContainerHighest,
    outline = LightOutline,
    outlineVariant = LightOutlineVariant
)

val VoiceAgentDarkColorScheme = darkColorScheme(
    primary = DarkPrimary,
    onPrimary = DarkOnPrimary,
    primaryContainer = DarkPrimaryContainer,
    onPrimaryContainer = DarkOnPrimaryContainer,
    secondary = DarkSecondary,
    onSecondary = DarkOnSecondary,
    secondaryContainer = DarkSecondaryContainer,
    onSecondaryContainer = DarkOnSecondaryContainer,
    tertiary = DarkTertiary,
    onTertiary = DarkOnTertiary,
    tertiaryContainer = DarkTertiaryContainer,
    onTertiaryContainer = DarkOnTertiaryContainer,
    error = DarkError,
    onError = DarkOnError,
    errorContainer = DarkErrorContainer,
    onErrorContainer = DarkOnErrorContainer,
    background = DarkBackground,
    onBackground = DarkOnBackground,
    surface = DarkSurface,
    onSurface = DarkOnSurface,
    surfaceVariant = DarkSurfaceVariant,
    onSurfaceVariant = DarkOnSurfaceVariant,
    surfaceContainerLowest = DarkSurfaceContainerLowest,
    surfaceContainerLow = DarkSurfaceContainerLow,
    surfaceContainer = DarkSurfaceContainer,
    surfaceContainerHigh = DarkSurfaceContainerHigh,
    surfaceContainerHighest = DarkSurfaceContainerHighest,
    outline = DarkOutline,
    outlineVariant = DarkOutlineVariant
)

@Immutable
data class VoiceAgentSemanticColors(
    val success: Color,
    val onSuccess: Color,
    val successContainer: Color,
    val onSuccessContainer: Color,
    val warning: Color,
    val onWarning: Color,
    val warningContainer: Color,
    val onWarningContainer: Color
)

val LightSemanticColors = VoiceAgentSemanticColors(
    success = Color(0xFF146C43),
    onSuccess = Color(0xFFFFFFFF),
    successContainer = Color(0xFFD1F2DF),
    onSuccessContainer = Color(0xFF07311D),
    warning = LightTertiary,
    onWarning = LightOnTertiary,
    warningContainer = LightTertiaryContainer,
    onWarningContainer = LightOnTertiaryContainer
)

val DarkSemanticColors = VoiceAgentSemanticColors(
    success = Color(0xFF6DD59E),
    onSuccess = Color(0xFF00381F),
    successContainer = Color(0xFF0A5231),
    onSuccessContainer = Color(0xFFC2F5D7),
    warning = DarkTertiary,
    onWarning = DarkOnTertiary,
    warningContainer = DarkTertiaryContainer,
    onWarningContainer = DarkOnTertiaryContainer
)

val LocalVoiceAgentSemanticColors = staticCompositionLocalOf { LightSemanticColors }
