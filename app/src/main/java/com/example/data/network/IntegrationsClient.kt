package com.example.data.network

import android.util.Base64
import com.example.data.GitHubRepoInfo
import com.example.data.io.readBoundedBytesBlocking
import com.example.core.runCatchingPreservingCancellation
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.io.InputStream
import java.util.concurrent.TimeUnit
import okhttp3.ResponseBody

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

    fun buildRequestBody(modelId: String, messages: List<ProviderChatMessage>): String {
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
            .put("max_tokens", 4096)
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

class IntegrationsClient {

    private companion object {
        const val MAX_GITHUB_METADATA_BYTES = 512 * 1024
        const val MAX_GITHUB_TREE_BYTES = 2 * 1024 * 1024
        const val MAX_GITHUB_CONTENTS_BYTES = 512 * 1024
        const val MAX_PROVIDER_MODELS_BYTES = 256 * 1024
        const val MAX_PROVIDER_COMPLETION_BYTES = 1024 * 1024
    }

    private val client = OkHttpClient.Builder()
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(25, TimeUnit.SECONDS)
        .followRedirects(false)
        .followSslRedirects(false)
        .dns(RemoteEndpointPolicy.guardedDns())
        .build()

    private val localOllamaClient = OkHttpClient.Builder()
        .connectTimeout(3, TimeUnit.SECONDS)
        .readTimeout(8, TimeUnit.SECONDS)
        .followRedirects(false)
        .followSslRedirects(false)
        .dns(RemoteEndpointPolicy.guardedLoopbackDns())
        .build()

    private val providerGenerationClient = client.newBuilder()
        .readTimeout(45, TimeUnit.SECONDS)
        .callTimeout(60, TimeUnit.SECONDS)
        .build()

    private val localOllamaGenerationClient = localOllamaClient.newBuilder()
        .readTimeout(60, TimeUnit.SECONDS)
        .callTimeout(90, TimeUnit.SECONDS)
        .build()

    suspend fun fetchGitHubRepo(input: String): Result<GitHubRepoInfo> = withContext(Dispatchers.IO) {
        runCatchingPreservingCancellation {
            val slug = normalizeGitHubSlug(input)
            require(slug.contains("/")) { "Enter owner/repo (e.g. google/compose-samples)" }

            val metaReq = Request.Builder()
                .url("https://api.github.com/repos/$slug")
                .header("Accept", "application/vnd.github+json")
                .header("User-Agent", "ForgeStudio-Android")
                .build()
            val metaBody = client.newCall(metaReq).awaitResponse().use { res ->
                val body = res.body.readUtf8Bounded(MAX_GITHUB_METADATA_BYTES)
                if (!res.isSuccessful) {
                    val hint = if (res.code == 403) " (rate limit reached, retry shortly)" else if (res.code == 404) " (repository not found or private)" else ""
                    throw IllegalStateException("GitHub API ${res.code}$hint")
                }
                body
            }
            val meta = JSONObject(metaBody)
            val branch = meta.optString("default_branch", "main").ifBlank { "main" }

            val files = mutableListOf<String>()
            // Try recursive git tree first for full structure overview
            val treeReq = Request.Builder()
                .url("https://api.github.com/repos/$slug/git/trees/$branch?recursive=1")
                .header("Accept", "application/vnd.github+json")
                .header("User-Agent", "ForgeStudio-Android")
                .build()
            runCatchingPreservingCancellation {
                client.newCall(treeReq).awaitResponse().use { res ->
                    if (res.isSuccessful) {
                        val arr = JSONObject(res.body.readUtf8Bounded(MAX_GITHUB_TREE_BYTES)).optJSONArray("tree") ?: JSONArray()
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
                            val arr = JSONArray(res.body.readUtf8Bounded(MAX_GITHUB_CONTENTS_BYTES))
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
                        val obj = JSONObject(res.body.readUtf8Bounded(MAX_GITHUB_CONTENTS_BYTES))
                        val encoded = obj.optString("content").replace("\n", "")
                        if (encoded.isNotBlank()) {
                            readme = String(Base64.decode(encoded, Base64.DEFAULT), Charsets.UTF_8).take(12000)
                        }
                    }
                }
            }

            GitHubRepoInfo(
                fullName = meta.optString("full_name", slug),
                description = meta.optString("description", "No description").ifBlank { "No description" },
                language = meta.optString("language", "Mixed").ifBlank { "Mixed" },
                stars = meta.optInt("stargazers_count", 0),
                defaultBranch = meta.optString("default_branch", "main"),
                htmlUrl = meta.optString("html_url", "https://github.com/$slug"),
                readmePreview = readme.ifBlank { "# ${meta.optString("full_name", slug)}\nNo README found." },
                files = files
            )
        }
    }

    suspend fun testProviderEndpoint(
        baseUrl: String,
        apiKey: String?
    ): Result<String> = withContext(Dispatchers.IO) {
        try {
            val cleanBase = if (baseUrl.trim().startsWith("http://", ignoreCase = true)) {
                RemoteEndpointPolicy.parseLocalOllamaUrl(baseUrl)
            } else {
                RemoteEndpointPolicy.parseHttpsUrl(baseUrl)
            }
            val requestClient = if (cleanBase.isHttps) client else localOllamaClient
            val modelsUrl = cleanBase.newBuilder().addPathSegment("models").build()
            val startMs = System.currentTimeMillis()
            val reqBuilder = Request.Builder()
                .url(modelsUrl)
                .header("Accept", "application/json")
            if (!apiKey.isNullOrBlank()) {
                reqBuilder.header("Authorization", "Bearer ${apiKey.trim()}")
            }
            val message = requestClient.newCall(reqBuilder.build()).awaitResponse().use { res ->
                val elapsedMs = System.currentTimeMillis() - startMs
                val bodyText = res.body.readUtf8Bounded(MAX_PROVIDER_MODELS_BYTES)
                if (!res.isSuccessful) {
                    throw IllegalStateException("HTTP ${res.code} (${elapsedMs}ms): verify URL or key")
                }
                val count = runCatching {
                    JSONObject(bodyText).optJSONArray("data")?.length() ?: 0
                }.getOrDefault(0)
                if (count > 0) {
                    "HTTP ${res.code} · ${elapsedMs}ms · $count models"
                } else {
                    "HTTP ${res.code} · ${elapsedMs}ms · Connected"
                }
            }
            Result.success(message)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            Result.failure(error)
        }
    }

    /**
     * Executes a bounded, non-streaming OpenAI-compatible chat completion.
     * Remote HTTPS endpoints and the explicitly restricted device-local Ollama endpoint
     * use separate DNS policies and clients; redirects remain disabled.
     */
    suspend fun completeProviderChat(
        baseUrl: String,
        modelId: String,
        apiKey: String?,
        messages: List<ProviderChatMessage>,
        onComplete: (String) -> Unit = {}
    ): String = withContext(Dispatchers.IO) {
        runCatchingPreservingCancellation {
            val cleanBase = if (baseUrl.trim().startsWith("http://", ignoreCase = true)) {
                RemoteEndpointPolicy.parseLocalOllamaUrl(baseUrl)
            } else {
                RemoteEndpointPolicy.parseHttpsUrl(baseUrl)
            }
            val requestClient = if (cleanBase.isHttps) {
                providerGenerationClient
            } else {
                localOllamaGenerationClient
            }
            val completionUrl = cleanBase.newBuilder()
                .addPathSegment("chat")
                .addPathSegment("completions")
                .build()
            val requestBody = ProviderChatProtocol.buildRequestBody(modelId, messages)
                .toRequestBody("application/json; charset=utf-8".toMediaType())
            val requestBuilder = Request.Builder()
                .url(completionUrl)
                .post(requestBody)
                .header("Accept", "application/json")
                .header("User-Agent", "ForgeStudio-Android")
            val cleanKey = apiKey?.trim().orEmpty()
            if (cleanKey.isNotEmpty()) {
                require(cleanKey.length <= 8_192 && cleanKey.none(Char::isISOControl)) {
                    "Provider credential contains unsupported characters or exceeds the size limit."
                }
                requestBuilder.header("Authorization", "Bearer $cleanKey")
            }

            requestClient.newCall(requestBuilder.build()).awaitResponse().use { response ->
                val responseText = response.body.readUtf8Bounded(MAX_PROVIDER_COMPLETION_BYTES)
                if (!response.isSuccessful) {
                    throw IllegalStateException(
                        "Provider request failed with HTTP ${response.code}. Verify the model, credential, endpoint, and provider quota."
                    )
                }
                val assistantText = ProviderChatProtocol.extractAssistantContent(responseText)
                onComplete(assistantText)
                assistantText
            }
        }
    }.getOrThrow()

    suspend fun sendWebhook(url: String, eventName: String, payloadText: String): Result<String> =
        withContext(Dispatchers.IO) {
            runCatchingPreservingCancellation {
                val target = RemoteEndpointPolicy.parseHttpsUrl(url)
                val bodyJson = JSONObject().apply {
                    put("event", eventName)
                    put("source", "ForgeStudio-Android")
                    put("content", payloadText.take(2000))
                }.toString()
                val req = Request.Builder()
                    .url(target)
                    .post(bodyJson.toRequestBody("application/json; charset=utf-8".toMediaType()))
                    .build()
                client.newCall(req).awaitResponse().use { res ->
                    if (!res.isSuccessful) throw IllegalStateException("Webhook returned HTTP ${res.code}")
                    "Webhook delivered · HTTP ${res.code}"
                }
            }
        }

    fun normalizeGitHubSlug(raw: String): String {
        val cleaned = raw.trim()
            .substringBefore("?")
            .substringBefore("#")
            .removePrefix("https://github.com/")
            .removePrefix("http://github.com/")
            .removePrefix("github.com/")
            .trim('/')
        val parts = cleaned.split('/')
        if (parts.size < 2) return ""

        val owner = parts[0]
        val repository = parts[1].removeSuffix(".git")
        val safeSegment = Regex("[A-Za-z0-9._-]+")
        if (!safeSegment.matches(owner) || !safeSegment.matches(repository)) return ""
        if (owner == "." || owner == ".." || repository == "." || repository == "..") return ""
        return "$owner/$repository"
    }
}


/** Reads an HTTP response incrementally and rejects oversized bodies before unbounded allocation. */
internal fun readUtf8Bounded(input: InputStream, maxBytes: Int): String {
    require(maxBytes > 0) { "Response byte limit must be positive." }
    return input.use { stream ->
        val bytes = readBoundedBytesBlocking(
            stream,
            maxBytes,
            "HTTP response exceeds the $maxBytes-byte safety limit."
        )
        String(bytes, Charsets.UTF_8)
    }
}

private fun ResponseBody?.readUtf8Bounded(maxBytes: Int): String {
    val responseBody = this ?: return ""
    val declaredLength = responseBody.contentLength()
    if (declaredLength > maxBytes) {
        throw IOException("HTTP response exceeds the $maxBytes-byte safety limit.")
    }
    return readUtf8Bounded(responseBody.byteStream(), maxBytes)
}
