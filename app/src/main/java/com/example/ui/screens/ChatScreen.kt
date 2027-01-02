package com.example.ui.screens

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.speech.RecognizerIntent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.AttachFile
import androidx.compose.material.icons.rounded.BookmarkAdd
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Forum
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.RecordVoiceOver
import androidx.compose.material3.AssistChip
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.AiMode
import com.example.data.BrainCategory
import com.example.data.CachedMessageEntity
import com.example.data.ConnectorKind
import com.example.data.DefaultChatRoles
import com.example.data.EcosystemCatalog
import com.example.ui.ForgeViewModel
import com.example.ui.GenState
import com.example.ui.SubScreen
import com.example.ui.isBusy
import androidx.compose.runtime.rememberCoroutineScope
import com.example.data.io.WorkspaceBundleIo
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.StatusPill
import kotlinx.coroutines.launch

@Composable
fun ChatScreen(
    viewModel: ForgeViewModel,
    contentPadding: PaddingValues
) {
    val context = LocalContext.current
    val messages by viewModel.messages.collectAsStateWithLifecycle()
    val genState by viewModel.chatGenState.collectAsStateWithLifecycle()
    val chatMode by viewModel.chatMode.collectAsStateWithLifecycle()
    val selectedRole by viewModel.selectedRole.collectAsStateWithLifecycle()
    val activeProviderId by viewModel.activeProviderId.collectAsStateWithLifecycle()
    val connectors by viewModel.connectors.collectAsStateWithLifecycle()

    val searchPluginEnabled = remember(connectors) {
        EcosystemCatalog.isPluginEnabledFor(connectors, EcosystemCatalog.PLUGIN_GOOGLE_SEARCH)
    }
    val headerModelBadge = remember(activeProviderId, connectors, chatMode, searchPluginEnabled) {
        if (chatMode == AiMode.SEARCH) {
            if (searchPluginEnabled) chatMode.modelBadge else "Search plugin off · Balanced"
        } else {
            val custom = connectors.firstOrNull {
                it.id == activeProviderId &&
                    it.kind == ConnectorKind.PROVIDER.name &&
                    it.enabled &&
                    it.modelId.isNotBlank()
            }
            if (custom != null) "${custom.name}: ${custom.modelId}" else chatMode.modelBadge
        }
    }

    var input by remember { mutableStateOf("") }
    var voiceMode by remember { mutableStateOf(false) }
    var attachedUri by remember { mutableStateOf<Uri?>(null) }
    var attachedMime by remember { mutableStateOf<String?>(null) }
    var attachedLabel by remember { mutableStateOf("") }

    val scope = rememberCoroutineScope()
    val listState = rememberLazyListState()

    val exportChatLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("text/markdown")
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val md = viewModel.buildChatTranscriptMarkdown()
                WorkspaceBundleIo.writeTextToUri(context, uri, md)
                    .onSuccess { viewModel.showToast("Exported chat transcript (.md)") }
                    .onFailure { viewModel.showToast("Failed to export chat") }
            }
        }
    }

    val mediaPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            val mime = context.contentResolver.getType(uri) ?: "image/jpeg"
            attachedUri = uri
            attachedMime = mime
            attachedLabel = if (mime.startsWith("video/")) "Video attached" else "Image attached"
        }
    }

    val speechLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        val spoken = result.data
            ?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)
            ?.firstOrNull()
        if (!spoken.isNullOrBlank()) {
            if (voiceMode) {
                viewModel.sendChatMessage(spoken, speakReply = true)
            } else {
                input = if (input.isBlank()) spoken else "$input $spoken"
            }
        }
    }

    val launchVoice: () -> Unit = {
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_PROMPT, if (voiceMode) "Speak to Forge Voice…" else "Dictate message…")
        }
        try {
            speechLauncher.launch(intent)
        } catch (_: Exception) {
            viewModel.showToast("Voice recognizer not available on this device")
        }
    }

    val micPermLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) launchVoice() else viewModel.showToast("Microphone permission needed for voice input")
    }

    LaunchedEffect(messages.size, genState) {
        if (messages.isNotEmpty()) {
            listState.animateScrollToItem(messages.lastIndex)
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
        // Header & Model/Role Selectors
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(MaterialTheme.colorScheme.surface)
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .clickable { viewModel.openSubScreen(SubScreen.PROVIDERS) }
                        .testTag("chat_provider_badge")
                ) {
                    Text("AI Studio Chat", style = MaterialTheme.typography.titleLarge)
                    Text(
                        text = headerModelBadge,
                        style = MaterialTheme.typography.labelSmall,
                        color = if (chatMode == AiMode.SEARCH && !searchPluginEnabled) {
                            MaterialTheme.colorScheme.secondary
                        } else {
                            MaterialTheme.colorScheme.primary
                        }
                    )
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(
                        onClick = {
                            voiceMode = !voiceMode
                            viewModel.showToast(if (voiceMode) "Voice Reply ON" else "Voice Reply OFF")
                        },
                        modifier = Modifier.testTag("voice_mode_toggle")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.RecordVoiceOver,
                            contentDescription = "Toggle voice conversation mode",
                            tint = if (voiceMode) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    IconButton(
                        onClick = {
                            if (messages.isEmpty()) viewModel.showToast("No chat messages to export")
                            else exportChatLauncher.launch("forge-chat.md")
                        },
                        modifier = Modifier.testTag("export_chat_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Download,
                            contentDescription = "Export chat markdown"
                        )
                    }
                    IconButton(
                        onClick = { viewModel.clearChat() },
                        modifier = Modifier.testTag("clear_chat_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.DeleteSweep,
                            contentDescription = "Clear chat history"
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                AiMode.entries.forEach { mode ->
                    FilterChip(
                        selected = chatMode == mode,
                        onClick = { viewModel.setChatMode(mode) },
                        label = { Text(mode.shortLabel) }
                    )
                }
            }

            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                DefaultChatRoles.forEach { role ->
                    FilterChip(
                        selected = selectedRole.id == role.id,
                        onClick = { viewModel.setChatRole(role) },
                        label = { Text(role.label, style = MaterialTheme.typography.labelMedium) }
                    )
                }
            }
        }

        // Messages Thread
        LazyColumn(
            state = listState,
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            if (messages.isEmpty() && genState is GenState.Idle) {
                item {
                    EmptyStateCard(
                        icon = Icons.Rounded.Forum,
                        title = "Start a conversation",
                        subtitle = "Choose Fast, Balanced, Deep Think, or Search Grounded. Attach images/videos via Photo Picker or tap the mic for voice conversation.",
                        modifier = Modifier.widthIn(max = 720.dp)
                    )
                }
            }
            items(messages, key = { it.id }) { msg ->
                ChatBubble(
                    message = msg,
                    onSpeak = { viewModel.speakText(msg.text) },
                    onSaveMemory = {
                        viewModel.addBrainItem(
                            BrainCategory.MEMORY,
                            "Chat note · ${msg.role}",
                            msg.text.take(800)
                        )
                    },
                    modifier = Modifier.widthIn(max = 720.dp)
                )
            }
            if (genState.isBusy) {
                item {
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        modifier = Modifier
                            .widthIn(max = 720.dp)
                            .fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(14.dp)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(16.dp),
                                    strokeWidth = 2.dp
                                )
                                Text(
                                    text = if (genState is GenState.Loading) "Thinking…" else "Streaming…",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                            if (genState is GenState.Streaming) {
                                Spacer(modifier = Modifier.height(6.dp))
                                Text(
                                    text = (genState as GenState.Streaming).text,
                                    style = MaterialTheme.typography.bodyMedium
                                )
                            }
                        }
                    }
                }
            }
            if (genState is GenState.Error) {
                item {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.35f),
                        modifier = Modifier
                            .widthIn(max = 720.dp)
                            .fillMaxWidth()
                    ) {
                        Text(
                            text = (genState as GenState.Error).message,
                            color = MaterialTheme.colorScheme.error,
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.padding(12.dp)
                        )
                    }
                }
            }
        }

        // Composer Bar
        Surface(
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 2.dp,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)) {
                if (attachedUri != null) {
                    AssistChip(
                        onClick = {
                            attachedUri = null
                            attachedMime = null
                            attachedLabel = ""
                        },
                        label = { Text(attachedLabel) },
                        trailingIcon = { Icon(Icons.Rounded.Close, contentDescription = "Remove attachment", modifier = Modifier.size(16.dp)) },
                        modifier = Modifier.padding(bottom = 6.dp)
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    IconButton(
                        onClick = {
                            mediaPicker.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo)
                            )
                        },
                        modifier = Modifier.testTag("chat_attach_button")
                    ) {
                        Icon(Icons.Rounded.AttachFile, contentDescription = "Attach image or video")
                    }
                    IconButton(
                        onClick = {
                            val granted = ContextCompat.checkSelfPermission(
                                context,
                                Manifest.permission.RECORD_AUDIO
                            ) == PackageManager.PERMISSION_GRANTED
                            if (granted) launchVoice() else micPermLauncher.launch(Manifest.permission.RECORD_AUDIO)
                        },
                        modifier = Modifier.testTag("chat_mic_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Mic,
                            contentDescription = "Voice input",
                            tint = if (voiceMode) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    OutlinedTextField(
                        value = input,
                        onValueChange = { input = it },
                        placeholder = { Text(if (voiceMode) "Speak or type…" else "Ask anything…") },
                        maxLines = 4,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("chat_message_input")
                    )
                    IconButton(
                        onClick = {
                            viewModel.sendChatMessage(
                                text = input,
                                attachmentUri = attachedUri,
                                attachmentMime = attachedMime,
                                attachmentLabel = attachedLabel,
                                speakReply = voiceMode
                            )
                            input = ""
                            attachedUri = null
                            attachedMime = null
                            attachedLabel = ""
                        },
                        enabled = !genState.isBusy && (input.isNotBlank() || attachedUri != null),
                        colors = IconButtonDefaults.filledIconButtonColors(
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = MaterialTheme.colorScheme.onPrimary
                        ),
                        modifier = Modifier.testTag("chat_send_button")
                    ) {
                        Icon(Icons.AutoMirrored.Rounded.Send, contentDescription = "Send message")
                    }
                }
            }
        }
    }
}

