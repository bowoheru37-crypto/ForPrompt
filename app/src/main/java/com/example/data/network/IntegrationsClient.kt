package com.example.data.network

import android.util.Base64
import com.example.core.runCatchingPreservingCancellation
import com.example.data.GitHubRepoInfo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.Dns
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.net.URLEncoder

/**
 * Real HTTP client for:
 * 1. GitHub public REST API repository inspector & README/file installer
 * 2. OpenAI-compatible external AI provider connection testing & chat calls
 * 3. Plugin webhook trigger execution
 */
data class ProviderChatMessage(val role: String, val content: String)

/** Pure request/response contract for OpenAI-compatible chat-completions APIs. */
internal object ProviderChatProtocol {
    const val MAX_MESSAGES = 24
    const val MAX_INPUT_CHARS = 96_000
    const val MAX_OUTPUT_CHARS = 65_536
    private val allowedRoles = setOf("system", "user", "assistant")

    fun buildRequestBody(
        modelId: String,
        messages: List<ProviderChatMessage>,
        maxTokens: Int = 4096
    ): String {
        val model = modelId.trim()
        require(model.isNotEmpty() && model.length <= 120 && model.none(Char::isISOControl)) {
            "Enter a valid provider model ID."
        }
        require(messages.isNotEmpty() && messages.size <= MAX_MESSAGES) {
            "Provider chat must contain between 1 and $MAX_MESSAGES messages."
        }
        val totalChars = messages.sumOf { it.content.length.toLong() }
        require(totalChars <= MAX_INPUT_CHARS) {
            "Provider prompt exceeds the $MAX_INPUT_CHARS-character safety limit."
        }
        val encodedMessages = JSONArray()
        messages.forEach { message ->
            require(message.role in allowedRoles) { "Unsupported provider chat role." }
            require(message.content.isNotBlank()) { "Provider chat messages cannot be blank." }
            encodedMessages.put(
                JSONObject()
                    .put("role", message.role)
                    .put("content", message.content)
            )
        }
        return JSONObject()
            .put("model", model)
            .put("messages", encodedMessages)
            .put("stream", false)
            .put("max_tokens", maxTokens.coerceIn(128, 8192))
            .toString()
    }

    fun extractAssistantContent(responseJson: String): String {
        val root = JSONObject(responseJson)
        val choice = root.optJSONArray("choices")?.optJSONObject(0)
            ?: throw IllegalStateException("Provider response did not include a chat completion.")
        val message = choice.optJSONObject("message")
            ?: throw IllegalStateException("Provider response did not include an assistant message.")
        val rawContent = message.opt("content")
        val content = when (rawContent) {
            is String -> rawContent
            is JSONArray -> buildString {
                for (index in 0 until rawContent.length()) {
                    val part = rawContent.optJSONObject(index) ?: continue
                    if (part.optString("type") == "text") append(part.optString("text"))
                }
            }
            else -> ""
        }.trim()
        require(content.isNotEmpty()) { "Provider returned an empty assistant response." }
        require(content.length <= MAX_OUTPUT_CHARS) {
            "Provider response exceeds the $MAX_OUTPUT_CHARS-character safety limit."
        }
        return content
    }
}

class IntegrationsClient(dnsDelegate: Dns = Dns.SYSTEM) {

    private val client = createHttpClient(dnsDelegate)

    companion object {
        private const val MAX_API_BYTES = 1_048_576 // 1 MB
        private const val MAX_TREE_BYTES = 2_097_152 // 2 MB
        private val SLUG_PART_REGEX = Regex("^[A-Za-z0-9._-]+$")

        internal fun createHttpClient(systemDns: Dns = Dns.SYSTEM): OkHttpClient =
            EndpointPolicy.createGuardedHttpClient(
                systemDns = systemDns,
                allowStrictLoopback = true,
                connectTimeoutSeconds = 12L,
                readTimeoutSeconds = 25L
            )
    }

