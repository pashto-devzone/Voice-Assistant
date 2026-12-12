package com.example.billing

import com.example.config.BillingConfig
import com.example.data.local.prefs.UserPreferencesRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

data class EntitlementState(
    val isPro: Boolean,
    val activeProductId: String?,
    val isOfflineGraceActive: Boolean,
    val lastSyncedMs: Long
)

/**
 * Single gating source of truth for Voice Agent Pro features.
 * Easily adjust feature checks here without touching UI or service classes.
 */
@Singleton
class EntitlementManager @Inject constructor(
    private val preferencesRepository: UserPreferencesRepository
) {
    val entitlementState: Flow<EntitlementState> = preferencesRepository.preferencesFlow.map { prefs ->
        val withinGrace = prefs.isProCached &&
            (System.currentTimeMillis() - prefs.lastEntitlementSyncMs) <= BillingConfig.OFFLINE_GRACE_PERIOD_MS
        EntitlementState(
            isPro = prefs.isProCached,
            activeProductId = prefs.activeSubscriptionProductId,
            isOfflineGraceActive = withinGrace,
            lastSyncedMs = prefs.lastEntitlementSyncMs
        )
    }

    suspend fun updateFromBilling(isPro: Boolean, productId: String?) {
        preferencesRepository.updateEntitlementCache(
            isPro = isPro,
            productId = productId,
            syncedAtMs = System.currentTimeMillis()
        )
    }

    fun canUseUnlimitedRoutines(state: EntitlementState): Boolean = state.isPro
    fun canUseWakeWord(state: EntitlementState): Boolean = state.isPro
    fun maxFreeRoutines(): Int = 3
}
