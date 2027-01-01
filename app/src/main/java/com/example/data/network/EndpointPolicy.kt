package com.example.data.network

import com.example.data.io.readBoundedBytesBlocking
import okhttp3.Dns
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.ResponseBody
import java.io.IOException
import java.net.Inet4Address
import java.net.Inet6Address
import java.net.InetAddress
import java.net.UnknownHostException

/**
 * Narrowly scoped endpoint and DNS validation policy for custom AI providers, sandboxes,
 * webhooks, and archive downloads.
 *
 * Rules:
 * - Only `https://` and strict loopback-only `http://` (`127.0.0.1`, `localhost`, `::1`) are allowed.
 * - Remote plain `http://` URLs are rejected.
 * - Private/LAN/link-local/CGNAT/unspecified/cloud-metadata/documentation/benchmarking/transition
 *   IPv4 and IPv6 addresses (including IPv4-mapped IPv6, 6to4, NAT64, Teredo, ULA) are blocked.
 * - Reserved local/internal DNS zone apexes and subdomains (`local`, `internal`, `home.arpa`,
 *   `lan`, `localdomain`) are rejected, with trailing-dot normalization.
 * - Guarded DNS rejects empty responses, mixed public+private answer sets, and non-loopback
 *   resolutions for strict loopback hostnames.
 * - Embedded URL credentials (`https://user:pass@host`) are rejected.
 */
object EndpointPolicy {

    private val STRICT_LOOPBACK_HOSTS = setOf("127.0.0.1", "localhost", "::1")
    private val IPV4_LOOPBACK_BYTES = byteArrayOf(127, 0, 0, 1)
    private val IPV6_LOOPBACK_BYTES = ByteArray(16).also { it[15] = 1 }
    private val RESERVED_ZONES = setOf(
        "local",
        "internal",
        "home.arpa",
        "lan",
        "localdomain",
        "metadata.goog",
        "instance-data"
    )

    private fun normalizeHost(rawHost: String): String =
        rawHost.trim()
            .lowercase()
            .removePrefix("[")
            .removeSuffix("]")
            .trimEnd('.')

    fun isStrictLoopbackHost(rawHost: String): Boolean =
        normalizeHost(rawHost) in STRICT_LOOPBACK_HOSTS

    fun isReservedZoneHost(rawHost: String): Boolean {
        val host = normalizeHost(rawHost)
        if (host.isEmpty()) return true
        return RESERVED_ZONES.any { zone -> host == zone || host.endsWith(".$zone") }
    }

    /**
     * Returns true when a host or IP literal belongs to a non-public, non-loopback range
     * or reserved internal DNS zone.
     */
    fun isBlockedPrivateOrSpecialIp(rawHost: String): Boolean {
        val host = normalizeHost(rawHost)
        if (host in STRICT_LOOPBACK_HOSTS) return false
        if (isReservedZoneHost(host)) return true

        // IPv4 literal check (reject ambiguous leading-zero octal forms on direct callers)
        val ipv4 = parseIpv4(host)
        if (ipv4 != null) {
            return isBlockedIpv4Bytes(ipv4)
        }
        if (looksLikeAmbiguousOctalIpv4(host)) return true

        // IPv6 literal check via raw bytes (handles compressed, expanded, and mapped forms).
        // Reject zone IDs (%) and disallow IPv4-mapped loopback bypasses here; only exact
        // strict loopback host literals pass on line 63 above.
        if (host.contains('%')) return true
        if (host.contains(':')) {
            val bytes = parseIpv6Bytes(host)
            if (bytes != null) return isBlockedIpv6Bytes(bytes, allowStrictLoopback = false)
            // Fail closed on unparseable colon-containing host literal
            return true
        }

        // Block localhost subdomains (e.g., foo.localhost)
        if (host.endsWith(".localhost")) return true

        return false
    }

