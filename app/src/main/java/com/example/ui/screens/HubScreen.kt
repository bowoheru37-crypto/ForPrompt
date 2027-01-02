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
import androidx.compose.foundation.shape.CircleShape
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
import androidx.compose.material.icons.rounded.SwitchAccount
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material.icons.rounded.Terminal
import androidx.compose.material.icons.rounded.UploadFile
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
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
import com.example.ui.components.FullDiagnosticsCard
import com.example.ui.components.StatusPill
import com.example.ui.components.copyTextToClipboard
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private val ZIP_SLUG_REGEX = Regex("[^a-z0-9]+")

@Composable
fun HubScreen(
    viewModel: ForgeViewModel,
    contentPadding: PaddingValues,
    onSignedOut: () -> Unit = {}
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }
    var user by remember { mutableStateOf(runCatching { Firebase.auth.currentUser }.getOrNull()) }
    var showSignOutDialog by remember { mutableStateOf(false) }
    var isSigningOut by remember { mutableStateOf(false) }
    DisposableEffect(Unit) {
        val auth = runCatching { Firebase.auth }.getOrNull()
        if (auth == null) {
            onDispose { }
        } else {
            val listener = FirebaseAuth.AuthStateListener { updatedAuth ->
                user = updatedAuth.currentUser
            }
            auth.addAuthStateListener(listener)
            onDispose { auth.removeAuthStateListener(listener) }
        }
    }

    val darkMode by viewModel.darkMode.collectAsStateWithLifecycle()
    val syncStatus by viewModel.syncStatus.collectAsStateWithLifecycle()
    val projects by viewModel.projects.collectAsStateWithLifecycle()
    val brainItems by viewModel.brainItems.collectAsStateWithLifecycle()
    val connectors by viewModel.connectors.collectAsStateWithLifecycle()
    val deployRecords by viewModel.deployRecords.collectAsStateWithLifecycle()
    val codexTitle by viewModel.codexTitle.collectAsStateWithLifecycle()
    val codexCode by viewModel.codexCode.collectAsStateWithLifecycle()
    val visualTier by viewModel.visualTier.collectAsStateWithLifecycle()
    val diagRunning by viewModel.diagRunning.collectAsStateWithLifecycle()
    val diagProgress by viewModel.diagProgress.collectAsStateWithLifecycle()
    val diagLabel by viewModel.diagLabel.collectAsStateWithLifecycle()
    val diagReport by viewModel.diagReport.collectAsStateWithLifecycle()

    val providerCount = remember(connectors) {
        connectors.count { it.kind == ConnectorKind.PROVIDER.name }
    }
    val pluginCount = remember(connectors) {
        connectors.count { it.kind != ConnectorKind.PROVIDER.name }
    }
    val skillCount = remember(brainItems) {
        brainItems.count { it.category == BrainCategory.SKILL.name }
    }
    val enabledBrainCount = remember(brainItems) {
        brainItems.count { it.enabled }
    }

    val exportZipLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/zip")
    ) { uri ->
        if (uri != null) {
            scope.launch(Dispatchers.IO) {
                val ok = runCatching {
                    val profileJson = viewModel.buildQEngineProfileJson()
                    val stream = context.contentResolver.openOutputStream(uri)
                        ?: return@runCatching false
                    stream.use { out ->
                        DeployTemplates.writeProjectZip(out, codexTitle, codexCode, profileJson)
                    }
                    true
                }.getOrDefault(false)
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
                    val stream = context.contentResolver.openOutputStream(uri)
                        ?: return@runCatching false
                    stream.use { out ->
                        out.write(codexCode.toByteArray(Charsets.UTF_8))
                    }
                    true
                }.getOrDefault(false)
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

    val exportDiagLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("text/markdown")
    ) { uri ->
        val md = diagReport?.toMarkdownReport()
        if (uri != null && !md.isNullOrBlank()) {
            scope.launch {
                WorkspaceBundleIo.writeTextToUri(context, uri, md)
                    .onSuccess { viewModel.showToast("Exported diagnostics report (.md)") }
                    .onFailure { viewModel.showToast("Failed to save diagnostics report") }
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
                        val photoUrl = user?.photoUrl
                        if (photoUrl != null) {
                            AsyncImage(
                                model = photoUrl,
                                contentDescription = "Google profile photo",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .size(44.dp)
                                    .clip(CircleShape)
                            )
                        } else {
                            Icon(
                                Icons.Rounded.AccountCircle,
                                contentDescription = "Account",
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(44.dp)
                            )
                        }
                        Column {
                            Text(
                                text = user?.displayName?.takeIf { it.isNotBlank() } ?: "Google Account",
                                style = MaterialTheme.typography.titleMedium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = user?.email?.takeIf { it.isNotBlank() } ?: "Signed out · Sign in to sync",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                    if (user != null) {
                        OutlinedButton(
                            onClick = { showSignOutDialog = true },
                            enabled = !isSigningOut,
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("sign_out_button")
                        ) {
                            Icon(Icons.AutoMirrored.Rounded.Logout, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(if (isSigningOut) "Leaving…" else "Sign out")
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
                if (user != null) {
                    Spacer(modifier = Modifier.height(8.dp))
                    OutlinedButton(
                        onClick = {
                            isSigningOut = true
                            signOutUser(
                                credentialManager = credentialManager,
                                scope = scope,
                                context = context,
                                onSignOutComplete = {
                                    isSigningOut = false
                                    onSignedOut()
                                },
                                onSignOutError = { msg ->
                                    isSigningOut = false
                                    viewModel.showToast(msg)
                                }
                            )
                        },
                        enabled = !isSigningOut,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("switch_account_button")
                    ) {
                        Icon(Icons.Rounded.SwitchAccount, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Switch Google account")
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

        // ONE-TAP Comprehensive APK Diagnostics Card
        item(key = "full_diagnostics") {
            FullDiagnosticsCard(
                isRunning = diagRunning,
                progressCompleted = diagProgress.first,
                progressTotal = diagProgress.second,
                progressLabel = diagLabel,
                report = diagReport,
                onRunDiagnostics = { viewModel.runFullDeviceDiagnostics() },
                onCopyReport = { md ->
                    if (copyTextToClipboard(context, "Forge Studio Diagnostics Report", md)) {
                        viewModel.showToast("Diagnostics report copied")
                    }
                },
                onExportReport = {
                    exportDiagLauncher.launch("forge-studio-diagnostics.md")
                },
                modifier = Modifier.widthIn(max = 760.dp)
            )
        }

        // Dedicated Manager Navigation Cards
        item(key = "manager_skills") {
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
                subtitle = "$enabledBrainCount active · Custom instructions & prompt library",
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
                subtitle = "Node.js · Python · Lua · Go · Rust · WASM · C · Blood · Mungil",
                onClick = { viewModel.openSubScreen(SubScreen.RUNTIME) },
                modifier = Modifier
                    .widthIn(max = 760.dp)
                    .testTag("open_runtime_screen_card")
            )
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
                        onClick = {
                            if (viewModel.canUseSafBundle()) exportBackupLauncher.launch("forge-backup.json")
                        },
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
                        onClick = {
                            if (viewModel.canUseSafBundle()) importBackupLauncher.launch(arrayOf("application/json", "text/*"))
                        },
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
                            if (viewModel.canUseSafBundle()) {
                                val name = codexTitle.lowercase().replace(ZIP_SLUG_REGEX, "-").ifBlank { "forge-app" }
                                exportZipLauncher.launch("$name.zip")
                            }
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
                        onClick = {
                            if (viewModel.canUseSafBundle()) exportHtmlLauncher.launch("index.html")
                        },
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

    if (showSignOutDialog) {
        val pending = syncStatus.pendingCount
        AlertDialog(
            onDismissRequest = { showSignOutDialog = false },
            title = { Text("Sign out of Forge Studio?") },
            text = {
                Text(
                    if (pending > 0) {
                        "You have $pending unsynced offline change(s). They remain safely cached on this device under your account UID, or you can sync them before signing out."
                    } else {
                        "Your synced projects remain safe in Cloud Firestore. Sign back in anytime with Google."
                    }
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showSignOutDialog = false
                        isSigningOut = true
                        signOutUser(
                            credentialManager = credentialManager,
                            scope = scope,
                            context = context,
                            onSignOutComplete = {
                                isSigningOut = false
                                onSignedOut()
                            },
                            onSignOutError = { msg ->
                                isSigningOut = false
                                viewModel.showToast(msg)
                            }
                        )
                    },
                    modifier = Modifier.testTag("confirm_sign_out_button")
                ) {
                    Text("Sign out")
                }
            },
            dismissButton = {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (pending > 0) {
                        TextButton(
                            onClick = {
                                showSignOutDialog = false
                                viewModel.forceCloudSync()
                            },
                            modifier = Modifier.testTag("sync_before_sign_out_button")
                        ) {
                            Text("Sync first")
                        }
                    }
                    TextButton(
                        onClick = { showSignOutDialog = false },
                        modifier = Modifier.testTag("cancel_sign_out_button")
                    ) {
                        Text("Cancel")
                    }
                }
            }
        )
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
