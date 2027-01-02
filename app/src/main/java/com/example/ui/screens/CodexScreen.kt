package com.example.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.material.icons.automirrored.rounded.InsertDriveFile
import androidx.compose.material.icons.rounded.AccountTree
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.AutoFixHigh
import androidx.compose.material.icons.rounded.BugReport
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Psychology
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.Terminal
import androidx.compose.material.icons.rounded.UploadFile
import androidx.compose.material.icons.rounded.Web
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.platform.LocalContext
import com.example.data.CachedProjectEntity
import com.example.data.ProjectKind
import com.example.data.io.WorkspaceBundleIo
import com.example.data.runtime.JsWasmSandboxRunner
import com.example.data.runtime.RuntimeLanguage
import kotlinx.coroutines.launch
import com.example.ui.ForgeViewModel
import com.example.ui.GenState
import com.example.ui.RuntimeRunState
import com.example.ui.SubScreen
import com.example.ui.isBusy
import com.example.ui.components.CodeSyntaxTransformation
import com.example.ui.components.ForgeCard
import com.example.ui.components.GenOutputPanel
import com.example.ui.components.SyntaxColors
import com.example.ui.components.detectCodeLanguage
import com.example.ui.theme.CodeFontFamily

private val QUICK_SYMBOLS = listOf("<", ">", "{", "}", "(", ")", ";", "=", "/", "\"", "'")

