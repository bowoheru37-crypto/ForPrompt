package com.example.ui.screens

import android.content.Context
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoFixHigh
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Cloud
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Terminal
import androidx.compose.material.icons.rounded.UploadFile
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.io.WorkspaceBundleIo
import com.example.data.runtime.ExecutionMode
import com.example.data.runtime.ExecutionResult
import com.example.data.runtime.RuntimeLanguage
import com.example.data.runtime.RuntimeTemplates
import com.example.ui.ForgeViewModel
import com.example.ui.RuntimeRunState
import com.example.ui.components.CodeSyntaxTransformation
import com.example.ui.components.ForgeCard
import com.example.ui.components.StatusPill
import com.example.ui.components.SubScreenTopBar
import com.example.ui.components.SyntaxColors
import com.example.ui.components.detectCodeLanguage
import com.example.ui.theme.CodeFontFamily
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private val RUNTIME_SYMBOLS = listOf("(", ")", "{", "}", "[", "]", ";", ":", "=", "->", "\"", "'")

@Composable
fun RuntimeScreen(
    viewModel: ForgeViewModel,
    contentPadding: PaddingValues,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    val language by viewModel.runtimeLanguage.collectAsStateWithLifecycle()
    val mode by viewModel.runtimeMode.collectAsStateWithLifecycle()
    val code by viewModel.runtimeCode.collectAsStateWithLifecycle()
    val stdin by viewModel.runtimeStdin.collectAsStateWithLifecycle()
    val runState by viewModel.runtimeState.collectAsStateWithLifecycle()
    val savedSandboxUrl by viewModel.customSandboxUrl.collectAsStateWithLifecycle()

    var showOptions by remember { mutableStateOf(false) }
    var sandboxUrlDraft by remember(savedSandboxUrl) { mutableStateOf(savedSandboxUrl) }
    var sandboxKeyDraft by remember { mutableStateOf("") }
    var sandboxKeyLoaded by remember { mutableStateOf(false) }
    var lastOutputText by remember { mutableStateOf("") }

    // Lazy-load encrypted sandbox key off the main thread only when options are expanded
    LaunchedEffect(showOptions) {
        if (showOptions && !sandboxKeyLoaded) {
            sandboxKeyDraft = withContext(Dispatchers.IO) {
                viewModel.keyStore.getKey("custom_sandbox").orEmpty()
            }
            sandboxKeyLoaded = true
        }
    }

    // Synchronize cursor-aware TextFieldValue with ViewModel code updates
    var editorValue by remember { mutableStateOf(TextFieldValue(code)) }
    LaunchedEffect(code) {
        if (editorValue.text != code) {
            val safeCursor = editorValue.selection.end.coerceIn(0, code.length)
            editorValue = TextFieldValue(code, TextRange(safeCursor))
        }
    }

    val uploadLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            val fileName = resolveDisplayName(context, uri)
            if (fileName.endsWith(".wasm", ignoreCase = true)) {
                viewModel.runWasmBinaryUri(uri)
            } else {
                scope.launch {
                    WorkspaceBundleIo.readTextFromUri(context, uri)
                        .onSuccess { (name, content) ->
                            viewModel.loadCodeIntoRuntime(name, content)
                            viewModel.showToast("Loaded '$name'")
                        }
                        .onFailure {
                            viewModel.showToast(it.localizedMessage ?: "Failed to read file")
                        }
                }
            }
        }
    }

    val exportCodeLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("text/plain")
    ) { uri ->
        if (uri != null) {
            scope.launch {
                WorkspaceBundleIo.writeTextToUri(context, uri, code)
                    .onSuccess { viewModel.showToast("Exported main.${language.extension}") }
                    .onFailure { viewModel.showToast("Failed to export source file") }
            }
        }
    }

    val exportOutputLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("text/plain")
    ) { uri ->
        if (uri != null && lastOutputText.isNotBlank()) {
            scope.launch {
                WorkspaceBundleIo.writeTextToUri(context, uri, lastOutputText)
                    .onSuccess { viewModel.showToast("Exported console output") }
                    .onFailure { viewModel.showToast("Failed to export output") }
            }
        }
    }

    val colorScheme = MaterialTheme.colorScheme
    val syntaxLang = remember(language) {
        detectCodeLanguage("main.${language.extension}", "")
    }
    val isCodeTooLarge = code.length > CodeSyntaxTransformation.MAX_HIGHLIGHT_CHARS
    val syntaxTransformation = remember(syntaxLang, colorScheme, isCodeTooLarge) {
        if (isCodeTooLarge) {
            VisualTransformation.None
        } else {
            CodeSyntaxTransformation(
                colors = SyntaxColors(
                    keyword = colorScheme.primary,
                    string = colorScheme.tertiary,
                    comment = colorScheme.onSurfaceVariant.copy(alpha = 0.72f),
                    number = colorScheme.secondary,
                    tag = colorScheme.primary.copy(alpha = 0.85f)
                ),
                language = syntaxLang
            )
        }
    }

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
            title = "Polyglot Runtime Lab",
            subtitle = "${language.shortLabel} · ${mode.label} · ${RuntimeLanguage.entries.size} engines",
            onBack = onBack,
            trailing = {
                IconButton(
                    onClick = {
                        if (viewModel.canUseSafBundle()) uploadLauncher.launch(arrayOf("*/*"))
                    },
                    modifier = Modifier.testTag("runtime_upload_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.UploadFile,
                        contentDescription = "Import source or .wasm binary"
                    )
                }
                IconButton(
                    onClick = {
                        if (viewModel.canUseSafBundle()) exportCodeLauncher.launch("main.${language.extension}")
                    },
                    modifier = Modifier.testTag("runtime_export_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Download,
                        contentDescription = "Export source file"
                    )
                }
            }
        )

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // Language & Execution Mode Selector Card
            item(key = "lang_selector") {
                ForgeCard(modifier = Modifier.widthIn(max = 780.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Runtime Engine", style = MaterialTheme.typography.titleSmall)
                        val runsOffline = language == RuntimeLanguage.WASM ||
                            language == RuntimeLanguage.BLOOD ||
                            language == RuntimeLanguage.MUNGIL ||
                            (language.supportsOnDevice && mode != ExecutionMode.CLOUD_SANDBOX)
                        StatusPill(
                            icon = if (runsOffline) Icons.Rounded.Memory else Icons.Rounded.Cloud,
                            label = if (runsOffline) "Offline" else "Cloud",
                            tint = if (runsOffline) {
                                MaterialTheme.colorScheme.tertiary
                            } else {
                                MaterialTheme.colorScheme.primary
                            }
                        )
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        RuntimeLanguage.entries.forEach { lang ->
                            FilterChip(
                                selected = language == lang,
                                onClick = { viewModel.selectRuntimeLanguage(lang) },
                                label = { Text(lang.shortLabel, maxLines = 1) },
                                modifier = Modifier.testTag("runtime_lang_${lang.id}")
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        ExecutionMode.entries.forEach { m ->
                            FilterChip(
                                selected = mode == m,
                                onClick = { viewModel.setRuntimeMode(m) },
                                label = { Text(m.label, maxLines = 1) },
                                modifier = Modifier.testTag("runtime_mode_${m.id}")
                            )
                        }
                        Spacer(modifier = Modifier.width(4.dp))
                        AssistChip(
                            onClick = { showOptions = !showOptions },
                            label = { Text(if (showOptions) "Hide I/O" else "stdin / API") },
                            leadingIcon = {
                                Icon(
                                    Icons.Rounded.Settings,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                            },
                            modifier = Modifier.testTag("runtime_options_toggle")
                        )
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = language.onDeviceNote,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            // Collapsible stdin & Cloud Sandbox Endpoint Settings
            item(key = "options_card") {
                AnimatedVisibility(visible = showOptions) {
                    ForgeCard(modifier = Modifier.widthIn(max = 780.dp)) {
                        Text("Standard Input (stdin)", style = MaterialTheme.typography.titleSmall)
                        Spacer(modifier = Modifier.height(6.dp))
                        OutlinedTextField(
                            value = stdin,
                            onValueChange = { viewModel.updateRuntimeStdin(it) },
                            placeholder = { Text("Optional input lines passed to program…") },
                            minLines = 2,
                            maxLines = 4,
                            textStyle = MaterialTheme.typography.labelMedium.copy(fontFamily = CodeFontFamily),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("runtime_stdin_input")
                        )
                        Spacer(modifier = Modifier.height(12.dp))
                        Text("Cloud Compiler Sandbox", style = MaterialTheme.typography.titleSmall)
                        Text(
                            text = "Default uses Wandbox public free API (GCC/Go/Rust/CPython/Node/Lua). Override with your own self-hosted Piston or Wandbox URL below.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        OutlinedTextField(
                            value = sandboxUrlDraft,
                            onValueChange = { sandboxUrlDraft = it },
                            label = { Text("Custom Sandbox URL (blank = Wandbox)") },
                            placeholder = { Text("https://wandbox.org") },
                            singleLine = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("runtime_sandbox_url_input")
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        OutlinedTextField(
                            value = sandboxKeyDraft,
                            onValueChange = { sandboxKeyDraft = it },
                            label = { Text("Optional API Key (AES-256 local only)") },
                            visualTransformation = PasswordVisualTransformation(),
                            singleLine = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("runtime_sandbox_key_input")
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Button(
                                onClick = {
                                    viewModel.saveSandboxConfig(sandboxUrlDraft, sandboxKeyDraft)
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("runtime_save_sandbox_button")
                            ) {
                                Text("Save Sandbox")
                            }
                            OutlinedButton(
                                onClick = {
                                    sandboxUrlDraft = ""
                                    sandboxKeyDraft = ""
                                    viewModel.saveSandboxConfig("", "")
                                },
                                modifier = Modifier.height(48.dp)
                            ) {
                                Text("Reset")
                            }
                        }
                    }
                }
            }

            // Code Editor Card
            item(key = "editor") {
                ForgeCard(modifier = Modifier.widthIn(max = 780.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "main.${language.extension}",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Text(
                            text = "${code.count { it == '\n' } + 1} lines · ${language.label}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        RUNTIME_SYMBOLS.forEach { sym ->
                            AssistChip(
                                onClick = {
                                    val t = editorValue.text
                                    val start = editorValue.selection.start.coerceIn(0, t.length)
                                    val end = editorValue.selection.end.coerceIn(start, t.length)
                                    val updated = t.substring(0, start) + sym + t.substring(end)
                                    if (updated.length <= 100_000) {
                                        editorValue = TextFieldValue(updated, TextRange(start + sym.length))
                                        viewModel.updateRuntimeCode(updated)
                                    } else {
                                        viewModel.showToast("Source exceeds the 100,000 character editor limit.")
                                    }
                                },
                                label = { Text(sym, fontFamily = CodeFontFamily) }
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    OutlinedTextField(
                        value = editorValue,
                        onValueChange = { next ->
                            if (next.text.length <= 100_000) {
                                editorValue = next
                                if (next.text != code) viewModel.updateRuntimeCode(next.text)
                            } else {
                                viewModel.showToast("Source exceeds the 100,000 character editor limit.")
                            }
                        },
                        textStyle = MaterialTheme.typography.labelMedium.copy(fontFamily = CodeFontFamily),
                        visualTransformation = syntaxTransformation,
                        minLines = 11,
                        maxLines = 22,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("runtime_code_editor")
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = { viewModel.runRuntimeCode() },
                            enabled = runState !is RuntimeRunState.Running,
                            modifier = Modifier
                                .weight(1.4f)
                                .height(48.dp)
                                .testTag("runtime_run_button")
                        ) {
                            Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(if (runState is RuntimeRunState.Running) "Running…" else "Run")
                        }
                        OutlinedButton(
                            onClick = {
                                viewModel.updateRuntimeCode(RuntimeTemplates.starterCode(language))
                                viewModel.showToast("Loaded ${language.shortLabel} starter template")
                            },
                            modifier = Modifier.height(48.dp)
                        ) {
                            Icon(Icons.Rounded.Refresh, contentDescription = "Reset template", modifier = Modifier.size(18.dp))
                        }
                        OutlinedButton(
                            onClick = { viewModel.saveRuntimeSnippet() },
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("runtime_save_snippet_button")
                        ) {
                            Icon(Icons.Rounded.Save, contentDescription = "Save snippet", modifier = Modifier.size(18.dp))
                        }
                        OutlinedButton(
                            onClick = { viewModel.openRuntimeInCodex() },
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("runtime_open_codex_button")
                        ) {
                            Icon(Icons.Rounded.Code, contentDescription = "Open in Codex", modifier = Modifier.size(18.dp))
                        }
                    }
                }
            }

            // Console Output Card
            if (runState !is RuntimeRunState.Idle) {
                item(key = "console_output") {
                    RuntimeConsoleCard(
                        state = runState,
                        onCopy = { text ->
                            copyText(context, "Forge Runtime Output", text)
                            viewModel.showToast("Output copied")
                        },
                        onExport = { text ->
                            if (viewModel.canUseSafBundle()) {
                                lastOutputText = text
                                exportOutputLauncher.launch("runtime-output-${language.id}.txt")
                            }
                        },
                        onAiFix = { errorText ->
                            viewModel.fixRuntimeCodeWithAi(errorText)
                        },
                        modifier = Modifier.widthIn(max = 780.dp)
                    )
                }
            }
        }
    }
}

@Composable
fun RuntimeConsoleCard(
    state: RuntimeRunState,
    onCopy: (String) -> Unit,
    onExport: (String) -> Unit,
    modifier: Modifier = Modifier,
    onAiFix: ((String) -> Unit)? = null,
    onDismiss: (() -> Unit)? = null
) {
    when (state) {
        is RuntimeRunState.Idle -> Unit
        is RuntimeRunState.Running -> {
            ForgeCard(modifier = modifier) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                    Text(
                        text = "Executing ${state.language.label}…",
                        style = MaterialTheme.typography.bodyMedium
                    )
                }
            }
        }
        is RuntimeRunState.Done -> {
            val result: ExecutionResult = state.result
            val combined = buildString {
                if (result.compilerOutput.isNotBlank()) append("[Compiler]\n${result.compilerOutput.trim()}\n\n")
                if (result.stdout.isNotBlank()) append(result.stdout.trim())
                if (result.stderr.isNotBlank()) {
                    if (isNotEmpty()) append("\n\n")
                    append("[stderr]\n${result.stderr.trim()}")
                }
                if (isEmpty()) append("(no output)")
            }
            val accent = if (result.ok) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.error
            ForgeCard(
                modifier = modifier,
                borderColor = accent.copy(alpha = 0.65f)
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
                            imageVector = if (result.ok) Icons.Rounded.CheckCircle else Icons.Rounded.ErrorOutline,
                            contentDescription = if (result.ok) "Execution succeeded" else "Execution failed",
                            tint = accent,
                            modifier = Modifier.size(20.dp)
                        )
                        Column {
                            Text(
                                text = "Console · exit ${result.exitCode} · ${result.elapsedMs}ms",
                                style = MaterialTheme.typography.titleSmall,
                                color = accent,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "${result.modeUsed} · ${result.compilerName}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                    StatusPill(
                        icon = Icons.Rounded.Terminal,
                        label = result.language.shortLabel,
                        tint = accent
                    )
                }

                Spacer(modifier = Modifier.height(8.dp))
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = combined,
                        style = MaterialTheme.typography.labelMedium.copy(fontFamily = CodeFontFamily),
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.padding(12.dp)
                    )
                }

                Spacer(modifier = Modifier.height(8.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = { onCopy(combined) },
                        modifier = Modifier.height(48.dp)
                    ) {
                        Icon(Icons.Rounded.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Copy")
                    }
                    OutlinedButton(
                        onClick = { onExport(combined) },
                        modifier = Modifier.height(48.dp)
                    ) {
                        Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Export .txt")
                    }
                    if (!result.ok && onAiFix != null) {
                        Button(
                            onClick = {
                                val err = (result.compilerOutput + "\n" + result.stderr).trim()
                                    .ifBlank { "Exit code ${result.exitCode}" }
                                onAiFix(err)
                            },
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("runtime_ai_fix_button")
                        ) {
                            Icon(Icons.Rounded.AutoFixHigh, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("AI Fix")
                        }
                    }
                    if (onDismiss != null) {
                        OutlinedButton(
                            onClick = onDismiss,
                            modifier = Modifier.height(48.dp)
                        ) {
                            Text("Close")
                        }
                    }
                }
            }
        }
    }
}

private fun resolveDisplayName(context: Context, uri: Uri): String =
    com.example.data.io.WorkspaceBundleIo.resolveDisplayName(context, uri, fallback = "file.txt")

private fun copyText(context: Context, label: String, text: String) {
    com.example.ui.components.copyTextToClipboard(context, label, text)
}
