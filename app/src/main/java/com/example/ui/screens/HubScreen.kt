package com.example.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.rounded.AccountCircle
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CloudDone
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Extension
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.Psychology
import androidx.compose.material.icons.rounded.RocketLaunch
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material.icons.rounded.Terminal
import androidx.compose.material.icons.rounded.UploadFile
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.core.onGoogleSignInClicked
import com.example.core.signOutUser
import com.example.data.BrainCategory
import com.example.data.ConnectorKind
import com.example.data.DeployTarget
import com.example.data.deploy.DeployTemplates
import com.example.data.io.WorkspaceBundleIo
import com.example.ui.AppTab
import com.example.ui.ForgeViewModel
import com.example.ui.SubScreen
import com.example.ui.components.ForgeCard
import com.example.ui.components.StatusPill
import com.google.firebase.auth.FirebaseUser
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun HubScreen(
    viewModel: ForgeViewModel,
    contentPadding: PaddingValues,
    currentUser: FirebaseUser?
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }
    val user = currentUser

    val darkMode by viewModel.darkMode.collectAsStateWithLifecycle()
    val syncStatus by viewModel.syncStatus.collectAsStateWithLifecycle()
    val projects by viewModel.projects.collectAsStateWithLifecycle()
    val brainItems by viewModel.brainItems.collectAsStateWithLifecycle()
    val connectors by viewModel.connectors.collectAsStateWithLifecycle()
    val deployRecords by viewModel.deployRecords.collectAsStateWithLifecycle()
    val codexTitle by viewModel.codexTitle.collectAsStateWithLifecycle()
    val codexCode by viewModel.codexCode.collectAsStateWithLifecycle()
    val visualTier by viewModel.visualTier.collectAsStateWithLifecycle()
    var diagnosticsRunning by remember { mutableStateOf(false) }
    var diagnosticsMessage by remember { mutableStateOf("Run local device checks and export a report. CI-only suites are identified separately.") }

    val providerCount = connectors.count { it.kind == ConnectorKind.PROVIDER.name }
    val pluginCount = connectors.count { it.kind != ConnectorKind.PROVIDER.name }

    val exportZipLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/zip")
    ) { uri ->
        if (uri != null) {
            scope.launch(Dispatchers.IO) {
                val ok = runCatching {
                    val profileJson = viewModel.buildQEngineProfileJson()
                    context.contentResolver.openOutputStream(uri)?.use { out ->
                        DeployTemplates.writeProjectZip(out, codexTitle, codexCode, profileJson)
                    }
                }.isSuccess
                withContext(Dispatchers.Main) {
                    if (ok) {
                        viewModel.recordDeployConfig(DeployTarget.WEB_ZIP, codexTitle, status = "EXPORTED")
                    } else {
                        viewModel.showToast("Failed to write ZIP bundle")
                    }
                }
            }
        }
    }

    val exportBackupLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val json = viewModel.buildWorkspaceBackupJson()
                WorkspaceBundleIo.writeTextToUri(context, uri, json)
                    .onSuccess { viewModel.showToast("Exported workspace backup (keys excluded)") }
                    .onFailure { viewModel.showToast("Backup export failed") }
            }
        }
    }

    val importBackupLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                WorkspaceBundleIo.readTextFromUri(context, uri)
                    .onSuccess { (_, content) -> viewModel.importWorkspaceJson(content) }
                    .onFailure { viewModel.showToast(it.localizedMessage ?: "Failed to read backup file") }
            }
        }
    }

    val exportHtmlLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("text/html")
    ) { uri ->
        if (uri != null) {
            scope.launch(Dispatchers.IO) {
                val ok = runCatching {
                    context.contentResolver.openOutputStream(uri)?.use { out ->
                        out.write(codexCode.toByteArray(Charsets.UTF_8))
                    }
                }.isSuccess
                withContext(Dispatchers.Main) {
                    if (ok) {
                        viewModel.recordDeployConfig(DeployTarget.HTML_SINGLE, codexTitle, status = "EXPORTED")
                    } else {
                        viewModel.showToast("Failed to save HTML file")
                    }
                }
            }
        }
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .testTag("hub_content_list"),
        contentPadding = PaddingValues(
            start = 16.dp,
            end = 16.dp,
            top = contentPadding.calculateTopPadding() + 10.dp,
            bottom = contentPadding.calculateBottomPadding() + 24.dp
        ),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // Profile & Appearance Card
        item(key = "profile") {
            ForgeCard(modifier = Modifier.widthIn(max = 760.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(
                            Icons.Rounded.AccountCircle,
                            contentDescription = "Account",
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(44.dp)
                        )
                        Column {
                            Text(
                                text = user?.displayName ?: "Local Test Mode",
                                style = MaterialTheme.typography.titleMedium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = user?.email ?: "Sign-in paused · All local features active",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                    if (user != null) {
                        OutlinedButton(
                            onClick = { signOutUser(credentialManager, scope) },
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("sign_out_button")
                        ) {
                            Icon(Icons.AutoMirrored.Rounded.Logout, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Sign out")
                        }
                    } else {
                        Button(
                            onClick = {
                                onGoogleSignInClicked(
                                    context = context,
                                    credentialManager = credentialManager,
                                    onAuthSuccess = { viewModel.showToast("Connected Google Account — Cloud Sync live") },
                                    onAuthError = { msg -> viewModel.showToast(msg) },
                                    scope = scope,
                                    onAuthCancelled = { }
                                )
                            },
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("hub_sign_in_button")
                        ) {
                            Text("Sign in")
                        }
                    }
                }
                Spacer(modifier = Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            if (darkMode) Icons.Rounded.DarkMode else Icons.Rounded.LightMode,
                            contentDescription = "Theme",
                            tint = MaterialTheme.colorScheme.secondary
                        )
                        Text("Dark Mode (Obsidian Studio)", style = MaterialTheme.typography.bodyMedium)
                    }
                    Switch(
                        checked = darkMode,
                        onCheckedChange = { viewModel.toggleDarkMode() },
                        modifier = Modifier.testTag("dark_mode_switch")
                    )
                }
            }
        }

        // Dedicated Manager Navigation Cards
        item(key = "manager_skills") {
            val skillCount = brainItems.count { it.category == BrainCategory.SKILL.name }
            HubNavCard(
                icon = Icons.Rounded.AutoAwesome,
                title = "Skills & Pipeline Runner",
                subtitle = "$skillCount modular AI skill(s) · Chain steps & import/export",
                onClick = { viewModel.openSubScreen(SubScreen.SKILLS) },
                modifier = Modifier
                    .widthIn(max = 760.dp)
                    .testTag("open_skills_screen_card")
            )
        }
        item(key = "manager_brain") {
            HubNavCard(
                icon = Icons.Rounded.Psychology,
                title = "Knowledge Base & Memory",
                subtitle = "${brainItems.count { it.enabled }} active · Custom instructions & prompt library",
                onClick = { viewModel.openSubScreen(SubScreen.BRAIN) },
                modifier = Modifier
                    .widthIn(max = 760.dp)
                    .testTag("open_brain_screen_card")
            )
        }
        item(key = "manager_providers") {
            HubNavCard(
                icon = Icons.Rounded.Key,
                title = "API Keys & AI Providers",
                subtitle = "AES-256 device vault · $providerCount custom provider(s) · Firebase AI active",
                onClick = { viewModel.openSubScreen(SubScreen.PROVIDERS) },
                modifier = Modifier
                    .widthIn(max = 760.dp)
                    .testTag("open_providers_screen_card")
            )
        }
        item(key = "manager_runtime") {
            HubNavCard(
                icon = Icons.Rounded.Terminal,
                title = "Polyglot Runtime Lab",
                subtitle = "Node.js · Python · Lua · Go · Rust · WASM · C",
                onClick = { viewModel.openSubScreen(SubScreen.RUNTIME) },
                modifier = Modifier
                    .widthIn(max = 760.dp)
                    .testTag("open_runtime_screen_card")
            )
        }
        item(key = "ecosystem_pack") {
            OutlinedButton(
                onClick = { viewModel.installFullEcosystemPack() },
                modifier = Modifier
                    .widthIn(max = 760.dp)
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("hub_install_ecosystem_pack_button")
            ) {
                Icon(Icons.Rounded.AutoAwesome, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("Install Full Knowledge, Memory, Skills & Plugins Pack")
            }
        }

        item(key = "manager_plugins") {
            HubNavCard(
                icon = Icons.Rounded.Extension,
                title = "GitHub Installer & Plugins",
                subtitle = "$pluginCount active connector(s) & imported repositories",
                onClick = { viewModel.openSubScreen(SubScreen.PLUGINS_GITHUB) },
                modifier = Modifier
                    .widthIn(max = 760.dp)
                    .testTag("open_plugins_screen_card")
            )
        }

        item(key = "diagnostics_card") {
            ForgeCard(modifier = Modifier.widthIn(max = 760.dp)) {
                Text("Diagnostics & Quality Assurance", style = MaterialTheme.typography.titleMedium)
                Text(
                    "One-tap local device checks and evidence export. Gradle, instrumentation, Maestro and security scans are verified separately by CI.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(10.dp))
                Button(
                    onClick = {
                        if (!diagnosticsRunning) {
                            diagnosticsRunning = true
                            diagnosticsMessage = "Running checks and preparing report bundle…"
                            scope.launch {
                                val result = withContext(Dispatchers.IO) {
                                    runCatching { com.example.diagnostics.OnDeviceDiagnostics.runAndExport(context) }
                                }
                                diagnosticsRunning = false
                                diagnosticsMessage = result.fold(
                                    onSuccess = { report ->
                                        "Saved: ${report.location}\nPASS ${report.passed} · WARN/INFO ${report.warnings} · FAIL ${report.failed}\nZIP SHA-256: ${report.sha256}"
                                    },
                                    onFailure = { error -> "Export failed: ${error.message ?: error.javaClass.simpleName}" }
                                )
                            }
                        }
                    },
                    enabled = !diagnosticsRunning,
                    modifier = Modifier.fillMaxWidth().height(50.dp).testTag("run_all_diagnostics_button")
                ) {
                    if (diagnosticsRunning) {
                        androidx.compose.material3.CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            strokeWidth = 2.dp,
                            color = MaterialTheme.colorScheme.onPrimary
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                    }
                    Text(if (diagnosticsRunning) "Running diagnostics…" else "RUN ALL DIAGNOSTICS")
                }
                Text(
                    diagnosticsMessage,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.testTag("diagnostics_result")
                )
            }
        }

        // Offline Cache & Cloud Sync Card
        item(key = "sync_card") {
            ForgeCard(modifier = Modifier.widthIn(max = 760.dp).testTag("hub_sync_card")) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Offline Cache & Cloud Sync", style = MaterialTheme.typography.titleMedium)
                        Text(
                            text = "${projects.size} cached · ${syncStatus.pendingCount} pending · ${syncStatus.lastSyncedLabel}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    StatusPill(
                        icon = if (syncStatus.isCloudConnected) Icons.Rounded.CloudDone else Icons.Rounded.CloudOff,
                        label = if (syncStatus.isCloudConnected) "Live" else "Local",
                        tint = if (syncStatus.isCloudConnected) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.secondary
                    )
                }
                if (!syncStatus.lastError.isNullOrBlank()) {
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = syncStatus.lastError.orEmpty(),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.secondary
                    )
                }
                Spacer(modifier = Modifier.height(10.dp))
                Button(
                    onClick = { viewModel.forceCloudSync() },
                    enabled = !syncStatus.isSyncing,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("force_sync_button")
                ) {
                    Icon(Icons.Rounded.Sync, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(if (syncStatus.isSyncing) "Syncing…" else "Sync Now")
                }
                Spacer(modifier = Modifier.height(8.dp))
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = { exportBackupLauncher.launch("forge-backup.json") },
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("export_backup_button")
                    ) {
                        Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Backup JSON")
                    }
                    OutlinedButton(
                        onClick = { importBackupLauncher.launch(arrayOf("application/json", "text/*")) },
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("import_backup_button")
                    ) {
                        Icon(Icons.Rounded.UploadFile, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Import JSON")
                    }
                }
            }
        }

        // Deploy & Export Tools (bundles qengine-profile.json in ZIP!)
        item(key = "deploy_card") {
            ForgeCard(modifier = Modifier.widthIn(max = 760.dp)) {
                Text("Deploy & Export Tools", style = MaterialTheme.typography.titleMedium)
                Text(
                    text = "$codexTitle · ZIP includes qengine-profile.json (${visualTier.label})",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(10.dp))
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = {
                            val name = codexTitle.lowercase().replace(Regex("[^a-z0-9]+"), "-").ifBlank { "forge-app" }
                            exportZipLauncher.launch("$name.zip")
                        },
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("export_zip_button")
                    ) {
                        Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Export ZIP")
                    }
                    OutlinedButton(
                        onClick = { exportHtmlLauncher.launch("index.html") },
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("export_html_button")
                    ) { Text("Save HTML") }
                }
                Spacer(modifier = Modifier.height(8.dp))
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    listOf(
                        DeployTarget.FIREBASE_HOSTING,
                        DeployTarget.GITHUB_PAGES,
                        DeployTarget.DOCKER
                    ).forEach { target ->
                        OutlinedButton(
                            onClick = {
                                viewModel.recordDeployConfig(target, codexTitle, status = "READY")
                                viewModel.navigateToTab(AppTab.CODEX)
                            },
                            modifier = Modifier.height(48.dp)
                        ) {
                            Icon(Icons.Rounded.RocketLaunch, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(target.label)
                        }
                    }
                }
                if (deployRecords.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(8.dp))
                    deployRecords.take(3).forEach { rec ->
                        Text(
                            text = "• ${rec.projectTitle} → ${DeployTarget.safeParse(rec.target).label} (${rec.status})",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun HubNavCard(
    icon: ImageVector,
    title: String,
    subtitle: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    ForgeCard(modifier = modifier.clickable(onClick = onClick)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = title,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(26.dp)
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleSmall)
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Icon(
                imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                contentDescription = "Open",
                tint = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
