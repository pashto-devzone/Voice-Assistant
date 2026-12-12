package com.example.ui.navigation

import kotlinx.serialization.Serializable

@Serializable
data object OnboardingRoute

@Serializable
data object AssistantRoute

@Serializable
data object RoutinesRoute

@Serializable
data object ModelsRoute

@Serializable
data object SettingsRoute

// Dedicated Settings sub-pages (splitting data cleanly across pages)
@Serializable
data object LanguageVoiceSettingsRoute

@Serializable
data object AccessibilitySettingsRoute

@Serializable
data object PerAppPermissionsRoute

@Serializable
data object StorageHardwareSettingsRoute

@Serializable
data object SubscriptionRoute

@Serializable
data object PrivacyPolicyRoute

@Serializable
data object AboutRoute
