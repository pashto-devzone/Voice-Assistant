package com.example.ui.settings

import android.app.Activity
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.WorkspacePremium
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import com.example.BuildConfig
import com.example.ui.components.BadgeTone
import com.example.ui.components.HairlineSectionCard
import com.example.ui.components.HardwareSpecRow
import com.example.ui.components.NoticeBanner
import com.example.ui.components.NoticeTone
import com.example.ui.components.StatusPillBadge
import com.example.ui.i18n.LocalAppStrings
import com.example.ui.theme.SpacingTokens

@Composable
fun SubscriptionScreen(
    onBack: () -> Unit,
    viewModel: SettingsViewModel = hiltViewModel()
) {
    val strings = LocalAppStrings.current
    val activity = LocalContext.current as? Activity

    SubPageScaffold(title = strings.settingsSubscription, onBack = onBack) { ready ->
        HairlineSectionCard {
            Row(
                horizontalArrangement = Arrangement.spacedBy(SpacingTokens.xs),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(Icons.Outlined.WorkspacePremium, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                Text(
                    text = if (ready.entitlement.isPro) "Pro Active" else "Upgrade to Pro",
                    style = MaterialTheme.typography.titleMedium
                )
            }
            Spacer(modifier = Modifier.height(SpacingTokens.xs))
            Text(
                text = "• Unlimited multi-step routines\n• Custom wake-word detection\n• Full JSON automation backup",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            if (ready.entitlement.isPro && ready.entitlement.isOfflineGraceActive) {
                Spacer(modifier = Modifier.height(SpacingTokens.xs))
                StatusPillBadge("Cached offline license valid", BadgeTone.SUCCESS, icon = Icons.Outlined.CheckCircle)
            }
        }

        ready.billing.statusMessage?.let { msg ->
            NoticeBanner(title = null, message = msg, tone = NoticeTone.INFO)
        }

        ready.billing.plans.forEach { plan ->
            HairlineSectionCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(plan.title, style = MaterialTheme.typography.titleMedium)
                        plan.trialLabel?.let {
                            Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
                        }
                    }
                    Text(plan.formattedPrice, style = MaterialTheme.typography.titleMedium)
                }
                Spacer(modifier = Modifier.height(SpacingTokens.sm))
                Button(
                    onClick = { viewModel.purchasePlan(activity, plan) },
                    enabled = !ready.entitlement.isPro,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("subscribe_${plan.productId}")
                ) {
                    Text(if (ready.entitlement.isPro) "Subscribed" else "Start Free Trial")
                }
            }
        }

        OutlinedButton(
            onClick = viewModel::restorePurchases,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("restore_purchases_button")
        ) {
            Text("Restore Purchases")
        }
    }
}

@Composable
fun PrivacyPolicyScreen(onBack: () -> Unit) {
    val strings = LocalAppStrings.current
    SubPageScaffold(title = strings.settingsPrivacyPolicy, onBack = onBack) {
        HairlineSectionCard {
            Text("100% On-Device Processing", style = MaterialTheme.typography.titleMedium)
            Spacer(modifier = Modifier.height(SpacingTokens.xs))
            Text(
                text = "Voice Agent transcribes speech and runs AI decisions locally on your phone. Voice audio, transcripts, and screen elements are never sent to external servers.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        HairlineSectionCard {
            Text("Accessibility Data", style = MaterialTheme.typography.titleMedium)
            Spacer(modifier = Modifier.height(SpacingTokens.xs))
            Text(
                text = "Screen layout text is inspected in memory only while executing a command you initiated. Password inputs and banking apps are automatically excluded. Action logs stay in your private local database.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        HairlineSectionCard {
            Text("Permissions", style = MaterialTheme.typography.titleMedium)
            Spacer(modifier = Modifier.height(SpacingTokens.xs))
            Text(
                text = "• Microphone: Offline speech input only.\n• Network: Downloading open-weight models and Play Billing verification.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
fun AboutScreen(onBack: () -> Unit) {
    val strings = LocalAppStrings.current
    SubPageScaffold(title = strings.settingsAbout, onBack = onBack) {
        HairlineSectionCard {
            Text("Voice Agent", style = MaterialTheme.typography.titleLarge)
            Spacer(modifier = Modifier.height(SpacingTokens.xs))
            HardwareSpecRow("Version", BuildConfig.VERSION_NAME)
            HardwareSpecRow("Speech Engine", "Vosk Offline STT")
            HardwareSpecRow("LLM Runtime", "MediaPipe GenAI / llama.cpp interface")
            HardwareSpecRow("Inference Mode", "Local On-Device")
        }
        HairlineSectionCard {
            Text("Open-Source Stack", style = MaterialTheme.typography.titleSmall)
            Spacer(modifier = Modifier.height(SpacingTokens.xs))
            Text(
                text = "Built with Kotlin, Jetpack Compose, Vosk (Apache 2.0), and MediaPipe Tasks GenAI (Apache 2.0). Open-weight model licenses are listed inside the Models catalog.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
