package com.example.ui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.platform.LocalContext
import com.example.domain.model.ThemeMode

object VoiceAgentThemeExtras {
    val semanticColors: VoiceAgentSemanticColors
        @Composable
        @ReadOnlyComposable
        get() = LocalVoiceAgentSemanticColors.current
}

@Composable
fun VoiceAgentTheme(
    themeMode: ThemeMode = ThemeMode.SYSTEM,
    dynamicColor: Boolean = false,
    content: @Composable () -> Unit
) {
    val darkTheme = when (themeMode) {
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
    }

    val colorScheme = when {
        dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
            val context = LocalContext.current
            if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        }
        darkTheme -> VoiceAgentDarkColorScheme
        else -> VoiceAgentLightColorScheme
    }

    val semanticColors = if (darkTheme) DarkSemanticColors else LightSemanticColors

    CompositionLocalProvider(LocalVoiceAgentSemanticColors provides semanticColors) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = VoiceAgentTypography,
            shapes = VoiceAgentShapes,
            content = content
        )
    }
}
