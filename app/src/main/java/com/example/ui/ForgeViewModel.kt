package com.example.ui

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.Uri
import android.util.Log
import androidx.core.graphics.scale
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.core.SecureKeyStore
import com.example.core.StudioPreferences
import com.example.core.diagnostics.DiagReport
import com.example.core.diagnostics.OnDeviceDiagnosticEngine
import com.example.data.AiMode
import com.example.data.BrainCategory
import com.example.data.CachedBrainItemEntity
import com.example.data.CachedConnectorEntity
import com.example.data.CachedDeployRecordEntity
import com.example.data.CachedMessageEntity
import com.example.data.CachedProjectEntity
import com.example.data.ChatRolePreset
import com.example.data.ConnectorKind
import com.example.data.DefaultChatRoles
import com.example.data.DeployTarget
import com.example.data.GitHubRepoInfo
import com.example.data.MusicScoreResult
import com.example.data.ProjectKind
import com.example.data.SyncStatus
import com.example.data.ai.AudioEngine
import com.example.data.ai.GeminiService
import com.example.data.ClonedFileEntry
import com.example.data.ClonedRepoSummary
import com.example.data.deploy.DeployTemplates
import com.example.data.github.GitHubRepoCloner
import com.example.data.EcosystemCatalog
import com.example.data.io.WorkspaceBundleIo
import com.example.data.network.IntegrationsClient
import com.example.data.network.NetworkConnectivityPolicy
import com.example.data.repository.ForgeRepository
import com.example.data.runtime.ExecutionMode
import com.example.data.runtime.ExecutionResult
import com.example.data.runtime.JsWasmSandboxRunner
import com.example.data.runtime.PolyglotRuntimeEngine
import com.example.data.runtime.RuntimeLanguage
import com.example.data.runtime.RuntimeTemplates
import com.example.data.visual.ArtStylePreset
import com.example.data.visual.AssetRole
import com.example.data.visual.CameraAngle
import com.example.data.visual.Direction8
import com.example.data.visual.GameGenre
import com.example.data.visual.ProceduralAssetEngine
import com.example.data.visual.PromptCraftEngine
import com.example.data.visual.ScenePreset
import com.example.data.visual.VisualLexiconEngine
import com.example.data.visual.VisualTier
import com.google.firebase.ai.type.content
import java.io.OutputStream
import com.example.ui.components.detectCodeLanguage
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream

sealed interface GenState {
    data object Idle : GenState
    data object Loading : GenState
    data class Streaming(val text: String) : GenState
    data class Success(val text: String) : GenState
    data class Error(val message: String) : GenState
}

val GenState.isBusy: Boolean
    get() = this is GenState.Loading || this is GenState.Streaming

sealed interface ImageGenState {
    data object Idle : ImageGenState
    data object Loading : ImageGenState
    data class Success(val bitmap: Bitmap, val prompt: String, val ratio: String, val size: String) : ImageGenState
    data class Error(val message: String) : ImageGenState
}

sealed interface RepoState {
    data object Idle : RepoState
    data object Loading : RepoState
    data class Loaded(val info: GitHubRepoInfo) : RepoState
    data class Error(val message: String) : RepoState
}

sealed interface CloneState {
    data object Idle : CloneState
    data class Cloning(val message: String) : CloneState
    data class Success(val summary: ClonedRepoSummary) : CloneState
    data class Error(val message: String) : CloneState
}

enum class AppTab(val label: String) {
    STUDIO("Studio"),
    CHAT("Chat"),
    CREATE("Create"),
    CODEX("Codex"),
    HUB("Hub")
}

enum class SubScreen {
    NONE,
    BRAIN,
    SKILLS,
    RUNTIME,
    PROVIDERS,
    PLUGINS_GITHUB
}

sealed interface RuntimeRunState {
    data object Idle : RuntimeRunState
    data class Running(val language: RuntimeLanguage) : RuntimeRunState
    data class Done(val result: ExecutionResult) : RuntimeRunState
}

data class CodexDebugRun(
    val id: Int,
    val label: String,
    val ok: Boolean,
    val exitCode: Int,
    val elapsedMs: Long
)