    private fun isBlockedIpv4Bytes(b: ByteArray): Boolean {
        val o0 = b[0].toInt() and 0xFF
        val o1 = b[1].toInt() and 0xFF
        val o2 = b[2].toInt() and 0xFF
        val o3 = b[3].toInt() and 0xFF
        if (o0 == 127 && o1 == 0 && o2 == 0 && o3 == 1) return false
        return isNonPublicIpv4(o0, o1, o2)
    }

    private fun isNonPublicIpv4(a: Int, b: Int, c: Int): Boolean = when {
        a == 0 -> true // 0.0.0.0/8 unspecified
        a == 10 -> true // 10.0.0.0/8 RFC 1918 private (includes 10.0.2.2)
        a == 100 && b in 64..127 -> true // 100.64.0.0/10 CGNAT
        a == 127 -> true // 127.0.0.0/8 loopback
        a == 169 && b == 254 -> true // 169.254.0.0/16 link-local & cloud metadata
        a == 172 && b in 16..31 -> true // 172.16.0.0/12 RFC 1918 private
        a == 192 && b == 0 && c == 0 -> true // 192.0.0.0/24 IETF protocol assignments
        a == 192 && b == 0 && c == 2 -> true // 192.0.2.0/24 TEST-NET-1
        a == 192 && b == 168 -> true // 192.168.0.0/16 RFC 1918 private
        a == 198 && b in 18..19 -> true // 198.18.0.0/15 benchmarking
        a == 198 && b == 51 && c == 100 -> true // 198.51.100.0/24 TEST-NET-2
        a == 203 && b == 0 && c == 113 -> true // 203.0.113.0/24 TEST-NET-3
        a >= 224 -> true // multicast / reserved / broadcast
        else -> false
    }

    private fun isBlockedIpv6Bytes(bytes: ByteArray, allowStrictLoopback: Boolean): Boolean {
        if (bytes.size != 16) return true
        val b = IntArray(16) { bytes[it].toInt() and 0xFF }

        val allZeroPrefix12 = (0 until 12).all { b[it] == 0 }
        val allZeroPrefix15 = (0 until 15).all { b[it] == 0 }
        // :: unspecified
        if (allZeroPrefix15 && b[15] == 0) return true
        // ::1 loopback
        if (allZeroPrefix15 && b[15] == 1) return !allowStrictLoopback
        // ::/96 deprecated IPv4-compatible IPv6
        if (allZeroPrefix12) return true
        // ::ffff:0:0/96 IPv4-mapped IPv6
        val isV4Mapped = (0 until 10).all { b[it] == 0 } && b[10] == 0xFF && b[11] == 0xFF
        if (isV4Mapped) {
            val isV4Loopback = b[12] == 127 && b[13] == 0 && b[14] == 0 && b[15] == 1
            if (isV4Loopback && allowStrictLoopback) return false
            return isNonPublicIpv4(b[12], b[13], b[14])
        }
        // ::ffff:0:0:0/96 IPv4-translated (RFC 2765)
        if ((0 until 8).all { b[it] == 0 } && b[8] == 0xFF && b[9] == 0xFF && b[10] == 0 && b[11] == 0) return true
        // fc00::/7 Unique Local Address (ULA, includes AWS IMDSv6 fd00:ec2::254)
        if ((b[0] and 0xFE) == 0xFC) return true
        // fe80::/10 Link-local
        if (b[0] == 0xFE && (b[1] and 0xC0) == 0x80) return true
        // fec0::/10 deprecated site-local
        if (b[0] == 0xFE && (b[1] and 0xC0) == 0xC0) return true
        // ff00::/8 Multicast
        if (b[0] == 0xFF) return true
        // 2002::/16 6to4 transition
        if (b[0] == 0x20 && b[1] == 0x02) return true
        // 2001:0000::/32 Teredo transition
        if (b[0] == 0x20 && b[1] == 0x01 && b[2] == 0x00 && b[3] == 0x00) return true
        // 2001:20::/28 ORCHIDv2 (non-routable)
        if (b[0] == 0x20 && b[1] == 0x01 && b[2] == 0x00 && (b[3] and 0xF0) == 0x20) return true
        // 2001:db8::/32 Documentation
        if (b[0] == 0x20 && b[1] == 0x01 && b[2] == 0x0D && b[3] == 0xB8) return true
        // 64:ff9b::/96 and 64:ff9b:1::/48 NAT64
        if (b[0] == 0x00 && b[1] == 0x64 && b[2] == 0xFF && b[3] == 0x9B) return true
        // Discard-only prefix 100::/64
        if (b[0] == 0x01 && b[1] == 0x00 && (2 until 8).all { b[it] == 0 }) return true

        return false
    }

