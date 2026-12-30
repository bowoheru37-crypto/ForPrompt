package com.example.data.runtime

import android.content.Context
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

/**
 * Unified polyglot execution engine for Node.js, Python, Lua, Go, Rust, WebAssembly, C, Blood, and Mungil.
 *
 * Modes:
 * - ON-DEVICE: Runs Node.js/JS (V8 + Node shims), WASM (WAT assembler / binary .wasm),
 *              Lua (pure-Kotlin core), Python (pure-Kotlin Python-Lite), Blood (algebraic-effects subset),
 *              and Mungil (bilingual ID/EN micro-script) completely offline.
 * - CLOUD_SANDBOX: Calls live Wandbox public API (free, no key) with automatic compiler discovery
 *                  OR a user-configured self-hosted Piston/Wandbox endpoint.
 * - AUTO: Uses instant on-device engine for Node.js/WASM/Lua/Python/Blood/Mungil and cloud compiler for Go/Rust/C.
 */
class PolyglotRuntimeEngine(context: Context) {

    private val jsWasm = JsWasmSandboxRunner(context.applicationContext)
    private val client = OkHttpClient.Builder()
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .dns(com.example.data.network.EndpointPolicy.guardedDns())
        .followRedirects(true)
        .followSslRedirects(false)
        .addNetworkInterceptor { chain ->
            val req = chain.request()
            com.example.data.network.EndpointPolicy.validate(req.url.toString()).getOrThrow()
            chain.proceed(req)
        }
        .build()

    // Cached Wandbox compiler identifiers discovered live via GET /api/list.json
    private val wandboxCompilers = ConcurrentHashMap<String, String>()

    companion object {
        const val DEFAULT_WANDBOX_BASE = "https://wandbox.org"
        private const val MAX_CODE_CHARS = 100_000
        private const val MAX_RESPONSE_BYTES = 2_097_152 // 2 MB cap
    }

    suspend fun execute(
        language: RuntimeLanguage,
        code: String,
        stdin: String = "",
        mode: ExecutionMode = ExecutionMode.AUTO,
        customSandboxUrl: String = "",
        sandboxApiKey: String? = null
    ): ExecutionResult {
        val cleanCode = code.take(MAX_CODE_CHARS)
        if (cleanCode.isBlank()) {
            return ExecutionResult(
                language = language,
                modeUsed = "NONE",
                compilerName = language.label,
                stdout = "",
                stderr = "Enter code before running.",
                exitCode = 1,
                elapsedMs = 0L,
                ok = false
            )
        }

        val useCloud = when (mode) {
            ExecutionMode.ON_DEVICE -> false
            ExecutionMode.CLOUD_SANDBOX -> language != RuntimeLanguage.WASM &&
                language != RuntimeLanguage.BLOOD &&
                language != RuntimeLanguage.MUNGIL
            ExecutionMode.AUTO -> !language.supportsOnDevice
        }

        if (!useCloud) {
            return runOnDevice(language, cleanCode, stdin)
        }

        val rawBase = customSandboxUrl.trim().trimEnd('/').ifBlank { DEFAULT_WANDBOX_BASE }
        val validated = com.example.data.network.EndpointPolicy.validate(rawBase)
        val parsed = validated.getOrNull()
        if (parsed == null) {
            return ExecutionResult(
                language = language,
                modeUsed = "CLOUD",
                compilerName = language.label,
                stdout = "",
                stderr = validated.exceptionOrNull()?.message
                    ?: "Invalid sandbox URL. Use a valid https:// (or loopback http://) endpoint.",
                exitCode = 1,
                elapsedMs = 0L,
                ok = false
            )
        }
        val base = parsed.toString().trimEnd('/')
        val safeApiKey = if (parsed.scheme == "https" || com.example.data.network.EndpointPolicy.isLoopbackUrl(parsed)) {
            sandboxApiKey
        } else null

        return if (base.contains("piston", ignoreCase = true) || base.endsWith("/execute")) {
            runPistonSandbox(base, safeApiKey, language, cleanCode, stdin)
        } else {
            runWandboxSandbox(base, language, cleanCode, stdin)
        }
    }

    suspend fun executeJsDebug(
        code: String,
        stdin: String = "",
        probeExpr: String = ""
    ): ExecutionResult {
        val cleanCode = code.take(MAX_CODE_CHARS)
        if (cleanCode.isBlank()) {
            return ExecutionResult(
                language = RuntimeLanguage.NODE_JS,
                modeUsed = "ON-DEVICE",
                compilerName = "Chromium V8 + Node.js Shims",
                stdout = "",
                stderr = "Enter JavaScript code (or load a debug template) before running.",
                exitCode = 1,
                elapsedMs = 0L,
                ok = false
            )
        }
        return jsWasm.runNodeJs(
            code = cleanCode,
            stdin = stdin.take(16_000),
            probeExpr = probeExpr.take(4_000)
        )
    }

