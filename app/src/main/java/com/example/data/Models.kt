package com.example.data

import androidx.annotation.Keep
import androidx.room.Entity
import androidx.room.PrimaryKey
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

enum class ProjectKind(val label: String) {
    WEB_APP("Web App"),
    GAME("Game"),
    MULTIMEDIA("Multimedia"),
    IMAGE("Image"),
    AUDIO("Audio"),
    VIDEO_STORYBOARD("Storyboard"),
    MUSIC_SCORE("Music"),
    CODE("Code");

    companion object {
        fun safeParse(raw: String?): ProjectKind =
            entries.firstOrNull { it.name == raw } ?: CODE
    }
}

enum class BrainCategory(val label: String) {
    KNOWLEDGE("Knowledge"),
    MEMORY("Memory"),
    SKILL("Skills");

    companion object {
        fun safeParse(raw: String?): BrainCategory =
            entries.firstOrNull { it.name == raw } ?: KNOWLEDGE
    }
}

enum class ConnectorKind(val label: String) {
    PROVIDER("AI Provider"),
    PLUGIN("Plugin"),
    GITHUB_REPO("GitHub Repo");

    companion object {
        fun safeParse(raw: String?): ConnectorKind =
            entries.firstOrNull { it.name == raw } ?: PLUGIN
    }
}

enum class DeployTarget(val label: String, val fileName: String) {
    WEB_ZIP("Project ZIP", "forge-project.zip"),
    HTML_SINGLE("Single HTML", "index.html"),
    FIREBASE_HOSTING("Firebase Hosting", "firebase.json"),
    GITHUB_PAGES("GitHub Pages", "deploy.yml"),
    DOCKER("Docker Bundle", "Dockerfile");

    companion object {
        fun safeParse(raw: String?): DeployTarget =
            entries.firstOrNull { it.name == raw } ?: HTML_SINGLE
    }
}

/**
 * Canonical identifiers for first-party Firebase AI Logic models.
 * Keep user-visible mode badges and runtime constructors bound to this catalog.
 */
object AiModelCatalog {
    const val GEMINI_HYDROGEN = "gemini-4-hydrogen"
    const val GEMINI_FLASH_LITE = "gemini-3.5-flash-lite"
    const val GEMINI_IMAGE_FAST = "gemini-nano-banana-2.1"
    const val GEMINI_IMAGE_PRO = "gemini-3-pro-image"
}

enum class AiMode(val label: String, val shortLabel: String, val modelBadge: String) {
    FAST("Fast (Flash-Lite)", "Fast", AiModelCatalog.GEMINI_FLASH_LITE),
    BALANCED("Balanced (Hydrogen)", "Balanced", AiModelCatalog.GEMINI_HYDROGEN),
    DEEP_THINK("Deep Think (HIGH)", "Deep", AiModelCatalog.GEMINI_HYDROGEN + " · HIGH"),
    SEARCH("Search Grounded", "Search", AiModelCatalog.GEMINI_HYDROGEN + " + Search")
}

// --- Firestore Models (@Keep, @IgnoreExtraProperties, @DocumentId, default values, no is-prefixed booleans) ---

