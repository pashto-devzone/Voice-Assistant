package com.example.ui.onboarding

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.CloudDownload
import androidx.compose.material.icons.outlined.Memory
import androidx.compose.material.icons.outlined.MicNone
import androidx.compose.material.icons.outlined.NotificationsNone
import androidx.compose.material.icons.outlined.Pause
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Translate
import androidx.compose.material.icons.outlined.Wifi
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.core.content.ContextCompat
import com.example.R
import com.example.domain.model.DeviceTier
import com.example.domain.model.ModelInstallState
import com.example.domain.model.ModelWithStatus
import com.example.domain.model.StorageCheckResult
import com.example.domain.util.ByteFormatter
import com.example.ui.components.BadgeTone
import com.example.ui.components.HairlineSectionCard
import com.example.ui.components.HardwareSpecRow
import com.example.ui.components.LoadingSkeletonCard
import com.example.ui.components.NoticeBanner
import com.example.ui.components.NoticeTone
import com.example.ui.components.StatusPillBadge
import com.example.ui.components.TierIndicatorStrip
import com.example.ui.i18n.LocalAppStrings
import com.example.ui.theme.MonoSpecTextStyle
import com.example.ui.theme.RadiusTokens
import com.example.ui.theme.SpacingTokens

@Composable
fun OnboardingScreen(
    onFinished: () -> Unit,
    viewModel: OnboardingViewModel = hiltViewModel()
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    var stepIndex by rememberSaveable { mutableIntStateOf(0) }

    BackHandler(enabled = stepIndex > 0) {
        stepIndex = 0
    }

    Scaffold(
        contentWindowInsets = WindowInsets.safeDrawing,
        containerColor = MaterialTheme.colorScheme.background
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentAlignment = Alignment.TopCenter
        ) {
            when (val current = state) {
                is OnboardingUiState.Loading -> {
                    Column(
                        modifier = Modifier
                            .widthIn(max = 600.dp)
                            .fillMaxWidth()
                            .padding(SpacingTokens.md),
                        verticalArrangement = Arrangement.spacedBy(SpacingTokens.md)
                    ) {
                        LoadingSkeletonCard()
                        LoadingSkeletonCard()
                    }
                }

                is OnboardingUiState.Ready -> {
                    AnimatedContent(
                        targetState = stepIndex,
                        label = "onboarding_step"
                    ) { step ->
                        if (step == 0) {
                            LanguageStep(
                                state = current,
                                onSelectLanguage = viewModel::selectLanguage,
                                onAgentNameChange = viewModel::updateAgentName,
                                onUserNameChange = viewModel::updateUserName,
                                onNext = { stepIndex = 1 },
                                onSkip = {
                                    viewModel.completeOnboarding()
                                    onFinished()
                                }
                            )
                        } else {
                            BundleDownloadStep(
                                state = current,
                                onBack = { stepIndex = 0 },
                                onToggleWifiOnly = viewModel::setWifiOnly,
                                onDownloadBundle = viewModel::startBundleDownload,
                                onPauseModel = viewModel::pauseDownload,
                                onResumeModel = viewModel::resumeDownload,
                                onCancelModel = viewModel::cancelDownload,
                                onRetryModel = viewModel::downloadModel,
                                onComplete = {
                                    viewModel.completeOnboarding()
                                    onFinished()
                                }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun LanguageStep(
    state: OnboardingUiState.Ready,
    onSelectLanguage: (String) -> Unit,
    onAgentNameChange: (String) -> Unit,
    onUserNameChange: (String) -> Unit,
    onNext: () -> Unit,
    onSkip: () -> Unit
) {
    val strings = LocalAppStrings.current
    var agentNameDraft by remember(state.agentName) { mutableStateOf(state.agentName) }
    var userNameDraft by remember(state.userName) { mutableStateOf(state.userName) }

    Column(
        modifier = Modifier
            .widthIn(max = 600.dp)
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = SpacingTokens.md, vertical = SpacingTokens.lg),
        verticalArrangement = Arrangement.spacedBy(SpacingTokens.md)
    ) {
        StatusPillBadge(
            label = "1 / 2 • OFFLINE VOICE",
            tone = BadgeTone.PRIMARY,
            icon = Icons.Outlined.Translate
        )

        Text(
            text = strings.onboardingPickLanguage,
            style = MaterialTheme.typography.headlineMedium
        )

        HairlineSectionCard {
            state.supportedLanguages.forEachIndexed { idx, lang ->
                val selected = lang.code == state.selectedLanguageCode
                if (idx > 0) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .minimumInteractiveComponentSize()
                        .clickable { onSelectLanguage(lang.code) }
                        .padding(vertical = SpacingTokens.xs)
                        .testTag("onboarding_lang_${lang.code}"),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(SpacingTokens.sm)
                ) {
                    RadioButton(
                        selected = selected,
                        onClick = { onSelectLanguage(lang.code) }
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = lang.displayName,
                            style = MaterialTheme.typography.titleSmall
                        )
                        Text(
                            text = lang.nativeName,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    if (selected) {
                        StatusPillBadge(label = "Selected", tone = BadgeTone.SUCCESS)
                    }
                }
            }
        }

        HairlineSectionCard {
            Text(
                text = "Personalize Voice Names",
                style = MaterialTheme.typography.titleSmall
            )
            Spacer(modifier = Modifier.height(SpacingTokens.xs))
            OutlinedTextField(
                value = agentNameDraft,
                onValueChange = {
                    agentNameDraft = it
                    onAgentNameChange(it)
                },
                label = { Text("Agent wake name (e.g. Jarvis)") },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("onboarding_agent_name_input")
            )
            Spacer(modifier = Modifier.height(SpacingTokens.xs))
            OutlinedTextField(
                value = userNameDraft,
                onValueChange = {
                    userNameDraft = it
                    onUserNameChange(it)
                },
                label = { Text("Your name (agent calls you)") },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("onboarding_user_name_input")
            )
        }

        Spacer(modifier = Modifier.weight(1f, fill = false))

        Button(
            onClick = onNext,
            modifier = Modifier
                .fillMaxWidth()
                .height(52.dp)
                .testTag("onboarding_next_button")
        ) {
            Text("Continue")
        }
        TextButton(
            onClick = onSkip,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("onboarding_skip_button")
        ) {
            Text(strings.onboardingSkip)
        }
    }
}

@Composable
private fun BundleDownloadStep(
    state: OnboardingUiState.Ready,
    onBack: () -> Unit,
    onToggleWifiOnly: (Boolean) -> Unit,
    onDownloadBundle: () -> Unit,
    onPauseModel: (String) -> Unit,
    onResumeModel: (String) -> Unit,
    onCancelModel: (String) -> Unit,
    onRetryModel: (String) -> Unit,
    onComplete: () -> Unit
) {
    val strings = LocalAppStrings.current
    val caps = state.capabilities
    val context = LocalContext.current

    var notificationGranted by remember {
        mutableStateOf(
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.POST_NOTIFICATIONS
                ) == PackageManager.PERMISSION_GRANTED
            } else {
                true
            }
        )
    }
    val notificationLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { notificationGranted = it }

    Column(
        modifier = Modifier
            .widthIn(max = 600.dp)
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = SpacingTokens.md, vertical = SpacingTokens.md),
        verticalArrangement = Arrangement.spacedBy(SpacingTokens.md)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(SpacingTokens.xs)
        ) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "Back")
            }
            StatusPillBadge(
                label = "2 / 2 • ${caps.tier.name} TIER",
                tone = when (caps.tier) {
                    DeviceTier.HIGH -> BadgeTone.SUCCESS
                    DeviceTier.MEDIUM -> BadgeTone.PRIMARY
                    DeviceTier.LOW -> BadgeTone.WARNING
                },
                icon = Icons.Outlined.Memory
            )
        }

        Text(
            text = strings.onboardingDeviceReady,
            style = MaterialTheme.typography.headlineSmall
        )

        // Compact Hardware Summary Card
        HairlineSectionCard {
            TierIndicatorStrip(activeTier = caps.tier)
            Spacer(modifier = Modifier.height(SpacingTokens.sm))
            HardwareSpecRow(
                label = "Device RAM",
                value = "${ByteFormatter.formatRamGb(caps.totalRamBytes)} (${ByteFormatter.formatRamGb(caps.availableRamBytes)} free)"
            )
            HardwareSpecRow(
                label = "Free storage",
                value = ByteFormatter.formatBytes(caps.freeStorageBytes)
            )
            HardwareSpecRow(
                label = "CPU",
                value = "${caps.cpuAbi} • ${caps.cpuCoreCount} cores"
            )

            if (caps.lowRamNotice != null) {
                Spacer(modifier = Modifier.height(SpacingTokens.xs))
                NoticeBanner(title = null, message = caps.lowRamNotice, tone = NoticeTone.WARNING)
            }
        }

        // Concise Bundle Card
        HairlineSectionCard {
            CompactBundleModelRow(
                model = state.recommendedLlm,
                tag = "AI Brain",
                onPause = { onPauseModel(state.recommendedLlm.entry.id) },
                onResume = { onResumeModel(state.recommendedLlm.entry.id) },
                onCancel = { onCancelModel(state.recommendedLlm.entry.id) },
                onRetry = { onRetryModel(state.recommendedLlm.entry.id) }
            )
            Spacer(modifier = Modifier.height(SpacingTokens.xs))
            CompactBundleModelRow(
                model = state.recommendedVosk,
                tag = "Speech (${state.recommendedVosk.entry.languageName})",
                onPause = { onPauseModel(state.recommendedVosk.entry.id) },
                onResume = { onResumeModel(state.recommendedVosk.entry.id) },
                onCancel = { onCancelModel(state.recommendedVosk.entry.id) },
                onRetry = { onRetryModel(state.recommendedVosk.entry.id) }
            )

            AnimatedVisibility(visible = state.storageCheck is StorageCheckResult.Insufficient) {
                val insufficient = state.storageCheck as? StorageCheckResult.Insufficient
                if (insufficient != null) {
                    Spacer(modifier = Modifier.height(SpacingTokens.sm))
                    NoticeBanner(
                        title = stringResource(R.string.insufficient_storage_title),
                        message = stringResource(
                            R.string.insufficient_storage_message,
                            ByteFormatter.formatBytes(insufficient.requiredBytes),
                            ByteFormatter.formatBytes(insufficient.freeBytes),
                            ByteFormatter.formatBytes(insufficient.shortfallBytes)
                        ),
                        tone = NoticeTone.ERROR
                    )
                }
            }

            Spacer(modifier = Modifier.height(SpacingTokens.sm))
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            Spacer(modifier = Modifier.height(SpacingTokens.xs))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(SpacingTokens.xs),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Wifi,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text("Wi-Fi only", style = MaterialTheme.typography.bodyMedium)
                }
                Switch(
                    checked = state.wifiOnlyDownloads,
                    onCheckedChange = onToggleWifiOnly,
                    modifier = Modifier.testTag("onboarding_wifi_only_switch")
                )
            }
        }

    var micGranted by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.RECORD_AUDIO
            ) == PackageManager.PERMISSION_GRANTED
        )
    }
    val micLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { micGranted = it }

    if (!micGranted) {
        Surface(
            shape = RoundedCornerShape(RadiusTokens.md),
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            border = BorderStroke(SpacingTokens.hairlineBorder, MaterialTheme.colorScheme.outlineVariant)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(SpacingTokens.sm),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(SpacingTokens.sm)
            ) {
                Icon(Icons.Outlined.MicNone, contentDescription = null)
                Text(
                    text = "Allow microphone for hands-free \"${state.agentName.ifBlank { "Agent" }}\" wake word",
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.weight(1f)
                )
                OutlinedButton(onClick = {
                    micLauncher.launch(Manifest.permission.RECORD_AUDIO)
                }) {
                    Text("Allow")
                }
            }
        }
    }

    if (!notificationGranted && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        Surface(
            shape = RoundedCornerShape(RadiusTokens.md),
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            border = BorderStroke(SpacingTokens.hairlineBorder, MaterialTheme.colorScheme.outlineVariant)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(SpacingTokens.sm),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(SpacingTokens.sm)
            ) {
                Icon(Icons.Outlined.NotificationsNone, contentDescription = null)
                Text(
                    text = "Allow download notifications",
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.weight(1f)
                )
                OutlinedButton(onClick = {
                    notificationLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                }) {
                    Text("Allow")
                }
            }
        }
    }

        if (state.areAllBundleModelsDownloaded) {
            Button(
                onClick = onComplete,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .testTag("onboarding_continue_button")
            ) {
                Icon(Icons.Outlined.CheckCircle, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.size(SpacingTokens.xs))
                Text(strings.onboardingContinue)
            }
        } else {
            Button(
                onClick = onDownloadBundle,
                enabled = state.storageCheck is StorageCheckResult.Sufficient && !state.isAnyDownloading,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .testTag("onboarding_download_button")
            ) {
                Icon(Icons.Outlined.CloudDownload, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.size(SpacingTokens.xs))
                Text(
                    if (state.isAnyDownloading) {
                        "Downloading…"
                    } else {
                        "${strings.onboardingDownloadBundle} (${ByteFormatter.formatBytes(state.remainingDownloadBytes)})"
                    }
                )
            }
            TextButton(
                onClick = onComplete,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(strings.onboardingSkip)
            }
        }
    }
}

