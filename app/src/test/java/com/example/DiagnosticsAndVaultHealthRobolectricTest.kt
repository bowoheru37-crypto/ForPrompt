package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.core.SecureKeyStore
import com.example.core.diagnostics.DiagStatus
import com.example.core.diagnostics.OnDeviceDiagnosticEngine
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class DiagnosticsAndVaultHealthRobolectricTest {

    private class MemoryKeyProvider : SecureKeyStore.VaultKeyProvider {
        val keys = mutableMapOf<String, SecretKey>()

        override fun getOrCreateKey(alias: String): SecretKey = keys.getOrPut(alias) {
            KeyGenerator.getInstance("AES").apply { init(256) }.generateKey()
        }

        override fun getExistingKey(alias: String): SecretKey? = keys[alias]

        override fun deleteKey(alias: String) {
            keys.remove(alias)
        }
    }

    @Test
    fun inspectVaultHealth_reportsReadableUnreadableAndMissingKeyNonDestructively() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val prefs = context.getSharedPreferences("forge_key_vault", Context.MODE_PRIVATE)
        prefs.edit().clear().commit()

        val provider = MemoryKeyProvider()
        val vault = SecureKeyStore(context, provider)
        val emptySummary = vault.inspectVaultHealth()
        assertEquals(0, emptySummary.totalEntries)
        assertEquals(0, emptySummary.readableEntries)

        assertTrue(vault.saveKey("groq", "gsk-secret-value-12345"))
        val healthy = vault.inspectVaultHealth()
        assertEquals(1, healthy.totalEntries)
        assertEquals(1, healthy.readableEntries)
        assertEquals(0, healthy.unreadableEntries)
        assertTrue(healthy.keyAvailable)

        // Corrupt one entry directly and confirm inspectVaultHealth detects without deleting
        prefs.edit().putString("k_broken", "not-valid-base64-ciphertext").commit()
        val mixed = vault.inspectVaultHealth()
        assertEquals(2, mixed.totalEntries)
        assertEquals(1, mixed.readableEntries)
        assertEquals(1, mixed.unreadableEntries)
        assertEquals("gsk-secret-value-12345", vault.getKey("groq"))

        // Remove key from provider and confirm inspectVaultHealth flags missing key safely
        provider.keys.remove(vault.activeKeyAlias())
        val missingKey = vault.inspectVaultHealth()
        assertFalse(missingKey.keyAvailable)
        assertEquals(2, missingKey.totalEntries)
        assertEquals(2, missingKey.unreadableEntries)
    }

    @Test
    fun onDeviceDiagnosticEngine_runsAll22ChecksNonDestructivelyAndExportsSafeReport() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        context.getSharedPreferences("forge_key_vault", Context.MODE_PRIVATE).edit().clear().commit()
        val provider = MemoryKeyProvider()
        val vault = SecureKeyStore(context, provider)
        assertTrue(vault.saveKey("user_provider", "sk-never-leak-this-secret-999"))

        val progressCalls = mutableListOf<Pair<Int, Int>>()
        val report = OnDeviceDiagnosticEngine.runAll(
            context = context,
            keyStore = vault,
            userId = "local_guest",
            isCloudAuthorized = false,
            pendingSyncCount = 0,
            onProgress = { completed, total, _ -> progressCalls += completed to total }
        )

        assertEquals(22, report.checks.size)
        assertEquals(22, progressCalls.size)
        assertEquals(22 to 22, progressCalls.last())

        // All core logic checks must PASS (FirebaseApp init may fail in plain Robolectric without Application setup,
        // and WebView package may warn/skip in Robolectric — check every self-contained subsystem strictly!)
        val strictPassIds = listOf(
            "device_os_abi",
            "room_live_integrity",
            "room_temp_crud_probe",
            "room_migration_v1_to_v3",
            "vault_keystore_roundtrip",
            "vault_active_health",
            "ssrf_policy_matrix",
            "dns_redirect_guard",
            "bounded_body_guard",
            "archive_zip_safety",
            "workspace_bundle_io",
            "compiler_wat_wasm",
            "interpreter_python_lua",
            "audio_codec_wav"
        )
        strictPassIds.forEach { id ->
            val check = report.checks.first { it.id == id }
            assertEquals("Expected $id to PASS but got ${check.status}: ${check.detail}", DiagStatus.PASS, check.status)
        }

        // User secret must remain untouched AND never appear in report markdown
        assertEquals("sk-never-leak-this-secret-999", vault.getKey("user_provider"))
        val md = report.toMarkdownReport()
        assertTrue(md.contains("# Forge Studio On-Device Diagnostics Report"))
        assertFalse("Raw API key must NEVER appear in diagnostic report", md.contains("sk-never-leak-this-secret-999"))
    }
}