    suspend fun executeWasmBinary(bytes: ByteArray): ExecutionResult {
        JsWasmSandboxRunner.validateWasmBinary(bytes).onFailure { err ->
            return ExecutionResult(
                language = RuntimeLanguage.WASM,
                modeUsed = "ON-DEVICE",
                compilerName = "Chromium WebAssembly Engine",
                stdout = "",
                stderr = err.message ?: "Select a valid .wasm binary (max 1 MB).",
                exitCode = 1,
                elapsedMs = 0L,
                ok = false
            )
        }
        return jsWasm.runWasmBytes(bytes)
    }

    private suspend fun runOnDevice(
        language: RuntimeLanguage,
        code: String,
        stdin: String
    ): ExecutionResult = when (language) {
        RuntimeLanguage.NODE_JS -> jsWasm.runNodeJs(code, stdin)
        RuntimeLanguage.LUA -> withContext(Dispatchers.Default) { LocalLuaInterpreter.execute(code) }
        RuntimeLanguage.PYTHON -> withContext(Dispatchers.Default) { LocalPythonInterpreter.execute(code) }
        RuntimeLanguage.BLOOD -> withContext(Dispatchers.Default) { LocalBloodInterpreter.execute(code) }
        RuntimeLanguage.MUNGIL -> withContext(Dispatchers.Default) { LocalMungilInterpreter.execute(code) }
        RuntimeLanguage.WASM -> {
            val assembled = withContext(Dispatchers.Default) { WatAssembler.assemble(code) }
            assembled.fold(
                onSuccess = { bytes -> jsWasm.runWasmBytes(bytes) },
                onFailure = { err ->
                    ExecutionResult(
                        language = RuntimeLanguage.WASM,
                        modeUsed = "ON-DEVICE",
                        compilerName = "Forge WAT Assembler",
                        stdout = "",
                        stderr = err.message ?: "Invalid WAT module syntax.",
                        exitCode = 1,
                        elapsedMs = 0L,
                        ok = false
                    )
                }
            )
        }
        RuntimeLanguage.GO, RuntimeLanguage.RUST, RuntimeLanguage.C_LANG -> ExecutionResult(
            language = language,
            modeUsed = "OFFLINE",
            compilerName = language.label,
            stdout = "",
            stderr = "${language.label} requires a native compiler toolchain. Switch mode to Auto or Cloud to compile via Wandbox / your custom sandbox endpoint (zero DCL on device).",
            exitCode = 127,
            elapsedMs = 0L,
            ok = false
        )
    }

    private suspend fun resolveWandboxCompiler(baseUrl: String, filter: String): String = withContext(Dispatchers.IO) {
        wandboxCompilers["$baseUrl:$filter"]?.let { return@withContext it }

        val req = Request.Builder()
            .url("$baseUrl/api/list.json")
            .header("Accept", "application/json")
            .header("User-Agent", "ForgeStudio-Android")
            .build()
        val body = client.newCall(req).execute().use { res ->
            if (!res.isSuccessful) throw IllegalStateException("Compiler list HTTP ${res.code}")
            com.example.data.network.EndpointPolicy.readBodyTextBounded(res.body, MAX_RESPONSE_BYTES)
        }
        val arr = JSONArray(body)
        val candidates = mutableListOf<String>()
        for (i in 0 until arr.length()) {
            val obj = arr.optJSONObject(i) ?: continue
            val name = obj.optString("name")
            val lang = obj.optString("language").lowercase()
            val matches = when (filter) {
                "nodejs" -> name.startsWith("nodejs-") && !name.contains("head")
                "cpython" -> name.startsWith("cpython-") && !name.contains("head")
                "lua" -> name.startsWith("lua-") && !name.contains("head")
                "go" -> (name.startsWith("go-") || lang == "go") && !name.contains("head")
                "rust" -> name.startsWith("rust-") && !name.contains("head")
                "gcc" -> name.startsWith("gcc-") && !name.contains("-c-") && !name.contains("head")
                else -> name.contains(filter)
            }
            if (matches) candidates.add(name)
        }
        // Prefer latest stable compiler identifier
        val chosen = candidates.sortedDescending().firstOrNull()
            ?: when (filter) {
                "nodejs" -> "nodejs-20.17.0"
                "cpython" -> "cpython-3.12.7"
                "lua" -> "lua-5.4.7"
                "go" -> "go-1.23.2"
                "rust" -> "rust-1.82.0"
                else -> "gcc-13.2.0"
            }
        if (wandboxCompilers.size > 32) wandboxCompilers.clear()
        wandboxCompilers["$baseUrl:$filter"] = chosen
        chosen
    }

