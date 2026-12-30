package com.example

import com.example.data.network.EndpointPolicy
import com.example.data.repository.SnapshotReconciler
import okhttp3.ResponseBody.Companion.toResponseBody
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

    @Test
    fun endpointPolicy_blocksReservedZonesApexesSubdomainsAndTrailingDots() {
        val blocked = listOf(
            "https://local/v1",
            "https://local./v1",
            "https://printer.local./v1",
            "https://internal/v1",
            "https://service.internal./v1",
            "https://home.arpa/v1",
            "https://router.home.arpa/v1",
            "https://lan/v1",
            "https://nas.lan/v1",
            "https://localdomain/v1",
            "https://host.localdomain/v1",
            "https://sub.localhost/v1",
            "https://metadata.google.internal./computeMetadata/v1"
        )
        blocked.forEach { url ->
            assertFalse("Expected reserved host to be blocked: $url", EndpointPolicy.validate(url).isSuccess)
        }
        assertTrue(EndpointPolicy.validate("http://localhost.:11434/v1").isSuccess)
    }

    @Test
    fun endpointPolicy_blocksAdditionalIpv4AndIpv6SpecialRanges() {
        val blocked = listOf(
            "https://192.0.0.1/v1",
            "https://192.0.2.10/v1",
            "https://198.18.0.5/v1",
            "https://198.51.100.7/v1",
            "https://203.0.113.9/v1",
            "https://[2002:c0a8:0001::1]/v1",
            "https://[2001:db8::1]/v1",
            "https://[2001::1]/v1",
            "https://[64:ff9b::10.0.0.1]/v1",
            "https://[::ffff:169.254.169.254]/v1",
            "https://[0:0:0:0:0:ffff:a9fe:a9fe]/v1",
            "https://[fd12:3456:789a::1]/v1"
        )
        blocked.forEach { url ->
            assertFalse("Expected special IP to be blocked: $url", EndpointPolicy.validate(url).isSuccess)
        }
    }

    private fun fakeDns(addrs: List<java.net.InetAddress>): okhttp3.Dns = object : okhttp3.Dns {
        override fun lookup(hostname: String): List<java.net.InetAddress> = addrs
    }

    @Test
    fun guardedDns_rejectsMixedPublicAndPrivateEmptyAndNonLoopbackAnswers() {
        val publicAddr = java.net.InetAddress.getByAddress("example.com", byteArrayOf(93.toByte(), 184.toByte(), 216.toByte(), 34))
        val privateAddr = java.net.InetAddress.getByAddress("example.com", byteArrayOf(10, 0, 0, 5))
        val loopbackAddr = java.net.InetAddress.getByAddress("localhost", byteArrayOf(127, 0, 0, 1))

        val publicDns = EndpointPolicy.guardedDns(delegate = fakeDns(listOf(publicAddr)))
        assertEquals(listOf(publicAddr), publicDns.lookup("example.com"))

        val mixedDns = EndpointPolicy.guardedDns(delegate = fakeDns(listOf(publicAddr, privateAddr)))
        assertTrue(runCatching { mixedDns.lookup("example.com") }.exceptionOrNull() is java.net.UnknownHostException)

        val emptyDns = EndpointPolicy.guardedDns(delegate = fakeDns(emptyList()))
        assertTrue(runCatching { emptyDns.lookup("example.com") }.exceptionOrNull() is java.net.UnknownHostException)

        val spoofedLoopback = EndpointPolicy.guardedDns(delegate = fakeDns(listOf(publicAddr)))
        assertTrue(runCatching { spoofedLoopback.lookup("localhost") }.exceptionOrNull() is java.net.UnknownHostException)

        val validLoopback = EndpointPolicy.guardedDns(delegate = fakeDns(listOf(loopbackAddr)))
        assertEquals(listOf(loopbackAddr), validLoopback.lookup("localhost"))

        val publicOnlyLoopback = EndpointPolicy.guardedDns(
            delegate = fakeDns(listOf(loopbackAddr)),
            allowStrictLoopback = false
        )
        assertTrue(runCatching { publicOnlyLoopback.lookup("localhost") }.exceptionOrNull() is java.net.UnknownHostException)
    }

    @Test
    fun gitHubRepoCloner_httpClientWrapsDnsAndDisablesTlsDowngrade() {
        val privateAddr = java.net.InetAddress.getByAddress("codeload.github.com", byteArrayOf(10, 0, 0, 8))
        val client = com.example.data.github.GitHubRepoCloner.createHttpClient(
            systemDns = fakeDns(listOf(privateAddr))
        )
        assertFalse("SSL downgrade redirects must be disabled", client.followSslRedirects)
        assertTrue(
            "Wrapper must still block private DNS even when delegate returns one",
            runCatching { client.dns.lookup("codeload.github.com") }.exceptionOrNull() is java.net.UnknownHostException
        )
        val httpUrl = okhttp3.HttpUrl.Builder().scheme("http").host("codeload.github.com").build()
        assertTrue(EndpointPolicy.validatePublicHttps(httpUrl).isFailure)
        val httpsUrl = okhttp3.HttpUrl.Builder().scheme("https").host("codeload.github.com").build()
        assertTrue(EndpointPolicy.validatePublicHttps(httpsUrl).isSuccess)
    }

    @Test
    fun firestoreModels_updateMapsExcludeImmutableFieldsAndConnectorKind() {
        val projectUpdate = com.example.data.ForgeProject(title = "T", kind = "CODE", code = "x").toUpdateMap()
        assertFalse(projectUpdate.containsKey("userId"))
        assertFalse(projectUpdate.containsKey("createdAt"))
        assertTrue(projectUpdate.containsKey("updatedAt"))

        val msgUpdate = com.example.data.ChatMessage(text = "hi").toUpdateMap()
        assertFalse(msgUpdate.containsKey("userId"))
        assertFalse(msgUpdate.containsKey("createdAt"))
        assertEquals(setOf("text", "updatedAt"), msgUpdate.keys)

        val brainUpdate = com.example.data.BrainItem(title = "B", content = "C").toUpdateMap()
        assertFalse(brainUpdate.containsKey("userId"))
        assertFalse(brainUpdate.containsKey("createdAt"))

        val connUpdate = com.example.data.ConnectorItem(kind = "PLUGIN", name = "N", endpointOrRepo = "https://example.com").toUpdateMap()
        assertFalse(connUpdate.containsKey("userId"))
        assertFalse(connUpdate.containsKey("createdAt"))
        assertFalse("Connector kind must remain immutable on update", connUpdate.containsKey("kind"))

        val deployUpdate = com.example.data.DeployRecord(projectTitle = "P", configText = "{}").toUpdateMap()
        assertFalse(deployUpdate.containsKey("userId"))
        assertFalse(deployUpdate.containsKey("createdAt"))
    }

    @Test
    fun validatedInternetPredicate_requiresBothCapabilities() {
        assertTrue(com.example.ui.ForgeViewModel.hasValidatedInternet(hasInternet = true, hasValidated = true))
        assertFalse(com.example.ui.ForgeViewModel.hasValidatedInternet(hasInternet = true, hasValidated = false))
        assertFalse(com.example.ui.ForgeViewModel.hasValidatedInternet(hasInternet = false, hasValidated = true))
        assertFalse(com.example.ui.ForgeViewModel.hasValidatedInternet(hasInternet = false, hasValidated = false))
    }

    @Test
    fun readBodyTextBounded_readsValidPayloadAndRejectsOversizedBodies() {
        val okBody = "hello forge".toResponseBody(null)
        assertEquals("hello forge", EndpointPolicy.readBodyTextBounded(okBody, maxBytes = 64))

        val hugeBody = "x".repeat(128).toResponseBody(null)
        val ex = runCatching { EndpointPolicy.readBodyTextBounded(hugeBody, maxBytes = 64) }.exceptionOrNull()
        assertTrue("Expected IllegalStateException on oversized body, got $ex", ex is IllegalStateException)

        assertEquals("", EndpointPolicy.readBodyTextBounded(null, maxBytes = 64))
    }

    @Test
    fun endpointPolicy_blocksMalformedColonHostWithoutDnsLookup() {
        assertTrue(EndpointPolicy.isBlockedPrivateOrSpecialIp("bad:host:not:ipv6"))
        assertTrue(EndpointPolicy.isBlockedPrivateOrSpecialIp("not-ip:zzz"))
        assertFalse(EndpointPolicy.isBlockedPrivateOrSpecialIp("example.com"))
    }

    @Test
    fun integrationsClient_httpClientWrapsDnsDisablesTlsDowngradeAndAddsNetworkInterceptor() {
        val privateAddr = java.net.InetAddress.getByAddress("api.github.com", byteArrayOf(192.toByte(), 168.toByte(), 1, 1))
        val client = com.example.data.network.IntegrationsClient.createHttpClient(
            systemDns = fakeDns(listOf(privateAddr))
        )
        assertFalse("SSL downgrade redirects must be disabled", client.followSslRedirects)
        assertTrue("Per-hop network interceptor must be installed", client.networkInterceptors.isNotEmpty())
        assertTrue(
            "Wrapper must still block private DNS even when delegate returns one",
            runCatching { client.dns.lookup("api.github.com") }.exceptionOrNull() is java.net.UnknownHostException
        )
    }

    @Test
    fun endpointPolicy_adversarialMetadataOctalHexAndIpv6TransitionMatrix() {
        val blockedUrls = listOf(
            "https://metadata.goog/computeMetadata/v1",
            "https://metadata.goog./computeMetadata/v1",
            "https://instance-data/latest/meta-data",
            "https://169.254.169.254./latest/meta-data",
            "https://[fd00:ec2::254]/latest/meta-data",
            "https://[2001:20::1]/v1",
            "https://[::ffff:0:169.254.169.254]/v1",
            "http://2852039166/latest/meta-data",
            "http://0xa9fea9fe/latest/meta-data"
        )
        blockedUrls.forEach { url ->
            assertFalse("Expected adversarial URL to be blocked: $url", EndpointPolicy.validate(url).isSuccess)
        }
        assertTrue(EndpointPolicy.isBlockedPrivateOrSpecialIp("0177.0.0.1"))
        assertTrue(EndpointPolicy.isBlockedPrivateOrSpecialIp("012.0.0.1"))

        val publicV4 = java.net.InetAddress.getByAddress("rebind.example", byteArrayOf(93.toByte(), 184.toByte(), 216.toByte(), 34))
        val metadataV6 = java.net.InetAddress.getByName("fd00:ec2::254")
        val mixedV6Dns = EndpointPolicy.guardedDns(delegate = fakeDns(listOf(publicV4, metadataV6)))
        assertTrue(runCatching { mixedV6Dns.lookup("rebind.example") }.exceptionOrNull() is java.net.UnknownHostException)

        val publicHttps = okhttp3.HttpUrl.Builder().scheme("https").host("127.0.0.1").build()
        assertTrue(EndpointPolicy.validatePublicHttps(publicHttps).isFailure)
        val ipv6Loopback = okhttp3.HttpUrl.Builder().scheme("https").host("::1").build()
        assertTrue(EndpointPolicy.validatePublicHttps(ipv6Loopback).isFailure)
    }
}
