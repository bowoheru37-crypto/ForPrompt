package com.example.core.diagnostics

import android.annotation.SuppressLint
import android.app.ActivityManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.hardware.display.DisplayManager
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.BatteryManager
import android.os.Build
import android.os.PowerManager
import android.os.SystemClock
import android.view.Display
import android.webkit.WebView
import androidx.room.Room
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import com.example.R
import com.example.core.SecureKeyStore
import com.example.data.BrainCategory
import com.example.data.BrainItem
import com.example.data.CachedBrainItemEntity
import com.example.data.CachedProjectEntity
import com.example.data.ChatMessage
import com.example.data.ConnectorItem
import com.example.data.DeployRecord
import com.example.data.ForgeProject
import com.example.data.PendingDeleteEntity
import com.example.data.github.GitHubRepoCloner
import com.example.data.github.queryAvailableStorageBytes
import com.example.data.io.WorkspaceBundleIo
import com.example.data.local.ForgeDatabase
import com.example.data.network.EndpointPolicy
import com.example.data.network.IntegrationsClient
import com.example.data.network.NetworkConnectivityPolicy
import com.example.data.repository.SnapshotReconciler
import com.example.data.runtime.JsWasmSandboxRunner
import com.example.data.runtime.LocalLuaInterpreter
import com.example.data.runtime.LocalPythonInterpreter
import com.example.data.runtime.WatAssembler
import com.example.data.ai.AudioEngine
import com.google.firebase.FirebaseApp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import okhttp3.Dns
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.ResponseBody.Companion.toResponseBody
import java.io.File
import java.io.FileOutputStream
import java.net.InetAddress
import java.net.UnknownHostException
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlin.coroutines.coroutineContext

enum class DiagStatus { PASS, WARN, FAIL, SKIP }

enum class DiagCategory(val label: String) {
    DEVICE("Device & Thermal"),
    STORAGE_MEM("Memory & Storage"),
    NETWORK("Network"),
    DATABASE("Room Database"),
    SECURITY_VAULT("Keystore Vault"),
    SSRF_DNS("SSRF / DNS / HTTP"),
    ARCHIVE_IO("Archive & Backup IO"),
    COMPILER_CODEC("Compiler, Runtime & Audio"),
    FIREBASE_SYNC("Firebase & Sync Parity"),
    WEBVIEW_UI("WebView Sandbox"),
    BENCHMARK("Latency Benchmark")
}

data class DiagCheckResult(
    val id: String,
    val category: DiagCategory,
    val title: String,
    val status: DiagStatus,
    val durationMs: Long,
    val detail: String,
    val remediation: String? = null
)

data class DiagReport(
    val generatedAtMs: Long,
    val totalDurationMs: Long,
    val deviceSummary: String,
    val appSummary: String,
    val checks: List<DiagCheckResult>
) {
    val passCount: Int get() = checks.count { it.status == DiagStatus.PASS }
    val warnCount: Int get() = checks.count { it.status == DiagStatus.WARN }
    val failCount: Int get() = checks.count { it.status == DiagStatus.FAIL }
    val skipCount: Int get() = checks.count { it.status == DiagStatus.SKIP }
    val overallStatus: DiagStatus
        get() = when {
            failCount > 0 -> DiagStatus.FAIL
            warnCount > 0 -> DiagStatus.WARN
            else -> DiagStatus.PASS
        }

    fun toMarkdownReport(): String = buildString {
        val ts = SimpleDateFormat("yyyy-MM-dd HH:mm:ss z", Locale.US).format(Date(generatedAtMs))
        appendLine("# Forge Studio On-Device Diagnostics Report")
        appendLine()
        appendLine("- **Generated**: $ts")
        appendLine("- **Overall**: ${overallStatus.name} (PASS: $passCount, WARN: $warnCount, FAIL: $failCount, SKIP: $skipCount)")
        appendLine("- **Total duration**: ${totalDurationMs} ms")
        appendLine("- **Device**: $deviceSummary")
        appendLine("- **App**: $appSummary")
        appendLine("- **Privacy**: Zero API keys, emails, or user documents are included in this report.")
        appendLine()
        appendLine("| Status | Category | Check | Time (ms) | Detail |")
        appendLine("|---|---|---|---:|---|")
        checks.forEach { c ->
            val cleanDetail = c.detail.replace("|", "\\|").replace("\n", " ")
            appendLine("| ${c.status.name} | ${c.category.label} | ${c.title} | ${c.durationMs} | $cleanDetail |")
        }
        val flagged = checks.filter { !it.remediation.isNullOrBlank() && (it.status == DiagStatus.WARN || it.status == DiagStatus.FAIL) }
        if (flagged.isNotEmpty()) {
            appendLine()
            appendLine("## Recommended Actions")
            flagged.forEach { c ->
                appendLine("- **${c.title}** (${c.status.name}): ${c.remediation}")
            }
        }
    }
}

