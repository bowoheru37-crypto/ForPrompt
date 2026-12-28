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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Psychology
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material.icons.rounded.UploadFile
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.BrainCategory
import com.example.data.CachedBrainItemEntity
import com.example.data.io.WorkspaceBundleIo
import com.example.ui.ForgeViewModel
import com.example.ui.GenState
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.ForgeCard
import com.example.ui.components.GenOutputPanel
import com.example.ui.components.StatusPill
import kotlinx.coroutines.launch

private data class StarterSkill(
    val title: String,
    val directive: String,
    val tags: List<String>
)

private val STARTER_SKILLS = listOf(
    StarterSkill(
        title = "Mobile Game Architect",
        directive = "Design a crisp 60fps HTML5 Canvas mobile game loop with fixed-timestep physics, touch joystick or tap controls, score HUD, restart screen, and zero external assets. Optimize draw calls for 720p low-entry Android phones.",
        tags = listOf("game", "html5", "mobile")
    ),
    StarterSkill(
        title = "QEngine Potato Auditor",
        directive = "Audit the input code or prompt for low-end GPU efficiency. Strip expensive blur/backdrop filters, cap particle budgets, use integer pixels where safe, prefer CSS transform/opacity animations, and return the hardened output.",
        tags = listOf("qengine", "perf", "potato")
    ),
    StarterSkill(
        title = "Video Director 5-Shot",
        directive = "Transform the concept into a tight 5-shot cinematic storyboard (15-30s). For each shot specify Duration, Camera Motion, Lighting, On-Screen Action, Narration Line, and a concise Image Prompt.",
        tags = listOf("video", "storyboard")
    ),
    StarterSkill(
        title = "SFX & Music Composer",
        directive = "Create a cohesive audio & music direction pack: tempo (BPM), musical key, chord progression, loopable ambience cues, 3 UI/game SFX descriptions, and ABC melody notation.",
        tags = listOf("audio", "music", "sfx")
    ),
    StarterSkill(
        title = "UI/UX A11y Reviewer",
        directive = "Review the input UI layout for Material 3 polish, high contrast readability, 48dp minimum touch targets, concise mobile copy, and clean hierarchy. Return a prioritized action list plus fixed snippet.",
        tags = listOf("ui", "a11y", "design")
    ),
    StarterSkill(
        title = "Bug Hunter & Refactor",
        directive = "Inspect the input code for null pointer risks, memory leaks, unhandled errors, logic bugs, and dead code. Fix every issue cleanly and return the streamlined production code.",
        tags = listOf("code", "refactor", "security")
    )
)

