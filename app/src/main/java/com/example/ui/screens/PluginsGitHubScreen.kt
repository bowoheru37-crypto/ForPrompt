package com.example.ui.screens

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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.InsertDriveFile
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Extension
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.ClonedFileEntry
import com.example.data.ClonedRepoSummary
import com.example.data.ConnectorKind
import com.example.data.EcosystemCatalog
import com.example.data.GitHubRepoInfo
import com.example.data.runtime.RuntimeLanguage
import com.example.ui.CloneState
import com.example.ui.ForgeViewModel
import com.example.ui.RepoState
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.ForgeCard
import com.example.ui.components.SubScreenTopBar
import com.example.ui.theme.CodeFontFamily

private val QUICK_REPOS = listOf(
    "gabrielecirulli/2048",
    "mdn/beginner-html-site-styled",
    "h5bp/html5-boilerplate",
    "godotengine/godot-demo-projects"
)

@Composable
fun PluginsGitHubScreen(
    viewModel: ForgeViewModel,
    contentPadding: PaddingValues,
    onBack: () -> Unit
) {
    val repoState by viewModel.repoState.collectAsStateWithLifecycle()
    val cloneState by viewModel.cloneState.collectAsStateWithLifecycle()
    val clonedRepos by viewModel.clonedRepos.collectAsStateWithLifecycle()
    val activeRepo by viewModel.activeClonedRepo.collectAsStateWithLifecycle()
    val clonedFiles by viewModel.clonedFiles.collectAsStateWithLifecycle()
    val previewedFile by viewModel.previewedRepoFile.collectAsStateWithLifecycle()
    val connectors by viewModel.connectors.collectAsStateWithLifecycle()

    var selectedTab by remember { mutableIntStateOf(0) } // 0=Installer, 1=Cloned Files, 2=Plugins
    var repoInput by remember { mutableStateOf("") }
    var fileSearch by remember { mutableStateOf("") }
    var pluginName by remember { mutableStateOf("") }
    var pluginUrl by remember { mutableStateOf("") }

    val plugins = remember(connectors) {
        connectors.filter { it.kind == ConnectorKind.PLUGIN.name || it.kind == ConnectorKind.GITHUB_REPO.name }
    }

    val filteredFiles by remember(clonedFiles, fileSearch) {
        derivedStateOf {
            val q = fileSearch.trim().lowercase()
            if (q.isEmpty()) clonedFiles else clonedFiles.filter {
                it.relativePath.lowercase().contains(q)
            }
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
            title = "GitHub Installer",
            subtitle = "${clonedRepos.size} cloned · ${plugins.size} connectors",
            onBack = onBack
        )

        PrimaryTabRow(selectedTabIndex = selectedTab, containerColor = MaterialTheme.colorScheme.surface) {
            Tab(
                selected = selectedTab == 0,
                onClick = { selectedTab = 0 },
                text = { Text("Installer", maxLines = 1) },
                modifier = Modifier.testTag("gh_tab_installer")
            )
            Tab(
                selected = selectedTab == 1,
                onClick = { selectedTab = 1 },
                text = { Text("Cloned (${clonedRepos.size})", maxLines = 1) },
                modifier = Modifier.testTag("gh_tab_cloned")
            )
            Tab(
                selected = selectedTab == 2,
                onClick = { selectedTab = 2 },
                text = { Text("Plugins", maxLines = 1) },
                modifier = Modifier.testTag("gh_tab_plugins")
            )
        }

        when (selectedTab) {
            0 -> InstallerTab(
                repoInput = repoInput,
                onInputChange = { repoInput = it },
                repoState = repoState,
                cloneState = cloneState,
                onInspect = { viewModel.fetchGitHubRepo(repoInput) },
                onClone = { url, branch ->
                    viewModel.cloneGitHubRepo(url, branch)
                },
                onInstallInfo = { info -> viewModel.installGitHubRepo(info) },
                onBrowseCloned = { selectedTab = 1 }
            )
            1 -> ClonedFilesTab(
                clonedRepos = clonedRepos,
                activeRepo = activeRepo,
                files = filteredFiles,
                fileSearch = fileSearch,
                onSearchChange = { fileSearch = it },
                onOpenRepo = { viewModel.openClonedRepo(it) },
                onBackToList = { viewModel.clearActiveClonedRepo() },
                onDeleteRepo = { viewModel.deleteClonedRepo(it) },
                onOpenFile = { viewModel.previewClonedFile(it) }
            )
            else -> PluginsTab(
                plugins = plugins,
                pluginName = pluginName,
                pluginUrl = pluginUrl,
                onNameChange = { pluginName = it },
                onUrlChange = { pluginUrl = it },
                onAdd = {
                    viewModel.addPlugin(pluginName, pluginUrl, "Custom workflow integration")
                    pluginName = ""
                    pluginUrl = ""
                },
                onToggle = { viewModel.toggleConnector(it) },
                onTrigger = { viewModel.triggerWebhook(it) },
                onOpenBuiltIn = { endpoint ->
                    if (endpoint == EcosystemCatalog.PLUGIN_GITHUB_CLONER) {
                        selectedTab = 0
                    } else {
                        viewModel.openPluginTarget(endpoint)
                    }
                },
                onDelete = { viewModel.deleteConnector(it) },
                onInstallCorePlugins = { viewModel.installFullEcosystemPack() },
                onEnableAllCorePlugins = { viewModel.enableAllCorePlugins() }
            )
        }
    }

    previewedFile?.let { (relPath, content) ->
        val isHtml = relPath.endsWith(".html", ignoreCase = true) || relPath.endsWith(".htm", ignoreCase = true)
        val runtimeLang = RuntimeLanguage.fromFileName(relPath, content)
        AlertDialog(
            onDismissRequest = { viewModel.dismissPreviewedRepoFile() },
            title = {
                Text(
                    text = relPath.substringAfterLast("/"),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            },
            text = {
                Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                    Text(
                        text = relPath,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = content.take(4000),
                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = CodeFontFamily),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = { viewModel.openClonedFileInCodex(relPath, content) },
                    modifier = Modifier.height(48.dp)
                ) {
                    Icon(Icons.Rounded.Code, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Open in Codex")
                }
            },
            dismissButton = {
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    if (isHtml || runtimeLang != null) {
                        TextButton(
                            onClick = {
                                viewModel.dismissPreviewedRepoFile()
                                if (isHtml) {
                                    viewModel.openPreview(relPath.substringAfterLast("/"), content)
                                } else {
                                    viewModel.loadCodeIntoRuntime(relPath, content)
                                }
                            },
                            modifier = Modifier.height(48.dp)
                        ) {
                            Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(if (isHtml) "Run" else "Run ${runtimeLang?.shortLabel}")
                        }
                    }
                    TextButton(
                        onClick = { viewModel.dismissPreviewedRepoFile() },
                        modifier = Modifier.height(48.dp)
                    ) { Text("Close") }
                }
            }
        )
    }
}

