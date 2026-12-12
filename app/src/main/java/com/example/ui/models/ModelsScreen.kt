package com.example.ui.models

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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.CloudDownload
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.FolderOff
import androidx.compose.material.icons.outlined.Pause
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.domain.model.ModelInstallState
import com.example.domain.model.ModelType
import com.example.domain.model.ModelWithStatus
import com.example.domain.util.ByteFormatter
import com.example.ui.components.BadgeTone
import com.example.ui.components.EmptyStatePanel
import com.example.ui.components.HairlineSectionCard
import com.example.ui.components.HeavyModelWarningDialog
import com.example.ui.components.LoadingSkeletonCard
import com.example.ui.components.NoticeBanner
import com.example.ui.components.NoticeTone
import com.example.ui.components.StatusPillBadge
import com.example.ui.i18n.LocalAppStrings
import com.example.ui.theme.MonoSpecTextStyle
import com.example.ui.theme.SpacingTokens

@Composable
fun ModelsScreen(
    modifier: Modifier = Modifier,
    viewModel: ModelsViewModel = hiltViewModel()
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val strings = LocalAppStrings.current

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        when (val current = state) {
            is ModelsUiState.Loading -> {
                Column(
                    modifier = Modifier
                        .widthIn(max = 720.dp)
                        .fillMaxWidth()
                        .padding(SpacingTokens.md),
                    verticalArrangement = Arrangement.spacedBy(SpacingTokens.md)
                ) {
                    LoadingSkeletonCard()
                    LoadingSkeletonCard()
                    LoadingSkeletonCard()
                }
            }

            is ModelsUiState.Ready -> {
                if (current.pendingHeavyWarning != null) {
                    HeavyModelWarningDialog(
                        model = current.pendingHeavyWarning.model,
                        capabilities = current.capabilities,
                        onConfirmUseAnyway = viewModel::confirmHeavyModelAction,
                        onDismiss = viewModel::dismissHeavyModelWarning
                    )
                }

                LazyColumn(
                    modifier = Modifier
                        .widthIn(max = 720.dp)
                        .fillMaxSize(),
                    contentPadding = PaddingValues(
                        horizontal = SpacingTokens.screenHorizontal,
                        vertical = SpacingTokens.md
                    ),
                    verticalArrangement = Arrangement.spacedBy(SpacingTokens.sm)
                ) {
                    item(key = "header") {
                        Column(verticalArrangement = Arrangement.spacedBy(SpacingTokens.xs)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = strings.modelsTitle,
                                    style = MaterialTheme.typography.headlineSmall
                                )
                                Text(
                                    text = "${ByteFormatter.formatBytes(current.capabilities.freeStorageBytes)} free",
                                    style = MonoSpecTextStyle,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }

                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(SpacingTokens.xs)
                            ) {
                                ModelFilterTab.entries.forEach { tab ->
                                    val label = when (tab) {
                                        ModelFilterTab.ALL -> "All"
                                        ModelFilterTab.LLM -> "AI Brain"
                                        ModelFilterTab.SPEECH -> "Speech"
                                        ModelFilterTab.INSTALLED -> "Installed"
                                    }
                                    FilterChip(
                                        selected = tab == current.selectedFilter,
                                        onClick = { viewModel.selectFilter(tab) },
                                        label = { Text(label) },
                                        modifier = Modifier.testTag("models_filter_${tab.name.lowercase()}")
                                    )
                                }
                            }
                        }
                    }

                    if (!current.bannerMessage.isNullOrBlank()) {
                        item(key = "error_banner") {
                            Column {
                                NoticeBanner(
                                    title = "Storage check",
                                    message = current.bannerMessage,
                                    tone = NoticeTone.ERROR
                                )
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.End
                                ) {
                                    TextButton(onClick = viewModel::dismissBanner) {
                                        Text("Dismiss")
                                    }
                                }
                            }
                        }
                    }

                    if (current.models.isEmpty()) {
                        item(key = "empty_models") {
                            EmptyStatePanel(
                                icon = Icons.Outlined.FolderOff,
                                title = "No installed models",
                                description = "Download an AI brain or speech pack to run completely offline.",
                                actionLabel = "Browse models",
                                onActionClick = { viewModel.selectFilter(ModelFilterTab.ALL) }
                            )
                        }
                    } else {
                        items(
                            items = current.models,
                            key = { it.entry.id }
                        ) { model ->
                            ModelCatalogCard(
                                model = model,
                                onDownload = { viewModel.requestDownload(model) },
                                onPause = { viewModel.pauseDownload(model.entry.id) },
                                onResume = { viewModel.resumeDownload(model.entry.id) },
                                onCancel = { viewModel.cancelDownload(model.entry.id) },
                                onActivate = { viewModel.requestActivate(model) },
                                onDelete = { viewModel.deleteModel(model.entry.id) }
                            )
                        }
                    }

                    item(key = "bottom_spacer") {
                        Spacer(modifier = Modifier.height(SpacingTokens.md))
                    }
                }
            }
        }
    }
}