@Composable
fun SkillsScreen(
    viewModel: ForgeViewModel,
    contentPadding: PaddingValues,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val brainItems by viewModel.brainItems.collectAsStateWithLifecycle()
    val runState by viewModel.skillRunState.collectAsStateWithLifecycle()

    val skills = remember(brainItems) {
        brainItems.filter { it.category == BrainCategory.SKILL.name }
    }
    val selectedOrder = remember { mutableStateListOf<String>() }
    var pipelineInput by remember { mutableStateOf("") }
    var editingSkill by remember { mutableStateOf<CachedBrainItemEntity?>(null) }
    var showCreateDialog by remember { mutableStateOf(false) }

    val importSkillsLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                WorkspaceBundleIo.readTextFromUri(context, uri)
                    .onSuccess { (_, content) -> viewModel.importWorkspaceJson(content) }
                    .onFailure { viewModel.showToast(it.localizedMessage ?: "Failed to read skills file") }
            }
        }
    }

    val exportSkillsLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val json = viewModel.buildSkillsExportJson()
                WorkspaceBundleIo.writeTextToUri(context, uri, json)
                    .onSuccess { viewModel.showToast("Exported ${skills.size} skill(s) JSON") }
                    .onFailure { viewModel.showToast("Failed to export skills") }
            }
        }
    }

    val orderedSelectedSkills = remember(skills, selectedOrder.toList()) {
        selectedOrder.mapNotNull { id -> skills.firstOrNull { it.id == id } }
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
        // Header Toolbar
        item(key = "skills_header") {
            ForgeCard(modifier = Modifier.widthIn(max = 780.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.weight(1f)
                    ) {
                        IconButton(onClick = onBack, modifier = Modifier.testTag("skills_back_button")) {
                            Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                        }
                        Column {
                            Text("Skills & Pipelines", style = MaterialTheme.typography.titleLarge)
                            Text(
                                text = "${skills.size} saved · ${skills.count { it.enabled }} active in context",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    Row {
                        IconButton(
                            onClick = { importSkillsLauncher.launch(arrayOf("application/json", "text/*")) },
                            modifier = Modifier.testTag("skills_import_button")
                        ) {
                            Icon(Icons.Rounded.UploadFile, contentDescription = "Import skills JSON")
                        }
                        IconButton(
                            onClick = { exportSkillsLauncher.launch("forge-skills.json") },
                            modifier = Modifier.testTag("skills_export_button")
                        ) {
                            Icon(Icons.Rounded.Download, contentDescription = "Export skills JSON")
                        }
                        IconButton(
                            onClick = { showCreateDialog = true },
                            modifier = Modifier.testTag("skills_add_button")
                        ) {
                            Icon(
                                Icons.Rounded.Add,
                                contentDescription = "Create new skill",
                                tint = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                }
            }
        }

        // 1-Tap Starter Modular Skills
        item(key = "starter_templates") {
            ForgeCard(modifier = Modifier.widthIn(max = 780.dp)) {
                Text("Quick-Install Starter Skills", style = MaterialTheme.typography.titleSmall)
                Spacer(modifier = Modifier.height(6.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    STARTER_SKILLS.forEach { tpl ->
                        val exists = skills.any { it.title.equals(tpl.title, ignoreCase = true) }
                        AssistChip(
                            onClick = {
                                if (!exists) {
                                    viewModel.addBrainItem(
                                        category = BrainCategory.SKILL,
                                        title = tpl.title,
                                        content = tpl.directive,
                                        tags = tpl.tags
                                    )
                                } else {
                                    viewModel.showToast("'${tpl.title}' is already installed")
                                }
                            },
                            label = { Text(if (exists) "✓ ${tpl.title}" else "+ ${tpl.title}") }
                        )
                    }
                }
            }
        }

        // Pipeline Runner Card
        item(key = "pipeline_runner") {
            ForgeCard(modifier = Modifier.widthIn(max = 780.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Pipeline Runner", style = MaterialTheme.typography.titleMedium)
                    StatusPill(
                        icon = Icons.Rounded.AutoAwesome,
                        label = "${orderedSelectedSkills.size} step${if (orderedSelectedSkills.size == 1) "" else "s"}",
                        tint = if (orderedSelectedSkills.isNotEmpty()) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (orderedSelectedSkills.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(6.dp))
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        orderedSelectedSkills.forEachIndexed { idx, s ->
                            AssistChip(
                                onClick = { selectedOrder.remove(s.id) },
                                label = { Text("#${idx + 1} ${s.title}") }
                            )
                        }
                    }
                } else {
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "Tap any skill below to chain steps (#1 → #2 → #3). Output passes forward automatically.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Spacer(modifier = Modifier.height(8.dp))
                OutlinedTextField(
                    value = pipelineInput,
                    onValueChange = { pipelineInput = it },
                    label = { Text("Pipeline input or task prompt") },
                    placeholder = { Text("e.g. Build a retro space dodge game optimized for Itel A70") },
                    minLines = 2,
                    maxLines = 4,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("pipeline_input_field")
                )
                Spacer(modifier = Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = { viewModel.runSkillPipeline(orderedSelectedSkills, pipelineInput) },
                        enabled = runState !is GenState.Loading && orderedSelectedSkills.isNotEmpty() && pipelineInput.isNotBlank(),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("run_pipeline_button")
                    ) {
                        Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Run Pipeline")
                    }
                    if (selectedOrder.isNotEmpty()) {
                        OutlinedButton(
                            onClick = { selectedOrder.clear() },
                            modifier = Modifier.height(48.dp)
                        ) { Text("Clear Chain") }
                    }
                }
                if (runState is GenState.Success) {
                    val out = (runState as GenState.Success).text
                    Spacer(modifier = Modifier.height(8.dp))
                    OutlinedButton(
                        onClick = {
                            val lang = if (out.contains("<html", ignoreCase = true)) "html" else "markdown"
                            viewModel.openTextInCodex("pipeline-output", out, lang)
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                    ) {
                        Icon(Icons.Rounded.Code, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Open Result in Codex")
                    }
                }
            }
        }

        if (runState !is GenState.Idle) {
            item(key = "pipeline_output") {
                GenOutputPanel(
                    state = runState,
                    title = "Pipeline Output",
                    useMonospace = false,
                    modifier = Modifier.widthIn(max = 780.dp)
                )
            }
        }

        // Saved Skills Library
        if (skills.isEmpty()) {
            item(key = "skills_empty") {
                EmptyStateCard(
                    icon = Icons.Rounded.Psychology,
                    title = "No modular skills yet",
                    subtitle = "Tap a starter template above or press + to create a reusable AI skill.",
                    modifier = Modifier.widthIn(max = 780.dp)
                )
            }
        } else {
            items(skills, key = { it.id }) { skill ->
                val stepIndex = selectedOrder.indexOf(skill.id)
                SkillItemCard(
                    skill = skill,
                    stepNumber = if (stepIndex >= 0) stepIndex + 1 else null,
                    onToggleInPipeline = {
                        if (stepIndex >= 0) selectedOrder.remove(skill.id) else selectedOrder.add(skill.id)
                    },
                    onToggleEnabled = { viewModel.toggleBrainItem(skill) },
                    onEdit = { editingSkill = skill },
                    onDuplicate = { viewModel.duplicateBrainItem(skill) },
                    onDelete = {
                        selectedOrder.remove(skill.id)
                        viewModel.deleteBrainItem(skill.id)
                    },
                    modifier = Modifier.widthIn(max = 780.dp)
                )
            }
        }
    }

    if (showCreateDialog) {
        SkillEditorDialog(
            initial = null,
            onDismiss = { showCreateDialog = false },
            onSave = { title, directive, tags ->
                viewModel.addBrainItem(BrainCategory.SKILL, title, directive, tags)
                showCreateDialog = false
            }
        )
    }

    editingSkill?.let { existing ->
        SkillEditorDialog(
            initial = existing,
            onDismiss = { editingSkill = null },
            onSave = { title, directive, tags ->
                viewModel.updateBrainItem(existing.id, BrainCategory.SKILL, title, directive, existing.enabled, tags)
                editingSkill = null
            }
        )
    }
}

@Composable
private fun SkillItemCard(
    skill: CachedBrainItemEntity,
    stepNumber: Int?,
    onToggleInPipeline: () -> Unit,
    onToggleEnabled: () -> Unit,
    onEdit: () -> Unit,
    onDuplicate: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier
) {
    ForgeCard(
        borderColor = if (stepNumber != null) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline.copy(alpha = 0.55f),
        modifier = modifier.clickable(onClick = onToggleInPipeline)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Icon(
                imageVector = if (stepNumber != null) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked,
                contentDescription = if (stepNumber != null) "In pipeline step $stepNumber" else "Add to pipeline",
                tint = if (stepNumber != null) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(22.dp)
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = if (stepNumber != null) "#$stepNumber  ${skill.title}" else skill.title,
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = skill.content,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Switch(
                checked = skill.enabled,
                onCheckedChange = { onToggleEnabled() }
            )
        }
        Spacer(modifier = Modifier.height(6.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = if (skill.tagsCsv.isNotBlank()) "#${skill.tagsCsv.replace(",", " #")}" else "Modular skill",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.tertiary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            Row {
                IconButton(onClick = onEdit) {
                    Icon(Icons.Rounded.Edit, contentDescription = "Edit skill", modifier = Modifier.size(18.dp))
                }
                IconButton(onClick = onDuplicate) {
                    Icon(Icons.Rounded.ContentCopy, contentDescription = "Duplicate skill", modifier = Modifier.size(18.dp))
                }
                IconButton(onClick = onDelete) {
                    Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete skill", modifier = Modifier.size(18.dp))
                }
            }
        }
    }
}

@Composable
private fun SkillEditorDialog(
    initial: CachedBrainItemEntity?,
    onDismiss: () -> Unit,
    onSave: (String, String, List<String>) -> Unit
) {
    var title by remember { mutableStateOf(initial?.title.orEmpty()) }
    var directive by remember { mutableStateOf(initial?.content.orEmpty()) }
    var tags by remember { mutableStateOf(initial?.tagsCsv.orEmpty()) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (initial == null) "Create AI Skill" else "Edit AI Skill") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text("Skill name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = directive,
                    onValueChange = { directive = it },
                    label = { Text("System directive / steps") },
                    placeholder = { Text("Exact rules, output format, constraints…") },
                    minLines = 4,
                    maxLines = 7,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = tags,
                    onValueChange = { tags = it },
                    label = { Text("Tags (comma separated)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val parsedTags = tags.split(",").map { it.trim() }.filter { it.isNotBlank() }
                    onSave(title.trim(), directive.trim(), parsedTags)
                },
                enabled = title.isNotBlank() && directive.isNotBlank(),
                modifier = Modifier.height(48.dp)
            ) { Text("Save") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, modifier = Modifier.height(48.dp)) {
                Text("Cancel")
            }
        }
    )
}
