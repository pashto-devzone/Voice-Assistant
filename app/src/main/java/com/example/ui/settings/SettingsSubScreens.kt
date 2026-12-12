package com.example.ui.settings

import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.AccessibilityNew
import androidx.compose.material.icons.outlined.BatteryChargingFull
import androidx.compose.material.icons.outlined.CleaningServices
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.RestartAlt
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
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
import com.example.domain.model.ModelInstallState
import com.example.domain.util.ByteFormatter
import com.example.ui.components.BadgeTone
import com.example.ui.components.HairlineSectionCard
import com.example.ui.components.HardwareSpecRow
import com.example.ui.components.HeavyModelWarningDialog
import com.example.ui.components.NoticeBanner
import com.example.ui.components.NoticeTone
import com.example.ui.components.StatusPillBadge
import com.example.ui.i18n.LocalAppStrings
import com.example.ui.theme.MonoSpecTextStyle
import com.example.ui.theme.SpacingTokens

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun SubPageScaffold(
    title: String,
    onBack: () -> Unit,
    content: @Composable ColumnScope.(SettingsUiState.Ready) -> Unit
) {
    val viewModel: SettingsViewModel = hiltViewModel()
    val state by viewModel.uiState.collectAsStateWithLifecycle()

    BackHandler(onBack = onBack)

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(title, style = MaterialTheme.typography.titleLarge) },
                navigationIcon = {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("subpage_back_button")) {
                        Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "Back")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background
                )
            )
        },
        containerColor = MaterialTheme.colorScheme.background
    ) { innerPadding ->
        val ready = state as? SettingsUiState.Ready ?: return@Scaffold
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentAlignment = Alignment.TopCenter
        ) {
            Column(
                modifier = Modifier
                    .widthIn(max = 680.dp)
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = SpacingTokens.md, vertical = SpacingTokens.sm),
                verticalArrangement = Arrangement.spacedBy(SpacingTokens.md)
            ) {
                content(ready)
            }
        }
    }
}