@Composable
private fun CompactBundleModelRow(
    model: ModelWithStatus,
    tag: String,
    onPause: () -> Unit,
    onResume: () -> Unit,
    onCancel: () -> Unit,
    onRetry: () -> Unit
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(RadiusTokens.md),
        color = MaterialTheme.colorScheme.surfaceContainerLow
    ) {
        Column(
            modifier = Modifier.padding(SpacingTokens.sm),
            verticalArrangement = Arrangement.spacedBy(SpacingTokens.xxs)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = tag,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        text = model.entry.name,
                        style = MaterialTheme.typography.titleSmall
                    )
                }
                Text(
                    text = ByteFormatter.formatBytes(model.entry.sizeBytes),
                    style = MonoSpecTextStyle,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            when (val st = model.installState) {
                is ModelInstallState.Downloaded -> {
                    StatusPillBadge("Ready", BadgeTone.SUCCESS, icon = Icons.Outlined.CheckCircle)
                }
                is ModelInstallState.Queued -> LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                is ModelInstallState.Downloading -> {
                    LinearProgressIndicator(progress = { st.progressFraction }, modifier = Modifier.fillMaxWidth())
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("${(st.progressFraction * 100).toInt()}%", style = MonoSpecTextStyle)
                        Row {
                            IconButton(onClick = onPause) { Icon(Icons.Outlined.Pause, "Pause") }
                            IconButton(onClick = onCancel) { Icon(Icons.Outlined.Close, "Cancel") }
                        }
                    }
                }
                is ModelInstallState.Paused -> {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(st.reason ?: "Paused", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.tertiary)
                        Row {
                            IconButton(onClick = onResume) { Icon(Icons.Outlined.PlayArrow, "Resume") }
                            IconButton(onClick = onCancel) { Icon(Icons.Outlined.Close, "Cancel") }
                        }
                    }
                }
                is ModelInstallState.Verifying -> {
                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                    Text("Verifying…", style = MaterialTheme.typography.bodySmall)
                }
                is ModelInstallState.Error -> {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(st.message, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error, modifier = Modifier.weight(1f))
                        TextButton(onClick = onRetry) { Text("Retry") }
                    }
                }
                else -> Unit
            }
        }
    }
}
