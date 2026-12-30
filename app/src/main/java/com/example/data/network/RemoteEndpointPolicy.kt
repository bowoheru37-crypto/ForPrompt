package com.example.data.network

import okhttp3.Dns
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import java.net.Inet4Address
import java.net.Inet6Address
import java.net.InetAddress

/**
 * Restricts user-configured provider and webhook destinations to HTTPS hosts
 * whose resolved addresses are globally routable. The DNS policy is applied by
 * OkHttp at connection time, and redirects are disabled by the caller.
 */
internal object RemoteEndpointPolicy {

    fun parseHttpsUrl(raw: String): HttpUrl {
        val url = raw.trim().toHttpUrlOrNull()
            ?: throw IllegalArgumentException("Enter a valid HTTPS URL.")
        require(url.isHttps) { "Remote provider and webhook URLs must use HTTPS." }
        require(url.username.isEmpty() && url.password.isEmpty()) {
            "URL credentials are not allowed."
        }
        require(url.encodedQuery == null && url.encodedFragment == null) {
            "URL query strings and fragments are not allowed."
        }
        require(!isLocalHostname(url.host)) {
            "Local and internal network destinations are not allowed."
        }
        return url
    }

    fun guardedDns(systemDns: Dns = Dns.SYSTEM): Dns = object : Dns {
        override fun lookup(hostname: String): List<InetAddress> {
            require(!isLocalHostname(hostname)) {
                "Local and internal network destinations are not allowed."
            }
            val addresses = systemDns.lookup(hostname)
            require(addresses.isNotEmpty()) { "Host did not resolve to an address." }
            addresses.forEach(::requirePublicAddress)
            return addresses
        }
    }

    /** Restrict the sole supported cleartext exception to the device's Ollama loopback. */
    fun parseLocalOllamaUrl(raw: String): HttpUrl {
        val url = raw.trim().toHttpUrlOrNull()
            ?: throw IllegalArgumentException("Enter a valid local Ollama URL.")
        require(url.scheme == "http") { "Local Ollama must use HTTP on loopback only." }
        require(url.host == "localhost") {
            "Local Ollama must use localhost on this device."
        }
        require(url.port == 11434) { "Local Ollama must use port 11434." }
        require(url.username.isEmpty() && url.password.isEmpty() &&
            url.encodedQuery == null && url.encodedFragment == null) {
            "Credentials, query strings, and fragments are not allowed in local Ollama URLs."
        }
        require(url.encodedPath == "/v1" || url.encodedPath.startsWith("/v1/")) {
            "Local Ollama URL must target the /v1 API path."
        }
        return url
    }

    fun guardedLoopbackDns(systemDns: Dns = Dns.SYSTEM): Dns = object : Dns {
        override fun lookup(hostname: String): List<InetAddress> {
            require(hostname == "localhost") {
                "Local Ollama DNS may resolve only localhost."
            }
            val addresses = systemDns.lookup(hostname)
            require(addresses.isNotEmpty() && addresses.all { it.isLoopbackAddress }) {
                "Local Ollama DNS resolved outside the loopback interface."
            }
            return addresses
        }
    }

    private fun isLocalHostname(host: String): Boolean {
        val normalized = host.trimEnd('.').lowercase()
        if (normalized == "localhost" || normalized.endsWith(".localhost")) return true
        if (normalized in BLOCKED_METADATA_HOSTS) return true

        // Block both reserved/local suffixes and their zone apexes. Checking only
        // ".suffix" would leave single-label names such as "internal" resolvable.
        return LOCAL_HOST_ZONES.any { zone ->
            normalized == zone || normalized.endsWith(".$zone")
        }
    }

    private val LOCAL_HOST_ZONES = setOf(
        "local",
        "internal",
        "home.arpa",
        "lan",
        "localdomain"
    )

    private val BLOCKED_METADATA_HOSTS = setOf(
        "metadata",
        "metadata.goog",
        "instance-data"
    )

    private fun requirePublicAddress(address: InetAddress) {
        require(!address.isAnyLocalAddress &&
            !address.isLoopbackAddress &&
            !address.isLinkLocalAddress &&
            !address.isSiteLocalAddress &&
            !address.isMulticastAddress) {
            "Private, local, and reserved network destinations are not allowed."
        }

        val bytes = address.address.map { it.toInt() and 0xff }
        if (address is Inet4Address) {
            val a = bytes[0]
            val b = bytes[1]
            val c = bytes[2]
            val blocked = a == 0 || a == 10 || a == 127 || a >= 224 ||
                (a == 169 && b == 254) ||
                (a == 172 && b in 16..31) ||
                (a == 192 && b == 168) ||
                (a == 100 && b in 64..127) ||
                (a == 192 && b == 0 && c == 0) ||
                (a == 192 && b == 0 && c == 2) ||
                (a == 192 && b == 88 && c == 99) ||
                (a == 198 && b in 18..19) ||
                (a == 198 && b == 51 && c == 100) ||
                (a == 203 && b == 0 && c == 113)
            require(!blocked) {
                "Private, local, and reserved network destinations are not allowed."
            }
            return
        }

        if (address is Inet6Address) {
            val first = bytes[0]
            val second = bytes[1]
            val isUniqueLocal = (first and 0xfe) == 0xfc
            // 2001::/23 is IETF protocol-assignment space (including Teredo and
            // other special-purpose ranges); 3fff::/20 is documentation space.
            val isSpecialPurpose = first == 0x20 && second == 0x01 &&
                (bytes[2] and 0xfe) == 0x00
            val isDocumentation =
                (first == 0x20 && second == 0x01 && bytes[2] == 0x0d && bytes[3] == 0xb8) ||
                    (first == 0x3f && second == 0xff && (bytes[2] and 0xf0) == 0x00)
            val isTransitionRange = first == 0x20 && second == 0x02 ||
                first == 0x20 && second == 0x01 && bytes[2] == 0x00 && bytes[3] == 0x00
            val isGlobalUnicast = first in 0x20..0x3f
            require(isGlobalUnicast && !isUniqueLocal && !isDocumentation &&
                !isSpecialPurpose && !isTransitionRange) {
                "Private, local, and reserved network destinations are not allowed."
            }
        }
    }
}
