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
import com.google.firebase.FirebaseApp
import com.example.ui.ForgeViewModel
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.ForgeCard
import com.example.ui.components.StatusPill
import com.example.ui.components.SubScreenTopBar

@Composable
fun ProvidersScreen(
    viewModel: ForgeViewModel,
    contentPadding: PaddingValues,
    onBack: () -> Unit
) {
    val connectors by viewModel.connectors.collectAsStateWithLifecycle()
    val testResults by viewModel.providerTestResult.collectAsStateWithLifecycle()
    val activeProviderId by viewModel.activeProviderId.collectAsStateWithLifecycle()
    val context = androidx.compose.ui.platform.LocalContext.current
    val hasDefaultFirebaseApp = remember(context) {
        FirebaseApp.getApps(context).any { it.name == FirebaseApp.DEFAULT_APP_NAME }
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
            item(key = "provider_routing_disclosure") {
                ForgeCard(modifier = Modifier.widthIn(max = 760.dp)) {
                    Text("Generation routing", style = MaterialTheme.typography.titleSmall)
                    Text(
                        "Text-only generation in Studio, Chat, Web/Game, Codex, Skills, and runtime code fixes routes to the selected enabled OpenAI-compatible profile. " +
                            "External calls use bounded chat-completions requests and return a completed response (not token streaming). Prompts and included recent chat history are sent to the selected endpoint; review its privacy and retention terms. " +
                            "Attachments, image generation, audio/video analysis, music composition, and Search-grounded mode require Firebase AI Logic. " +
                            "Provider credentials remain in the device-local encrypted vault until sent to the selected endpoint; redirects are disabled.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            // Built-in Firebase AI Logic card
            item(key = "builtin_firebase") {
                val isBuiltInSelected = activeProviderId == "firebase_ai_logic"
                val isBuiltInActive = isBuiltInSelected && hasDefaultFirebaseApp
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
                                text = "${AiModelCatalog.GEMINI_HYDROGEN} · ${AiModelCatalog.GEMINI_FLASH_LITE} · ${AiModelCatalog.GEMINI_IMAGE_FAST}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                        when {
                            !hasDefaultFirebaseApp -> {
                                StatusPill(
                                    icon = Icons.Rounded.NetworkCheck,
                                    label = "Not configured",
                                    tint = MaterialTheme.colorScheme.error
                                )
                            }
                            isBuiltInActive -> {
                                StatusPill(
                                    icon = Icons.Rounded.VerifiedUser,
                                    label = "Active",
                                    tint = MaterialTheme.colorScheme.tertiary
                                )
                            }
                            else -> {
                                OutlinedButton(
                                    onClick = { viewModel.setActiveProvider("firebase_ai_logic") },
                                    modifier = Modifier.height(48.dp)
                                ) { Text("Use") }
                            }
                        }
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = if (hasDefaultFirebaseApp) {
                            "Uses Firebase AI Logic. Requires internet access and valid Firebase App Check configuration; no provider API key is stored in the device vault. Automatic model failover is available for retryable service errors."
                        } else {
                            "Unavailable in this installation: the default Firebase app is not configured. Cloud AI generation needs Firebase configuration and internet access. Local workspace, saved projects, and on-device runtimes remain available offline."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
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
                        text = "Keys are encrypted locally with Android Keystore AES-256-GCM and are never stored in Firestore. When you use a provider, its key is sent only to that selected endpoint in the HTTPS Authorization header (or the restricted local Ollama endpoint).",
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
                    val isRevealed = p.id in revealedKeyIds
                    var keyDisplay by remember(p.id) {
                        mutableStateOf(if (p.hasKey) "Loading…" else "No key saved")
                    }
                    LaunchedEffect(p.id, p.name, p.hasKey, isRevealed) {
                        keyDisplay = if (p.hasKey) {
                            viewModel.loadProviderKeyDisplay(p.name, isRevealed)
                        } else {
                            "No key saved"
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
                                    contentDescription = "Selected profile for supported text generation and text chat",
                                    tint = MaterialTheme.colorScheme.tertiary,
                                    modifier = Modifier.size(22.dp)
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(6.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "Key: $keyDisplay",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            IconButton(
                                onClick = {
                                    revealedKeyIds = if (isRevealed) revealedKeyIds - p.id else revealedKeyIds + p.id
                                }
                            ) {
                                Icon(
                                    imageVector = if (isRevealed) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                                    contentDescription = "Toggle key visibility"
                                )
                            }
                        }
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
                                ) { Text("Select profile") }
                            }
                            Spacer(modifier = Modifier.weight(1f))
                            IconButton(onClick = { viewModel.deleteConnector(p) }) {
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
