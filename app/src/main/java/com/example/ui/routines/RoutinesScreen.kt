package com.example.ui.routines

import android.app.AlarmManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Layers
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.StarBorder
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.local.db.ActionLogEntity
import com.example.data.local.db.CommandHistoryEntity
import com.example.data.local.db.SavedRoutineEntity
import com.example.data.local.db.ScheduledTaskEntity
import com.example.data.local.db.VoiceShortcutEntity
import com.example.ui.components.BadgeTone
import com.example.ui.components.EmptyStatePanel
import com.example.ui.components.HairlineSectionCard
import com.example.ui.components.NoticeBanner
import com.example.ui.components.NoticeTone
import com.example.ui.components.StatusPillBadge
import com.example.ui.i18n.LocalAppStrings
import com.example.ui.theme.MonoSpecTextStyle
import com.example.ui.theme.SpacingTokens

@Composable
fun RoutinesScreen(
    onOpenSubscription: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: RoutinesViewModel = hiltViewModel()
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val strings = LocalAppStrings.current
    val context = LocalContext.current

    var showAddScheduleDialog by remember { mutableStateOf(false) }
    var editingTask by remember { mutableStateOf<ScheduledTaskEntity?>(null) }
    var showAddRoutineDialog by remember { mutableStateOf(false) }
    var showAddShortcutDialog by remember { mutableStateOf(false) }

    if (showAddScheduleDialog || editingTask != null) {
        ScheduleEditorDialog(
            initial = editingTask,
            onDismiss = {
                showAddScheduleDialog = false
                editingTask = null
            },
            onSaveVoice = { expr ->
                viewModel.addVoiceSchedule(expr)
                showAddScheduleDialog = false
            },
            onSaveStructured = { id, title, cmd, trigger, param, hour, min, rec ->
                viewModel.saveStructuredTask(id, title, cmd, trigger, param, hour, min, rec)
                showAddScheduleDialog = false
                editingTask = null
            }
        )
    }

    if (showAddRoutineDialog) {
        RoutineEditorDialog(
            onDismiss = { showAddRoutineDialog = false },
            onSave = { name, trigger, steps ->
                viewModel.createRoutine(name, trigger, steps)
                showAddRoutineDialog = false
            }
        )
    }

    if (showAddShortcutDialog) {
        ShortcutEditorDialog(
            onDismiss = { showAddShortcutDialog = false },
            onSave = { phrase, target ->
                viewModel.createShortcut(phrase, target)
                showAddShortcutDialog = false
            }
        )
    }

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        LazyColumn(
            modifier = Modifier
                .widthIn(max = 720.dp)
                .fillMaxSize(),
            contentPadding = PaddingValues(
                horizontal = SpacingTokens.md,
                vertical = SpacingTokens.md
            ),
            verticalArrangement = Arrangement.spacedBy(SpacingTokens.sm)
        ) {
            item(key = "header_tabs") {
                Column(verticalArrangement = Arrangement.spacedBy(SpacingTokens.sm)) {
                    SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                        RoutinesTab.entries.forEachIndexed { index, tab ->
                            val label = when (tab) {
                                RoutinesTab.SCHEDULED -> strings.routinesTabScheduled
                                RoutinesTab.ROUTINES -> strings.routinesTabRoutines
                                RoutinesTab.HISTORY -> strings.routinesTabHistory
                            }
                            SegmentedButton(
                                selected = state.selectedTab == tab,
                                onClick = { viewModel.selectTab(tab) },
                                shape = SegmentedButtonDefaults.itemShape(
                                    index = index,
                                    count = RoutinesTab.entries.size
                                ),
                                modifier = Modifier.testTag("routines_tab_${tab.name.lowercase()}")
                            ) {
                                Text(label, maxLines = 1)
                            }
                        }
                    }

                    state.bannerMessage?.let { msg ->
                        NoticeBanner(title = null, message = msg, tone = NoticeTone.INFO)
                    }
                }
            }

            when (state.selectedTab) {
                RoutinesTab.SCHEDULED -> {
                    val canExact = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                        (context.getSystemService(Context.ALARM_SERVICE) as AlarmManager).canScheduleExactAlarms()
                    } else {
                        true
                    }
                    if (!canExact && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                        item(key = "exact_alarm_notice") {
                            HairlineSectionCard {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "Allow exact alarms for precise time triggers.",
                                        style = MaterialTheme.typography.bodySmall,
                                        modifier = Modifier.weight(1f)
                                    )
                                    TextButton(onClick = {
                                        val intent = Intent(
                                            Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM,
                                            Uri.parse("package:${context.packageName}")
                                        )
                                        context.startActivity(intent)
                                    }) {
                                        Text("Allow")
                                    }
                                }
                            }
                        }
                    }

                    item(key = "add_schedule_row") {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.End
                        ) {
                            Button(
                                onClick = { showAddScheduleDialog = true },
                                modifier = Modifier.testTag("add_schedule_button")
                            ) {
                                Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.size(SpacingTokens.xxs))
                                Text("Schedule")
                            }
                        }
                    }

                    if (state.scheduledTasks.isEmpty()) {
                        item(key = "empty_scheduled") {
                            EmptyStatePanel(
                                icon = Icons.Outlined.Schedule,
                                title = "No scheduled tasks",
                                description = "Create time, charging, Wi-Fi, or app-opened triggers.",
                                actionLabel = "New schedule",
                                onActionClick = { showAddScheduleDialog = true }
                            )
                        }
                    } else {
                        items(state.scheduledTasks, key = { it.id }) { task ->
                            ScheduledTaskCard(
                                task = task,
                                onToggle = { viewModel.toggleScheduledTask(task, it) },
                                onEdit = { editingTask = task },
                                onRunNow = { viewModel.runScheduledTaskNow(task) },
                                onDelete = { viewModel.deleteScheduledTask(task.id) }
                            )
                        }
                    }
                }

                RoutinesTab.ROUTINES -> {
                    item(key = "routines_actions") {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(SpacingTokens.xs)
                        ) {
                            Button(
                                onClick = {
                                    if (state.canAddRoutine) showAddRoutineDialog = true else onOpenSubscription()
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("add_routine_button")
                            ) {
                                Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.size(SpacingTokens.xxs))
                                Text(if (state.canAddRoutine) "New Routine" else "Unlock Unlimited (Pro)")
                            }
                            OutlinedButton(
                                onClick = { showAddShortcutDialog = true },
                                modifier = Modifier.testTag("add_shortcut_button")
                            ) {
                                Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.size(SpacingTokens.xxs))
                                Text("Shortcut")
                            }
                        }
                    }

                    if (state.routines.isEmpty()) {
                        item(key = "empty_routines") {
                            EmptyStatePanel(
                                icon = Icons.Outlined.Layers,
                                title = "No saved routines",
                                description = "Chain multi-step commands under one voice name."
                            )
                        }
                    } else {
                        items(state.routines, key = { "r_${it.id}" }) { routine ->
                            SavedRoutineCard(
                                routine = routine,
                                steps = viewModel.decodeSteps(routine.stepsJson),
                                onRun = { viewModel.runRoutine(routine) },
                                onFavorite = { viewModel.toggleRoutineFavorite(routine) },
                                onDelete = { viewModel.deleteRoutine(routine.id) }
                            )
                        }
                    }

                    if (state.shortcuts.isNotEmpty()) {
                        item(key = "shortcuts_header") {
                            Text(
                                text = "Voice Shortcuts",
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(top = SpacingTokens.xs)
                            )
                        }
                        items(state.shortcuts, key = { "s_${it.id}" }) { shortcut ->
                            ShortcutCard(
                                shortcut = shortcut,
                                onDelete = { viewModel.deleteShortcut(shortcut.id) }
                            )
                        }
                    }
                }

                RoutinesTab.HISTORY -> {
                    item(key = "history_filters") {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(horizontalArrangement = Arrangement.spacedBy(SpacingTokens.xs)) {
                                FilterChip(
                                    selected = state.historyFilter == HistoryFilter.ALL,
                                    onClick = { viewModel.selectHistoryFilter(HistoryFilter.ALL) },
                                    label = { Text("All") }
                                )
                                FilterChip(
                                    selected = state.historyFilter == HistoryFilter.FAVORITES,
                                    onClick = { viewModel.selectHistoryFilter(HistoryFilter.FAVORITES) },
                                    label = { Text("Favorites") }
                                )
                                FilterChip(
                                    selected = state.historyFilter == HistoryFilter.ACTION_LOG,
                                    onClick = { viewModel.selectHistoryFilter(HistoryFilter.ACTION_LOG) },
                                    label = { Text("Action Log") }
                                )
                            }
                            if (state.history.isNotEmpty() && state.historyFilter != HistoryFilter.ACTION_LOG) {
                                TextButton(onClick = viewModel::clearHistory) {
                                    Text("Clear")
                                }
                            }
                        }
                    }

                    if (state.historyFilter == HistoryFilter.ACTION_LOG) {
                        if (state.actionLogs.isEmpty()) {
                            item(key = "empty_logs") {
                                EmptyStatePanel(
                                    icon = Icons.Outlined.History,
                                    title = "No screen actions logged",
                                    description = "Every tap, type, and guard check appears here."
                                )
                            }
                        } else {
                            items(state.actionLogs, key = { "log_${it.id}" }) { log ->
                                ActionLogCard(log = log)
                            }
                        }
                    } else {
                        val visibleHistory = if (state.historyFilter == HistoryFilter.FAVORITES) {
                            state.history.filter { it.isFavorite }
                        } else {
                            state.history
                        }
                        if (visibleHistory.isEmpty()) {
                            item(key = "empty_history") {
                                EmptyStatePanel(
                                    icon = Icons.Outlined.History,
                                    title = "No commands yet",
                                    description = "Run a voice or typed command in Assistant."
                                )
                            }
                        } else {
                            items(visibleHistory, key = { "h_${it.id}" }) { item ->
                                HistoryItemCard(
                                    item = item,
                                    onReplay = { viewModel.replayCommand(item.commandText) },
                                    onToggleFavorite = { viewModel.toggleHistoryFavorite(item) }
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ScheduledTaskCard(
    task: ScheduledTaskEntity,
    onToggle: (Boolean) -> Unit,
    onEdit: () -> Unit,
    onRunNow: () -> Unit,
    onDelete: () -> Unit
) {
    HairlineSectionCard {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            StatusPillBadge(
                label = when (task.triggerType) {
                    "TIME" -> "${"%02d:%02d".format(task.hour24, task.minute)} • ${task.recurrence}"
                    else -> task.triggerType.replace('_', ' ')
                },
                tone = BadgeTone.PRIMARY
            )
            Switch(checked = task.isEnabled, onCheckedChange = onToggle)
        }
        Text(text = task.title, style = MaterialTheme.typography.titleSmall)
        Text(
            text = task.commandText,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        if (task.lastStatus.isNotBlank()) {
            Spacer(modifier = Modifier.height(4.dp))
            Text(text = task.lastStatus, style = MonoSpecTextStyle, color = MaterialTheme.colorScheme.primary)
        }
        HorizontalDivider(
            color = MaterialTheme.colorScheme.outlineVariant,
            modifier = Modifier.padding(vertical = SpacingTokens.xs)
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.End
        ) {
            TextButton(onClick = onEdit) { Text("Edit") }
            IconButton(onClick = onRunNow) {
                Icon(Icons.Filled.PlayArrow, contentDescription = "Run now")
            }
            IconButton(onClick = onDelete) {
                Icon(Icons.Outlined.DeleteOutline, contentDescription = "Delete")
            }
        }
    }
}

@Composable
private fun SavedRoutineCard(
    routine: SavedRoutineEntity,
    steps: List<String>,
    onRun: () -> Unit,
    onFavorite: () -> Unit,
    onDelete: () -> Unit
) {
    HairlineSectionCard {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(routine.name, style = MaterialTheme.typography.titleSmall)
                Text(
                    text = "Say: \"${routine.voiceTrigger}\" • ${steps.size} steps",
                    style = MonoSpecTextStyle,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Row {
                IconButton(onClick = onFavorite) {
                    Icon(
                        imageVector = if (routine.isFavorite) Icons.Filled.Star else Icons.Outlined.StarBorder,
                        contentDescription = "Favorite"
                    )
                }
                IconButton(onClick = onRun) {
                    Icon(Icons.Filled.PlayArrow, contentDescription = "Run routine", tint = MaterialTheme.colorScheme.primary)
                }
                IconButton(onClick = onDelete) {
                    Icon(Icons.Outlined.DeleteOutline, contentDescription = "Delete routine")
                }
            }
        }
    }
}

@Composable
private fun ShortcutCard(
    shortcut: VoiceShortcutEntity,
    onDelete: () -> Unit
) {
    HairlineSectionCard {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text("\"${shortcut.spokenPhrase}\"", style = MaterialTheme.typography.titleSmall)
                Text(
                    text = "→ ${shortcut.targetCommand}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            IconButton(onClick = onDelete) {
                Icon(Icons.Outlined.DeleteOutline, contentDescription = "Delete shortcut")
            }
        }
    }
}

@Composable
private fun HistoryItemCard(
    item: CommandHistoryEntity,
    onReplay: () -> Unit,
    onToggleFavorite: () -> Unit
) {
    HairlineSectionCard {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            StatusPillBadge(label = item.routeType, tone = BadgeTone.NEUTRAL)
            Row {
                IconButton(onClick = onToggleFavorite) {
                    Icon(
                        imageVector = if (item.isFavorite) Icons.Filled.Star else Icons.Outlined.StarBorder,
                        contentDescription = "Favorite"
                    )
                }
                IconButton(onClick = onReplay) {
                    Icon(Icons.Filled.PlayArrow, contentDescription = "Replay")
                }
            }
        }
        Text(item.commandText, style = MaterialTheme.typography.titleSmall)
        Text(
            text = item.responseText,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun ActionLogCard(log: ActionLogEntity) {
    HairlineSectionCard {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            StatusPillBadge(label = log.actionType, tone = BadgeTone.NEUTRAL)
            Text(log.packageName, style = MonoSpecTextStyle, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        if (log.targetDescription.isNotBlank()) {
            Spacer(modifier = Modifier.height(4.dp))
            Text(log.targetDescription, style = MaterialTheme.typography.bodyMedium)
        }
        Text(log.outcome, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
    }
}

@Composable
private fun ScheduleEditorDialog(
    initial: ScheduledTaskEntity?,
    onDismiss: () -> Unit,
    onSaveVoice: (String) -> Unit,
    onSaveStructured: (Long, String, String, String, String, Int, Int, String) -> Unit
) {
    var modeVoice by remember { mutableStateOf(initial == null) }
    var voiceExpr by remember { mutableStateOf("") }
    var title by remember { mutableStateOf(initial?.title ?: "") }
    var command by remember { mutableStateOf(initial?.commandText ?: "") }
    var triggerType by remember { mutableStateOf(initial?.triggerType ?: "TIME") }
    var triggerParam by remember { mutableStateOf(initial?.triggerParam ?: "") }
    var hour by remember { mutableIntStateOf(initial?.hour24 ?: 8) }
    var minute by remember { mutableIntStateOf(initial?.minute ?: 0) }
    var recurrence by remember { mutableStateOf(initial?.recurrence ?: "DAILY") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (initial == null) "New Schedule" else "Edit Schedule") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(SpacingTokens.xs)) {
                if (initial == null) {
                    Row(horizontalArrangement = Arrangement.spacedBy(SpacingTokens.xs)) {
                        FilterChip(selected = modeVoice, onClick = { modeVoice = true }, label = { Text("Natural") })
                        FilterChip(selected = !modeVoice, onClick = { modeVoice = false }, label = { Text("Custom") })
                    }
                }
                if (modeVoice) {
                    OutlinedTextField(
                        value = voiceExpr,
                        onValueChange = { voiceExpr = it },
                        label = { Text("e.g. every day at 8am open Quran") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                } else {
                    OutlinedTextField(
                        value = title,
                        onValueChange = { title = it },
                        label = { Text("Title") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = command,
                        onValueChange = { command = it },
                        label = { Text("Command") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(SpacingTokens.xxs)) {
                        listOf("TIME", "CHARGING", "WIFI_CONNECTED", "APP_OPENED").forEach { tr ->
                            FilterChip(
                                selected = triggerType == tr,
                                onClick = { triggerType = tr },
                                label = { Text(tr.take(7)) }
                            )
                        }
                    }
                    if (triggerType == "TIME") {
                        Row(horizontalArrangement = Arrangement.spacedBy(SpacingTokens.xs)) {
                            OutlinedTextField(
                                value = hour.toString(),
                                onValueChange = { hour = it.toIntOrNull()?.coerceIn(0, 23) ?: 8 },
                                label = { Text("Hour (0-23)") },
                                modifier = Modifier.weight(1f)
                            )
                            OutlinedTextField(
                                value = minute.toString(),
                                onValueChange = { minute = it.toIntOrNull()?.coerceIn(0, 59) ?: 0 },
                                label = { Text("Min") },
                                modifier = Modifier.weight(1f)
                            )
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(SpacingTokens.xs)) {
                            listOf("ONCE", "DAILY", "WEEKLY").forEach { rec ->
                                FilterChip(selected = recurrence == rec, onClick = { recurrence = rec }, label = { Text(rec) })
                            }
                        }
                    } else if (triggerType == "APP_OPENED") {
                        OutlinedTextField(
                            value = triggerParam,
                            onValueChange = { triggerParam = it },
                            label = { Text("Package name") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(onClick = {
                if (modeVoice) onSaveVoice(voiceExpr)
                else onSaveStructured(initial?.id ?: 0L, title, command, triggerType, triggerParam, hour, minute, recurrence)
            }) {
                Text("Save")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@Composable
private fun RoutineEditorDialog(
    onDismiss: () -> Unit,
    onSave: (String, String, String) -> Unit
) {
    var name by remember { mutableStateOf("") }
    var trigger by remember { mutableStateOf("") }
    var steps by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("New Routine") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(SpacingTokens.xs)) {
                OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Name") }, singleLine = true)
                OutlinedTextField(value = trigger, onValueChange = { trigger = it }, label = { Text("Voice trigger") }, singleLine = true)
                OutlinedTextField(
                    value = steps,
                    onValueChange = { steps = it },
                    label = { Text("Steps (one per line)") },
                    minLines = 3
                )
            }
        },
        confirmButton = {
            Button(onClick = { onSave(name, trigger, steps) }) { Text("Save") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@Composable
private fun ShortcutEditorDialog(
    onDismiss: () -> Unit,
    onSave: (String, String) -> Unit
) {
    var phrase by remember { mutableStateOf("") }
    var target by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Voice Shortcut") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(SpacingTokens.xs)) {
                OutlinedTextField(value = phrase, onValueChange = { phrase = it }, label = { Text("When I say…") }, singleLine = true)
                OutlinedTextField(value = target, onValueChange = { target = it }, label = { Text("Run command…") }, singleLine = true)
            }
        },
        confirmButton = {
            Button(onClick = { onSave(phrase, target) }) { Text("Save") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}
