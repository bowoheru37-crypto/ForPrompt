package com.example.ui.screens

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.net.Uri
import android.speech.RecognizerIntent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.Image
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Fullscreen
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.UploadFile
import androidx.compose.material.icons.rounded.VideoLibrary
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.Texture
import com.example.core.runCatchingPreservingCancellation
import com.example.data.io.WorkspaceBundleIo
import com.example.data.visual.ArtStylePreset
import com.example.data.visual.AssetRole
import com.example.data.visual.CameraAngle
import com.example.data.visual.Direction8
import com.example.data.visual.GameGenre
import com.example.data.visual.PromptCraftEngine
import com.example.ui.AppTab
import com.example.ui.ForgeViewModel
import com.example.ui.GenState
import com.example.ui.ImageGenState
import com.example.ui.isBusy
import com.example.ui.components.ForgeCard
import com.example.ui.components.GenOutputPanel
import com.example.ui.components.StatusPill
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private val IMAGE_TEMPLATES = listOf(
    "Cyber Hero" to "Neon cyberpunk explorer overlooking a rain-soaked megacity, rim lighting, ultra crisp mobile wallpaper",
    "Game Asset" to "Isometric low-poly floating island castle with crystal waterfall, clean dark background, game key art",
    "Product Shot" to "Minimalist matte-black wireless earbuds on wet obsidian slate, soft cyan studio reflection",
    "App Icon" to "Clean geometric glowing phoenix emblem on dark obsidian gradient, symmetrical modern vector icon style"
)

private val GAME_TEMPLATES = listOf(
    "Space Dodge" to "Retro neon space dodge arcade game with thumb drag ship control, escalating asteroids, shield pickup, score HUD, and instant restart",
    "Brick Breaker" to "Neon brick breaker with smooth touch paddle, combo multiplier, particle bursts, and 3 levels",
    "Tap Runner" to "Minimalist endless runner with single-tap jump/double-jump, parallax skyline, speed ramp, and local best score"
)

private val WEB_TEMPLATES = listOf(
    "Focus Timer" to "Pomodoro focus timer web app with circular SVG progress ring, 25/5/15 presets, and session history log",
    "Habit Grid" to "Lightweight mobile habit tracker with daily checkboxes, streak counter, and localStorage persistence",
    "Color Studio" to "Hex/RGB palette generator with 1-tap copy swatches, contrast ratio checker, and dark/light preview card"
)

private val AUDIO_TEMPLATES = listOf(
    "App Intro" to "Welcome to Forge Studio — turn a single prompt into games, apps, music, and storyboards right on your phone.",
    "Podcast Duo" to "A lively 30-second intro banter between two tech hosts reviewing a new indie mobile game built with AI.",
    "Synthwave" to "Energetic 118 BPM retro synthwave night-drive melody in A minor with soaring arpeggio",
    "Ambient RPG" to "Calm 84 BPM crystal cave ambient melody in D Dorian for a fantasy indie game"
)

private val VIDEO_TEMPLATES = listOf(
    "Drone Teaser" to "20-second cinematic teaser revealing a sleek matte-black autonomous drone launching at misty dawn",
    "Game Trailer" to "15-second vertical 9:16 mobile game launch trailer with punchy action cuts, neon title reveal, and call to action",
    "Brand Reel" to "30-second minimalist coffee roaster story from green beans to espresso pour, warm rim light"
)

@Composable
fun CreateScreen(
    viewModel: ForgeViewModel,
    contentPadding: PaddingValues
) {
    val subTab by viewModel.activeCreateSubTab.collectAsStateWithLifecycle()
    val tabs = listOf("Image", "Web/Game", "Audio", "Video")

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .padding(
                top = contentPadding.calculateTopPadding(),
                bottom = contentPadding.calculateBottomPadding()
            )
    ) {
        PrimaryTabRow(selectedTabIndex = subTab, containerColor = MaterialTheme.colorScheme.surface) {
            tabs.forEachIndexed { idx, title ->
                Tab(
                    selected = subTab == idx,
                    onClick = { viewModel.setCreateSubTab(idx) },
                    text = { Text(title, maxLines = 1) },
                    modifier = Modifier.testTag("create_tab_$idx")
                )
            }
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            item(key = "create_active_lab_$subTab") {
                Box(modifier = Modifier.widthIn(max = 760.dp)) {
                    when (subTab) {
                        0 -> ImageLabSection(viewModel)
                        1 -> WebGameLabSection(viewModel)
                        2 -> AudioMusicLabSection(viewModel)
                        else -> VideoLabSection(viewModel)
                    }
                }
            }
        }
    }
}

