package com.example.diagnostics

import android.app.ActivityManager
import android.content.ContentValues
import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.BatteryManager
import android.os.Build
import android.os.Environment
import android.os.StatFs
import android.provider.MediaStore
import com.example.BuildConfig
import com.google.firebase.FirebaseApp
import java.io.File
import java.io.FileInputStream
import java.security.MessageDigest
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import org.json.JSONArray
import org.json.JSONObject

data class DiagnosticsExport(
    val location: String,
    val passed: Int,
    val warnings: Int,
    val failed: Int,
    val sha256: String
)

object OnDeviceDiagnostics {
    private data class Check(val name: String, val status: String, val detail: String)

    fun runAndExport(context: Context): DiagnosticsExport {
        val app = context.applicationContext
        val started = System.currentTimeMillis()
        val checks = mutableListOf<Check>()
        fun add(name: String, status: String, detail: String) {
            checks += Check(name, status, detail.take(500))
        }

        val activityManager = app.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
        val memory = ActivityManager.MemoryInfo().also(activityManager::getMemoryInfo)
        add("app_identity", "PASS", "${BuildConfig.APPLICATION_ID} v${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})")
        add("device_profile", "PASS", "Android ${Build.VERSION.RELEASE} API ${Build.VERSION.SDK_INT}; ${Build.MANUFACTURER} ${Build.MODEL}; ABI ${Build.SUPPORTED_ABIS.firstOrNull().orEmpty()}")
        add("memory_headroom", if (memory.lowMemory) "WARN" else "PASS", "available=${memory.availMem}; total=${memory.totalMem}; threshold=${memory.threshold}; lowMemory=${memory.lowMemory}")
        add("runtime_heap", "INFO", "used=${Runtime.getRuntime().totalMemory() - Runtime.getRuntime().freeMemory()}; max=${Runtime.getRuntime().maxMemory()}")

        val stat = StatFs(app.filesDir.absolutePath)
        add("app_storage", if (stat.availableBytes >= 32L * 1024 * 1024) "PASS" else "WARN", "availableBytes=${stat.availableBytes}; totalBytes=${stat.totalBytes}")
        val probe = File(app.cacheDir, "forge-diagnostics-probe.tmp")
        val storageOk = runCatching {
            probe.writeBytes(byteArrayOf(70, 83, 49))
            val contentMatches = probe.readBytes().contentEquals(byteArrayOf(70, 83, 49))
            val deleted = probe.delete()
            contentMatches && deleted && !probe.exists()
        }.getOrDefault(false)
        runCatching { probe.delete() }
        add("private_storage_roundtrip", if (storageOk) "PASS" else "FAIL", "App-private cache write/read/delete test")

        val connectivity = app.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        val caps = connectivity.activeNetwork?.let(connectivity::getNetworkCapabilities)
        val validated = caps?.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) == true &&
            caps?.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED) == true
        add("validated_network", if (validated) "PASS" else "WARN", "validatedInternet=$validated; wifi=${caps?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) == true}; cellular=${caps?.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) == true}")
        val battery = app.getSystemService(Context.BATTERY_SERVICE) as BatteryManager
        add("battery", "INFO", "levelPercent=${battery.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY)}")
        val firebaseReady = FirebaseApp.getApps(app).isNotEmpty()
        add("firebase_initialization", if (firebaseReady) "PASS" else "WARN", "Firebase initialized=$firebaseReady; credentials and tokens are not collected")
        val apkDigest = runCatching { sha256(File(app.applicationInfo.sourceDir)) }
            .getOrElse { "unavailable: ${it.javaClass.simpleName}" }
        add("apk_sha256", if (apkDigest.startsWith("unavailable")) "WARN" else "INFO", apkDigest)
        add("ci_automation", "NOT_RUN", "Gradle, Robolectric, instrumentation, Maestro, SAST, secret scanning and dependency scans require matching-SHA CI evidence.")
        add("screenshots", "NOT_CAPTURED", "App-window capture is intentionally omitted to avoid collecting workspace/account content.")

        val passed = checks.count { it.status == "PASS" }
        val warnings = checks.count { it.status in setOf("WARN", "INFO", "NOT_RUN", "NOT_CAPTURED") }
        val failed = checks.count { it.status == "FAIL" }
        val finished = System.currentTimeMillis()
        val stamp = SimpleDateFormat("yyyyMMdd-HHmmss", Locale.US).format(Date(finished))
        val json = JSONObject().apply {
            put("schema", "forgestudio.on-device-diagnostics/v1")
            put("generatedAtEpochMs", finished)
            put("durationMs", finished - started)
            put("app", JSONObject().put("id", BuildConfig.APPLICATION_ID).put("versionName", BuildConfig.VERSION_NAME).put("versionCode", BuildConfig.VERSION_CODE).put("sourceRevision", BuildConfig.SOURCE_REVISION))
            put("device", JSONObject().put("manufacturer", Build.MANUFACTURER).put("model", Build.MODEL).put("androidRelease", Build.VERSION.RELEASE).put("api", Build.VERSION.SDK_INT))
            put("summary", JSONObject().put("passed", passed).put("warnings", warnings).put("failed", failed))
            put("checks", JSONArray().also { array -> checks.forEach { c -> array.put(JSONObject().put("name", c.name).put("status", c.status).put("detail", c.detail)) } })
        }.toString(2)
        val log = buildString {
            appendLine("Forge Studio on-device diagnostics")
            appendLine("Generated: ${Date(finished)}")
            appendLine("PASS=$passed WARN/INFO=$warnings FAIL=$failed")
            checks.forEach { appendLine("[${it.status}] ${it.name}: ${it.detail}") }
        }
        val html = buildString {
            appendLine("<!doctype html><html><head><meta charset=\"utf-8\"><meta name=\"viewport\" content=\"width=device-width,initial-scale=1\"><title>Forge Studio Diagnostics</title></head><body>")
            appendLine("<h1>Forge Studio — On-device diagnostics</h1><p>PASS $passed · WARN/INFO $warnings · FAIL $failed</p><table><tr><th>Check</th><th>Status</th><th>Detail</th></tr>")
            checks.forEach { appendLine("<tr><td>${escape(it.name)}</td><td>${escape(it.status)}</td><td>${escape(it.detail)}</td></tr>") }
            appendLine("</table><p>CI-only suites and screenshots are explicitly marked when not captured by this app.</p></body></html>")
        }
        val files = linkedMapOf(
            "Complete_Test_Report.html" to html.toByteArray(),
            "test-results.json" to json.toByteArray(),
            "execution-log.txt" to log.toByteArray(),
            "performance-metrics.json" to JSONObject().put("availableMemoryBytes", memory.availMem).put("totalMemoryBytes", memory.totalMem).put("maxRuntimeHeapBytes", Runtime.getRuntime().maxMemory()).put("durationMs", finished - started).toString(2).toByteArray(),
            "security-audit.json" to JSONObject().put("onDeviceScope", "non-invasive configuration checks only").put("secretScanning", "NOT_RUN").put("sast", "NOT_RUN").put("dependencyAudit", "NOT_RUN").toString(2).toByteArray(),
            "acceptance-summary.md" to "# Forge Studio on-device diagnostics\n\nPASS: $passed\n\nWARN/INFO/NOT_RUN: $warnings\n\nFAIL: $failed\n\nCI-only checks and screenshots are not represented as passed.\n".toByteArray()
        )
        val checksums = files.entries.joinToString("\n") { (name, bytes) -> "${sha256(bytes)}  $name" } + "\n"
        val zipBytes = java.io.ByteArrayOutputStream().use { buffer ->
            ZipOutputStream(buffer).use { zip ->
                files.forEach { (name, bytes) ->
                    zip.putNextEntry(ZipEntry(name)); zip.write(bytes); zip.closeEntry()
                }
                zip.putNextEntry(ZipEntry("SHA256SUMS.txt")); zip.write(checksums.toByteArray()); zip.closeEntry()
            }
            buffer.toByteArray()
        }
        val zipHash = sha256(zipBytes)
        val filename = "ForgeStudio-Diagnostics-$stamp.zip"
        val location: String
        if (Build.VERSION.SDK_INT >= 29) {
            val values = ContentValues().apply {
                put(MediaStore.Downloads.DISPLAY_NAME, filename)
                put(MediaStore.Downloads.MIME_TYPE, "application/zip")
                put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS + "/ForgeStudio/Diagnostics")
                put(MediaStore.Downloads.IS_PENDING, 1)
            }
            val resolver = app.contentResolver
            val uri = requireNotNull(resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)) { "Unable to create Downloads item" }
            try {
                requireNotNull(resolver.openOutputStream(uri)) { "Unable to open report ZIP" }.use { it.write(zipBytes) }
                resolver.update(uri, ContentValues().apply { put(MediaStore.Downloads.IS_PENDING, 0) }, null, null)
            } catch (error: Throwable) {
                resolver.delete(uri, null, null)
                throw error
            }
            location = "Downloads/ForgeStudio/Diagnostics/$filename"
        } else {
            val folder = File(app.getExternalFilesDir(Environment.DIRECTORY_DOCUMENTS) ?: app.filesDir, "Diagnostics")
            check(folder.exists() || folder.mkdirs()) { "Unable to create app-private diagnostics folder" }
            File(folder, filename).writeBytes(zipBytes)
            location = "App-specific Documents/Diagnostics/$filename"
        }
        return DiagnosticsExport(location, passed, warnings, failed, zipHash)
    }

    private fun sha256(file: File): String = FileInputStream(file).use { input ->
        val digest = MessageDigest.getInstance("SHA-256")
        val buffer = ByteArray(16 * 1024)
        while (true) { val count = input.read(buffer); if (count < 0) break; digest.update(buffer, 0, count) }
        digest.digest().joinToString("") { "%02x".format(it) }
    }

    private fun sha256(bytes: ByteArray): String =
        MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }

    private fun escape(value: String): String =
        value.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;")
}
