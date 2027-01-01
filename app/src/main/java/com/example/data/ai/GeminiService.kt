package com.example.data.ai

import android.graphics.Bitmap
import android.util.Log
import com.example.data.AiMode
import com.example.data.AiModelCatalog
import com.example.data.CachedBrainItemEntity
import com.example.data.MusicScoreResult
import com.google.firebase.Firebase
import com.google.firebase.FirebaseApp
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.AspectRatio
import com.google.firebase.ai.type.Content
import com.google.firebase.ai.type.GenerateContentResponse
import com.google.firebase.ai.type.ImageConfig
import com.google.firebase.ai.type.ImagePart
import com.google.firebase.ai.type.ImageSize
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.ResponseModality
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.Tool
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withTimeout
import org.json.JSONObject

data class GeneratedImage(val bitmap: Bitmap, val modelId: String)

class GeminiService {

    companion object {
        private const val LOG_TAG = "ForgeGemini"
        private const val PRIMARY_BUDGET_MS = 25_000L
        private const val FALLBACK_BUDGET_MS = 35_000L
        private const val DEEP_BUDGET_MS = 55_000L
        private const val IMAGE_BUDGET_MS = 60_000L
        private const val MAX_MODEL_CACHE = 8
        private const val MAX_STREAM_CHARS = 240_000
        const val MODEL_HYDROGEN = AiModelCatalog.GEMINI_HYDROGEN
        const val MODEL_FLASH_LITE = AiModelCatalog.GEMINI_FLASH_LITE
        const val MODEL_IMAGE_FAST = AiModelCatalog.GEMINI_IMAGE_FAST
        const val MODEL_IMAGE_PRO = AiModelCatalog.GEMINI_IMAGE_PRO
    }

    private data class ModelCacheKey(
        val modelId: String,
        val level: ThinkingLevel,
        val instructions: String,
        val groundWithSearch: Boolean,
        val tokenCap: Int?,
        val hasSchema: Boolean
    )

