package com.example.data.network

import android.util.Base64
import com.example.data.GitHubRepoInfo
import kotlinx.coroutines.CancellationException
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
        runCatching {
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
            val metaBody = client.newCall(metaReq).execute().use { res ->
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
            runCatching {
                client.newCall(treeReq).execute().use { res ->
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
            }.onFailure { if (it is CancellationException) throw it }
            if (files.isEmpty()) {
                val contentsReq = Request.Builder()
                    .url("https://api.github.com/repos/$slug/contents")
                    .header("Accept", "application/vnd.github+json")
                    .header("User-Agent", "ForgeStudio-Android")
                    .build()
                runCatching {
                    client.newCall(contentsReq).execute().use { res ->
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
                }.onFailure { if (it is CancellationException) throw it }
            }

            var readme = ""
            val readmeReq = Request.Builder()
                .url("https://api.github.com/repos/$slug/readme")
                .header("Accept", "application/vnd.github+json")
                .header("User-Agent", "ForgeStudio-Android")
                .build()
            runCatching {
                client.newCall(readmeReq).execute().use { res ->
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
            }.onFailure { if (it is CancellationException) throw it }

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
        }.onFailure { if (it is CancellationException) throw it }
    }

    suspend fun testProviderEndpoint(
        baseUrl: String,
        apiKey: String?
    ): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val parsed = EndpointPolicy.validate(baseUrl).getOrThrow()
            val cleanBase = parsed.toString().trimEnd('/')
            val startMs = System.currentTimeMillis()
            val reqBuilder = Request.Builder()
                .url("$cleanBase/models")
                .header("Accept", "application/json")
            if (!apiKey.isNullOrBlank()) {
                reqBuilder.header("Authorization", "Bearer ${apiKey.trim()}")
            }
            client.newCall(reqBuilder.build()).execute().use { res ->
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
        }.onFailure { if (it is CancellationException) throw it }
    }

    suspend fun sendWebhook(url: String, eventName: String, payloadText: String): Result<String> =
        withContext(Dispatchers.IO) {
            runCatching {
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
                client.newCall(req).execute().use { res ->
                    if (!res.isSuccessful) throw IllegalStateException("Webhook returned HTTP ${res.code}")
                    "Webhook delivered · HTTP ${res.code}"
                }
            }.onFailure { if (it is CancellationException) throw it }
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
        val messages = JSONArray().apply {
            if (systemInstruction.isNotBlank()) {
                put(JSONObject().put("role", "system").put("content", systemInstruction.take(12_000)))
            }
            history.takeLast(16).forEach { (role, text) ->
                val mappedRole = if (role == "model" || role == "assistant") "assistant" else "user"
                if (text.isNotBlank()) {
                    put(JSONObject().put("role", mappedRole).put("content", text.take(4_000)))
                }
            }
            put(JSONObject().put("role", "user").put("content", prompt.take(32_000)))
        }
        val bodyJson = JSONObject().apply {
            put("model", safeModel)
            put("messages", messages)
            put("max_tokens", maxTokens.coerceIn(128, 8192))
            put("stream", false)
        }.toString()

        val reqBuilder = Request.Builder()
            .url("$cleanBase/chat/completions")
            .header("Content-Type", "application/json")
            .header("Accept", "application/json")
            .post(bodyJson.toRequestBody("application/json; charset=utf-8".toMediaType()))
        if (!apiKey.isNullOrBlank()) {
            reqBuilder.header("Authorization", "Bearer ${apiKey.trim()}")
        }
        client.newCall(reqBuilder.build()).execute().use { res ->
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
        val content = firstChoice.optJSONObject("message")?.optString("content")
            ?.takeIf { it.isNotBlank() }
            ?: firstChoice.optString("text")
        if (content.isBlank()) {
            throw IllegalStateException("Provider returned an empty completion.")
        }
        return content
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