@Composable
private fun ModelCatalogCard(
    model: ModelWithStatus,
    onDownload: () -> Unit,
    onPause: () -> Unit,
    onResume: () -> Unit,
    onCancel: () -> Unit,
    onActivate: () -> Unit,
    onDelete: () -> Unit
) {
    HairlineSectionCard(
        modifier = Modifier.testTag("model_card_${model.entry.id}")
    ) {
        // Badges Row
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(SpacingTokens.xs),
            verticalAlignment = Alignment.CenterVertically
        ) {
            StatusPillBadge(
                label = if (model.entry.type == ModelType.LLM) {
                    "${model.entry.tier.name} LLM"
                } else {
                    "VOSK ${model.entry.languageCode.uppercase()}"
                },
                tone = BadgeTone.NEUTRAL
            )
            if (model.isRecommendedForDevice) {
                StatusPillBadge(label = "Recommended", tone = BadgeTone.PRIMARY)
            }
            if (model.isActive) {
                StatusPillBadge(
                    label = "Active",
                    tone = BadgeTone.SUCCESS,
                    icon = Icons.Outlined.CheckCircle
                )
            }
            if (model.exceedsDeviceRam) {
                StatusPillBadge(label = "Exceeds RAM", tone = BadgeTone.WARNING)
            }
        }

        Spacer(modifier = Modifier.height(SpacingTokens.xs))

        Text(
            text = model.entry.name,
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface
        )
        Spacer(modifier = Modifier.height(2.dp))
        Text(
            text = model.entry.description,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        Spacer(modifier = Modifier.height(SpacingTokens.xs))

        Text(
            text = buildString {
                append(ByteFormatter.formatBytes(model.entry.sizeBytes))
                if (model.entry.quantization.isNotBlank()) append(" • ${model.entry.quantization}")
                if (model.entry.type == ModelType.LLM) {
                    append(" • Min ${ByteFormatter.formatRamFromMb(model.entry.minRamMb)} RAM")
                }
                append(" • ${model.entry.license}")
            },
            style = MonoSpecTextStyle,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        Spacer(modifier = Modifier.height(SpacingTokens.sm))
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        Spacer(modifier = Modifier.height(SpacingTokens.sm))

        when (val st = model.installState) {
            is ModelInstallState.NotDownloaded -> {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End
                ) {
                    Button(
                        onClick = onDownload,
                        modifier = Modifier.testTag("download_btn_${model.entry.id}")
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.CloudDownload,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.size(SpacingTokens.xs))
                        Text("Download")
                    }
                }
            }

            is ModelInstallState.Queued -> {
                Column(verticalArrangement = Arrangement.spacedBy(SpacingTokens.xs)) {
                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Queued (waiting for network constraints)…",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.weight(1f)
                        )
                        TextButton(onClick = onCancel) {
                            Text("Cancel")
                        }
                    }
                }
            }

            is ModelInstallState.Downloading -> {
                Column(verticalArrangement = Arrangement.spacedBy(SpacingTokens.xs)) {
                    LinearProgressIndicator(
                        progress = { st.progressFraction },
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "${(st.progressFraction * 100).toInt()}% • ${
                                ByteFormatter.formatBytes(st.bytesDownloaded)
                            } / ${ByteFormatter.formatBytes(st.totalBytes)}",
                            style = MonoSpecTextStyle,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Row {
                            IconButton(onClick = onPause) {
                                Icon(Icons.Outlined.Pause, contentDescription = "Pause download")
                            }
                            IconButton(onClick = onCancel) {
                                Icon(Icons.Outlined.Close, contentDescription = "Cancel download")
                            }
                        }
                    }
                }
            }

            is ModelInstallState.Paused -> {
                Column(verticalArrangement = Arrangement.spacedBy(SpacingTokens.xs)) {
                    LinearProgressIndicator(
                        progress = { st.progressFraction },
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = st.reason ?: "Paused • ${ByteFormatter.formatBytes(st.bytesDownloaded)} saved",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.tertiary,
                            modifier = Modifier.weight(1f)
                        )
                        Row {
                            OutlinedButton(onClick = onResume) {
                                Icon(
                                    imageVector = Icons.Outlined.PlayArrow,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.size(SpacingTokens.xxs))
                                Text("Resume")
                            }
                            IconButton(onClick = onCancel) {
                                Icon(Icons.Outlined.Close, contentDescription = "Cancel download")
                            }
                        }
                    }
                }
            }

            is ModelInstallState.Verifying -> {
                Column(verticalArrangement = Arrangement.spacedBy(SpacingTokens.xs)) {
                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                    Text(
                        text = "Verifying SHA-256 checksum…",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }

            is ModelInstallState.Downloaded -> {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "SHA-256 verified (${st.verifiedSha256.take(10)}…)",
                        style = MonoSpecTextStyle,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.weight(1f)
                    )
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(SpacingTokens.xs),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (!model.isActive) {
                            OutlinedButton(
                                onClick = onActivate,
                                modifier = Modifier.testTag("activate_btn_${model.entry.id}")
                            ) {
                                Text("Set active")
                            }
                        }
                        IconButton(
                            onClick = onDelete,
                            modifier = Modifier.testTag("delete_btn_${model.entry.id}")
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.DeleteOutline,
                                contentDescription = "Delete ${model.entry.name}"
                            )
                        }
                    }
                }
            }

            is ModelInstallState.Error -> {
                Column(verticalArrangement = Arrangement.spacedBy(SpacingTokens.xs)) {
                    Text(
                        text = st.message,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        TextButton(onClick = onCancel) {
                            Text("Discard")
                        }
                        Button(onClick = onDownload) {
                            Icon(
                                imageVector = Icons.Outlined.Refresh,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.size(SpacingTokens.xxs))
                            Text(if (st.canResume) "Resume" else "Retry")
                        }
                    }
                }
            }
        }
    }
}
