package com.example.config

/**
 * SINGLE CONFIGURATION FILE FOR GOOGLE PLAY BILLING PRODUCT IDS.
 *
 * Replace these placeholder IDs with your Play Console subscription product IDs,
 * base plan IDs, and free-trial offer tags before publishing.
 */
object BillingConfig {
    const val SUB_MONTHLY_PRODUCT_ID = "voice_agent_pro_monthly"
    const val SUB_YEARLY_PRODUCT_ID = "voice_agent_pro_yearly"

    const val BASE_PLAN_MONTHLY = "monthly-standard"
    const val BASE_PLAN_YEARLY = "yearly-standard"
    const val FREE_TRIAL_OFFER_TAG = "free-trial-7d"

    /** Fallback display prices shown when Play Billing is offline or unconfigured in dev builds. */
    const val FALLBACK_MONTHLY_PRICE = "$4.99 / month"
    const val FALLBACK_YEARLY_PRICE = "$39.99 / year"
    const val OFFLINE_GRACE_PERIOD_MS = 7L * 24L * 60L * 60L * 1000L // 7 days cached grace
}
