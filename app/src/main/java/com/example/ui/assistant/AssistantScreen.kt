package com.example.ui.assistant

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.outlined.AccessibilityNew
import androidx.compose.material.icons.outlined.CloudDownload
import androidx.compose.material.icons.outlined.GraphicEq
import androidx.compose.material.icons.outlined.Security
import androidx.compose.material.icons.outlined.StarBorder
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.scale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.local.db.CommandHistoryEntity
import com.example.ui.components.BadgeTone
import com.example.ui.components.EmptyStatePanel
import com.example.ui.components.HairlineSectionCard
import com.example.ui.components.NoticeBanner
import com.example.ui.components.NoticeTone
import com.example.ui.components.StatusPillBadge
import com.example.ui.i18n.LocalAppStrings
import com.example.ui.theme.MonoSpecTextStyle
import com.example.ui.theme.RadiusTokens
import com.example.ui.theme.SpacingTokens

@Composable
fun AssistantScreen(
    onOpenModels: () -> Unit,
    onOpenAccessibilitySettings: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: AssistantViewModel = hiltViewModel()
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val strings = LocalAppStrings.current
    val context = LocalContext.current
    var commandInput by rememberSaveable { mutableStateOf("") }

    val micPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) viewModel.onMicPermissionGranted()
    }

    val pendingSafety = state.runStatus.pendingSafetyPrompt
    if (pendingSafety != null) {
        AlertDialog(
            onDismissRequest = { viewModel.resolveSafetyPrompt(false) },
            icon = { Icon(Icons.Outlined.Security, contentDescription = null, tint = MaterialTheme.colorScheme.tertiary) },
            title = { Text("Confirm action") },
            text = {
                Text("${pendingSafety.riskReason}: \"${pendingSafety.actionSummary}\" in ${pendingSafety.targetPackage}.")
            },
            confirmButton = {
                Button(
                    onClick = { viewModel.resolveSafetyPrompt(true) },
                    modifier = Modifier.testTag("safety_confirm_button")
                ) {
                    Text("Allow")
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { viewModel.resolveSafetyPrompt(false) },
                    modifier = Modifier.testTag("safety_cancel_button")
                ) {
                    Text("Cancel")
                }
            }
        )
    }

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 720.dp)
                .fillMaxSize()
        ) {
            // Compact Top Readiness Strip
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = SpacingTokens.md, vertical = SpacingTokens.xs),
                horizontalArrangement = Arrangement.spacedBy(SpacingTokens.xs),
                verticalAlignment = Alignment.CenterVertically
            ) {
                val ready = state.isLlmReady && state.isSpeechReady
                Surface(
                    onClick = onOpenModels,
                    shape = RoundedCornerShape(RadiusTokens.pill),
                    color = ColorChipBg(ready)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = SpacingTokens.sm, vertical = 6.dp),
                        horizontalArrangement = Arrangement.spacedBy(SpacingTokens.xxs),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.CloudDownload,
                            contentDescription = null,
                            modifier = Modifier.size(15.dp)
                        )
                        Text(
                            text = if (ready) strings.assistantReady else strings.assistantSetupNeeded,
                            style = MaterialTheme.typography.labelMedium
                        )
                    }
                }

                StatusPillBadge(
                    label = if (state.alwaysRunInBackground) {
                        "Always On • \"${state.agentName}\""
                    } else {
                        "Background Off"
                    },
                    tone = if (state.listeningState.isListening) BadgeTone.SUCCESS else BadgeTone.NEUTRAL
                )

                StatusPillBadge(
                    label = state.languageCode.uppercase(),
                    tone = BadgeTone.NEUTRAL
                )

                val hasMicPermission = ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.RECORD_AUDIO
                ) == PackageManager.PERMISSION_GRANTED
                if (state.alwaysRunInBackground && !hasMicPermission) {
                    Surface(
                        onClick = { micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO) },
                        shape = RoundedCornerShape(RadiusTokens.pill),
                        color = MaterialTheme.colorScheme.tertiaryContainer
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = SpacingTokens.sm, vertical = 6.dp),
                            horizontalArrangement = Arrangement.spacedBy(SpacingTokens.xxs),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Filled.Mic, contentDescription = null, modifier = Modifier.size(15.dp))
                            Text("Enable Mic", style = MaterialTheme.typography.labelMedium)
                        }
                    }
                }

                if (!state.isAccessibilityEnabled) {
                    Surface(
                        onClick = onOpenAccessibilitySettings,
                        shape = RoundedCornerShape(RadiusTokens.pill),
                        color = MaterialTheme.colorScheme.surfaceVariant
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = SpacingTokens.sm, vertical = 6.dp),
                            horizontalArrangement = Arrangement.spacedBy(SpacingTokens.xxs),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Outlined.AccessibilityNew, contentDescription = null, modifier = Modifier.size(15.dp))
                            Text("Enable Phone Control", style = MaterialTheme.typography.labelMedium)
                        }
                    }
                }
            }

            if (state.healthStatus?.shouldPauseHeavyModels == true) {
                state.healthStatus?.advisoryMessage?.let { msg ->
                    Box(modifier = Modifier.padding(horizontal = SpacingTokens.md, vertical = SpacingTokens.xxs)) {
                        NoticeBanner(title = null, message = msg, tone = NoticeTone.WARNING)
                    }
                }
            }

            state.listeningState.lastError?.let { err ->
                Box(modifier = Modifier.padding(horizontal = SpacingTokens.md, vertical = SpacingTokens.xxs)) {
                    NoticeBanner(title = null, message = err, tone = NoticeTone.ERROR)
                }
            }

            // Live Agent Loop Running Banner with always-available Stop button
            AnimatedVisibility(visible = state.runStatus.isRunning) {
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = SpacingTokens.md, vertical = SpacingTokens.xs),
                    shape = RoundedCornerShape(RadiusTokens.md),
                    color = MaterialTheme.colorScheme.primaryContainer
                ) {
                    Column(
                        modifier = Modifier.padding(SpacingTokens.sm),
                        verticalArrangement = Arrangement.spacedBy(SpacingTokens.xs)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Step ${state.runStatus.currentStep}/${state.runStatus.maxSteps}",
                                    style = MonoSpecTextStyle,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer
                                )
                                Text(
                                    text = state.runStatus.latestStepLabel,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer
                                )
                            }
                            Button(
                                onClick = viewModel::stopAgentRun,
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = MaterialTheme.colorScheme.error,
                                    contentColor = MaterialTheme.colorScheme.onError
                                ),
                                modifier = Modifier.testTag("agent_stop_button")
                            ) {
                                Icon(Icons.Filled.Stop, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.size(SpacingTokens.xxs))
                                Text(strings.assistantStop)
                            }
                        }
                        LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                    }
                }
            }

            // Conversation & Step-by-Step Feed
            LazyColumn(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                contentPadding = PaddingValues(
                    horizontal = SpacingTokens.md,
                    vertical = SpacingTokens.sm
                ),
                verticalArrangement = Arrangement.spacedBy(SpacingTokens.sm)
            ) {
                if (state.listeningState.isListening || state.listeningState.partialTranscript.isNotBlank()) {
                    item(key = "live_transcript") {
                        HairlineSectionCard(containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)) {
                            Text(
                                text = if (state.listeningState.isListening) strings.assistantListening else "Transcript",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.primary
                            )
                            Text(
                                text = state.listeningState.partialTranscript.ifBlank { "…" },
                                style = MaterialTheme.typography.bodyLarge
                            )
                        }
                    }
                }

                if (state.history.isEmpty()) {
                    item(key = "empty_assistant") {
                        EmptyStatePanel(
                            icon = Icons.Outlined.GraphicEq,
                            title = strings.assistantEmptyTitle,
                            description = "Fast offline commands run locally. Enable Phone Control for multi-step screen tasks."
                        )
                    }
                } else {
                    items(items = state.history, key = { it.id }) { turn ->
                        ConversationTurnCard(
                            item = turn,
                            onToggleFavorite = { viewModel.toggleFavorite(turn) }
                        )
                    }
                }
            }

            // Quick Shortcuts / Sample Chips
            val chips = if (state.shortcuts.isNotEmpty()) {
                state.shortcuts.map { it.spokenPhrase }
            } else {
                listOf("Open Settings", "Set alarm 7:00 AM", "Go home", "Scroll down")
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = SpacingTokens.md, vertical = SpacingTokens.xxs),
                horizontalArrangement = Arrangement.spacedBy(SpacingTokens.xs)
            ) {
                chips.forEach { cmd ->
                    AssistChip(
                        onClick = { viewModel.sendCommand(cmd) },
                        label = { Text(cmd) }
                    )
                }
            }

            // Input & Push-to-Talk Bar
            Surface(
                modifier = Modifier.fillMaxWidth(),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(SpacingTokens.hairlineBorder, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = SpacingTokens.sm, vertical = SpacingTokens.xs),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(SpacingTokens.xs)
                ) {
                    val isListening = state.listeningState.isListening
                    val pulse = rememberInfiniteTransition(label = "mic_pulse")
                    val micScale by pulse.animateFloat(
                        initialValue = 1f,
                        targetValue = if (isListening) 1.12f else 1f,
                        animationSpec = infiniteRepeatable(
                            animation = tween(650, easing = FastOutSlowInEasing),
                            repeatMode = RepeatMode.Reverse
                        ),
                        label = "mic_scale"
                    )

                    FilledIconButton(
                        onClick = {
                            val granted = ContextCompat.checkSelfPermission(
                                context,
                                Manifest.permission.RECORD_AUDIO
                            ) == PackageManager.PERMISSION_GRANTED
                            if (granted) {
                                viewModel.onMicTapped()
                            } else {
                                micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                            }
                        },
                        shape = CircleShape,
                        colors = IconButtonDefaults.filledIconButtonColors(
                            containerColor = if (isListening) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary
                        ),
                        modifier = Modifier
                            .size(48.dp)
                            .scale(if (isListening) micScale else 1f)
                            .testTag("assistant_mic_button")
                    ) {
                        Icon(
                            imageVector = if (isListening) Icons.Filled.Stop else Icons.Filled.Mic,
                            contentDescription = if (isListening) "Stop listening" else "Start voice command"
                        )
                    }

                    OutlinedTextField(
                        value = commandInput,
                        onValueChange = { commandInput = it },
                        placeholder = { Text(strings.assistantHint, maxLines = 1) },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                        keyboardActions = KeyboardActions(
                            onSend = {
                                if (commandInput.isNotBlank()) {
                                    viewModel.sendCommand(commandInput)
                                    commandInput = ""
                                }
                            }
                        ),
                        shape = RoundedCornerShape(RadiusTokens.xl),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("assistant_command_input")
                    )

                    IconButton(
                        onClick = {
                            if (commandInput.isNotBlank()) {
                                viewModel.sendCommand(commandInput)
                                commandInput = ""
                            }
                        },
                        enabled = commandInput.isNotBlank(),
                        modifier = Modifier.testTag("assistant_send_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.Send,
                            contentDescription = "Run command"
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ColorChipBg(ready: Boolean) = if (ready) {
    MaterialTheme.colorScheme.primaryContainer
} else {
    MaterialTheme.colorScheme.tertiaryContainer
}

@Composable
private fun ConversationTurnCard(
    item: CommandHistoryEntity,
    onToggleFavorite: () -> Unit
) {
    HairlineSectionCard {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            StatusPillBadge(label = item.routeType, tone = BadgeTone.NEUTRAL)
            IconButton(onClick = onToggleFavorite) {
                Icon(
                    imageVector = if (item.isFavorite) Icons.Filled.Star else Icons.Outlined.StarBorder,
                    contentDescription = "Favorite",
                    tint = if (item.isFavorite) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        Text(
            text = item.commandText,
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.onSurface
        )
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = item.responseText,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        if (item.stepsSummary.isNotBlank()) {
            Spacer(modifier = Modifier.height(SpacingTokens.xs))
            Text(
                text = item.stepsSummary,
                style = MonoSpecTextStyle,
                color = MaterialTheme.colorScheme.primary
            )
        }
    }
}
