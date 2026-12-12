package com.example.domain.agent

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.AlarmClock
import android.provider.Settings
import com.example.accessibility.AccessibilityBridge
import com.example.accessibility.AccessibilityExecutionResult
import com.example.automation.ScheduleParser
import com.example.automation.TaskScheduler
import com.example.data.local.db.ActionLogEntity
import com.example.data.local.db.AgentDao
import com.example.data.local.db.CommandHistoryEntity
import com.example.data.local.db.DownloadStatusRecord
import com.example.data.local.db.ModelDownloadDao
import com.example.data.local.prefs.UserPreferencesRepository
import com.example.data.speech.AndroidTtsSpeaker
import com.example.domain.llm.LlmGenerationRequest
import com.example.domain.llm.LlmLoadConfig
import com.example.domain.llm.LocalLlmRuntime
import com.example.domain.router.DeviceSettingTarget
import com.example.domain.router.IntentRouter
import com.example.domain.router.RoutedIntent
import com.example.domain.router.ScrollDirection
import com.example.domain.router.SystemNavAction
import com.example.domain.safety.SafetyGuard
import com.example.ui.i18n.AppStrings
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class AgentLoopOrchestrator @Inject constructor(
    @ApplicationContext private val context: Context,
    private val preferencesRepository: UserPreferencesRepository,
    private val modelDownloadDao: ModelDownloadDao,
    private val agentDao: AgentDao,
    private val localLlmRuntime: LocalLlmRuntime,
    private val deviceHealthMonitor: DeviceHealthMonitor,
    private val ttsSpeaker: AndroidTtsSpeaker,
    private val taskScheduler: TaskScheduler,
    private val json: Json
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val _runStatus = MutableStateFlow(AgentRunStatus())
    val runStatus: StateFlow<AgentRunStatus> = _runStatus.asStateFlow()

    private var activeJob: Job? = null
    private var safetyConfirmationDeferred: CompletableDeferred<Boolean>? = null

    init {
        // Observe app-opened triggers from AccessibilityService when connected
        scope.launch {
            AccessibilityBridge.appOpenedEvents.collect { pkg ->
                val tasks = agentDao.getEnabledScheduledTasks()
                    .filter { it.triggerType == "APP_OPENED" && it.triggerParam.equals(pkg, ignoreCase = true) }
                tasks.forEach { task ->
                    if (!_runStatus.value.isRunning) {
                        val summary = executeCommand(task.commandText, sourceLabel = "App Trigger ($pkg)")
                        agentDao.updateTaskExecution(task.id, System.currentTimeMillis(), summary)
                    }
                }
            }
        }
    }

    fun startCommandAsync(rawCommand: String, sourceLabel: String = "Voice") {
        activeJob?.cancel()
        activeJob = scope.launch {
            executeCommand(rawCommand, sourceLabel)
        }
    }

    fun stopActiveRun() {
        safetyConfirmationDeferred?.complete(false)
        safetyConfirmationDeferred = null
        activeJob?.cancel()
        activeJob = null
        _runStatus.value = AgentRunStatus(isRunning = false, latestStepLabel = "Stopped")
    }

    fun resolveSafetyPrompt(approved: Boolean) {
        safetyConfirmationDeferred?.complete(approved)
        safetyConfirmationDeferred = null
        _runStatus.value = _runStatus.value.copy(pendingSafetyPrompt = null)
    }

    suspend fun executeCommand(rawCommand: String, sourceLabel: String = "Voice"): String {
        val trimmed = rawCommand.trim()
        if (trimmed.isEmpty()) return "Empty command."

        val prefs = preferencesRepository.getSnapshot()
        val lang = prefs.preferredLanguageCode
        val sessionId = UUID.randomUUID().toString().take(8)

        _runStatus.value = AgentRunStatus(
            isRunning = true,
            activeCommand = trimmed,
            currentStep = 0,
            maxSteps = MAX_STEPS,
            latestStepLabel = "Routing command…"
        )

        // 1. Check custom user-defined voice shortcuts first
        val shortcutMatch = agentDao.getAllShortcuts().firstOrNull {
            it.spokenPhrase.equals(trimmed, ignoreCase = true)
        }
        val effectiveCommand = shortcutMatch?.targetCommand ?: trimmed

        // 2. Check saved multi-step routines
        val routineMatch = agentDao.getAllRoutines().firstOrNull {
            it.voiceTrigger.equals(effectiveCommand, ignoreCase = true) ||
                it.name.equals(effectiveCommand, ignoreCase = true)
        }
        if (routineMatch != null) {
            val steps = runCatching { json.decodeFromString<List<String>>(routineMatch.stepsJson) }
                .getOrDefault(emptyList())
            val results = mutableListOf<String>()
            for ((idx, stepCmd) in steps.withIndex()) {
                _runStatus.value = _runStatus.value.copy(
                    currentStep = idx + 1,
                    maxSteps = steps.size.coerceAtLeast(1),
                    latestStepLabel = stepCmd
                )
                results += executeSingleCommand(stepCmd, sessionId, idx + 1, prefs.restrictToAllowedApps, prefs.allowedPackageNames, lang)
            }
            val summary = "Ran routine \"${routineMatch.name}\" (${results.size} steps)."
            recordHistory(trimmed, summary, "Routine", results.joinToString(" → "), lang, prefs.speakResponsesEnabled)
            _runStatus.value = AgentRunStatus(isRunning = false)
            return summary
        }

        val resultText = executeSingleCommand(
            command = effectiveCommand,
            sessionId = sessionId,
            initialStep = 1,
            restrictToAllowedApps = prefs.restrictToAllowedApps,
            allowedPackages = prefs.allowedPackageNames,
            languageCode = lang
        )

        _runStatus.value = AgentRunStatus(isRunning = false)
        return resultText
    }

    private suspend fun executeSingleCommand(
        command: String,
        sessionId: String,
        initialStep: Int,
        restrictToAllowedApps: Boolean,
        allowedPackages: Set<String>,
        languageCode: String
    ): String {
        val prefs = preferencesRepository.getSnapshot()

        return when (val routed = IntentRouter.route(command)) {
            is RoutedIntent.OpenApp -> {
                val reply = launchAppByQuery(routed.appQuery, restrictToAllowedApps, allowedPackages)
                logStep(sessionId, initialStep, "system", "OPEN_APP", routed.appQuery, reply)
                recordHistory(command, reply, "Fast Rule", "OPEN_APP: ${routed.appQuery}", languageCode, prefs.speakResponsesEnabled)
                reply
            }

            is RoutedIntent.Navigation -> {
                val actionType = when (routed.action) {
                    SystemNavAction.BACK -> AgentActionType.BACK
                    SystemNavAction.HOME -> AgentActionType.HOME
                    SystemNavAction.RECENTS -> AgentActionType.RECENTS
                }
                val exec = AccessibilityBridge.execute(AgentActionJson(action = actionType))
                val reply = execToMessage(exec)
                logStep(sessionId, initialStep, "system", actionType.name, routed.action.name, reply)
                recordHistory(command, reply, "Fast Rule", actionType.name, languageCode, prefs.speakResponsesEnabled)
                reply
            }

            is RoutedIntent.Scroll -> {
                val dir = when (routed.direction) {
                    ScrollDirection.UP -> "up"
                    ScrollDirection.DOWN -> "down"
                    ScrollDirection.LEFT -> "left"
                    ScrollDirection.RIGHT -> "right"
                }
                val exec = AccessibilityBridge.execute(AgentActionJson(action = AgentActionType.SCROLL, direction = dir))
                val reply = execToMessage(exec)
                logStep(sessionId, initialStep, "system", "SCROLL", dir, reply)
                recordHistory(command, reply, "Fast Rule", "SCROLL $dir", languageCode, prefs.speakResponsesEnabled)
                reply
            }

            is RoutedIntent.CallTarget -> {
                val reply = openDialer(routed.target)
                logStep(sessionId, initialStep, "dialer", "CALL", routed.target, reply)
                recordHistory(command, reply, "Fast Rule", "DIAL ${routed.target}", languageCode, prefs.speakResponsesEnabled)
                reply
            }

            is RoutedIntent.SetAlarm -> {
                val reply = launchAlarmClock(routed.hour24, routed.minute, routed.label)
                logStep(sessionId, initialStep, "clock", "SET_ALARM", "${routed.hour24}:${routed.minute}", reply)
                recordHistory(command, reply, "Fast Rule", "ALARM ${routed.hour24}:${routed.minute}", languageCode, prefs.speakResponsesEnabled)
                reply
            }

            is RoutedIntent.ToggleSetting -> {
                val reply = openDeviceSetting(routed.target)
                logStep(sessionId, initialStep, "settings", "SETTING", routed.target.name, reply)
                recordHistory(command, reply, "Fast Rule", routed.target.name, languageCode, prefs.speakResponsesEnabled)
                reply
            }

            is RoutedIntent.ScheduleTask -> {
                val parsed = ScheduleParser.parseVoiceSchedule(routed.rawExpression)
                taskScheduler.scheduleTask(parsed)
                val reply = "Scheduled \"${parsed.commandText}\" (${parsed.recurrence.lowercase()} at ${
                    "%02d:%02d".format(parsed.hour24, parsed.minute)
                })."
                logStep(sessionId, initialStep, "scheduler", "SCHEDULE", parsed.commandText, reply)
                recordHistory(command, reply, "Scheduler", reply, languageCode, prefs.speakResponsesEnabled)
                reply
            }

            is RoutedIntent.ComplexLlmTask -> {
                runLlmAgentLoop(
                    command = routed.rawCommand,
                    sessionId = sessionId,
                    restrictToAllowedApps = restrictToAllowedApps,
                    allowedPackages = allowedPackages,
                    languageCode = languageCode,
                    speakReply = prefs.speakResponsesEnabled,
                    batteryThermalGuard = prefs.batteryThermalGuardEnabled
                )
            }
        }
    }

    private suspend fun runLlmAgentLoop(
        command: String,
        sessionId: String,
        restrictToAllowedApps: Boolean,
        allowedPackages: Set<String>,
        languageCode: String,
        speakReply: Boolean,
        batteryThermalGuard: Boolean
    ): String {
        if (batteryThermalGuard) {
            val health = deviceHealthMonitor.inspect()
            if (health.shouldPauseHeavyModels) {
                val msg = health.advisoryMessage ?: "Paused due to battery/thermal guard."
                recordHistory(command, msg, "Thermal/Battery Guard", msg, languageCode, speakReply)
                return msg
            }
        }

        if (!AccessibilityBridge.isConnected.value) {
            val msg = "Enable Phone Control in Settings → Phone Control & Safety to automate multi-step screen actions."
            recordHistory(command, msg, "Needs Accessibility", msg, languageCode, speakReply)
            return msg
        }

        val prefs = preferencesRepository.getSnapshot()
        val activeLlmId = prefs.activeLlmModelId
        val modelRecord = activeLlmId?.let { modelDownloadDao.getById(it) }
        if (modelRecord == null || modelRecord.status != DownloadStatusRecord.DOWNLOADED.name || modelRecord.localFilePath == null) {
            val msg = "Download and activate an offline language model in the Models tab first."
            recordHistory(command, msg, "Needs Model", msg, languageCode, speakReply)
            return msg
        }

        val loadResult = localLlmRuntime.loadModel(
            LlmLoadConfig(
                modelId = modelRecord.modelId,
                modelFilePath = modelRecord.localFilePath
            )
        )
        if (loadResult.isFailure) {
            val msg = loadResult.exceptionOrNull()?.localizedMessage ?: "Failed to load local model."
            recordHistory(command, msg, "Model Error", msg, languageCode, speakReply)
            return msg
        }

        val seenSignatures = mutableSetOf<String>()
        val stepSummaries = mutableListOf<String>()

        for (step in 1..MAX_STEPS) {
            _runStatus.value = _runStatus.value.copy(
                currentStep = step,
                maxSteps = MAX_STEPS,
                latestStepLabel = "Observing screen (step $step/$MAX_STEPS)…"
            )

            val snapshot = AccessibilityBridge.captureSnapshot()
                ?: return finishLoop(command, "No active screen available.", sessionId, stepSummaries, languageCode, speakReply)

            val safetyBlock = SafetyGuard.isBlockedSensitiveScreen(snapshot)
            if (safetyBlock != null) {
                logStep(sessionId, step, snapshot.packageName, "BLOCKED", "Sensitive Screen", safetyBlock)
                return finishLoop(command, safetyBlock, sessionId, stepSummaries, languageCode, speakReply)
            }

            if (!SafetyGuard.isPackageAllowed(snapshot.packageName, restrictToAllowedApps, allowedPackages)) {
                val blockedMsg = "App ${snapshot.packageName} is not permitted in Per-App Permissions."
                logStep(sessionId, step, snapshot.packageName, "BLOCKED", snapshot.packageName, blockedMsg)
                return finishLoop(command, blockedMsg, sessionId, stepSummaries, languageCode, speakReply)
            }

            val prompt = buildAgentPrompt(
                command = command,
                compactTree = snapshot.compactTreeText,
                languageCode = languageCode,
                agentName = prefs.wakeWordPhrase,
                userName = prefs.userName,
                priorSteps = stepSummaries
            )
            val generated = localLlmRuntime.generate(prompt)
            if (generated.isFailure) {
                val err = generated.exceptionOrNull()?.localizedMessage ?: "Local LLM inference failed."
                return finishLoop(command, err, sessionId, stepSummaries, languageCode, speakReply)
            }

            val rawOutput = generated.getOrThrow().text
            val parsedAction = parseAgentAction(rawOutput)
                ?: return finishLoop(command, rawOutput.take(240), sessionId, stepSummaries, languageCode, speakReply)

            val signature = "${snapshot.screenHash}:${parsedAction.action}:${parsedAction.targetText}:${parsedAction.nodeIndex}"
            if (!seenSignatures.add(signature)) {
                val loopMsg = "Stopped after detecting repeated screen action loop."
                logStep(sessionId, step, snapshot.packageName, "LOOP_STOP", signature, loopMsg)
                return finishLoop(command, loopMsg, sessionId, stepSummaries, languageCode, speakReply)
            }

            if (parsedAction.action == AgentActionType.DONE) {
                val doneMsg = parsedAction.reason ?: "Task completed."
                logStep(sessionId, step, snapshot.packageName, "DONE", "", doneMsg)
                stepSummaries += "Done"
                return finishLoop(command, doneMsg, sessionId, stepSummaries, languageCode, speakReply)
            }
            if (parsedAction.action == AgentActionType.FAIL) {
                val failMsg = parsedAction.reason ?: "Could not complete task on this screen."
                logStep(sessionId, step, snapshot.packageName, "FAIL", "", failMsg)
                return finishLoop(command, failMsg, sessionId, stepSummaries, languageCode, speakReply)
            }

            // Risky action confirmation gate
            val targetNodeLabel = parsedAction.nodeIndex?.let { idx ->
                snapshot.nodes.getOrNull(idx)?.let { "${it.text} ${it.contentDescription}" }
            }
            val risk = SafetyGuard.detectRiskyAction(parsedAction, targetNodeLabel)
            var confirmed = false
            if (risk != null) {
                val deferred = CompletableDeferred<Boolean>()
                safetyConfirmationDeferred = deferred
                val summary = "${parsedAction.action.name} ${parsedAction.targetText ?: parsedAction.targetDescription ?: ""}".trim()
                _runStatus.value = _runStatus.value.copy(
                    pendingSafetyPrompt = PendingSafetyPrompt(
                        id = UUID.randomUUID().toString(),
                        actionSummary = summary,
                        riskReason = risk.label,
                        targetPackage = snapshot.packageName
                    )
                )
                confirmed = deferred.await()
                if (!confirmed) {
                    val cancelMsg = "Cancelled risky action (${risk.label})."
                    logStep(sessionId, step, snapshot.packageName, "CANCELLED", summary, cancelMsg)
                    return finishLoop(command, cancelMsg, sessionId, stepSummaries, languageCode, speakReply)
                }
            }

            val execResult = if (parsedAction.action == AgentActionType.OPEN_APP) {
                val app = parsedAction.packageOrAppName ?: parsedAction.targetText.orEmpty()
                val msg = launchAppByQuery(app, restrictToAllowedApps, allowedPackages)
                AccessibilityExecutionResult.Success(msg)
            } else {
                AccessibilityBridge.execute(parsedAction)
            }

            val stepDesc = when (execResult) {
                is AccessibilityExecutionResult.Success -> execResult.detail
                is AccessibilityExecutionResult.Failure -> execResult.reason
            }
            stepSummaries += stepDesc
            _runStatus.value = _runStatus.value.copy(latestStepLabel = stepDesc)
            logStep(
                sessionId = sessionId,
                stepIndex = step,
                packageName = snapshot.packageName,
                actionType = parsedAction.action.name,
                target = parsedAction.targetText ?: parsedAction.targetDescription ?: parsedAction.inputText ?: "",
                outcome = stepDesc,
                wasRiskyConfirmed = confirmed
            )

            delay(450L)
        }

        return finishLoop(
            command,
            "Reached maximum $MAX_STEPS steps.",
            sessionId,
            stepSummaries,
            languageCode,
            speakReply
        )
    }

    private suspend fun finishLoop(
        command: String,
        finalMessage: String,
        sessionId: String,
        steps: List<String>,
        languageCode: String,
        speakReply: Boolean
    ): String {
        recordHistory(
            command = command,
            response = finalMessage,
            routeType = "On-Device Agent ($sessionId)",
            stepsSummary = steps.joinToString(" → "),
            languageCode = languageCode,
            speakReply = speakReply
        )
        return finalMessage
    }

    private fun buildAgentPrompt(
        command: String,
        compactTree: String,
        languageCode: String,
        agentName: String,
        userName: String,
        priorSteps: List<String>
    ): LlmGenerationRequest {
        val systemPrompt = """
            You are an offline Android phone-control agent.
            ${AppStrings.fluentResponseInstruction(languageCode, agentName, userName)}
            Return ONLY ONE JSON object matching:
            {"action":"tap|long_press|type|scroll|swipe|back|home|recents|open_app|done|fail","nodeIndex":0,"targetText":"","inputText":"","direction":"down|up|left|right","packageOrAppName":"","reason":""}
            Never include markdown fences or extra prose.
        """.trimIndent()

        val userPrompt = buildString {
            append("Goal: ").append(command).append("\n")
            if (priorSteps.isNotEmpty()) {
                append("Prior steps: ").append(priorSteps.joinToString("; ")).append("\n")
            }
            append("Screen UI:\n").append(compactTree)
        }

        return LlmGenerationRequest(
            systemPrompt = systemPrompt,
            userPrompt = userPrompt,
            maxOutputTokens = 160
        )
    }

    private fun parseAgentAction(raw: String): AgentActionJson? {
        val start = raw.indexOf('{')
        val end = raw.lastIndexOf('}')
        if (start < 0 || end <= start) return null
        val jsonSlice = raw.substring(start, end + 1)
        return runCatching { json.decodeFromString<AgentActionJson>(jsonSlice) }.getOrNull()
    }

    private suspend fun launchAppByQuery(
        query: String,
        restrictToAllowedApps: Boolean,
        allowedPackages: Set<String>
    ): String = withContext(Dispatchers.IO) {
        val pm = context.packageManager
        val mainIntent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val apps = pm.queryIntentActivities(mainIntent, PackageManager.MATCH_ALL)
        val normalizedQuery = query.trim().lowercase()

        val match = apps.firstOrNull { info ->
            val label = info.loadLabel(pm).toString().lowercase()
            val pkg = info.activityInfo.packageName.lowercase()
            label == normalizedQuery || label.contains(normalizedQuery) || pkg.contains(normalizedQuery)
        } ?: return@withContext "Could not find an installed app named \"$query\"."

        val pkgName = match.activityInfo.packageName
        if (!SafetyGuard.isPackageAllowed(pkgName, restrictToAllowedApps, allowedPackages)) {
            return@withContext "Blocked: \"$query\" is restricted in Per-App Permissions."
        }

        val launchIntent = pm.getLaunchIntentForPackage(pkgName)?.apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        } ?: return@withContext "App \"$query\" has no launcher activity."

        context.startActivity(launchIntent)
        "Opened ${match.loadLabel(pm)}"
    }

    private fun openDialer(target: String): String {
        val digits = target.filter { it.isDigit() || it == '+' }
        val intent = Intent(Intent.ACTION_DIAL).apply {
            if (digits.length >= 3) {
                data = Uri.parse("tel:$digits")
            }
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
        return if (digits.length >= 3) "Opened dialer for $digits" else "Opened phone dialer for \"$target\""
    }

    private fun launchAlarmClock(hour24: Int, minute: Int, label: String): String {
        val intent = Intent(AlarmClock.ACTION_SET_ALARM).apply {
            putExtra(AlarmClock.EXTRA_HOUR, hour24)
            putExtra(AlarmClock.EXTRA_MINUTES, minute)
            putExtra(AlarmClock.EXTRA_MESSAGE, label)
            putExtra(AlarmClock.EXTRA_SKIP_UI, false)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return runCatching {
            context.startActivity(intent)
            "Alarm prepared for ${"%02d:%02d".format(hour24, minute)}"
        }.getOrElse {
            "No clock app available to set alarm."
        }
    }

    private fun openDeviceSetting(target: DeviceSettingTarget): String {
        val action = when (target) {
            DeviceSettingTarget.WIFI -> Settings.Panel.ACTION_WIFI
            DeviceSettingTarget.BLUETOOTH -> Settings.ACTION_BLUETOOTH_SETTINGS
            DeviceSettingTarget.SETTINGS_HOME -> Settings.ACTION_SETTINGS
        }
        val intent = Intent(action).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        return runCatching {
            context.startActivity(intent)
            "Opened ${target.name.lowercase().replace('_', ' ')}"
        }.getOrElse {
            context.startActivity(Intent(Settings.ACTION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            "Opened Settings"
        }
    }

    private fun execToMessage(result: AccessibilityExecutionResult): String {
        return when (result) {
            is AccessibilityExecutionResult.Success -> result.detail
            is AccessibilityExecutionResult.Failure -> result.reason
        }
    }

    private suspend fun logStep(
        sessionId: String,
        stepIndex: Int,
        packageName: String,
        actionType: String,
        target: String,
        outcome: String,
        wasRiskyConfirmed: Boolean = false
    ) {
        agentDao.insertActionLog(
            ActionLogEntity(
                sessionId = sessionId,
                stepIndex = stepIndex,
                packageName = packageName,
                actionType = actionType,
                targetDescription = target,
                outcome = outcome,
                wasRiskyConfirmed = wasRiskyConfirmed
            )
        )
    }

    private suspend fun recordHistory(
        command: String,
        response: String,
        routeType: String,
        stepsSummary: String,
        languageCode: String,
        speakReply: Boolean
    ) {
        val userName = preferencesRepository.getSnapshot().userName
        val personalized = AppStrings.personalizeReply(response, userName)
        agentDao.insertHistory(
            CommandHistoryEntity(
                commandText = command,
                responseText = personalized,
                routeType = routeType,
                stepsSummary = stepsSummary
            )
        )
        if (speakReply) {
            ttsSpeaker.speak(personalized, languageCode)
        }
    }

    companion object {
        private const val MAX_STEPS = 10
    }
}
