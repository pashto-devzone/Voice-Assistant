package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.material3.windowsizeclass.ExperimentalMaterial3WindowSizeClassApi
import androidx.compose.material3.windowsizeclass.calculateWindowSizeClass
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.domain.model.ThemeMode
import com.example.ui.MainUiState
import com.example.ui.MainViewModel
import com.example.ui.VoiceAgentLoadingSplash
import com.example.ui.VoiceAgentRoot
import com.example.ui.i18n.AppStrings
import com.example.ui.i18n.LocalAppStrings
import com.example.ui.theme.VoiceAgentTheme
import dagger.hilt.android.AndroidEntryPoint

@AndroidEntryPoint
class MainActivity : ComponentActivity() {

    private val mainViewModel: MainViewModel by viewModels()

    @OptIn(ExperimentalMaterial3WindowSizeClassApi::class)
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val mainState by mainViewModel.uiState.collectAsStateWithLifecycle()
            val windowSizeClass = calculateWindowSizeClass(this)

            val readyPrefs = (mainState as? MainUiState.Ready)?.preferences
            val themeMode = readyPrefs?.themeMode ?: ThemeMode.SYSTEM
            val dynamicColor = readyPrefs?.dynamicColorEnabled ?: false
            val appStrings = AppStrings.forLanguage(readyPrefs?.preferredLanguageCode ?: "en")

            CompositionLocalProvider(
                LocalAppStrings provides appStrings,
                LocalLayoutDirection provides appStrings.layoutDirection
            ) {
                VoiceAgentTheme(
                    themeMode = themeMode,
                    dynamicColor = dynamicColor
                ) {
                    when (val current = mainState) {
                        is MainUiState.Loading -> VoiceAgentLoadingSplash()
                        is MainUiState.Ready -> VoiceAgentRoot(
                            startOnOnboarding = !current.preferences.onboardingCompleted,
                            widthSizeClass = windowSizeClass.widthSizeClass
                        )
                    }
                }
            }
        }
    }
}
