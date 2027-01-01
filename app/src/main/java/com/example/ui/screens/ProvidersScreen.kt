package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.NetworkCheck
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.AiModelCatalog
import com.example.data.CachedConnectorEntity
import com.example.data.ConnectorKind
import com.example.data.FreeProviderTemplates
import com.example.ui.ForgeViewModel
import com.example.ui.components.ApiKeySlotRow
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.ForgeCard
import com.example.ui.components.StatusPill
import com.example.ui.components.SubScreenTopBar
import com.example.ui.components.VaultHealthCard
import com.example.ui.components.copyTextToClipboard

@Composable
fun ProvidersScreen(
    viewModel: ForgeViewModel,
    contentPadding: PaddingValues,
    onBack: () -> Unit
) {
    val connectors by viewModel.connectors.collectAsStateWithLifecycle()
    val testResults by viewModel.providerTestResult.collectAsStateWithLifecycle()
    val activeProviderId by viewModel.activeProviderId.collectAsStateWithLifecycle()
    val vaultHealth by viewModel.vaultHealth.collectAsStateWithLifecycle()
    val vaultBusy by viewModel.vaultBusy.collectAsStateWithLifecycle()
    val context = LocalContext.current

    LaunchedEffect(connectors.size) {
        viewModel.refreshVaultHealth()
    }

    val providers = remember(connectors) {
        connectors.filter { it.kind == ConnectorKind.PROVIDER.name }
    }

    var provName by remember { mutableStateOf("") }
    var provUrl by remember { mutableStateOf("") }
    var provModel by remember { mutableStateOf("") }
    var provKey by remember { mutableStateOf("") }
    var showKeyInput by remember { mutableStateOf(false) }

    var rotatingProvider by remember { mutableStateOf<CachedConnectorEntity?>(null) }
    var revealedKeyIds by remember { mutableStateOf<Set<String>>(emptySet()) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .padding(
                top = contentPadding.calculateTopPadding(),
                bottom = contentPadding.calculateBottomPadding()
            )
    ) {
        SubScreenTopBar(
            title = "API Keys & Providers",
            subtitle = "AES-256-GCM device vault · ${providers.size} custom provider(s)",
            onBack = onBack
        )

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // Built-in Firebase AI Logic card
            item(key = "builtin_firebase") {
                val isBuiltInActive = activeProviderId == "firebase_ai_logic"
                ForgeCard(
                    modifier = Modifier.widthIn(max = 760.dp),
                    borderColor = if (isBuiltInActive) MaterialTheme.colorScheme.tertiary.copy(alpha = 0.7f)
                    else MaterialTheme.colorScheme.outline.copy(alpha = 0.55f)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Firebase AI Logic (Built-in)", style = MaterialTheme.typography.titleMedium)
                            Text(
                                text = "${AiModelCatalog.GEMINI_HYDROGEN} · ${AiModelCatalog.GEMINI_FLASH_LITE} · Nano Banana",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                        if (isBuiltInActive) {
                            StatusPill(
                                icon = Icons.Rounded.VerifiedUser,
                                label = "Active",
                                tint = MaterialTheme.colorScheme.tertiary
                            )
                        } else {
                            OutlinedButton(
                                onClick = { viewModel.setActiveProvider("firebase_ai_logic") },
                                modifier = Modifier.height(48.dp)
                            ) { Text("Use") }
                        }
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = "Protected by App Check. Zero API key needed. Automatic failover to flash-lite for fast responses, plus multimodal & image generation.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            // Encrypted Vault Health & Master Key Controls
            item(key = "vault_health") {
                VaultHealthCard(
                    summary = vaultHealth,
                    isBusy = vaultBusy,
                    onRotateMasterKey = {
                        revealedKeyIds = emptySet()
                        viewModel.rotateMasterVaultKey()
                    },
                    onPurgeOrphaned = {
                        revealedKeyIds = emptySet()
                        viewModel.purgeOrphanedVaultKeys()
                    },
                    modifier = Modifier.widthIn(max = 760.dp)
                )
            }

            // Security Vault Note + Add Provider Form
            item(key = "add_form") {
                ForgeCard(modifier = Modifier.widthIn(max = 760.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Lock,
                            contentDescription = "Encrypted vault",
                            tint = MaterialTheme.colorScheme.tertiary,
                            modifier = Modifier.size(18.dp)
                        )
                        Text("Add Third-Party Provider & Key", style = MaterialTheme.typography.titleMedium)
                    }
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "Keys are encrypted locally with Android Keystore AES-256-GCM and never leave your phone or sync to Firestore.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    Text("Free-Tier Quick Fill", style = MaterialTheme.typography.labelLarge)
                    Spacer(modifier = Modifier.height(6.dp))
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        FreeProviderTemplates.forEach { tpl ->
                            FilterChip(
                                selected = provName == tpl.name,
                                onClick = {
                                    provName = tpl.name
                                    provUrl = tpl.baseUrl
                                    provModel = tpl.defaultModel
                                },
                                label = { Text(tpl.name) }
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    OutlinedTextField(
                        value = provName,
                        onValueChange = { provName = it },
                        label = { Text("Provider name") },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("provider_name_input")
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    OutlinedTextField(
                        value = provUrl,
                        onValueChange = { provUrl = it },
                        label = { Text("OpenAI-compatible base URL") },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("provider_url_input")
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    OutlinedTextField(
                        value = provModel,
                        onValueChange = { provModel = it },
                        label = { Text("Default model ID") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    OutlinedTextField(
                        value = provKey,
                        onValueChange = { provKey = it },
                        label = { Text("API key (encrypted on device only)") },
                        singleLine = true,
                        visualTransformation = if (showKeyInput) VisualTransformation.None else PasswordVisualTransformation(),
                        trailingIcon = {
                            IconButton(onClick = { showKeyInput = !showKeyInput }) {
                                Icon(
                                    imageVector = if (showKeyInput) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                                    contentDescription = if (showKeyInput) "Hide key" else "Show key"
                                )
                            }
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("provider_key_input")
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    Button(
                        onClick = {
                            if (viewModel.addProvider(provName, provUrl, provModel, provKey, "")) {
                                provName = ""
                                provUrl = ""
                                provModel = ""
                                provKey = ""
                                showKeyInput = false
                            }
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("save_provider_button")
                    ) {
                        Icon(Icons.Rounded.Key, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Encrypt & Save Provider")
                    }
                }
            }

            if (providers.isEmpty()) {
                item(key = "empty_providers") {
                    EmptyStateCard(
                        icon = Icons.Rounded.Key,
                        title = "No custom providers saved",
                        subtitle = "Pick a free-tier template above (Groq, OpenRouter, Mistral, Hugging Face, or local Ollama) to test endpoints and store keys securely.",
                        modifier = Modifier.widthIn(max = 760.dp)
                    )
                }
            } else {
                items(providers, key = { it.id }) { p ->
                    val keyId = remember(p.name) { ForgeViewModel.providerKeyId(p.name) }
                    val isRevealed = p.id in revealedKeyIds
                    val keyDisplay = remember(isRevealed, keyId, p.hasKey, p.updatedAtMs) {
                        if (isRevealed) {
                            viewModel.keyStore.getKey(keyId) ?: "No key saved"
                        } else {
                            viewModel.keyStore.getMaskedHint(keyId)
                        }
                    }
                    val testMsg = testResults[p.id]
                    val isActive = activeProviderId == p.id

                    ForgeCard(
                        modifier = Modifier.widthIn(max = 760.dp),
                        borderColor = if (isActive) MaterialTheme.colorScheme.primary.copy(alpha = 0.7f)
                        else MaterialTheme.colorScheme.outline.copy(alpha = 0.55f)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(p.name, style = MaterialTheme.typography.titleMedium)
                                Text(
                                    text = "${p.modelId.ifBlank { "default model" }} · ${p.endpointOrRepo}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.primary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            if (isActive) {
                                Icon(
                                    imageVector = Icons.Rounded.CheckCircle,
                                    contentDescription = "Selected provider",
                                    tint = MaterialTheme.colorScheme.tertiary,
                                    modifier = Modifier.size(22.dp)
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(6.dp))
                        ApiKeySlotRow(
                            keyDisplay = keyDisplay,
                            isRevealed = isRevealed,
                            hasSavedKey = p.hasKey,
                            onToggleReveal = {
                                revealedKeyIds = if (isRevealed) revealedKeyIds - p.id else revealedKeyIds + p.id
                            },
                            onCopyKey = {
                                val raw = viewModel.keyStore.getKey(keyId)
                                if (!raw.isNullOrBlank()) {
                                    if (copyTextToClipboard(context, "${p.name} API Key", raw, sensitive = true)) {
                                        viewModel.showToast("API key copied (marked sensitive)")
                                    }
                                } else {
                                    viewModel.showToast("No readable key saved for ${p.name}")
                                }
                            }
                        )
                        if (!testMsg.isNullOrBlank()) {
                            Text(
                                text = testMsg,
                                style = MaterialTheme.typography.labelSmall,
                                color = if (testMsg.startsWith("HTTP 2")) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.secondary
                            )
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            OutlinedButton(
                                onClick = { viewModel.testProvider(p) },
                                modifier = Modifier.height(48.dp)
                            ) {
                                Icon(Icons.Rounded.NetworkCheck, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Test")
                            }
                            OutlinedButton(
                                onClick = { rotatingProvider = p },
                                modifier = Modifier.height(48.dp)
                            ) { Text("Rotate Key") }
                            if (!isActive) {
                                OutlinedButton(
                                    onClick = { viewModel.setActiveProvider(p.id) },
                                    modifier = Modifier.height(48.dp)
                                ) { Text("Select") }
                            }
                            Spacer(modifier = Modifier.weight(1f))
                            IconButton(onClick = {
                                revealedKeyIds = revealedKeyIds - p.id
                                viewModel.deleteConnector(p)
                            }) {
                                Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete provider")
                            }
                        }
                    }
                }
            }
        }
    }

    rotatingProvider?.let { target ->
        RotateKeyDialog(
            providerName = target.name,
            onDismiss = { rotatingProvider = null },
            onSave = { newKey ->
                viewModel.rotateProviderKey(target, newKey)
                rotatingProvider = null
            },
            onClear = {
                revealedKeyIds = revealedKeyIds - target.id
                viewModel.removeProviderKey(target)
                rotatingProvider = null
            }
        )
    }
}

@Composable
private fun RotateKeyDialog(
    providerName: String,
    onDismiss: () -> Unit,
    onSave: (String) -> Unit,
    onClear: () -> Unit
) {
    var keyDraft by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Update Key · $providerName") },
        text = {
            OutlinedTextField(
                value = keyDraft,
                onValueChange = { keyDraft = it },
                label = { Text("New API key") },
                singleLine = true,
                visualTransformation = PasswordVisualTransformation(),
                modifier = Modifier.fillMaxWidth()
            )
        },
        confirmButton = {
            Button(
                onClick = { onSave(keyDraft) },
                enabled = keyDraft.isNotBlank(),
                modifier = Modifier.height(48.dp)
            ) { Text("Save") }
        },
        dismissButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                TextButton(onClick = onClear, modifier = Modifier.height(48.dp)) { Text("Clear Key") }
                TextButton(onClick = onDismiss, modifier = Modifier.height(48.dp)) { Text("Cancel") }
            }
        }
    )
}