class ForgeViewModel(
    private val appContext: Context,
    private val userId: String,
    private val repository: ForgeRepository,
    private val gemini: GeminiService,
    private val audioEngine: AudioEngine,
    private val integrations: IntegrationsClient,
    private val cloner: GitHubRepoCloner,
    private val runtimeEngine: PolyglotRuntimeEngine,
    val preferences: StudioPreferences,
    val keyStore: SecureKeyStore
) : ViewModel() {

    val isCloudSignedIn: Boolean get() = repository.isCloudAuthorized

    companion object {
        private const val TAG = "ForgeViewModel"
        private const val MAX_INLINE_BYTES = 16 * 1024 * 1024
        private val TITLE_CLEAN_REGEX = Regex("[^A-Za-z0-9 ]")
        private val KEY_ID_REGEX = Regex("[^a-z0-9]+")
        private val VISUAL_RUNTIME_KINDS = setOf(
            ProjectKind.WEB_APP,
            ProjectKind.GAME,
            ProjectKind.MULTIMEDIA,
            ProjectKind.VIDEO_STORYBOARD
        )

        fun providerKeyId(name: String): String =
            name.lowercase().replace(KEY_ID_REGEX, "_")

        private fun formatProjectTitle(rawPrompt: String, fallback: String, maxLen: Int = 40): String =
            rawPrompt.take(maxLen).replace(TITLE_CLEAN_REGEX, "").trim().ifBlank { fallback }

        fun provideFactory(context: Context, userId: String): ViewModelProvider.Factory =
            viewModelFactory {
                initializer {
                    val app = context.applicationContext
                    ForgeViewModel(
                        appContext = app,
                        userId = userId,
                        repository = ForgeRepository(app, userId),
                        gemini = GeminiService(),
                        audioEngine = AudioEngine(app),
                        integrations = IntegrationsClient(),
                        cloner = GitHubRepoCloner(app),
                        runtimeEngine = PolyglotRuntimeEngine(app),
                        preferences = StudioPreferences(app),
                        keyStore = SecureKeyStore(app)
                    )
                }
            }

        /**
         * Pure predicate checking both INTERNET and VALIDATED network capabilities.
         */
        fun hasValidatedInternet(hasInternet: Boolean, hasValidated: Boolean): Boolean =
            NetworkConnectivityPolicy.isValidatedInternet(hasInternet = hasInternet, isValidated = hasValidated)
    }

    // --- Navigation & Shell State ---
    private val _activeTab = MutableStateFlow(AppTab.STUDIO)
    val activeTab: StateFlow<AppTab> = _activeTab.asStateFlow()

    private val _subScreen = MutableStateFlow(SubScreen.NONE)
    val subScreen: StateFlow<SubScreen> = _subScreen.asStateFlow()

    private val _activeCreateSubTab = MutableStateFlow(0) // 0=Image, 1=Web/Game, 2=Audio, 3=Video
    val activeCreateSubTab: StateFlow<Int> = _activeCreateSubTab.asStateFlow()

    private val _toastMessage = MutableStateFlow<String?>(null)
    val toastMessage: StateFlow<String?> = _toastMessage.asStateFlow()

    private val _previewHtml = MutableStateFlow<Pair<String, String>?>(null)
    val previewHtml: StateFlow<Pair<String, String>?> = _previewHtml.asStateFlow()

    // --- Preferences & QEngine Visual Lexicon v2 ---
    val darkMode: StateFlow<Boolean> = preferences.darkModeFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), true)

    val activeProviderId: StateFlow<String> = preferences.activeProviderIdFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), "firebase_ai_logic")

    val visualTier: StateFlow<VisualTier> = preferences.visualTierFlow
        .map { id -> VisualTier.entries.firstOrNull { it.id == id } ?: VisualTier.POTATO }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), VisualTier.POTATO)

    val selectedPresetKey: StateFlow<String> = preferences.selectedPresetKeyFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), "mobileGame")

    val customInstruction: StateFlow<String> = preferences.customInstructionFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), "")

    val customSandboxUrl: StateFlow<String> = preferences.sandboxUrlFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), "")

    private val _scenePresets = MutableStateFlow<List<ScenePreset>>(emptyList())
    val scenePresets: StateFlow<List<ScenePreset>> = _scenePresets.asStateFlow()

    private val _lexiconCount = MutableStateFlow(0)
    val lexiconCount: StateFlow<Int> = _lexiconCount.asStateFlow()

    private val _lexiconNegativeEnabled = MutableStateFlow(true)
    val lexiconNegativeEnabled: StateFlow<Boolean> = _lexiconNegativeEnabled.asStateFlow()

    // --- Room Offline-First Data Streams (mirrored by Firestore) ---
    val projects: StateFlow<List<CachedProjectEntity>> = repository.projectsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val messages: StateFlow<List<CachedMessageEntity>> = repository.messagesFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val brainItems: StateFlow<List<CachedBrainItemEntity>> = repository.brainItemsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val connectors: StateFlow<List<CachedConnectorEntity>> = repository.connectorsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val deployRecords: StateFlow<List<CachedDeployRecordEntity>> = repository.deployRecordsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val syncStatus: StateFlow<SyncStatus> = repository.syncStatus

    // --- Studio & Generation States ---
    private val _studioGenState = MutableStateFlow<GenState>(GenState.Idle)
    val studioGenState: StateFlow<GenState> = _studioGenState.asStateFlow()

    private val _chatGenState = MutableStateFlow<GenState>(GenState.Idle)
    val chatGenState: StateFlow<GenState> = _chatGenState.asStateFlow()

    private val _chatMode = MutableStateFlow(AiMode.BALANCED)
    val chatMode: StateFlow<AiMode> = _chatMode.asStateFlow()

    private val _selectedRole = MutableStateFlow<ChatRolePreset>(DefaultChatRoles.first())
    val selectedRole: StateFlow<ChatRolePreset> = _selectedRole.asStateFlow()

    private val _imageGenState = MutableStateFlow<ImageGenState>(ImageGenState.Idle)
    val imageGenState: StateFlow<ImageGenState> = _imageGenState.asStateFlow()

    private val _webGenState = MutableStateFlow<GenState>(GenState.Idle)
    val webGenState: StateFlow<GenState> = _webGenState.asStateFlow()

    private val _audioGenState = MutableStateFlow<GenState>(GenState.Idle)
    val audioGenState: StateFlow<GenState> = _audioGenState.asStateFlow()

    private val _musicScore = MutableStateFlow<MusicScoreResult?>(null)
    val musicScore: StateFlow<MusicScoreResult?> = _musicScore.asStateFlow()

    private val _isPlayingMusic = MutableStateFlow(false)
    val isPlayingMusic: StateFlow<Boolean> = _isPlayingMusic.asStateFlow()
    private var musicPlayJob: Job? = null

    private val _videoGenState = MutableStateFlow<GenState>(GenState.Idle)
    val videoGenState: StateFlow<GenState> = _videoGenState.asStateFlow()

    private val _skillRunState = MutableStateFlow<GenState>(GenState.Idle)
    val skillRunState: StateFlow<GenState> = _skillRunState.asStateFlow()

    // --- Codex Editor State ---
    private val _selectedProjectId = MutableStateFlow<String?>(null)
    val selectedProjectId: StateFlow<String?> = _selectedProjectId.asStateFlow()

    private val _codexTitle = MutableStateFlow("index.html")
    val codexTitle: StateFlow<String> = _codexTitle.asStateFlow()

    private val _codexCode = MutableStateFlow(
        """<!DOCTYPE html>
<html lang="en">
<head>
  <meta charset="UTF-8" />
  <meta name="viewport" content="width=device-width, initial-scale=1.0" />
  <title>Forge Studio App</title>
  <style>
    body { margin: 0; font-family: system-ui; background: #0B0E14; color: #F1F5F9; display: grid; place-items: center; min-height: 100vh; }
    .card { padding: 28px; border-radius: 20px; background: #121722; border: 1px solid #22D3EE44; text-align: center; max-width: 320px; }
    h1 { color: #22D3EE; margin-top: 0; }
    button { background: #22D3EE; color: #062028; border: 0; padding: 12px 20px; border-radius: 12px; font-weight: 700; cursor: pointer; }
  </style>
</head>
<body>
  <div class="card">
    <h1>Forge Ready</h1>
    <p>Generate a web app or game with one prompt, edit live here, and preview instantly.</p>
    <button onclick="document.getElementById('out').innerText='Sparked at '+new Date().toLocaleTimeString()">Ignite</button>
    <p id="out" style="color:#F59E0B;margin-top:14px;"></p>
  </div>
</body>
</html>"""
    )
    val codexCode: StateFlow<String> = _codexCode.asStateFlow()

    private val _codexAiState = MutableStateFlow<GenState>(GenState.Idle)
    val codexAiState: StateFlow<GenState> = _codexAiState.asStateFlow()

    // --- Integrations & Cloned Repositories State ---
    private val _repoState = MutableStateFlow<RepoState>(RepoState.Idle)
    val repoState: StateFlow<RepoState> = _repoState.asStateFlow()

    private val _cloneState = MutableStateFlow<CloneState>(CloneState.Idle)
    val cloneState: StateFlow<CloneState> = _cloneState.asStateFlow()

    private val _clonedRepos = MutableStateFlow<List<ClonedRepoSummary>>(emptyList())
    val clonedRepos: StateFlow<List<ClonedRepoSummary>> = _clonedRepos.asStateFlow()

    private val _activeClonedRepo = MutableStateFlow<ClonedRepoSummary?>(null)
    val activeClonedRepo: StateFlow<ClonedRepoSummary?> = _activeClonedRepo.asStateFlow()

    private val _clonedFiles = MutableStateFlow<List<ClonedFileEntry>>(emptyList())
    val clonedFiles: StateFlow<List<ClonedFileEntry>> = _clonedFiles.asStateFlow()

    private val _previewedRepoFile = MutableStateFlow<Pair<String, String>?>(null)
    val previewedRepoFile: StateFlow<Pair<String, String>?> = _previewedRepoFile.asStateFlow()

    private val _providerTestResult = MutableStateFlow<Map<String, String>>(emptyMap())
    val providerTestResult: StateFlow<Map<String, String>> = _providerTestResult.asStateFlow()

    private val _vaultHealth = MutableStateFlow(
        SecureKeyStore.VaultHealthSummary(
            activeAlias = "forge_studio_vault_key",
            totalEntries = 0,
            readableEntries = 0,
            unreadableEntries = 0,
            keyAvailable = false
        )
    )
    val vaultHealth: StateFlow<SecureKeyStore.VaultHealthSummary> = _vaultHealth.asStateFlow()

    private val _vaultBusy = MutableStateFlow(false)
    val vaultBusy: StateFlow<Boolean> = _vaultBusy.asStateFlow()

    private val _diagRunning = MutableStateFlow(false)
    val diagRunning: StateFlow<Boolean> = _diagRunning.asStateFlow()

    private val _diagProgress = MutableStateFlow(0 to 22)
    val diagProgress: StateFlow<Pair<Int, Int>> = _diagProgress.asStateFlow()

    private val _diagLabel = MutableStateFlow("")
    val diagLabel: StateFlow<String> = _diagLabel.asStateFlow()

    private val _diagReport = MutableStateFlow<DiagReport?>(null)
    val diagReport: StateFlow<DiagReport?> = _diagReport.asStateFlow()

    // --- Polyglot Runtime Lab State (Node.js, Python, Lua, Go, Rust, WASM, C, Blood, Mungil) ---
    private val _runtimeLanguage = MutableStateFlow(RuntimeLanguage.NODE_JS)
    val runtimeLanguage: StateFlow<RuntimeLanguage> = _runtimeLanguage.asStateFlow()

    private val _runtimeMode = MutableStateFlow(ExecutionMode.AUTO)
    val runtimeMode: StateFlow<ExecutionMode> = _runtimeMode.asStateFlow()

    private val _runtimeCode = MutableStateFlow(RuntimeTemplates.starterCode(RuntimeLanguage.NODE_JS))
    val runtimeCode: StateFlow<String> = _runtimeCode.asStateFlow()

    private val _runtimeStdin = MutableStateFlow("")
    val runtimeStdin: StateFlow<String> = _runtimeStdin.asStateFlow()

    private val _runtimeState = MutableStateFlow<RuntimeRunState>(RuntimeRunState.Idle)
    val runtimeState: StateFlow<RuntimeRunState> = _runtimeState.asStateFlow()

    private val _codexRunState = MutableStateFlow<RuntimeRunState>(RuntimeRunState.Idle)
    val codexRunState: StateFlow<RuntimeRunState> = _codexRunState.asStateFlow()

    private val _codexSandboxHistory = MutableStateFlow<List<CodexDebugRun>>(emptyList())
    val codexSandboxHistory: StateFlow<List<CodexDebugRun>> = _codexSandboxHistory.asStateFlow()

    private var codexRunJob: Job? = null
    private var diagJob: Job? = null
    private var codexRunCounter: Int = 0
    private var syncJob: Job? = null
    private val listenerJobs = mutableListOf<Job>()
    private var networkCallback: ConnectivityManager.NetworkCallback? = null
    private val connectivityManager: ConnectivityManager? =
        appContext.getSystemService(ConnectivityManager::class.java)

    init {
        viewModelScope.launch {
            runCatching { VisualLexiconEngine.ensureLoaded(appContext) }
            _scenePresets.value = VisualLexiconEngine.presets
            _lexiconCount.value = VisualLexiconEngine.terms.size
        }
        viewModelScope.launch { refreshClonedRepos() }
        startCloudListeners()
        registerReconnectObserver()
    }

    private fun registerReconnectObserver() {
        val cm = connectivityManager ?: return
        if (!repository.isCloudAuthorized || networkCallback != null) return
        val callback = object : ConnectivityManager.NetworkCallback() {
            override fun onCapabilitiesChanged(network: Network, capabilities: NetworkCapabilities) {
                if (NetworkConnectivityPolicy.isValidatedInternet(capabilities)) {
                    triggerCloudSync(showToast = false)
                }
            }
        }
        runCatching {
            cm.registerDefaultNetworkCallback(callback)
            networkCallback = callback
        }
    }

    private fun stopCloudListeners() {
        listenerJobs.forEach { it.cancel() }
        listenerJobs.clear()
    }

    private fun startCloudListeners() {
        stopCloudListeners()
        if (repository.isCloudAuthorized) {
            listenerJobs += viewModelScope.launch { repository.syncProjectsFromCloud().collect {} }
            listenerJobs += viewModelScope.launch { repository.syncMessagesFromCloud().collect {} }
            listenerJobs += viewModelScope.launch { repository.syncBrainFromCloud().collect {} }
            listenerJobs += viewModelScope.launch { repository.syncConnectorsFromCloud().collect {} }
            listenerJobs += viewModelScope.launch { repository.syncDeployRecordsFromCloud().collect {} }
        }
        viewModelScope.launch {
            kotlinx.coroutines.delay(900)
            val existingEndpoints = connectors.value.map { it.endpointOrRepo }.toSet()
            repository.seedDefaultPluginsIfNeeded(existingEndpoints)
        }
    }

    fun navigateToTab(tab: AppTab, subTab: Int? = null) {
        _subScreen.value = SubScreen.NONE
        _activeTab.value = tab
        if (tab == AppTab.CREATE && subTab != null) _activeCreateSubTab.value = subTab
    }

    fun openSubScreen(screen: SubScreen) { _subScreen.value = screen }
    fun closeSubScreen() { _subScreen.value = SubScreen.NONE }

    fun setCreateSubTab(idx: Int) { _activeCreateSubTab.value = idx }
    fun setChatMode(mode: AiMode) { _chatMode.value = mode }
    fun setChatRole(role: ChatRolePreset) { _selectedRole.value = role }
    fun consumeToast() { _toastMessage.value = null }
    fun showToast(msg: String) { _toastMessage.value = msg }
    fun openPreview(title: String, html: String) {
        if (!isPluginEnabled(EcosystemCatalog.PLUGIN_WEBVIEW_PREVIEW)) {
            _toastMessage.value = "WebView Sandbox plugin is disabled. Re-enable it in Plugins."
            return
        }
        _previewHtml.value = title to html
    }
    fun closePreview() { _previewHtml.value = null }

    fun canUseSafBundle(): Boolean {
        if (!isPluginEnabled(EcosystemCatalog.PLUGIN_SAF_BUNDLE)) {
            _toastMessage.value = "SAF Export plugin is disabled. Re-enable it in Plugins."
            return false
        }
        return true
    }

    fun openPluginTarget(endpoint: String) {
        when (endpoint) {
            EcosystemCatalog.PLUGIN_GOOGLE_SEARCH -> {
                _chatMode.value = AiMode.SEARCH
                navigateToTab(AppTab.CHAT)
            }
            EcosystemCatalog.PLUGIN_WEBVIEW_PREVIEW -> navigateToTab(AppTab.CREATE, 1)
            EcosystemCatalog.PLUGIN_AUTO_BRAIN -> openSubScreen(SubScreen.BRAIN)
            EcosystemCatalog.PLUGIN_SAF_BUNDLE -> navigateToTab(AppTab.HUB)
            EcosystemCatalog.PLUGIN_LOCAL_V8_WASM -> {
                selectRuntimeLanguage(RuntimeLanguage.NODE_JS)
                openSubScreen(SubScreen.RUNTIME)
            }
            EcosystemCatalog.PLUGIN_LOCAL_MICRO_ENGINES -> {
                selectRuntimeLanguage(RuntimeLanguage.LUA)
                openSubScreen(SubScreen.RUNTIME)
            }
            EcosystemCatalog.PLUGIN_WANDBOX_CLOUD -> {
                selectRuntimeLanguage(RuntimeLanguage.RUST)
                setRuntimeMode(ExecutionMode.CLOUD_SANDBOX)
                openSubScreen(SubScreen.RUNTIME)
            }
            EcosystemCatalog.PLUGIN_GITHUB_CLONER -> openSubScreen(SubScreen.PLUGINS_GITHUB)
        }
    }

    fun enableAllCorePlugins() {
        viewModelScope.launch {
            var enabledCount = 0
            connectors.value.filter { !it.enabled && EcosystemCatalog.isBuiltInEndpoint(it.endpointOrRepo) }.forEach { item ->
                repository.toggleConnector(item)
                enabledCount++
            }
            val existingEndpoints = connectors.value.map { it.endpointOrRepo }.toSet()
            repository.seedDefaultPluginsIfNeeded(existingEndpoints)
            _toastMessage.value = if (enabledCount > 0) {
                "Re-enabled $enabledCount core plugin(s)"
            } else {
                "All core plugins are already active"
            }
        }
    }

    fun setVisualTier(tier: VisualTier) {
        viewModelScope.launch {
            preferences.setVisualTier(tier.id)
            _toastMessage.value = "QEngine tier: ${tier.label} (GPU budget ${tier.gpuBudget})"
        }
    }

    fun selectScenePreset(presetKey: String) {
        viewModelScope.launch { preferences.setSelectedPresetKey(presetKey) }
    }

    fun toggleLexiconNegative() {
        _lexiconNegativeEnabled.value = !_lexiconNegativeEnabled.value
    }

    fun setCustomInstruction(instruction: String) {
        viewModelScope.launch {
            preferences.setCustomInstruction(instruction.trim())
            _toastMessage.value = "Pinned custom instruction saved"
        }
    }

    fun setActiveProvider(providerId: String) {
        viewModelScope.launch {
            preferences.setActiveProvider(providerId)
            _toastMessage.value = if (providerId == "firebase_ai_logic") {
                "Using built-in Firebase AI Logic"
            } else {
                "Selected custom provider profile"
            }
        }
    }

    fun activeTags(): List<String> {
        val preset = _scenePresets.value.firstOrNull { it.key == selectedPresetKey.value }
        return preset?.tags ?: listOf("mobile", "game")
    }

    fun buildQEngineProfileJson(): String =
        VisualLexiconEngine.buildExportProfileJson(visualTier.value, activeTags())

    private fun buildAiContextBlock(includeVisualRuntime: Boolean, query: String = ""): String = buildString {
        val pinned = customInstruction.value.trim()
        if (pinned.isNotBlank()) {
            append("\n[User Custom Instruction]\n$pinned\n")
        }
        if (isPluginEnabled(EcosystemCatalog.PLUGIN_AUTO_BRAIN)) {
            append(gemini.buildBrainInjection(brainItems.value, query = query))
        }
        if (includeVisualRuntime && VisualLexiconEngine.terms.isNotEmpty()) {
            val tags = PromptCraftEngine.inferTagsFromPrompt(query, activeTags())
            append(VisualLexiconEngine.formatRuntimeContextForAi(visualTier.value, tags))
        }
    }

    fun toggleDarkMode() {
        viewModelScope.launch {
            preferences.setDarkMode(!darkMode.value)
        }
    }

    fun forceCloudSync() = triggerCloudSync(showToast = true)

    private fun triggerCloudSync(showToast: Boolean) {
        if (syncJob?.isActive == true) return
        syncJob = viewModelScope.launch {
            val res = repository.pushPendingToCloud()
            if (showToast) {
                res.onSuccess { count ->
                    val remainingErr = syncStatus.value.lastError
                    _toastMessage.value = when {
                        remainingErr != null -> remainingErr
                        count > 0 -> "Synced $count pending item(s)"
                        else -> "Cloud is up to date"
                    }
                }.onFailure { err ->
                    _toastMessage.value = err.localizedMessage ?: "Offline — changes safely queued locally"
                }
            }
        }
    }

    // --- Unified One-Prompt Forge ---
    fun runUnifiedForge(prompt: String, kind: ProjectKind) {
        if (_studioGenState.value.isBusy) return
        val clean = prompt.trim()
        if (clean.isEmpty()) {
            _toastMessage.value = "Enter a prompt to forge"
            return
        }
        viewModelScope.launch {
            _studioGenState.value = GenState.Loading
            try {
                val brainCtx = buildAiContextBlock(
                    includeVisualRuntime = kind in VISUAL_RUNTIME_KINDS,
                    query = clean
                )
                val seed = PromptCraftEngine.nextVariationSeed("studio_${kind.name}", clean)
                val instruction = when (kind) {
                    ProjectKind.GAME -> PromptCraftEngine.buildWebGameInstruction(clean, isGame = true, genre = GameGenre.ARCADE, tier = visualTier.value, seed = seed, brainContext = brainCtx)
                    ProjectKind.WEB_APP -> PromptCraftEngine.buildWebGameInstruction(clean, isGame = false, genre = GameGenre.ARCADE, tier = visualTier.value, seed = seed, brainContext = brainCtx)
                    ProjectKind.MULTIMEDIA -> {
                        val crafted = PromptCraftEngine.buildImagePrompt(
                            userPrompt = clean,
                            style = ArtStylePreset.PHOTOREAL,
                            role = AssetRole.SCENE,
                            direction = Direction8.SE,
                            angle = CameraAngle.EYE_LEVEL,
                            tier = visualTier.value,
                            presetTags = activeTags(),
                            seed = seed,
                            includeNegative = _lexiconNegativeEnabled.value
                        )
                        "Generate a cohesive multimedia blueprint: concept, key-art prompt (${crafted.fullPrompt}), audio/music mood & SFX cues, short voiceover script, and a clean responsive HTML showcase card.$brainCtx"
                    }
                    ProjectKind.VIDEO_STORYBOARD -> {
                        val crafted = PromptCraftEngine.buildImagePrompt(
                            userPrompt = clean,
                            style = ArtStylePreset.PHOTOREAL,
                            role = AssetRole.SCENE,
                            direction = Direction8.SE,
                            angle = CameraAngle.EYE_LEVEL,
                            tier = visualTier.value,
                            presetTags = activeTags(),
                            seed = seed,
                            includeNegative = _lexiconNegativeEnabled.value,
                            budgetChars = 900
                        )
                        PromptCraftEngine.buildStoryboardInstruction(
                            prompt = clean,
                            aspectRatio = "16:9",
                            angle = CameraAngle.EYE_LEVEL,
                            tier = visualTier.value,
                            visualPrompt = crafted.fullPrompt,
                            negativePrompt = crafted.negativePrompt,
                            seed = seed,
                            brainContext = brainCtx
                        )
                    }
                    ProjectKind.AUDIO -> PromptCraftEngine.buildAudioScriptInstruction(clean, twoSpeaker = false, seed = seed, brainContext = brainCtx)
                    else -> PromptCraftEngine.buildCodeInstruction(clean, language = "source", tier = visualTier.value, seed = seed, brainContext = brainCtx)
                }

                val (result, modelUsed) = runTextPrompt(clean, instruction) { partial ->
                    _studioGenState.value = GenState.Streaming(partial)
                }
                if (result.isBlank()) {
                    _studioGenState.value = GenState.Error("Empty response received.")
                    return@launch
                }
                val isHtmlKind = kind == ProjectKind.WEB_APP || kind == ProjectKind.GAME
                val finalCode = if (isHtmlKind) DeployTemplates.extractHtmlBlock(result) else result
                val title = formatProjectTitle(clean, kind.label)
                saveAndFocusProject(
                    title = title,
                    kind = kind,
                    prompt = clean,
                    code = finalCode,
                    language = if (isHtmlKind) "html" else "markdown",
                    modelName = modelUsed,
                    tags = listOf(kind.label.lowercase())
                )
                _studioGenState.value = GenState.Success(finalCode)
                _toastMessage.value = "Saved '$title' to Studio & Codex"
            } catch (e: TimeoutCancellationException) {
                _studioGenState.value = GenState.Error("Request timed out. Please retry.")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Unified forge failed", e)
                _studioGenState.value = GenState.Error(gemini.formatErrorMessage(e, "Generation failed."))
            }
        }
    }

    private data class ActiveProviderConfig(
        val connector: CachedConnectorEntity,
        val apiKey: String?,
        val modelBadge: String
    )

    private suspend fun resolveActiveProvider(): ActiveProviderConfig? {
        val activeId = activeProviderId.value
        if (activeId == "firebase_ai_logic") return null
        val conn = connectors.value.firstOrNull {
            it.id == activeId && it.kind == ConnectorKind.PROVIDER.name && it.enabled
        } ?: return null
        val model = conn.modelId.trim()
        if (model.isEmpty()) return null
        val key = withContext(Dispatchers.IO) { keyStore.getKey(providerKeyId(conn.name)) }
        return ActiveProviderConfig(
            connector = conn,
            apiKey = key,
            modelBadge = "${conn.name}: $model"
        )
    }

    private suspend fun saveAndFocusProject(
        title: String,
        kind: ProjectKind,
        prompt: String,
        code: String,
        language: String,
        modelName: String,
        tags: List<String>
    ) {
        repository.saveProject(
            title = title,
            kind = kind,
            prompt = prompt,
            code = code,
            language = language,
            modelName = modelName,
            tags = tags
        ).onSuccess { id ->
            _selectedProjectId.value = id
            _codexTitle.value = title
            _codexCode.value = code
        }
    }

    private suspend fun runTextPrompt(
        prompt: String,
        instructions: String? = null,
        useSearch: Boolean = false,
        onPartial: (String) -> Unit
    ): Pair<String, String> {
        val custom = if (!useSearch) resolveActiveProvider() else null
        if (custom != null) {
            val out = integrations.chatCompletion(
                baseUrl = custom.connector.endpointOrRepo,
                apiKey = custom.apiKey,
                modelId = custom.connector.modelId,
                systemInstruction = instructions.orEmpty(),
                prompt = prompt
            )
            onPartial(out)
            return out to custom.modelBadge
        }
        val out = gemini.streamPrompt(prompt, instructions, useSearch, onPartial)
        return out to GeminiService.MODEL_HYDROGEN
    }

    // --- Multi-Turn Chat ---
    fun sendChatMessage(
        text: String,
        attachmentUri: Uri? = null,
        attachmentMime: String? = null,
        attachmentLabel: String = "",
        speakReply: Boolean = false
    ) {
        if (_chatGenState.value.isBusy) return
        val clean = text.trim()
        if (clean.isEmpty() && attachmentUri == null) return
        val promptText = clean.ifEmpty { "Analyze the attached media and explain key insights." }
        val mode = _chatMode.value

        viewModelScope.launch {
            _chatGenState.value = GenState.Loading
            // Snapshot conversation history BEFORE persisting the new user prompt to prevent duplication
            val recentMsgs = messages.value.takeLast(16)
            val history = recentMsgs.map { msg ->
                content(if (msg.role == "model") "model" else "user") {
                    text(msg.text.take(2000))
                }
            }
            val effectiveMode = if (mode == AiMode.SEARCH && !isPluginEnabled(EcosystemCatalog.PLUGIN_GOOGLE_SEARCH)) {
                _toastMessage.value = "Search Grounding plugin disabled — answering with Balanced mode"
                AiMode.BALANCED
            } else {
                mode
            }
            val customProvider = if (attachmentUri == null && effectiveMode != AiMode.SEARCH) {
                resolveActiveProvider()
            } else null
            val activeBadge = customProvider?.modelBadge ?: effectiveMode.modelBadge

            repository.saveMessage(
                role = "user",
                text = promptText,
                modelName = activeBadge,
                attachmentLabel = attachmentLabel
            )

            try {
                val sysRole = _selectedRole.value.systemPrompt + buildAiContextBlock(includeVisualRuntime = false, query = promptText)

                val reply = if (customProvider != null) {
                    val out = integrations.chatCompletion(
                        baseUrl = customProvider.connector.endpointOrRepo,
                        apiKey = customProvider.apiKey,
                        modelId = customProvider.connector.modelId,
                        systemInstruction = sysRole,
                        history = recentMsgs.map { it.role to it.text },
                        prompt = promptText
                    )
                    _chatGenState.value = GenState.Streaming(out)
                    out
                } else {
                    var bitmap: Bitmap? = null
                    var bytes: ByteArray? = null
                    var mime: String? = null
                    if (attachmentUri != null) {
                        val resolvedMime = attachmentMime ?: appContext.contentResolver.getType(attachmentUri) ?: "application/octet-stream"
                        mime = resolvedMime
                        if (resolvedMime.startsWith("image/")) {
                            bitmap = loadScaledBitmap(attachmentUri)
                        } else {
                            bytes = readBytesBounded(attachmentUri)
                        }
                    }

                    gemini.streamConversation(
                        mode = effectiveMode,
                        systemRole = sysRole,
                        history = history,
                        prompt = promptText,
                        photo = bitmap,
                        rawMedia = bytes,
                        rawMime = mime
                    ) { partial ->
                        _chatGenState.value = GenState.Streaming(partial)
                    }
                }

                if (reply.isBlank()) {
                    _chatGenState.value = GenState.Error("Model returned an empty reply.")
                    return@launch
                }

                repository.saveMessage(
                    role = "model",
                    text = reply,
                    modelName = activeBadge
                )
                _chatGenState.value = GenState.Success(reply)
                if (speakReply) {
                    audioEngine.speak(reply.take(1000))
                }
            } catch (e: TimeoutCancellationException) {
                _chatGenState.value = GenState.Error("Chat timed out. Try Fast mode or shorten the prompt.")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Chat failed", e)
                _chatGenState.value = GenState.Error(gemini.formatErrorMessage(e, "Failed to generate reply."))
            }
        }
    }

    fun clearChat() {
        val ids = messages.value.map { it.id }
        viewModelScope.launch {
            repository.clearChatHistory(ids)
            _chatGenState.value = GenState.Idle
            _toastMessage.value = "Chat history cleared"
        }
    }

    // --- Image Generation (Nano Banana + Loomis & 8-Direction Studio) ---
    fun generateImage(
        prompt: String,
        aspectRatio: String,
        size: String,
        referenceUri: Uri? = null,
        proModel: Boolean = false,
        style: ArtStylePreset = ArtStylePreset.PHOTOREAL,
        role: AssetRole = AssetRole.SCENE,
        direction: Direction8 = Direction8.SE,
        angle: CameraAngle = CameraAngle.EYE_LEVEL,
        variationSeed: Long? = null
    ) {
        if (_imageGenState.value is ImageGenState.Loading) return
        val clean = prompt.trim()
        if (clean.isEmpty()) {
            _toastMessage.value = "Describe the image you want to create"
            return
        }
        viewModelScope.launch {
            _imageGenState.value = ImageGenState.Loading
            try {
                val refBitmap = referenceUri?.let { loadScaledBitmap(it) }
                val seed = PromptCraftEngine.nextVariationSeed("image", clean, variationSeed)
                val crafted = PromptCraftEngine.buildImagePrompt(
                    userPrompt = clean,
                    style = style,
                    role = role,
                    direction = direction,
                    angle = angle,
                    tier = visualTier.value,
                    presetTags = activeTags(),
                    seed = seed,
                    includeNegative = _lexiconNegativeEnabled.value,
                    budgetChars = 1400
                )
                val finalPrompt = buildString {
                    append(crafted.fullPrompt)
                    if (_lexiconNegativeEnabled.value && crafted.negativePrompt.isNotBlank()) {
                        append("\nAvoid: ${crafted.negativePrompt}")
                    }
                }
                val generated = gemini.createImage(
                    prompt = finalPrompt,
                    ratioLabel = aspectRatio,
                    resolutionLabel = size,
                    sourcePhoto = refBitmap,
                    proQuality = proModel
                )
                _imageGenState.value = ImageGenState.Success(generated.bitmap, clean, aspectRatio, size)
                repository.saveProject(
                    title = clean.take(40).ifBlank { "Generated Image" },
                    kind = ProjectKind.IMAGE,
                    prompt = clean,
                    code = "Image generated ($aspectRatio · $size · ${style.label} · ${role.label} · ${direction.label} · ${angle.label})\nModel: ${generated.modelId}\nSeed: $seed\nPrompt:\n$finalPrompt",
                    language = "markdown",
                    aspectRatio = aspectRatio,
                    resolution = size,
                    modelName = generated.modelId,
                    tags = listOf("image", style.id, role.id, direction.id, visualTier.value.id)
                )
            } catch (e: TimeoutCancellationException) {
                _imageGenState.value = ImageGenState.Error("Image generation timed out after 60 seconds.")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Image generation failed", e)
                _imageGenState.value = ImageGenState.Error(gemini.formatErrorMessage(e, "Image generation failed."))
            }
        }
    }

    fun generateOfflineLoomisSheet(prompt: String, angle: CameraAngle, variationSeed: Long? = null) {
        if (_imageGenState.value is ImageGenState.Loading) return
        val label = prompt.trim().ifBlank { "Character Turnaround" }
        viewModelScope.launch {
            _imageGenState.value = ImageGenState.Loading
            try {
                val seed = PromptCraftEngine.nextVariationSeed("loomis8", label, variationSeed)
                val bmp = withContext(Dispatchers.Default) {
                    ProceduralAssetEngine.renderLoomis8DirSheetBitmap(label, angle, seed)
                }
                _imageGenState.value = ImageGenState.Success(bmp, "$label · 8-Dir Loomis (${angle.label})", "16:9", "Sheet")
                _toastMessage.value = "Offline 8-direction Loomis sheet ready"
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _imageGenState.value = ImageGenState.Error(e.localizedMessage ?: "Failed to render 8-direction sheet.")
            }
        }
    }

    fun generateOfflineTextureSheet(prompt: String, variationSeed: Long? = null) {
        if (_imageGenState.value is ImageGenState.Loading) return
        val label = prompt.trim().ifBlank { "Procedural Surface" }
        viewModelScope.launch {
            _imageGenState.value = ImageGenState.Loading
            try {
                val seed = PromptCraftEngine.nextVariationSeed("texture", label, variationSeed)
                val bmp = withContext(Dispatchers.Default) {
                    ProceduralAssetEngine.renderTextureSheetBitmap(label, seed, size = 192)
                }
                _imageGenState.value = ImageGenState.Success(bmp, "$label · PBR Texture Atlas", "1:1", "PBR")
                _toastMessage.value = "Offline PBR texture atlas ready"
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _imageGenState.value = ImageGenState.Error(e.localizedMessage ?: "Failed to generate texture atlas.")
            }
        }
    }

    // --- Web & Game Builder ---
    fun generateWebOrGame(
        prompt: String,
        isGame: Boolean,
        genre: GameGenre = GameGenre.ARCADE,
        variationSeed: Long? = null
    ) {
        if (_webGenState.value.isBusy) return
        val clean = prompt.trim()
        if (clean.isEmpty()) {
            _toastMessage.value = "Describe the web app or game"
            return
        }
        viewModelScope.launch {
            _webGenState.value = GenState.Loading
            try {
                val brainCtx = buildAiContextBlock(includeVisualRuntime = true, query = clean)
                val kind = if (isGame) ProjectKind.GAME else ProjectKind.WEB_APP
                val seed = PromptCraftEngine.nextVariationSeed(if (isGame) "game" else "web", clean, variationSeed)
                val instructions = PromptCraftEngine.buildWebGameInstruction(
                    prompt = clean,
                    isGame = isGame,
                    genre = genre,
                    tier = visualTier.value,
                    seed = seed,
                    brainContext = brainCtx
                )
                val (raw, modelUsed) = runTextPrompt(clean, instructions) { partial ->
                    _webGenState.value = GenState.Streaming(partial)
                }
                val html = DeployTemplates.extractHtmlBlock(raw)
                val title = formatProjectTitle(clean, kind.label)
                saveAndFocusProject(
                    title = title,
                    kind = kind,
                    prompt = clean,
                    code = html,
                    language = "html",
                    modelName = modelUsed,
                    tags = listOf(if (isGame) "game" else "web", genre.id, "html5")
                )
                _webGenState.value = GenState.Success(html)
                _toastMessage.value = "Ready! Tap Preview to run '$title'"
            } catch (e: TimeoutCancellationException) {
                _webGenState.value = GenState.Error("Generation timed out. Please retry.")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Web/Game generation failed", e)
                _webGenState.value = GenState.Error(gemini.formatErrorMessage(e, "Failed to build app."))
            }
        }
    }

    fun generateOfflineGame(prompt: String, genre: GameGenre, variationSeed: Long? = null) {
        if (_webGenState.value.isBusy) return
        val label = prompt.trim().ifBlank { "${genre.label} Pulse" }
        viewModelScope.launch {
            _webGenState.value = GenState.Loading
            try {
                val seed = PromptCraftEngine.nextVariationSeed("game_offline", label, variationSeed)
                val html = withContext(Dispatchers.Default) {
                    ProceduralAssetEngine.buildProceduralGameHtml(genre, label, seed)
                }
                val title = formatProjectTitle(label, genre.label, maxLen = 36)
                saveAndFocusProject(
                    title = title,
                    kind = ProjectKind.GAME,
                    prompt = label,
                    code = html,
                    language = "html",
                    modelName = "procedural-engine",
                    tags = listOf("game", genre.id, "offline")
                )
                _webGenState.value = GenState.Success(html)
                _toastMessage.value = "Offline ${genre.label} game ready! Tap Preview"
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _webGenState.value = GenState.Error(e.localizedMessage ?: "Offline game build failed.")
            }
        }
    }

    // --- Audio, TTS, Transcription & Music Studio ---
    fun speakText(text: String, rate: Float = 1.0f, pitch: Float = 1.0f) {
        if (text.isBlank()) {
            _toastMessage.value = "Enter text to narrate"
            return
        }
        val ok = audioEngine.speak(text, rate, pitch)
        _toastMessage.value = if (ok) "Playing narration…" else "Text-to-Speech engine initializing…"
    }

    fun stopSpeaking() {
        audioEngine.stopSpeaking()
    }

    fun generateTtsScript(prompt: String, twoSpeaker: Boolean) {
        if (_audioGenState.value.isBusy) return
        val clean = prompt.trim()
        if (clean.isEmpty()) return
        viewModelScope.launch {
            _audioGenState.value = GenState.Loading
            try {
                val seed = PromptCraftEngine.nextVariationSeed("audio", clean)
                val brainCtx = buildAiContextBlock(includeVisualRuntime = false, query = clean)
                val style = PromptCraftEngine.buildAudioScriptInstruction(clean, twoSpeaker, seed, brainCtx)
                val (result, modelUsed) = runTextPrompt(clean, style) { partial ->
                    _audioGenState.value = GenState.Streaming(partial)
                }
                _audioGenState.value = GenState.Success(result)
                repository.saveProject(
                    title = "Script: ${clean.take(28)}",
                    kind = ProjectKind.AUDIO,
                    prompt = clean,
                    code = result,
                    language = "markdown",
                    modelName = modelUsed,
                    tags = listOf("audio", "tts")
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _audioGenState.value = GenState.Error(gemini.formatErrorMessage(e, "Script generation failed."))
            }
        }
    }

    fun transcribeAudioFile(uri: Uri) {
        if (_audioGenState.value.isBusy) return
        viewModelScope.launch {
            _audioGenState.value = GenState.Loading
            try {
                val mime = appContext.contentResolver.getType(uri) ?: "audio/mpeg"
                val bytes = readBytesBounded(uri)
                val out = gemini.inspectMedia(
                    prompt = "Transcribe this audio accurately with punctuation and brief speaker labels if multiple speakers are heard. Then add a 2-sentence summary.",
                    bytes = bytes,
                    mimeType = mime
                ) { partial ->
                    _audioGenState.value = GenState.Streaming(partial)
                }
                _audioGenState.value = GenState.Success(out)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _audioGenState.value = GenState.Error(gemini.formatErrorMessage(e, "Audio transcription failed."))
            }
        }
    }

    fun generateMusic(prompt: String) {
        if (_audioGenState.value.isBusy) return
        val clean = prompt.trim()
        if (clean.isEmpty()) return
        viewModelScope.launch {
            _audioGenState.value = GenState.Loading
            try {
                val score = gemini.composeMusicScore(clean)
                _musicScore.value = score
                val text = """
                    Title: ${score.title}
                    Key: ${score.key} · ${score.bpm} BPM · ${score.mood}
                    Chords: ${score.chords}

                    ABC Notation:
                    ${score.abcNotation}
                """.trimIndent()
                _audioGenState.value = GenState.Success(text)
                repository.saveProject(
                    title = score.title,
                    kind = ProjectKind.MUSIC_SCORE,
                    prompt = clean,
                    code = text,
                    language = "abc",
                    modelName = GeminiService.MODEL_HYDROGEN,
                    tags = listOf("music", score.key)
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _audioGenState.value = GenState.Error(gemini.formatErrorMessage(e, "Music composition failed."))
            }
        }
    }

    fun generateOfflineMusic(prompt: String, variationSeed: Long? = null) {
        if (_audioGenState.value.isBusy) return
        val label = prompt.trim().ifBlank { "Studio Synth Sketch" }
        viewModelScope.launch {
            _audioGenState.value = GenState.Loading
            try {
                val seed = PromptCraftEngine.nextVariationSeed("music_offline", label, variationSeed)
                val score = withContext(Dispatchers.Default) {
                    ProceduralAssetEngine.composeOfflineMusicScore(label, seed)
                }
                _musicScore.value = score
                val text = """
                    Title: ${score.title}
                    Key: ${score.key} · ${score.bpm} BPM · ${score.mood}
                    Chords: ${score.chords}

                    ABC Notation:
                    ${score.abcNotation}
                """.trimIndent()
                _audioGenState.value = GenState.Success(text)
                repository.saveProject(
                    title = score.title,
                    kind = ProjectKind.MUSIC_SCORE,
                    prompt = label,
                    code = text,
                    language = "abc",
                    modelName = "procedural-music",
                    tags = listOf("music", score.key, "offline")
                )
                _toastMessage.value = "Offline melody composed (${score.key} · ${score.bpm} BPM)"
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _audioGenState.value = GenState.Error(e.localizedMessage ?: "Offline composition failed.")
            }
        }
    }

    fun togglePlayMusic() {
        val score = _musicScore.value ?: return
        if (_isPlayingMusic.value) {
            musicPlayJob?.cancel()
            musicPlayJob = null
            audioEngine.stopMelody()
            _isPlayingMusic.value = false
            return
        }
        musicPlayJob?.cancel()
        lateinit var launched: Job
        launched = viewModelScope.launch {
            _isPlayingMusic.value = true
            try {
                audioEngine.playMelody(score.notesHz, score.bpm)
            } finally {
                if (musicPlayJob === launched) {
                    _isPlayingMusic.value = false
                    musicPlayJob = null
                }
            }
        }
        musicPlayJob = launched
    }

    // --- Video Analysis & Storyboard ---
    fun analyzeVideo(uri: Uri, prompt: String) {
        if (_videoGenState.value.isBusy) return
        viewModelScope.launch {
            _videoGenState.value = GenState.Loading
            try {
                val mime = appContext.contentResolver.getType(uri) ?: "video/mp4"
                val bytes = readBytesBounded(uri)
                val query = prompt.trim().ifBlank {
                    "Analyze this video carefully: summarize key events, visual composition, timestamps of highlights, and actionable improvements."
                }
                val result = gemini.inspectMedia(
                    prompt = query,
                    bytes = bytes,
                    mimeType = mime
                ) { partial ->
                    _videoGenState.value = GenState.Streaming(partial)
                }
                _videoGenState.value = GenState.Success(result)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _videoGenState.value = GenState.Error(gemini.formatErrorMessage(e, "Video analysis failed (keep clips under 16MB)."))
            }
        }
    }

    fun generateVideoStoryboard(
        prompt: String,
        aspectRatio: String,
        angle: CameraAngle = CameraAngle.EYE_LEVEL,
        variationSeed: Long? = null
    ) {
        if (_videoGenState.value.isBusy) return
        val clean = prompt.trim()
        if (clean.isEmpty()) return
        viewModelScope.launch {
            _videoGenState.value = GenState.Loading
            try {
                val seed = PromptCraftEngine.nextVariationSeed("video", clean, variationSeed)
                val crafted = PromptCraftEngine.buildImagePrompt(
                    userPrompt = clean,
                    style = ArtStylePreset.PHOTOREAL,
                    role = AssetRole.SCENE,
                    direction = Direction8.SE,
                    angle = angle,
                    tier = visualTier.value,
                    presetTags = activeTags(),
                    seed = seed,
                    includeNegative = _lexiconNegativeEnabled.value,
                    budgetChars = 900
                )
                val ctxBlock = buildAiContextBlock(includeVisualRuntime = true, query = clean)
                val instruction = PromptCraftEngine.buildStoryboardInstruction(
                    prompt = clean,
                    aspectRatio = aspectRatio,
                    angle = angle,
                    tier = visualTier.value,
                    visualPrompt = crafted.fullPrompt,
                    negativePrompt = crafted.negativePrompt,
                    seed = seed,
                    brainContext = ctxBlock
                )
                val (out, modelUsed) = runTextPrompt(clean, instruction) { partial ->
                    _videoGenState.value = GenState.Streaming(partial)
                }
                _videoGenState.value = GenState.Success(out)
                repository.saveProject(
                    title = "Storyboard: ${clean.take(26)}",
                    kind = ProjectKind.VIDEO_STORYBOARD,
                    prompt = clean,
                    code = out,
                    language = "markdown",
                    aspectRatio = aspectRatio,
                    modelName = modelUsed,
                    tags = listOf("video", aspectRatio)
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _videoGenState.value = GenState.Error(gemini.formatErrorMessage(e, "Storyboard generation failed."))
            }
        }
    }

    // --- Codex Editor ---
    fun loadProjectIntoCodex(project: CachedProjectEntity) {
        _selectedProjectId.value = project.id
        _codexTitle.value = project.title
        _codexCode.value = project.code
        _subScreen.value = SubScreen.NONE
        _activeTab.value = AppTab.CODEX
    }

    fun updateCodexDraft(title: String, code: String) {
        _codexTitle.value = title
        _codexCode.value = code
    }

    fun saveCodexProject(kind: ProjectKind = ProjectKind.WEB_APP) {
        viewModelScope.launch {
            val lang = detectCodeLanguage(_codexTitle.value, _codexCode.value)
            val resolvedKind = if (kind == ProjectKind.WEB_APP && lang != "html" && lang != "css") ProjectKind.CODE else kind
            val res = repository.saveProject(
                existingId = _selectedProjectId.value,
                title = _codexTitle.value,
                kind = resolvedKind,
                prompt = "Edited in Codex",
                code = _codexCode.value,
                language = lang
            )
            res.onSuccess { id ->
                _selectedProjectId.value = id
                _toastMessage.value = "Saved offline & synced to cloud"
            }
        }
    }

    fun createNewCodexFile() {
        _selectedProjectId.value = null
        _codexTitle.value = "untitled-${System.currentTimeMillis() % 1000}.html"
        _codexCode.value = "<!DOCTYPE html>\n<html><body style='background:#0B0E14;color:#22D3EE;font-family:sans-serif;padding:24px'><h2>New Forge Canvas</h2></body></html>"
    }

    fun generateCodeFromPrompt(prompt: String) {
        if (_codexAiState.value.isBusy) return
        val clean = prompt.trim()
        if (clean.isEmpty()) return
        val currentTitle = _codexTitle.value
        val current = _codexCode.value
        val isHtml = detectCodeLanguage(currentTitle, current) == "html"
        viewModelScope.launch {
            _codexAiState.value = GenState.Loading
            try {
                val ctx = buildAiContextBlock(includeVisualRuntime = true, query = clean)
                val langLabel = detectCodeLanguage(currentTitle, current)
                val fullPrompt = PromptCraftEngine.buildCodeInstruction(
                    prompt = clean,
                    language = langLabel,
                    tier = visualTier.value,
                    brainContext = ctx
                ) + "\n\nCurrent file ($currentTitle):\n$current"
                val (out, _) = runTextPrompt(fullPrompt) { partial ->
                    _codexAiState.value = GenState.Streaming(partial)
                }
                _codexCode.value = if (isHtml) DeployTemplates.extractHtmlBlock(out) else DeployTemplates.extractCodeBlock(out)
                _codexAiState.value = GenState.Success("Applied AI update to $currentTitle.")
                _toastMessage.value = "Code generated in $currentTitle"
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _codexAiState.value = GenState.Error(gemini.formatErrorMessage(e, "Code generation failed."))
            }
        }
    }

    fun transformCodexWithAi(action: String) {
        if (_codexAiState.value.isBusy) return
        val code = _codexCode.value
        if (code.isBlank()) return
        val isHtml = detectCodeLanguage(_codexTitle.value, code) == "html"
        viewModelScope.launch {
            _codexAiState.value = GenState.Loading
            try {
                val ctx = buildAiContextBlock(includeVisualRuntime = action == "QENGINE" || action == "REFACTOR")
                val prompt = when (action) {
                    "REFACTOR" -> "Refactor and optimize this code for cleaner mobile performance and polish. Return ONLY the updated complete file:$ctx\n\n$code"
                    "QENGINE" -> "Apply QEngine Visual Lexicon v2 optimizations for ${visualTier.value.label} mobile hardware (reduce overdraw, avoid blur filters, prefer CSS transforms, cap particles, keep smooth 60fps). Return ONLY the optimized complete file:$ctx\n\n$code"
                    "EXPLAIN" -> "Briefly explain how this code works and list 3 high-impact upgrades:\n\n$code"
                    else -> "Review this code for bugs, accessibility, and responsive layout improvements. Return ONLY the improved complete file:$ctx\n\n$code"
                }
                val (out, _) = runTextPrompt(prompt) { partial ->
                    _codexAiState.value = GenState.Streaming(partial)
                }
                if (action != "EXPLAIN") {
                    _codexCode.value = if (isHtml) DeployTemplates.extractHtmlBlock(out) else DeployTemplates.extractCodeBlock(out)
                }
                _codexAiState.value = GenState.Success(out)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _codexAiState.value = GenState.Error(gemini.formatErrorMessage(e, "AI action failed."))
            }
        }
    }

    fun toggleStar(project: CachedProjectEntity) {
        viewModelScope.launch { repository.toggleProjectStar(project) }
    }

    fun deleteProject(id: String) {
        viewModelScope.launch {
            repository.deleteProject(id)
            if (_selectedProjectId.value == id) _selectedProjectId.value = null
            _toastMessage.value = "Project deleted"
        }
    }

    // --- Brain (Knowledge, Memory, Skills) ---
    fun addBrainItem(
        category: BrainCategory,
        title: String,
        content: String,
        tags: List<String> = emptyList()
    ) {
        if (title.isBlank() || content.isBlank()) {
            _toastMessage.value = "Enter both a title and content"
            return
        }
        viewModelScope.launch {
            repository.saveBrainItem(
                category = category,
                title = title,
                content = content,
                enabled = true,
                tags = tags
            )
            _toastMessage.value = "Added to ${category.label}"
        }
    }

    fun updateBrainItem(
        id: String,
        category: BrainCategory,
        title: String,
        content: String,
        enabled: Boolean,
        tags: List<String> = emptyList()
    ) {
        if (title.isBlank() || content.isBlank()) return
        viewModelScope.launch {
            repository.saveBrainItem(
                existingId = id,
                category = category,
                title = title,
                content = content,
                enabled = enabled,
                tags = tags
            )
            _toastMessage.value = "Updated ${category.label} entry"
        }
    }

    fun toggleBrainItem(item: CachedBrainItemEntity) {
        viewModelScope.launch { repository.toggleBrainItem(item) }
    }

    fun deleteBrainItem(id: String) {
        viewModelScope.launch { repository.deleteBrainItem(id) }
    }

    // --- Polyglot Runtime Operations (Node.js, Python, Lua, Go, Rust, WASM, C, Blood, Mungil) ---
    fun selectRuntimeLanguage(language: RuntimeLanguage, loadTemplate: Boolean = true) {
        _runtimeLanguage.value = language
        if (loadTemplate) {
            _runtimeCode.value = RuntimeTemplates.starterCode(language)
        }
        _runtimeState.value = RuntimeRunState.Idle
    }

    fun setRuntimeMode(mode: ExecutionMode) {
        _runtimeMode.value = mode
    }

    fun updateRuntimeCode(code: String) {
        _runtimeCode.value = code
    }

    fun updateRuntimeStdin(stdin: String) {
        _runtimeStdin.value = stdin
    }

    fun saveCustomSandboxUrl(url: String): Boolean {
        val trimmed = url.trim()
        if (trimmed.isNotBlank()) {
            val validated = com.example.data.network.EndpointPolicy.validate(trimmed)
            if (validated.isFailure) {
                _toastMessage.value = validated.exceptionOrNull()?.message ?: "Invalid sandbox endpoint URL"
                return false
            }
            val normalized = validated.getOrThrow().toString().trimEnd('/')
            viewModelScope.launch {
                preferences.setSandboxUrl(normalized)
                _toastMessage.value = "Saved custom sandbox endpoint"
            }
            return true
        }
        viewModelScope.launch {
            preferences.setSandboxUrl("")
            _toastMessage.value = "Using default Wandbox free sandbox"
        }
        return true
    }

    fun saveSandboxConfig(url: String, apiKey: String) {
        if (!saveCustomSandboxUrl(url)) return
        val trimmedKey = apiKey.trim()
        viewModelScope.launch {
            val ok = withContext(Dispatchers.IO) {
                if (trimmedKey.isBlank()) {
                    keyStore.removeKey("custom_sandbox")
                } else {
                    keyStore.saveKey("custom_sandbox", trimmedKey)
                }
            }
            if (!ok) {
                _toastMessage.value = "Could not update encrypted sandbox key."
            }
        }
    }

    fun runRuntimeCode() {
        if (_runtimeState.value is RuntimeRunState.Running) return
        val lang = _runtimeLanguage.value
        val code = _runtimeCode.value
        val stdin = _runtimeStdin.value
        val mode = _runtimeMode.value
        val customUrl = customSandboxUrl.value
        val gateError = checkRuntimePluginGate(lang, mode, customUrl)
        if (gateError != null) {
            _runtimeState.value = RuntimeRunState.Done(gateError)
            return
        }
        viewModelScope.launch {
            _runtimeState.value = RuntimeRunState.Running(lang)
            val apiKey = withContext(Dispatchers.IO) { keyStore.getKey("custom_sandbox") }
            val res = runtimeEngine.execute(
                language = lang,
                code = code,
                stdin = stdin,
                mode = mode,
                customSandboxUrl = customUrl,
                sandboxApiKey = apiKey
            )
            _runtimeState.value = RuntimeRunState.Done(res)
        }
    }

    fun runWasmBinaryUri(uri: Uri) {
        if (_runtimeState.value is RuntimeRunState.Running) return
        val gateError = checkRuntimePluginGate(RuntimeLanguage.WASM, ExecutionMode.ON_DEVICE, "")
        if (gateError != null) {
            _runtimeState.value = RuntimeRunState.Done(gateError)
            return
        }
        viewModelScope.launch {
            _runtimeLanguage.value = RuntimeLanguage.WASM
            _runtimeState.value = RuntimeRunState.Running(RuntimeLanguage.WASM)
            val bytes = try {
                withContext(Dispatchers.IO) {
                    val maxBytes = 4 * 1024 * 1024
                    appContext.contentResolver.openInputStream(uri)?.use { input ->
                        val out = ByteArrayOutputStream()
                        val chunk = ByteArray(8192)
                        var read = input.read(chunk)
                        while (read != -1) {
                            out.write(chunk, 0, read)
                            if (out.size() > maxBytes) {
                                throw IllegalStateException("Selected .wasm binary exceeds 4 MB mobile limit.")
                            }
                            read = input.read(chunk)
                        }
                        out.toByteArray()
                    } ?: throw IllegalStateException("Could not read .wasm binary")
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _runtimeState.value = RuntimeRunState.Done(
                    ExecutionResult(
                        language = RuntimeLanguage.WASM,
                        modeUsed = "ON-DEVICE",
                        compilerName = "Chromium WebAssembly Engine",
                        stdout = "",
                        stderr = e.localizedMessage ?: "Failed to read .wasm file",
                        exitCode = 1,
                        elapsedMs = 0L,
                        ok = false
                    )
                )
                return@launch
            }
            _runtimeState.value = RuntimeRunState.Done(runtimeEngine.executeWasmBinary(bytes))
        }
    }

    fun runCodexFile() {
        val lang = RuntimeLanguage.fromFileName(_codexTitle.value, _codexCode.value)
        if (lang == null) {
            openPreview(_codexTitle.value, _codexCode.value)
            return
        }
        if (_codexRunState.value is RuntimeRunState.Running) return
        val code = _codexCode.value
        val customUrl = customSandboxUrl.value
        val mode = _runtimeMode.value
        val gateError = checkRuntimePluginGate(lang, mode, customUrl)
        if (gateError != null) {
            _codexRunState.value = RuntimeRunState.Done(gateError)
            recordCodexRun(lang.extension.uppercase(), gateError)
            return
        }
        codexRunJob = viewModelScope.launch {
            _codexRunState.value = RuntimeRunState.Running(lang)
            try {
                val apiKey = withContext(Dispatchers.IO) { keyStore.getKey("custom_sandbox") }
                val res = runtimeEngine.execute(
                    language = lang,
                    code = code,
                    mode = mode,
                    customSandboxUrl = customUrl,
                    sandboxApiKey = apiKey
                )
                _codexRunState.value = RuntimeRunState.Done(res)
                recordCodexRun(lang.extension.uppercase(), res)
            } catch (e: CancellationException) {
                throw e
            }
        }
    }

    fun runCodexJsSandbox(stdin: String = "", probeExpr: String = "") {
        if (_codexRunState.value is RuntimeRunState.Running) return
        val gateError = checkRuntimePluginGate(RuntimeLanguage.NODE_JS, ExecutionMode.ON_DEVICE, "")
        if (gateError != null) {
            _codexRunState.value = RuntimeRunState.Done(gateError)
            recordCodexRun("JS", gateError)
            return
        }
        val title = _codexTitle.value
        val rawCode = _codexCode.value
        val isHtml = detectCodeLanguage(title, rawCode) == "html"
        val sourceToRun = if (isHtml) {
            val extracted = JsWasmSandboxRunner.extractInlineScripts(rawCode)
            if (extracted.isBlank()) {
                val res = ExecutionResult(
                    language = RuntimeLanguage.NODE_JS,
                    modeUsed = "ON-DEVICE",
                    compilerName = "HTML Inline <script> Extractor",
                    stdout = "",
                    stderr = "No inline <script> block found in '$title'. Add an inline <script> tag or load a JS debug template.",
                    exitCode = 1,
                    elapsedMs = 0L,
                    ok = false
                )
                _codexRunState.value = RuntimeRunState.Done(res)
                recordCodexRun("HTML", res)
                return
            }
            extracted
        } else {
            rawCode
        }

        codexRunJob = viewModelScope.launch {
            _codexRunState.value = RuntimeRunState.Running(RuntimeLanguage.NODE_JS)
            try {
                val res = runtimeEngine.executeJsDebug(
                    code = sourceToRun,
                    stdin = stdin,
                    probeExpr = probeExpr
                )
                _codexRunState.value = RuntimeRunState.Done(res)
                recordCodexRun(if (isHtml) "HTML" else "JS", res)
            } catch (e: CancellationException) {
                throw e
            }
        }
    }

    fun cancelCodexRun() {
        codexRunJob?.cancel()
        codexRunJob = null
        if (_codexRunState.value is RuntimeRunState.Running) {
            _codexRunState.value = RuntimeRunState.Done(
                ExecutionResult(
                    language = RuntimeLanguage.NODE_JS,
                    modeUsed = "ON-DEVICE",
                    compilerName = "Chromium V8 + Node.js Shims",
                    stdout = "",
                    stderr = "Execution cancelled by user.",
                    exitCode = 130,
                    elapsedMs = 0L,
                    ok = false
                )
            )
        }
    }

    fun clearCodexSandboxHistory() {
        _codexSandboxHistory.value = emptyList()
    }

    fun loadJsDebugTemplate(templateId: String): String {
        val template = JsWasmSandboxRunner.DEBUG_TEMPLATES.firstOrNull { it.id == templateId }
            ?: JsWasmSandboxRunner.DEBUG_TEMPLATES.first()
        _selectedProjectId.value = null
        _codexTitle.value = "sandbox-${template.id}.js"
        _codexCode.value = template.code
        _codexRunState.value = RuntimeRunState.Idle
        showToast("Loaded ${template.label} sandbox template")
        return template.probeExpr
    }

    private fun recordCodexRun(label: String, result: ExecutionResult) {
        codexRunCounter += 1
        val entry = CodexDebugRun(
            id = codexRunCounter,
            label = label,
            ok = result.ok,
            exitCode = result.exitCode,
            elapsedMs = result.elapsedMs
        )
        _codexSandboxHistory.value = (listOf(entry) + _codexSandboxHistory.value).take(5)
    }

    fun dismissCodexRunOutput() {
        _codexRunState.value = RuntimeRunState.Idle
    }

    fun openRuntimeInCodex() {
        val lang = _runtimeLanguage.value
        _selectedProjectId.value = null
        _codexTitle.value = "main.${lang.extension}"
        _codexCode.value = _runtimeCode.value
        _subScreen.value = SubScreen.NONE
        _activeTab.value = AppTab.CODEX
    }

    fun loadCodeIntoRuntime(fileName: String, content: String) {
        val lang = RuntimeLanguage.fromFileName(fileName, content) ?: RuntimeLanguage.NODE_JS
        _runtimeLanguage.value = lang
        _runtimeCode.value = content
        _runtimeState.value = RuntimeRunState.Idle
        _subScreen.value = SubScreen.RUNTIME
    }

    fun fixRuntimeCodeWithAi(errorMessage: String) {
        if (_runtimeState.value is RuntimeRunState.Running) return
        val lang = _runtimeLanguage.value
        val src = _runtimeCode.value
        if (src.isBlank()) return
        viewModelScope.launch {
            _runtimeState.value = RuntimeRunState.Running(lang)
            try {
                val ctx = buildAiContextBlock(includeVisualRuntime = false, query = src.take(200))
                val prompt = "Fix this ${lang.label} code so it runs cleanly with zero errors. Return ONLY the corrected source code (no markdown explanation):$ctx\n\nError:\n$errorMessage\n\nCode:\n$src"
                val (raw, _) = runTextPrompt(prompt) {}
                val cleaned = DeployTemplates.extractCodeBlock(raw)
                if (cleaned.isNotBlank()) {
                    _runtimeCode.value = cleaned
                    _toastMessage.value = "AI fixed ${lang.label} code — tap Run!"
                }
                _runtimeState.value = RuntimeRunState.Idle
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _toastMessage.value = gemini.formatErrorMessage(e, "AI fix failed")
                _runtimeState.value = RuntimeRunState.Idle
            }
        }
    }

    fun saveRuntimeSnippet() {
        val lang = _runtimeLanguage.value
        viewModelScope.launch {
            repository.saveProject(
                title = "main.${lang.extension}",
                kind = ProjectKind.CODE,
                prompt = "${lang.label} snippet from Runtime Lab",
                code = _runtimeCode.value,
                language = lang.extension,
                tags = listOf(lang.id, "runtime")
            )
            _toastMessage.value = "Saved main.${lang.extension} to Workspace"
        }
    }

    fun installFullEcosystemPack() {
        viewModelScope.launch {
            val existingTitles = brainItems.value.map { it.title.lowercase() }.toSet()
            var added = 0
            EcosystemCatalog.allBrainSeeds.forEach { seed ->
                if (seed.title.lowercase() !in existingTitles) {
                    repository.saveBrainItem(
                        category = seed.category,
                        title = seed.title,
                        content = seed.content,
                        enabled = true,
                        tags = seed.tags
                    )
                    added++
                }
            }
            val existingEndpoints = connectors.value.map { it.endpointOrRepo }.toSet()
            repository.seedDefaultPluginsIfNeeded(existingEndpoints)
            _toastMessage.value = if (added > 0) {
                "Installed $added Knowledge, Memory & Skill items + Plugins"
            } else {
                "Full ecosystem pack is already up to date"
            }
        }
    }

    fun duplicateBrainItem(item: CachedBrainItemEntity) {
        val cat = BrainCategory.safeParse(item.category)
        val tags = item.tagsCsv.split(",").map { it.trim() }.filter { it.isNotBlank() }
        addBrainItem(cat, "${item.title} (Copy)", item.content, tags)
    }

    fun runSkillPipeline(skills: List<CachedBrainItemEntity>, userInput: String) {
        if (_skillRunState.value.isBusy) return
        val cleanInput = userInput.trim()
        if (skills.isEmpty()) {
            _toastMessage.value = "Select at least one skill to run"
            return
        }
        if (cleanInput.isEmpty()) {
            _toastMessage.value = "Enter a task input for the pipeline"
            return
        }
        viewModelScope.launch {
            _skillRunState.value = GenState.Loading
            try {
                var currentInput = cleanInput
                val stepLogs = StringBuilder()
                val ctx = buildAiContextBlock(includeVisualRuntime = true)

                var lastModelUsed = GeminiService.MODEL_HYDROGEN
                skills.forEachIndexed { idx, skill ->
                    val stepLabel = "Step ${idx + 1}/${skills.size}: ${skill.title}"
                    _skillRunState.value = GenState.Streaming("$stepLabel — running…\n\n$stepLogs")
                    val instructions = "Execute the modular AI skill '${skill.title}'. Follow its directive accurately and return crisp, ready-to-use output.\n" +
                        "Skill Directive:\n${skill.content}$ctx"
                    val (out, modelUsed) = runTextPrompt(
                        prompt = currentInput,
                        instructions = instructions
                    ) { partial ->
                        _skillRunState.value = GenState.Streaming("$stepLabel\n$partial")
                    }
                    lastModelUsed = modelUsed
                    if (out.isBlank()) {
                        throw IllegalStateException("Step ${idx + 1} (${skill.title}) returned empty output.")
                    }
                    stepLogs.append("### Step ${idx + 1}: ${skill.title}\n").append(out).append("\n\n")
                    currentInput = out
                }

                val finalOutput = if (skills.size == 1) currentInput else stepLogs.toString().trim()
                val title = "Skill: ${skills.last().title.take(28)}"
                val lang = if (currentInput.contains("<html", ignoreCase = true)) "html" else "markdown"
                val codeToSave = if (lang == "html") DeployTemplates.extractHtmlBlock(currentInput) else finalOutput

                repository.saveProject(
                    title = title,
                    kind = if (lang == "html") ProjectKind.WEB_APP else ProjectKind.CODE,
                    prompt = cleanInput,
                    code = codeToSave,
                    language = lang,
                    modelName = lastModelUsed,
                    tags = listOf("skill", "pipeline")
                ).onSuccess { id ->
                    _selectedProjectId.value = id
                    _codexTitle.value = title
                    _codexCode.value = codeToSave
                }
                _skillRunState.value = GenState.Success(finalOutput)
                _toastMessage.value = "Pipeline finished (${skills.size} step${if (skills.size > 1) "s" else ""})"
            } catch (e: TimeoutCancellationException) {
                _skillRunState.value = GenState.Error("Pipeline timed out. Try fewer steps or shorter input.")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Skill pipeline failed", e)
                _skillRunState.value = GenState.Error(gemini.formatErrorMessage(e, "Skill execution failed."))
            }
        }
    }

    fun clearSkillRunState() {
        _skillRunState.value = GenState.Idle
    }

    // --- Universal Import / Export Helpers (Zero-permission SAF) ---
    suspend fun exportMusicWav(outputStream: OutputStream): Result<Unit> = runCatching {
        val score = _musicScore.value ?: throw IllegalStateException("Compose a melody first.")
        audioEngine.renderMelodyToWav(score.notesHz, score.bpm, outputStream)
    }

    fun buildWorkspaceBackupJson(): String = WorkspaceBundleIo.exportWorkspaceJson(
        projects = projects.value,
        brainItems = brainItems.value,
        customInstruction = customInstruction.value,
        visualTierId = visualTier.value.id,
        selectedPresetKey = selectedPresetKey.value
    )

    fun buildSkillsExportJson(): String = WorkspaceBundleIo.exportSkillsJson(
        brainItems.value.filter { it.category == BrainCategory.SKILL.name }
    )

    fun importWorkspaceJson(raw: String) {
        val parsed = WorkspaceBundleIo.parseImportedJson(raw)
        parsed.onFailure { err ->
            _toastMessage.value = err.localizedMessage ?: "Invalid backup JSON"
            return
        }
        val bundle = parsed.getOrThrow()
        viewModelScope.launch {
            bundle.visualTierId?.let { tid ->
                VisualTier.entries.firstOrNull { it.id == tid }?.let { preferences.setVisualTier(it.id) }
            }
            bundle.customInstruction?.let { preferences.setCustomInstruction(it) }
            bundle.projects.forEach { (title, kind, code) ->
                val lang = detectCodeLanguage(title, code)
                repository.saveProject(
                    title = title,
                    kind = kind,
                    prompt = "Imported from backup JSON",
                    code = code,
                    language = lang,
                    tags = listOf("imported")
                )
            }
            bundle.brainItems.forEach { (cat, title, pair) ->
                repository.saveBrainItem(
                    category = cat,
                    title = title,
                    content = pair.first,
                    enabled = true,
                    tags = pair.second
                )
            }
            _toastMessage.value = "Imported ${bundle.projects.size} project(s) & ${bundle.brainItems.size} brain/skill item(s)"
        }
    }

    fun importFileIntoCodex(fileName: String, content: String) {
        _selectedProjectId.value = null
        _codexTitle.value = fileName.ifBlank { "imported.html" }
        _codexCode.value = content
        _subScreen.value = SubScreen.NONE
        _activeTab.value = AppTab.CODEX
        _toastMessage.value = "Loaded '$fileName' into Codex"
    }

    fun buildChatTranscriptMarkdown(): String = buildString {
        append("# Forge Studio Chat Transcript\n\n")
        messages.value.forEach { m ->
            val speaker = if (m.role == "user") "You" else "AI (${m.modelName})"
            append("## $speaker\n")
            if (m.attachmentLabel.isNotBlank()) append("_Attachment: ${m.attachmentLabel}_\n\n")
            append(m.text.trim()).append("\n\n---\n\n")
        }
    }

    fun openTextInCodex(title: String, text: String, language: String = "markdown") {
        _selectedProjectId.value = null
        _codexTitle.value = if (language == "html" && !title.endsWith(".html")) "$title.html" else title
        _codexCode.value = text
        _subScreen.value = SubScreen.NONE
        _activeTab.value = AppTab.CODEX
    }

    // --- Connectors, Providers, API Keys & GitHub Repo Installer ---
    fun addProvider(name: String, baseUrl: String, modelId: String, apiKey: String, note: String): Boolean {
        if (name.isBlank() || baseUrl.isBlank()) {
            _toastMessage.value = "Enter provider name and endpoint URL"
            return false
        }
        val validated = com.example.data.network.EndpointPolicy.validate(baseUrl)
        if (validated.isFailure) {
            _toastMessage.value = validated.exceptionOrNull()?.message ?: "Invalid provider endpoint URL"
            return false
        }
        val normalizedUrl = validated.getOrThrow().toString().trimEnd('/')
        val keyId = providerKeyId(name)
        val existing = connectors.value.firstOrNull {
            it.kind == ConnectorKind.PROVIDER.name && providerKeyId(it.name) == keyId
        }
        viewModelScope.launch {
            val hasStoredKey = withContext(Dispatchers.IO) {
                val saved = if (apiKey.isNotBlank()) keyStore.saveKey(keyId, apiKey) else false
                saved || keyStore.getKey(keyId) != null
            }
            repository.saveConnector(
                existingId = existing?.id,
                kind = ConnectorKind.PROVIDER,
                name = name.trim(),
                endpointOrRepo = normalizedUrl,
                modelId = modelId.trim(),
                description = note.ifBlank { "OpenAI-compatible endpoint · Key encrypted on device" },
                enabled = true,
                hasKey = hasStoredKey
            )
            _toastMessage.value = if (existing != null) "Updated provider '$name'" else "Saved provider '$name'"
        }
        return true
    }

    fun testProvider(item: CachedConnectorEntity) {
        val keyId = providerKeyId(item.name)
        viewModelScope.launch {
            _providerTestResult.value = _providerTestResult.value + (item.id to "Testing…")
            val apiKey = withContext(Dispatchers.IO) { keyStore.getKey(keyId) }
            val result = integrations.testProviderEndpoint(item.endpointOrRepo, apiKey)
            val msg = result.getOrElse { it.localizedMessage ?: "Connection failed" }
            _providerTestResult.value = _providerTestResult.value + (item.id to msg)
        }
    }

    fun rotateProviderKey(item: CachedConnectorEntity, newKey: String) {
        val keyId = providerKeyId(item.name)
        viewModelScope.launch {
            val ok = withContext(Dispatchers.IO) { keyStore.saveKey(keyId, newKey) }
            if (!ok) {
                _toastMessage.value = "Key encryption failed"
                return@launch
            }
            repository.saveConnector(
                existingId = item.id,
                kind = ConnectorKind.safeParse(item.kind),
                name = item.name,
                endpointOrRepo = item.endpointOrRepo,
                modelId = item.modelId,
                description = item.description,
                enabled = item.enabled,
                hasKey = true
            )
            _toastMessage.value = "Updated encrypted key for ${item.name}"
            refreshVaultHealth()
        }
    }

    fun removeProviderKey(item: CachedConnectorEntity) {
        val keyId = providerKeyId(item.name)
        viewModelScope.launch {
            val removed = withContext(Dispatchers.IO) { keyStore.removeKey(keyId) }
            if (!removed) {
                _toastMessage.value = "Could not delete encrypted key for ${item.name}"
                return@launch
            }
            repository.saveConnector(
                existingId = item.id,
                kind = ConnectorKind.safeParse(item.kind),
                name = item.name,
                endpointOrRepo = item.endpointOrRepo,
                modelId = item.modelId,
                description = item.description,
                enabled = item.enabled,
                hasKey = false
            )
            _toastMessage.value = "Removed local key for ${item.name}"
            refreshVaultHealth()
        }
    }

    fun refreshVaultHealth() {
        viewModelScope.launch {
            _vaultHealth.value = withContext(Dispatchers.IO) { keyStore.inspectVaultHealth() }
        }
    }

    private fun launchVaultTask(action: () -> String) {
        if (_vaultBusy.value) return
        viewModelScope.launch {
            _vaultBusy.value = true
            try {
                val message = withContext(Dispatchers.IO) {
                    val text = action()
                    _vaultHealth.value = keyStore.inspectVaultHealth()
                    text
                }
                _toastMessage.value = message
            } finally {
                _vaultBusy.value = false
            }
        }
    }

    fun rotateMasterVaultKey() = launchVaultTask {
        val ok = keyStore.rotateKey()
        if (ok) {
            "Master Keystore key rotated cleanly"
        } else {
            "Key rotation skipped; previous key & secrets preserved"
        }
    }

    fun purgeOrphanedVaultKeys() = launchVaultTask {
        val removed = keyStore.purgeUnreadableEntries()
        if (removed > 0) {
            "Purged $removed unreadable vault entr${if (removed == 1) "y" else "ies"}"
        } else {
            "No unreadable entries removed"
        }
    }

    fun runFullDeviceDiagnostics() {
        if (_diagRunning.value) return
        diagJob?.cancel()
        diagJob = viewModelScope.launch {
            _diagRunning.value = true
            _diagProgress.value = 0 to 22
            _diagLabel.value = "Starting full APK self-check…"
            try {
                val report = OnDeviceDiagnosticEngine.runAll(
                    context = appContext,
                    keyStore = keyStore,
                    userId = userId,
                    isCloudAuthorized = repository.isCloudAuthorized,
                    pendingSyncCount = syncStatus.value.pendingCount,
                    onProgress = { completed, total, label ->
                        _diagProgress.value = completed to total
                        _diagLabel.value = label
                    }
                )
                _diagReport.value = report
                _vaultHealth.value = withContext(Dispatchers.IO) { keyStore.inspectVaultHealth() }
                _toastMessage.value = "Diagnostics complete: ${report.passCount} PASS · ${report.warnCount} WARN · ${report.failCount} FAIL"
            } catch (ce: CancellationException) {
                throw ce
            } catch (e: Exception) {
                _toastMessage.value = "Diagnostics stopped: ${e.localizedMessage ?: "unexpected error"}"
            } finally {
                _diagRunning.value = false
            }
        }
    }

    fun addPlugin(name: String, endpoint: String, description: String) {
        if (name.isBlank()) return
        viewModelScope.launch {
            repository.saveConnector(
                kind = ConnectorKind.PLUGIN,
                name = name,
                endpointOrRepo = endpoint.ifBlank { "webhook://local" },
                modelId = "",
                description = description.ifBlank { "Custom plugin connector" },
                enabled = true,
                hasKey = false
            )
            _toastMessage.value = "Plugin '$name' added"
        }
    }

    fun triggerWebhook(item: CachedConnectorEntity) {
        viewModelScope.launch {
            val res = integrations.sendWebhook(
                item.endpointOrRepo,
                "forge.manual_trigger",
                "Project: ${_codexTitle.value}"
            )
            _toastMessage.value = res.getOrElse { it.localizedMessage ?: "Webhook failed" }
        }
    }

    fun toggleConnector(item: CachedConnectorEntity) {
        viewModelScope.launch { repository.toggleConnector(item) }
    }

    fun deleteConnector(item: CachedConnectorEntity) {
        val keyId = providerKeyId(item.name)
        val sharedKeyExists = connectors.value.any {
            it.id != item.id && it.kind == ConnectorKind.PROVIDER.name && providerKeyId(it.name) == keyId
        }
        viewModelScope.launch {
            var keyDeleteFailed = false
            if (!sharedKeyExists) {
                keyDeleteFailed = !withContext(Dispatchers.IO) { keyStore.removeKey(keyId) }
            }
            if (activeProviderId.value == item.id) {
                preferences.setActiveProvider("firebase_ai_logic")
            }
            repository.deleteConnector(item.id)
            if (keyDeleteFailed) {
                _toastMessage.value = "Connector deleted, but local key could not be cleared."
            }
        }
    }

    fun fetchGitHubRepo(input: String) {
        if (input.isBlank()) return
        if (!isPluginEnabled(EcosystemCatalog.PLUGIN_GITHUB_CLONER)) {
            _repoState.value = RepoState.Error("GitHub Repo Cloner plugin is disabled. Re-enable it in Plugins.")
            return
        }
        viewModelScope.launch {
            _repoState.value = RepoState.Loading
            val result = integrations.fetchGitHubRepo(input)
            result.onSuccess { info ->
                _repoState.value = RepoState.Loaded(info)
            }.onFailure { err ->
                _repoState.value = RepoState.Error(err.localizedMessage ?: "Unable to fetch GitHub repository.")
            }
        }
    }

    fun installGitHubRepo(info: GitHubRepoInfo) {
        cloneGitHubRepo(info.fullName, info.defaultBranch, info)
    }

    fun cloneGitHubRepo(rawInput: String, branchOverride: String? = null, knownInfo: GitHubRepoInfo? = null) {
        if (!isPluginEnabled(EcosystemCatalog.PLUGIN_GITHUB_CLONER)) {
            _cloneState.value = CloneState.Error("GitHub Repo Cloner plugin is disabled. Re-enable it in Plugins.")
            return
        }
        val slug = integrations.normalizeGitHubSlug(rawInput)
        if (!slug.contains("/")) {
            _cloneState.value = CloneState.Error("Enter owner/repo or a full GitHub URL.")
            return
        }
        viewModelScope.launch {
            _cloneState.value = CloneState.Cloning("Inspecting $slug…")
            val info = knownInfo ?: integrations.fetchGitHubRepo(slug).getOrElse { err ->
                _cloneState.value = CloneState.Error(err.localizedMessage ?: "Failed to inspect $slug")
                return@launch
            }
            _repoState.value = RepoState.Loaded(info)
            val branch = branchOverride?.takeIf { it.isNotBlank() } ?: info.defaultBranch
            val result = cloner.cloneRepository(info.fullName, branch) { step ->
                _cloneState.value = CloneState.Cloning(step)
            }
            result.onSuccess { summary ->
                _cloneState.value = CloneState.Success(summary)
                refreshClonedRepos()
                openClonedRepo(summary)
                repository.saveConnector(
                    kind = ConnectorKind.GITHUB_REPO,
                    name = info.fullName.substringAfter("/"),
                    endpointOrRepo = info.fullName,
                    modelId = branch,
                    description = "${info.language} · ★ ${info.stars} · ${summary.fileCount} files cloned locally".take(900),
                    enabled = true,
                    hasKey = false
                )
                repository.saveProject(
                    title = "Repo: ${info.fullName.substringAfter("/")}",
                    kind = ProjectKind.CODE,
                    prompt = "Cloned from GitHub ${info.htmlUrl}",
                    code = buildString {
                        append("# ${info.fullName}\n")
                        append("URL: ${info.htmlUrl}\n")
                        append("Branch: $branch | Language: ${info.language} | Stars: ${info.stars}\n")
                        append("Downloaded: ${summary.fileCount} files (${summary.totalBytes / 1024} KB)\n\n")
                        append("## Files Preview\n")
                        info.files.take(60).forEach { append("- $it\n") }
                        append("\n## README\n")
                        append(info.readmePreview)
                    },
                    language = "markdown",
                    tags = listOf("github", info.language.lowercase())
                )
                _toastMessage.value = "Cloned ${summary.fileCount} files from ${info.fullName}"
            }.onFailure { err ->
                _cloneState.value = CloneState.Error(err.localizedMessage ?: "Failed to clone repository.")
            }
        }
    }

    suspend fun refreshClonedRepos() {
        _clonedRepos.value = cloner.listClonedRepos()
    }

    fun openClonedRepo(summary: ClonedRepoSummary) {
        _activeClonedRepo.value = summary
        viewModelScope.launch {
            _clonedFiles.value = cloner.listFiles(summary.id)
        }
    }

    fun clearActiveClonedRepo() {
        _activeClonedRepo.value = null
        _clonedFiles.value = emptyList()
    }

    fun previewClonedFile(entry: ClonedFileEntry) {
        val repo = _activeClonedRepo.value ?: return
        if (entry.isDirectory || entry.isBinary) {
            _toastMessage.value = if (entry.isBinary) "Binary asset (${entry.name})" else "Folder: ${entry.name}"
            return
        }
        viewModelScope.launch {
            cloner.readFileText(repo.id, entry.relativePath).onSuccess { text ->
                _previewedRepoFile.value = entry.relativePath to text
            }.onFailure { err ->
                _toastMessage.value = err.localizedMessage ?: "Unable to read file"
            }
        }
    }

    fun dismissPreviewedRepoFile() {
        _previewedRepoFile.value = null
    }

    fun openClonedFileInCodex(relativePath: String, content: String) {
        _previewedRepoFile.value = null
        _selectedProjectId.value = null
        _codexTitle.value = relativePath.substringAfterLast("/")
        _codexCode.value = content
        _subScreen.value = SubScreen.NONE
        _activeTab.value = AppTab.CODEX
        _toastMessage.value = "Opened ${relativePath.substringAfterLast("/")} in Codex"
    }

    fun deleteClonedRepo(summary: ClonedRepoSummary) {
        viewModelScope.launch {
            cloner.deleteRepo(summary.id)
            if (_activeClonedRepo.value?.id == summary.id) {
                _activeClonedRepo.value = null
                _clonedFiles.value = emptyList()
            }
            refreshClonedRepos()
            _toastMessage.value = "Deleted local clone ${summary.fullName}"
        }
    }

    // --- Deploy & Export ---
    fun recordDeployConfig(target: DeployTarget, projectTitle: String = _codexTitle.value, status: String = "READY") {
        val cfg = DeployTemplates.generateConfig(target, projectTitle)
        viewModelScope.launch {
            repository.saveDeployRecord(
                projectTitle = projectTitle,
                target = target,
                configText = cfg,
                status = status
            )
            if (target != DeployTarget.WEB_ZIP && target != DeployTarget.HTML_SINGLE) {
                _codexTitle.value = target.fileName
                _codexCode.value = cfg
            }
            _toastMessage.value = if (status == "EXPORTED") "Exported ${target.label}" else "Generated ${target.fileName}"
        }
    }

    private fun isPluginEnabled(endpoint: String): Boolean =
        EcosystemCatalog.isPluginEnabledFor(connectors.value, endpoint)

    private fun checkRuntimePluginGate(
        language: RuntimeLanguage,
        mode: ExecutionMode,
        customSandboxUrl: String
    ): ExecutionResult? {
        val useCloud = when (mode) {
            ExecutionMode.ON_DEVICE -> false
            ExecutionMode.CLOUD_SANDBOX -> language != RuntimeLanguage.WASM &&
                language != RuntimeLanguage.BLOOD &&
                language != RuntimeLanguage.MUNGIL
            ExecutionMode.AUTO -> !language.supportsOnDevice
        }
        if (useCloud) {
            if (customSandboxUrl.isBlank() && !isPluginEnabled(EcosystemCatalog.PLUGIN_WANDBOX_CLOUD)) {
                return ExecutionResult(
                    language = language,
                    modeUsed = "PLUGIN OFF",
                    compilerName = "Cloud Compiler Sandbox",
                    stdout = "",
                    stderr = "Cloud Compiler Sandbox plugin is disabled. Re-enable it in Plugins & GitHub or configure a custom sandbox URL.",
                    exitCode = 126,
                    elapsedMs = 0L,
                    ok = false
                )
            }
            return null
        }
        val endpoint = EcosystemCatalog.onDevicePluginEndpointFor(language.id)
        if (!isPluginEnabled(endpoint)) {
            val pluginLabel = if (endpoint == EcosystemCatalog.PLUGIN_LOCAL_V8_WASM) {
                "Node.js / WASM Engine"
            } else {
                "Kotlin Micro-Engines"
            }
            return ExecutionResult(
                language = language,
                modeUsed = "PLUGIN OFF",
                compilerName = pluginLabel,
                stdout = "",
                stderr = "$pluginLabel plugin is disabled. Re-enable it in Plugins & GitHub to execute ${language.label} offline.",
                exitCode = 126,
                elapsedMs = 0L,
                ok = false
            )
        }
        return null
    }

    private suspend fun loadScaledBitmap(uri: Uri): Bitmap = withContext(Dispatchers.IO) {
        val maxDim = if (visualTier.value == VisualTier.POTATO) 1024 else 1280
        // Pass 1: decode bounds only (zero pixel allocation)
        val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        appContext.contentResolver.openInputStream(uri)?.use {
            BitmapFactory.decodeStream(it, null, boundsOpts)
        } ?: throw IllegalStateException("Could not open selected image.")

        val width = boundsOpts.outWidth
        val height = boundsOpts.outHeight
        if (width <= 0 || height <= 0) {
            throw IllegalStateException("Unsupported or corrupted image file.")
        }
        if (width > 32_768 || height > 32_768) {
            throw IllegalStateException("Image dimensions exceed safe decoding limit (32768 px).")
        }

        var sampleSize = 1
        val largest = maxOf(width, height)
        if (largest > maxDim) {
            while ((largest / (sampleSize * 2)) >= maxDim) {
                sampleSize *= 2
            }
        }

        // Pass 2: decode subsampled bitmap to prevent OOM/GC spikes on 4GB phones
        val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sampleSize }
        val raw = appContext.contentResolver.openInputStream(uri)?.use {
            BitmapFactory.decodeStream(it, null, decodeOpts)
        } ?: throw IllegalStateException("Unsupported image format.")

        val scale = minOf(1f, maxDim.toFloat() / maxOf(raw.width, raw.height))
        if (scale < 1f) {
            val scaled = raw.scale(
                (raw.width * scale).toInt().coerceAtLeast(1),
                (raw.height * scale).toInt().coerceAtLeast(1),
                filter = true
            )
            if (scaled !== raw) raw.recycle()
            scaled
        } else raw
    }

    private suspend fun readBytesBounded(uri: Uri): ByteArray = withContext(Dispatchers.IO) {
        val stream = appContext.contentResolver.openInputStream(uri)
            ?: throw IllegalStateException("Could not open selected file.")
        val buffer = ByteArrayOutputStream()
        val chunk = ByteArray(8192)
        stream.use { input ->
            var read = input.read(chunk)
            while (read != -1) {
                buffer.write(chunk, 0, read)
                if (buffer.size() > MAX_INLINE_BYTES) {
                    throw IllegalStateException("File exceeds 16MB inline limit. Pick a shorter clip.")
                }
                read = input.read(chunk)
            }
        }
        buffer.toByteArray()
    }

    override fun onCleared() {
        stopCloudListeners()
        syncJob?.cancel()
        codexRunJob?.cancel()
        diagJob?.cancel()
        networkCallback?.let { cb ->
            runCatching { connectivityManager?.unregisterNetworkCallback(cb) }
        }
        networkCallback = null
        musicPlayJob?.cancel()
        audioEngine.release()
        super.onCleared()
    }
}
