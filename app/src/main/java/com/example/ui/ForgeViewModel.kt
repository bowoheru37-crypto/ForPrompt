package com.example.ui

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.Uri
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.core.SecureKeyStore
import com.example.core.StudioPreferences
import com.example.core.runCatchingPreservingCancellation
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
import com.example.ui.components.detectCodeLanguage
import com.example.data.io.WorkspaceBundleIo
import com.example.data.io.readBoundedBytes
import com.example.data.network.IntegrationsClient
import com.example.data.network.ProviderChatMessage
import com.example.data.network.NetworkConnectivityPolicy
import com.example.data.repository.ForgeRepository
import com.example.data.network.RemoteEndpointPolicy
import com.example.data.runtime.ExecutionMode
import com.example.data.runtime.ExecutionResult
import com.example.data.runtime.JsWasmSandboxRunner
import com.example.data.runtime.PolyglotRuntimeEngine
import com.example.data.runtime.RuntimeLanguage
import com.example.data.runtime.RuntimeTemplates
import com.example.data.visual.ScenePreset
import com.example.data.visual.VisualLexiconEngine
import com.example.data.visual.VisualTier
import com.google.firebase.ai.type.content
import java.io.OutputStream
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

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

internal fun codexSaveStatusMessage(
    isCloudAuthorized: Boolean,
    isCloudConnected: Boolean,
    hasSyncError: Boolean
): String = when {
    !isCloudAuthorized -> "Saved locally; sign in to enable cloud sync."
    isCloudConnected && !hasSyncError -> "Saved locally and synced to cloud."
    else -> "Saved locally; cloud sync is pending."
}

