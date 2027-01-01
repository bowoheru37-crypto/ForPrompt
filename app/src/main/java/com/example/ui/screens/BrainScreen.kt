package com.example.ui.screens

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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Psychology
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.BrainCategory
import com.example.data.CachedBrainItemEntity
import com.example.data.EcosystemCatalog
import com.example.ui.ForgeViewModel
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.ForgeCard
import com.example.ui.components.StatusPill
import com.example.ui.components.SubScreenTopBar
import com.example.ui.components.copyTextToClipboard

@Composable
fun BrainScreen(
    viewModel: ForgeViewModel,
    contentPadding: PaddingValues,
    onBack: () -> Unit
) {
    val items by viewModel.brainItems.collectAsStateWithLifecycle()
    val customInstruction by viewModel.customInstruction.collectAsStateWithLifecycle()
    val context = LocalContext.current

    var searchQuery by remember { mutableStateOf("") }
    var filterCat by remember { mutableStateOf<BrainCategory?>(null) }
    var sortMode by remember { mutableIntStateOf(0) } // 0=Recent, 1=Title, 2=Active first
    var expandedItemIds by remember { mutableStateOf<Set<String>>(emptySet()) }
    var showComposer by remember { mutableStateOf(false) }
    var showPreview by remember { mutableStateOf(false) }
    var instructionDraft by remember(customInstruction) { mutableStateOf(customInstruction) }

    var newCategory by remember { mutableStateOf(BrainCategory.KNOWLEDGE) }
    var newTitle by remember { mutableStateOf("") }
    var newContent by remember { mutableStateOf("") }
    var newTags by remember { mutableStateOf("") }

    var editingItem by remember { mutableStateOf<CachedBrainItemEntity?>(null) }

    val enabledItems by remember(items) {
        derivedStateOf { items.filter { it.enabled } }
    }
    val totalChars by remember(enabledItems, customInstruction) {
        derivedStateOf {
            customInstruction.length + enabledItems.sumOf { it.title.length + it.content.length }
        }
    }
    val estimatedTokens = (totalChars / 4).coerceAtLeast(0)

    val visible by remember(items, filterCat, searchQuery, sortMode) {
        derivedStateOf {
            val q = searchQuery.trim().lowercase()
            val activeCat = filterCat
            val filtered = items.filter { item ->
                val catOk = activeCat == null || item.category == activeCat.name
                val qOk = q.isEmpty() ||
                    item.title.lowercase().contains(q) ||
                    item.content.lowercase().contains(q) ||
                    item.tagsCsv.lowercase().contains(q)
                catOk && qOk
            }
            when (sortMode) {
                1 -> filtered.sortedBy { it.title.lowercase() }
                2 -> filtered.sortedWith(compareByDescending<CachedBrainItemEntity> { it.enabled }.thenByDescending { it.updatedAtMs })
                else -> filtered.sortedByDescending { it.updatedAtMs }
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
            title = "Knowledge Base & Memory",
            subtitle = "Room v3 · ${enabledItems.size}/${items.size} active · ~$estimatedTokens tokens",
            onBack = onBack,
            trailing = {
                IconButton(
                    onClick = { showComposer = !showComposer },
                    modifier = Modifier.testTag("brain_toggle_composer_button")
                ) {
                    Icon(
                        imageVector = if (showComposer) Icons.Rounded.Close else Icons.Rounded.Add,
                        contentDescription = "New memory entry",
                        tint = MaterialTheme.colorScheme.primary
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
            // Pinned System Custom Instruction Card
            item(key = "custom_instruction") {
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
                                imageVector = Icons.Rounded.Tune,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(18.dp)
                            )
                            Text("Pinned Custom Instruction", style = MaterialTheme.typography.titleMedium)
                        }
                        StatusPill(
                            icon = Icons.Rounded.Psychology,
                            label = "~$estimatedTokens tok",
                            tint = MaterialTheme.colorScheme.tertiary
                        )
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = "Always prepended to Studio, Chat, Image, Web/Game, Video & Codex AI calls (saved offline on device).",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    OutlinedTextField(
                        value = instructionDraft,
                        onValueChange = { instructionDraft = it.take(4000) },
                        placeholder = { Text("e.g. Always keep UI minimal, fast on 720p phones, and explain steps concisely.") },
                        minLines = 2,
                        maxLines = 4,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("custom_instruction_input")
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = { viewModel.setCustomInstruction(instructionDraft) },
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("save_custom_instruction_button")
                        ) {
                            Icon(Icons.Rounded.Check, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Save Instruction")
                        }
                        OutlinedButton(
                            onClick = { showPreview = !showPreview },
                            modifier = Modifier.height(48.dp)
                        ) {
                            Icon(
                                if (showPreview) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                                contentDescription = "Toggle context preview"
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Preview")
                        }
                    }

                    AnimatedVisibility(visible = showPreview) {
                        Column(modifier = Modifier.padding(top = 10.dp)) {
                            Text(
                                text = "Active AI Context Preview (${totalChars} chars)",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.primary
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            val previewText = buildString {
                                if (instructionDraft.isNotBlank()) {
                                    append("[Custom Instruction] ${instructionDraft.trim()}\n")
                                }
                                enabledItems.take(8).forEach {
                                    append("- [${BrainCategory.safeParse(it.category).label}] ${it.title}: ${it.content.take(140)}\n")
                                }
                                if (enabledItems.isEmpty() && instructionDraft.isBlank()) {
                                    append("No active context yet. Save an instruction or enable a Brain item below.")
                                }
                            }
                            Text(
                                text = previewText.trim(),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            OutlinedButton(
                                onClick = {
                                    if (copyTextToClipboard(context, "Forge AI Context", previewText.trim(), sensitive = true)) {
                                        viewModel.showToast("Active AI context copied")
                                    }
                                },
                                modifier = Modifier
                                    .height(48.dp)
                                    .testTag("copy_brain_context_button")
                            ) {
                                Icon(Icons.Rounded.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Copy Active Context")
                            }
                        }
                    }
                }
            }

            // Collapsible New Entry Composer
            item(key = "composer") {
                AnimatedVisibility(visible = showComposer) {
                    ForgeCard(modifier = Modifier.widthIn(max = 760.dp)) {
                        Text("New Knowledge / Memory / Prompt", style = MaterialTheme.typography.titleMedium)
                        Spacer(modifier = Modifier.height(6.dp))
                        Row(
                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            BrainCategory.entries.forEach { cat ->
                                FilterChip(
                                    selected = newCategory == cat,
                                    onClick = { newCategory = cat },
                                    label = { Text(cat.label) }
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(6.dp))
                        OutlinedTextField(
                            value = newTitle,
                            onValueChange = { newTitle = it },
                            label = { Text("Title") },
                            singleLine = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("brain_title_input")
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        OutlinedTextField(
                            value = newContent,
                            onValueChange = { newContent = it },
                            label = { Text("Instructions, context, or reusable prompt") },
                            minLines = 3,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("brain_content_input")
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        OutlinedTextField(
                            value = newTags,
                            onValueChange = { newTags = it },
                            label = { Text("Tags (comma separated, optional)") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        Button(
                            onClick = {
                                val tagList = newTags.split(",").map { it.trim() }.filter { it.isNotBlank() }
                                viewModel.addBrainItem(newCategory, newTitle, newContent, tagList)
                                newTitle = ""
                                newContent = ""
                                newTags = ""
                                showComposer = false
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("add_brain_item_button")
                        ) {
                            Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Save to ${newCategory.label}")
                        }
                    }
                }
            }

            // Starter Templates from EcosystemCatalog
            item(key = "templates") {
                Row(
                    modifier = Modifier
                        .widthIn(max = 760.dp)
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    AssistChip(
                        onClick = { viewModel.installFullEcosystemPack() },
                        label = { Text("Install Full Pack") },
                        modifier = Modifier.testTag("brain_install_full_pack_chip")
                    )
                    (EcosystemCatalog.knowledgePack + EcosystemCatalog.memoryPack).forEach { seed ->
                        val exists = items.any { it.title.equals(seed.title, ignoreCase = true) }
                        AssistChip(
                            onClick = {
                                if (!exists) {
                                    viewModel.addBrainItem(seed.category, seed.title, seed.content, seed.tags)
                                } else {
                                    viewModel.showToast("'${seed.title}' is already installed")
                                }
                            },
                            label = { Text(if (exists) "✓ ${seed.title}" else "+ ${seed.title}") }
                        )
                    }
                }
            }

            // Search & Filter Bar
            item(key = "filters") {
                Column(
                    modifier = Modifier
                        .widthIn(max = 760.dp)
                        .fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        placeholder = { Text("Search knowledge, memory, snippets…") },
                        leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                        trailingIcon = {
                            if (searchQuery.isNotEmpty()) {
                                IconButton(
                                    onClick = { searchQuery = "" },
                                    modifier = Modifier.testTag("brain_clear_search_button")
                                ) {
                                    Icon(Icons.Rounded.Close, contentDescription = "Clear search")
                                }
                            }
                        },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("brain_search_input")
                    )
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        FilterChip(
                            selected = filterCat == null,
                            onClick = { filterCat = null },
                            label = { Text("All (${items.size})") }
                        )
                        BrainCategory.entries.forEach { cat ->
                            val count = items.count { it.category == cat.name }
                            FilterChip(
                                selected = filterCat == cat,
                                onClick = { filterCat = cat },
                                label = { Text("${cat.label} ($count)") }
                            )
                        }
                    }
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        listOf("Recent", "A–Z", "Active First").forEachIndexed { idx, label ->
                            FilterChip(
                                selected = sortMode == idx,
                                onClick = { sortMode = idx },
                                label = { Text("Sort: $label") }
                            )
                        }
                    }
                }
            }

            if (visible.isEmpty()) {
                item(key = "empty") {
                    EmptyStateCard(
                        icon = Icons.Rounded.Psychology,
                        title = if (items.isEmpty()) "Brain is empty" else "No matching entries",
                        subtitle = "Tap + above or pick a starter template to store reusable AI instructions, project facts, and prompts.",
                        modifier = Modifier.widthIn(max = 760.dp)
                    )
                }
            } else {
                items(visible, key = { it.id }) { entry ->
                    val isExpanded = entry.id in expandedItemIds
                    val entryTokens = ((entry.title.length + entry.content.length) / 4).coerceAtLeast(1)
                    ForgeCard(modifier = Modifier.widthIn(max = 760.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = entry.title,
                                    style = MaterialTheme.typography.titleSmall,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = buildString {
                                        append(BrainCategory.safeParse(entry.category).label)
                                        append(" · ~$entryTokens tok")
                                        append(if (entry.synced) " · Cloud" else " · Local")
                                        if (entry.tagsCsv.isNotBlank()) append(" · ${entry.tagsCsv}")
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.primary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Switch(
                                checked = entry.enabled,
                                onCheckedChange = { viewModel.toggleBrainItem(entry) },
                                modifier = Modifier.testTag("brain_toggle_${entry.id}")
                            )
                        }
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = entry.content,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = if (isExpanded) Int.MAX_VALUE else 4,
                            overflow = if (isExpanded) TextOverflow.Clip else TextOverflow.Ellipsis
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.End,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            if (entry.content.length > 180 || entry.content.count { it == '\n' } >= 3) {
                                TextButton(
                                    onClick = {
                                        expandedItemIds = if (isExpanded) expandedItemIds - entry.id else expandedItemIds + entry.id
                                    },
                                    modifier = Modifier.height(48.dp)
                                ) {
                                    Text(if (isExpanded) "Less" else "Read more")
                                }
                            }
                            IconButton(
                                onClick = {
                                    if (copyTextToClipboard(context, entry.title, "${entry.title}\n\n${entry.content}", sensitive = true)) {
                                        viewModel.showToast("Snippet copied")
                                    }
                                },
                                modifier = Modifier.testTag("brain_copy_${entry.id}")
                            ) {
                                Icon(Icons.Rounded.ContentCopy, contentDescription = "Copy snippet", modifier = Modifier.size(18.dp))
                            }
                            IconButton(
                                onClick = { editingItem = entry },
                                modifier = Modifier.testTag("brain_edit_${entry.id}")
                            ) {
                                Icon(Icons.Rounded.Edit, contentDescription = "Edit entry", modifier = Modifier.size(18.dp))
                            }
                            IconButton(
                                onClick = { viewModel.deleteBrainItem(entry.id) },
                                modifier = Modifier.testTag("brain_delete_${entry.id}")
                            ) {
                                Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete entry", modifier = Modifier.size(18.dp))
                            }
                        }
                    }
                }
            }
        }
    }

    editingItem?.let { item ->
        EditBrainItemDialog(
            item = item,
            onDismiss = { editingItem = null },
            onSave = { cat, title, content, tags ->
                viewModel.updateBrainItem(item.id, cat, title, content, item.enabled, tags)
                editingItem = null
            }
        )
    }
}

@Composable
private fun EditBrainItemDialog(
    item: CachedBrainItemEntity,
    onDismiss: () -> Unit,
    onSave: (BrainCategory, String, String, List<String>) -> Unit
) {
    var category by remember(item) { mutableStateOf(BrainCategory.safeParse(item.category)) }
    var title by remember(item) { mutableStateOf(item.title) }
    var content by remember(item) { mutableStateOf(item.content) }
    var tags by remember(item) { mutableStateOf(item.tagsCsv) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Edit Brain Entry") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    BrainCategory.entries.forEach { cat ->
                        FilterChip(
                            selected = category == cat,
                            onClick = { category = cat },
                            label = { Text(cat.label) }
                        )
                    }
                }
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text("Title") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = content,
                    onValueChange = { content = it },
                    label = { Text("Content") },
                    minLines = 3,
                    maxLines = 6,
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
                    val list = tags.split(",").map { it.trim() }.filter { it.isNotBlank() }
                    onSave(category, title, content, list)
                },
                modifier = Modifier.height(48.dp)
            ) { Text("Update") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, modifier = Modifier.height(48.dp)) { Text("Cancel") }
        }
    )
}