    /**
     * Checks a resolved [InetAddress] against the non-public/special IP policy.
     */
    fun isBlockedResolvedAddress(address: InetAddress, allowLoopback: Boolean): Boolean {
        if (address.isLoopbackAddress) return !allowLoopback
        if (address.isAnyLocalAddress || address.isLinkLocalAddress || address.isSiteLocalAddress || address.isMulticastAddress) {
            return true
        }
        return when (address) {
            is Inet4Address -> {
                val b = address.address
                isNonPublicIpv4(b[0].toInt() and 0xFF, b[1].toInt() and 0xFF, b[2].toInt() and 0xFF)
            }
            is Inet6Address -> isBlockedIpv6Bytes(address.address, allowStrictLoopback = allowLoopback)
            else -> true
        }
    }

    private fun looksLikeAmbiguousOctalIpv4(host: String): Boolean {
        val parts = host.split('.')
        if (parts.size != 4) return false
        return parts.all { it.isNotEmpty() && it.all { ch -> ch.isDigit() } } &&
            parts.any { it.length > 1 && it.startsWith('0') }
    }

    private fun parseIpv4(host: String): ByteArray? {
        val parts = host.split('.')
        if (parts.size != 4) return null
        val out = ByteArray(4)
        for (i in 0 until 4) {
            val part = parts[i]
            if (part.isEmpty() || part.length > 3 || !part.all { it.isDigit() }) return null
            if (part.length > 1 && part.startsWith('0')) return null
            val v = part.toIntOrNull() ?: return null
            if (v !in 0..255) return null
            out[i] = v.toByte()
        }
        return out
    }

    private fun parseIpv6Bytes(host: String): ByteArray? {
        val cleaned = host.substringBefore('%')
        if (cleaned.isEmpty() || !cleaned.all { it.isDigit() || it in 'a'..'f' || it in 'A'..'F' || it == ':' || it == '.' }) {
            return null
        }
        return runCatching {
            val addr = InetAddress.getByName(cleaned)
            if (addr is Inet6Address) addr.address else null
        }.getOrNull()
    }

    private fun extractRawHost(trimmedUrl: String): String {
        val afterScheme = trimmedUrl.substringAfter("://", missingDelimiterValue = "")
        val authority = afterScheme
            .substringBefore('/')
            .substringBefore('?')
            .substringBefore('#')
            .substringAfterLast('@')
        return if (authority.startsWith('[')) {
            authority.substringAfter('[').substringBefore(']')
        } else {
            authority.substringBefore(':')
        }
    }