@Composable
private fun ChatBubble(
    message: CachedMessageEntity,
    onSpeak: () -> Unit,
    onSaveMemory: () -> Unit,
    modifier: Modifier = Modifier
) {
    val isUser = message.role == "user"
    Box(
        modifier = modifier.fillMaxWidth(),
        contentAlignment = if (isUser) Alignment.CenterEnd else Alignment.CenterStart
    ) {
        Surface(
            shape = RoundedCornerShape(
                topStart = 18.dp,
                topEnd = 18.dp,
                bottomStart = if (isUser) 18.dp else 4.dp,
                bottomEnd = if (isUser) 4.dp else 18.dp
            ),
            color = if (isUser) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surface,
            border = BorderStroke(
                1.dp,
                if (isUser) MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)
                else MaterialTheme.colorScheme.outline.copy(alpha = 0.5f)
            ),
            modifier = Modifier.widthIn(max = 580.dp)
        ) {
            Column(modifier = Modifier.padding(14.dp)) {
                if (message.attachmentLabel.isNotBlank()) {
                    StatusPill(
                        icon = Icons.Rounded.AttachFile,
                        label = message.attachmentLabel,
                        tint = MaterialTheme.colorScheme.secondary,
                        modifier = Modifier.padding(bottom = 6.dp)
                    )
                }
                Text(
                    text = message.text,
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (isUser) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface
                )
                Spacer(modifier = Modifier.height(6.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (isUser) "You" else message.modelName,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (!isUser) {
                        Row {
                            IconButton(onClick = onSpeak) {
                                Icon(
                                    Icons.AutoMirrored.Rounded.VolumeUp,
                                    contentDescription = "Read aloud",
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                            IconButton(onClick = onSaveMemory) {
                                Icon(
                                    Icons.Rounded.BookmarkAdd,
                                    contentDescription = "Save to Memory",
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