    suspend fun fetchGitHubRepo(input: String): Result<GitHubRepoInfo> = withContext(Dispatchers.IO) {
        runCatchingPreservingCancellation {
            val slug = normalizeGitHubSlug(input)
            val slugParts = slug.split("/")
            require(
                slugParts.size == 2 &&
                    SLUG_PART_REGEX.matches(slugParts[0]) &&
                    SLUG_PART_REGEX.matches(slugParts[1])
            ) { "Enter owner/repo (e.g. google/compose-samples)" }

            val metaReq = Request.Builder()
                .url("https://api.github.com/repos/$slug")
                .header("Accept", "application/vnd.github+json")
                .header("User-Agent", "ForgeStudio-Android")
                .build()
            val metaBody = client.newCall(metaReq).awaitResponse().use { res ->
                val body = EndpointPolicy.readBodyTextBounded(res.body, MAX_API_BYTES)
                if (!res.isSuccessful) {
                    val hint = if (res.code == 403) " (rate limit reached, retry shortly)" else if (res.code == 404) " (repository not found or private)" else ""
                    throw IllegalStateException("GitHub API ${res.code}$hint")
                }
                body
            }
            val meta = JSONObject(metaBody)
            val branch = meta.optString("default_branch", "main").ifBlank { "main" }
            val encodedBranch = URLEncoder.encode(branch, "UTF-8")

            val files = mutableListOf<String>()
            // Try recursive git tree first for full structure overview
            val treeReq = Request.Builder()
                .url("https://api.github.com/repos/$slug/git/trees/$encodedBranch?recursive=1")
                .header("Accept", "application/vnd.github+json")
                .header("User-Agent", "ForgeStudio-Android")
                .build()
            runCatchingPreservingCancellation {
                client.newCall(treeReq).awaitResponse().use { res ->
                    if (res.isSuccessful) {
                        val arr = JSONObject(EndpointPolicy.readBodyTextBounded(res.body, MAX_TREE_BYTES))
                            .optJSONArray("tree") ?: JSONArray()
                        for (i in 0 until minOf(arr.length(), 80)) {
                            val item = arr.optJSONObject(i)
                            val path = item?.optString("path").orEmpty()
                            val type = item?.optString("type").orEmpty()
                            if (path.isNotBlank()) files.add(if (type == "tree") "$path/" else path)
                        }
                    }
                }
            }
            if (files.isEmpty()) {
                val contentsReq = Request.Builder()
                    .url("https://api.github.com/repos/$slug/contents")
                    .header("Accept", "application/vnd.github+json")
                    .header("User-Agent", "ForgeStudio-Android")
                    .build()
                runCatchingPreservingCancellation {
                    client.newCall(contentsReq).awaitResponse().use { res ->
                        if (res.isSuccessful) {
                            val arr = JSONArray(EndpointPolicy.readBodyTextBounded(res.body, MAX_API_BYTES))
                            for (i in 0 until minOf(arr.length(), 40)) {
                                val item = arr.optJSONObject(i)
                                val name = item?.optString("name").orEmpty()
                                val type = item?.optString("type").orEmpty()
                                if (name.isNotBlank()) files.add(if (type == "dir") "$name/" else name)
                            }
                        }
                    }
                }
            }

            var readme = ""
            val readmeReq = Request.Builder()
                .url("https://api.github.com/repos/$slug/readme")
                .header("Accept", "application/vnd.github+json")
                .header("User-Agent", "ForgeStudio-Android")
                .build()
            runCatchingPreservingCancellation {
                client.newCall(readmeReq).awaitResponse().use { res ->
                    if (res.isSuccessful) {
                        val obj = JSONObject(EndpointPolicy.readBodyTextBounded(res.body, MAX_API_BYTES))
                        val encoded = obj.optString("content").filterNot { it.isWhitespace() }
                        if (encoded.isNotEmpty() && encoded.length <= MAX_API_BYTES) {
                            readme = runCatching {
                                String(Base64.decode(encoded, Base64.DEFAULT), Charsets.UTF_8).take(12000)
                            }.getOrDefault("")
                        }
                    }
                }
            }

            val safeFallbackUrl = "https://github.com/$slug"
            val rawHtmlUrl = meta.optString("html_url", safeFallbackUrl)
            val validHtmlUrl = EndpointPolicy.validate(rawHtmlUrl)
                .getOrNull()
                ?.takeIf { it.scheme == "https" && !EndpointPolicy.isLoopbackUrl(it) }
                ?.toString()
                ?: safeFallbackUrl
            GitHubRepoInfo(
                fullName = meta.optString("full_name", slug),
                description = meta.optString("description", "No description").ifBlank { "No description" },
                language = meta.optString("language", "Mixed").ifBlank { "Mixed" },
                stars = meta.optInt("stargazers_count", 0),
                defaultBranch = meta.optString("default_branch", "main"),
                htmlUrl = validHtmlUrl,
                readmePreview = readme.ifBlank { "# ${meta.optString("full_name", slug)}\nNo README found." },
                files = files
            )
        }
    }

    suspend fun testProviderEndpoint(
        baseUrl: String,
        apiKey: String?
    ): Result<String> = withContext(Dispatchers.IO) {
        runCatchingPreservingCancellation {
            val parsed = EndpointPolicy.validate(baseUrl).getOrThrow()
            val cleanBase = parsed.toString().trimEnd('/')
            val startMs = System.currentTimeMillis()
            val reqBuilder = Request.Builder()
                .url("$cleanBase/models")
                .header("Accept", "application/json")
            if (!apiKey.isNullOrBlank()) {
                reqBuilder.header("Authorization", "Bearer ${apiKey.trim()}")
            }
            client.newCall(reqBuilder.build()).awaitResponse().use { res ->
                val elapsedMs = System.currentTimeMillis() - startMs
                val text = EndpointPolicy.readBodyTextBounded(res.body, MAX_API_BYTES)
                if (!res.isSuccessful) {
                    throw IllegalStateException("HTTP ${res.code} (${elapsedMs}ms): verify URL or key")
                }
                val count = runCatching {
                    JSONObject(text).optJSONArray("data")?.length() ?: 0
                }.getOrDefault(0)
                if (count > 0) {
                    "HTTP ${res.code} · ${elapsedMs}ms · $count models"
                } else {
                    "HTTP ${res.code} · ${elapsedMs}ms · Connected"
                }
            }
        }
    }