    /**
     * Validates a provider, webhook, or runtime sandbox base URL.
     * Allows public `https://` and strict loopback `http://` (`127.0.0.1`, `localhost`, `::1`).
     */
    fun validate(rawUrl: String): Result<HttpUrl> {
        val trimmed = rawUrl.trim().trimEnd('/')
        if (trimmed.isEmpty()) {
            return Result.failure(IllegalArgumentException("Enter a valid URL."))
        }
        val parsed = trimmed.toHttpUrlOrNull()
            ?: return Result.failure(IllegalArgumentException("Invalid URL format."))
        if (parsed.scheme != "https" && parsed.scheme != "http") {
            return Result.failure(IllegalArgumentException("Only https:// or loopback http:// URLs are allowed."))
        }
        if (parsed.username.isNotEmpty() || parsed.password.isNotEmpty()) {
            return Result.failure(SecurityException("Embedded credentials in URLs are not allowed."))
        }
        val rawHostNorm = normalizeHost(extractRawHost(trimmed))
        val host = parsed.host
        val isLoopback = isStrictLoopbackHost(host)
        if (rawHostNorm.isNotEmpty() && isLoopback && rawHostNorm !in STRICT_LOOPBACK_HOSTS) {
            return Result.failure(
                SecurityException("Obfuscated or mapped loopback host ($rawHostNorm) is blocked.")
            )
        }
        if (rawHostNorm.isNotEmpty() && isBlockedPrivateOrSpecialIp(rawHostNorm)) {
            return Result.failure(
                SecurityException("Private, LAN, reserved, or link-local endpoints ($rawHostNorm) are blocked.")
            )
        }
        if (isBlockedPrivateOrSpecialIp(host)) {
            return Result.failure(
                SecurityException("Private, LAN, reserved, or link-local endpoints ($host) are blocked. Use https:// or local loopback (127.0.0.1 / localhost).")
            )
        }
        if (parsed.scheme == "http" && !isLoopback) {
            return Result.failure(
                SecurityException("Plain HTTP is allowed only for loopback (127.0.0.1, localhost, ::1). Use HTTPS for remote hosts.")
            )
        }
        return Result.success(parsed)
    }

    /**
     * Strict HTTPS-only validation for remote downloads (e.g., GitHub archive redirects).
     * Blocks loopback, private IPs, reserved zones, credentials, and plain HTTP downgrades.
     */
    fun validatePublicHttps(url: HttpUrl): Result<HttpUrl> {
        if (url.scheme != "https") {
            return Result.failure(SecurityException("Only HTTPS URLs are permitted (blocked ${url.scheme}://${url.host})."))
        }
        if (url.username.isNotEmpty() || url.password.isNotEmpty()) {
            return Result.failure(SecurityException("Embedded credentials in URLs are not allowed."))
        }
        if (isStrictLoopbackHost(url.host) || isBlockedPrivateOrSpecialIp(url.host)) {
            return Result.failure(SecurityException("Non-public or reserved host blocked: ${url.host}"))
        }
        return Result.success(url)
    }

    /**
     * Validates a redirect hop from [previousUrl] to [nextUrl].
     * Prevents cross-origin SSRF redirects from a public host to loopback/private hosts
     * (even over HTTPS) while permitting direct user-configured loopback flows.
     */
    fun validateRedirectTarget(
        previousUrl: HttpUrl?,
        nextUrl: HttpUrl,
        publicOnly: Boolean = false
    ): Result<HttpUrl> {
        if (publicOnly || (previousUrl != null && !isLoopbackUrl(previousUrl))) {
            return validatePublicHttps(nextUrl)
        }
        return validate(nextUrl.toString())
    }

    /**
     * Builds a hardened [OkHttpClient] with guarded DNS, TLS-downgrade redirects disabled,
     * per-hop URL validation, and pre-connect redirect `Location` validation.
     * Shared across `GitHubRepoCloner`, `IntegrationsClient`, and `PolyglotRuntimeEngine`.
     */
    fun createGuardedHttpClient(
        systemDns: Dns = Dns.SYSTEM,
        allowStrictLoopback: Boolean = true,
        connectTimeoutSeconds: Long = 12L,
        readTimeoutSeconds: Long = 25L
    ): okhttp3.OkHttpClient =
        okhttp3.OkHttpClient.Builder()
            .connectTimeout(connectTimeoutSeconds, java.util.concurrent.TimeUnit.SECONDS)
            .readTimeout(readTimeoutSeconds, java.util.concurrent.TimeUnit.SECONDS)
            .dns(guardedDns(delegate = systemDns, allowStrictLoopback = allowStrictLoopback))
            .followRedirects(true)
            .followSslRedirects(false)
            .addNetworkInterceptor { chain ->
                val req = chain.request()
                val hopCheck = if (allowStrictLoopback) {
                    validate(req.url.toString())
                } else {
                    validatePublicHttps(req.url)
                }
                hopCheck.getOrThrow()
                val response = chain.proceed(req)
                if (response.isRedirect) {
                    val location = response.header("Location")
                    val target = location?.let { req.url.resolve(it) }
                    if (target != null) {
                        val redirectCheck = validateRedirectTarget(
                            previousUrl = req.url,
                            nextUrl = target,
                            publicOnly = !allowStrictLoopback
                        )
                        if (redirectCheck.isFailure) {
                            response.close()
                            throw redirectCheck.exceptionOrNull()
                                ?: SecurityException("Blocked unsafe redirect target.")
                        }
                    }
                }
                response
            }
            .build()