    private val modelCacheLock = Any()
    private val modelCache = object : LinkedHashMap<ModelCacheKey, GenerativeModel>(16, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<ModelCacheKey, GenerativeModel>?): Boolean =
            size > MAX_MODEL_CACHE
    }

    private val retryableCodes = Regex("\\b(429|503|504)\\b")
    private val fatalCodes = Regex("\\b(400|401|403)\\b")
    private val retryableHints = listOf(
        "unavailable", "overloaded", "high demand", "quota",
        "resource_exhausted", "resource exhausted", "rate limit", "deadline"
    )

    private fun requireDefaultFirebaseApp() {
        try {
            FirebaseApp.getInstance()
        } catch (error: IllegalStateException) {
            throw IllegalStateException(
                "Firebase AI Logic is unavailable because the default FirebaseApp is not initialized. " +
                    "Configure Firebase for this build and reconnect to use cloud AI; local offline tools remain available.",
                error
            )
        }
    }

    private fun instantiate(
        modelId: String,
        level: ThinkingLevel,
        instructions: String? = null,
        groundWithSearch: Boolean = false,
        tokenCap: Int? = null,
        outputSchema: Schema? = null
    ): GenerativeModel {
        val cleanInstructions = instructions?.trim().orEmpty()
        val key = ModelCacheKey(
            modelId = modelId,
            level = level,
            instructions = cleanInstructions,
            groundWithSearch = groundWithSearch,
            tokenCap = tokenCap,
            hasSchema = outputSchema != null
        )
        synchronized(modelCacheLock) {
            modelCache[key]?.let { return it }
        }
        val sysContent = cleanInstructions.takeIf { it.isNotEmpty() }?.let {
            content { text(it) }
        }
        requireDefaultFirebaseApp()
        val created = Firebase.ai.generativeModel(
            modelName = modelId,
            generationConfig = generationConfig {
                thinkingConfig = thinkingConfig {
                    thinkingLevel = level
                }
                if (tokenCap != null) maxOutputTokens = tokenCap
                if (outputSchema != null) {
                    responseMimeType = "application/json"
                    responseSchema = outputSchema
                }
            },
            systemInstruction = sysContent,
            tools = if (groundWithSearch) listOf(Tool.googleSearch()) else null
        )
        synchronized(modelCacheLock) {
            modelCache[key]?.let { return it }
            modelCache[key] = created
        }
        return created
    }

    private val hydrogenDefault by lazy {
        instantiate(MODEL_HYDROGEN, ThinkingLevel.LOW)
    }

    private val flashLiteBackup by lazy {
        instantiate(MODEL_FLASH_LITE, ThinkingLevel.MINIMAL)
    }

    private val hydrogenGrounded by lazy {
        instantiate(MODEL_HYDROGEN, ThinkingLevel.LOW, groundWithSearch = true)
    }

    private val compositionSchema = Schema.obj(
        properties = mapOf(
            "title" to Schema.string("Short title for the musical piece"),
            "key" to Schema.string("Key signature such as D minor"),
            "bpm" to Schema.integer("Tempo beats per minute 60 to 180"),
            "mood" to Schema.string("Short mood descriptor"),
            "chords" to Schema.string("Chord sequence separated by hyphens"),
            "abcNotation" to Schema.string("Playable ABC notation snippet"),
            "notesHz" to Schema.array(
                items = Schema.double("Frequency in Hz"),
                description = "8 to 16 melody note frequencies between 196 and 880 Hz"
            )
        )
    )

    private val musicPrimary by lazy {
        instantiate(MODEL_HYDROGEN, ThinkingLevel.LOW, tokenCap = 4096, outputSchema = compositionSchema)
    }

    private val musicBackup by lazy {
        instantiate(MODEL_FLASH_LITE, ThinkingLevel.MINIMAL, tokenCap = 4096, outputSchema = compositionSchema)
    }

    private fun shouldFailover(error: Exception): Boolean {
        if (error is RequestTimeoutException || error is QuotaExceededException) return true
        if (error is ServerException) {
            val detail = error.message.orEmpty().lowercase()
            if ("app check" in detail || fatalCodes.containsMatchIn(detail)) return false
            return retryableCodes.containsMatchIn(detail) || retryableHints.any { it in detail }
        }
        return false
    }

    fun formatErrorMessage(error: Throwable, fallback: String): String {
        val raw = error.localizedMessage.orEmpty()
        val low = raw.lowercase()
        return when {
            "app check" in low -> "AI verification check pending. Please wait a moment and retry."
            "quota" in low || "429" in low || "rate limit" in low -> "Rate limit reached. Wait a few seconds and try again."
            "timeout" in low || error is TimeoutCancellationException -> "Request timed out. Try Fast mode or a shorter prompt."
            "unable to resolve host" in low || "network" in low || "connect" in low -> "No internet connection. Local offline tools remain ready."
            raw.isNotBlank() -> raw.take(220)
            else -> fallback
        }
    }

    private suspend fun <R> executeWithFailover(
        primary: GenerativeModel = hydrogenDefault,
        backup: GenerativeModel = flashLiteBackup,
        call: suspend (GenerativeModel) -> R
    ): R {
        try {
            return withTimeout(PRIMARY_BUDGET_MS) { call(primary) }
        } catch (timeout: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(LOG_TAG, "Primary timed out; switching to Flash-Lite", timeout)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (err: Exception) {
            if (!shouldFailover(err)) throw err
            Log.w(LOG_TAG, "Primary transient failure; switching to Flash-Lite", err)
        }
        return withTimeout(FALLBACK_BUDGET_MS) { call(backup) }
    }

    fun buildBrainInjection(
        items: List<CachedBrainItemEntity>,
        query: String = "",
        @Suppress("UNUSED_PARAMETER") maxItems: Int = BrainContextBuilder.MAX_CONTEXT_ITEMS
    ): String = BrainContextBuilder.build(items = items, query = query)

    suspend fun streamConversation(
        mode: AiMode,
        systemRole: String,
        history: List<Content>,
        prompt: String,
        photo: Bitmap? = null,
        rawMedia: ByteArray? = null,
        rawMime: String? = null,
        onPartial: (String) -> Unit
    ): String {
        val chosen = when (mode) {
            AiMode.FAST -> instantiate(MODEL_FLASH_LITE, ThinkingLevel.MINIMAL, systemRole)
            AiMode.BALANCED -> instantiate(MODEL_HYDROGEN, ThinkingLevel.LOW, systemRole)
            AiMode.DEEP_THINK -> instantiate(MODEL_HYDROGEN, ThinkingLevel.HIGH, systemRole)
            AiMode.SEARCH -> instantiate(MODEL_HYDROGEN, ThinkingLevel.LOW, systemRole, groundWithSearch = true)
        }
        val backup = instantiate(MODEL_FLASH_LITE, ThinkingLevel.MINIMAL, systemRole)
        val payload = content("user") {
            if (photo != null) image(photo)
            if (rawMedia != null && !rawMime.isNullOrBlank()) inlineData(rawMedia, rawMime)
            text(prompt)
        }

        if (mode == AiMode.DEEP_THINK) {
            return withTimeout(DEEP_BUDGET_MS) {
                collectStreamText(
                    chosen.startChat(history = history).sendMessageStream(payload),
                    onPartial
                )
            }
        }
        return executeWithFailover(chosen, backup) { model ->
            collectStreamText(
                model.startChat(history = history).sendMessageStream(payload),
                onPartial
            )
        }
    }

    private suspend fun collectStreamText(
        stream: Flow<GenerateContentResponse>,
        onPartial: (String) -> Unit
    ): String {
        val accumulator = BoundedTextAccumulator(
            maxChars = MAX_STREAM_CHARS,
            onSnapshot = onPartial
        )
        stream.collect { part ->
            val piece = part.text
            if (!piece.isNullOrEmpty()) {
                accumulator.append(piece)
            }
        }
        return accumulator.finish()
    }

    suspend fun streamPrompt(
        prompt: String,
        instructions: String? = null,
        useSearch: Boolean = false,
        onPartial: (String) -> Unit
    ): String {
        val primary = when {
            useSearch -> hydrogenGrounded
            !instructions.isNullOrBlank() -> instantiate(MODEL_HYDROGEN, ThinkingLevel.LOW, instructions)
            else -> hydrogenDefault
        }
        val backup = if (!instructions.isNullOrBlank()) {
            instantiate(MODEL_FLASH_LITE, ThinkingLevel.MINIMAL, instructions)
        } else {
            flashLiteBackup
        }
        return executeWithFailover(primary, backup) { model ->
            collectStreamText(model.generateContentStream(prompt), onPartial)
        }
    }

    suspend fun inspectMedia(
        prompt: String,
        bitmap: Bitmap? = null,
        bytes: ByteArray? = null,
        mimeType: String? = null,
        onPartial: (String) -> Unit
    ): String {
        val request = content("user") {
            if (bitmap != null) image(bitmap)
            if (bytes != null && !mimeType.isNullOrBlank()) inlineData(bytes, mimeType)
            text(prompt)
        }
        return executeWithFailover { model ->
            collectStreamText(model.generateContentStream(request), onPartial)
        }
    }

    suspend fun composeMusicScore(description: String): MusicScoreResult {
        val rawJson = executeWithFailover(musicPrimary, musicBackup) { model ->
            val buffer = StringBuilder()
            model.generateContentStream(
                "Create a musical sketch JSON for: $description. Return 8 to 16 notesHz frequencies between 196 and 880."
            ).collect { chunk ->
                if (buffer.length < 32_000) buffer.append(chunk.text.orEmpty())
            }
            buffer.toString()
        }
        return parseMusicScoreJson(rawJson)
    }

    fun parseMusicScoreJson(rawJson: String): MusicScoreResult {
        if (rawJson.isBlank()) throw IllegalStateException("Empty composition returned.")
        val cleanedJson = rawJson.trim()
            .removePrefix("```json")
            .removePrefix("```")
            .removeSuffix("```")
            .trim()
            .let { s ->
                val start = s.indexOf('{')
                val end = s.lastIndexOf('}')
                if (start >= 0 && end > start) s.substring(start, end + 1) else s
            }
        val obj = JSONObject(cleanedJson)
        val arr = obj.optJSONArray("notesHz")
        val freqs = buildList {
            if (arr != null) {
                val limit = minOf(arr.length(), 32)
                for (i in 0 until limit) {
                    val v = arr.optDouble(i, Double.NaN)
                    if (v.isFinite()) add(v.coerceIn(130.0, 1047.0))
                }
            }
            if (isEmpty()) addAll(listOf(261.63, 329.63, 392.0, 523.25, 392.0, 329.63, 293.66, 261.63))
        }
        return MusicScoreResult(
            title = obj.optString("title").trim().ifBlank { "Studio Sketch" },
            key = obj.optString("key").trim().ifBlank { "A minor" },
            bpm = obj.optInt("bpm", 110).coerceIn(60, 180),
            mood = obj.optString("mood").trim().ifBlank { "Cinematic" },
            chords = obj.optString("chords").trim().ifBlank { "Am - F - C - G" },
            abcNotation = obj.optString("abcNotation").trim().ifBlank { "X:1\nM:4/4\nK:Am\nA c e a | g e c B |" },
            notesHz = freqs
        )
    }

    suspend fun createImage(
        prompt: String,
        ratioLabel: String,
        resolutionLabel: String,
        sourcePhoto: Bitmap? = null,
        proQuality: Boolean = false
    ): GeneratedImage {
        val config = generationConfig {
            responseModalities = listOf(ResponseModality.IMAGE)
            imageConfig = ImageConfig.builder()
                .setAspectRatio(toAspectRatio(ratioLabel))
                .setImageSize(toImageSize(resolutionLabel))
                .build()
        }
        val primaryModelId = if (proQuality) MODEL_IMAGE_PRO else MODEL_IMAGE_FAST
        suspend fun invoke(modelId: String): GeneratedImage {
            requireDefaultFirebaseApp()
            val model = Firebase.ai.generativeModel(modelName = modelId, generationConfig = config)
            return withTimeout(IMAGE_BUDGET_MS) {
                val result = if (sourcePhoto != null) {
                    model.generateContent(content {
                        image(sourcePhoto)
                        text(prompt)
                    })
                } else {
                    model.generateContent(prompt)
                }
                val bmp = result.candidates.firstOrNull()
                    ?.content?.parts
                    ?.filterIsInstance<ImagePart>()
                    ?.firstOrNull()
                    ?.image
                    ?: throw IllegalStateException("No image returned from $modelId.")
                GeneratedImage(bitmap = bmp, modelId = modelId)
            }
        }
        if (!proQuality) return invoke(primaryModelId)
        return try {
            invoke(primaryModelId)
        } catch (timeout: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(LOG_TAG, "Pro image timed out; falling back to fast model", timeout)
            invoke(MODEL_IMAGE_FAST)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (err: Exception) {
            if (!shouldFailover(err)) throw err
            Log.w(LOG_TAG, "Pro image transient failure; falling back to fast model", err)
            invoke(MODEL_IMAGE_FAST)
        }
    }

    private fun toAspectRatio(label: String): AspectRatio = when (label) {
        "1:1" -> AspectRatio.SQUARE_1x1
        "2:3" -> AspectRatio.PORTRAIT_2x3
        "3:2" -> AspectRatio.LANDSCAPE_3x2
        "3:4" -> AspectRatio.PORTRAIT_3x4
        "4:3" -> AspectRatio.LANDSCAPE_4x3
        "9:16" -> AspectRatio.PORTRAIT_9x16
        "16:9" -> AspectRatio.LANDSCAPE_16x9
        "21:9" -> AspectRatio.LANDSCAPE_21x9
        else -> AspectRatio.SQUARE_1x1
    }

    private fun toImageSize(label: String): ImageSize = when (label) {
        "2K" -> ImageSize.SIZE_2K
        "4K" -> ImageSize.SIZE_4K
        else -> ImageSize.SIZE_1K
    }
}
