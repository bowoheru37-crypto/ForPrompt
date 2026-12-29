package com.example.data.github

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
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
}
