package com.example.data.io

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import com.example.data.BrainCategory
import com.example.data.CachedBrainItemEntity
import com.example.data.CachedProjectEntity
import com.example.data.ProjectKind
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import kotlin.coroutines.coroutineContext

data class ImportedBundle(
    val projects: List<Triple<String, ProjectKind, String>>, // title, kind, code
    val brainItems: List<Triple<BrainCategory, String, Pair<String, List<String>>>>, // cat, title, content+tags
    val customInstruction: String?,
    val visualTierId: String?
)

/**
 * Zero-permission SAF import/export helper for full workspace bundles, skills, and text/code files.
 * Never exports raw third-party API keys.
 */
object WorkspaceBundleIo {

    const val MAX_TEXT_IMPORT_BYTES = 200 * 1024 // 200 KB cap for smooth mobile editing
    const val MAX_BACKUP_JSON_CHARS = 1_000_000

    fun exportWorkspaceJson(
        projects: List<CachedProjectEntity>,
        brainItems: List<CachedBrainItemEntity>,
        customInstruction: String,
        visualTierId: String,
        selectedPresetKey: String
    ): String {
        val root = JSONObject().apply {
            put("format", "forge-studio-backup")
            put("version", 2)
            put("exportedAtMs", System.currentTimeMillis())
            put("visualTier", visualTierId)
            put("selectedPresetKey", selectedPresetKey)
            put("customInstruction", customInstruction.take(4000))
            put("projects", JSONArray().apply {
                projects.take(100).forEach { p ->
                    put(JSONObject().apply {
                        put("title", p.title)
                        put("kind", p.kind)
                        put("prompt", p.prompt)
                        put("code", p.code)
                        put("language", p.language)
                        put("tags", p.tagsCsv)
                    })
                }
            })
            put("brainItems", JSONArray().apply {
                brainItems.take(200).forEach { b ->
                    put(JSONObject().apply {
                        put("category", b.category)
                        put("title", b.title)
                        put("content", b.content)
                        put("enabled", b.enabled)
                        put("tags", b.tagsCsv)
                    })
                }
            })
        }
        return root.toString(2)
    }

    fun exportSkillsJson(skills: List<CachedBrainItemEntity>): String {
        val root = JSONObject().apply {
            put("format", "forge-studio-skills")
            put("version", 1)
            put("skills", JSONArray().apply {
                skills.take(100).forEach { s ->
                    put(JSONObject().apply {
                        put("title", s.title)
                        put("content", s.content)
                        put("enabled", s.enabled)
                        put("tags", s.tagsCsv)
                    })
                }
            })
        }
        return root.toString(2)
    }

    fun parseImportedJson(raw: String): Result<ImportedBundle> = runCatching {
        val trimmed = raw.trim()
        require(trimmed.isNotEmpty()) { "Backup JSON is empty." }
        require(trimmed.length <= MAX_BACKUP_JSON_CHARS) { "Backup JSON exceeds 1 MB limit." }
        val obj = JSONObject(trimmed)
        val projectsList = mutableListOf<Triple<String, ProjectKind, String>>()
        val brainList = mutableListOf<Triple<BrainCategory, String, Pair<String, List<String>>>>()

        val pArr = obj.optJSONArray("projects")
        if (pArr != null) {
            for (i in 0 until minOf(pArr.length(), 100)) {
                val p = pArr.optJSONObject(i) ?: continue
                val title = p.optString("title").trim().take(120)
                val code = p.optString("code").take(200_000)
                if (title.isNotBlank() && code.isNotBlank()) {
                    projectsList.add(Triple(title, ProjectKind.safeParse(p.optString("kind")), code))
                }
            }
        }

        val bArr = obj.optJSONArray("brainItems")
        if (bArr != null) {
            for (i in 0 until minOf(bArr.length(), 200)) {
                val b = bArr.optJSONObject(i) ?: continue
                val title = b.optString("title").trim().take(120)
                val content = b.optString("content").trim().take(24_000)
                if (title.isNotBlank() && content.isNotBlank()) {
                    val tags = b.optString("tags").split(",").map { it.trim().take(24) }.filter { it.isNotBlank() }.take(10)
                    brainList.add(Triple(BrainCategory.safeParse(b.optString("category")), title, content to tags))
                }
            }
        }

        val sArr = obj.optJSONArray("skills")
        if (sArr != null) {
            for (i in 0 until minOf(sArr.length(), 100)) {
                val s = sArr.optJSONObject(i) ?: continue
                val title = s.optString("title").trim().take(120)
                val content = s.optString("content").trim().take(24_000)
                if (title.isNotBlank() && content.isNotBlank()) {
                    val tags = s.optString("tags").split(",").map { it.trim().take(24) }.filter { it.isNotBlank() }.take(10)
                    brainList.add(Triple(BrainCategory.SKILL, title, content to tags))
                }
            }
        }

        ImportedBundle(
            projects = projectsList,
            brainItems = brainList,
            customInstruction = obj.optString("customInstruction").trim().take(4000).takeIf { it.isNotBlank() },
            visualTierId = obj.optString("visualTier").trim().take(32).takeIf { it.isNotBlank() }
        )
    }

    suspend fun readTextFromUri(context: Context, uri: Uri): Result<Pair<String, String>> =
        withContext(Dispatchers.IO) {
            runCatching {
                val displayName = resolveDisplayName(context, uri)
                val bytes = context.contentResolver.openInputStream(uri)?.use { input ->
                    val buf = ByteArray(MAX_TEXT_IMPORT_BYTES + 1)
                    var total = 0
                    while (total < buf.size) {
                        coroutineContext.ensureActive()
                        val read = input.read(buf, total, buf.size - total)
                        if (read <= 0) break
                        total += read
                    }
                    if (total > MAX_TEXT_IMPORT_BYTES) {
                        throw IllegalStateException("File exceeds 200 KB text limit.")
                    }
                    buf.copyOf(total)
                } ?: throw IllegalStateException("Could not open selected file.")
                displayName to String(bytes, Charsets.UTF_8)
            }.onFailure { if (it is CancellationException) throw it }
        }

    suspend fun writeTextToUri(context: Context, uri: Uri, text: String): Result<Unit> =
        withContext(Dispatchers.IO) {
            runCatching {
                try {
                    context.contentResolver.openOutputStream(uri, "wt")?.use { out ->
                        coroutineContext.ensureActive()
                        out.write(text.toByteArray(Charsets.UTF_8))
                        out.flush()
                    } ?: throw IllegalStateException("Unable to write to destination.")
                } catch (io: IOException) {
                    val lower = io.message.orEmpty().lowercase()
                    if (lower.contains("enospc") || lower.contains("no space") || lower.contains("disk full")) {
                        throw IOException("Not enough storage space to export file.", io)
                    }
                    throw io
                }
            }.onFailure { if (it is CancellationException) throw it }
        }

    internal fun resolveDisplayName(context: Context, uri: Uri, fallback: String = "imported.txt"): String {
        runCatching {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
                ?.use { cursor ->
                    if (cursor.moveToFirst()) {
                        val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                        if (idx >= 0) {
                            val name = cursor.getString(idx)
                            if (!name.isNullOrBlank()) return name
                        }
                    }
                }
        }
        return uri.lastPathSegment?.substringAfterLast("/")?.takeIf { it.isNotBlank() } ?: fallback
    }
}
