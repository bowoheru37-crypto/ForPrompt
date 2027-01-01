package com.example.data.visual

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

enum class VisualTier(val id: String, val label: String, val gpuBudget: Int, val summary: String) {
    POTATO("potato", "Potato", 28, "Low-entry Android (Itel A70 · Mali-G52/G57)"),
    BALANCED("balanced", "Balanced", 55, "Mid-range mobile 60fps"),
    CINEMATIC("cinematic", "Cinematic", 110, "Flagship & desktop export")
}

data class VisualTerm(
    val id: String,
    val label: String,
    val category: String,
    val token: String,
    val cost: Int,
    val impact: Int,
    val promptable: Boolean,
    val modes: Map<VisualTier, String>, // "o", "f", "b", "r", "p"
    val tags: List<String>,
    val note: String
)

data class ScenePreset(
    val key: String,
    val label: String,
    val tags: List<String>,
    val mood: String
)

data class VisualSelection(
    val terms: List<VisualTerm>,
    val prompt: String,
    val negativePrompt: String,
    val fakeIds: List<String>,
    val bakedIds: List<String>,
    val realIds: List<String>,
    val promptOnlyIds: List<String>,
    val totalCost: Int
)

data class RuntimePlan(
    val enabled: List<VisualTerm>,
    val totalCost: Int,
    val budget: Int,
    val tier: VisualTier
)

data class GodotCompatibility(
    val forwardPlus: Boolean,
    val mobile: Boolean,
    val compatibility: Boolean,
    val fallback: String
)

/**
 * Kotlin port of QEngine Visual Lexicon v2 optimizer (zero external dependencies).
 * Feeds Studio, Image Lab, Web/Game Lab, Video Storyboard, Codex, and Deploy exports.
 */
object VisualLexiconEngine {

    private val CORE_IDS = setOf(
        "acesToneMapping",
        "ambientOcclusion",
        "fresnelRimLight",
        "depthLayering",
        "debandDither",
        "vignette"
    )

    val NEGATIVE_BY_TAG: Map<String, String> = mapOf(
        "all" to "flat colors, plastic toy look, untextured surfaces, blown-out highlights, floating objects without contact shadow, color banding",
        "character" to "plastic skin, waxy face, dead eyes, extra fingers, face changing",
        "water" to "solid blue water, no foam, mirror-flat surface",
        "jungle" to "uniform green, repeated leaf pattern, flat canopy",
        "night" to "crushed blacks, noisy shadows, orange streetlight wash",
        "vehicle" to "toy car proportions, clean showroom paint in dirt scene"
    )

    val GODOT_SUPPORT: Map<String, GodotCompatibility> = mapOf(
        "ssao" to GodotCompatibility(true, false, false, "baked AO in ORM R channel"),
        "ssgi" to GodotCompatibility(true, false, false, "baked lightmap + color bleeding tint"),
        "volumetricFog" to GodotCompatibility(true, false, false, "distance fog + height fog + dust layers"),
        "ssr" to GodotCompatibility(true, false, false, "reflection probe cubemap 64"),
        "emissiveBloom" to GodotCompatibility(true, true, true, "limited glow; glow sprite on potato"),
        "sdfgi" to GodotCompatibility(true, false, false, "baked lightmap + light probes"),
        "acesToneMapping" to GodotCompatibility(true, true, true, "Environment TONE_MAPPER_ACES"),
        "agxToneMapping" to GodotCompatibility(true, true, true, "Environment TONE_MAPPER_AGX (4.3+)")
    )

    private val CAMEL_CASE_REGEX = Regex("([A-Z])")
    private val RUNTIME_MODES = setOf("f", "b", "r")
    private val loadMutex = Mutex()

    @Volatile
    private var cachedTerms: List<VisualTerm> = emptyList()
    @Volatile
    private var cachedConflicts: List<List<String>> = emptyList()
    @Volatile
    private var cachedConflictMap: Map<String, Set<String>> = emptyMap()
    @Volatile
    private var cachedPresets: List<ScenePreset> = emptyList()
    @Volatile
    private var loaded = false

    val terms: List<VisualTerm> get() = cachedTerms
    val presets: List<ScenePreset> get() = cachedPresets
    val conflicts: List<List<String>> get() = cachedConflicts

