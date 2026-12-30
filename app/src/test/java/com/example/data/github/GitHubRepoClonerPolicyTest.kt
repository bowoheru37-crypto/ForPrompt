package com.example.data.github

import java.net.InetAddress
import okhttp3.Dns
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Assert.assertSame
import com.example.core.getOrElsePreservingCancellation
import kotlinx.coroutines.CancellationException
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
