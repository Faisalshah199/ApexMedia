package com.apexmedia.player.feature.onboarding

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BatteryChargingFull
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Security
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.apexmedia.player.R
import com.apexmedia.player.ui.theme.EmeraldSuccess
import com.apexmedia.player.ui.theme.SkyAccent

/**
 * Concise 3-step first-run onboarding explaining offline privacy, Scoped Storage permissions,
 * and default Back/Quit + Battery Guard behavior.
 */
@Composable
fun FirstRunOnboardingDialog(
    onRequestPermissions: () -> Unit,
    onComplete: () -> Unit
) {
    var step by remember { mutableIntStateOf(0) }

    val (icon, titleRes, bodyRes, accent) = when (step) {
        0 -> Quad(Icons.Default.Security, R.string.onboarding_title_welcome, R.string.onboarding_body_welcome, SkyAccent)
        1 -> Quad(Icons.Default.FolderOpen, R.string.onboarding_title_permissions, R.string.onboarding_body_permissions, EmeraldSuccess)
        else -> Quad(Icons.Default.BatteryChargingFull, R.string.onboarding_title_controls, R.string.onboarding_body_controls, SkyAccent)
    }

    AlertDialog(
        onDismissRequest = onComplete,
        modifier = Modifier.testTag("first_run_onboarding_dialog"),
        icon = {
            Icon(
                imageVector = icon,
                contentDescription = stringResource(titleRes),
                tint = accent,
                modifier = Modifier.size(34.dp)
            )
        },
        title = { Text(stringResource(titleRes)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(stringResource(bodyRes), style = MaterialTheme.typography.bodyMedium)
                if (step == 1) {
                    Spacer(Modifier.height(4.dp))
                    OutlinedButton(
                        onClick = onRequestPermissions,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("onboarding_grant_perm_btn")
                    ) {
                        Text(stringResource(R.string.onboarding_grant_permissions))
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "${step + 1} / 3",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (step < 2) step++ else onComplete()
                },
                modifier = Modifier.testTag("onboarding_next_btn")
            ) {
                Text(
                    if (step < 2) stringResource(R.string.action_continue)
                    else stringResource(R.string.action_finish_setup)
                )
            }
        },
        dismissButton = {
            TextButton(
                onClick = onComplete,
                modifier = Modifier.testTag("onboarding_skip_btn")
            ) {
                Text(stringResource(R.string.action_skip))
            }
        }
    )
}

private data class Quad<A, B, C, D>(val a: A, val b: B, val c: C, val d: D)
