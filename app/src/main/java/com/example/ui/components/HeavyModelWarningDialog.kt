package com.example.ui.components

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import com.example.R
import com.example.domain.model.DeviceCapabilities
import com.example.domain.model.ModelEntry
import com.example.domain.util.ByteFormatter

@Composable
fun HeavyModelWarningDialog(
    model: ModelEntry,
    capabilities: DeviceCapabilities,
    onConfirmUseAnyway: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = {
            Icon(
                imageVector = Icons.Outlined.WarningAmber,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.tertiary
            )
        },
        title = {
            Text(text = stringResource(R.string.heavy_model_warning_title))
        },
        text = {
            Text(
                text = stringResource(
                    R.string.heavy_model_warning_body,
                    model.name,
                    ByteFormatter.formatRamFromMb(model.minRamMb),
                    ByteFormatter.formatRamGb(capabilities.totalRamBytes)
                )
            )
        },
        confirmButton = {
            Button(
                onClick = onConfirmUseAnyway,
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.tertiary,
                    contentColor = MaterialTheme.colorScheme.onTertiary
                ),
                modifier = Modifier.testTag("heavy_model_confirm_button")
            ) {
                Text(text = stringResource(R.string.heavy_model_warning_confirm))
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.testTag("heavy_model_cancel_button")
            ) {
                Text(text = stringResource(R.string.heavy_model_warning_cancel))
            }
        }
    )
}