@Composable
fun LanguageVoiceSettingsScreen(
    onBack: () -> Unit,
    viewModel: SettingsViewModel = hiltViewModel()
) {
    val strings = LocalAppStrings.current
    val context = LocalContext.current

    val micPermissionLauncher = androidx.activity.compose.rememberLauncherForActivityResult(
        contract = androidx.activity.result.contract.ActivityResultContracts.RequestPermission()
    ) { granted ->
        viewModel.setAlwaysRunInBackground(granted)
    }

    SubPageScaffold(title = strings.settingsLanguageVoice, onBack = onBack) { ready ->
        // Always-on background listening & Siri-style identity names
        HairlineSectionCard {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Always run in background", style = MaterialTheme.typography.titleSmall)
                    Text(
                        text = "Listen for your agent's name even when screen changes or app is minimized",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Switch(
                    checked = ready.preferences.alwaysRunInBackground,
                    onCheckedChange = { enable ->
                        if (enable && androidx.core.content.ContextCompat.checkSelfPermission(
                                context,
                                android.Manifest.permission.RECORD_AUDIO
                            ) != android.content.pm.PackageManager.PERMISSION_GRANTED
                        ) {
                            micPermissionLauncher.launch(android.Manifest.permission.RECORD_AUDIO)
                        } else {
                            viewModel.setAlwaysRunInBackground(enable)
                        }
                    },
                    modifier = Modifier.testTag("settings_always_background_switch")
                )
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant, modifier = Modifier.padding(vertical = SpacingTokens.xs))

            var agentPhrase by remember(ready.preferences.wakeWordPhrase) {
                mutableStateOf(ready.preferences.wakeWordPhrase)
            }
            var userNameDraft by remember(ready.preferences.userName) {
                mutableStateOf(ready.preferences.userName)
            }

            OutlinedTextField(
                value = agentPhrase,
                onValueChange = {
                    agentPhrase = it
                    viewModel.setWakeWordPhrase(it)
                },
                label = { Text("Agent wake name (you call agent)") },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("settings_agent_name_input")
            )
            Spacer(modifier = Modifier.height(SpacingTokens.xs))
            OutlinedTextField(
                value = userNameDraft,
                onValueChange = {
                    userNameDraft = it
                    viewModel.setUserName(it)
                },
                label = { Text("Your name (agent calls you)") },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("settings_user_name_input")
            )

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant, modifier = Modifier.padding(vertical = SpacingTokens.xs))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Speak replies", style = MaterialTheme.typography.titleSmall)
                    Text("Read results aloud in selected language", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Switch(
                    checked = ready.preferences.speakResponsesEnabled,
                    onCheckedChange = viewModel::setSpeakResponses
                )
            }
        }

        // Language & matching Vosk voice pack
        HairlineSectionCard {
            Text("Fluent language", style = MaterialTheme.typography.titleSmall)
            Spacer(modifier = Modifier.height(SpacingTokens.xs))
            ready.supportedLanguages.forEachIndexed { idx, lang ->
                val selected = lang.code == ready.preferences.preferredLanguageCode
                if (idx > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .minimumInteractiveComponentSize()
                        .clickable { viewModel.selectLanguage(lang.code) }
                        .padding(vertical = 4.dp)
                        .testTag("lang_option_${lang.code}"),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    RadioButton(selected = selected, onClick = { viewModel.selectLanguage(lang.code) })
                    Text("${lang.displayName} (${lang.nativeName})", modifier = Modifier.weight(1f))
                    if (selected) StatusPillBadge("Active", BadgeTone.SUCCESS)
                }
            }
        }

        // Floating Overlay Mic & Quick Settings Tile
        HairlineSectionCard {
            val canOverlay = Settings.canDrawOverlays(context)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Floating mic button", style = MaterialTheme.typography.titleSmall)
                    Text("Quick voice access over any app", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Switch(
                    checked = ready.preferences.floatingOverlayEnabled && canOverlay,
                    onCheckedChange = { enable ->
                        if (enable && !canOverlay) {
                            context.startActivity(
                                Intent(
                                    Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                                    Uri.parse("package:${context.packageName}")
                                )
                            )
                        } else {
                            viewModel.setFloatingOverlayEnabled(enable)
                        }
                    }
                )
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant, modifier = Modifier.padding(vertical = SpacingTokens.xs))
            Text(
                text = "Tip: Add the \"Voice Agent\" Quick Settings tile from Android notification shade.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
fun AccessibilitySettingsScreen(
    onBack: () -> Unit,
    onOpenPerAppPermissions: () -> Unit,
    viewModel: SettingsViewModel = hiltViewModel()
) {
    val strings = LocalAppStrings.current
    val context = LocalContext.current

    SubPageScaffold(title = strings.settingsPhoneControl, onBack = onBack) { ready ->
        HairlineSectionCard {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(SpacingTokens.xs), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Outlined.AccessibilityNew, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    Text("Accessibility Control", style = MaterialTheme.typography.titleMedium)
                }
                StatusPillBadge(
                    label = if (ready.isAccessibilityConnected) "Connected" else "Off",
                    tone = if (ready.isAccessibilityConnected) BadgeTone.SUCCESS else BadgeTone.WARNING
                )
            }

            Spacer(modifier = Modifier.height(SpacingTokens.sm))
            NoticeBanner(
                title = "Accessibility Disclosure",
                message = "Voice Agent uses Android AccessibilityService only when you start a command or routine to read visible screen labels and tap, scroll, or type on your behalf. Screen data stays strictly on your device and is never uploaded. Passwords and banking screens are blocked.",
                tone = NoticeTone.INFO
            )

            Spacer(modifier = Modifier.height(SpacingTokens.sm))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .minimumInteractiveComponentSize()
                    .clickable { viewModel.setAccessibilityConsent(!ready.preferences.accessibilityConsentAccepted) },
                verticalAlignment = Alignment.CenterVertically
            ) {
                Checkbox(
                    checked = ready.preferences.accessibilityConsentAccepted,
                    onCheckedChange = viewModel::setAccessibilityConsent,
                    modifier = Modifier.testTag("accessibility_consent_checkbox")
                )
                Text(
                    text = "I understand and consent to on-device screen control.",
                    style = MaterialTheme.typography.bodyMedium
                )
            }

            Spacer(modifier = Modifier.height(SpacingTokens.xs))
            Button(
                onClick = { context.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) },
                enabled = ready.preferences.accessibilityConsentAccepted,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("open_accessibility_settings_button")
            ) {
                Text("Open Accessibility Settings")
            }
        }

        HairlineSectionCard {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Per-App Permissions", style = MaterialTheme.typography.titleSmall)
                    Text(
                        text = if (ready.preferences.restrictToAllowedApps) {
                            "${ready.preferences.allowedPackageNames.size} apps allowed"
                        } else {
                            "All non-sensitive apps allowed"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                OutlinedButton(
                    onClick = onOpenPerAppPermissions,
                    modifier = Modifier.testTag("open_per_app_permissions_button")
                ) {
                    Text("Manage")
                }
            }
        }

        HairlineSectionCard {
            Row(horizontalArrangement = Arrangement.spacedBy(SpacingTokens.xs), verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Outlined.Lock, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                Text("Built-in Safety Guards", style = MaterialTheme.typography.titleSmall)
            }
            Spacer(modifier = Modifier.height(SpacingTokens.xs))
            Text(
                text = "• Blocks password fields, banking & authenticator apps.\n• Requires confirmation before sending messages, payments, deleting, or installing.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PerAppPermissionsScreen(
    onBack: () -> Unit,
    viewModel: SettingsViewModel = hiltViewModel()
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val ready = state as? SettingsUiState.Ready
    BackHandler(onBack = onBack)

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Per-App Permissions") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "Back")
                    }
                }
            )
        }
    ) { innerPadding ->
        if (ready == null) return@Scaffold
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(horizontal = SpacingTokens.md),
            verticalArrangement = Arrangement.spacedBy(SpacingTokens.xs)
        ) {
            item(key = "restrict_toggle") {
                HairlineSectionCard {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Restrict to selected apps", style = MaterialTheme.typography.titleSmall)
                            Text("Only allow Voice Agent inside checked apps", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Switch(
                            checked = ready.preferences.restrictToAllowedApps,
                            onCheckedChange = viewModel::setRestrictToAllowedApps
                        )
                    }
                }
            }
            items(ready.installedApps, key = { it.packageName }) { app ->
                val checked = !ready.preferences.restrictToAllowedApps ||
                    ready.preferences.allowedPackageNames.contains(app.packageName)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .minimumInteractiveComponentSize()
                        .clickable(enabled = ready.preferences.restrictToAllowedApps) {
                            viewModel.toggleAllowedApp(app.packageName, !checked)
                        }
                        .padding(vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Checkbox(
                        checked = checked,
                        enabled = ready.preferences.restrictToAllowedApps,
                        onCheckedChange = { viewModel.toggleAllowedApp(app.packageName, it) }
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(app.label, style = MaterialTheme.typography.bodyMedium)
                        Text(app.packageName, style = MonoSpecTextStyle, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }
    }
}

@Composable
fun StorageHardwareSettingsScreen(
    onBack: () -> Unit,
    onReopenOnboarding: () -> Unit,
    viewModel: SettingsViewModel = hiltViewModel()
) {
    val strings = LocalAppStrings.current

    SubPageScaffold(title = strings.settingsStorageDevice, onBack = onBack) { ready ->
        if (ready.pendingHeavyModel != null) {
            HeavyModelWarningDialog(
                model = ready.pendingHeavyModel,
                capabilities = ready.capabilities,
                onConfirmUseAnyway = viewModel::confirmHeavyModelSelection,
                onDismiss = viewModel::dismissHeavyModelWarning
            )
        }

        val caps = ready.capabilities

        HairlineSectionCard {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Device Health & Power", style = MaterialTheme.typography.titleSmall)
                IconButton(onClick = viewModel::refreshCapabilities) {
                    Icon(Icons.Outlined.Refresh, contentDescription = "Refresh")
                }
            }
            HardwareSpecRow("Battery", "${ready.healthStatus.batteryPercent}% (${if (ready.healthStatus.isCharging) "Charging" else "Battery"})")
            HardwareSpecRow("Thermal", ready.healthStatus.thermalLabel)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(SpacingTokens.xs), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Outlined.BatteryChargingFull, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    Text("Thermal & low-battery guard", style = MaterialTheme.typography.bodyMedium)
                }
                Switch(
                    checked = ready.preferences.batteryThermalGuardEnabled,
                    onCheckedChange = viewModel::setBatteryThermalGuard
                )
            }
        }

        HairlineSectionCard {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Wi-Fi only downloads", style = MaterialTheme.typography.bodyMedium)
                Switch(
                    checked = ready.preferences.wifiOnlyDownloads,
                    onCheckedChange = viewModel::setWifiOnly
                )
            }
            HardwareSpecRow("Models used", ByteFormatter.formatBytes(ready.installedBytes))
            HardwareSpecRow("Free space", ByteFormatter.formatBytes(caps.freeStorageBytes))
            Spacer(modifier = Modifier.height(SpacingTokens.xs))
            OutlinedButton(
                onClick = viewModel::clearPartialDownloads,
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(Icons.Outlined.CleaningServices, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.size(SpacingTokens.xxs))
                Text("Clear partial downloads")
            }
        }

        HairlineSectionCard {
            Text("LLM Model Override", style = MaterialTheme.typography.titleSmall)
            ready.llmModels.forEach { m ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .minimumInteractiveComponentSize()
                        .clickable { viewModel.requestSelectLlmModel(m) }
                        .padding(vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    RadioButton(selected = m.isActive, onClick = { viewModel.requestSelectLlmModel(m) })
                    Column(modifier = Modifier.weight(1f)) {
                        Text(m.entry.name, style = MaterialTheme.typography.bodyMedium)
                        Text(
                            "${m.entry.tier.name} • ${ByteFormatter.formatBytes(m.entry.sizeBytes)}",
                            style = MonoSpecTextStyle,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    when {
                        m.exceedsDeviceRam -> StatusPillBadge("Heavy", BadgeTone.WARNING)
                        m.installState is ModelInstallState.Downloaded -> StatusPillBadge("Ready", BadgeTone.SUCCESS)
                        else -> StatusPillBadge("Get", BadgeTone.NEUTRAL)
                    }
                }
            }
        }

        HairlineSectionCard {
            Text("Hardware Specs", style = MaterialTheme.typography.titleSmall)
            HardwareSpecRow("Model", caps.deviceModelName)
            HardwareSpecRow("Tier", caps.tier.name)
            HardwareSpecRow("RAM", "${ByteFormatter.formatRamGb(caps.totalRamBytes)} (${ByteFormatter.formatRamGb(caps.availableRamBytes)} free)")
            HardwareSpecRow("CPU", "${caps.cpuAbi} • ${caps.cpuCoreCount} cores")
            HardwareSpecRow("Android", "SDK ${caps.sdkVersion}")
            Spacer(modifier = Modifier.height(SpacingTokens.xs))
            OutlinedButton(
                onClick = {
                    viewModel.reopenOnboarding()
                    onReopenOnboarding()
                },
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(Icons.Outlined.RestartAlt, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.size(SpacingTokens.xxs))
                Text("Re-run Setup Wizard")
            }
        }
    }
}
