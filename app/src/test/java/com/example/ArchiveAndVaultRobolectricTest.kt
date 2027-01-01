package com.example

import android.content.Context
import android.content.ContextWrapper
import android.content.SharedPreferences
import androidx.test.core.app.ApplicationProvider
import com.example.core.SecureKeyStore
import com.example.data.BrainCategory
import com.example.data.CachedBrainItemEntity
import com.example.data.CachedProjectEntity
import com.example.data.github.GitHubRepoCloner
import com.example.data.io.WorkspaceBundleIo
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ArchiveAndVaultRobolectricTest {

    private class InMemoryVaultKeyProvider(
        var failCreateForAlias: String? = null
    ) : SecureKeyStore.VaultKeyProvider {
        val keys = mutableMapOf<String, SecretKey>()
        val deletedAliases = mutableListOf<String>()

        override fun getOrCreateKey(alias: String): SecretKey {
            if (alias == failCreateForAlias) throw IllegalStateException("Keystore unavailable")
            return keys.getOrPut(alias) {
                KeyGenerator.getInstance("AES").apply { init(256) }.generateKey()
            }
        }

        override fun getExistingKey(alias: String): SecretKey? = keys[alias]

        override fun deleteKey(alias: String) {
            deletedAliases += alias
            keys.remove(alias)
        }
    }

    private fun createZip(dest: File, entries: List<Pair<String, ByteArray>>) {
        ZipOutputStream(FileOutputStream(dest)).use { zos ->
            entries.forEach { (name, data) ->
                zos.putNextEntry(ZipEntry(name))
                zos.write(data)
                zos.closeEntry()
            }
        }
    }

    private fun tempDir(prefix: String): File =
        File(ApplicationProvider.getApplicationContext<Context>().cacheDir, "${prefix}_${System.nanoTime()}").apply {
            mkdirs()
        }

    @Test
    fun archiveExtraction_stripsTopFolderAndBlocksTraversalNullByteAndDrivePrefix() = runTest {
        val dir = tempDir("zip_safety")
        try {
            val goodZip = File(dir, "good.zip")
            val stageGood = File(dir, "stage_good").apply { mkdirs() }
            createZip(
                goodZip,
                listOf(
                    "repo-main/README.md" to "hello".toByteArray(),
                    "repo-main/src/index.js" to "console.log(1)".toByteArray(),
                    "repo-main/../skipped.txt" to "nope".toByteArray()
                )
            )
            val (count, bytes) = GitHubRepoCloner.extractArchiveSafely(goodZip, stageGood)
            assertEquals(2, count)
            assertTrue(bytes > 0)
            assertTrue(File(stageGood, "README.md").exists())
            assertTrue(File(stageGood, "src/index.js").exists())
            assertFalse(File(dir, "skipped.txt").exists())

            val absZip = File(dir, "abs.zip")
            createZip(absZip, listOf("/etc/passwd" to "root".toByteArray()))
            val absRes = runCatching { GitHubRepoCloner.extractArchiveSafely(absZip, File(dir, "stage_abs").apply { mkdirs() }) }
            assertTrue("Absolute path must be blocked", absRes.exceptionOrNull() is SecurityException)

            val driveZip = File(dir, "drive.zip")
            createZip(driveZip, listOf("C:\\Windows\\system.ini" to "bad".toByteArray()))
            val driveRes = runCatching { GitHubRepoCloner.extractArchiveSafely(driveZip, File(dir, "stage_drive").apply { mkdirs() }) }
            assertTrue("Drive-letter path must be blocked", driveRes.exceptionOrNull() is SecurityException)

            val nullZip = File(dir, "null.zip")
            createZip(nullZip, listOf("repo-main/ok\u0000.txt" to "bad".toByteArray()))
            val nullRes = runCatching { GitHubRepoCloner.extractArchiveSafely(nullZip, File(dir, "stage_null").apply { mkdirs() }) }
            assertTrue("Null byte entry must be blocked", nullRes.exceptionOrNull() is SecurityException)
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test
    fun archiveExtraction_blocksZipBombRatioEntryCapAndByteCap() = runTest {
        val dir = tempDir("zip_bomb")
        try {
            val bombZip = File(dir, "bomb.zip")
            val zeros = ByteArray(2 * 1024 * 1024) // highly compressible 2 MB
            createZip(bombZip, listOf("repo-main/bomb.bin" to zeros))

            val ratioRes = runCatching {
                GitHubRepoCloner.extractArchiveSafely(
                    archiveFile = bombZip,
                    stagingDir = File(dir, "stage_ratio").apply { mkdirs() },
                    maxCompressionRatio = 50L
                )
            }
            assertTrue("Expected ZIP-bomb SecurityException, got $ratioRes", ratioRes.exceptionOrNull() is SecurityException)

            val sizeRes = runCatching {
                GitHubRepoCloner.extractArchiveSafely(
                    archiveFile = bombZip,
                    stagingDir = File(dir, "stage_size").apply { mkdirs() },
                    maxExtractedBytes = 512L * 1024L
                )
            }
            assertTrue("Expected size-cap IllegalStateException, got $sizeRes", sizeRes.exceptionOrNull() is IllegalStateException)

            val manyZip = File(dir, "many.zip")
            createZip(manyZip, (1..10).map { "repo-main/f$it.txt" to "a".toByteArray() })
            val entriesRes = runCatching {
                GitHubRepoCloner.extractArchiveSafely(
                    archiveFile = manyZip,
                    stagingDir = File(dir, "stage_many").apply { mkdirs() },
                    maxZipEntries = 5
                )
            }
            assertTrue("Expected entry-cap SecurityException, got $entriesRes", entriesRes.exceptionOrNull() is SecurityException)
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test
    fun swapWithRollback_preservesExistingCloneAndMapsDiskFullMessage() {
        val dir = tempDir("swap_test")
        try {
            val target = File(dir, "repo").apply { mkdirs() }
            File(target, "keep.txt").writeText("v1")
            val missingStaging = File(dir, "does_not_exist")
            val backup = File(dir, "repo.bak")

            val failedSwap = runCatching {
                GitHubRepoCloner.swapWithRollback(target, missingStaging, backup)
            }
            assertTrue(failedSwap.isFailure)
            assertTrue("Original clone must be rolled back", File(target, "keep.txt").exists())
            assertEquals("v1", File(target, "keep.txt").readText())

            val msg = GitHubRepoCloner.friendlyStorageError(IOException("write failed: ENOSPC (No space left on device)"))
            assertTrue(msg.contains("Not enough storage space"))
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test
    fun workspaceBundleIo_capsFieldsRejectsEmptyAndSupportsConcurrentRoundTrip() = runTest {
        val projects = listOf(
            CachedProjectEntity(
                id = "p1",
                userId = "u1",
                title = "T".repeat(200),
                kind = "WEB_APP",
                prompt = "p",
                code = "<html/>",
                language = "html",
                aspectRatio = "",
                resolution = "",
                modelName = "m",
                tagsCsv = "",
                starred = false,
                updatedAtMs = 1L,
                synced = true
            )
        )
        val brain = listOf(
            CachedBrainItemEntity(
                id = "b1",
                userId = "u1",
                category = "SKILL",
                title = "Skill",
                content = "C".repeat(100),
                enabled = true,
                tagsCsv = (1..15).joinToString(",") { "tag$it" },
                updatedAtMs = 1L,
                synced = true
            )
        )
        val exported = WorkspaceBundleIo.exportWorkspaceJson(projects, brain, "I".repeat(5000), "potato", "mobileGame")
        val results = (1..8).map {
            async { WorkspaceBundleIo.parseImportedJson(exported) }
        }.awaitAll()
        results.forEach { res ->
            val bundle = res.getOrThrow()
            assertEquals(1, bundle.projects.size)
            assertEquals(120, bundle.projects.first().first.length)
            assertEquals(4000, bundle.customInstruction?.length)
            assertEquals(10, bundle.brainItems.first().third.second.size)
            assertEquals(BrainCategory.SKILL, bundle.brainItems.first().first)
        }
        assertTrue(WorkspaceBundleIo.parseImportedJson("   ").isFailure)
        assertTrue(WorkspaceBundleIo.parseImportedJson("{" + "x".repeat(WorkspaceBundleIo.MAX_BACKUP_JSON_CHARS)).isFailure)
    }

    @Test
    fun vault_supportsRestoreRecoveryKeyRotationRollbackAndCommitFailure() {
        val base = ApplicationProvider.getApplicationContext<Context>()
        val prefName = "forge_key_vault"
        base.getSharedPreferences(prefName, Context.MODE_PRIVATE).edit().clear().commit()

        val provider = InMemoryVaultKeyProvider()
        val vault = SecureKeyStore(base, provider)

        assertTrue(vault.saveKey("openai", "sk-test-123456789"))
        assertEquals("sk-test-123456789", vault.getKey("openai"))
        assertEquals("sk-t••••789", vault.getMaskedHint("openai"))

        // Simulate restore/Keystore loss: old key vanishes, fresh key cannot decrypt old ciphertext
        val initialAlias = vault.activeKeyAlias()
        provider.keys.remove(initialAlias)
        val restoredVault = SecureKeyStore(base, provider)
        assertNull("Restored entry encrypted under lost key must return null safely", restoredVault.getKey("openai"))
        assertEquals(1, restoredVault.purgeUnreadableEntries())
        assertTrue(restoredVault.saveKey("groq", "gsk-fresh-key-999"))

        // Successful key rotation re-encrypts readable entries and deletes old alias
        assertTrue(restoredVault.rotateKey("forge_studio_vault_key_v2"))
        assertEquals("forge_studio_vault_key_v2", restoredVault.activeKeyAlias())
        assertEquals("gsk-fresh-key-999", restoredVault.getKey("groq"))
        assertTrue(provider.deletedAliases.contains(initialAlias))

        // Failed rotation preserves previous active alias and secrets
        provider.failCreateForAlias = "forge_studio_vault_key_v3"
        assertFalse(restoredVault.rotateKey("forge_studio_vault_key_v3"))
        assertEquals("forge_studio_vault_key_v2", restoredVault.activeKeyAlias())
        assertEquals("gsk-fresh-key-999", restoredVault.getKey("groq"))

        // Deletion succeeds synchronously
        assertTrue(restoredVault.removeKey("groq"))
        assertNull(restoredVault.getKey("groq"))

        // Verify write/delete failure is reported honestly when SharedPreferences.commit() fails
        val failingPrefs = object : SharedPreferences by base.getSharedPreferences(prefName, Context.MODE_PRIVATE) {
            override fun edit(): SharedPreferences.Editor {
                val delegate = base.getSharedPreferences(prefName, Context.MODE_PRIVATE).edit()
                return object : SharedPreferences.Editor by delegate {
                    override fun putString(key: String?, value: String?): SharedPreferences.Editor {
                        delegate.putString(key, value)
                        return this
                    }
                    override fun remove(key: String?): SharedPreferences.Editor {
                        delegate.remove(key)
                        return this
                    }
                    override fun commit(): Boolean = false
                }
            }
        }
        val failingContext = object : ContextWrapper(base) {
            override fun getSharedPreferences(name: String?, mode: Int): SharedPreferences = failingPrefs
        }
        val failingVault = SecureKeyStore(failingContext, provider)
        assertFalse(failingVault.saveKey("x", "secret"))
        assertFalse(failingVault.removeKey("x"))
        assertNotNull(failingVault.activeKeyAlias())
    }

    @Test
    fun vault_preservesSecretsOnTransientKeystoreOutageDuringPurgeAndRotation() {
        val base = ApplicationProvider.getApplicationContext<Context>()
        val prefName = "forge_key_vault"
        base.getSharedPreferences(prefName, Context.MODE_PRIVATE).edit().clear().commit()

        val provider = InMemoryVaultKeyProvider()
        val vault = SecureKeyStore(base, provider)
        assertTrue(vault.saveKey("anthropic", "sk-ant-keep-me-123"))
        val savedAlias = vault.activeKeyAlias()
        val savedKey = provider.keys.getValue(savedAlias)

        // Simulate transient Keystore outage: key temporarily missing/throwing on fresh instance
        provider.keys.remove(savedAlias)
        provider.failCreateForAlias = savedAlias
        val outageVault = SecureKeyStore(base, provider)

        assertEquals(0, outageVault.purgeUnreadableEntries())
        assertFalse(outageVault.rotateKey("forge_studio_vault_key_v9"))
        assertEquals(savedAlias, outageVault.activeKeyAlias())

        // Keystore recovers: original secret is intact and readable
        provider.failCreateForAlias = null
        provider.keys[savedAlias] = savedKey
        assertEquals("sk-ant-keep-me-123", outageVault.getKey("anthropic"))
    }
}