    suspend fun ensureLoaded(context: Context) {
        if (loaded) return
        loadMutex.withLock {
            if (loaded) return
            withContext(Dispatchers.IO) {
                val raw = context.assets.open("visual_lexicon_v2.json")
                    .bufferedReader()
                    .use { it.readText() }
                val root = JSONObject(raw)

                val conflictArr = root.optJSONArray("conflicts") ?: JSONArray()
                val parsedConflicts = buildList {
                    for (i in 0 until conflictArr.length()) {
                        val g = conflictArr.optJSONArray(i) ?: continue
                        add(buildList {
                            for (j in 0 until g.length()) add(g.getString(j))
                        })
                    }
                }

                val presetsObj = root.optJSONObject("presets") ?: JSONObject()
                val parsedPresets = buildList {
                    presetsObj.keys().forEach { key ->
                        val p = presetsObj.getJSONObject(key)
                        val tagsArr = p.optJSONArray("tags") ?: JSONArray()
                        val tags = List(tagsArr.length()) { tagsArr.getString(it) }
                        add(
                            ScenePreset(
                                key = key,
                                label = key.replace(CAMEL_CASE_REGEX, " $1").trim()
                                    .replaceFirstChar { it.uppercase() },
                                tags = tags,
                                mood = p.optString("mood", "")
                            )
                        )
                    }
                }

            val termsArr = root.optJSONArray("terms") ?: JSONArray()
            val parsedTerms = buildList(termsArr.length()) {
                for (i in 0 until termsArr.length()) {
                    val o = termsArr.getJSONObject(i)
                    val modesObj = o.getJSONObject("modes")
                    val modeMap = mapOf(
                        VisualTier.POTATO to modesObj.optString("potato", "o"),
                        VisualTier.BALANCED to modesObj.optString("balanced", "o"),
                        VisualTier.CINEMATIC to modesObj.optString("cinematic", "o")
                    )
                    val tagsArr = o.optJSONArray("tags") ?: JSONArray()
                    add(
                        VisualTerm(
                            id = o.getString("id"),
                            label = o.getString("label"),
                            category = o.getString("category"),
                            token = o.getString("token"),
                            cost = o.optInt("cost", 0),
                            impact = o.optInt("impact", 0),
                            promptable = o.optBoolean("promptable", true),
                            modes = modeMap,
                            tags = List(tagsArr.length()) { tagsArr.getString(it).lowercase() },
                            note = o.optString("note", "")
                        )
                    )
                }
            }

                cachedConflicts = parsedConflicts
                cachedConflictMap = buildConflictMap(parsedConflicts)
                cachedPresets = parsedPresets
                cachedTerms = parsedTerms
                loaded = true
            }
        }
    }

    internal fun buildConflictMap(groups: List<List<String>>): Map<String, Set<String>> {
        if (groups.isEmpty()) return emptyMap()
        val map = HashMap<String, MutableSet<String>>()
        for (group in groups) {
            if (group.size < 2) continue
            for (id in group) {
                val others = map.getOrPut(id) { HashSet() }
                for (other in group) {
                    if (other != id) others.add(other)
                }
            }
        }
        return map
    }

    /**
     * Greedy knapsack selector: relevance * impact / (cost + 1) under char budget.
     * 900 chars recommended for video/storyboards; 1400 chars for still images.
     */
    fun selectVisualTerms(
        scene: String,
        tags: List<String>,
        tier: VisualTier,
        budgetChars: Int = 900,
        seed: Long = 0L
    ): VisualSelection {
        val tagSet = (tags + "all").map { it.lowercase() }.toSet()
        val trimmedScene = scene.trim()
        val rng = if (seed != 0L) SeededRng(seed) else null
        val scored = cachedTerms
            .filter { it.modes[tier] != "o" && it.promptable }
            .map { term ->
                val hits = term.tags.count { it in tagSet }
                val relevance = if (hits == 0) 0.15 else 1.0 + hits * 0.6
                val baseScore = (relevance * term.impact) / (term.cost + 1.0)
                val jitter = if (rng != null && term.id !in CORE_IDS) (rng.nextDouble() * 3.2) else 0.0
                val finalScore = if (term.id in CORE_IDS) baseScore + 100.0 else baseScore + jitter
                term to finalScore
            }
            .sortedByDescending { it.second }

        val picked = mutableListOf<VisualTerm>()
        val blocked = mutableSetOf<String>()
        var used = trimmedScene.length

        for ((term, _) in scored) {
            if (term.id in blocked) continue
            val separatorLen = if (used > 0) 2 else 0
            if (used + term.token.length + separatorLen > budgetChars && picked.isNotEmpty()) continue
            picked.add(term)
            used += term.token.length + separatorLen
            cachedConflictMap[term.id]?.let { blocked.addAll(it) }
        }

        val fake = mutableListOf<String>()
        val baked = mutableListOf<String>()
        val real = mutableListOf<String>()
        val promptOnly = mutableListOf<String>()
        picked.forEach { t ->
            when (t.modes[tier]) {
                "f" -> fake.add(t.id)
                "b" -> baked.add(t.id)
                "r" -> real.add(t.id)
                "p" -> promptOnly.add(t.id)
            }
        }

        val fullPrompt = when {
            picked.isEmpty() -> trimmedScene
            trimmedScene.isEmpty() -> picked.joinToString(", ") { it.token }
            else -> "$trimmedScene, ${picked.joinToString(", ") { it.token }}"
        }

        return VisualSelection(
            terms = picked,
            prompt = fullPrompt,
            negativePrompt = buildNegative(tags),
            fakeIds = fake,
            bakedIds = baked,
            realIds = real,
            promptOnlyIds = promptOnly,
            totalCost = picked.sumOf { it.cost }
        )
    }

