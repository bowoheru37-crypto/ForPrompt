package com.example

import com.example.data.network.EndpointPolicy
import com.example.data.network.awaitResponse
import com.example.data.repository.SnapshotReconciler
import kotlinx.coroutines.async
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
        assertEquals(setOf("text", "attachmentLabel", "updatedAt"), msgUpdate.keys)
        assertEquals("", msgUpdate["attachmentLabel"])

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

    @Test
    fun mapGoogleSignInError_mapsNoCredentialAndParsingExceptions() {
        val noCredMsg = com.example.core.mapGoogleSignInError(
            androidx.credentials.exceptions.NoCredentialException("No credentials available")
        )
        assertTrue(noCredMsg.contains("Add a Google account", ignoreCase = true))

        val parseMsg = com.example.core.mapGoogleSignInError(
            com.google.android.libraries.identity.googleid.GoogleIdTokenParsingException(
                IllegalArgumentException("bad token")
            )
        )
        assertTrue(parseMsg.contains("invalid Google Sign-In token", ignoreCase = true))

        val fallbackMsg = com.example.core.mapGoogleSignInError(IllegalStateException())
        assertEquals("Sign in failed", fallbackMsg)
    }

    @Test
    fun endpointPolicy_blocksIpv4MappedLoopbackAndIpv6ZoneIds() {
        val blockedUrls = listOf(
            "https://[::ffff:127.0.0.1]/v1",
            "http://[::ffff:127.0.0.1]:11434/v1",
            "https://[0:0:0:0:0:ffff:7f00:1]/v1",
            "https://[::ffff:10.0.0.1]/v1",
            "https://[::ffff:192.168.1.1]/v1",
            "https://[fe80::1%25eth0]/v1",
            "https://[::1%25lo]/v1"
        )
        blockedUrls.forEach { url ->
            assertFalse("Expected URL to be blocked: $url", EndpointPolicy.validate(url).isSuccess)
        }
        val mapped = okhttp3.HttpUrl.Builder().scheme("https").host("::ffff:127.0.0.1").build()
        assertTrue(EndpointPolicy.validatePublicHttps(mapped).isFailure)
        assertTrue(EndpointPolicy.isBlockedPrivateOrSpecialIp("fe80::1%eth0"))
        assertTrue(EndpointPolicy.isBlockedPrivateOrSpecialIp("::1%lo"))
    }

    @Test
    fun guardedDns_enforcesStrictLoopbackAndBlocksIpv6TransitionRebinding() {
        val strictV4 = java.net.InetAddress.getByAddress("localhost", byteArrayOf(127, 0, 0, 1))
        val nonStrictV4 = java.net.InetAddress.getByAddress("localhost", byteArrayOf(127, 0, 0, 2))
        val strictV6 = java.net.InetAddress.getByName("::1")
        val publicV4 = java.net.InetAddress.getByAddress("api.example.com", byteArrayOf(93.toByte(), 184.toByte(), 216.toByte(), 34))

        assertEquals(listOf(strictV4), EndpointPolicy.guardedDns(fakeDns(listOf(strictV4))).lookup("localhost"))
        assertEquals(listOf(strictV6), EndpointPolicy.guardedDns(fakeDns(listOf(strictV6))).lookup("localhost"))
        assertTrue(
            "127.0.0.2 must not pass strict loopback DNS",
            runCatching { EndpointPolicy.guardedDns(fakeDns(listOf(nonStrictV4))).lookup("localhost") }.exceptionOrNull() is java.net.UnknownHostException
        )

        val blockedRebindTargets = listOf(
            "64:ff9b::169.254.169.254", // NAT64 to metadata
            "2001:0:4136:e378:8000:63bf:3fff:fdd2", // Teredo
            "2001:20::1", // ORCHIDv2
            "2002:c0a8:0101::1", // 6to4 private
            "fd00:ec2::254" // ULA IMDSv6
        )
        blockedRebindTargets.forEach { ip ->
            val badAddr = java.net.InetAddress.getByName(ip)
            val dns = EndpointPolicy.guardedDns(fakeDns(listOf(publicV4, badAddr)))
            assertTrue(
                "Mixed DNS answer with $ip must be rejected",
                runCatching { dns.lookup("api.example.com") }.exceptionOrNull() is java.net.UnknownHostException
            )
        }

        assertTrue(
            runCatching { EndpointPolicy.guardedDns(fakeDns(listOf(publicV4))).lookup("metadata.google.internal.") }.exceptionOrNull() is java.net.UnknownHostException
        )
        assertTrue(
            runCatching { EndpointPolicy.guardedDns(fakeDns(listOf(publicV4))).lookup("printer.local") }.exceptionOrNull() is java.net.UnknownHostException
        )
    }

    @Test
    fun validateRedirectTarget_blocksCrossOriginLoopbackAndDowngrades() {
        val publicOrigin = okhttp3.HttpUrl.Builder().scheme("https").host("api.example.com").build()
        val publicDest = okhttp3.HttpUrl.Builder().scheme("https").host("cdn.example.com").build()
        val loopbackHttps = okhttp3.HttpUrl.Builder().scheme("https").host("127.0.0.1").port(11434).build()
        val loopbackHttp = okhttp3.HttpUrl.Builder().scheme("http").host("127.0.0.1").port(11434).build()
        val httpDowngrade = okhttp3.HttpUrl.Builder().scheme("http").host("cdn.example.com").build()
        val metadata = okhttp3.HttpUrl.Builder().scheme("https").host("169.254.169.254").build()

        assertTrue(EndpointPolicy.validateRedirectTarget(publicOrigin, publicDest).isSuccess)
        assertTrue(EndpointPolicy.validateRedirectTarget(publicOrigin, loopbackHttps).isFailure)
        assertTrue(EndpointPolicy.validateRedirectTarget(publicOrigin, loopbackHttp).isFailure)
        assertTrue(EndpointPolicy.validateRedirectTarget(publicOrigin, httpDowngrade).isFailure)
        assertTrue(EndpointPolicy.validateRedirectTarget(publicOrigin, metadata).isFailure)
        assertTrue(EndpointPolicy.validateRedirectTarget(loopbackHttp, loopbackHttp).isSuccess)
    }

    @Test
    fun polyglotRuntimeEngine_httpClientWrapsDnsDisablesTlsDowngradeAndAddsNetworkInterceptor() {
        val privateAddr = java.net.InetAddress.getByAddress("wandbox.org", byteArrayOf(10, 0, 0, 9))
        val client = com.example.data.runtime.PolyglotRuntimeEngine.createHttpClient(
            systemDns = fakeDns(listOf(privateAddr))
        )
        assertFalse("SSL downgrade redirects must be disabled", client.followSslRedirects)
        assertTrue("Per-hop redirect guard interceptor must be installed", client.networkInterceptors.isNotEmpty())
        assertTrue(
            "Wrapper must block private DNS even when delegate returns one",
            runCatching { client.dns.lookup("wandbox.org") }.exceptionOrNull() is java.net.UnknownHostException
        )
    }

    @Test
    fun endpointPolicy_publicOnlyRedirectAndGitHubSlugNormalization() {
        val loopbackHttp = okhttp3.HttpUrl.Builder().scheme("http").host("127.0.0.1").port(11434).build()
        val loopbackHttps = okhttp3.HttpUrl.Builder().scheme("https").host("127.0.0.1").port(8443).build()
        assertTrue(EndpointPolicy.validateRedirectTarget(loopbackHttp, loopbackHttp, publicOnly = true).isFailure)
        assertTrue(EndpointPolicy.validateRedirectTarget(loopbackHttps, loopbackHttps, publicOnly = true).isFailure)

        val clonerClient = com.example.data.github.GitHubRepoCloner.createHttpClient()
        assertTrue("GitHubRepoCloner must install pre-connect redirect interceptor", clonerClient.networkInterceptors.isNotEmpty())
        assertFalse("GitHubRepoCloner must disable SSL downgrade redirects", clonerClient.followSslRedirects)

        val integrations = com.example.data.network.IntegrationsClient()
        assertEquals("owner/repo", integrations.normalizeGitHubSlug("https://www.github.com/owner/repo.git"))
        assertEquals("owner/repo", integrations.normalizeGitHubSlug("http://www.github.com/owner/repo"))
        assertEquals("owner/repo", integrations.normalizeGitHubSlug("www.github.com/owner/repo.git"))
    }

    @Test
    fun endpointPolicy_blocksNat64LocalUseTranslatedDiscardAndSiteLocalIpv6() {
        val blocked = listOf(
            "https://[64:ff9b:1::10.0.0.1]/v1", // NAT64 local-use /48
            "https://[::ffff:0:10.0.0.1]/v1",   // IPv4-translated RFC 2765
            "https://[100::1]/v1",              // Discard-only prefix
            "https://[fec0::1]/v1"              // Deprecated site-local
        )
        blocked.forEach { url ->
            assertFalse("Expected IPv6 range to be blocked: $url", EndpointPolicy.validate(url).isSuccess)
        }
    }

    @Test
    fun guardedHttpClient_networkInterceptorBlocksUnsafeRedirectBeforeConnect() {
        val client = EndpointPolicy.createGuardedHttpClient(allowStrictLoopback = true)
        val guardInterceptor = client.networkInterceptors.first()
        val startReq = okhttp3.Request.Builder().url("https://api.example.com/start").build()
        val fakeConn = null
        var closedRedirect = false
        val fakeRedirectBody = object : okhttp3.ResponseBody() {
            override fun contentType() = null
            override fun contentLength() = 0L
            override fun source() = okio.Buffer()
            override fun close() { closedRedirect = true }
        }
        val redirectResp = okhttp3.Response.Builder()
            .request(startReq)
            .protocol(okhttp3.Protocol.HTTP_1_1)
            .code(302)
            .message("Found")
            .header("Location", "https://169.254.169.254/latest/meta-data/")
            .body(fakeRedirectBody)
            .build()
        val chain = object : okhttp3.Interceptor.Chain {
            override fun request() = startReq
            override fun proceed(request: okhttp3.Request) = redirectResp
            override fun connection() = fakeConn
            override fun call() = error("unused")
            override fun connectTimeoutMillis() = 1000
            override fun withConnectTimeout(timeout: Int, unit: java.util.concurrent.TimeUnit) = this
            override fun readTimeoutMillis() = 1000
            override fun withReadTimeout(timeout: Int, unit: java.util.concurrent.TimeUnit) = this
            override fun writeTimeoutMillis() = 1000
            override fun withWriteTimeout(timeout: Int, unit: java.util.concurrent.TimeUnit) = this
        }
        val res = runCatching { guardInterceptor.intercept(chain) }
        assertTrue("Expected SecurityException on redirect to metadata IP", res.exceptionOrNull() is SecurityException)
        assertTrue("Blocked redirect response body must be closed", closedRedirect)
    }

    @Test
    fun awaitResponse_cancelsCallOnCoroutineCancellationAndClosesLateResponse() = kotlinx.coroutines.test.runTest {
        var cancelled = false
        var lateClosed = false
        var savedCallback: okhttp3.Callback? = null
        val req = okhttp3.Request.Builder().url("https://api.example.com/ping").build()
        val fakeCall = object : okhttp3.Call {
            override fun request() = req
            override fun execute() = error("must use enqueue")
            override fun enqueue(responseCallback: okhttp3.Callback) {
                savedCallback = responseCallback
            }
            override fun cancel() { cancelled = true }
            override fun isExecuted() = savedCallback != null
            override fun isCanceled() = cancelled
            override fun timeout() = okio.Timeout.NONE
            override fun clone() = this
        }

        val deferred = async {
            fakeCall.awaitResponse()
        }
        testScheduler.runCurrent()
        deferred.cancel()
        testScheduler.runCurrent()
        assertTrue("Underlying OkHttp call must be cancelled", cancelled)

        val lateBody = object : okhttp3.ResponseBody() {
            override fun contentType() = null
            override fun contentLength() = 0L
            override fun source() = okio.Buffer()
            override fun close() { lateClosed = true }
        }
        val lateResponse = okhttp3.Response.Builder()
            .request(req)
            .protocol(okhttp3.Protocol.HTTP_1_1)
            .code(200)
            .message("OK")
            .body(lateBody)
            .build()
        savedCallback?.onResponse(fakeCall, lateResponse)
        assertTrue("Late response arriving after cancellation must be closed", lateClosed)
    }
}