@Composable
private fun PromptTemplateStrip(
    templates: List<Pair<String, String>>,
    onPick: (String) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        templates.forEach { (label, text) ->
            AssistChip(
                onClick = { onPick(text) },
                label = { Text(label, maxLines = 1) }
            )
        }
    }
}

@Composable
private fun ImageLabSection(viewModel: ForgeViewModel) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val imageState by viewModel.imageGenState.collectAsStateWithLifecycle()
    val visualTier by viewModel.visualTier.collectAsStateWithLifecycle()
    val selectedPresetKey by viewModel.selectedPresetKey.collectAsStateWithLifecycle()

    var prompt by remember { mutableStateOf("") }
    var aspectRatio by remember { mutableStateOf("16:9") }
    var size by remember { mutableStateOf("1K") }
    var proModel by remember { mutableStateOf(false) }
    var refUri by remember { mutableStateOf<Uri?>(null) }
    var showPromptPreview by remember { mutableStateOf(false) }
    var fullscreenBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var selectedStyle by remember { mutableStateOf(ArtStylePreset.PHOTOREAL) }
    var selectedRole by remember { mutableStateOf(AssetRole.SCENE) }
    var selectedDir by remember { mutableStateOf(Direction8.SE) }
    var selectedAngle by remember { mutableStateOf(CameraAngle.EYE_LEVEL) }
    var variationSeed by remember { mutableLongStateOf(101L) }

    val ratios = listOf("1:1", "2:3", "3:2", "3:4", "4:3", "9:16", "16:9", "21:9")
    val sizes = listOf("1K", "2K", "4K")

    val pickRef = rememberLauncherForActivityResult(
        ActivityResultContracts.PickVisualMedia()
    ) { uri -> refUri = uri }

    val saveLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("image/png")
    ) { destUri ->
        val bmp = (imageState as? ImageGenState.Success)?.bitmap
        if (destUri != null && bmp != null) {
            scope.launch(Dispatchers.IO) {
                val ok = runCatching {
                    val stream = context.contentResolver.openOutputStream(destUri)
                        ?: return@runCatching false
                    stream.use { out ->
                        bmp.compress(Bitmap.CompressFormat.PNG, 100, out)
                    }
                }.getOrDefault(false)
                withContext(Dispatchers.Main) {
                    viewModel.showToast(if (ok) "Saved image PNG" else "Failed to save PNG")
                }
            }
        }
    }

    val optimizedPreview = remember(prompt, visualTier, selectedPresetKey, showPromptPreview, selectedStyle, selectedRole, selectedDir, selectedAngle, variationSeed) {
        if (!showPromptPreview || prompt.isBlank()) null
        else PromptCraftEngine.buildImagePrompt(
            userPrompt = prompt.trim(),
            style = selectedStyle,
            role = selectedRole,
            direction = selectedDir,
            angle = selectedAngle,
            tier = visualTier,
            presetTags = viewModel.activeTags(),
            seed = variationSeed,
            includeNegative = true
        )
    }

    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        ForgeCard {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text("Image Studio", style = MaterialTheme.typography.titleLarge)
                    Text(
                        text = if (proModel) "Pro Image Quality" else "Fast Image Engine",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Pro", style = MaterialTheme.typography.labelMedium)
                    Switch(checked = proModel, onCheckedChange = { proModel = it })
                }
            }
            Spacer(modifier = Modifier.height(6.dp))
            StatusPill(
                icon = Icons.Rounded.Speed,
                label = "${selectedStyle.label} · ${selectedRole.label} · ${if (selectedRole == AssetRole.SPRITE_SHEET_8DIR) "All 8" else selectedDir.label} · ${selectedAngle.label}",
                tint = MaterialTheme.colorScheme.tertiary
            )
            Spacer(modifier = Modifier.height(8.dp))
            Text("Templates", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(modifier = Modifier.height(4.dp))
            PromptTemplateStrip(IMAGE_TEMPLATES) { prompt = it }

            Spacer(modifier = Modifier.height(8.dp))
            OutlinedTextField(
                value = prompt,
                onValueChange = { prompt = it },
                label = { Text("Describe your scene, character, or asset") },
                placeholder = { Text("Cyberpunk samurai in rain, crisp silhouette") },
                minLines = 3,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("image_prompt_input")
            )

            Spacer(modifier = Modifier.height(8.dp))
            Text("Style", style = MaterialTheme.typography.labelLarge)
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                ArtStylePreset.entries.forEach { st ->
                    FilterChip(
                        selected = selectedStyle == st,
                        onClick = { selectedStyle = st },
                        label = { Text(st.label, maxLines = 1) },
                        modifier = Modifier.testTag("style_chip_${st.id}")
                    )
                }
            }

            Spacer(modifier = Modifier.height(6.dp))
            Text("Asset Type", style = MaterialTheme.typography.labelLarge)
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                AssetRole.entries.forEach { role ->
                    FilterChip(
                        selected = selectedRole == role,
                        onClick = {
                            selectedRole = role
                            if (role == AssetRole.SPRITE_SHEET_8DIR) selectedDir = Direction8.ALL_8
                        },
                        label = { Text(role.label, maxLines = 1) },
                        modifier = Modifier.testTag("role_chip_${role.id}")
                    )
                }
            }

            Spacer(modifier = Modifier.height(6.dp))
            Text("Direction (8-Way Pose)", style = MaterialTheme.typography.labelLarge)
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Direction8.entries.forEach { dir ->
                    FilterChip(
                        selected = (if (selectedRole == AssetRole.SPRITE_SHEET_8DIR) Direction8.ALL_8 else selectedDir) == dir,
                        onClick = {
                            selectedDir = dir
                            if (dir == Direction8.ALL_8) selectedRole = AssetRole.SPRITE_SHEET_8DIR
                        },
                        label = { Text(dir.label, maxLines = 1) },
                        modifier = Modifier.testTag("dir_chip_${dir.id}")
                    )
                }
            }

            Spacer(modifier = Modifier.height(6.dp))
            Text("Camera Angle", style = MaterialTheme.typography.labelLarge)
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                CameraAngle.entries.forEach { angle ->
                    FilterChip(
                        selected = selectedAngle == angle,
                        onClick = { selectedAngle = angle },
                        label = { Text(angle.label, maxLines = 1) },
                        modifier = Modifier.testTag("angle_chip_${angle.id}")
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                TextButton(
                    onClick = {
                        variationSeed = PromptCraftEngine.nextVariationSeed("ui_shuffle", prompt)
                        viewModel.showToast("New creative variation ready")
                    },
                    modifier = Modifier
                        .height(48.dp)
                        .testTag("image_shuffle_button")
                ) {
                    Icon(Icons.Rounded.Shuffle, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("New Variation")
                }
                TextButton(
                    onClick = { showPromptPreview = !showPromptPreview },
                    modifier = Modifier.height(48.dp)
                ) {
                    Icon(Icons.Rounded.Visibility, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(if (showPromptPreview) "Hide Details" else "Preview Details")
                }
            }
            AnimatedVisibility(visible = optimizedPreview != null) {
                optimizedPreview?.let { sel ->
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 8.dp)
                    ) {
                        Column(modifier = Modifier.padding(10.dp)) {
                            Text(
                                text = "Prepared Prompt · ${sel.variation.timeOfDay}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.tertiary
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(text = sel.fullPrompt, style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
            }

            Text("Aspect Ratio", style = MaterialTheme.typography.labelLarge)
            Spacer(modifier = Modifier.height(4.dp))
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                ratios.forEach { r ->
                    FilterChip(
                        selected = aspectRatio == r,
                        onClick = { aspectRatio = r },
                        label = { Text(r) }
                    )
                }
            }

            Spacer(modifier = Modifier.height(8.dp))
            Text("Resolution", style = MaterialTheme.typography.labelLarge)
            Spacer(modifier = Modifier.height(4.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                sizes.forEach { s ->
                    FilterChip(
                        selected = size == s,
                        onClick = { size = s },
                        label = { Text(s) }
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedButton(
                    onClick = {
                        pickRef.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                    },
                    modifier = Modifier.height(48.dp)
                ) {
                    Icon(Icons.Rounded.Image, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(if (refUri == null) "Upload Ref Photo" else "Change Photo")
                }
                if (refUri != null) {
                    AssistChip(
                        onClick = { refUri = null },
                        label = { Text("Clear") },
                        trailingIcon = { Icon(Icons.Rounded.Close, contentDescription = "Remove", modifier = Modifier.size(16.dp)) }
                    )
                }
            }

            Spacer(modifier = Modifier.height(12.dp))
            Button(
                onClick = {
                    val runSeed = PromptCraftEngine.nextVariationSeed("image_ui", prompt)
                    variationSeed = runSeed
                    viewModel.generateImage(
                        prompt = prompt,
                        aspectRatio = aspectRatio,
                        size = size,
                        referenceUri = refUri,
                        proModel = proModel,
                        style = selectedStyle,
                        role = selectedRole,
                        direction = selectedDir,
                        angle = selectedAngle,
                        variationSeed = runSeed
                    )
                },
                enabled = imageState !is ImageGenState.Loading,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
                    .testTag("generate_image_button")
            ) {
                Icon(Icons.Rounded.AutoAwesome, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text("Generate $size ${if (selectedRole == AssetRole.SPRITE_SHEET_8DIR) "8-Dir Sheet" else "Image"}")
            }
            Spacer(modifier = Modifier.height(8.dp))
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(
                    onClick = {
                        val runSeed = PromptCraftEngine.nextVariationSeed("loomis_ui", prompt)
                        variationSeed = runSeed
                        viewModel.generateOfflineLoomisSheet(prompt, selectedAngle, runSeed)
                    },
                    enabled = imageState !is ImageGenState.Loading,
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("generate_offline_loomis_button")
                ) {
                    Icon(Icons.Rounded.GridView, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("8-Dir Guide", maxLines = 1)
                }
                OutlinedButton(
                    onClick = {
                        val runSeed = PromptCraftEngine.nextVariationSeed("texture_ui", prompt)
                        variationSeed = runSeed
                        viewModel.generateOfflineTextureSheet(prompt, runSeed)
                    },
                    enabled = imageState !is ImageGenState.Loading,
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("generate_offline_texture_button")
                ) {
                    Icon(Icons.Rounded.Texture, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("PBR Texture", maxLines = 1)
                }
            }
        }

        when (val st = imageState) {
            is ImageGenState.Idle -> Unit
            is ImageGenState.Loading -> {
                ForgeCard {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        CircularProgressIndicator()
                        Spacer(modifier = Modifier.height(10.dp))
                        Text("Synthesizing image (30–60s)…", style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }
            is ImageGenState.Success -> {
                ForgeCard {
                    Image(
                        bitmap = st.bitmap.asImageBitmap(),
                        contentDescription = st.prompt,
                        contentScale = ContentScale.Fit,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .clickable { fullscreenBitmap = st.bitmap }
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        StatusPill(
                            icon = Icons.Rounded.Image,
                            label = "${st.ratio} · ${st.size}",
                            tint = MaterialTheme.colorScheme.tertiary
                        )
                        Spacer(modifier = Modifier.weight(1f))
                        IconButton(onClick = { fullscreenBitmap = st.bitmap }) {
                            Icon(Icons.Rounded.Fullscreen, contentDescription = "Fullscreen preview")
                        }
                        OutlinedButton(
                            onClick = { saveLauncher.launch("forge-${System.currentTimeMillis()}.png") },
                            modifier = Modifier.height(48.dp)
                        ) {
                            Icon(Icons.Rounded.Download, contentDescription = "Download PNG", modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Save PNG")
                        }
                    }
                }
            }
            is ImageGenState.Error -> {
                ForgeCard(borderColor = MaterialTheme.colorScheme.error) {
                    Text(
                        text = st.message,
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            }
        }
    }

    fullscreenBitmap?.let { bmp ->
        Dialog(
            onDismissRequest = { fullscreenBitmap = null },
            properties = DialogProperties(usePlatformDefaultWidth = false)
        ) {
            Surface(
                modifier = Modifier
                    .fillMaxSize()
                    .statusBarsPadding()
                    .navigationBarsPadding(),
                color = MaterialTheme.colorScheme.background
            ) {
                Box(modifier = Modifier.fillMaxSize()) {
                    Image(
                        bitmap = bmp.asImageBitmap(),
                        contentDescription = "Fullscreen generated image",
                        contentScale = ContentScale.Fit,
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(12.dp)
                    )
                    IconButton(
                        onClick = { fullscreenBitmap = null },
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(12.dp)
                    ) {
                        Icon(Icons.Rounded.Close, contentDescription = "Close preview")
                    }
                }
            }
        }
    }
}

@Composable
private fun WebGameLabSection(viewModel: ForgeViewModel) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val state by viewModel.webGenState.collectAsStateWithLifecycle()
    val visualTier by viewModel.visualTier.collectAsStateWithLifecycle()
    var prompt by remember { mutableStateOf("") }
    var isGame by remember { mutableStateOf(true) }
    var selectedGenre by remember { mutableStateOf(GameGenre.ARCADE) }

    val uploadHtmlLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                WorkspaceBundleIo.readTextFromUri(context, uri)
                    .onSuccess { (name, content) ->
                        viewModel.openPreview(name, content)
                        viewModel.importFileIntoCodex(name, content)
                    }
                    .onFailure { viewModel.showToast(it.localizedMessage ?: "Failed to open HTML file") }
            }
        }
    }

    val saveHtmlLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("text/html")
    ) { uri ->
        val html = (state as? GenState.Success)?.text
        if (uri != null && html != null) {
            scope.launch {
                WorkspaceBundleIo.writeTextToUri(context, uri, html)
                    .onSuccess { viewModel.showToast("Saved HTML file") }
                    .onFailure { viewModel.showToast("Failed to save HTML") }
            }
        }
    }

    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        ForgeCard {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Web & Game Builder", style = MaterialTheme.typography.titleLarge)
                IconButton(
                    onClick = { uploadHtmlLauncher.launch(arrayOf("text/html", "text/plain")) },
                    modifier = Modifier.testTag("web_upload_html_button")
                ) {
                    Icon(Icons.Rounded.UploadFile, contentDescription = "Upload HTML to preview & edit")
                }
            }
            Text(
                text = "Generate single-file HTML5 apps or playable arcade games with live WebView preview.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(6.dp))
            StatusPill(
                icon = Icons.Rounded.Speed,
                label = "${visualTier.label} mobile profile · 60fps target",
                tint = MaterialTheme.colorScheme.tertiary
            )
            Spacer(modifier = Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(selected = isGame, onClick = { isGame = true }, label = { Text("HTML5 Game") })
                FilterChip(selected = !isGame, onClick = { isGame = false }, label = { Text("Web App") })
            }
            if (isGame) {
                Spacer(modifier = Modifier.height(6.dp))
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    GameGenre.entries.forEach { genre ->
                        FilterChip(
                            selected = selectedGenre == genre,
                            onClick = { selectedGenre = genre },
                            label = { Text(genre.label, maxLines = 1) },
                            modifier = Modifier.testTag("genre_chip_${genre.id}")
                        )
                    }
                }
            }
            Spacer(modifier = Modifier.height(8.dp))
            PromptTemplateStrip(if (isGame) GAME_TEMPLATES else WEB_TEMPLATES) { prompt = it }
            Spacer(modifier = Modifier.height(8.dp))
            OutlinedTextField(
                value = prompt,
                onValueChange = { prompt = it },
                label = { Text(if (isGame) "Describe your game" else "Describe your web app") },
                placeholder = {
                    Text(
                        if (isGame) "Brick breaker with neon particles, combo score, and touch paddle"
                        else "Pomodoro focus timer with visual ring and session log"
                    )
                },
                minLines = 3,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("web_game_prompt_input")
            )
            Spacer(modifier = Modifier.height(12.dp))
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = { viewModel.generateWebOrGame(prompt, isGame, selectedGenre) },
                    enabled = !state.isBusy,
                    modifier = Modifier
                        .weight(1f)
                        .height(50.dp)
                        .testTag("build_web_game_button")
                ) {
                    Icon(Icons.Rounded.AutoAwesome, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(if (isGame) "AI ${selectedGenre.label}" else "Build Web App", maxLines = 1)
                }
                if (isGame) {
                    OutlinedButton(
                        onClick = { viewModel.generateOfflineGame(prompt, selectedGenre) },
                        enabled = !state.isBusy,
                        modifier = Modifier
                            .height(50.dp)
                            .testTag("build_offline_game_button")
                    ) {
                        Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Offline", maxLines = 1)
                    }
                }
            }

            if (state is GenState.Success) {
                val html = (state as GenState.Success).text
                Spacer(modifier = Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = { viewModel.openPreview(if (isGame) "Game Preview" else "Web Preview", html) },
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                    ) {
                        Icon(Icons.Rounded.PlayArrow, contentDescription = "Run preview")
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Preview")
                    }
                    OutlinedButton(
                        onClick = { viewModel.navigateToTab(AppTab.CODEX, 0) },
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                    ) {
                        Icon(Icons.Rounded.Edit, contentDescription = "Edit in Codex")
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Codex")
                    }
                    IconButton(onClick = { saveHtmlLauncher.launch("forge-app.html") }) {
                        Icon(Icons.Rounded.Download, contentDescription = "Download HTML")
                    }
                }
            }
        }

        GenOutputPanel(state = state, title = "HTML5 Build", useMonospace = true)
    }
}

@Composable
private fun AudioMusicLabSection(viewModel: ForgeViewModel) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val state by viewModel.audioGenState.collectAsStateWithLifecycle()
    val score by viewModel.musicScore.collectAsStateWithLifecycle()
    val isPlaying by viewModel.isPlayingMusic.collectAsStateWithLifecycle()

    var input by remember { mutableStateOf("") }
    var rate by remember { mutableFloatStateOf(1.0f) }
    var pitch by remember { mutableFloatStateOf(1.0f) }
    var twoSpeaker by remember { mutableStateOf(false) }

    val audioPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.GetContent()
    ) { uri ->
        if (uri != null) viewModel.transcribeAudioFile(uri)
    }

    val saveWavLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("audio/wav")
    ) { uri ->
        if (uri != null) {
            scope.launch(Dispatchers.IO) {
                val res = runCatchingPreservingCancellation {
                    val stream = context.contentResolver.openOutputStream(uri)
                        ?: throw IllegalStateException("Could not open output stream")
                    stream.use { out ->
                        viewModel.exportMusicWav(out).getOrThrow()
                    }
                }
                withContext(Dispatchers.Main) {
                    res.onSuccess { viewModel.showToast("Saved melody as WAV") }
                        .onFailure { viewModel.showToast(it.localizedMessage ?: "Failed to export WAV") }
                }
            }
        }
    }

    val saveScriptLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("text/plain")
    ) { uri ->
        val txt = (state as? GenState.Success)?.text
        if (uri != null && txt != null) {
            scope.launch {
                WorkspaceBundleIo.writeTextToUri(context, uri, txt)
                    .onSuccess { viewModel.showToast("Saved audio output .txt") }
                    .onFailure { viewModel.showToast("Failed to save script") }
            }
        }
    }

    val speechLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        val spoken = result.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull()
        if (!spoken.isNullOrBlank()) input = spoken
    }

    val startDictation = {
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
        }
        try {
            speechLauncher.launch(intent)
        } catch (_: Exception) {
            viewModel.showToast("Voice recognizer unavailable")
        }
    }

    val micPerm = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) startDictation() else viewModel.showToast("Mic permission required")
    }

    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        ForgeCard {
            Text("Voice, TTS & Transcription", style = MaterialTheme.typography.titleLarge)
            Spacer(modifier = Modifier.height(6.dp))
            PromptTemplateStrip(AUDIO_TEMPLATES) { input = it }
            Spacer(modifier = Modifier.height(8.dp))
            OutlinedTextField(
                value = input,
                onValueChange = { input = it },
                label = { Text("Narration text, script prompt, or music mood") },
                placeholder = { Text("Warm synthwave melody for a night drive OR welcome narration") },
                minLines = 3,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("audio_input")
            )
            Spacer(modifier = Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Speed: ${"%.1f".format(rate)}x", style = MaterialTheme.typography.labelMedium)
                Slider(value = rate, onValueChange = { rate = it }, valueRange = 0.6f..1.8f, modifier = Modifier.weight(1f).padding(horizontal = 8.dp))
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Pitch: ${"%.1f".format(pitch)}x", style = MaterialTheme.typography.labelMedium)
                Slider(value = pitch, onValueChange = { pitch = it }, valueRange = 0.6f..1.5f, modifier = Modifier.weight(1f).padding(horizontal = 8.dp))
            }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Two-speaker script", style = MaterialTheme.typography.bodySmall)
                Switch(checked = twoSpeaker, onCheckedChange = { twoSpeaker = it })
            }
            Spacer(modifier = Modifier.height(8.dp))
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = { viewModel.speakText(input, rate, pitch) },
                    modifier = Modifier.weight(1f).height(48.dp)
                ) {
                    Icon(Icons.AutoMirrored.Rounded.VolumeUp, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Speak")
                }
                OutlinedButton(
                    onClick = { viewModel.stopSpeaking() },
                    modifier = Modifier.height(48.dp)
                ) {
                    Icon(Icons.Rounded.Stop, contentDescription = "Stop")
                }
                OutlinedButton(
                    onClick = { viewModel.generateTtsScript(input, twoSpeaker) },
                    enabled = !state.isBusy,
                    modifier = Modifier.weight(1f).height(48.dp)
                ) {
                    Icon(Icons.Rounded.GraphicEq, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("AI Script")
                }
            }
            Spacer(modifier = Modifier.height(8.dp))
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(
                    onClick = {
                        val ok = ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
                        if (ok) startDictation() else micPerm.launch(Manifest.permission.RECORD_AUDIO)
                    },
                    modifier = Modifier.weight(1f).height(48.dp)
                ) {
                    Icon(Icons.Rounded.Mic, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Dictate")
                }
                OutlinedButton(
                    onClick = { audioPicker.launch("audio/*") },
                    enabled = !state.isBusy,
                    modifier = Modifier.weight(1f).height(48.dp)
                ) {
                    Icon(Icons.Rounded.UploadFile, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Transcribe")
                }
            }
        }

        ForgeCard {
            Text("Music Score & Synth Lab", style = MaterialTheme.typography.titleLarge)
            Text(
                text = "Generates chords, BPM, ABC notation, plays real AudioTrack synth, and exports .WAV files.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(10.dp))
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = { viewModel.generateMusic(input.ifBlank { "Ambient cyberpunk synth motif" }) },
                    enabled = !state.isBusy,
                    modifier = Modifier.weight(1f).height(48.dp)
                ) {
                    Icon(Icons.Rounded.MusicNote, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("AI Compose", maxLines = 1)
                }
                OutlinedButton(
                    onClick = { viewModel.generateOfflineMusic(input.ifBlank { "Ambient cyberpunk synth motif" }) },
                    enabled = !state.isBusy,
                    modifier = Modifier
                        .height(48.dp)
                        .testTag("compose_offline_music_button")
                ) {
                    Icon(Icons.Rounded.Shuffle, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Offline", maxLines = 1)
                }
            }
            if (score != null) {
                Spacer(modifier = Modifier.height(8.dp))
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = { viewModel.togglePlayMusic() },
                        modifier = Modifier.weight(1f).height(48.dp)
                    ) {
                        Icon(if (isPlaying) Icons.Rounded.Stop else Icons.Rounded.PlayArrow, contentDescription = "Play melody")
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(if (isPlaying) "Stop" else "Play")
                    }
                    OutlinedButton(
                        onClick = { saveWavLauncher.launch("forge-melody.wav") },
                        modifier = Modifier.height(48.dp)
                    ) {
                        Icon(Icons.Rounded.Download, contentDescription = "Download WAV")
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("WAV")
                    }
                }
            }
            if (state is GenState.Success) {
                Spacer(modifier = Modifier.height(8.dp))
                OutlinedButton(
                    onClick = { saveScriptLauncher.launch("forge-audio-output.txt") },
                    modifier = Modifier.fillMaxWidth().height(48.dp)
                ) {
                    Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Export Output (.txt)")
                }
            }
        }

        GenOutputPanel(state = state, title = "Audio & Music Output", useMonospace = true)
    }
}