@Keep
@IgnoreExtraProperties
data class ForgeProject(
    @DocumentId val id: String = "",
    val userId: String = "",
    val title: String = "",
    val kind: String = ProjectKind.WEB_APP.name,
    val prompt: String = "",
    val code: String = "",
    val language: String = "html",
    val aspectRatio: String = "",
    val resolution: String = "",
    val modelName: String = AiModelCatalog.GEMINI_HYDROGEN,
    val tags: List<String> = emptyList(),
    val starred: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun toCreateMap(ownerUid: String): Map<String, Any> = buildMap {
        put("userId", ownerUid)
        put("title", title.trim().take(120).ifBlank { "Untitled Project" })
        put("kind", ProjectKind.safeParse(kind).name)
        put("prompt", prompt.take(8000))
        put("code", code.take(200000))
        put("language", language.trim().take(32).ifBlank { "html" })
        aspectRatio.take(16).takeIf { it.isNotBlank() }?.let { put("aspectRatio", it) }
        resolution.take(16).takeIf { it.isNotBlank() }?.let { put("resolution", it) }
        modelName.take(80).takeIf { it.isNotBlank() }?.let { put("modelName", it) }
        put("tags", tags.map { it.take(24) }.take(10))
        put("starred", starred)
        put("createdAt", FieldValue.serverTimestamp())
        put("updatedAt", FieldValue.serverTimestamp())
    }

    /** Mutable fields only: createdAt and userId are immutable Firestore rule invariants. */
    fun toUpdateMap(): Map<String, Any> = mapOf(
        "title" to title.trim().take(120).ifBlank { "Untitled Project" },
        "kind" to ProjectKind.safeParse(kind).name,
        "prompt" to prompt.take(8000),
        "code" to code.take(200000),
        "language" to language.trim().take(32).ifBlank { "html" },
        "aspectRatio" to aspectRatio.take(16),
        "resolution" to resolution.take(16),
        "modelName" to modelName.take(80),
        "tags" to tags.map { it.take(24) }.take(10),
        "starred" to starred,
        "updatedAt" to FieldValue.serverTimestamp()
    )
}

@Keep
@IgnoreExtraProperties
data class ChatMessage(
    @DocumentId val id: String = "",
    val userId: String = "",
    val sessionId: String = "default",
    val role: String = "user",
    val text: String = "",
    val modelName: String = AiModelCatalog.GEMINI_HYDROGEN,
    val attachmentLabel: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun toCreateMap(ownerUid: String): Map<String, Any> = buildMap {
        put("userId", ownerUid)
        put("sessionId", sessionId.take(64).ifBlank { "default" })
        put("role", if (role == "model") "model" else "user")
        put("text", text.take(40000).ifBlank { " " })
        put("modelName", modelName.take(80).ifBlank { AiModelCatalog.GEMINI_HYDROGEN })
        attachmentLabel.take(160).takeIf { it.isNotBlank() }?.let { put("attachmentLabel", it) }
        put("createdAt", FieldValue.serverTimestamp())
        put("updatedAt", FieldValue.serverTimestamp())
    }

    fun toUpdateMap(): Map<String, Any> = mapOf(
        "text" to text.take(40000).ifBlank { " " },
        "attachmentLabel" to attachmentLabel.take(160),
        "updatedAt" to FieldValue.serverTimestamp()
    )
}

@Keep
@IgnoreExtraProperties
data class BrainItem(
    @DocumentId val id: String = "",
    val userId: String = "",
    val category: String = BrainCategory.KNOWLEDGE.name,
    val title: String = "",
    val content: String = "",
    val enabled: Boolean = true,
    val tags: List<String> = emptyList(),
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun toCreateMap(ownerUid: String): Map<String, Any> {
        return mapOf(
            "userId" to ownerUid,
            "category" to BrainCategory.safeParse(category).name,
            "title" to title.trim().take(120).ifBlank { "Untitled Entry" },
            "content" to content.trim().take(24000).ifBlank { "-" },
            "enabled" to enabled,
            "tags" to tags.map { it.take(24) }.take(10),
            "createdAt" to FieldValue.serverTimestamp(),
            "updatedAt" to FieldValue.serverTimestamp()
        )
    }

    fun toUpdateMap(): Map<String, Any> = mapOf(
        "category" to BrainCategory.safeParse(category).name,
        "title" to title.trim().take(120).ifBlank { "Untitled Entry" },
        "content" to content.trim().take(24000).ifBlank { "-" },
        "enabled" to enabled,
        "tags" to tags.map { it.take(24) }.take(10),
        "updatedAt" to FieldValue.serverTimestamp()
    )
}

