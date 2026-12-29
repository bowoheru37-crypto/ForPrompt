package com.example.data.io

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import com.example.data.BrainCategory
import com.example.data.CachedBrainItemEntity
import com.example.data.CachedProjectEntity
import com.example.data.ProjectKind
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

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

    const val MAX_TEXT_IMPORT_BYTES = 200 * 1024 // 200 KiB cap for smooth mobile editing
    private const val MAX_PROJECTS = 100
    private const val MAX_BRAIN_ITEMS = 200
    private const val MAX_SKILLS = 100

    private fun checkedExport(json: String): String {
        require(json.toByteArray(Charsets.UTF_8).size <= MAX_TEXT_IMPORT_BYTES) {
            "Workspace export exceeds the 200 KiB import limit. Export fewer or smaller items."
        }
        return json
    }

    fun exportWorkspaceJson(
        projects: List<CachedProjectEntity>,
        brainItems: List<CachedBrainItemEntity>,
        customInstruction: String,
        visualTierId: String,
        selectedPresetKey: String
    ): String {
        require(projects.size <= MAX_PROJECTS) {
            "Workspace contains more than $MAX_PROJECTS projects; export was not truncated."
        }
        require(brainItems.size <= MAX_BRAIN_ITEMS) {
            "Workspace contains more than $MAX_BRAIN_ITEMS brain items; export was not truncated."
        }
        val root = JSONObject().apply {
            put("format", "forge-studio-backup")
            put("version", 2)
            put("exportedAtMs", System.currentTimeMillis())
            put("visualTier", visualTierId)
            put("selectedPresetKey", selectedPresetKey)
            put("customInstruction", customInstruction)
            put("projects", JSONArray().apply {
                projects.forEach { p ->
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
                brainItems.forEach { b ->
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
        return checkedExport(root.toString(2))
    }

    fun exportSkillsJson(skills: List<CachedBrainItemEntity>): String {
        require(skills.size <= MAX_SKILLS) {
            "Skills collection contains more than $MAX_SKILLS items; export was not truncated."
        }
        val root = JSONObject().apply {
            put("format", "forge-studio-skills")
            put("version", 1)
            put("skills", JSONArray().apply {
                skills.forEach { s ->
                    put(JSONObject().apply {
                        put("title", s.title)
                        put("content", s.content)
                        put("enabled", s.enabled)
                        put("tags", s.tagsCsv)
                    })
                }
            })
        }
        return checkedExport(root.toString(2))
    }

    fun parseImportedJson(raw: String): Result<ImportedBundle> = runCatching {
        require(raw.toByteArray(Charsets.UTF_8).size <= MAX_TEXT_IMPORT_BYTES) {
            "Workspace import exceeds the 200 KiB limit."
        }
        val obj = JSONObject(raw.trim())
        val format = obj.optString("format")
        val version = obj.optInt("version", -1)
        val isBackup = format == "forge-studio-backup" && version == 2
        val isSkills = format == "forge-studio-skills" && version == 1
        require(isBackup || isSkills) {
            "Unsupported workspace format or version. Expected Forge Studio backup v2 or skills v1."
        }

        val projectsList = mutableListOf<Triple<String, ProjectKind, String>>()
        val brainList = mutableListOf<Triple<BrainCategory, String, Pair<String, List<String>>>>()

        val pArr = if (isBackup) obj.optJSONArray("projects") else null
        require(pArr == null || pArr.length() <= MAX_PROJECTS) {
            "Workspace contains more than $MAX_PROJECTS projects."
        }
        if (pArr != null) {
            for (i in 0 until pArr.length()) {
                val p = pArr.getJSONObject(i)
                val title = p.optString("title").trim()
                val code = p.optString("code")
                require(title.isNotBlank() && code.isNotBlank()) {
                    "Project entry $i is missing a title or code."
                }
                projectsList.add(Triple(title, ProjectKind.safeParse(p.optString("kind")), code))
            }
        }

        val bArr = if (isBackup) obj.optJSONArray("brainItems") else null
        require(bArr == null || bArr.length() <= MAX_BRAIN_ITEMS) {
            "Workspace contains more than $MAX_BRAIN_ITEMS brain items."
        }
        if (bArr != null) {
            for (i in 0 until bArr.length()) {
                val b = bArr.getJSONObject(i)
                val title = b.optString("title").trim()
                val itemContent = b.optString("content").trim()
                require(title.isNotBlank() && itemContent.isNotBlank()) {
                    "Brain item $i is missing a title or content."
                }
                val tags = b.optString("tags").split(",").map { it.trim() }.filter { it.isNotBlank() }
                brainList.add(Triple(BrainCategory.safeParse(b.optString("category")), title, itemContent to tags))
            }
        }

        val sArr = if (isSkills) obj.optJSONArray("skills") else null
        require(sArr == null || sArr.length() <= MAX_SKILLS) {
            "Skills export contains more than $MAX_SKILLS items."
        }
        if (sArr != null) {
            for (i in 0 until sArr.length()) {
                val s = sArr.getJSONObject(i)
                val title = s.optString("title").trim()
                val itemContent = s.optString("content").trim()
                require(title.isNotBlank() && itemContent.isNotBlank()) {
                    "Skill entry $i is missing a title or content."
                }
                val tags = s.optString("tags").split(",").map { it.trim() }.filter { it.isNotBlank() }
                brainList.add(Triple(BrainCategory.SKILL, title, itemContent to tags))
            }
        }

        ImportedBundle(
            projects = projectsList,
            brainItems = brainList,
            customInstruction = obj.optString("customInstruction").takeIf { it.isNotBlank() },
            visualTierId = obj.optString("visualTier").takeIf { it.isNotBlank() }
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
            }
        }

    suspend fun writeTextToUri(context: Context, uri: Uri, text: String): Result<Unit> =
        withContext(Dispatchers.IO) {
            runCatching {
                context.contentResolver.openOutputStream(uri)?.use { out ->
                    out.write(text.toByteArray(Charsets.UTF_8))
                    out.flush()
                } ?: throw IllegalStateException("Unable to write to destination.")
            }
        }

    private fun resolveDisplayName(context: Context, uri: Uri): String {
        return runCatching {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
                ?.use { cursor ->
                    if (cursor.moveToFirst()) cursor.getString(0) else null
                }
        }.getOrNull()?.takeIf { it.isNotBlank() } ?: "imported.txt"
    }
}
