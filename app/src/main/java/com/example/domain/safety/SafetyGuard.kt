package com.example.domain.safety

import com.example.domain.agent.AgentActionJson
import com.example.domain.agent.AgentActionType
import com.example.domain.agent.ScreenSnapshot

enum class RiskCategory(val label: String) {
    SEND_MESSAGE("Sending a message"),
    PAYMENT("Financial or payment action"),
    DELETE("Deleting content"),
    INSTALL_OR_UNINSTALL("Installing or removing an app")
}

object SafetyGuard {

    private val blockedPackageKeywords = listOf(
        "bank",
        "wallet",
        "paypal",
        "venmo",
        "cashapp",
        "stripe",
        "revolut",
        "monzo",
        "wise",
        "easypaisa",
        "jazzcash",
        "sadapay",
        "nayapay",
        "meezan",
        "hbl",
        "1password",
        "bitwarden",
        "lastpass",
        "keepass",
        "authenticator",
        "com.android.vending" // Play Store purchases guard
    )

    private val sendKeywords = listOf("send", "post", "tweet", "reply", "submit", "بھیجیں", "ارسال")
    private val paymentKeywords = listOf("pay", "checkout", "purchase", "buy now", "transfer", "confirm order", "ادائیگی")
    private val deleteKeywords = listOf("delete", "remove", "erase", "trash", "clear all", "حذف")
    private val installKeywords = listOf("install", "uninstall", "update app", "remove app")

    fun isBlockedSensitiveScreen(snapshot: ScreenSnapshot): String? {
        if (snapshot.hasPasswordField) {
            return "Protected password field detected. Voice Agent never reads or acts on password screens."
        }
        val pkgLower = snapshot.packageName.lowercase()
        if (blockedPackageKeywords.any { pkgLower.contains(it) }) {
            return "Protected financial or credential app (${snapshot.packageName}). Automation blocked for safety."
        }
        return null
    }

    fun detectRiskyAction(action: AgentActionJson, targetNodeLabel: String?): RiskCategory? {
        if (action.action != AgentActionType.TAP && action.action != AgentActionType.LONG_PRESS) {
            return null
        }
        val combined = listOfNotNull(
            action.targetText,
            action.targetDescription,
            action.targetId,
            targetNodeLabel,
            action.reason
        ).joinToString(" ").lowercase()

        return when {
            paymentKeywords.any { combined.contains(it) } -> RiskCategory.PAYMENT
            deleteKeywords.any { combined.contains(it) } -> RiskCategory.DELETE
            installKeywords.any { combined.contains(it) } -> RiskCategory.INSTALL_OR_UNINSTALL
            sendKeywords.any { combined.contains(it) } -> RiskCategory.SEND_MESSAGE
            else -> null
        }
    }

    fun isPackageAllowed(
        packageName: String,
        restrictToAllowedApps: Boolean,
        allowedPackages: Set<String>
    ): Boolean {
        if (!restrictToAllowedApps) return true
        if (packageName.isBlank()) return true
        return allowedPackages.contains(packageName)
    }
}