@Keep
@IgnoreExtraProperties
data class ConnectorItem(
    @DocumentId val id: String = "",
    val userId: String = "",
    val kind: String = ConnectorKind.PLUGIN.name,
    val name: String = "",
    val endpointOrRepo: String = "",
    val modelId: String = "",
    val description: String = "",
    val enabled: Boolean = true,
    val hasKey: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun toCreateMap(ownerUid: String): Map<String, Any> {
        return mapOf(
            "userId" to ownerUid,
            "kind" to ConnectorKind.safeParse(kind).name,
            "name" to name.trim().take(100).ifBlank { "Connector" },
            "endpointOrRepo" to endpointOrRepo.trim().take(300).ifBlank { "local" },
            "modelId" to modelId.trim().take(120),
            "description" to description.trim().take(1000),
            "enabled" to enabled,
            "hasKey" to hasKey,
            "createdAt" to FieldValue.serverTimestamp(),
            "updatedAt" to FieldValue.serverTimestamp()
        )
    }

    /**
     * Mutable-field allowlist matching `firestore.rules` for connectors.
     * Intentionally excludes immutable `userId`, `createdAt`, and `kind`.
     */
    fun toUpdateMap(): Map<String, Any> = mapOf(
        "name" to name.trim().take(100).ifBlank { "Connector" },
        "endpointOrRepo" to endpointOrRepo.trim().take(300).ifBlank { "local" },
        "modelId" to modelId.trim().take(120),
        "description" to description.trim().take(1000),
        "enabled" to enabled,
        "hasKey" to hasKey,
        "updatedAt" to FieldValue.serverTimestamp()
    )
}

@Keep
@IgnoreExtraProperties
data class DeployRecord(
    @DocumentId val id: String = "",
    val userId: String = "",
    val projectTitle: String = "",
    val target: String = DeployTarget.HTML_SINGLE.name,
    val configText: String = "",
    val status: String = "READY",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun toCreateMap(ownerUid: String): Map<String, Any> {
        return mapOf(
            "userId" to ownerUid,
            "projectTitle" to projectTitle.trim().take(120).ifBlank { "Project" },
            "target" to DeployTarget.safeParse(target).name,
            "configText" to configText.take(60000).ifBlank { "# Config" },
            "status" to if (status == "EXPORTED") "EXPORTED" else "READY",
            "createdAt" to FieldValue.serverTimestamp(),
            "updatedAt" to FieldValue.serverTimestamp()
        )
    }

    fun toUpdateMap(): Map<String, Any> = mapOf(
        "projectTitle" to projectTitle.trim().take(120).ifBlank { "Project" },
        "target" to DeployTarget.safeParse(target).name,
        "configText" to configText.take(60000).ifBlank { "# Config" },
        "status" to if (status == "EXPORTED") "EXPORTED" else "READY",
        "updatedAt" to FieldValue.serverTimestamp()
    )
}

// --- Room Entities (Offline-First Local Cache) ---

@Entity(tableName = "cached_projects", primaryKeys = ["userId", "id"])
data class CachedProjectEntity(
    val id: String,
    val userId: String,
    val title: String,
    val kind: String,
    val prompt: String,
    val code: String,
    val language: String,
    val aspectRatio: String,
    val resolution: String,
    val modelName: String,
    val tagsCsv: String,
    val starred: Boolean,
    val updatedAtMs: Long,
    val synced: Boolean
)

@Entity(tableName = "cached_messages", primaryKeys = ["userId", "id"])
data class CachedMessageEntity(
    val id: String,
    val userId: String,
    val sessionId: String,
    val role: String,
    val text: String,
    val modelName: String,
    val attachmentLabel: String,
    val createdAtMs: Long,
    val synced: Boolean
)

@Entity(tableName = "cached_brain_items", primaryKeys = ["userId", "id"])
data class CachedBrainItemEntity(
    val id: String,
    val userId: String,
    val category: String,
    val title: String,
    val content: String,
    val enabled: Boolean,
    val tagsCsv: String,
    val updatedAtMs: Long,
    val synced: Boolean
)

@Entity(tableName = "cached_connectors", primaryKeys = ["userId", "id"])
data class CachedConnectorEntity(
    val id: String,
    val userId: String,
    val kind: String,
    val name: String,
    val endpointOrRepo: String,
    val modelId: String,
    val description: String,
    val enabled: Boolean,
    val hasKey: Boolean,
    val updatedAtMs: Long,
    val synced: Boolean
)

