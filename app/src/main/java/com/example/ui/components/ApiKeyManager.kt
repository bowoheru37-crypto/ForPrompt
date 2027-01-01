package com.example.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Autorenew
import androidx.compose.material.icons.rounded.CleaningServices
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.core.SecureKeyStore

/**
 * Reusable API Key Vault health & master-key management card backed by SecureKeyStore.
 * Never displays raw secrets or logs key material.
 */
@Composable
fun VaultHealthCard(
    summary: SecureKeyStore.VaultHealthSummary,
    isBusy: Boolean,
    onRotateMasterKey: () -> Unit,
    onPurgeOrphaned: () -> Unit,
    modifier: Modifier = Modifier
) {
    val hasOrphans = summary.unreadableEntries > 0
    ForgeCard(
        modifier = modifier,
        borderColor = if (hasOrphans) MaterialTheme.colorScheme.secondary.copy(alpha = 0.7f)
        else MaterialTheme.colorScheme.tertiary.copy(alpha = 0.45f)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.weight(1f)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Shield,
                    contentDescription = "Encrypted Keystore Vault",
                    tint = if (hasOrphans) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.tertiary,
                    modifier = Modifier.size(20.dp)
                )
                Column {
                    Text("Encrypted Key Vault", style = MaterialTheme.typography.titleMedium)
                    Text(
                        text = "AES-256-GCM · Device-only · Alias: ${summary.activeAlias.takeLast(18)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            StatusPill(
                icon = if (hasOrphans) Icons.Rounded.WarningAmber else Icons.Rounded.Lock,
                label = if (hasOrphans) "${summary.unreadableEntries} orphan" else "${summary.readableEntries} ok",
                tint = if (hasOrphans) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.tertiary
            )
        }
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = "${summary.totalEntries} stored key(s) · ${summary.readableEntries} readable · Never backed up or synced to Firestore.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(modifier = Modifier.height(10.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedButton(
                onClick = onRotateMasterKey,
                enabled = !isBusy,
                modifier = Modifier
                    .weight(1f)
                    .height(48.dp)
                    .testTag("vault_rotate_master_key_button")
            ) {
                Icon(Icons.Rounded.Autorenew, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("Rotate Vault Key", maxLines = 1)
            }
            if (hasOrphans) {
                OutlinedButton(
                    onClick = onPurgeOrphaned,
                    enabled = !isBusy,
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("vault_purge_orphaned_button")
                ) {
                    Icon(Icons.Rounded.CleaningServices, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Purge (${summary.unreadableEntries})", maxLines = 1)
                }
            }
        }
    }
}

/**
 * Reusable encrypted API key display slot with 48.dp reveal and copy actions.
 */
@Composable
fun ApiKeySlotRow(
    keyDisplay: String,
    isRevealed: Boolean,
    hasSavedKey: Boolean,
    onToggleReveal: () -> Unit,
    onCopyKey: () -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = "Key: $keyDisplay",
            style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
            color = if (hasSavedKey) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (hasSavedKey) {
                IconButton(
                    onClick = onCopyKey,
                    modifier = Modifier.testTag("api_key_copy_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.ContentCopy,
                        contentDescription = "Copy API key",
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
            IconButton(
                onClick = onToggleReveal,
                modifier = Modifier.testTag("api_key_reveal_button")
            ) {
                Icon(
                    imageVector = if (isRevealed) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                    contentDescription = if (isRevealed) "Hide API key" else "Show API key",
                    modifier = Modifier.size(20.dp)
                )
            }
        }
    }
}
