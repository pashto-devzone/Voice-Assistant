package com.example.accessibility

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.content.Intent
import android.graphics.Path
import android.graphics.Rect
import android.os.Bundle
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import com.example.domain.agent.AccessibilityNodeInfoSummary
import com.example.domain.agent.AgentActionJson
import com.example.domain.agent.AgentActionType
import com.example.domain.agent.ScreenSnapshot
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class VoiceAgentAccessibilityService : AccessibilityService(), AccessibilityDriver {

    override fun onServiceConnected() {
        super.onServiceConnected()
        AccessibilityBridge.attach(this)
    }

    override fun onUnbind(intent: Intent?): Boolean {
        AccessibilityBridge.detach()
        return super.onUnbind(intent)
    }

    override fun onDestroy() {
        AccessibilityBridge.detach()
        super.onDestroy()
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        val pkg = event?.packageName?.toString()
        if (!pkg.isNullOrBlank()) {
            AccessibilityBridge.onForegroundPackageChanged(pkg)
        }
    }

    override fun onInterrupt() {
        // No persistent interruption state needed
    }

    override suspend fun captureSnapshot(): ScreenSnapshot? = withContext(Dispatchers.Main) {
        val root = rootInActiveWindow ?: return@withContext null
        val pkg = root.packageName?.toString().orEmpty()
        val summaries = mutableListOf<AccessibilityNodeInfoSummary>()
        var hasPassword = false

        fun traverse(node: AccessibilityNodeInfo?, depth: Int) {
            if (node == null || summaries.size >= MAX_TREE_NODES || depth > MAX_TREE_DEPTH) return
            if (node.isPassword) hasPassword = true

            val text = node.text?.toString()?.trim().orEmpty()
            val desc = node.contentDescription?.toString()?.trim().orEmpty()
            val viewId = node.viewIdResourceName?.substringAfterLast("/")?.trim().orEmpty()

            val isUseful = node.isClickable ||
                node.isEditable ||
                node.isScrollable ||
                node.isPassword ||
                text.isNotEmpty() ||
                desc.isNotEmpty() ||
                viewId.isNotEmpty()

            if (isUseful && node.isVisibleToUser) {
                val rect = Rect()
                node.getBoundsInScreen(rect)
                val shortClass = node.className?.toString()?.substringAfterLast(".") ?: "View"
                summaries.add(
                    AccessibilityNodeInfoSummary(
                        index = summaries.size,
                        className = shortClass,
                        text = if (node.isPassword) "[PASSWORD]" else text.take(80),
                        contentDescription = desc.take(80),
                        viewId = viewId,
                        clickable = node.isClickable,
                        editable = node.isEditable,
                        scrollable = node.isScrollable,
                        isPassword = node.isPassword,
                        boundsLabel = "${rect.centerX()},${rect.centerY()}"
                    )
                )
            }

            for (i in 0 until node.childCount) {
                traverse(node.getChild(i), depth + 1)
            }
        }

        traverse(root, 0)

        val compactTree = buildString {
            append("pkg=$pkg\n")
            summaries.forEach { n ->
                append("[${n.index}] ${n.className}")
                if (n.text.isNotEmpty()) append(" text=\"${n.text}\"")
                if (n.contentDescription.isNotEmpty()) append(" desc=\"${n.contentDescription}\"")
                if (n.viewId.isNotEmpty()) append(" id=${n.viewId}")
                if (n.clickable) append(" clickable")
                if (n.editable) append(" editable")
                if (n.scrollable) append(" scrollable")
                append("\n")
            }
        }

        ScreenSnapshot(
            packageName = pkg,
            nodes = summaries,
            compactTreeText = compactTree,
            hasPasswordField = hasPassword,
            screenHash = compactTree.hashCode()
        )
    }

    override suspend fun execute(action: AgentActionJson): AccessibilityExecutionResult =
        withContext(Dispatchers.Main) {
            when (action.action) {
                AgentActionType.BACK -> {
                    val ok = performGlobalAction(GLOBAL_ACTION_BACK)
                    toResult(ok, "Navigated back")
                }
                AgentActionType.HOME -> {
                    val ok = performGlobalAction(GLOBAL_ACTION_HOME)
                    toResult(ok, "Navigated home")
                }
                AgentActionType.RECENTS -> {
                    val ok = performGlobalAction(GLOBAL_ACTION_RECENTS)
                    toResult(ok, "Opened recent apps")
                }
                AgentActionType.SCROLL -> performScroll(action.direction ?: "down")
                AgentActionType.SWIPE -> performSwipe(action.direction ?: "down")
                AgentActionType.TAP -> clickMatchingNode(action, longPress = false)
                AgentActionType.LONG_PRESS -> clickMatchingNode(action, longPress = true)
                AgentActionType.TYPE -> typeIntoNode(action)
                AgentActionType.OPEN_APP -> {
                    AccessibilityExecutionResult.Failure("App opening is handled by the intent launcher.")
                }
                AgentActionType.DONE -> AccessibilityExecutionResult.Success(action.reason ?: "Completed")
                AgentActionType.FAIL -> AccessibilityExecutionResult.Failure(action.reason ?: "Unable to complete")
            }
        }

    private fun clickMatchingNode(
        action: AgentActionJson,
        longPress: Boolean
    ): AccessibilityExecutionResult {
        val root = rootInActiveWindow
            ?: return AccessibilityExecutionResult.Failure("No active window available.")
        val target = findTargetNode(root, action)
            ?: return AccessibilityExecutionResult.Failure(
                "Could not find target (${action.targetText ?: action.targetDescription ?: action.targetId ?: action.nodeIndex})."
            )

        var clickableNode: AccessibilityNodeInfo? = target
        while (clickableNode != null && !(if (longPress) clickableNode.isLongClickable else clickableNode.isClickable)) {
            clickableNode = clickableNode.parent
        }
        val actNode = clickableNode ?: target
        val op = if (longPress) AccessibilityNodeInfo.ACTION_LONG_CLICK else AccessibilityNodeInfo.ACTION_CLICK
        val success = actNode.performAction(op)
        if (success) {
            val label = target.text?.toString() ?: target.contentDescription?.toString() ?: "element"
            return AccessibilityExecutionResult.Success(
                if (longPress) "Long-pressed $label" else "Tapped $label"
            )
        }

        // Coordinate gesture fallback for custom Compose/Canvas views
        val rect = Rect()
        target.getBoundsInScreen(rect)
        if (!rect.isEmpty) {
            val path = Path().apply { moveTo(rect.centerX().toFloat(), rect.centerY().toFloat()) }
            val stroke = GestureDescription.StrokeDescription(path, 0L, if (longPress) 600L else 60L)
            val gesture = GestureDescription.Builder().addStroke(stroke).build()
            val dispatched = dispatchGesture(gesture, null, null)
            return toResult(dispatched, "Tapped screen at (${rect.centerX()}, ${rect.centerY()})")
        }

        return AccessibilityExecutionResult.Failure("Tap action was rejected by target view.")
    }

    private fun typeIntoNode(action: AgentActionJson): AccessibilityExecutionResult {
        val textToType = action.inputText.orEmpty()
        val root = rootInActiveWindow
            ?: return AccessibilityExecutionResult.Failure("No active window available.")

        val target = findTargetNode(root, action)
            ?: findFirstEditable(root)
            ?: return AccessibilityExecutionResult.Failure("No editable text field found on screen.")

        if (target.isPassword) {
            return AccessibilityExecutionResult.Failure("Blocked typing into a password field.")
        }

        target.performAction(AccessibilityNodeInfo.ACTION_FOCUS)
        val args = Bundle().apply {
            putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, textToType)
        }
        val ok = target.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, args)
        return toResult(ok, "Typed \"$textToType\"")
    }

    private fun performScroll(direction: String): AccessibilityExecutionResult {
        val root = rootInActiveWindow
            ?: return AccessibilityExecutionResult.Failure("No active window available.")
        val scrollable = findFirstScrollable(root)
        val forward = direction.equals("down", true) || direction.equals("right", true)
        if (scrollable != null) {
            val op = if (forward) {
                AccessibilityNodeInfo.ACTION_SCROLL_FORWARD
            } else {
                AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD
            }
            if (scrollable.performAction(op)) {
                return AccessibilityExecutionResult.Success("Scrolled $direction")
            }
        }
        return performSwipe(direction)
    }

    private fun performSwipe(direction: String): AccessibilityExecutionResult {
        val metrics = resources.displayMetrics
        val cx = metrics.widthPixels / 2f
        val cy = metrics.heightPixels / 2f
        val dx = metrics.widthPixels * 0.3f
        val dy = metrics.heightPixels * 0.25f

        val path = Path().apply {
            when (direction.lowercase()) {
                "up" -> {
                    moveTo(cx, cy - dy)
                    lineTo(cx, cy + dy)
                }
                "left" -> {
                    moveTo(cx + dx, cy)
                    lineTo(cx - dx, cy)
                }
                "right" -> {
                    moveTo(cx - dx, cy)
                    lineTo(cx + dx, cy)
                }
                else -> {
                    moveTo(cx, cy + dy)
                    lineTo(cx, cy - dy)
                }
            }
        }
        val gesture = GestureDescription.Builder()
            .addStroke(GestureDescription.StrokeDescription(path, 0L, 260L))
            .build()
        val ok = dispatchGesture(gesture, null, null)
        return toResult(ok, "Swiped $direction")
    }

    private fun findTargetNode(root: AccessibilityNodeInfo, action: AgentActionJson): AccessibilityNodeInfo? {
        val allVisible = mutableListOf<AccessibilityNodeInfo>()
        fun collect(node: AccessibilityNodeInfo?) {
            if (node == null || allVisible.size >= MAX_TREE_NODES) return
            val text = node.text?.toString()?.trim().orEmpty()
            val desc = node.contentDescription?.toString()?.trim().orEmpty()
            val viewId = node.viewIdResourceName?.substringAfterLast("/")?.trim().orEmpty()
            val isUseful = node.isClickable || node.isEditable || node.isScrollable ||
                node.isPassword || text.isNotEmpty() || desc.isNotEmpty() || viewId.isNotEmpty()
            if (isUseful && node.isVisibleToUser) {
                allVisible.add(node)
            }
            for (i in 0 until node.childCount) collect(node.getChild(i))
        }
        collect(root)

        action.nodeIndex?.let { idx ->
            if (idx in allVisible.indices) return allVisible[idx]
        }
        action.targetId?.takeIf { it.isNotBlank() }?.let { id ->
            allVisible.firstOrNull {
                it.viewIdResourceName?.substringAfterLast("/")?.equals(id, ignoreCase = true) == true
            }?.let { return it }
        }
        action.targetText?.takeIf { it.isNotBlank() }?.let { query ->
            allVisible.firstOrNull {
                it.text?.toString()?.contains(query, ignoreCase = true) == true
            }?.let { return it }
        }
        action.targetDescription?.takeIf { it.isNotBlank() }?.let { query ->
            allVisible.firstOrNull {
                it.contentDescription?.toString()?.contains(query, ignoreCase = true) == true
            }?.let { return it }
        }
        return null
    }

    private fun findFirstScrollable(node: AccessibilityNodeInfo?): AccessibilityNodeInfo? {
        if (node == null) return null
        if (node.isScrollable && node.isVisibleToUser) return node
        for (i in 0 until node.childCount) {
            findFirstScrollable(node.getChild(i))?.let { return it }
        }
        return null
    }

    private fun findFirstEditable(node: AccessibilityNodeInfo?): AccessibilityNodeInfo? {
        if (node == null) return null
        if (node.isEditable && node.isVisibleToUser) return node
        for (i in 0 until node.childCount) {
            findFirstEditable(node.getChild(i))?.let { return it }
        }
        return null
    }

    private fun toResult(success: Boolean, msg: String): AccessibilityExecutionResult {
        return if (success) {
            AccessibilityExecutionResult.Success(msg)
        } else {
            AccessibilityExecutionResult.Failure("Action failed: $msg")
        }
    }

    companion object {
        private const val MAX_TREE_NODES = 70
        private const val MAX_TREE_DEPTH = 18
    }
}
