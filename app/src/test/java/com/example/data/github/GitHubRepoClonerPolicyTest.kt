package com.example.data.github

import java.io.File
import java.net.InetAddress
import java.nio.file.Files
import okhttp3.Dns
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Assert.assertSame
import com.example.core.getOrElsePreservingCancellation
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.runBlocking
import org.junit.Test

class GitHubRepoClonerPolicyTest {

    @Test
    fun acceptsNormalGitBranchNames() {
        listOf("main", "develop", "feature/mobile-preview", "release/v1.2.3").forEach {
            assertTrue(it, isSafeGitBranchName(it))
        }
    }

    @Test
    fun rejectsTraversalAndUrlInjectionBranchNames() {
        listOf(
            "", "../main", "feature/../../private", "/main", "main/", "feature//branch",
            "main?download=1", "main#fragment", "branch with spaces", ".hidden", "main.lock"
        ).forEach {
            assertFalse(it, isSafeGitBranchName(it))
        }
    }

    @Test
    fun validatesFullArchivePathBeforeRemovingGitHubWrapper() {
        assertEquals("README.md", normalizeGitHubArchiveEntryPath("repo-main/README.md"))
        assertEquals("src/main.kt", normalizeGitHubArchiveEntryPath("repo-main\\src\\main.kt"))
        assertEquals(null, normalizeGitHubArchiveEntryPath("repo-main/"))

        listOf(
            "/etc/passwd",
            "//server/share/file",
            "C:/Windows/system.ini",
            "../escape.txt",
            "repo-main/../escape.txt",
            "repo-main/./hidden.txt",
            "repo-main//empty-segment.txt",
            "repo-main/bad\u0000name.txt"
        ).forEach { unsafe ->
            assertThrows("Expected unsafe path to be blocked: $unsafe", SecurityException::class.java) {
                normalizeGitHubArchiveEntryPath(unsafe)
            }
        }
    }

    @Test
    fun archiveCompressionRatioUsesExactBoundaryAndAvoidsIntegerTruncation() {
        assertFalse(archiveEntryExceedsCompressionRatio(50L, 1L, 50L))
        assertTrue(archiveEntryExceedsCompressionRatio(51L, 1L, 50L))
        assertTrue(archiveEntryExceedsCompressionRatio(101L, 2L, 50L))
        assertFalse(archiveEntryExceedsCompressionRatio(0L, 1L, 50L))
        assertFalse(archiveEntryExceedsCompressionRatio(100L, 0L, 50L))
        assertThrows(IllegalArgumentException::class.java) {
            archiveEntryExceedsCompressionRatio(100L, 1L, 0L)
        }
    }

    @Test
    fun acceptsArchiveWithinEntryAndPathComplexityBudgets() {
        assertTrue(isWithinArchiveExtractionBudget(1, 1))
        assertTrue(
            isWithinArchiveExtractionBudget(
                MAX_ARCHIVE_ENTRY_COUNT,
                MAX_ARCHIVE_PATH_SEGMENTS
            )
        )
    }

    @Test
    fun rejectsArchivesOverEntryOrPathComplexityBudgets() {
        assertFalse(isWithinArchiveExtractionBudget(MAX_ARCHIVE_ENTRY_COUNT + 1, 1))
        assertFalse(isWithinArchiveExtractionBudget(1, MAX_ARCHIVE_PATH_SEGMENTS + 1))
        assertFalse(isWithinArchiveExtractionBudget(-1, 1))
        assertFalse(isWithinArchiveExtractionBudget(1, -1))
    }



    @Test
    fun restoresPreviousCloneOnlyIntoVacantTarget() {
        val root = Files.createTempDirectory("clone-restore-test").toFile()
        try {
            val backup = File(root, "backup").apply {
                mkdirs()
                File(this, "sentinel.txt").writeText("previous clone")
            }
            val target = File(root, "active")

            assertTrue(restoreCloneBackup(backup, target))
            assertFalse(backup.exists())
            assertEquals("previous clone", File(target, "sentinel.txt").readText())

            val blockedBackup = File(root, "blocked-backup").apply {
                mkdirs()
                File(this, "sentinel.txt").writeText("must remain")
            }
            val existingTarget = File(root, "existing").apply { mkdirs() }

            assertFalse(restoreCloneBackup(blockedBackup, existingTarget))
            assertEquals("must remain", File(blockedBackup, "sentinel.txt").readText())
        } finally {
            root.deleteRecursively()
        }
    }


    @Test
    fun fileReadResultWrapperRethrowsCoroutineCancellation() {
        val cancellation = CancellationException("file read cancelled")
        val thrown = assertThrows(CancellationException::class.java) {
            runBlocking {
                runCatchingNonCancellation<Int> { throw cancellation }
            }
        }
        assertSame(cancellation, thrown)
    }

    @Test
    fun cloneRetryFallbackPreservesCoroutineCancellation() {
        val cancellation = CancellationException("clone cancelled")

        val thrown = assertThrows(CancellationException::class.java) {
            Result.failure<Boolean>(cancellation)
                .getOrElsePreservingCancellation { false }
        }

        assertSame(cancellation, thrown)
    }

    @Test
    fun cloneClientBlocksTlsDowngradeAndRejectsPrivateDnsAnswers() {
        val client = createGitHubCloneClient(systemDns = object : Dns {
            override fun lookup(hostname: String): List<InetAddress> =
                listOf(InetAddress.getByName("10.0.0.8"))
        })

        assertTrue(client.followRedirects)
        assertFalse(client.followSslRedirects)
        assertThrows(IllegalArgumentException::class.java) {
            client.dns.lookup("codeload.github.com")
        }
    }

}
