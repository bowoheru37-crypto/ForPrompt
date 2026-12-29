package com.example.data.network

import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull

/**
 * Narrowly scoped endpoint validation policy for custom AI providers, sandboxes, and webhooks.
 *
 * Rules:
 * - Only `https://` and loopback-only `http://` (`127.0.0.1`, `localhost`, `::1`) are allowed.
 * - Remote plain `http://` URLs are rejected.
 * - Private/LAN/link-local/carrier-grade-NAT/unspecified/cloud-metadata IP destinations
 *   (e.g., `10.*`, `172.16-31.*`, `192.168.*`, `169.254.*`, `100.64-127.*`, `0.*`, `fc00::/7`,
 *   `fe80::/10`, `10.0.2.2`) are always rejected to prevent SSRF / LAN probing.
 * - Embedded URL credentials (`https://user:pass@host`) are rejected.
 */
object EndpointPolicy {

    private val STRICT_LOOPBACK_HOSTS = setOf("127.0.0.1", "localhost", "::1")

    fun isStrictLoopbackHost(rawHost: String): Boolean {
        val normalized = rawHost.trim().lowercase().removePrefix("[").removeSuffix("]")
        return normalized in STRICT_LOOPBACK_HOSTS
    }

    /**
     * Returns true when an IP literal belongs to a non-public, non-loopback range
     * (RFC 1918 private LAN, link-local / cloud metadata, CGNAT, unspecified, multicast, ULA).
     */
    fun isBlockedPrivateOrSpecialIp(rawHost: String): Boolean {
        val host = rawHost.trim().lowercase().removePrefix("[").removeSuffix("]")
        if (host in STRICT_LOOPBACK_HOSTS) return false

        // IPv4 literal check
        val ipv4 = parseIpv4(host)
        if (ipv4 != null) {
            val a = ipv4[0]
            val b = ipv4[1]
            return when {
                a == 0 -> true // 0.0.0.0/8 unspecified
                a == 10 -> true // 10.0.0.0/8 RFC 1918 private (includes 10.0.2.2)
                a == 100 && b in 64..127 -> true // 100.64.0.0/10 CGNAT
                a == 127 -> true // non-127.0.0.1 loopback variants
                a == 169 && b == 254 -> true // 169.254.0.0/16 link-local & cloud metadata
                a == 172 && b in 16..31 -> true // 172.16.0.0/12 RFC 1918 private
                a == 192 && b == 168 -> true // 192.168.0.0/16 RFC 1918 private
                a >= 224 -> true // multicast / reserved
                else -> false
            }
        }

        // IPv6 literal checks (coarse prefix checks without DNS lookup)
        if (host.contains(':')) {
            if (host == "::" || host == "0:0:0:0:0:0:0:0") return true
            if (host.startsWith("fe8") || host.startsWith("fe9") || host.startsWith("fea") || host.startsWith("feb")) return true // fe80::/10 link-local
            if (host.startsWith("fc") || host.startsWith("fd")) return true // fc00::/7 ULA
            if (host.startsWith("ff")) return true // multicast
            if (host.startsWith("::ffff:")) {
                val mapped = host.removePrefix("::ffff:")
                return mapped != "127.0.0.1" && isBlockedPrivateOrSpecialIp(mapped)
            }
        }

        // Block internal-only hostnames
        if (host.endsWith(".local") || host.endsWith(".internal") || host == "metadata.google.internal") {
            return true
        }
        return false
    }

    private fun parseIpv4(host: String): IntArray? {
        val parts = host.split('.')
        if (parts.size != 4) return null
        val out = IntArray(4)
        for (i in 0 until 4) {
            val part = parts[i]
            if (part.isEmpty() || part.length > 3 || !part.all { it.isDigit() }) return null
            val v = part.toIntOrNull() ?: return null
            if (v !in 0..255) return null
            out[i] = v
        }
        return out
    }

    /**
     * Validates a provider, webhook, or runtime sandbox base URL.
     * Returns a validated [HttpUrl] on success, or an [IllegalArgumentException] / [SecurityException] on failure.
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
        val host = parsed.host
        val isLoopback = isStrictLoopbackHost(host)
        if (isBlockedPrivateOrSpecialIp(host)) {
            return Result.failure(
                SecurityException("Private, LAN, or link-local endpoints ($host) are blocked. Use https:// or local loopback (127.0.0.1 / localhost).")
            )
        }
        if (parsed.scheme == "http" && !isLoopback) {
            return Result.failure(
                SecurityException("Plain HTTP is allowed only for loopback (127.0.0.1, localhost, ::1). Use HTTPS for remote hosts.")
            )
        }
        return Result.success(parsed)
    }

    fun isLoopbackUrl(url: HttpUrl): Boolean = isStrictLoopbackHost(url.host)
}