    suspend fun sendWebhook(url: String, eventName: String, payloadText: String): Result<String> =
        withContext(Dispatchers.IO) {
            runCatchingPreservingCancellation {
                val parsed = EndpointPolicy.validate(url).getOrThrow()
                val bodyJson = JSONObject().apply {
                    put("event", eventName)
                    put("source", "ForgeStudio-Android")
                    put("content", payloadText.take(2000))
                }.toString()
                val req = Request.Builder()
                    .url(parsed)
                    .post(bodyJson.toRequestBody("application/json; charset=utf-8".toMediaType()))
                    .build()
                client.newCall(req).awaitResponse().use { res ->
                    if (!res.isSuccessful) throw IllegalStateException("Webhook returned HTTP ${res.code}")
                    "Webhook delivered · HTTP ${res.code}"
                }
            }
        }

    /**
     * Executes an OpenAI-compatible `/chat/completions` request against a user-configured
     * provider (Groq, OpenRouter, Mistral, Hugging Face Router, or strict-loopback Ollama).
     * Never logs or leaks API keys. Enforces endpoint policy, guarded DNS, and bounded responses.
     */
    suspend fun chatCompletion(
        baseUrl: String,
        apiKey: String?,
        modelId: String,
        systemInstruction: String = "",
        history: List<Pair<String, String>> = emptyList(),
        prompt: String,
        maxTokens: Int = 4096
    ): String = withContext(Dispatchers.IO) {
        val parsed = EndpointPolicy.validate(baseUrl).getOrThrow()
        val cleanBase = parsed.toString().trimEnd('/')
        val safeModel = modelId.trim().ifBlank {
            throw IllegalArgumentException("Set a default model ID for this provider before generating.")
        }
        val messages = buildList {
            if (systemInstruction.isNotBlank()) {
                add(ProviderChatMessage(role = "system", content = systemInstruction.take(12_000)))
            }
            history.takeLast(16).forEach { (role, text) ->
                val mappedRole = if (role == "model" || role == "assistant") "assistant" else "user"
                if (text.isNotBlank()) {
                    add(ProviderChatMessage(role = mappedRole, content = text.take(4_000)))
                }
            }
            add(ProviderChatMessage(role = "user", content = prompt.take(32_000)))
        }
        val bodyJson = ProviderChatProtocol.buildRequestBody(
            modelId = safeModel,
            messages = messages,
            maxTokens = maxTokens
        )

        val reqBuilder = Request.Builder()
            .url("$cleanBase/chat/completions")
            .header("Content-Type", "application/json")
            .header("Accept", "application/json")
            .post(bodyJson.toRequestBody("application/json; charset=utf-8".toMediaType()))
        if (!apiKey.isNullOrBlank()) {
            reqBuilder.header("Authorization", "Bearer ${apiKey.trim()}")
        }
        client.newCall(reqBuilder.build()).awaitResponse().use { res ->
            val raw = EndpointPolicy.readBodyTextBounded(res.body, MAX_API_BYTES)
            if (!res.isSuccessful) {
                val hint = when (res.code) {
                    401, 403 -> "check API key permissions"
                    404 -> "verify base URL and model ID '$safeModel'"
                    429 -> "rate limit reached, retry shortly"
                    else -> "upstream error"
                }
                throw IllegalStateException("Provider HTTP ${res.code} ($hint)")
            }
            parseOpenAiChatResponse(raw)
        }
    }

    fun parseOpenAiChatResponse(rawJson: String): String {
        val obj = JSONObject(rawJson)
        val firstChoice = obj.optJSONArray("choices")?.optJSONObject(0)
            ?: throw IllegalStateException("Provider returned no completion choices.")
        if (firstChoice.optJSONObject("message") != null) {
            return ProviderChatProtocol.extractAssistantContent(rawJson)
        }
        val legacyText = firstChoice.optString("text").trim()
        require(legacyText.isNotEmpty()) { "Provider returned an empty completion." }
        require(legacyText.length <= ProviderChatProtocol.MAX_OUTPUT_CHARS) {
            "Provider response exceeds the ${ProviderChatProtocol.MAX_OUTPUT_CHARS}-character safety limit."
        }
        return legacyText
    }

    fun normalizeGitHubSlug(raw: String): String {
        val cleaned = raw.trim()
            .substringBefore("?")
            .substringBefore("#")
            .removePrefix("https://www.github.com/")
            .removePrefix("http://www.github.com/")
            .removePrefix("www.github.com/")
            .removePrefix("https://github.com/")
            .removePrefix("http://github.com/")
            .removePrefix("github.com/")
            .removeSuffix(".git")
            .trim('/')
        val parts = cleaned.split("/")
        return if (parts.size >= 2) "${parts[0]}/${parts[1]}" else cleaned
    }
}