/**
 * Comprehensive, non-destructive, zero-secret on-device APK diagnostic engine.
 * Every check executes real code against the live Android runtime and isolated temporary storage.
 */
object OnDeviceDiagnosticEngine {

    private const val TOTAL_CHECKS = 22
    private const val LOW_STORAGE_WARN_BYTES = 150L * 1024L * 1024L
    private const val LOW_STORAGE_FAIL_BYTES = 50L * 1024L * 1024L

    suspend fun runAll(
        context: Context,
        keyStore: SecureKeyStore,
        userId: String,
        isCloudAuthorized: Boolean,
        pendingSyncCount: Int,
        onProgress: (completed: Int, total: Int, label: String) -> Unit = { _, _, _ -> }
    ): DiagReport = withContext(Dispatchers.IO) {
        val appCtx = context.applicationContext
        val suiteStart = SystemClock.elapsedRealtime()
        val results = mutableListOf<DiagCheckResult>()
        val benchmarks = linkedMapOf<String, Long>()
        val runtime = Runtime.getRuntime()
        val heapBeforeKb = (runtime.totalMemory() - runtime.freeMemory()) / 1024L

        suspend fun runCheck(
            id: String,
            category: DiagCategory,
            title: String,
            block: suspend () -> Triple<DiagStatus, String, String?>
        ) {
            coroutineContext.ensureActive()
            val t0 = SystemClock.elapsedRealtime()
            val (status, detail, remediation) = try {
                block()
            } catch (ce: CancellationException) {
                throw ce
            } catch (t: Throwable) {
                Triple(
                    DiagStatus.FAIL,
                    "${t::class.simpleName}: ${t.localizedMessage ?: t.message ?: "unexpected error"}",
                    "Inspect stack trace via logcat or retry on a clean install."
                )
            }
            val elapsed = (SystemClock.elapsedRealtime() - t0).coerceAtLeast(0L)
            results += DiagCheckResult(id, category, title, status, elapsed, detail, remediation)
            onProgress(results.size, TOTAL_CHECKS, title)
        }

        // 1. OS / ABI / CPU
        runCheck("device_os_abi", DiagCategory.DEVICE, "OS Version, ABI & CPU") {
            val abis = Build.SUPPORTED_ABIS.joinToString(", ")
            val cores = runtime.availableProcessors()
            Triple(
                DiagStatus.PASS,
                "${Build.MANUFACTURER} ${Build.MODEL} · Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT}) · $cores cores · ABI [$abis]",
                null
            )
        }

        // 2. Display config (DisplayManager — API 24–37+ safe)
        runCheck("device_display", DiagCategory.DEVICE, "Display Density & Refresh Rate") {
            val dm = appCtx.getSystemService(DisplayManager::class.java)
            val display = dm?.getDisplay(Display.DEFAULT_DISPLAY)
            val metrics = appCtx.resources.displayMetrics
            val rotDeg = when (display?.rotation) {
                android.view.Surface.ROTATION_90 -> 90
                android.view.Surface.ROTATION_180 -> 180
                android.view.Surface.ROTATION_270 -> 270
                else -> 0
            }
            val hz = display?.refreshRate ?: 0f
            Triple(
                DiagStatus.PASS,
                "${metrics.widthPixels}x${metrics.heightPixels} @ ${metrics.densityDpi}dpi · ${"%.1f".format(Locale.US, hz)} Hz · rot ${rotDeg}°",
                null
            )
        }

        // 3. Battery & Thermal
        runCheck("device_battery_thermal", DiagCategory.DEVICE, "Battery & Thermal Headroom") {
            val intent = runCatching {
                appCtx.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
            }.getOrNull()
            val level = intent?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
            val scale = intent?.getIntExtra(BatteryManager.EXTRA_SCALE, -1) ?: -1
            val pct = if (level >= 0 && scale > 0) (level * 100) / scale else -1
            val tempC = (intent?.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, -1) ?: -1) / 10f
            val thermal = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                runCatching { appCtx.getSystemService(PowerManager::class.java)?.currentThermalStatus }.getOrNull()
            } else null
            val thermalLabel = when (thermal) {
                PowerManager.THERMAL_STATUS_NONE -> "NONE"
                PowerManager.THERMAL_STATUS_LIGHT -> "LIGHT"
                PowerManager.THERMAL_STATUS_MODERATE -> "MODERATE"
                PowerManager.THERMAL_STATUS_SEVERE -> "SEVERE"
                PowerManager.THERMAL_STATUS_CRITICAL -> "CRITICAL"
                PowerManager.THERMAL_STATUS_EMERGENCY -> "EMERGENCY"
                PowerManager.THERMAL_STATUS_SHUTDOWN -> "SHUTDOWN"
                else -> "N/A"
            }
            val status = when {
                thermal != null && thermal >= PowerManager.THERMAL_STATUS_SEVERE -> DiagStatus.FAIL
                thermal != null && thermal >= PowerManager.THERMAL_STATUS_MODERATE -> DiagStatus.WARN
                tempC >= 43f -> DiagStatus.WARN
                else -> DiagStatus.PASS
            }
            Triple(
                status,
                "Battery ${if (pct >= 0) "$pct%" else "N/A"} · ${if (tempC >= 0f) "${"%.1f".format(Locale.US, tempC)}°C" else "temp N/A"} · Thermal $thermalLabel",
                if (status != DiagStatus.PASS) "Let the device cool down before heavy WebView/WASM/video tests." else null
            )
        }

        // 4. RAM & JVM Heap Pressure
        runCheck("device_memory_heap", DiagCategory.STORAGE_MEM, "RAM & JVM Heap Pressure") {
            val am = appCtx.getSystemService(ActivityManager::class.java)
            val memInfo = ActivityManager.MemoryInfo()
            am?.getMemoryInfo(memInfo)
            val maxMb = runtime.maxMemory() / (1024 * 1024)
            val usedMb = (runtime.totalMemory() - runtime.freeMemory()) / (1024 * 1024)
            val pct = if (maxMb > 0) (usedMb * 100 / maxMb) else 0
            val availMb = memInfo.availMem / (1024 * 1024)
            val totalMb = memInfo.totalMem / (1024 * 1024)
            val status = when {
                memInfo.lowMemory || pct >= 92 -> DiagStatus.FAIL
                pct >= 80 || (totalMb > 0 && availMb < 350) -> DiagStatus.WARN
                else -> DiagStatus.PASS
            }
            Triple(
                status,
                "Heap $usedMb/$maxMb MB ($pct%) · System RAM $availMb/$totalMb MB free · lowMemory=${memInfo.lowMemory}",
                if (status != DiagStatus.PASS) "Close background apps or switch Visual Tier to Potato for low-RAM devices." else null
            )
        }

        // 5. Storage Headroom
        runCheck("storage_headroom", DiagCategory.STORAGE_MEM, "App Storage & Cache Headroom") {
            val freeBytes = GitHubRepoCloner.queryAvailableStorageBytes(appCtx, appCtx.filesDir)
            val freeMb = freeBytes / (1024L * 1024L)
            val cacheBytes = dirSizeBounded(appCtx.cacheDir, maxFiles = 500)
            val cacheMb = cacheBytes / (1024L * 1024L)
            val status = when {
                freeBytes < LOW_STORAGE_FAIL_BYTES -> DiagStatus.FAIL
                freeBytes < LOW_STORAGE_WARN_BYTES -> DiagStatus.WARN
                else -> DiagStatus.PASS
            }
            Triple(
                status,
                "Available $freeMb MB · App cache ~$cacheMb MB",
                if (status != DiagStatus.PASS) "Free storage before cloning repositories or exporting large bundles." else null
            )
        }

        // 6. Network & Validated Internet
        runCheck("network_validated", DiagCategory.NETWORK, "Connectivity & Validated Internet") {
            val cm = appCtx.getSystemService(ConnectivityManager::class.java)
            val active = cm?.activeNetwork
            val caps = active?.let { cm.getNetworkCapabilities(it) }
            val hasInternet = caps?.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) == true
            val hasValidated = caps?.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED) == true
            val isMetered = cm?.isActiveNetworkMetered == true
            val transport = when {
                caps == null -> "Offline"
                caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> "Wi-Fi"
                caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> "Cellular"
                caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) -> "Ethernet"
                else -> "Other"
            }
            val status = if (NetworkConnectivityPolicy.isValidatedInternet(hasInternet, hasValidated)) {
                DiagStatus.PASS
            } else {
                DiagStatus.WARN
            }
            Triple(
                status,
                "Transport: $transport · INTERNET=$hasInternet · VALIDATED=$hasValidated · metered=$isMetered",
                if (status == DiagStatus.WARN) "Offline/captive network — local Room, interpreters, and cached features remain active." else null
            )
        }

        // 7. Live Room Database Integrity (Strictly Read-Only!)
        runCheck("room_live_integrity", DiagCategory.DATABASE, "Live Room DB Integrity & Schema v3") {
            val db = ForgeDatabase.getInstance(appCtx)
            val sql = db.openHelper.readableDatabase
            val version = sql.version
            val integrity = sql.query("PRAGMA integrity_check").use { c ->
                if (c.moveToFirst()) c.getString(0) else "unknown"
            }
            val counts = listOf(
                "projects" to "cached_projects",
                "messages" to "cached_messages",
                "brain" to "cached_brain_items",
                "connectors" to "cached_connectors",
                "deploys" to "cached_deploy_records",
                "tombstones" to "pending_deletes"
            ).joinToString(", ") { (label, table) ->
                val cnt = sql.query("SELECT COUNT(*) FROM `$table`").use { c ->
                    if (c.moveToFirst()) c.getInt(0) else -1
                }
                "$label=$cnt"
            }
            val ok = integrity.equals("ok", ignoreCase = true) && version == 3
            Triple(
                if (ok) DiagStatus.PASS else DiagStatus.FAIL,
                "user_version=$version · integrity=$integrity · $counts",
                if (!ok) "Database version or integrity mismatch detected; back up JSON and inspect logcat." else null
            )
        }

        // 8. Isolated In-Memory Room CRUD + Reconciler Probe
        runCheck("room_temp_crud_probe", DiagCategory.DATABASE, "Room CRUD, CAS & Reconciler Probe") {
            val t0 = SystemClock.elapsedRealtime()
            val memDb = Room.inMemoryDatabaseBuilder(appCtx, ForgeDatabase::class.java)
                .allowMainThreadQueries()
                .build()
            try {
                val p = CachedProjectEntity(
                    id = "diag_p1",
                    userId = "diag_u1",
                    title = "Probe",
                    kind = "WEB_APP",
                    prompt = "p",
                    code = "<html/>",
                    language = "html",
                    aspectRatio = "",
                    resolution = "",
                    modelName = "m",
                    tagsCsv = "diag",
                    starred = false,
                    updatedAtMs = 100L,
                    synced = false
                )
                memDb.projectDao().upsert(p)
                val casMatched = memDb.projectDao().markSyncedIfMatches(p)
                val staleCas = memDb.projectDao().markSyncedIfMatches(p.copy(title = "Stale"))
                memDb.pendingDeleteDao().upsert(PendingDeleteEntity("diag_u1", "projects", "diag_del", 1L))
                val plan = SnapshotReconciler.computePlan(
                    incoming = listOf("diag_p1", "diag_del", "diag_new"),
                    idOf = { it },
                    tombstoneIds = setOf("diag_del"),
                    unsyncedLocalIds = emptySet(),
                    syncedLocalIds = setOf("diag_p1", "diag_gone")
                )
                val ok = casMatched && !staleCas &&
                    plan.toUpsert == listOf("diag_p1", "diag_new") &&
                    plan.toDeleteIds == listOf("diag_gone")
                benchmarks["Room in-mem CRUD"] = (SystemClock.elapsedRealtime() - t0).coerceAtLeast(0L)
                Triple(
                    if (ok) DiagStatus.PASS else DiagStatus.FAIL,
                    "CAS ok=$casMatched, staleBlocked=${!staleCas}, tombstoneProtected=${"diag_del" !in plan.toUpsert}",
                    if (!ok) "Room CAS or SnapshotReconciler invariant failed." else null
                )
            } finally {
                memDb.close()
            }
        }

        // 9. Chained SQLite v1 -> v2 -> v3 Migration + Null-Safety Probe
        runCheck("room_migration_v1_to_v3", DiagCategory.DATABASE, "Room v1→v2→v3 Migration Probe") {
            val t0 = SystemClock.elapsedRealtime()
            val dbName = "forge_diag_mig_${System.nanoTime()}.db"
            val dbFile = appCtx.getDatabasePath(dbName)
            dbFile.parentFile?.mkdirs()
            var migratedDb: ForgeDatabase? = null
            try {
                createLegacyV1Db(appCtx, dbName)
                migratedDb = Room.databaseBuilder(appCtx, ForgeDatabase::class.java, dbName)
                    .addMigrations(ForgeDatabase.MIGRATION_1_2, ForgeDatabase.MIGRATION_2_3)
                    .build()
                val sql = migratedDb.openHelper.readableDatabase
                val brainCount = sql.query("SELECT COUNT(*) FROM cached_brain_items").use { c ->
                    if (c.moveToFirst()) c.getInt(0) else -1
                }
                val ver = sql.version
                benchmarks["SQLite v1→v3"] = (SystemClock.elapsedRealtime() - t0).coerceAtLeast(0L)
                val ok = ver == 3 && brainCount == 1
                Triple(
                    if (ok) DiagStatus.PASS else DiagStatus.FAIL,
                    "Chained schema v1→v3 validated · user_version=$ver · nullRowFiltered=${brainCount == 1}",
                    if (!ok) "Migration v1→v3 did not preserve expected non-null rows." else null
                )
            } finally {
                runCatching { migratedDb?.close() }
                appCtx.deleteDatabase(dbName)
            }
        }

        // 10. Encrypted Vault Round-Trip (Transient Probe Slot — Never Touches User Keys!)
        runCheck("vault_keystore_roundtrip", DiagCategory.SECURITY_VAULT, "Keystore AES-256-GCM Round-Trip") {
            val t0 = SystemClock.elapsedRealtime()
            val probeId = "__diag_probe_${System.nanoTime()}"
            val sample = "diag-dummy-check-98765"
            try {
                val saved = keyStore.saveKey(probeId, sample)
                val loaded = keyStore.getKey(probeId)
                val hint = keyStore.getMaskedHint(probeId)
                val removed = keyStore.removeKey(probeId)
                val gone = keyStore.getKey(probeId) == null
                benchmarks["AES-GCM round-trip"] = (SystemClock.elapsedRealtime() - t0).coerceAtLeast(0L)
                val ok = saved && loaded == sample && hint.contains("••••") && removed && gone
                Triple(
                    if (ok) DiagStatus.PASS else DiagStatus.FAIL,
                    "save=$saved, decryptMatch=${loaded == sample}, masked=$hint, deleted=${removed && gone}",
                    if (!ok) "Check Android Keystore availability or backup-restored preferences." else null
                )
            } finally {
                runCatching { keyStore.removeKey(probeId) }
            }
        }

        // 11. Active Vault Health (Non-Destructive)
        runCheck("vault_active_health", DiagCategory.SECURITY_VAULT, "Vault Alias & Stored Keys Health") {
            val summary = keyStore.inspectVaultHealth()
            val status = when {
                summary.totalEntries > 0 && summary.unreadableEntries > 0 -> DiagStatus.WARN
                else -> DiagStatus.PASS
            }
            Triple(
                status,
                "alias=${summary.activeAlias.take(28)} · stored=${summary.totalEntries}, readable=${summary.readableEntries}, unreadable=${summary.unreadableEntries}",
                if (status == DiagStatus.WARN) "Open API Keys & Providers → Purge Orphaned after backup restore." else null
            )
        }

        // 12. SSRF Policy Matrix
        runCheck("ssrf_policy_matrix", DiagCategory.SSRF_DNS, "SSRF & URL Policy Matrix") {
            val mustAllow = listOf("https://api.groq.com/openai/v1", "http://127.0.0.1:11434/v1")
            val syntheticUserInfoUrl = "https://" + "probe" + ":" + "vector" + "@api.example.com/v1"
            val mustBlock = listOf(
                "http://api.groq.com/openai/v1",
                "http://192.168.1.50:11434/v1",
                "http://169.254.169.254/latest/meta-data",
                "https://metadata.google.internal/computeMetadata/v1",
                "https://[::ffff:127.0.0.1]/v1",
                "https://[fe80::1%25eth0]/v1",
                syntheticUserInfoUrl,
                "http://127.0.0.2:11434/v1"
            )
            val failedAllow = mustAllow.filter { EndpointPolicy.validate(it).isFailure }
            val failedBlock = mustBlock.filter { EndpointPolicy.validate(it).isSuccess }
            val ok = failedAllow.isEmpty() && failedBlock.isEmpty()
            Triple(
                if (ok) DiagStatus.PASS else DiagStatus.FAIL,
                "Allowed ${mustAllow.size - failedAllow.size}/${mustAllow.size} · Blocked ${mustBlock.size - failedBlock.size}/${mustBlock.size}",
                if (!ok) "SSRF policy mismatch: allowFail=$failedAllow blockFail=$failedBlock" else null
            )
        }

        // 13. Guarded DNS & Redirect Policy
        runCheck("dns_redirect_guard", DiagCategory.SSRF_DNS, "Guarded DNS & Redirect Guard") {
            val pub = InetAddress.getByAddress("example.com", byteArrayOf(93.toByte(), 184.toByte(), 216.toByte(), 34))
            val priv = InetAddress.getByAddress("example.com", byteArrayOf(10, 0, 0, 5))
            val badLoop = InetAddress.getByAddress("localhost", byteArrayOf(127, 0, 0, 2))
            val mixedBlocked = runCatching {
                EndpointPolicy.guardedDns(fakeDns(listOf(pub, priv))).lookup("example.com")
            }.exceptionOrNull() is UnknownHostException
            val strictLoopBlocked = runCatching {
                EndpointPolicy.guardedDns(fakeDns(listOf(badLoop))).lookup("localhost")
            }.exceptionOrNull() is UnknownHostException
            val redirLoopBlocked = EndpointPolicy.validateRedirectTarget(
                "https://api.example.com/v1".toHttpUrl(),
                "https://127.0.0.1:11434/v1".toHttpUrl(),
                publicOnly = true
            ).isFailure
            val slugNormalized = IntegrationsClient().normalizeGitHubSlug("https://www.github.com/owner/repo.git") == "owner/repo"
            val clonerOk = GitHubRepoCloner.createHttpClient().networkInterceptors.isNotEmpty()
            val ok = mixedBlocked && strictLoopBlocked && redirLoopBlocked && slugNormalized && clonerOk
            Triple(
                if (ok) DiagStatus.PASS else DiagStatus.FAIL,
                "mixedDnsBlocked=$mixedBlocked, 127.0.0.2Blocked=$strictLoopBlocked, redirectGuard=$redirLoopBlocked, clonerInterceptor=$clonerOk",
                if (!ok) "DNS rebinding or redirect interceptor guard failed." else null
            )
        }

        // 14. Bounded HTTP Body Reader
        runCheck("bounded_body_guard", DiagCategory.SSRF_DNS, "Bounded HTTP Body Guard") {
            val valid = EndpointPolicy.readBodyTextBounded("ok".toResponseBody(null), 16) == "ok"
            val hugeBlocked = runCatching {
                EndpointPolicy.readBodyTextBounded("x".repeat(64).toResponseBody(null), 16)
            }.exceptionOrNull() is IllegalStateException
            val ok = valid && hugeBlocked
            Triple(
                if (ok) DiagStatus.PASS else DiagStatus.FAIL,
                "validRead=$valid, oversizedRejected=$hugeBlocked",
                if (!ok) "HTTP response body size guard failed." else null
            )
        }

        // 15. Archive Zip-Slip & Bomb Guard
        runCheck("archive_zip_safety", DiagCategory.ARCHIVE_IO, "Archive Zip-Slip & Bomb Protection") {
            val dir = File(appCtx.cacheDir, "diag_zip_${System.nanoTime()}").apply { mkdirs() }
            try {
                val zipFile = File(dir, "probe.zip")
                val stage = File(dir, "stage").apply { mkdirs() }
                createProbeZip(
                    zipFile,
                    listOf(
                        "repo-main/README.md" to "ok".toByteArray(),
                        "repo-main/../evil.txt" to "blocked".toByteArray()
                    )
                )
                val (count, _) = GitHubRepoCloner.extractArchiveSafely(zipFile, stage)
                val escaped = File(dir, "evil.txt").exists()
                val nullZip = File(dir, "null.zip")
                createProbeZip(nullZip, listOf("repo-main/a\u0000.txt" to "bad".toByteArray()))
                val nullBlocked = runCatching {
                    GitHubRepoCloner.extractArchiveSafely(nullZip, File(dir, "stage_null").apply { mkdirs() })
                }.exceptionOrNull() is SecurityException
                val ok = count == 1 && !escaped && nullBlocked
                Triple(
                    if (ok) DiagStatus.PASS else DiagStatus.FAIL,
                    "extracted=$count, traversalBlocked=${!escaped}, nullByteBlocked=$nullBlocked",
                    if (!ok) "ZIP extraction safety check failed." else null
                )
            } finally {
                dir.deleteRecursively()
            }
        }

        // 16. Workspace JSON Bundle Round-Trip
        runCheck("workspace_bundle_io", DiagCategory.ARCHIVE_IO, "Workspace Backup JSON Round-Trip") {
            val proj = listOf(
                CachedProjectEntity(
                    id = "p1", userId = "u1", title = "T".repeat(160), kind = "WEB_APP",
                    prompt = "p", code = "<html/>", language = "html", aspectRatio = "",
                    resolution = "", modelName = "m", tagsCsv = "a,b", starred = false,
                    updatedAtMs = 1L, synced = true
                )
            )
            val brain = listOf(
                CachedBrainItemEntity(
                    id = "b1", userId = "u1", category = BrainCategory.KNOWLEDGE.name,
                    title = "KB", content = "Snippet", enabled = true, tagsCsv = "t1",
                    updatedAtMs = 1L, synced = true
                )
            )
            val json = WorkspaceBundleIo.exportWorkspaceJson(proj, brain, "instr", "potato", "mobileGame")
            val parsed = WorkspaceBundleIo.parseImportedJson(json).getOrNull()
            val emptyBlocked = WorkspaceBundleIo.parseImportedJson("   ").isFailure
            val ok = parsed != null && parsed.projects.first().first.length == 120 && emptyBlocked
            Triple(
                if (ok) DiagStatus.PASS else DiagStatus.FAIL,
                "roundTrip=${parsed != null}, titleCapped=${parsed?.projects?.first()?.first?.length == 120}, emptyRejected=$emptyBlocked",
                if (!ok) "Backup JSON export/import validation failed." else null
            )
        }

        // 17. WAT Assembler & WASM Binary Validator
        runCheck("compiler_wat_wasm", DiagCategory.COMPILER_CODEC, "WAT Assembler & WASM v1 Validator") {
            val t0 = SystemClock.elapsedRealtime()
            val wat = """
                (module
                  (func (export "add") (param i32 i32) (result i32) local.get 0 local.get 1 i32.add)
                  (func (export "add2") (param i32 i32) (result i32) local.get 0 local.get 1 i32.add)
                )
            """.trimIndent()
            val wasm = WatAssembler.assemble(wat).getOrThrow()
            val valid = JsWasmSandboxRunner.validateWasmBinary(wasm).isSuccess
            val badMagicBlocked = JsWasmSandboxRunner.validateWasmBinary(byteArrayOf(1, 2, 3, 4)).isFailure
            val tooLargeBlocked = JsWasmSandboxRunner.validateWasmBinary(ByteArray(1_048_577)).isFailure
            benchmarks["WAT compile"] = (SystemClock.elapsedRealtime() - t0).coerceAtLeast(0L)
            val ok = valid && badMagicBlocked && tooLargeBlocked
            Triple(
                if (ok) DiagStatus.PASS else DiagStatus.FAIL,
                "wasmBytes=${wasm.size}, valid=$valid, badMagicBlocked=$badMagicBlocked, >1MBBlocked=$tooLargeBlocked",
                if (!ok) "WAT compiler or WASM validator failed." else null
            )
        }

        // 18. On-Device Python & Lua Interpreters
        runCheck("interpreter_python_lua", DiagCategory.COMPILER_CODEC, "Python-Lite & Lua Interpreters") {
            val pyOk = LocalPythonInterpreter.execute("print(2 + 3)")
            val pyDivZero = LocalPythonInterpreter.execute("x = 1 / 0")
            val luaConcat = LocalLuaInterpreter.execute("print(1..2)")
            val ok = pyOk.exitCode == 0 && pyOk.stdout.trim() == "5" &&
                pyDivZero.exitCode != 0 &&
                luaConcat.exitCode == 0 && luaConcat.stdout.trim() == "12"
            Triple(
                if (ok) DiagStatus.PASS else DiagStatus.FAIL,
                "pyPrint='${pyOk.stdout.trim()}', pyZeroDivBlocked=${pyDivZero.exitCode != 0}, luaConcat='${luaConcat.stdout.trim()}'",
                if (!ok) "Local interpreter regression detected." else null
            )
        }

        // 19. Audio Codec PCM & WAV Header (Silent — No Speaker Playback)
        runCheck("audio_codec_wav", DiagCategory.COMPILER_CODEC, "Audio PCM Synth & WAV Header") {
            val t0 = SystemClock.elapsedRealtime()
            val notes = AudioEngine.filterFiniteNotes(listOf(440.0, Double.NaN, Double.POSITIVE_INFINITY, 523.25))
            val pcm = AudioEngine.synthesizePcmBytes(notes, bpm = 120)
            val header = AudioEngine.buildWavHeader(pcm.size)
            val riffOk = header.size == 44 && String(header, 0, 4, Charsets.US_ASCII) == "RIFF" &&
                String(header, 8, 4, Charsets.US_ASCII) == "WAVE"
            benchmarks["Audio PCM synth"] = (SystemClock.elapsedRealtime() - t0).coerceAtLeast(0L)
            val ok = notes.size == 2 && pcm.isNotEmpty() && riffOk
            Triple(
                if (ok) DiagStatus.PASS else DiagStatus.FAIL,
                "finiteNotes=${notes.size}/4, pcmBytes=${pcm.size}, wavHeader=${header.size}B",
                if (!ok) "Audio PCM synthesis or WAV header check failed." else null
            )
        }

        // 20. Firestore Model Update Allowlist Parity & Cloud State
        runCheck("firestore_rules_parity", DiagCategory.FIREBASE_SYNC, "Firestore Immutable Fields & Sync State") {
            val maps = mapOf(
                "projects" to ForgeProject(title = "T", kind = "CODE").toUpdateMap(),
                "messages" to ChatMessage(text = "hi").toUpdateMap(),
                "brainItems" to BrainItem(title = "B", content = "C").toUpdateMap(),
                "connectors" to ConnectorItem(kind = "PLUGIN", name = "N").toUpdateMap(),
                "deployRecords" to DeployRecord(projectTitle = "P").toUpdateMap()
            )
            val leakedImmutable = maps.filterValues { m -> m.containsKey("userId") || m.containsKey("createdAt") }.keys
            val connectorKindLocked = maps["connectors"]?.containsKey("kind") == false
            val fbInit = runCatching { FirebaseApp.getApps(appCtx).isNotEmpty() }.getOrDefault(false)
            val namedDbSet = runCatching { appCtx.getString(R.string.firestore_database_id).isNotBlank() }.getOrDefault(false)
            val ok = leakedImmutable.isEmpty() && connectorKindLocked && fbInit && namedDbSet
            Triple(
                if (ok) DiagStatus.PASS else DiagStatus.FAIL,
                "modelsClean=${leakedImmutable.isEmpty()}, kindLocked=$connectorKindLocked, firebaseInit=$fbInit, namedDb=$namedDbSet, cloudAuth=$isCloudAuthorized, pending=$pendingSyncCount",
                if (!ok) "Firestore immutable-field guard or Firebase init check failed." else null
            )
        }

        // 21. WebView Sandbox Package Check
        runCheck("webview_sandbox_health", DiagCategory.WEBVIEW_UI, "WebView Engine & Sandbox Check") {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val pkg = queryWebViewPackageNameAndVersion()
                if (pkg != null) {
                    Triple(DiagStatus.PASS, pkg, null)
                } else {
                    Triple(DiagStatus.WARN, "WebView package unavailable in this runtime", "HTML/JS/WASM preview requires Android System WebView.")
                }
            } else {
                Triple(DiagStatus.SKIP, "Package probe requires API 26+ (current API ${Build.VERSION.SDK_INT})", null)
            }
        }

        // 22. Micro-Benchmark & Heap Delta Summary
        runCheck("micro_benchmark", DiagCategory.BENCHMARK, "Latency & Heap Delta Summary") {
            val heapAfterKb = (runtime.totalMemory() - runtime.freeMemory()) / 1024L
            val deltaKb = heapAfterKb - heapBeforeKb
            val benchStr = benchmarks.entries.joinToString(" · ") { "${it.key}=${it.value}ms" }
            val status = if (deltaKb > 24 * 1024) DiagStatus.WARN else DiagStatus.PASS
            Triple(
                status,
                "$benchStr · heapΔ=${if (deltaKb >= 0) "+" else ""}${deltaKb} KB (workspace=$userId)",
                if (status == DiagStatus.WARN) "Large heap jump detected during diagnostics; monitor GC on low-RAM phones." else null
            )
        }

        val totalMs = (SystemClock.elapsedRealtime() - suiteStart).coerceAtLeast(0L)
        val pkgInfo = runCatching { appCtx.packageManager.getPackageInfo(appCtx.packageName, 0) }.getOrNull()
        val versionName = pkgInfo?.versionName ?: "unknown"
        DiagReport(
            generatedAtMs = System.currentTimeMillis(),
            totalDurationMs = totalMs,
            deviceSummary = "${Build.MANUFACTURER} ${Build.MODEL} (Android ${Build.VERSION.RELEASE}, API ${Build.VERSION.SDK_INT})",
            appSummary = "${appCtx.packageName} v$versionName",
            checks = results
        )
    }

    // Guarded by API 26+ check; avoids adding androidx.webkit purely for diagnostics
    @SuppressLint("WebViewApiAvailability")
    private fun queryWebViewPackageNameAndVersion(): String? =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            runCatching {
                WebView.getCurrentWebViewPackage()?.let { "${it.packageName} v${it.versionName}" }
            }.getOrNull()
        } else null

    private fun fakeDns(addrs: List<InetAddress>): Dns = object : Dns {
        override fun lookup(hostname: String): List<InetAddress> = addrs
    }

    private fun dirSizeBounded(dir: File, maxFiles: Int): Long {
        var total = 0L
        var seen = 0
        dir.walkTopDown().forEach { f ->
            if (seen >= maxFiles) return@forEach
            if (f.isFile) {
                total += f.length()
                seen++
            }
        }
        return total
    }

    private fun createProbeZip(dest: File, entries: List<Pair<String, ByteArray>>) {
        ZipOutputStream(FileOutputStream(dest)).use { zos ->
            entries.forEach { (name, bytes) ->
                zos.putNextEntry(ZipEntry(name))
                zos.write(bytes)
                zos.closeEntry()
            }
        }
    }

    private fun createLegacyV1Db(context: Context, dbName: String) {
        val cb = object : SupportSQLiteOpenHelper.Callback(1) {
            override fun onCreate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `cached_projects` (
                        `id` TEXT PRIMARY KEY, `userId` TEXT, `title` TEXT, `kind` TEXT,
                        `prompt` TEXT, `code` TEXT, `language` TEXT, `aspectRatio` TEXT,
                        `resolution` TEXT, `modelName` TEXT, `tagsCsv` TEXT, `starred` INTEGER,
                        `updatedAtMs` INTEGER, `synced` INTEGER
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `cached_messages` (
                        `id` TEXT PRIMARY KEY, `userId` TEXT, `sessionId` TEXT, `role` TEXT,
                        `text` TEXT, `modelName` TEXT, `attachmentLabel` TEXT, `createdAtMs` INTEGER, `synced` INTEGER
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `cached_brain_items` (
                        `id` TEXT PRIMARY KEY, `userId` TEXT, `category` TEXT, `title` TEXT,
                        `content` TEXT, `enabled` INTEGER, `tagsCsv` TEXT, `updatedAtMs` INTEGER, `synced` INTEGER
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `cached_connectors` (
                        `id` TEXT PRIMARY KEY, `userId` TEXT, `kind` TEXT, `name` TEXT,
                        `endpointOrRepo` TEXT, `modelId` TEXT, `description` TEXT, `enabled` INTEGER,
                        `hasKey` INTEGER, `updatedAtMs` INTEGER, `synced` INTEGER
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `cached_deploy_records` (
                        `id` TEXT PRIMARY KEY, `userId` TEXT, `projectTitle` TEXT, `target` TEXT,
                        `configText` TEXT, `status` TEXT, `updatedAtMs` INTEGER, `synced` INTEGER
                    )
                    """.trimIndent()
                )
                db.execSQL("INSERT INTO cached_brain_items VALUES ('b_ok', 'u1', 'KNOWLEDGE', 'Valid', 'Body', 1, '', 10, 1)")
                db.execSQL("INSERT INTO cached_brain_items VALUES (NULL, 'u1', NULL, NULL, NULL, NULL, NULL, NULL, NULL)")
            }

            override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
        }
        val cfg = SupportSQLiteOpenHelper.Configuration.builder(context)
            .name(dbName)
            .callback(cb)
            .build()
        FrameworkSQLiteOpenHelperFactory().create(cfg).use { helper ->
            helper.writableDatabase.version = 1
        }
    }
}
