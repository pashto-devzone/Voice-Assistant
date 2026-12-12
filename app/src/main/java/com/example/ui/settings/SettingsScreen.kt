package com.example.ui.settings

import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.outlined.AccessibilityNew
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Memory
import androidx.compose.material.icons.outlined.Policy
import androidx.compose.material.icons.outlined.Translate
import androidx.compose.material.icons.outlined.UploadFile
import androidx.compose.material.icons.outlined.WorkspacePremium
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.domain.model.ThemeMode
import com.example.ui.components.BadgeTone
import com.example.ui.components.HairlineSectionCard
import com.example.ui.components.LoadingSkeletonCard
import com.example.ui.components.StatusPillBadge
import com.example.ui.i18n.LocalAppStrings
import com.example.ui.theme.SpacingTokens

@Composable
fun SettingsScreen(
    onOpenLanguageVoice: () -> Unit,
    onOpenAccessibility: () -> Unit,
    onOpenStorageHardware: () -> Unit,
    onOpenSubscription: () -> Unit,
    onOpenPrivacyPolicy: () -> Unit,
    onOpenAbout: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: SettingsViewModel = hiltViewModel()
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val strings = LocalAppStrings.current
    val snackbarHostState = remember { SnackbarHostState() }

    val exportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json")
    ) { uri -> uri?.let { viewModel.exportBackup(it) } }

    val importLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri -> uri?.let { viewModel.importBackup(it) } }

    val ready = state as? SettingsUiState.Ready
    LaunchedEffect(ready?.snackbarMessage) {
        val msg = ready?.snackbarMessage
        if (!msg.isNullOrBlank()) {
            snackbarHostState.showSnackbar(msg)
            viewModel.consumeSnackbar()
        }
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
        containerColor = MaterialTheme.colorScheme.background
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentAlignment = Alignment.TopCenter
        ) {
            when (ready) {
                null -> Column(
                    modifier = Modifier
                        .widthIn(max = 680.dp)
                        .fillMaxWidth()
                        .padding(SpacingTokens.md),
                    verticalArrangement = Arrangement.spacedBy(SpacingTokens.md)
                ) {
                    LoadingSkeletonCard()
                    LoadingSkeletonCard()
                }

                else -> Column(
                    modifier = Modifier
                        .widthIn(max = 680.dp)
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = SpacingTokens.md, vertical = SpacingTokens.md),
                    verticalArrangement = Arrangement.spacedBy(SpacingTokens.md)
                ) {
                    Text(
                        text = strings.settingsTitle,
                        style = MaterialTheme.typography.headlineSmall
                    )

                    // Core settings split into dedicated pages
                    HairlineSectionCard {
                        SettingsMenuRow(
                            icon = Icons.Outlined.Translate,
                            title = strings.settingsLanguageVoice,
                            subtitle = ready.supportedLanguages.firstOrNull {
                                it.code == ready.preferences.preferredLanguageCode
                            }?.let { "${it.displayName} (${it.nativeName})" } ?: ready.preferences.preferredLanguageCode,
                            onClick = onOpenLanguageVoice,
                            testTag = "settings_menu_language_voice"
                        )
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        SettingsMenuRow(
                            icon = Icons.Outlined.AccessibilityNew,
                            title = strings.settingsPhoneControl,
                            subtitle = if (ready.isAccessibilityConnected) "Connected" else "Off",
                            badge = if (ready.isAccessibilityConnected) "Active" to BadgeTone.SUCCESS else "Setup" to BadgeTone.WARNING,
                            onClick = onOpenAccessibility,
                            testTag = "settings_menu_phone_control"
                        )
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        SettingsMenuRow(
                            icon = Icons.Outlined.Memory,
                            title = strings.settingsStorageDevice,
                            subtitle = "${ready.capabilities.tier.name} tier",
                            onClick = onOpenStorageHardware,
                            testTag = "settings_menu_storage_hardware"
                        )
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        SettingsMenuRow(
                            icon = Icons.Outlined.WorkspacePremium,
                            title = strings.settingsSubscription,
                            subtitle = if (ready.entitlement.isPro) "Pro active" else "7-day free trial",
                            badge = if (ready.entitlement.isPro) "PRO" to BadgeTone.SUCCESS else null,
                            onClick = onOpenSubscription,
                            testTag = "settings_menu_subscription"
                        )
                    }

                    // Theme Appearance
                    HairlineSectionCard {
                        Text("Appearance", style = MaterialTheme.typography.titleSmall)
                        Spacer(modifier = Modifier.height(SpacingTokens.xs))
                        SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                            ThemeMode.entries.forEachIndexed { index, mode ->
                                SegmentedButton(
                                    selected = ready.preferences.themeMode == mode,
                                    onClick = { viewModel.setThemeMode(mode) },
                                    shape = SegmentedButtonDefaults.itemShape(index, ThemeMode.entries.size),
                                    modifier = Modifier.testTag("settings_theme_${mode.name.lowercase()}")
                                ) {
                                    Text(
                                        when (mode) {
                                            ThemeMode.SYSTEM -> "System"
                                            ThemeMode.LIGHT -> "Light"
                                            ThemeMode.DARK -> "Dark"
                                        }
                                    )
                                }
                            }
                        }
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                            Spacer(modifier = Modifier.height(SpacingTokens.xs))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("Dynamic color", style = MaterialTheme.typography.bodyMedium)
                                Switch(
                                    checked = ready.preferences.dynamicColorEnabled,
                                    onCheckedChange = viewModel::setDynamicColor
                                )
                            }
                        }
                    }

                    // Backup & Restore (JSON Export / Import)
                    HairlineSectionCard {
                        Text(strings.settingsBackup, style = MaterialTheme.typography.titleSmall)
                        Spacer(modifier = Modifier.height(SpacingTokens.xs))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(SpacingTokens.xs)
                        ) {
                            OutlinedButton(
                                onClick = { exportLauncher.launch("voice_agent_backup.json") },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("settings_export_button")
                            ) {
                                Icon(Icons.Outlined.UploadFile, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.size(SpacingTokens.xxs))
                                Text("Export")
                            }
                            OutlinedButton(
                                onClick = { importLauncher.launch(arrayOf("application/json")) },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("settings_import_button")
                            ) {
                                Icon(Icons.Outlined.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.size(SpacingTokens.xxs))
                                Text("Import")
                            }
                        }
                    }

                    // Privacy Policy & About
                    HairlineSectionCard {
                        SettingsMenuRow(
                            icon = Icons.Outlined.Policy,
                            title = strings.settingsPrivacyPolicy,
                            subtitle = "100% offline • Zero cloud telemetry",
                            onClick = onOpenPrivacyPolicy,
                            testTag = "settings_menu_privacy"
                        )
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        SettingsMenuRow(
                            icon = Icons.Outlined.Info,
                            title = strings.settingsAbout,
                            subtitle = "Engine & version info",
                            onClick = onOpenAbout,
                            testTag = "settings_menu_about"
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SettingsMenuRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    onClick: () -> Unit,
    testTag: String,
    badge: Pair<String, BadgeTone>? = null
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .minimumInteractiveComponentSize()
            .clickable(onClick = onClick)
            .padding(vertical = SpacingTokens.xs)
            .testTag(testTag),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(SpacingTokens.sm)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleSmall)
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        if (badge != null) {
            StatusPillBadge(label = badge.first, tone = badge.second)
        }
        Icon(
            imageVector = Icons.AutoMirrored.Outlined.KeyboardArrowRight,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}
