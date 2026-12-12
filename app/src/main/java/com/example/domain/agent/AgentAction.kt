package com.example.domain.agent

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
enum class AgentActionType {
    @SerialName("tap") TAP,
    @SerialName("long_press") LONG_PRESS,
    @SerialName("type") TYPE,
    @SerialName("scroll") SCROLL,
    @SerialName("swipe") SWIPE,
    @SerialName("back") BACK,
    @SerialName("home") HOME,
    @SerialName("recents") RECENTS,
    @SerialName("open_app") OPEN_APP,
    @SerialName("done") DONE,
    @SerialName("fail") FAIL
}

@Serializable
data class AgentActionJson(
    val action: AgentActionType,
    val targetText: String? = null,
    val targetId: String? = null,
    val targetDescription: String? = null,
    val nodeIndex: Int? = null,
    val inputText: String? = null,
    val direction: String? = null,
    val packageOrAppName: String? = null,
    val reason: String? = null
)

data class AccessibilityNodeInfoSummary(
    val index: Int,
    val className: String,
    val text: String,
    val contentDescription: String,
    val viewId: String,
    val clickable: Boolean,
    val editable: Boolean,
    val scrollable: Boolean,
    val isPassword: Boolean,
    val boundsLabel: String
)

data class ScreenSnapshot(
    val packageName: String,
    val nodes: List<AccessibilityNodeInfoSummary>,
    val compactTreeText: String,
    val hasPasswordField: Boolean,
    val screenHash: Int
)

data class PendingSafetyPrompt(
    val id: String,
    val actionSummary: String,
    val riskReason: String,
    val targetPackage: String
)

data class AgentRunStatus(
    val isRunning: Boolean = false,
    val activeCommand: String = "",
    val currentStep: Int = 0,
    val maxSteps: Int = 10,
    val latestStepLabel: String = "",
    val pendingSafetyPrompt: PendingSafetyPrompt? = null
)