    fun planRuntime(tags: List<String>, tier: VisualTier): RuntimePlan {
        val tagSet = (tags + "all").map { it.lowercase() }.toSet()
        val budget = tier.gpuBudget
        val candidates = cachedTerms
            .filter { it.modes[tier] in RUNTIME_MODES }
            .filter { t -> t.tags.any { it in tagSet } }
            .sortedByDescending { it.impact.toDouble() / (it.cost + 1.0) }

        val enabled = mutableListOf<VisualTerm>()
        var total = 0
        for (term in candidates) {
            if (total + term.cost > budget) continue
            enabled.add(term)
            total += term.cost
        }
        return RuntimePlan(enabled = enabled, totalCost = total, budget = budget, tier = tier)
    }

    fun buildNegative(tags: List<String>): String {
        return (listOf("all") + tags.map { it.lowercase() })
            .distinct()
            .mapNotNull { NEGATIVE_BY_TAG[it] }
            .joinToString(", ")
    }

    fun buildExportProfileJson(tier: VisualTier, tags: List<String>): String {
        val plan = planRuntime(tags, tier)
        val obj = JSONObject().apply {
            put("lexiconVersion", 2)
            put("totalTermsLoaded", cachedTerms.size)
            put("tier", tier.id)
            put("gpuBudget", plan.budget)
            put("plannedGpuCost", plan.totalCost)
            put("tags", JSONArray(tags))
            put("runtimeTerms", JSONArray(plan.enabled.map { "${it.id}:${it.modes[tier]}" }))
            put("negativePrompt", buildNegative(tags))
            val godot = JSONObject()
            GODOT_SUPPORT.forEach { (id, info) ->
                godot.put(id, JSONObject().apply {
                    put("forwardPlus", info.forwardPlus)
                    put("mobile", info.mobile)
                    put("compatibility", info.compatibility)
                    put("fallback", info.fallback)
                })
            }
            put("godotCompatibility", godot)
        }
        return obj.toString(2)
    }

    fun formatRuntimeContextForAi(tier: VisualTier, tags: List<String>): String {
        val plan = planRuntime(tags, tier)
        val fakeCount = plan.enabled.count { it.modes[tier] == "f" }
        val bakedCount = plan.enabled.count { it.modes[tier] == "b" }
        val realCount = plan.enabled.count { it.modes[tier] == "r" }
        return buildString {
            append("\n[QEngine Visual Lexicon v2 · Tier=${tier.label} · GPU Cost ${plan.totalCost}/${plan.budget}]\n")
            append("Optimize output for low-end mobile (720p tile-based GPU, minimal overdraw, mediump shaders). ")
            append("Active modes: real=$realCount, baked=$bakedCount, fake=$fakeCount. ")
            append("Top rules: ${plan.enabled.take(10).joinToString("; ") { "${it.label} (${it.modes[tier]}: ${it.note})" }}.\n")
            append("Godot Compatibility Fallbacks: SSAO->baked ORM R, VolumetricFog->distance/height fog, SSR->cubemap probe 64.\n")
        }
    }
}
