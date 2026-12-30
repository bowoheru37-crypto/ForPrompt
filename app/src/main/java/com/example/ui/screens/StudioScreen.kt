package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CloudDone
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Forum
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Psychology
import androidx.compose.material.icons.rounded.SportsEsports
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.StarBorder
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material.icons.rounded.Terminal
import androidx.compose.material.icons.rounded.Web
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.example.R
import com.example.data.CachedProjectEntity
import com.example.data.ProjectKind
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material3.Switch
import com.example.data.visual.VisualLexiconEngine
import com.example.data.visual.VisualTier
import com.example.ui.AppTab
import com.example.ui.ForgeViewModel
import com.example.ui.GenState
import com.example.ui.SubScreen
import com.example.ui.isBusy
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.ForgeCard
import com.example.ui.components.GenOutputPanel
import com.example.ui.components.StatusPill

@Composable
fun StudioScreen(
    viewModel: ForgeViewModel,
    contentPadding: PaddingValues
) {
    val projects by viewModel.projects.collectAsStateWithLifecycle()
    val brainItems by viewModel.brainItems.collectAsStateWithLifecycle()
    val syncStatus by viewModel.syncStatus.collectAsStateWithLifecycle()
    val genState by viewModel.studioGenState.collectAsStateWithLifecycle()
    val visualTier by viewModel.visualTier.collectAsStateWithLifecycle()
    val selectedPresetKey by viewModel.selectedPresetKey.collectAsStateWithLifecycle()
    val scenePresets by viewModel.scenePresets.collectAsStateWithLifecycle()
    val lexiconCount by viewModel.lexiconCount.collectAsStateWithLifecycle()
    val negativeEnabled by viewModel.lexiconNegativeEnabled.collectAsStateWithLifecycle()

    var promptText by remember { mutableStateOf("") }
    var selectedKind by remember { mutableStateOf(ProjectKind.WEB_APP) }
    val enabledBrainCount = remember(brainItems) { brainItems.count { it.enabled } }

    val heroPainter = if (LocalInspectionMode.current) {
        painterResource(R.drawable.img_studio_hero)
    } else null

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
        verticalArrangement = Arrangement.spacedBy(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        item {
            Box(
                modifier = Modifier
                    .widthIn(max = 760.dp)
                    .fillMaxWidth()
                    .aspectRatio(16f / 9f)
                    .clip(RoundedCornerShape(24.dp))
            ) {
                AsyncImage(
                    model = R.drawable.img_studio_hero,
                    contentDescription = "Forge Studio holographic workspace",
                    placeholder = heroPainter,
                    error = heroPainter,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                0.0f to MaterialTheme.colorScheme.background.copy(alpha = 0.15f),
                                1.0f to MaterialTheme.colorScheme.background.copy(alpha = 0.90f)
                            )
                        )
                )
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        StatusPill(
                            icon = if (syncStatus.isCloudConnected) Icons.Rounded.CloudDone else Icons.Rounded.CloudOff,
                            label = if (syncStatus.isCloudConnected) "Cloud Synced" else if (viewModel.isCloudSignedIn) "Offline Ready" else "Local Test",
                            tint = if (syncStatus.isCloudConnected) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.secondary
                        )
                        StatusPill(
                            icon = Icons.Rounded.Psychology,
                            label = "$enabledBrainCount Brain Active",
                            tint = MaterialTheme.colorScheme.primary
                        )
                    }
                    Column {
                        Text(
                            text = "Forge Studio",
                            style = MaterialTheme.typography.headlineLarge,
                            color = MaterialTheme.colorScheme.onBackground
                        )
                        Text(
                            text = "One prompt to web, game, image, audio, video & code",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }

        // One-Prompt Unified Forge Deck
        item {
            ForgeCard(modifier = Modifier.widthIn(max = 760.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "One-Prompt Forge",
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    IconButton(
                        onClick = { viewModel.forceCloudSync() },
                        modifier = Modifier.testTag("studio_sync_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Sync,
                            contentDescription = "Sync workspace",
                            tint = MaterialTheme.colorScheme.primary
                        )
                    }
                }

                Spacer(modifier = Modifier.height(6.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    listOf(
                        ProjectKind.WEB_APP,
                        ProjectKind.GAME,
                        ProjectKind.MULTIMEDIA,
                        ProjectKind.VIDEO_STORYBOARD,
                        ProjectKind.AUDIO,
                        ProjectKind.CODE
                    ).forEach { kind ->
                        FilterChip(
                            selected = selectedKind == kind,
                            onClick = { selectedKind = kind },
                            label = { Text(kind.label) }
                        )
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))
                OutlinedTextField(
                    value = promptText,
                    onValueChange = { promptText = it },
                    placeholder = {
                        Text("e.g. Neon space shooter with touch joystick, synth SFX, and high-score table")
                    },
                    minLines = 3,
                    maxLines = 5,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("studio_prompt_input")
                )

                Spacer(modifier = Modifier.height(12.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Button(
                        onClick = { viewModel.runUnifiedForge(promptText, selectedKind) },
                        enabled = !genState.isBusy,
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("studio_generate_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.AutoAwesome,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Generate ${selectedKind.label}")
                    }
                    if (genState is GenState.Success &&
                        (selectedKind == ProjectKind.WEB_APP || selectedKind == ProjectKind.GAME)
                    ) {
                        OutlinedButton(
                            onClick = {
                                viewModel.openPreview(selectedKind.label, (genState as GenState.Success).text)
                            },
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("studio_preview_button")
                        ) {
                            Icon(Icons.Rounded.PlayArrow, contentDescription = "Preview", modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Run")
                        }
                    }
                }
            }
        }

        if (genState !is GenState.Idle) {
            item {
                GenOutputPanel(
                    state = genState,
                    title = "Forge Output · ${selectedKind.label}",
                    useMonospace = selectedKind == ProjectKind.WEB_APP || selectedKind == ProjectKind.GAME || selectedKind == ProjectKind.CODE,
                    modifier = Modifier.widthIn(max = 760.dp)
                )
            }
        }

        // QEngine Visual Lexicon v2 Optimizer Card (Optimized for Itel A70 / Low-Entry Mobile)
        item(key = "qengine_card") {
            val runtimePlan = remember(visualTier, selectedPresetKey, scenePresets, lexiconCount) {
                if (lexiconCount > 0) VisualLexiconEngine.planRuntime(viewModel.activeTags(), visualTier) else null
            }
            ForgeCard(modifier = Modifier.widthIn(max = 760.dp)) {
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
                            imageVector = Icons.Rounded.Speed,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.tertiary,
                            modifier = Modifier.size(20.dp)
                        )
                        Column {
                            Text("QEngine Visual Lexicon v2", style = MaterialTheme.typography.titleMedium)
                            Text(
                                text = "${lexiconCount} terms · GPU ${runtimePlan?.totalCost ?: 0}/${visualTier.gpuBudget} · ${visualTier.summary}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
                Spacer(modifier = Modifier.height(8.dp))
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    VisualTier.entries.forEach { tier ->
                        FilterChip(
                            selected = visualTier == tier,
                            onClick = { viewModel.setVisualTier(tier) },
                            label = { Text("${tier.label} (${tier.gpuBudget})") },
                            modifier = Modifier.testTag("tier_chip_${tier.id}")
                        )
                    }
                }
                if (scenePresets.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(6.dp))
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        scenePresets.forEach { preset ->
                            FilterChip(
                                selected = selectedPresetKey == preset.key,
                                onClick = { viewModel.selectScenePreset(preset.key) },
                                label = { Text(preset.label, maxLines = 1) }
                            )
                        }
                    }
                }
                Spacer(modifier = Modifier.height(4.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Append negative quality guardrails",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Switch(
                        checked = negativeEnabled,
                        onCheckedChange = { viewModel.toggleLexiconNegative() }
                    )
                }
            }
        }

        // Quick-Launch Multimedia Studio Tiles
        item {
            Column(
                modifier = Modifier
                    .widthIn(max = 760.dp)
                    .fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "Creative Studios",
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onBackground
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    StudioTile(
                        icon = Icons.Rounded.Image,
                        title = "Image Lab",
                        subtitle = "8 ratios · 4K",
                        modifier = Modifier.weight(1f),
                        onClick = { viewModel.navigateToTab(AppTab.CREATE, 0) }
                    )
                    StudioTile(
                        icon = Icons.Rounded.SportsEsports,
                        title = "Web & Game",
                        subtitle = "Live HTML5",
                        modifier = Modifier.weight(1f),
                        onClick = { viewModel.navigateToTab(AppTab.CREATE, 1) }
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    StudioTile(
                        icon = Icons.Rounded.GraphicEq,
                        title = "Audio & Music",
                        subtitle = "TTS · Synth · STT",
                        modifier = Modifier.weight(1f),
                        onClick = { viewModel.navigateToTab(AppTab.CREATE, 2) }
                    )
                    StudioTile(
                        icon = Icons.Rounded.Movie,
                        title = "Video Studio",
                        subtitle = "Analyze · Storyboard",
                        modifier = Modifier.weight(1f),
                        onClick = { viewModel.navigateToTab(AppTab.CREATE, 3) }
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    StudioTile(
                        icon = Icons.Rounded.Psychology,
                        title = "Brain & Memory",
                        subtitle = "$enabledBrainCount active",
                        modifier = Modifier.weight(1f),
                        onClick = { viewModel.openSubScreen(SubScreen.BRAIN) }
                    )
                    StudioTile(
                        icon = Icons.Rounded.Key,
                        title = "API Key Vault",
                        subtitle = "AES-256 local",
                        modifier = Modifier.weight(1f),
                        onClick = { viewModel.openSubScreen(SubScreen.PROVIDERS) }
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    StudioTile(
                        icon = Icons.Rounded.Code,
                        title = "Codex Editor",
                        subtitle = "Syntax · Tree",
                        modifier = Modifier.weight(1f),
                        onClick = { viewModel.navigateToTab(AppTab.CODEX) }
                    )
                    StudioTile(
                        icon = Icons.Rounded.Web,
                        title = "GitHub Installer",
                        subtitle = "Clone & browse",
                        modifier = Modifier.weight(1f),
                        onClick = { viewModel.openSubScreen(SubScreen.PLUGINS_GITHUB) }
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    StudioTile(
                        icon = Icons.Rounded.AutoAwesome,
                        title = "Skills & Pipelines",
                        subtitle = "Chain & test AI",
                        modifier = Modifier.weight(1f),
                        onClick = { viewModel.openSubScreen(SubScreen.SKILLS) }
                    )
                    StudioTile(
                        icon = Icons.Rounded.FolderOpen,
                        title = "Backup & Deploy",
                        subtitle = "ZIP · JSON · Sync",
                        modifier = Modifier.weight(1f),
                        onClick = { viewModel.navigateToTab(AppTab.HUB) }
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    StudioTile(
                        icon = Icons.Rounded.Terminal,
                        title = "Runtime Lab",
                        subtitle = "Node·Py·Lua·Go·Rs·WASM·C·Blood·Mgl",
                        modifier = Modifier
                            .weight(1f)
                            .testTag("studio_runtime_tile"),
                        onClick = { viewModel.openSubScreen(SubScreen.RUNTIME) }
                    )
                    StudioTile(
                        icon = Icons.Rounded.Forum,
                        title = "AI Chat",
                        subtitle = "Roles · Grounding",
                        modifier = Modifier.weight(1f),
                        onClick = { viewModel.navigateToTab(AppTab.CHAT) }
                    )
                }
            }
        }

        // Recent Artifacts
        item {
            Row(
                modifier = Modifier
                    .widthIn(max = 760.dp)
                    .fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Workspace Artifacts (${projects.size})",
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onBackground
                )
            }
        }

        if (projects.isEmpty()) {
            item {
                EmptyStateCard(
                    icon = Icons.Rounded.FolderOpen,
                    title = "No artifacts forged yet",
                    subtitle = "Use One-Prompt Forge above or open any Creative Studio to build your first app, game, image, script, or storyboard.",
                    modifier = Modifier.widthIn(max = 760.dp)
                )
            }
        } else {
            items(projects, key = { it.id }) { project ->
                ProjectRowCard(
                    project = project,
                    onOpen = { viewModel.loadProjectIntoCodex(project) },
                    onPreview = {
                        if (project.language.equals("html", ignoreCase = true) ||
                            project.code.contains("<html", ignoreCase = true)
                        ) {
                            viewModel.openPreview(project.title, project.code)
                        } else {
                            viewModel.loadProjectIntoCodex(project)
                        }
                    },
                    onToggleStar = { viewModel.toggleStar(project) },
                    onDelete = { viewModel.deleteProject(project.id) },
                    modifier = Modifier.widthIn(max = 760.dp)
                )
            }
        }
    }
}

@Composable
private fun StudioTile(
    icon: ImageVector,
    title: String,
    subtitle: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier
            .clip(RoundedCornerShape(18.dp))
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.55f))
    ) {
        Row(
            modifier = Modifier.padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(42.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(MaterialTheme.colorScheme.primaryContainer),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = title,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(22.dp)
                )
            }
            Column {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1
                )
            }
        }
    }
}

@Composable
private fun ProjectRowCard(
    project: CachedProjectEntity,
    onOpen: () -> Unit,
    onPreview: () -> Unit,
    onToggleStar: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier
) {
    ForgeCard(modifier = modifier.clickable(onClick = onOpen)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = project.title,
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(2.dp))
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = ProjectKind.safeParse(project.kind).label,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        text = if (project.synced) "· Cloud" else "· Local queue",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (project.synced) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.secondary
                    )
                }
            }
            Row {
                IconButton(onClick = onPreview) {
                    Icon(Icons.Rounded.PlayArrow, contentDescription = "Preview", tint = MaterialTheme.colorScheme.tertiary)
                }
                IconButton(onClick = onToggleStar) {
                    Icon(
                        imageVector = if (project.starred) Icons.Rounded.Star else Icons.Rounded.StarBorder,
                        contentDescription = "Pin project",
                        tint = if (project.starred) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                IconButton(onClick = onDelete) {
                    Icon(
                        Icons.Rounded.DeleteOutline,
                        contentDescription = "Delete project",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}
