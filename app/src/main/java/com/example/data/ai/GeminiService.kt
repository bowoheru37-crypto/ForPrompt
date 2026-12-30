package com.example.data.ai

import android.graphics.Bitmap
import android.util.Log
import com.google.firebase.FirebaseApp
import com.example.data.AiMode
import com.example.data.CachedBrainItemEntity
import com.example.data.MusicScoreResult
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.AspectRatio
import com.google.firebase.ai.type.Content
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
import kotlinx.coroutines.withTimeout
import org.json.JSONObject

class GeminiService {

    companion object {
        private const val LOG_TAG = "ForgeGemini"
        private const val PRIMARY_BUDGET_MS = 25_000L
        private const val FALLBACK_BUDGET_MS = 35_000L
        private const val DEEP_BUDGET_MS = 55_000L
        private const val IMAGE_BUDGET_MS = 60_000L
        const val MODEL_HYDROGEN = "gemini-4-hydrogen"
        const val MODEL_FLASH_LITE = "gemini-3.5-flash-lite"
        const val MODEL_IMAGE_FAST = "gemini-nano-banana-2.1"
        const val MODEL_IMAGE_PRO = "gemini-3-pro-image"
        private const val MAX_BRAIN_CONTEXT_CHARS = 4_800
        private const val MAX_BRAIN_CONTEXT_ITEMS = 12
        private const val MAX_MUSIC_NOTES = 64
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
        requireDefaultFirebaseApp()
        val sysContent = instructions?.takeIf { it.isNotBlank() }?.let {
            content { text(it) }
        }
        return Firebase.ai.generativeModel(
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
            "firebase ai logic is unavailable" in low || "default firebaseapp is not initialized" in low ->
                "Firebase AI Logic is not configured for this installation. Cloud AI needs a default Firebase app and internet access; local offline workspace and runtimes remain available."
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
            Log.w(LOG_TAG, "Primary timed out; switching to Flash-Lite (${timeout.javaClass.simpleName}).")
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (err: Exception) {
            if (!shouldFailover(err)) throw err
            Log.w(LOG_TAG, "Primary transient failure; switching to Flash-Lite (${err.javaClass.simpleName}).")
        }
        return withTimeout(FALLBACK_BUDGET_MS) { call(backup) }
    }

    fun buildBrainInjection(items: List<CachedBrainItemEntity>): String {
        val selected = items.asSequence().filter { it.enabled && it.content.isNotBlank() }.take(MAX_BRAIN_CONTEXT_ITEMS)
        return buildString(minOf(MAX_BRAIN_CONTEXT_CHARS, 512)) {
            append("\n\nActive Knowledge, Memory & Skills:\n")
            for (entry in selected) {
                if (length >= MAX_BRAIN_CONTEXT_CHARS) break
                val prefix = "- [${entry.category}] ${entry.title.take(120)}: "
                val contentBudget = (MAX_BRAIN_CONTEXT_CHARS - length - prefix.length - 1).coerceAtLeast(0)
                if (contentBudget == 0) break
                append(prefix)
                append(entry.content.take(minOf(500, contentBudget)))
                append('\n')
            }
        }.take(MAX_BRAIN_CONTEXT_CHARS)
    }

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
                val accumulator = BoundedTextAccumulator(onSnapshot = onPartial)
                chosen.startChat(history = history).sendMessageStream(payload).collect { part ->
                    accumulator.append(part.text.orEmpty())
                }
                accumulator.finish()
            }
        }
        return executeWithFailover(chosen, backup) { model ->
            val accumulator = BoundedTextAccumulator(onSnapshot = onPartial)
            model.startChat(history = history).sendMessageStream(payload).collect { part ->
                accumulator.append(part.text.orEmpty())
            }
            accumulator.finish()
        }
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
            val accumulator = BoundedTextAccumulator(onSnapshot = onPartial)
            model.generateContentStream(prompt).collect { part ->
                accumulator.append(part.text.orEmpty())
            }
            accumulator.finish()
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
            val accumulator = BoundedTextAccumulator(onSnapshot = onPartial)
            model.generateContentStream(request).collect { part ->
                accumulator.append(part.text.orEmpty())
            }
            accumulator.finish()
        }
    }

    suspend fun composeMusicScore(description: String): MusicScoreResult {
        val rawJson = executeWithFailover(musicPrimary, musicBackup) { model ->
            val accumulator = BoundedTextAccumulator()
            model.generateContentStream(
                "Create a musical sketch JSON for: ${description.take(4_000)}. Return 8 to 16 notesHz frequencies between 196 and 880."
            ).collect { chunk -> accumulator.append(chunk.text.orEmpty()) }
            accumulator.finish()
        }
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
                for (i in 0 until minOf(arr.length(), MAX_MUSIC_NOTES)) {
                    val frequency = arr.optDouble(i, Double.NaN)
                    if (frequency.isFinite() && frequency > 0.0) {
                        add(frequency.coerceIn(130.0, 1_047.0))
                    }
                }
            }
            if (isEmpty()) addAll(listOf(261.63, 329.63, 392.0, 523.25, 392.0, 329.63, 293.66, 261.63))
        }
        return MusicScoreResult(
            title = obj.optString("title", "Studio Sketch").take(120),
            key = obj.optString("key", "A minor").take(40),
            bpm = obj.optInt("bpm", 110).coerceIn(60, 180),
            mood = obj.optString("mood", "Cinematic").take(80),
            chords = obj.optString("chords", "Am - F - C - G").take(160),
            abcNotation = obj.optString("abcNotation", "X:1\nM:4/4\nK:Am\nA c e a | g e c B |").take(4_000),
            notesHz = freqs
        )
    }

    suspend fun createImage(
        prompt: String,
        ratioLabel: String,
        resolutionLabel: String,
        sourcePhoto: Bitmap? = null,
        proQuality: Boolean = false
    ): Bitmap {
        val config = generationConfig {
            responseModalities = listOf(ResponseModality.IMAGE)
            imageConfig = ImageConfig.builder()
                .setAspectRatio(toAspectRatio(ratioLabel))
                .setImageSize(toImageSize(resolutionLabel))
                .build()
        }
        val modelId = if (proQuality) MODEL_IMAGE_PRO else MODEL_IMAGE_FAST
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
            result.candidates.firstOrNull()
                ?.content?.parts
                ?.filterIsInstance<ImagePart>()
                ?.firstOrNull()
                ?.image
                ?: throw IllegalStateException("No image returned from $modelId.")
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