    private suspend fun runWandboxSandbox(
        baseUrl: String,
        language: RuntimeLanguage,
        code: String,
        stdin: String
    ): ExecutionResult = withContext(Dispatchers.IO) {
        val start = System.currentTimeMillis()
        try {
            val compiler = resolveWandboxCompiler(baseUrl, language.wandboxFilter)
            val payload = JSONObject().apply {
                put("compiler", compiler)
                put("code", code)
                if (stdin.isNotEmpty()) put("stdin", stdin)
                if (language == RuntimeLanguage.C_LANG) put("options", "warning,c17")
            }.toString()

            val req = Request.Builder()
                .url("$baseUrl/api/compile.json")
                .header("Content-Type", "application/json")
                .header("Accept", "application/json")
                .header("User-Agent", "ForgeStudio-Android")
                .post(payload.toRequestBody("application/json; charset=utf-8".toMediaType()))
                .build()

            client.newCall(req).execute().use { res ->
                val raw = com.example.data.network.EndpointPolicy.readBodyTextBounded(res.body, MAX_RESPONSE_BYTES)
                if (!res.isSuccessful) {
                    throw IllegalStateException("Sandbox HTTP ${res.code}: ${raw.take(180)}")
                }
                val obj = JSONObject(raw)
                val statusStr = obj.optString("status", "0")
                val exitCode = statusStr.toIntOrNull() ?: if (obj.has("compiler_error")) 1 else 0
                val compOut = buildString {
                    append(obj.optString("compiler_output"))
                    val ce = obj.optString("compiler_error")
                    if (ce.isNotBlank()) {
                        if (isNotEmpty()) append('\n')
                        append(ce)
                    }
                }.trim()
                ExecutionResult(
                    language = language,
                    modeUsed = "CLOUD (Wandbox)",
                    compilerName = compiler,
                    stdout = obj.optString("program_output").take(32_000).trimEnd(),
                    stderr = obj.optString("program_error").take(16_000).trimEnd(),
                    compilerOutput = compOut.take(16_000),
                    exitCode = exitCode,
                    elapsedMs = System.currentTimeMillis() - start,
                    ok = exitCode == 0 && obj.optString("compiler_error").isBlank()
                )
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            ExecutionResult(
                language = language,
                modeUsed = "CLOUD (Wandbox)",
                compilerName = language.label,
                stdout = "",
                stderr = e.localizedMessage ?: "Cloud sandbox unreachable. Check connection or try On-Device mode.",
                exitCode = 1,
                elapsedMs = System.currentTimeMillis() - start,
                ok = false
            )
        }
    }

    private suspend fun runPistonSandbox(
        baseUrl: String,
        apiKey: String?,
        language: RuntimeLanguage,
        code: String,
        stdin: String
    ): ExecutionResult = withContext(Dispatchers.IO) {
        val start = System.currentTimeMillis()
        try {
            val url = when {
                baseUrl.endsWith("/execute") -> baseUrl
                baseUrl.endsWith("/api/v2") -> "$baseUrl/execute"
                else -> "$baseUrl/api/v2/execute"
            }
            val ext = language.extension
            val body = JSONObject().apply {
                put("language", language.pistonName)
                put("version", "*")
                put("files", JSONArray().apply {
                    put(JSONObject().apply {
                        put("name", "main.$ext")
                        put("content", code)
                    })
                })
                if (stdin.isNotEmpty()) put("stdin", stdin)
            }.toString()

            val reqBuilder = Request.Builder()
                .url(url)
                .header("Content-Type", "application/json")
                .post(body.toRequestBody("application/json; charset=utf-8".toMediaType()))
            if (!apiKey.isNullOrBlank()) {
                reqBuilder.header("Authorization", "Bearer ${apiKey.trim()}")
            }

            client.newCall(reqBuilder.build()).execute().use { res ->
                val raw = com.example.data.network.EndpointPolicy.readBodyTextBounded(res.body, MAX_RESPONSE_BYTES)
                if (!res.isSuccessful) {
                    throw IllegalStateException("Piston HTTP ${res.code}: ${raw.take(180)}")
                }
                val obj = JSONObject(raw)
                val compile = obj.optJSONObject("compile")
                val run = obj.optJSONObject("run")
                val exit = run?.optInt("code", compile?.optInt("code", 0) ?: 0) ?: 0
                ExecutionResult(
                    language = language,
                    modeUsed = "CLOUD (Piston)",
                    compilerName = "${obj.optString("language", language.pistonName)} ${obj.optString("version")}".trim(),
                    stdout = run?.optString("stdout").orEmpty().take(32_000).trimEnd(),
                    stderr = run?.optString("stderr").orEmpty().take(16_000).trimEnd(),
                    compilerOutput = compile?.optString("output").orEmpty().take(16_000).trimEnd(),
                    exitCode = exit,
                    elapsedMs = System.currentTimeMillis() - start,
                    ok = exit == 0 && (compile == null || compile.optInt("code", 0) == 0)
                )
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            ExecutionResult(
                language = language,
                modeUsed = "CLOUD (Piston)",
                compilerName = language.label,
                stdout = "",
                stderr = e.localizedMessage ?: "Custom Piston endpoint failed.",
                exitCode = 1,
                elapsedMs = System.currentTimeMillis() - start,
                ok = false
            )
        }
    }
}
