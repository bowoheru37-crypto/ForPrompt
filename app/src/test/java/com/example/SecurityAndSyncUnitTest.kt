package com.example

import com.example.data.network.EndpointPolicy
import com.example.data.repository.SnapshotReconciler
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SecurityAndSyncUnitTest {

    @Test
    fun endpointPolicy_allowsPublicHttpsAndStrictLoopbackHttp() {
        assertTrue(EndpointPolicy.validate("https://api.groq.com/openai/v1").isSuccess)
        assertTrue(EndpointPolicy.validate("https://openrouter.ai/api/v1").isSuccess)
        assertTrue(EndpointPolicy.validate("http://127.0.0.1:11434/v1").isSuccess)
        assertTrue(EndpointPolicy.validate("http://localhost:11434/v1").isSuccess)
        assertTrue(EndpointPolicy.validate("http://[::1]:11434/v1").isSuccess)
        assertTrue(EndpointPolicy.validate("https://127.0.0.1:8443/v1").isSuccess)
        val ollama = EndpointPolicy.validate("http://127.0.0.1:11434/v1").getOrThrow()
        assertTrue(EndpointPolicy.isLoopbackUrl(ollama))
    }

    @Test
    fun endpointPolicy_blocksRemoteHttpPrivateLanMetadataAndCredentials() {
        val blocked = listOf(
            "http://api.groq.com/openai/v1",
            "http://192.168.1.50:11434/v1",
            "https://192.168.1.50/v1",
            "http://10.0.2.2:11434/v1",
            "http://10.0.0.1:8080/v1",
            "https://172.16.5.4/v1",
            "http://169.254.169.254/latest/meta-data",
            "https://169.254.169.254/",
            "http://100.64.0.1/v1",
            "http://0.0.0.0:11434/v1",
            "https://[::]/v1",
            "https://[fe80::1]/v1",
            "https://[fd00::1]/v1",
            "https://127.0.0.2/v1",
            "https://mybox.local/v1",
            "https://metadata.google.internal/computeMetadata/v1",
            "https://user:secret@api.example.com/v1",
            "ftp://example.com/v1",
            "javascript:alert(1)"
        )
        blocked.forEach { url ->
            val res = EndpointPolicy.validate(url)
            assertFalse("Expected URL to be blocked: $url", res.isSuccess)
        }
    }

    @Test
    fun snapshotReconciler_computePlanProtectsTombstonesAndUnsyncedAndPrunesRemoteDeletes() {
        val plan = SnapshotReconciler.computePlan(
            incoming = listOf("keep", "tombstoned", "local_edit", "new_remote"),
            idOf = { it },
            tombstoneIds = setOf("tombstoned"),
            unsyncedLocalIds = setOf("local_edit", "offline_only"),
            syncedLocalIds = setOf("keep", "remotely_deleted")
        )
        assertEquals(listOf("keep", "new_remote"), plan.toUpsert)
        assertEquals(listOf("remotely_deleted"), plan.toDeleteIds)
    }

    @Test
    fun snapshotReconciler_emptyRemoteSnapshotPrunesOnlySyncedRows() {
        val plan = SnapshotReconciler.computePlan(
            incoming = emptyList<String>(),
            idOf = { it },
            tombstoneIds = emptySet(),
            unsyncedLocalIds = setOf("local_only"),
            syncedLocalIds = setOf("remote_gone_1", "remote_gone_2")
        )
        assertTrue(plan.toUpsert.isEmpty())
        assertEquals(listOf("remote_gone_1", "remote_gone_2"), plan.toDeleteIds)
    }
}
