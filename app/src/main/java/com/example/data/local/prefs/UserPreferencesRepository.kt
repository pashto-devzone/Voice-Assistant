package com.example.data.local.prefs

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.domain.model.ThemeMode
import com.example.domain.model.UserPreferences
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

private val Context.voiceAgentDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "voice_agent_prefs"
)

@Singleton
class UserPreferencesRepository @Inject constructor(
    @ApplicationContext private val context: Context
) {
    private object Keys {
        val ONBOARDING_COMPLETED = booleanPreferencesKey("onboarding_completed")
        val WIFI_ONLY_DOWNLOADS = booleanPreferencesKey("wifi_only_downloads")
        val PREFERRED_LANGUAGE_CODE = stringPreferencesKey("preferred_language_code")
        val ACTIVE_LLM_MODEL_ID = stringPreferencesKey("active_llm_model_id")
        val ACTIVE_VOSK_MODEL_ID = stringPreferencesKey("active_vosk_model_id")
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val DYNAMIC_COLOR_ENABLED = booleanPreferencesKey("dynamic_color_enabled")
        val WAKE_WORD_ENABLED = booleanPreferencesKey("wake_word_enabled")
        val ALWAYS_RUN_IN_BACKGROUND = booleanPreferencesKey("always_run_in_background")
        val WAKE_WORD_PHRASE = stringPreferencesKey("wake_word_phrase")
        val USER_NAME = stringPreferencesKey("user_name")
        val SPEAK_RESPONSES_ENABLED = booleanPreferencesKey("speak_responses_enabled")
        val FLOATING_OVERLAY_ENABLED = booleanPreferencesKey("floating_overlay_enabled")
        val ACCESSIBILITY_CONSENT_ACCEPTED = booleanPreferencesKey("accessibility_consent_accepted")
        val BATTERY_THERMAL_GUARD_ENABLED = booleanPreferencesKey("battery_thermal_guard_enabled")
        val RESTRICT_TO_ALLOWED_APPS = booleanPreferencesKey("restrict_to_allowed_apps")
        val ALLOWED_PACKAGE_NAMES = stringSetPreferencesKey("allowed_package_names")
        val IS_PRO_CACHED = booleanPreferencesKey("is_pro_cached")
        val ACTIVE_SUB_PRODUCT_ID = stringPreferencesKey("active_sub_product_id")
        val LAST_ENTITLEMENT_SYNC_MS = longPreferencesKey("last_entitlement_sync_ms")
    }

    val preferencesFlow: Flow<UserPreferences> = context.voiceAgentDataStore.data.map { prefs ->
        val themeMode = prefs[Keys.THEME_MODE]?.let { raw ->
            runCatching { ThemeMode.valueOf(raw) }.getOrDefault(ThemeMode.SYSTEM)
        } ?: ThemeMode.SYSTEM

        UserPreferences(
            onboardingCompleted = prefs[Keys.ONBOARDING_COMPLETED] ?: false,
            wifiOnlyDownloads = prefs[Keys.WIFI_ONLY_DOWNLOADS] ?: true,
            preferredLanguageCode = prefs[Keys.PREFERRED_LANGUAGE_CODE] ?: "en",
            activeLlmModelId = prefs[Keys.ACTIVE_LLM_MODEL_ID],
            activeVoskModelId = prefs[Keys.ACTIVE_VOSK_MODEL_ID],
            themeMode = themeMode,
            dynamicColorEnabled = prefs[Keys.DYNAMIC_COLOR_ENABLED] ?: false,
            alwaysRunInBackground = prefs[Keys.ALWAYS_RUN_IN_BACKGROUND] ?: true,
            wakeWordEnabled = prefs[Keys.WAKE_WORD_ENABLED] ?: true,
            wakeWordPhrase = prefs[Keys.WAKE_WORD_PHRASE]?.takeIf { it.isNotBlank() } ?: "Agent",
            userName = prefs[Keys.USER_NAME] ?: "",
            speakResponsesEnabled = prefs[Keys.SPEAK_RESPONSES_ENABLED] ?: true,
            floatingOverlayEnabled = prefs[Keys.FLOATING_OVERLAY_ENABLED] ?: false,
            accessibilityConsentAccepted = prefs[Keys.ACCESSIBILITY_CONSENT_ACCEPTED] ?: false,
            batteryThermalGuardEnabled = prefs[Keys.BATTERY_THERMAL_GUARD_ENABLED] ?: true,
            restrictToAllowedApps = prefs[Keys.RESTRICT_TO_ALLOWED_APPS] ?: false,
            allowedPackageNames = prefs[Keys.ALLOWED_PACKAGE_NAMES] ?: emptySet(),
            isProCached = prefs[Keys.IS_PRO_CACHED] ?: false,
            activeSubscriptionProductId = prefs[Keys.ACTIVE_SUB_PRODUCT_ID],
            lastEntitlementSyncMs = prefs[Keys.LAST_ENTITLEMENT_SYNC_MS] ?: 0L
        )
    }

    suspend fun getSnapshot(): UserPreferences = preferencesFlow.first()

    suspend fun setOnboardingCompleted(completed: Boolean) {
        context.voiceAgentDataStore.edit { it[Keys.ONBOARDING_COMPLETED] = completed }
    }

    suspend fun setWifiOnlyDownloads(wifiOnly: Boolean) {
        context.voiceAgentDataStore.edit { it[Keys.WIFI_ONLY_DOWNLOADS] = wifiOnly }
    }

    suspend fun setPreferredLanguageCode(languageCode: String) {
        context.voiceAgentDataStore.edit { it[Keys.PREFERRED_LANGUAGE_CODE] = languageCode }
    }

    suspend fun setActiveLlmModelId(modelId: String?) {
        context.voiceAgentDataStore.edit { prefs ->
            if (modelId == null) prefs.remove(Keys.ACTIVE_LLM_MODEL_ID)
            else prefs[Keys.ACTIVE_LLM_MODEL_ID] = modelId
        }
    }

    suspend fun setActiveVoskModelId(modelId: String?) {
        context.voiceAgentDataStore.edit { prefs ->
            if (modelId == null) prefs.remove(Keys.ACTIVE_VOSK_MODEL_ID)
            else prefs[Keys.ACTIVE_VOSK_MODEL_ID] = modelId
        }
    }

    suspend fun setThemeMode(mode: ThemeMode) {
        context.voiceAgentDataStore.edit { it[Keys.THEME_MODE] = mode.name }
    }

    suspend fun setDynamicColorEnabled(enabled: Boolean) {
        context.voiceAgentDataStore.edit { it[Keys.DYNAMIC_COLOR_ENABLED] = enabled }
    }

    suspend fun setAlwaysRunInBackground(enabled: Boolean) {
        context.voiceAgentDataStore.edit { it[Keys.ALWAYS_RUN_IN_BACKGROUND] = enabled }
    }

    suspend fun setWakeWordEnabled(enabled: Boolean) {
        context.voiceAgentDataStore.edit { it[Keys.WAKE_WORD_ENABLED] = enabled }
    }

    suspend fun setWakeWordPhrase(phrase: String) {
        context.voiceAgentDataStore.edit { it[Keys.WAKE_WORD_PHRASE] = phrase.trim() }
    }

    suspend fun setUserName(name: String) {
        context.voiceAgentDataStore.edit { it[Keys.USER_NAME] = name.trim() }
    }

    suspend fun setSpeakResponsesEnabled(enabled: Boolean) {
        context.voiceAgentDataStore.edit { it[Keys.SPEAK_RESPONSES_ENABLED] = enabled }
    }

    suspend fun setFloatingOverlayEnabled(enabled: Boolean) {
        context.voiceAgentDataStore.edit { it[Keys.FLOATING_OVERLAY_ENABLED] = enabled }
    }

    suspend fun setAccessibilityConsentAccepted(accepted: Boolean) {
        context.voiceAgentDataStore.edit { it[Keys.ACCESSIBILITY_CONSENT_ACCEPTED] = accepted }
    }

    suspend fun setBatteryThermalGuardEnabled(enabled: Boolean) {
        context.voiceAgentDataStore.edit { it[Keys.BATTERY_THERMAL_GUARD_ENABLED] = enabled }
    }

    suspend fun setRestrictToAllowedApps(restrict: Boolean) {
        context.voiceAgentDataStore.edit { it[Keys.RESTRICT_TO_ALLOWED_APPS] = restrict }
    }

    suspend fun toggleAllowedPackage(packageName: String, allowed: Boolean) {
        context.voiceAgentDataStore.edit { prefs ->
            val current = prefs[Keys.ALLOWED_PACKAGE_NAMES]?.toMutableSet() ?: mutableSetOf()
            if (allowed) current.add(packageName) else current.remove(packageName)
            prefs[Keys.ALLOWED_PACKAGE_NAMES] = current
        }
    }

    suspend fun setAllowedPackages(packages: Set<String>) {
        context.voiceAgentDataStore.edit { it[Keys.ALLOWED_PACKAGE_NAMES] = packages }
    }

    suspend fun updateEntitlementCache(isPro: Boolean, productId: String?, syncedAtMs: Long) {
        context.voiceAgentDataStore.edit { prefs ->
            prefs[Keys.IS_PRO_CACHED] = isPro
            if (productId == null) prefs.remove(Keys.ACTIVE_SUB_PRODUCT_ID)
            else prefs[Keys.ACTIVE_SUB_PRODUCT_ID] = productId
            prefs[Keys.LAST_ENTITLEMENT_SYNC_MS] = syncedAtMs
        }
    }

    suspend fun importPreferences(imported: UserPreferences) {
        context.voiceAgentDataStore.edit { prefs ->
            prefs[Keys.WIFI_ONLY_DOWNLOADS] = imported.wifiOnlyDownloads
            prefs[Keys.PREFERRED_LANGUAGE_CODE] = imported.preferredLanguageCode
            prefs[Keys.THEME_MODE] = imported.themeMode.name
            prefs[Keys.DYNAMIC_COLOR_ENABLED] = imported.dynamicColorEnabled
            prefs[Keys.ALWAYS_RUN_IN_BACKGROUND] = imported.alwaysRunInBackground
            prefs[Keys.WAKE_WORD_ENABLED] = imported.wakeWordEnabled
            prefs[Keys.WAKE_WORD_PHRASE] = imported.wakeWordPhrase
            prefs[Keys.USER_NAME] = imported.userName
            prefs[Keys.SPEAK_RESPONSES_ENABLED] = imported.speakResponsesEnabled
            prefs[Keys.BATTERY_THERMAL_GUARD_ENABLED] = imported.batteryThermalGuardEnabled
            prefs[Keys.RESTRICT_TO_ALLOWED_APPS] = imported.restrictToAllowedApps
            prefs[Keys.ALLOWED_PACKAGE_NAMES] = imported.allowedPackageNames
        }
    }
}