private data class ActiveExternalProvider(
    val connector: CachedConnectorEntity,
    val apiKey: String?
)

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
        private val KEY_ID_REGEX = Regex("[^a-z0-9]+")

        /** Legacy key slot used by earlier releases; retained only for guarded migration. */
        fun providerKeyId(name: String): String =
            name.lowercase().replace(KEY_ID_REGEX, "_")

        /** Collision-resistant device-vault slot derived from the stable connector document ID. */
        fun providerCredentialId(connectorId: String): String {
            require(connectorId.isNotBlank() && connectorId.length <= 120) {
                "A valid connector ID is required for provider credential isolation."
            }
            val digest = java.security.MessageDigest.getInstance("SHA-256")
                .digest(connectorId.toByteArray(Charsets.UTF_8))
            val suffix = digest.joinToString("") { byte ->
                (byte.toInt() and 0xff).toString(16).padStart(2, '0')
            }
            return "provider_$suffix"
        }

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
                        keyStore = SecureKeyStore(app, userId)
                    )
                }
            }
    }

    private val connectivityManager = appContext.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
    private var networkCallbackRegistered = false
    private var lastValidatedNetwork: Network? = null
    private var pendingCloudSync: Deferred<Result<Int>>? = null

    private val networkCallback = object : ConnectivityManager.NetworkCallback() {
        override fun onCapabilitiesChanged(network: Network, capabilities: NetworkCapabilities) {
            if (NetworkConnectivityPolicy.isValidatedInternet(capabilities)) {
                if (lastValidatedNetwork != network) {
                    lastValidatedNetwork = network
                    viewModelScope.launch { enqueuePendingCloudSync() }
                }
            } else if (lastValidatedNetwork == network) {
                lastValidatedNetwork = null
            }
        }

        override fun onLost(network: Network) {
            if (lastValidatedNetwork == network) lastValidatedNetwork = null
        }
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

    // --- Polyglot Runtime Lab (offline interpreters + isolated WebView/WASM + guarded cloud compiler) ---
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
    private var codexRunCounter = 0

    init {
        viewModelScope.launch {
            runCatching { VisualLexiconEngine.ensureLoaded(appContext) }
            _scenePresets.value = VisualLexiconEngine.presets
            _lexiconCount.value = VisualLexiconEngine.terms.size
        }
        viewModelScope.launch { refreshClonedRepos() }
        startCloudListeners()
        startNetworkSyncMonitor()
    }

    private fun startNetworkSyncMonitor() {
        val manager = connectivityManager ?: return
        if (!repository.isCloudAuthorized || networkCallbackRegistered) return
        try {
            manager.registerDefaultNetworkCallback(networkCallback)
            networkCallbackRegistered = true
        } catch (_: Exception) {
            Log.w(TAG, "Automatic cloud sync monitoring is unavailable; manual sync remains available.")
        }
    }

    private fun enqueuePendingCloudSync(): Deferred<Result<Int>>? {
        if (!repository.isCloudAuthorized) return null
        val running = pendingCloudSync
        if (running != null && running.isActive) return running

        val next = viewModelScope.async { repository.pushPendingToCloud() }
        pendingCloudSync = next
        next.invokeOnCompletion {
            if (pendingCloudSync === next) pendingCloudSync = null
        }
        return next
    }

    private fun startCloudListeners() {
        if (repository.isCloudAuthorized) {
            viewModelScope.launch { repository.syncProjectsFromCloud().collect {} }
            viewModelScope.launch { repository.syncMessagesFromCloud().collect {} }
            viewModelScope.launch { repository.syncBrainFromCloud().collect {} }
            viewModelScope.launch { repository.syncConnectorsFromCloud().collect {} }
            viewModelScope.launch { repository.syncDeployRecordsFromCloud().collect {} }
        }
        viewModelScope.launch {
            kotlinx.coroutines.delay(1000)
            val existingEndpoints = connectors.value.mapTo(hashSetOf()) { it.endpointOrRepo }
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
    fun openPreview(title: String, html: String) { _previewHtml.value = title to html }
    fun closePreview() { _previewHtml.value = null }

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
            if (providerId != "firebase_ai_logic") {
                val provider = connectors.value.firstOrNull {
                    it.id == providerId &&
                        it.userId == userId &&
                        it.kind == ConnectorKind.PROVIDER.name &&
                        it.enabled
                }
                if (provider == null) {
                    _toastMessage.value = "Select an enabled provider profile from this workspace."
                    return@launch
                }
                if (provider.modelId.isBlank()) {
                    _toastMessage.value = "Set a model ID before selecting this provider."
                    return@launch
                }
            }
            preferences.setActiveProvider(providerId)
            _toastMessage.value = if (providerId == "firebase_ai_logic") {
                "Using built-in Firebase AI Logic"
            } else {
                "Text generation routed to the selected provider"
            }
        }
    }

    fun activeTags(): List<String> {
        val preset = _scenePresets.value.firstOrNull { it.key == selectedPresetKey.value }
        return preset?.tags ?: listOf("mobile", "game")
    }

    fun buildQEngineProfileJson(): String =
        VisualLexiconEngine.buildExportProfileJson(visualTier.value, activeTags())

    private fun buildAiContextBlock(includeVisualRuntime: Boolean, query: String? = null): String = buildString {
        val pinned = customInstruction.value.trim()
        if (pinned.isNotBlank()) {
            append("\n[User Custom Instruction]\n$pinned\n")
        }
        if (isPluginEnabled("tool://auto-brain")) {
            append(gemini.buildBrainInjection(brainItems.value, query))
        }
        if (includeVisualRuntime && VisualLexiconEngine.terms.isNotEmpty()) {
            append(VisualLexiconEngine.formatRuntimeContextForAi(visualTier.value, activeTags()))
        }
    }

    /**
     * Read the connector-scoped secret. Legacy name-derived slots are migrated only when
     * no other enabled/disabled provider profile without a connector-scoped secret can
     * still reference that same legacy slot. Ambiguous legacy keys are never guessed.
     */
    private suspend fun resolveProviderCredential(provider: CachedConnectorEntity): String? {
        require(provider.userId == userId && provider.kind == ConnectorKind.PROVIDER.name) {
            "Provider credentials can only be accessed by their owning workspace."
        }
        return withContext(Dispatchers.IO) {
            if (!provider.hasKey) return@withContext null

            val scopedId = providerCredentialId(provider.id)
            keyStore.getKey(scopedId)?.let { return@withContext it }

            val legacyId = providerKeyId(provider.name)
            if (keyStore.isLegacyCredentialAmbiguous(legacyId)) {
                throw IllegalStateException(
                    "This legacy credential slot was previously shared by multiple provider profiles. Rotate/re-enter a separate key for this profile before use."
                )
            }
            val ambiguousLegacyOwner = connectors.value.any { other ->
                other.id != provider.id &&
                    other.userId == userId &&
                    other.kind == ConnectorKind.PROVIDER.name &&
                    other.hasKey &&
                    providerKeyId(other.name) == legacyId &&
                    keyStore.getKey(providerCredentialId(other.id)) == null
            }
            if (ambiguousLegacyOwner) {
                keyStore.markLegacyCredentialAmbiguous(legacyId)
                throw IllegalStateException(
                    "This legacy credential slot is shared by multiple provider profiles. Rotate/re-enter a key separately for each profile before using it."
                )
            }

            val legacyKey = keyStore.getKey(legacyId)
                ?: throw IllegalStateException(
                    "The provider credential is missing from this device vault. Re-enter the key in Providers."
                )
            if (!keyStore.saveKey(scopedId, legacyKey)) {
                throw IllegalStateException("The legacy provider key could not be migrated to its isolated vault slot.")
            }
            if (!keyStore.removeKey(legacyId)) {
                keyStore.removeKey(scopedId)
                throw IllegalStateException("The legacy provider key could not be safely retired after migration.")
            }
            legacyKey
        }
    }

    private suspend fun hasOtherLegacyProviderCredentialConsumer(
        provider: CachedConnectorEntity
    ): Boolean = withContext(Dispatchers.IO) {
        val legacyId = providerKeyId(provider.name)
        connectors.value.any { other ->
            other.id != provider.id &&
                other.userId == userId &&
                other.kind == ConnectorKind.PROVIDER.name &&
                other.hasKey &&
                providerKeyId(other.name) == legacyId &&
                keyStore.getKey(providerCredentialId(other.id)) == null
        }
    }

    private suspend fun removeLegacyProviderCredentialIfUnshared(
        provider: CachedConnectorEntity
    ): Boolean {
        if (hasOtherLegacyProviderCredentialConsumer(provider)) return true
        return withContext(Dispatchers.IO) {
            val legacyId = providerKeyId(provider.name)
            // Never clear the fail-closed marker unless the old secret is confirmed removed.
            if (!keyStore.removeKey(legacyId)) return@withContext false
            keyStore.clearLegacyCredentialAmbiguous(legacyId)
        }
    }

    private suspend fun resolveActiveExternalProvider(): ActiveExternalProvider? {
        val selectedId = activeProviderId.value
        if (selectedId == "firebase_ai_logic") return null

        val provider = connectors.value.firstOrNull {
            it.id == selectedId &&
                it.userId == userId &&
                it.kind == ConnectorKind.PROVIDER.name &&
                it.enabled
        } ?: throw IllegalStateException(
            "The selected provider is unavailable or disabled. Select an enabled profile or Firebase AI Logic."
        )
        require(provider.modelId.isNotBlank()) {
            "The selected provider has no model ID. Edit the profile before generating."
        }

        val apiKey = resolveProviderCredential(provider)
        return ActiveExternalProvider(provider, apiKey)
    }

    private fun selectedTextModelName(builtInModel: String = GeminiService.MODEL_HYDROGEN): String {
        if (activeProviderId.value == "firebase_ai_logic") return builtInModel
        return connectors.value.firstOrNull {
            it.id == activeProviderId.value &&
                it.userId == userId &&
                it.kind == ConnectorKind.PROVIDER.name
        }?.modelId?.trim()?.take(80)?.ifBlank { "custom-provider" } ?: "custom-provider"
    }

    /**
     * Text-only generation route. External provider failures are surfaced directly; they
     * never silently fall back to Firebase and bypass the user's explicit provider choice.
     * Provider endpoints currently return one bounded completed response, not token SSE.
     */
    private suspend fun routeTextPrompt(
        prompt: String,
        instructions: String? = null,
        useSearch: Boolean = false,
        onPartial: (String) -> Unit
    ): String {
        val provider = resolveActiveExternalProvider()
            ?: return gemini.streamPrompt(prompt, instructions, useSearch, onPartial)

        require(!useSearch) {
            "Search-grounded generation requires Firebase AI Logic. Select it in Providers for Search mode."
        }
        val messages = buildList {
            instructions?.trim()?.takeIf { it.isNotEmpty() }?.let {
                add(ProviderChatMessage(role = "system", content = it))
            }
            add(ProviderChatMessage(role = "user", content = prompt))
        }
        return integrations.completeProviderChat(
            baseUrl = provider.connector.endpointOrRepo,
            modelId = provider.connector.modelId,
            apiKey = provider.apiKey,
            messages = messages,
            onComplete = onPartial
        )
    }

    fun toggleDarkMode() {
        viewModelScope.launch {
            preferences.setDarkMode(!darkMode.value)
        }
    }

    fun forceCloudSync() {
        viewModelScope.launch {
            val sync = enqueuePendingCloudSync()
                ?: viewModelScope.async { repository.pushPendingToCloud() }
            val res = sync.await()
            res.onSuccess { count ->
                _toastMessage.value = if (count > 0) "Synced $count pending item(s)" else "Cloud is up to date"
            }.onFailure { err ->
                _toastMessage.value = err.localizedMessage ?: "Offline — changes safely queued locally"
            }
        }
    }

    // --- Unified One-Prompt Forge ---
    fun runUnifiedForge(prompt: String, kind: ProjectKind) {
        val clean = prompt.trim()
        if (clean.isEmpty()) {
            _toastMessage.value = "Enter a prompt to forge"
            return
        }
        viewModelScope.launch {
            _studioGenState.value = GenState.Loading
            try {
                val brainCtx = buildAiContextBlock(
                    includeVisualRuntime = kind in setOf(
                        ProjectKind.WEB_APP,
                        ProjectKind.GAME,
                        ProjectKind.MULTIMEDIA,
                        ProjectKind.VIDEO_STORYBOARD
                    ),
                    query = clean
                )
                val instruction = when (kind) {
                    ProjectKind.WEB_APP, ProjectKind.GAME ->
                        "Return a complete, single-file responsive mobile-first HTML5 document (with inline CSS and JavaScript, no external paid APIs) that runs smoothly in Android WebView on low-end 720p phones. Use a sleek dark obsidian (#0B0E14) and cyan (#22D3EE) theme.$brainCtx"
                    ProjectKind.MULTIMEDIA ->
                        "Generate a complete multimedia production blueprint including: concept, visual moodboard prompts, audio/music direction, voiceover script, and a clean responsive HTML showcase card.$brainCtx"
                    ProjectKind.VIDEO_STORYBOARD ->
                        "Create a detailed frame-by-frame cinematic video storyboard with scene numbers, durations, camera movement, visual prompt, lighting, and narration script.$brainCtx"
                    ProjectKind.AUDIO ->
                        "Write a polished studio audio/podcast narration script with voice tone cues, pacing markers, and sound FX suggestions.$brainCtx"
                    else ->
                        "Deliver clean, well-structured, production-ready code and architecture guidance.$brainCtx"
                }

                val result = routeTextPrompt(
                    prompt = clean,
                    instructions = instruction,
                    useSearch = false
                ) { partial ->
                    _studioGenState.value = GenState.Streaming(partial)
                }
                if (result.isBlank()) {
                    _studioGenState.value = GenState.Error("Empty response received.")
                    return@launch
                }
                val finalCode = if (kind == ProjectKind.WEB_APP || kind == ProjectKind.GAME) {
                    DeployTemplates.extractHtmlBlock(result)
                } else result

                if (finalCode.length > 100_000) {
                    _studioGenState.value = GenState.Error("Generated source exceeds the 100,000 character Codex/Workspace limit. The result was not saved or opened in Codex.")
                    return@launch
                }
                val title = clean.take(40).replace(Regex("[^A-Za-z0-9 ]"), "").trim().ifBlank { kind.label }
                val lang = if (kind == ProjectKind.WEB_APP || kind == ProjectKind.GAME) "html" else "markdown"
                val saveRes = repository.saveProject(
                    title = title,
                    kind = kind,
                    prompt = clean,
                    code = finalCode,
                    language = lang,
                    modelName = selectedTextModelName(),
                    tags = listOf(kind.label.lowercase())
                )
                saveRes.onSuccess { id ->
                    _selectedProjectId.value = id
                    _codexTitle.value = title
                    _codexCode.value = finalCode
                }
                _studioGenState.value = GenState.Success(finalCode)
                _toastMessage.value = "Saved '$title' to Studio & Codex"
            } catch (e: TimeoutCancellationException) {
                _studioGenState.value = GenState.Error("Request timed out. Please retry.")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Unified forge failed (${e.javaClass.simpleName}).")
                _studioGenState.value = GenState.Error(gemini.formatErrorMessage(e, "Generation failed."))
            }
        }
    }

    // --- Multi-Turn Chat ---
    fun sendChatMessage(
        text: String,
        attachmentUri: Uri? = null,
        attachmentMime: String? = null,
        attachmentLabel: String = "",
        speakReply: Boolean = false
    ) {
        val clean = text.trim()
        if (clean.isEmpty() && attachmentUri == null) return
        val promptText = clean.ifEmpty { "Analyze the attached media and explain key insights." }
        val mode = _chatMode.value

        viewModelScope.launch {
            _chatGenState.value = GenState.Loading
            var bitmap: Bitmap? = null
            var bytes: ByteArray? = null
            try {
                // Snapshot before persisting the new prompt to prevent history duplication.
                val priorMessages = messages.value.takeLast(16)
                val history = priorMessages.map { msg ->
                    content(if (msg.role == "model") "model" else "user") {
                        text(msg.text.take(2000))
                    }
                }
                val externalProvider = resolveActiveExternalProvider()
                if (externalProvider != null && attachmentUri != null) {
                    throw IllegalStateException(
                        "Attachments require Firebase AI Logic. Select Firebase AI Logic in Providers or send a text-only message."
                    )
                }
                if (externalProvider != null && mode == AiMode.SEARCH) {
                    throw IllegalStateException(
                        "Search-grounded chat requires Firebase AI Logic. Select it in Providers to use Search mode."
                    )
                }
                val providerHistory = priorMessages.mapNotNull { msg ->
                    val role = if (msg.role == "model") "assistant" else "user"
                    msg.text.take(2_000).takeIf { it.isNotBlank() }?.let {
                        ProviderChatMessage(role = role, content = it)
                    }
                }
                val chatModelName = selectedTextModelName(mode.modelBadge)
                repository.saveMessage(
                    role = "user",
                    text = promptText,
                    modelName = chatModelName,
                    attachmentLabel = attachmentLabel
                )

                val sysRole = _selectedRole.value.systemPrompt + buildAiContextBlock(includeVisualRuntime = false, query = promptText)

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

                val reply = if (externalProvider != null) {
                    val providerMessages = buildList {
                        add(ProviderChatMessage(role = "system", content = sysRole))
                        addAll(providerHistory)
                        add(ProviderChatMessage(role = "user", content = promptText))
                    }
                    integrations.completeProviderChat(
                        baseUrl = externalProvider.connector.endpointOrRepo,
                        modelId = externalProvider.connector.modelId,
                        apiKey = externalProvider.apiKey,
                        messages = providerMessages
                    ) { partial ->
                        _chatGenState.value = GenState.Streaming(partial)
                    }
                } else {
                    gemini.streamConversation(
                        mode = mode,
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
                    modelName = chatModelName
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
                Log.e(TAG, "Chat failed (${e.javaClass.simpleName}).")
                _chatGenState.value = GenState.Error(gemini.formatErrorMessage(e, "Failed to generate reply."))
            } finally {
                bitmap?.let { if (!it.isRecycled) it.recycle() }
                bytes?.fill(0)
            }
        }
    }

    fun clearChat() {
        val ids = messages.value.map { it.id }
        viewModelScope.launch {
            repository.clearChatHistory(ids).fold(
                onSuccess = {
                    _chatGenState.value = GenState.Idle
                    _toastMessage.value = "Chat history cleared"
                },
                onFailure = { error ->
                    _toastMessage.value = error.localizedMessage ?: "Unable to clear chat history"
                }
            )
        }
    }

    // --- Image Generation (Nano Banana) ---
    fun generateImage(
        prompt: String,
        aspectRatio: String,
        size: String,
        referenceUri: Uri? = null,
        proModel: Boolean = false
    ) {
        val clean = prompt.trim()
        if (clean.isEmpty()) {
            _toastMessage.value = "Describe the image you want to create"
            return
        }
        viewModelScope.launch {
            _imageGenState.value = ImageGenState.Loading
            var refBitmap: Bitmap? = null
            try {
                refBitmap = referenceUri?.let { loadScaledBitmap(it) }
                val selection = VisualLexiconEngine.selectVisualTerms(
                    scene = clean,
                    tags = activeTags(),
                    tier = visualTier.value,
                    budgetChars = 1400
                )
                val finalPrompt = buildString {
                    append(selection.prompt)
                    if (_lexiconNegativeEnabled.value && selection.negativePrompt.isNotBlank()) {
                        append("\nAvoid: ${selection.negativePrompt}")
                    }
                }
                val bmp = gemini.createImage(
                    prompt = finalPrompt,
                    ratioLabel = aspectRatio,
                    resolutionLabel = size,
                    sourcePhoto = refBitmap,
                    proQuality = proModel
                )
                _imageGenState.value = ImageGenState.Success(bmp, clean, aspectRatio, size)
                repository.saveProject(
                    title = clean.take(40).ifBlank { "Generated Image" },
                    kind = ProjectKind.IMAGE,
                    prompt = clean,
                    code = "Image generated ($aspectRatio · $size · QEngine ${visualTier.value.label})\nModel: ${if (proModel) GeminiService.MODEL_IMAGE_PRO else GeminiService.MODEL_IMAGE_FAST}\nOptimized Prompt:\n$finalPrompt",
                    language = "markdown",
                    aspectRatio = aspectRatio,
                    resolution = size,
                    modelName = if (proModel) GeminiService.MODEL_IMAGE_PRO else GeminiService.MODEL_IMAGE_FAST,
                    tags = listOf("image", aspectRatio, size, visualTier.value.id)
                )
            } catch (e: TimeoutCancellationException) {
                _imageGenState.value = ImageGenState.Error("Image generation timed out after 60 seconds.")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Image generation failed (${e.javaClass.simpleName}).")
                _imageGenState.value = ImageGenState.Error(gemini.formatErrorMessage(e, "Image generation failed."))
            } finally {
                refBitmap?.let { if (!it.isRecycled) it.recycle() }
            }
        }
    }

    // --- Web & Game Builder ---
    fun generateWebOrGame(prompt: String, isGame: Boolean) {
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
                val instructions = if (isGame) {
                    "Generate a complete playable single-file HTML5 Canvas mobile game with touch controls, score counter, restart button, smooth 60fps loop optimized for low-entry 720p Android GPUs, and polished dark neon aesthetics. Output valid HTML only.$brainCtx"
                } else {
                    "Generate a complete single-file responsive mobile web application with inline CSS and interactive JavaScript, sleek obsidian/cyan aesthetic, lightweight DOM, and clean UX. Output valid HTML only.$brainCtx"
                }
                val raw = routeTextPrompt(clean, instructions) { partial ->
                    _webGenState.value = GenState.Streaming(partial)
                }
                val html = DeployTemplates.extractHtmlBlock(raw)
                if (html.length > 100_000) {
                    _webGenState.value = GenState.Error("Generated HTML exceeds the 100,000 character Codex/Workspace limit. The result was not saved or opened in Codex.")
                    return@launch
                }
                val title = clean.take(40).replace(Regex("[^A-Za-z0-9 ]"), "").trim().ifBlank { kind.label }
                val res = repository.saveProject(
                    title = title,
                    kind = kind,
                    prompt = clean,
                    code = html,
                    language = "html",
                    modelName = selectedTextModelName(),
                    tags = listOf(if (isGame) "game" else "web", "html5")
                )
                res.onSuccess { id ->
                    _selectedProjectId.value = id
                    _codexTitle.value = title
                    _codexCode.value = html
                }
                _webGenState.value = GenState.Success(html)
                _toastMessage.value = "Ready! Tap Preview to run '$title'"
            } catch (e: TimeoutCancellationException) {
                _webGenState.value = GenState.Error("Generation timed out. Please retry.")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Web/Game generation failed (${e.javaClass.simpleName}).")
                _webGenState.value = GenState.Error(gemini.formatErrorMessage(e, "Failed to build app."))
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
        val clean = prompt.trim()
        if (clean.isEmpty()) return
        viewModelScope.launch {
            _audioGenState.value = GenState.Loading
            try {
                val style = if (twoSpeaker) {
                    "Write a natural two-speaker dialogue podcast/voiceover script with Host A and Host B lines."
                } else {
                    "Write a crisp, expressive single-narrator voiceover script ready for Text-to-Speech playback."
                }
                val result = routeTextPrompt(clean, style) { partial ->
                    _audioGenState.value = GenState.Streaming(partial)
                }
                _audioGenState.value = GenState.Success(result)
                repository.saveProject(
                    title = "Script: ${clean.take(28)}",
                    kind = ProjectKind.AUDIO,
                    prompt = clean,
                    code = result,
                    language = "markdown",
                    modelName = selectedTextModelName(),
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
        viewModelScope.launch {
            _audioGenState.value = GenState.Loading
            var bytes: ByteArray? = null
            try {
                val mime = appContext.contentResolver.getType(uri) ?: "audio/mpeg"
                bytes = readBytesBounded(uri)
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
            } finally {
                bytes?.fill(0)
            }
        }
    }

    fun generateMusic(prompt: String) {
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

    fun togglePlayMusic() {
        val score = _musicScore.value ?: return
        if (_isPlayingMusic.value) {
            audioEngine.stopMelody()
            _isPlayingMusic.value = false
            return
        }
        viewModelScope.launch {
            _isPlayingMusic.value = true
            try {
                audioEngine.playMelody(score.notesHz, score.bpm)
            } finally {
                _isPlayingMusic.value = false
            }
        }
    }

    // --- Video Analysis & Storyboard ---
    fun analyzeVideo(uri: Uri, prompt: String) {
        viewModelScope.launch {
            _videoGenState.value = GenState.Loading
            var bytes: ByteArray? = null
            try {
                val mime = appContext.contentResolver.getType(uri) ?: "video/mp4"
                bytes = readBytesBounded(uri)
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
            } finally {
                bytes?.fill(0)
            }
        }
    }

    fun generateVideoStoryboard(prompt: String, aspectRatio: String) {
        val clean = prompt.trim()
        if (clean.isEmpty()) return
        viewModelScope.launch {
            _videoGenState.value = GenState.Loading
            try {
                val visual = VisualLexiconEngine.selectVisualTerms(
                    scene = clean,
                    tags = activeTags(),
                    tier = visualTier.value,
                    budgetChars = 900
                )
                val ctxBlock = buildAiContextBlock(includeVisualRuntime = true, query = clean)
                val instruction = "Create a cinematic frame-by-frame video storyboard formatted for $aspectRatio video. " +
                    "Include 5 shots with Duration, Camera Motion, Lighting, On-Screen Action, Narration, and an Image Generation Prompt for each frame. " +
                    "Apply QEngine visual direction (900-char prompt budget): ${visual.prompt}. Avoid: ${visual.negativePrompt}.$ctxBlock"
                val out = routeTextPrompt(clean, instruction) { partial ->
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
                    modelName = selectedTextModelName(),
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
        if (project.code.length > 100_000) {
            _toastMessage.value = "Project source exceeds the 100,000 character Codex editor limit. The current draft was preserved."
            return
        }
        _selectedProjectId.value = project.id
        _codexTitle.value = project.title
        _codexCode.value = project.code
        _subScreen.value = SubScreen.NONE
        _activeTab.value = AppTab.CODEX
    }

    fun updateCodexDraft(title: String, code: String) {
        if (code.length > 100_000) {
            _toastMessage.value = "Source exceeds the 100,000 character editor limit. The existing draft was preserved."
            return
        }
        _codexTitle.value = title
        _codexCode.value = code
    }

    fun saveCodexProject(kind: ProjectKind = ProjectKind.WEB_APP) {
        viewModelScope.launch {
            val lang = if (_codexCode.value.contains("<html", ignoreCase = true)) "html" else "markdown"
            val res = repository.saveProject(
                existingId = _selectedProjectId.value,
                title = _codexTitle.value,
                kind = kind,
                prompt = "Edited in Codex",
                code = _codexCode.value,
                language = lang
            )
            res.onSuccess { id ->
                _selectedProjectId.value = id
                val status = repository.syncStatus.value
                _toastMessage.value = codexSaveStatusMessage(
                    isCloudAuthorized = repository.isCloudAuthorized,
                    isCloudConnected = status.isCloudConnected,
                    hasSyncError = !status.lastError.isNullOrBlank()
                )
            }
        }
    }

    fun createNewCodexFile() {
        _selectedProjectId.value = null
        _codexTitle.value = "untitled-${System.currentTimeMillis() % 1000}.html"
        _codexCode.value = "<!DOCTYPE html>\n<html><body style='background:#0B0E14;color:#22D3EE;font-family:sans-serif;padding:24px'><h2>New Forge Canvas</h2></body></html>"
    }

    fun generateCodeFromPrompt(prompt: String) {
        val clean = prompt.trim()
        if (clean.isEmpty()) return
        val current = _codexCode.value
        viewModelScope.launch {
            _codexAiState.value = GenState.Loading
            try {
                val ctx = buildAiContextBlock(includeVisualRuntime = true, query = clean)
                val fullPrompt = """
                    User request: $clean
                    Current file (${_codexTitle.value}):
                    $current
                    Produce a complete, clean, working single-file output optimized for mobile WebView on low-entry devices. Return the updated file only.$ctx
                """.trimIndent()
                val out = routeTextPrompt(fullPrompt) { partial ->
                    _codexAiState.value = GenState.Streaming(partial)
                }
                _codexCode.value = DeployTemplates.extractHtmlBlock(out)
                _codexAiState.value = GenState.Success("Applied AI update to ${_codexTitle.value}.")
                _toastMessage.value = "Code generated in ${_codexTitle.value}"
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _codexAiState.value = GenState.Error(gemini.formatErrorMessage(e, "Code generation failed."))
            }
        }
    }

    fun transformCodexWithAi(action: String) {
        val code = _codexCode.value
        if (code.isBlank()) return
        viewModelScope.launch {
            _codexAiState.value = GenState.Loading
            try {
                val ctx = buildAiContextBlock(includeVisualRuntime = action == "QENGINE" || action == "REFACTOR", query = "$action $code")
                val prompt = when (action) {
                    "REFACTOR" -> "Refactor and optimize this code for cleaner mobile performance and polish. Return ONLY the updated complete file:$ctx\n\n$code"
                    "QENGINE" -> "Apply QEngine Visual Lexicon v2 optimizations for ${visualTier.value.label} mobile hardware (reduce overdraw, avoid blur filters, prefer CSS transforms, cap particles, keep smooth 60fps). Return ONLY the optimized complete file:$ctx\n\n$code"
                    "EXPLAIN" -> "Briefly explain how this code works and list 3 high-impact upgrades:\n\n$code"
                    else -> "Review this code for bugs, accessibility, and responsive layout improvements. Return ONLY the improved complete file:$ctx\n\n$code"
                }
                val out = routeTextPrompt(prompt) { partial ->
                    _codexAiState.value = GenState.Streaming(partial)
                }
                if (action != "EXPLAIN") {
                    _codexCode.value = DeployTemplates.extractHtmlBlock(out)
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
            repository.deleteProject(id).fold(
                onSuccess = {
                    if (_selectedProjectId.value == id) _selectedProjectId.value = null
                    _toastMessage.value = "Project deleted"
                },
                onFailure = { error ->
                    _toastMessage.value = error.localizedMessage ?: "Unable to delete project"
                }
            )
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
        viewModelScope.launch {
            repository.deleteBrainItem(id).fold(
                onSuccess = { _toastMessage.value = "Knowledge item deleted" },
                onFailure = { error ->
                    _toastMessage.value = error.localizedMessage ?: "Unable to delete knowledge item"
                }
            )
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
        if (cleanInput.length > 100_000) {
            _toastMessage.value = "Pipeline input exceeds the 100,000 character safety limit."
            return
        }
        viewModelScope.launch {
            _skillRunState.value = GenState.Loading
            try {
                var currentInput = cleanInput
                val stepLogs = StringBuilder()
                val ctx = buildAiContextBlock(includeVisualRuntime = true, query = cleanInput)

                skills.forEachIndexed { idx, skill ->
                    val stepLabel = "Step ${idx + 1}/${skills.size}: ${skill.title}"
                    _skillRunState.value = GenState.Streaming("$stepLabel — running…\n\n$stepLogs")
                    val instructions = "Execute the modular AI skill '${skill.title}'. Follow its directive accurately and return crisp, ready-to-use output.\n" +
                        "Skill Directive:\n${skill.content}$ctx"
                    val out = routeTextPrompt(
                        prompt = currentInput,
                        instructions = instructions
                    ) { partial ->
                        _skillRunState.value = GenState.Streaming("$stepLabel\n$partial")
                    }
                    if (out.isBlank()) {
                        throw IllegalStateException("Step ${idx + 1} (${skill.title}) returned empty output.")
                    }
                    if (out.length > 100_000 ||
                        stepLogs.length + out.length + skill.title.length + 32 > 100_000
                    ) {
                        throw IllegalStateException("Skill pipeline output exceeds the 100,000 character Workspace/Codex limit. The previous project was preserved.")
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
                    modelName = selectedTextModelName(),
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
                Log.e(TAG, "Skill pipeline failed (${e.javaClass.simpleName}).")
                _skillRunState.value = GenState.Error(gemini.formatErrorMessage(e, "Skill execution failed."))
            }
        }
    }

    fun clearSkillRunState() {
        _skillRunState.value = GenState.Idle
    }

    // --- Universal Import / Export Helpers (Zero-permission SAF) ---
    suspend fun exportMusicWav(outputStream: OutputStream): Result<Unit> =
        runCatchingPreservingCancellation {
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
            bundle.visualTierId?.let { tierId ->
                VisualTier.entries.firstOrNull { it.id == tierId }?.let {
                    preferences.setVisualTier(it.id)
                }
            }
            bundle.selectedPresetKey?.let { preferences.setSelectedPresetKey(it) }
            bundle.customInstruction?.let { preferences.setCustomInstruction(it) }

            var savedProjects = 0
            var savedBrainItems = 0
            var cloudSyncFailures = 0
            var localSaveFailures = 0
            bundle.projects.forEach { project ->
                try {
                    val result = repository.saveProject(
                        title = project.title,
                        kind = project.kind,
                        prompt = project.prompt,
                        code = project.code,
                        language = project.language,
                        aspectRatio = project.aspectRatio,
                        resolution = project.resolution,
                        modelName = project.modelName,
                        tags = project.tags,
                        starred = project.starred
                    )
                    savedProjects++
                    if (result.isFailure) cloudSyncFailures++
                } catch (cancelled: kotlinx.coroutines.CancellationException) {
                    throw cancelled
                } catch (_: Exception) {
                    localSaveFailures++
                }
            }
            bundle.brainItems.forEach { item ->
                try {
                    val result = repository.saveBrainItem(
                        category = item.category,
                        title = item.title,
                        content = item.content,
                        enabled = item.enabled,
                        tags = item.tags
                    )
                    savedBrainItems++
                    if (result.isFailure) cloudSyncFailures++
                } catch (cancelled: kotlinx.coroutines.CancellationException) {
                    throw cancelled
                } catch (_: Exception) {
                    localSaveFailures++
                }
            }
            val summary = "Imported locally: $savedProjects/${bundle.projects.size} project(s) and " +
                "$savedBrainItems/${bundle.brainItems.size} brain/skill item(s)."
            val warnings = buildList {
                if (cloudSyncFailures > 0) {
                    add("Cloud sync pending/failed for $cloudSyncFailures item(s); local copies are retained.")
                }
                if (localSaveFailures > 0) {
                    add("Local save operation reported errors for $localSaveFailures item(s).")
                }
            }
            _toastMessage.value = if (warnings.isEmpty()) summary else "$summary ${warnings.joinToString(" ")}"
        }
    }

    fun importFileIntoCodex(fileName: String, content: String) {
        if (content.length > 100_000) {
            _toastMessage.value = "Imported source exceeds the 100,000 character Codex editor limit. The current draft was preserved."
            return
        }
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
        if (text.length > 100_000) {
            _toastMessage.value = "Text exceeds the 100,000 character Codex editor limit. The current draft was preserved."
            return
        }
        _selectedProjectId.value = null
        _codexTitle.value = if (language == "html" && !title.endsWith(".html")) "$title.html" else title
        _codexCode.value = text
        _subScreen.value = SubScreen.NONE
        _activeTab.value = AppTab.CODEX
    }

    // --- Connectors, Providers, API Keys & GitHub Repo Installer ---
    fun addProvider(name: String, baseUrl: String, modelId: String, apiKey: String, note: String): Boolean {
        val cleanName = name.trim().take(100)
        val rawEndpoint = baseUrl.trim()
        val suppliedKey = apiKey.trim()
        if (suppliedKey.length > 8192) {
            _toastMessage.value = "Provider keys must be 8,192 characters or fewer."
            return false
        }
        if (cleanName.isBlank() || rawEndpoint.isBlank()) {
            _toastMessage.value = "Enter provider name and endpoint URL"
            return false
        }

        val parsed = runCatching {
            if (rawEndpoint.startsWith("http://", ignoreCase = true)) {
                RemoteEndpointPolicy.parseLocalOllamaUrl(rawEndpoint)
            } else {
                RemoteEndpointPolicy.parseHttpsUrl(rawEndpoint)
            }
        }
        val safeEndpoint = parsed.getOrNull()
        if (safeEndpoint == null) {
            _toastMessage.value = parsed.exceptionOrNull()?.message
                ?: "Use a public HTTPS endpoint or the supported local Ollama URL."
            return false
        }

        val normalizedUrl = safeEndpoint.toString().trimEnd('/')
        val newConnectorId = java.util.UUID.randomUUID().toString().replace("-", "")
        val keyId = providerCredentialId(newConnectorId)
        val cleanModelId = modelId.trim().take(120)
        val cleanDescription = note.trim().take(1000)
        viewModelScope.launch {
            val storedKeyState: Boolean? = withContext(Dispatchers.IO) {
                if (suppliedKey.isNotBlank()) {
                    if (keyStore.saveKey(keyId, suppliedKey)) true else null
                } else {
                    false
                }
            }
            if (storedKeyState == null) {
                _toastMessage.value = "Could not encrypt the supplied key; provider was not saved."
                return@launch
            }
            val hasStoredKey = storedKeyState
            val result = repository.saveConnector(
                kind = ConnectorKind.PROVIDER,
                name = cleanName,
                endpointOrRepo = normalizedUrl,
                modelId = cleanModelId,
                description = cleanDescription.ifBlank {
                    "OpenAI-compatible endpoint · Key encrypted on device"
                },
                enabled = true,
                hasKey = hasStoredKey,
                newId = newConnectorId
            )
            result.fold(
                onSuccess = { _toastMessage.value = "Saved provider '$cleanName'" },
                onFailure = { error ->
                    if (hasStoredKey) withContext(Dispatchers.IO) { keyStore.removeKey(keyId) }
                    _toastMessage.value = error.localizedMessage
                        ?: "Provider could not be saved."
                }
            )
        }
        return true
    }

    suspend fun loadProviderKeyDisplay(provider: CachedConnectorEntity, reveal: Boolean): String {
        return try {
            val key = resolveProviderCredential(provider) ?: return "No key saved"
            if (reveal) key
            else if (key.length <= 6) "••••••"
            else key.take(4) + "••••" + key.takeLast(3)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            if (error.message.orEmpty().contains("shared by multiple", ignoreCase = true)) {
                "Shared legacy slot — rotate this profile's key"
            } else {
                "Key unavailable — rotate/re-enter this profile's key"
            }
        }
    }

    fun testProvider(item: CachedConnectorEntity) {
        viewModelScope.launch {
            if (item.userId != userId || item.kind != ConnectorKind.PROVIDER.name) {
                _providerTestResult.value = _providerTestResult.value +
                    (item.id to "Provider does not belong to the active workspace.")
                return@launch
            }
            _providerTestResult.value = _providerTestResult.value + (item.id to "Testing…")
            try {
                val apiKey = resolveProviderCredential(item)
                val result = integrations.testProviderEndpoint(item.endpointOrRepo, apiKey)
                val msg = result.getOrElse { it.localizedMessage ?: "Connection failed" }
                _providerTestResult.value = _providerTestResult.value + (item.id to msg)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                _providerTestResult.value = _providerTestResult.value +
                    (item.id to (error.localizedMessage ?: "Connection failed"))
            }
        }
    }

    fun rotateProviderKey(item: CachedConnectorEntity, newKey: String) {
        viewModelScope.launch {
            if (item.userId != userId || item.kind != ConnectorKind.PROVIDER.name) {
                _toastMessage.value = "This provider does not belong to the active workspace."
                return@launch
            }
            val keyId = providerCredentialId(item.id)
            val saved = withContext(Dispatchers.IO) { keyStore.saveKey(keyId, newKey) }
            if (!saved) {
                _toastMessage.value = "Key encryption failed; provider was not updated."
                return@launch
            }
            removeLegacyProviderCredentialIfUnshared(item)
            val result = repository.saveConnector(
                existingId = item.id,
                kind = ConnectorKind.safeParse(item.kind),
                name = item.name,
                endpointOrRepo = item.endpointOrRepo,
                modelId = item.modelId,
                description = item.description,
                enabled = item.enabled,
                hasKey = true
            )
            result.fold(
                onSuccess = { _toastMessage.value = "Updated encrypted key for ${item.name}" },
                onFailure = { error ->
                    _toastMessage.value = error.localizedMessage ?: "Key saved locally; provider sync is pending."
                }
            )
        }
    }

    fun removeProviderKey(item: CachedConnectorEntity) {
        viewModelScope.launch {
            if (item.userId != userId || item.kind != ConnectorKind.PROVIDER.name) {
                _toastMessage.value = "This provider does not belong to the active workspace."
                return@launch
            }
            val scopedId = providerCredentialId(item.id)
            val legacyId = providerKeyId(item.name)
            val (hasScopedKey, hasLegacyKey) = withContext(Dispatchers.IO) {
                (keyStore.getKey(scopedId) != null) to (keyStore.getKey(legacyId) != null)
            }
            val anotherLegacyConsumer = hasOtherLegacyProviderCredentialConsumer(item)
            val legacyMarkedAmbiguous = withContext(Dispatchers.IO) {
                keyStore.isLegacyCredentialAmbiguous(legacyId)
            }
            if (!hasScopedKey && hasLegacyKey && (anotherLegacyConsumer || legacyMarkedAmbiguous)) {
                _toastMessage.value =
                    "This legacy key slot is ambiguous across provider profiles. Rotate each profile's key separately before removing one."
                return@launch
            }
            val scopedRemoved = withContext(Dispatchers.IO) { keyStore.removeKey(scopedId) }
            val legacyRemoved = if (anotherLegacyConsumer) true
                else withContext(Dispatchers.IO) { keyStore.removeKey(legacyId) }
            val removed = scopedRemoved && legacyRemoved
            if (!removed) {
                _toastMessage.value = "Unable to remove the encrypted provider key."
                return@launch
            }
            val result = repository.saveConnector(
                existingId = item.id,
                kind = ConnectorKind.safeParse(item.kind),
                name = item.name,
                endpointOrRepo = item.endpointOrRepo,
                modelId = item.modelId,
                description = item.description,
                enabled = item.enabled,
                hasKey = false
            )
            result.fold(
                onSuccess = { _toastMessage.value = "Removed local key for " + item.name },
                onFailure = { error ->
                    _toastMessage.value = error.localizedMessage ?: "Key removed locally; provider sync is pending."
                }
            )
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
        viewModelScope.launch {
            if (item.userId != userId) {
                _toastMessage.value = "Connector does not belong to the active workspace."
                return@launch
            }
            if (item.enabled && activeProviderId.value == item.id) {
                preferences.setActiveProvider("firebase_ai_logic")
                _toastMessage.value = "Provider disabled; text generation returned to Firebase AI Logic."
            }
            repository.toggleConnector(item)
        }
    }

    fun deleteConnector(item: CachedConnectorEntity) {
        viewModelScope.launch {
            if (item.userId != userId) {
                _toastMessage.value = "Connector does not belong to the active workspace."
                return@launch
            }
            val isProvider = ConnectorKind.safeParse(item.kind) == ConnectorKind.PROVIDER
            if (isProvider) {
                val scopedId = providerCredentialId(item.id)
                val legacyId = providerKeyId(item.name)
                val (hasScopedKey, hasLegacyKey) = withContext(Dispatchers.IO) {
                    (keyStore.getKey(scopedId) != null) to (keyStore.getKey(legacyId) != null)
                }
                val legacyMarkedAmbiguous = withContext(Dispatchers.IO) {
                    keyStore.isLegacyCredentialAmbiguous(legacyId)
                }
                if (!hasScopedKey && hasLegacyKey &&
                    (hasOtherLegacyProviderCredentialConsumer(item) || legacyMarkedAmbiguous)
                ) {
                    _toastMessage.value =
                        "This provider shares an ambiguous legacy key slot. Rotate/re-enter a separate key for each profile before deleting it."
                    return@launch
                }
            }
            val result = repository.deleteConnector(item.id)
            if (result.isSuccess) {
                if (activeProviderId.value == item.id) {
                    preferences.setActiveProvider("firebase_ai_logic")
                    _toastMessage.value = "Provider removed from active routing."
                }
                val keyRemoved = if (isProvider) {
                    val scopedRemoved = withContext(Dispatchers.IO) {
                        keyStore.removeKey(providerCredentialId(item.id))
                    }
                    val legacyRemoved = removeLegacyProviderCredentialIfUnshared(item)
                    scopedRemoved && legacyRemoved
                } else {
                    true
                }
                _toastMessage.value = if (keyRemoved) {
                    "Connector deleted"
                } else {
                    "Connector deleted, but its encrypted local credential could not be removed."
                }
            } else {
                _toastMessage.value = result.exceptionOrNull()?.localizedMessage
                    ?: "Unable to delete connector"
            }
        }
    }

    fun fetchGitHubRepo(input: String) {
        if (input.isBlank()) return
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
        if (content.length > 100_000) {
            _toastMessage.value = "Cloned source exceeds the 100,000 character Codex editor limit. The current draft was preserved."
            return
        }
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

    private fun isPluginEnabled(endpoint: String): Boolean {
        val matches = connectors.value.filter { it.endpointOrRepo == endpoint }
        return matches.isEmpty() || matches.any { it.enabled }
    }

    private suspend fun loadScaledBitmap(uri: Uri): Bitmap = withContext(Dispatchers.IO) {
        val maxDim = if (visualTier.value == VisualTier.POTATO) 1024 else 1280
        // Pass 1: decode bounds only (zero pixel allocation)
        val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        appContext.contentResolver.openInputStream(uri)?.use {
            BitmapFactory.decodeStream(it, null, boundsOpts)
        } ?: throw IllegalStateException("Could not open selected image.")

        var sampleSize = 1
        val largest = maxOf(boundsOpts.outWidth, boundsOpts.outHeight)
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
            val scaled = try {
                Bitmap.createScaledBitmap(
                    raw,
                    (raw.width * scale).toInt().coerceAtLeast(1),
                    (raw.height * scale).toInt().coerceAtLeast(1),
                    true
                )
            } catch (error: Throwable) {
                raw.recycle()
                throw error
            }
            if (scaled !== raw) raw.recycle()
            scaled
        } else raw
    }

    private suspend fun readBytesBounded(uri: Uri): ByteArray = withContext(Dispatchers.IO) {
        appContext.contentResolver.openInputStream(uri)?.use { input ->
            readBoundedBytes(
                input,
                MAX_INLINE_BYTES,
                "File exceeds 16MB inline limit. Pick a shorter clip."
            )
        } ?: throw IllegalStateException("Could not open selected file.")
    }

    override fun onCleared() {
        pendingCloudSync?.cancel()
        if (networkCallbackRegistered) {
            try {
                connectivityManager?.unregisterNetworkCallback(networkCallback)
            } catch (_: IllegalArgumentException) {
                // Callback already unregistered by the platform.
            }
            networkCallbackRegistered = false
        }
        audioEngine.release()
        super.onCleared()
    }

    // --- Runtime Lab operations ---
    fun selectRuntimeLanguage(language: RuntimeLanguage, loadTemplate: Boolean = true) {
        _runtimeLanguage.value = language
        if (loadTemplate) _runtimeCode.value = RuntimeTemplates.starterCode(language)
        _runtimeState.value = RuntimeRunState.Idle
    }

    fun setRuntimeMode(mode: ExecutionMode) {
        _runtimeMode.value = mode
    }

    fun updateRuntimeCode(code: String) {
        if (code.length > 100_000) {
            _toastMessage.value = "Source exceeds the 100,000 character editor limit. The existing draft was preserved."
            return
        }
        _runtimeCode.value = code
    }

    fun updateRuntimeStdin(stdin: String) {
        if (stdin.length > 16_000) {
            _toastMessage.value = "Standard input exceeds the 16,000 character limit. The existing input was preserved."
            return
        }
        _runtimeStdin.value = stdin
    }

    fun saveCustomSandboxUrl(url: String): Boolean {
        val trimmed = url.trim()
        if (trimmed.isBlank()) {
            viewModelScope.launch {
                preferences.setSandboxUrl("")
                _toastMessage.value = "Using default Wandbox free sandbox"
            }
            return true
        }
        val parsed = runCatching { RemoteEndpointPolicy.parseHttpsUrl(trimmed) }
        val safeUrl = parsed.getOrNull()
        if (safeUrl == null) {
            _toastMessage.value = parsed.exceptionOrNull()?.message ?: "Use a public HTTPS sandbox endpoint."
            return false
        }
        viewModelScope.launch {
            preferences.setSandboxUrl(safeUrl.toString().trimEnd('/'))
            _toastMessage.value = "Saved custom HTTPS sandbox endpoint"
        }
        return true
    }

    fun saveSandboxConfig(url: String, apiKey: String) {
        if (!saveCustomSandboxUrl(url)) return
        val cleanKey = apiKey.trim()
        viewModelScope.launch(Dispatchers.IO) {
            val saved = if (cleanKey.isBlank()) {
                keyStore.removeKey("custom_sandbox")
            } else {
                keyStore.saveKey("custom_sandbox", cleanKey)
            }
            if (!saved) {
                withContext(Dispatchers.Main) {
                    _toastMessage.value = "Unable to store the sandbox credential securely."
                }
            }
        }
    }

    fun runRuntimeCode() {
        if (_runtimeState.value is RuntimeRunState.Running) return
        val language = _runtimeLanguage.value
        val source = _runtimeCode.value
        val stdin = _runtimeStdin.value
        val mode = _runtimeMode.value
        val customUrl = customSandboxUrl.value
        viewModelScope.launch {
            _runtimeState.value = RuntimeRunState.Running(language)
            try {
                val apiKey = withContext(Dispatchers.IO) { keyStore.getKey("custom_sandbox") }
                val result = runtimeEngine.execute(
                    language = language,
                    code = source,
                    stdin = stdin,
                    mode = mode,
                    customSandboxUrl = customUrl,
                    sandboxApiKey = apiKey
                )
                _runtimeState.value = RuntimeRunState.Done(result)
            } catch (cancelled: CancellationException) {
                _runtimeState.value = RuntimeRunState.Idle
                throw cancelled
            } catch (error: Exception) {
                _runtimeState.value = RuntimeRunState.Done(
                    ExecutionResult(language, "ERROR", language.label, "", error.localizedMessage ?: "Runtime failed.", "", 1, 0L, false)
                )
            }
        }
    }

    fun runWasmBinaryUri(uri: Uri) {
        if (_runtimeState.value is RuntimeRunState.Running) return
        viewModelScope.launch {
            _runtimeLanguage.value = RuntimeLanguage.WASM
            _runtimeState.value = RuntimeRunState.Running(RuntimeLanguage.WASM)
            var wasmBytes: ByteArray? = null
            try {
                val loadedBytes = withContext(Dispatchers.IO) {
                    appContext.contentResolver.openInputStream(uri)?.use { input ->
                        readBoundedBytes(
                            input,
                            maxBytes = 4 * 1024 * 1024,
                            limitErrorMessage = "Selected .wasm binary exceeds the 4 MB device limit."
                        )
                    } ?: throw IllegalStateException("Could not read the selected .wasm file.")
                }
                wasmBytes = loadedBytes
                _runtimeState.value = RuntimeRunState.Done(runtimeEngine.executeWasmBinary(loadedBytes))
            } catch (cancelled: CancellationException) {
                _runtimeState.value = RuntimeRunState.Idle
                throw cancelled
            } catch (error: Exception) {
                _runtimeState.value = RuntimeRunState.Done(
                    ExecutionResult(RuntimeLanguage.WASM, "ON-DEVICE", "Chromium WebAssembly Engine", "",
                        error.localizedMessage ?: "Failed to read the .wasm file.", "", 1, 0L, false)
                )
            } finally {
                wasmBytes?.fill(0)
            }
        }
    }

    fun runCodexFile() {
        val language = RuntimeLanguage.fromFileName(_codexTitle.value, _codexCode.value)
        if (language == null) {
            openPreview(_codexTitle.value, _codexCode.value)
            return
        }
        if (_codexRunState.value is RuntimeRunState.Running) return
        val source = _codexCode.value
        val customUrl = customSandboxUrl.value
        codexRunJob = viewModelScope.launch {
            _codexRunState.value = RuntimeRunState.Running(language)
            try {
                val apiKey = withContext(Dispatchers.IO) { keyStore.getKey("custom_sandbox") }
                val result = runtimeEngine.execute(
                    language = language,
                    code = source,
                    mode = _runtimeMode.value,
                    customSandboxUrl = customUrl,
                    sandboxApiKey = apiKey
                )
                _codexRunState.value = RuntimeRunState.Done(result)
                recordCodexRun(language.extension.uppercase(), result)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                _codexRunState.value = RuntimeRunState.Done(
                    ExecutionResult(language, "ERROR", language.label, "", error.localizedMessage ?: "Execution failed.", "", 1, 0L, false)
                )
            }
        }
    }

    fun runCodexJsSandbox(stdin: String = "", probeExpr: String = "") {
        if (_codexRunState.value is RuntimeRunState.Running) return
        val title = _codexTitle.value
        val rawCode = _codexCode.value
        val isHtml = detectCodeLanguage(title, rawCode) == "html"
        val source = if (isHtml) JsWasmSandboxRunner.extractInlineScripts(rawCode) else rawCode
        if (source.isBlank()) {
            val result = ExecutionResult(
                RuntimeLanguage.NODE_JS, "ON-DEVICE", "HTML Inline Script Extractor", "",
                "No inline JavaScript was found. Add an inline <script> block or load a JS debug template.",
                "", 1, 0L, false
            )
            _codexRunState.value = RuntimeRunState.Done(result)
            recordCodexRun(if (isHtml) "HTML" else "JS", result)
            return
        }
        codexRunJob = viewModelScope.launch {
            _codexRunState.value = RuntimeRunState.Running(RuntimeLanguage.NODE_JS)
            try {
                val result = runtimeEngine.executeJsDebug(
                    code = source,
                    stdin = stdin,
                    probeExpr = probeExpr
                )
                _codexRunState.value = RuntimeRunState.Done(result)
                recordCodexRun(if (isHtml) "HTML" else "JS", result)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                _codexRunState.value = RuntimeRunState.Done(
                    ExecutionResult(RuntimeLanguage.NODE_JS, "ON-DEVICE", "Chromium V8 + Node.js Shims", "",
                        error.localizedMessage ?: "JavaScript execution failed.", "", 1, 0L, false)
                )
            }
        }
    }

    fun cancelCodexRun() {
        codexRunJob?.cancel()
        codexRunJob = null
        if (_codexRunState.value is RuntimeRunState.Running) {
            _codexRunState.value = RuntimeRunState.Done(
                ExecutionResult(RuntimeLanguage.NODE_JS, "ON-DEVICE", "Runtime", "",
                    "Execution cancelled by user.", "", 130, 0L, false)
            )
        }
    }

    fun clearCodexSandboxHistory() {
        _codexSandboxHistory.value = emptyList()
    }

    fun loadJsDebugTemplate(templateId: String): String {
        val template = JsWasmSandboxRunner.DEBUG_TEMPLATES.firstOrNull { it.id == templateId }
            ?: JsWasmSandboxRunner.DEBUG_TEMPLATES.firstOrNull()
            ?: return ""
        _selectedProjectId.value = null
        _codexTitle.value = "sandbox-${template.id}.js"
        _codexCode.value = template.code.take(100_000)
        _codexRunState.value = RuntimeRunState.Idle
        showToast("Loaded ${template.label} sandbox template")
        return template.probeExpr
    }

    private fun recordCodexRun(label: String, result: ExecutionResult) {
        codexRunCounter += 1
        val entry = CodexDebugRun(codexRunCounter, label, result.ok, result.exitCode, result.elapsedMs)
        _codexSandboxHistory.value = (listOf(entry) + _codexSandboxHistory.value).take(5)
    }

    fun dismissCodexRunOutput() {
        _codexRunState.value = RuntimeRunState.Idle
    }

    fun openRuntimeInCodex() {
        val language = _runtimeLanguage.value
        _selectedProjectId.value = null
        _codexTitle.value = "main.${language.extension}"
        _codexCode.value = _runtimeCode.value
        _subScreen.value = SubScreen.NONE
        _activeTab.value = AppTab.CODEX
    }

    fun loadCodeIntoRuntime(fileName: String, content: String) {
        if (content.length > 100_000) {
            _toastMessage.value = "Imported source exceeds the 100,000 character runtime limit. The current editor was preserved."
            return
        }
        val language = RuntimeLanguage.fromFileName(fileName, content) ?: RuntimeLanguage.NODE_JS
        _runtimeLanguage.value = language
        _runtimeCode.value = content
        _runtimeState.value = RuntimeRunState.Idle
        _subScreen.value = SubScreen.RUNTIME
    }

    fun fixRuntimeCodeWithAi(errorMessage: String) {
        if (_runtimeState.value is RuntimeRunState.Running) return
        val language = _runtimeLanguage.value
        if (_runtimeCode.value.length > 100_000) {
            _toastMessage.value = "Source exceeds the 100,000 character AI repair limit."
            return
        }
        val source = _runtimeCode.value
        if (source.isBlank()) return
        viewModelScope.launch {
            _runtimeState.value = RuntimeRunState.Running(language)
            try {
                val prompt = "Fix this ${language.label} code so it runs cleanly. Return ONLY corrected source code, without markdown explanation.\nError:\n${errorMessage.take(4000)}\n\nCode:\n$source"
                val raw = routeTextPrompt(prompt) {}
                val cleaned = DeployTemplates.extractCodeBlock(raw)
                if (cleaned.length > 100_000) {
                    _toastMessage.value = "AI repair output exceeds the 100,000 character limit. The previous source was preserved."
                } else if (cleaned.isNotBlank()) {
                    _runtimeCode.value = cleaned
                    _toastMessage.value = "AI fixed ${language.label} code — review it before running."
                }
                _runtimeState.value = RuntimeRunState.Idle
            } catch (cancelled: CancellationException) {
                _runtimeState.value = RuntimeRunState.Idle
                throw cancelled
            } catch (error: Exception) {
                _toastMessage.value = gemini.formatErrorMessage(error, "AI fix failed")
                _runtimeState.value = RuntimeRunState.Idle
            }
        }
    }

    fun saveRuntimeSnippet() {
        if (_runtimeCode.value.length > 100_000) {
            _toastMessage.value = "Source exceeds the 100,000 character save limit."
            return
        }
        val language = _runtimeLanguage.value
        val source = _runtimeCode.value
        viewModelScope.launch {
            val result = repository.saveProject(
                title = "main.${language.extension}",
                kind = ProjectKind.CODE,
                prompt = "${language.label} snippet from Runtime Lab",
                code = source,
                language = language.extension,
                tags = listOf(language.id, "runtime")
            )
            result.fold(
                onSuccess = { _toastMessage.value = "Saved main.${language.extension} to Workspace" },
                onFailure = { error -> _toastMessage.value = error.localizedMessage ?: "Unable to save runtime snippet." }
            )
        }
    }

    fun installFullEcosystemPack() {
        viewModelScope.launch {
            val titles = brainItems.value.mapTo(hashSetOf()) { it.title.trim().lowercase() }
            var added = 0
            EcosystemCatalog.allBrainSeeds.forEach { seed ->
                if (titles.add(seed.title.trim().lowercase())) {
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
            val endpoints = connectors.value.mapTo(hashSetOf()) { it.endpointOrRepo }
            repository.seedDefaultPluginsIfNeeded(endpoints)
            _toastMessage.value = if (added > 0) {
                "Installed $added Knowledge, Memory & Skills entries plus available plugins."
            } else {
                "The full ecosystem pack is already installed."
            }
        }
    }

}