@Composable
fun CodexScreen(
    viewModel: ForgeViewModel,
    contentPadding: PaddingValues
) {
    val title by viewModel.codexTitle.collectAsStateWithLifecycle()
    val code by viewModel.codexCode.collectAsStateWithLifecycle()
    val aiState by viewModel.codexAiState.collectAsStateWithLifecycle()
    val projects by viewModel.projects.collectAsStateWithLifecycle()
    val visualTier by viewModel.visualTier.collectAsStateWithLifecycle()
    val codexRunState by viewModel.codexRunState.collectAsStateWithLifecycle()
    val sandboxHistory by viewModel.codexSandboxHistory.collectAsStateWithLifecycle()

    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var showTree by remember { mutableStateOf(false) }
    var showSandbox by remember { mutableStateOf(false) }
    var showStdin by remember { mutableStateOf(false) }
    var probeExpr by remember { mutableStateOf("") }
    var stdinText by remember { mutableStateOf("") }
    var highlightEnabled by remember { mutableStateOf(true) }
    var aiPrompt by remember { mutableStateOf("") }
    var expandedFolders by remember { mutableStateOf(setOf("web", "games", "code", "github")) }

    val uploadFileLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                WorkspaceBundleIo.readTextFromUri(context, uri)
                    .onSuccess { (name, content) -> viewModel.importFileIntoCodex(name, content) }
                    .onFailure { viewModel.showToast(it.localizedMessage ?: "Unable to read file") }
            }
        }
    }

    val downloadFileLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("text/plain")
    ) { uri ->
        if (uri != null) {
            scope.launch {
                WorkspaceBundleIo.writeTextToUri(context, uri, code)
                    .onSuccess { viewModel.showToast("Exported '$title'") }
                    .onFailure { viewModel.showToast("Failed to export file") }
            }
        }
    }

    var consoleExportText by remember { mutableStateOf("") }
    val exportConsoleLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("text/plain")
    ) { uri ->
        if (uri != null && consoleExportText.isNotBlank()) {
            scope.launch {
                WorkspaceBundleIo.writeTextToUri(context, uri, consoleExportText)
                    .onSuccess { viewModel.showToast("Exported console output") }
                    .onFailure { viewModel.showToast("Failed to export console output") }
            }
        }
    }

    // Keep cursor-aware TextFieldValue synchronized with ViewModel code updates (AI/load/new file)
    var editorValue by remember { mutableStateOf(TextFieldValue(code)) }
    LaunchedEffect(code) {
        if (editorValue.text != code) {
            val safeCursor = editorValue.selection.end.coerceIn(0, code.length)
            editorValue = TextFieldValue(code, TextRange(safeCursor))
        }
    }

    val detectedLang = remember(title, code) {
        detectCodeLanguage(title, code)
    }
    val lineCount = remember(code) {
        code.count { it == '\n' } + 1
    }
    val colorScheme = MaterialTheme.colorScheme
    val isCodeTooLarge = code.length > CodeSyntaxTransformation.MAX_HIGHLIGHT_CHARS
    val syntaxTransformation = remember(highlightEnabled, detectedLang, colorScheme, isCodeTooLarge) {
        if (!highlightEnabled || isCodeTooLarge) {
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
                language = detectedLang
            )
        }
    }

    val groupedTree = remember(projects) {
        val map = linkedMapOf<String, MutableList<CachedProjectEntity>>()
        projects.forEach { p ->
            val folder = when {
                p.tagsCsv.contains("github", ignoreCase = true) -> "github"
                p.kind == ProjectKind.GAME.name -> "games"
                p.kind == ProjectKind.WEB_APP.name -> "web"
                p.kind == ProjectKind.CODE.name || RuntimeLanguage.fromFileName(p.title) != null -> "code"
                p.kind == ProjectKind.IMAGE.name ||
                    p.kind == ProjectKind.AUDIO.name ||
                    p.kind == ProjectKind.VIDEO_STORYBOARD.name ||
                    p.kind == ProjectKind.MUSIC_SCORE.name -> "media"
                else -> "deploy"
            }
            map.getOrPut(folder) { mutableListOf() }.add(p)
        }
        map
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentPadding = PaddingValues(
            start = 16.dp,
            end = 16.dp,
            top = contentPadding.calculateTopPadding() + 8.dp,
            bottom = contentPadding.calculateBottomPadding() + 24.dp
        ),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // Compact Top Toolbar
        item(key = "toolbar") {
            ForgeCard(modifier = Modifier.widthIn(max = 820.dp)) {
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
                            imageVector = Icons.Rounded.Code,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary
                        )
                        Column {
                            Text(
                                text = "Codex Editor",
                                style = MaterialTheme.typography.titleMedium,
                                maxLines = 1
                            )
                            Text(
                                text = "${detectedLang.uppercase()} · $lineCount lines · ${visualTier.label}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(
                            onClick = { showTree = !showTree },
                            modifier = Modifier.testTag("codex_tree_toggle")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.AccountTree,
                                contentDescription = "Toggle file tree",
                                tint = if (showTree) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        IconButton(
                            onClick = { viewModel.createNewCodexFile() },
                            modifier = Modifier.testTag("codex_new_button")
                        ) {
                            Icon(Icons.Rounded.Add, contentDescription = "New file")
                        }
                        IconButton(
                            onClick = { viewModel.saveCodexProject() },
                            modifier = Modifier.testTag("codex_save_button")
                        ) {
                            Icon(Icons.Rounded.Save, contentDescription = "Save file", tint = MaterialTheme.colorScheme.primary)
                        }
                        IconButton(
                            onClick = { viewModel.runCodexFile() },
                            modifier = Modifier.testTag("codex_run_button")
                        ) {
                            Icon(Icons.Rounded.PlayArrow, contentDescription = "Run code or live preview", tint = MaterialTheme.colorScheme.tertiary)
                        }
                    }
                }

                Spacer(modifier = Modifier.height(6.dp))
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilterChip(
                        selected = highlightEnabled,
                        onClick = { highlightEnabled = !highlightEnabled },
                        label = { Text(if (highlightEnabled) "Syntax: ON" else "Syntax: OFF") }
                    )
                    AssistChip(
                        onClick = { uploadFileLauncher.launch(arrayOf("text/*", "application/json", "application/javascript")) },
                        label = { Text("Upload") },
                        leadingIcon = { Icon(Icons.Rounded.UploadFile, contentDescription = null, modifier = Modifier.size(16.dp)) }
                    )
                    AssistChip(
                        onClick = { downloadFileLauncher.launch(title.ifBlank { "forge-code.html" }) },
                        label = { Text("Download") },
                        leadingIcon = { Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(16.dp)) }
                    )
                    AssistChip(
                        onClick = { viewModel.openSubScreen(SubScreen.SKILLS) },
                        label = { Text("Skills") },
                        leadingIcon = { Icon(Icons.Rounded.AutoFixHigh, contentDescription = null, modifier = Modifier.size(16.dp)) }
                    )
                    AssistChip(
                        onClick = { viewModel.openSubScreen(SubScreen.BRAIN) },
                        label = { Text("Brain") },
                        leadingIcon = { Icon(Icons.Rounded.Psychology, contentDescription = null, modifier = Modifier.size(16.dp)) }
                    )
                    FilterChip(
                        selected = showSandbox,
                        onClick = { showSandbox = !showSandbox },
                        label = { Text("JS Sandbox") },
                        leadingIcon = { Icon(Icons.Rounded.BugReport, contentDescription = null, modifier = Modifier.size(16.dp)) },
                        modifier = Modifier.testTag("codex_js_sandbox_toggle")
                    )
                    AssistChip(
                        onClick = { viewModel.openSubScreen(SubScreen.RUNTIME) },
                        label = { Text("Run Lab") },
                        leadingIcon = { Icon(Icons.Rounded.Terminal, contentDescription = null, modifier = Modifier.size(16.dp)) },
                        modifier = Modifier.testTag("codex_open_runtime_chip")
                    )
                    AssistChip(
                        onClick = { viewModel.openSubScreen(SubScreen.PLUGINS_GITHUB) },
                        label = { Text("GitHub") },
                        leadingIcon = { Icon(Icons.Rounded.Web, contentDescription = null, modifier = Modifier.size(16.dp)) }
                    )
                    AssistChip(
                        onClick = { viewModel.openSubScreen(SubScreen.PROVIDERS) },
                        label = { Text("Providers") },
                        leadingIcon = { Icon(Icons.Rounded.Key, contentDescription = null, modifier = Modifier.size(16.dp)) },
                        modifier = Modifier.testTag("codex_open_providers_chip")
                    )
                }
            }
        }

        // Collapsible Offline JS/Node.js Sandbox Debugger
        item(key = "js_sandbox_panel") {
            val isRunning = codexRunState is RuntimeRunState.Running
            val isHtmlFile = detectedLang == "html"
            AnimatedVisibility(visible = showSandbox) {
                ForgeCard(modifier = Modifier.widthIn(max = 820.dp)) {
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
                                imageVector = Icons.Rounded.BugReport,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.tertiary
                            )
                            Column {
                                Text(
                                    text = "JS / Node Sandbox",
                                    style = MaterialTheme.typography.titleSmall,
                                    maxLines = 1
                                )
                                Text(
                                    text = "V8 offline · 5s cap · Bounded logs",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        if (isHtmlFile) {
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = MaterialTheme.colorScheme.secondaryContainer
                            ) {
                                Text(
                                    text = "HTML <script>",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(8.dp))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        JsWasmSandboxRunner.DEBUG_TEMPLATES.forEach { tpl ->
                            AssistChip(
                                onClick = {
                                    probeExpr = viewModel.loadJsDebugTemplate(tpl.id)
                                },
                                label = { Text(tpl.label) },
                                leadingIcon = {
                                    Icon(
                                        imageVector = Icons.Rounded.Code,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp)
                                    )
                                },
                                modifier = Modifier.testTag("codex_sandbox_tpl_${tpl.id}")
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(8.dp))
                    OutlinedTextField(
                        value = probeExpr,
                        onValueChange = {
                            if (it.length <= 4_000) probeExpr = it
                            else viewModel.showToast("JavaScript probe exceeds the 4,000 character limit.")
                        },
                        label = { Text("Quick expression / probe (optional)") },
                        placeholder = { Text("e.g. module.exports.sum([10, 20])") },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("codex_sandbox_expr_input")
                    )

                    AnimatedVisibility(visible = showStdin) {
                        Column {
                            Spacer(modifier = Modifier.height(8.dp))
                            OutlinedTextField(
                                value = stdinText,
                                onValueChange = {
                                    if (it.length <= 16_000) stdinText = it
                                    else viewModel.showToast("Standard input exceeds the 16,000 character limit.")
                                },
                                label = { Text("process.stdin.read() input") },
                                placeholder = { Text("Optional stdin text") },
                                minLines = 1,
                                maxLines = 3,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("codex_sandbox_stdin_input")
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Button(
                            onClick = { viewModel.runCodexJsSandbox(stdinText, probeExpr) },
                            enabled = !isRunning,
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("codex_sandbox_run_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.PlayArrow,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(if (isRunning) "Running…" else "Run Sandbox")
                        }
                        if (isRunning) {
                            OutlinedButton(
                                onClick = { viewModel.cancelCodexRun() },
                                modifier = Modifier
                                    .height(48.dp)
                                    .testTag("codex_sandbox_cancel_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Stop,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Cancel")
                            }
                        }
                        OutlinedButton(
                            onClick = { showStdin = !showStdin },
                            modifier = Modifier.height(48.dp)
                        ) {
                            Text(if (showStdin) "Hide stdin" else "stdin")
                        }
                        OutlinedButton(
                            onClick = {
                                probeExpr = ""
                                stdinText = ""
                                viewModel.clearCodexSandboxHistory()
                                viewModel.dismissCodexRunOutput()
                            },
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("codex_sandbox_clear_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.DeleteSweep,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Clear")
                        }
                    }

                    if (sandboxHistory.isNotEmpty()) {
                        Spacer(modifier = Modifier.height(8.dp))
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            sandboxHistory.forEach { run ->
                                val bg = if (run.ok) {
                                    MaterialTheme.colorScheme.primaryContainer
                                } else {
                                    MaterialTheme.colorScheme.errorContainer
                                }
                                val fg = if (run.ok) {
                                    MaterialTheme.colorScheme.onPrimaryContainer
                                } else {
                                    MaterialTheme.colorScheme.onErrorContainer
                                }
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = bg
                                ) {
                                    Text(
                                        text = "#${run.id} ${run.label} · ${if (run.ok) "ok" else "err(${run.exitCode})"} ${run.elapsedMs}ms",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = fg,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                    )
                                }
                            }
                        }
                    }
                    val completedRun = codexRunState
                    if (completedRun is RuntimeRunState.Done) {
                        val result = completedRun.result
                        val output = result.stdout
                            .ifBlank { result.stderr.ifBlank { result.compilerOutput } }
                            .take(12_000)
                        Spacer(modifier = Modifier.height(8.dp))
                        Surface(
                            modifier = Modifier.fillMaxWidth().testTag("codex_sandbox_output"),
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant
                        ) {
                            Column(modifier = Modifier.padding(12.dp)) {
                                Text(
                                    text = "Execution · ${if (result.ok) "Success" else "Failed"} · exit ${result.exitCode} · ${result.elapsedMs}ms",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = if (result.ok) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error
                                )
                                Spacer(modifier = Modifier.height(6.dp))
                                Text(
                                    text = output.ifBlank { "No output." },
                                    modifier = Modifier.testTag("codex_sandbox_output_text"),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 180,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }
        }

        // Collapsible File Tree View
        item(key = "file_tree") {
            AnimatedVisibility(visible = showTree) {
                ForgeCard(modifier = Modifier.widthIn(max = 820.dp)) {
                    Text(
                        text = "Workspace File Tree (${projects.size} files)",
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    if (groupedTree.isEmpty()) {
                        Text(
                            text = "No saved files yet. Generate or save a file to populate the tree.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        groupedTree.forEach { (folder, files) ->
                            val isOpen = folder in expandedFolders
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(48.dp)
                                    .clickable {
                                        expandedFolders = if (isOpen) expandedFolders - folder else expandedFolders + folder
                                    }
                                    .padding(horizontal = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = if (isOpen) Icons.Rounded.FolderOpen else Icons.Rounded.Folder,
                                    contentDescription = folder,
                                    tint = MaterialTheme.colorScheme.secondary,
                                    modifier = Modifier.size(20.dp)
                                )
                                Text(
                                    text = "$folder/ (${files.size})",
                                    style = MaterialTheme.typography.labelLarge
                                )
                            }
                            if (isOpen) {
                                files.forEach { file ->
                                    val selected = file.title == title
                                    Surface(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(start = 24.dp, bottom = 4.dp)
                                            .height(48.dp)
                                            .clickable {
                                                viewModel.loadProjectIntoCodex(file)
                                                showTree = false
                                            }
                                            .testTag("codex_project_file_${file.title}"),
                                        shape = RoundedCornerShape(10.dp),
                                        color = if (selected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.6f)
                                        else MaterialTheme.colorScheme.surface,
                                        border = if (selected) BorderStroke(1.dp, MaterialTheme.colorScheme.primary) else null
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 10.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.AutoMirrored.Rounded.InsertDriveFile,
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.primary,
                                                modifier = Modifier.size(16.dp)
                                            )
                                            Text(
                                                text = file.title,
                                                style = MaterialTheme.typography.bodySmall,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                                modifier = Modifier.weight(1f)
                                            )
                                            Text(
                                                text = file.language.uppercase(),
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // Direct AI Code Generation Prompt Bar
        item(key = "ai_prompt_bar") {
            ForgeCard(modifier = Modifier.widthIn(max = 820.dp)) {
                Text("Direct AI Code Generator", style = MaterialTheme.typography.titleSmall)
                Spacer(modifier = Modifier.height(6.dp))
                OutlinedTextField(
                    value = aiPrompt,
                    onValueChange = { aiPrompt = it },
                    placeholder = { Text("e.g. Add touch controls + score HUD, or build a calculator app") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("codex_ai_prompt_input")
                )
                Spacer(modifier = Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = {
                            viewModel.generateCodeFromPrompt(aiPrompt)
                            aiPrompt = ""
                        },
                        enabled = !aiState.isBusy && aiPrompt.isNotBlank(),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("codex_generate_button")
                    ) {
                        Icon(Icons.Rounded.AutoAwesome, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Generate Code")
                    }
                    OutlinedButton(
                        onClick = { viewModel.transformCodexWithAi("QENGINE") },
                        enabled = !aiState.isBusy,
                        modifier = Modifier.height(48.dp)
                    ) {
                        Icon(Icons.Rounded.Speed, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("QEngine Opt")
                    }
                }
            }
        }

        // Syntax-Highlighted Code Editor
        item(key = "editor_card") {
            ForgeCard(modifier = Modifier.widthIn(max = 820.dp)) {
                OutlinedTextField(
                    value = title,
                    onValueChange = { viewModel.updateCodexDraft(it, code) },
                    label = { Text("File name") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("codex_filename_input")
                )
                Spacer(modifier = Modifier.height(8.dp))
                // Mobile quick-symbol insertion bar
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    QUICK_SYMBOLS.forEach { sym ->
                        AssistChip(
                            onClick = {
                                val t = editorValue.text
                                val start = editorValue.selection.start.coerceIn(0, t.length)
                                val end = editorValue.selection.end.coerceIn(start, t.length)
                                val updated = t.substring(0, start) + sym + t.substring(end)
                                if (updated.length <= 100_000) {
                                    editorValue = TextFieldValue(updated, TextRange(start + sym.length))
                                    viewModel.updateCodexDraft(title, updated)
                                } else {
                                    viewModel.showToast("Source exceeds the 100,000 character editor limit.")
                                }
                            },
                            label = {
                                Text(
                                    text = sym,
                                    fontFamily = CodeFontFamily,
                                    style = MaterialTheme.typography.labelLarge
                                )
                            }
                        )
                    }
                }
                Spacer(modifier = Modifier.height(8.dp))
                OutlinedTextField(
                    value = editorValue,
                    onValueChange = { next ->
                        if (next.text.length <= 100_000) {
                            editorValue = next
                            if (next.text != code) {
                                viewModel.updateCodexDraft(title, next.text)
                            }
                        } else {
                            viewModel.showToast("Source exceeds the 100,000 character editor limit.")
                        }
                    },
                    textStyle = MaterialTheme.typography.labelMedium.copy(fontFamily = CodeFontFamily),
                    visualTransformation = syntaxTransformation,
                    minLines = 14,
                    maxLines = 26,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("codex_editor_input")
                )
                Spacer(modifier = Modifier.height(10.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = { viewModel.transformCodexWithAi("REFACTOR") },
                        enabled = !aiState.isBusy,
                        modifier = Modifier.height(48.dp)
                    ) { Text("Refactor") }
                    OutlinedButton(
                        onClick = { viewModel.transformCodexWithAi("FIX") },
                        enabled = !aiState.isBusy,
                        modifier = Modifier.height(48.dp)
                    ) { Text("Review & Fix") }
                    OutlinedButton(
                        onClick = { viewModel.transformCodexWithAi("EXPLAIN") },
                        enabled = !aiState.isBusy,
                        modifier = Modifier.height(48.dp)
                    ) { Text("Explain") }
                }
            }
        }

        if (codexRunState !is RuntimeRunState.Idle && !(showSandbox && codexRunState is RuntimeRunState.Done)) {
            item(key = "codex_run_output") {
                RuntimeConsoleCard(
                    state = codexRunState,
                    onCopy = { text ->
                        com.example.ui.components.copyTextToClipboard(context, "Codex Output", text)
                        viewModel.showToast("Output copied")
                    },
                    onExport = { text ->
                        consoleExportText = text
                        exportConsoleLauncher.launch("codex-output.txt")
                    },
                    onAiFix = { err ->
                        viewModel.loadCodeIntoRuntime(title, code)
                        viewModel.fixRuntimeCodeWithAi(err)
                    },
                    onDismiss = { viewModel.dismissCodexRunOutput() },
                    modifier = Modifier.widthIn(max = 820.dp)
                )
            }
        }

        if (aiState !is GenState.Idle) {
            item(key = "codex_ai_output") {
                GenOutputPanel(
                    state = aiState,
                    title = "Codex Assistant",
                    useMonospace = false,
                    modifier = Modifier.widthIn(max = 820.dp)
                )
            }
        }
    }
}