@Composable
private fun VideoLabSection(viewModel: ForgeViewModel) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val state by viewModel.videoGenState.collectAsStateWithLifecycle()
    var prompt by remember { mutableStateOf("") }
    var aspectRatio by remember { mutableStateOf("16:9") }
    var cameraAngle by remember { mutableStateOf(CameraAngle.EYE_LEVEL) }

    val videoPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            viewModel.analyzeVideo(uri, prompt)
        }
    }

    val saveStoryboardLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("text/markdown")
    ) { uri ->
        val md = (state as? GenState.Success)?.text
        if (uri != null && md != null) {
            scope.launch {
                WorkspaceBundleIo.writeTextToUri(context, uri, md)
                    .onSuccess { viewModel.showToast("Saved storyboard .md") }
                    .onFailure { viewModel.showToast("Failed to save storyboard") }
            }
        }
    }

    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        ForgeCard {
            Text("Video Analysis & Storyboard", style = MaterialTheme.typography.titleLarge)
            Text(
                text = "Analyze real clips via Photo Picker (zero storage permission) or build 16:9 / 9:16 shot-by-shot storyboards.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(6.dp))
            StatusPill(
                icon = Icons.Rounded.Speed,
                label = "5-shot storyboard · ${cameraAngle.label} anchor",
                tint = MaterialTheme.colorScheme.tertiary
            )
            Spacer(modifier = Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(selected = aspectRatio == "16:9", onClick = { aspectRatio = "16:9" }, label = { Text("16:9 Landscape") })
                FilterChip(selected = aspectRatio == "9:16", onClick = { aspectRatio = "9:16" }, label = { Text("9:16 Portrait") })
            }
            Spacer(modifier = Modifier.height(6.dp))
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                CameraAngle.entries.forEach { ang ->
                    FilterChip(
                        selected = cameraAngle == ang,
                        onClick = { cameraAngle = ang },
                        label = { Text(ang.label, maxLines = 1) }
                    )
                }
            }
            Spacer(modifier = Modifier.height(8.dp))
            PromptTemplateStrip(VIDEO_TEMPLATES) { prompt = it }
            Spacer(modifier = Modifier.height(8.dp))
            OutlinedTextField(
                value = prompt,
                onValueChange = { prompt = it },
                label = { Text("Scene concept or analysis question") },
                placeholder = { Text("30s product teaser revealing a futuristic drone at dawn") },
                minLines = 3,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("video_prompt_input")
            )
            Spacer(modifier = Modifier.height(12.dp))
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = { viewModel.generateVideoStoryboard(prompt, aspectRatio, cameraAngle) },
                    enabled = !state.isBusy,
                    modifier = Modifier.weight(1f).height(50.dp)
                ) {
                    Icon(Icons.Rounded.AutoAwesome, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Storyboard")
                }
                OutlinedButton(
                    onClick = {
                        videoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly))
                    },
                    enabled = !state.isBusy,
                    modifier = Modifier.weight(1f).height(50.dp)
                ) {
                    Icon(Icons.Rounded.VideoLibrary, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Analyze Video")
                }
            }
            if (state is GenState.Success) {
                val md = (state as GenState.Success).text
                Spacer(modifier = Modifier.height(10.dp))
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = { saveStoryboardLauncher.launch("storyboard.md") },
                        modifier = Modifier.weight(1f).height(48.dp)
                    ) {
                        Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Save .md")
                    }
                    OutlinedButton(
                        onClick = { viewModel.openTextInCodex("storyboard.md", md, "markdown") },
                        modifier = Modifier.weight(1f).height(48.dp)
                    ) {
                        Icon(Icons.Rounded.Code, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Codex")
                    }
                }
            }
        }

        GenOutputPanel(state = state, title = "Video Studio Output")
    }
}