    private fun isStrictLoopbackAddress(addr: InetAddress): Boolean =
        (addr is Inet4Address && addr.address.contentEquals(IPV4_LOOPBACK_BYTES)) ||
            (addr is Inet6Address && addr.address.contentEquals(IPV6_LOOPBACK_BYTES))

    /**
     * Wraps a [Dns] resolver to block:
     * - Reserved local/internal DNS zones
     * - Empty DNS responses
     * - Mixed public + private/special DNS answers (anti-rebinding)
     * - Non-loopback or non-strict loopback answers for strict loopback hostnames
     */
    fun guardedDns(
        delegate: Dns = Dns.SYSTEM,
        allowStrictLoopback: Boolean = true
    ): Dns = object : Dns {
        override fun lookup(hostname: String): List<InetAddress> {
            val normalized = normalizeHost(hostname)
            if (normalized.isEmpty()) {
                throw UnknownHostException("Empty hostname rejected.")
            }
            if (isReservedZoneHost(normalized) || normalized.endsWith(".localhost")) {
                throw UnknownHostException("Reserved local/internal host rejected: $hostname")
            }
            val isLoopbackName = normalized in STRICT_LOOPBACK_HOSTS
            if (isLoopbackName && !allowStrictLoopback) {
                throw UnknownHostException("Loopback host blocked for public download: $hostname")
            }
            val addresses = delegate.lookup(hostname)
            if (addresses.isEmpty()) {
                throw UnknownHostException("DNS lookup returned no addresses for $hostname")
            }
            for (addr in addresses) {
                if (isLoopbackName) {
                    if (!isStrictLoopbackAddress(addr)) {
                        throw UnknownHostException("Loopback host $hostname resolved to non-strict-loopback address.")
                    }
                } else if (isBlockedResolvedAddress(addr, allowLoopback = false)) {
                    throw UnknownHostException("Blocked non-public DNS answer for $hostname")
                }
            }
            return addresses
        }
    }

    fun isLoopbackUrl(url: HttpUrl): Boolean = isStrictLoopbackHost(url.host)

    /**
     * Reads an OkHttp [ResponseBody] as UTF-8 up to [maxBytes], throwing [IllegalStateException]
     * if the server sends more than the budget to prevent OOM spikes on low-RAM devices.
     */
    fun readBodyTextBounded(body: ResponseBody?, maxBytes: Int = 1_048_576): String {
        if (body == null) return ""
        val limitMessage = "Response exceeds ${maxBytes / 1024} KB safety limit."
        val declared = body.contentLength()
        if (declared > maxBytes) {
            throw IllegalStateException(limitMessage)
        }
        val bytes = try {
            body.byteStream().use { input ->
                readBoundedBytesBlocking(
                    input = input,
                    maxBytes = maxBytes,
                    limitErrorMessage = limitMessage
                )
            }
        } catch (ex: IOException) {
            if (ex.message == limitMessage) throw IllegalStateException(limitMessage, ex)
            throw ex
        }
        return bytes.toString(Charsets.UTF_8)
    }
}