@Entity(tableName = "cached_deploy_records", primaryKeys = ["userId", "id"])
data class CachedDeployRecordEntity(
    val id: String,
    val userId: String,
    val projectTitle: String,
    val target: String,
    val configText: String,
    val status: String,
    val updatedAtMs: Long,
    val synced: Boolean
)

@Entity(
    tableName = "pending_deletes",
    primaryKeys = ["userId", "collectionName", "docId"]
)
data class PendingDeleteEntity(
    val userId: String,
    val collectionName: String,
    val docId: String,
    val queuedAtMs: Long
)

data class ChatRolePreset(val id: String, val label: String, val systemPrompt: String)

val DefaultChatRoles = listOf(
    ChatRolePreset(
        "architect",
        "Architect",
        "You are Forge Studio's Principal Full-Stack & Mobile Architect. Give concise, production-ready guidance, clean code, and practical architecture decisions."
    ),
    ChatRolePreset(
        "gamedev",
        "Game Dev",
        "You are a creative HTML5/Canvas Game Developer. Design crisp physics loops, controls, particle juice, sound design, and responsive mobile touch layouts."
    ),
    ChatRolePreset(
        "multimedia",
        "Director",
        "You are a Multimedia Creative Director specializing in visual storytelling, cinematography, music direction, voiceover scripts, and cohesive brand aesthetics."
    ),
    ChatRolePreset(
        "reviewer",
        "Reviewer",
        "You are a Senior Code Reviewer. Identify bugs, security issues, performance bottlenecks, and concrete refactors concisely."
    )
)

data class ProviderTemplate(
    val id: String,
    val name: String,
    val baseUrl: String,
    val defaultModel: String,
    val tierNote: String
)

val FreeProviderTemplates = listOf(
    ProviderTemplate(
        id = "groq",
        name = "Groq Cloud",
        baseUrl = "https://api.groq.com/openai/v1",
        defaultModel = "llama-3.3-70b-versatile",
        tierNote = "Free developer tier · Ultra-fast LPU inference"
    ),
    ProviderTemplate(
        id = "openrouter",
        name = "OpenRouter Free",
        baseUrl = "https://openrouter.ai/api/v1",
        defaultModel = "meta-llama/llama-3.3-70b-instruct:free",
        tierNote = "Free :free models aggregator"
    ),
    ProviderTemplate(
        id = "mistral",
        name = "Mistral AI",
        baseUrl = "https://api.mistral.ai/v1",
        defaultModel = "mistral-small-latest",
        tierNote = "Free experiment tier"
    ),
    ProviderTemplate(
        id = "huggingface",
        name = "Hugging Face Router",
        baseUrl = "https://router.huggingface.co/v1",
        defaultModel = "Qwen/Qwen2.5-Coder-32B-Instruct",
        tierNote = "Free serverless inference quota"
    ),
    ProviderTemplate(
        id = "ollama",
        name = "Ollama Local",
        baseUrl = "http://127.0.0.1:11434/v1",
        defaultModel = "qwen2.5-coder:7b",
        tierNote = "100% offline · Local host"
    )
)

data class SyncStatus(
    val isSyncing: Boolean = false,
    val isCloudConnected: Boolean = false,
    val pendingCount: Int = 0,
    val lastSyncedLabel: String = "Not synced yet",
    val lastError: String? = null
)

data class GitHubRepoInfo(
    val fullName: String,
    val description: String,
    val language: String,
    val stars: Int,
    val defaultBranch: String,
    val htmlUrl: String,
    val readmePreview: String,
    val files: List<String>
)

data class ClonedRepoSummary(
    val id: String,
    val fullName: String,
    val branch: String,
    val localPath: String,
    val fileCount: Int,
    val totalBytes: Long,
    val clonedAtMs: Long
)

data class ClonedFileEntry(
    val relativePath: String,
    val name: String,
    val isDirectory: Boolean,
    val depth: Int,
    val sizeBytes: Long,
    val isBinary: Boolean
)

data class MusicScoreResult(
    val title: String,
    val key: String,
    val bpm: Int,
    val mood: String,
    val chords: String,
    val abcNotation: String,
    val notesHz: List<Double>
)
