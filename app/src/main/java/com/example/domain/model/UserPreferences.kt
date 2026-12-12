package com.example.domain.model

enum class ThemeMode {
    SYSTEM,
    LIGHT,
    DARK
}

data class UserPreferences(
    val onboardingCompleted: Boolean = false,
    val wifiOnlyDownloads: Boolean = true,
    val preferredLanguageCode: String = "en",
    val activeLlmModelId: String? = null,
    val activeVoskModelId: String? = null,
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val dynamicColorEnabled: Boolean = false,
    val alwaysRunInBackground: Boolean = true,
    val wakeWordEnabled: Boolean = true,
    val wakeWordPhrase: String = "Agent",
    val userName: String = "",
    val speakResponsesEnabled: Boolean = true,
    val floatingOverlayEnabled: Boolean = false,
    val accessibilityConsentAccepted: Boolean = false,
    val batteryThermalGuardEnabled: Boolean = true,
    val restrictToAllowedApps: Boolean = false,
    val allowedPackageNames: Set<String> = emptySet(),
    val isProCached: Boolean = false,
    val activeSubscriptionProductId: String? = null,
    val lastEntitlementSyncMs: Long = 0L
)