@Composable
private fun InstallerTab(
    repoInput: String,
    onInputChange: (String) -> Unit,
    repoState: RepoState,
    cloneState: CloneState,
    onInspect: () -> Unit,
    onClone: (String, String?) -> Unit,
    onInstallInfo: (GitHubRepoInfo) -> Unit,
    onBrowseCloned: () -> Unit
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        item(key = "url_card") {
            ForgeCard(modifier = Modifier.widthIn(max = 760.dp)) {
                Text("Clone GitHub Repository", style = MaterialTheme.typography.titleMedium)
                Text(
                    text = "Paste any public GitHub URL or owner/repo. Archives download safely to device storage (25 MB limit, Zip-Slip protected).",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(10.dp))
                OutlinedTextField(
                    value = repoInput,
                    onValueChange = onInputChange,
                    placeholder = { Text("https://github.com/owner/repo or owner/repo") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("github_repo_input")
                )
                Spacer(modifier = Modifier.height(8.dp))
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    QUICK_REPOS.forEach { sample ->
                        AssistChip(
                            onClick = { onInputChange(sample) },
                            label = { Text(sample.substringAfter("/")) }
                        )
                    }
                }
                Spacer(modifier = Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = onInspect,
                        enabled = repoState !is RepoState.Loading && repoInput.isNotBlank(),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("github_fetch_button")
                    ) {
                        Icon(Icons.Rounded.Search, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Inspect")
                    }
                    Button(
                        onClick = { onClone(repoInput, null) },
                        enabled = cloneState !is CloneState.Cloning && repoInput.isNotBlank(),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("github_clone_button")
                    ) {
                        Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Clone Repo")
                    }
                }
            }
        }

        // Live Clone Progress / Result Banner
        when (cloneState) {
            is CloneState.Idle -> Unit
            is CloneState.Cloning -> {
                item(key = "clone_progress") {
                    ForgeCard(modifier = Modifier.widthIn(max = 760.dp)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                            Text(cloneState.message, style = MaterialTheme.typography.bodySmall)
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                        LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                    }
                }
            }
            is CloneState.Success -> {
                val s = cloneState.summary
                item(key = "clone_done") {
                    ForgeCard(
                        modifier = Modifier.widthIn(max = 760.dp),
                        borderColor = MaterialTheme.colorScheme.tertiary.copy(alpha = 0.6f)
                    ) {
                        Text(
                            text = "Cloned ${s.fullName} · ${s.fileCount} files (${(s.totalBytes / 1024).coerceAtLeast(1)} KB)",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.tertiary
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Button(
                            onClick = onBrowseCloned,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("browse_cloned_files_button")
                        ) {
                            Icon(Icons.Rounded.FolderOpen, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Browse Downloaded Files")
                        }
                    }
                }
            }
            is CloneState.Error -> {
                item(key = "clone_err") {
                    ForgeCard(
                        modifier = Modifier.widthIn(max = 760.dp),
                        borderColor = MaterialTheme.colorScheme.error.copy(alpha = 0.6f)
                    ) {
                        Text(
                            text = cloneState.message,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error
                        )
                    }
                }
            }
        }

        // Repository Inspection Preview Card
        when (repoState) {
            is RepoState.Idle -> Unit
            is RepoState.Loading -> {
                item(key = "repo_loading") {
                    ForgeCard(modifier = Modifier.widthIn(max = 760.dp)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                            Text("Fetching repository metadata…", style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
            }
            is RepoState.Loaded -> {
                val info = repoState.info
                item(key = "repo_loaded") {
                    ForgeCard(modifier = Modifier.widthIn(max = 760.dp)) {
                        Text(info.fullName, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
                        Text(info.description, style = MaterialTheme.typography.bodySmall)
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "${info.language} · ★ ${info.stars} · Branch: ${info.defaultBranch} · ${info.files.size} entries",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.tertiary
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        if (info.files.isNotEmpty()) {
                            Text("Structure Preview", style = MaterialTheme.typography.labelLarge)
                            Spacer(modifier = Modifier.height(4.dp))
                            info.files.take(20).forEach { path ->
                                Text(
                                    text = if (path.endsWith("/")) "▸ $path" else "  · $path",
                                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = CodeFontFamily),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Spacer(modifier = Modifier.height(10.dp))
                        }
                        Button(
                            onClick = { onInstallInfo(info) },
                            enabled = cloneState !is CloneState.Cloning,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("github_install_button")
                        ) {
                            Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Clone & Install Locally")
                        }
                    }
                }
            }
            is RepoState.Error -> {
                item(key = "repo_err") {
                    ForgeCard(modifier = Modifier.widthIn(max = 760.dp), borderColor = MaterialTheme.colorScheme.error) {
                        Text(repoState.message, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        }
    }
}

@Composable
private fun ClonedFilesTab(
    clonedRepos: List<ClonedRepoSummary>,
    activeRepo: ClonedRepoSummary?,
    files: List<ClonedFileEntry>,
    fileSearch: String,
    onSearchChange: (String) -> Unit,
    onOpenRepo: (ClonedRepoSummary) -> Unit,
    onBackToList: () -> Unit,
    onDeleteRepo: (ClonedRepoSummary) -> Unit,
    onOpenFile: (ClonedFileEntry) -> Unit
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        if (activeRepo == null) {
            if (clonedRepos.isEmpty()) {
                item(key = "empty_cloned") {
                    EmptyStateCard(
                        icon = Icons.Rounded.Folder,
                        title = "No repositories cloned yet",
                        subtitle = "Switch to the Installer tab, enter a GitHub URL, and tap Clone Repo to download and inspect its files offline.",
                        modifier = Modifier.widthIn(max = 760.dp)
                    )
                }
            } else {
                items(clonedRepos, key = { it.id }) { repo ->
                    ForgeCard(
                        modifier = Modifier
                            .widthIn(max = 760.dp)
                            .clickable { onOpenRepo(repo) }
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.FolderOpen,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary
                                )
                                Column {
                                    Text(repo.fullName, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text(
                                        text = "${repo.fileCount} files · ${(repo.totalBytes / 1024).coerceAtLeast(1)} KB · ${repo.branch}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                            IconButton(onClick = { onDeleteRepo(repo) }) {
                                Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete clone")
                            }
                        }
                    }
                }
            }
        } else {
            item(key = "repo_header") {
                ForgeCard(modifier = Modifier.widthIn(max = 760.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(onClick = onBackToList) {
                            Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back to cloned repos")
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(activeRepo.fullName, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(
                                text = "${files.size} entries · Tap any text file to preview or edit in Codex",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    OutlinedTextField(
                        value = fileSearch,
                        onValueChange = onSearchChange,
                        placeholder = { Text("Filter downloaded files…") },
                        leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }

            items(files, key = { it.relativePath }) { entry ->
                Surface(
                    modifier = Modifier
                        .widthIn(max = 760.dp)
                        .fillMaxWidth()
                        .padding(start = (entry.depth.coerceAtMost(5) * 12).dp)
                        .height(48.dp)
                        .clickable { onOpenFile(entry) },
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.4f))
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = if (entry.isDirectory) Icons.Rounded.Folder else Icons.AutoMirrored.Rounded.InsertDriveFile,
                            contentDescription = null,
                            tint = if (entry.isDirectory) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = entry.name,
                            style = MaterialTheme.typography.bodySmall.copy(fontFamily = CodeFontFamily),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        if (!entry.isDirectory) {
                            Text(
                                text = if (entry.isBinary) "BIN" else "${(entry.sizeBytes / 1024.0).let { if (it < 1) "${entry.sizeBytes}B" else "%.1fKB".format(it) }}",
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

@Composable
private fun PluginsTab(
    plugins: List<com.example.data.CachedConnectorEntity>,
    pluginName: String,
    pluginUrl: String,
    onNameChange: (String) -> Unit,
    onUrlChange: (String) -> Unit,
    onAdd: () -> Unit,
    onToggle: (com.example.data.CachedConnectorEntity) -> Unit,
    onTrigger: (com.example.data.CachedConnectorEntity) -> Unit,
    onOpenBuiltIn: (String) -> Unit,
    onDelete: (com.example.data.CachedConnectorEntity) -> Unit,
    onInstallCorePlugins: () -> Unit,
    onEnableAllCorePlugins: () -> Unit
) {
    val hasDisabledCore = remember(plugins) {
        plugins.any { !it.enabled && EcosystemCatalog.isBuiltInEndpoint(it.endpointOrRepo) }
    }
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        item(key = "plugin_form") {
            ForgeCard(modifier = Modifier.widthIn(max = 760.dp)) {
                Text("Add Plugin / Webhook", style = MaterialTheme.typography.titleMedium)
                Spacer(modifier = Modifier.height(8.dp))
                OutlinedTextField(
                    value = pluginName,
                    onValueChange = onNameChange,
                    label = { Text("Plugin name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(modifier = Modifier.height(6.dp))
                OutlinedTextField(
                    value = pluginUrl,
                    onValueChange = onUrlChange,
                    label = { Text("Webhook URL (optional)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(modifier = Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = onAdd,
                        enabled = pluginName.isNotBlank(),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("plugins_add_connector_button")
                    ) {
                        Icon(Icons.Rounded.Extension, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Add Connector")
                    }
                    OutlinedButton(
                        onClick = onInstallCorePlugins,
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("plugins_install_core_button")
                    ) {
                        Text("Core Pack")
                    }
                }
                if (hasDisabledCore) {
                    Spacer(modifier = Modifier.height(8.dp))
                    OutlinedButton(
                        onClick = onEnableAllCorePlugins,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("plugins_enable_all_button")
                    ) {
                        Text("Re-enable All Core Plugins")
                    }
                }
            }
        }

        if (plugins.isEmpty()) {
            item(key = "empty_plugins") {
                EmptyStateCard(
                    icon = Icons.Rounded.Extension,
                    title = "No plugins installed",
                    subtitle = "Register a webhook connector above or clone a GitHub repository.",
                    modifier = Modifier.widthIn(max = 760.dp)
                )
            }
        } else {
            items(plugins, key = { it.id }) { item ->
                ForgeCard(modifier = Modifier.widthIn(max = 760.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(item.name, style = MaterialTheme.typography.titleSmall)
                            Text(
                                text = "${ConnectorKind.safeParse(item.kind).label} · ${item.endpointOrRepo}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Switch(checked = item.enabled, onCheckedChange = { onToggle(item) })
                        if (EcosystemCatalog.isBuiltInEndpoint(item.endpointOrRepo)) {
                            IconButton(onClick = { onOpenBuiltIn(item.endpointOrRepo) }) {
                                Icon(Icons.AutoMirrored.Rounded.OpenInNew, contentDescription = "Open ${item.name}")
                            }
                        } else if (item.endpointOrRepo.startsWith("http")) {
                            IconButton(onClick = { onTrigger(item) }) {
                                Icon(Icons.AutoMirrored.Rounded.Send, contentDescription = "Trigger webhook")
                            }
                        }
                        IconButton(onClick = { onDelete(item) }) {
                            Icon(Icons.Rounded.DeleteOutline, contentDescription = "Remove connector")
                        }
                    }
                    if (item.description.isNotBlank()) {
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = item.description,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }
}
