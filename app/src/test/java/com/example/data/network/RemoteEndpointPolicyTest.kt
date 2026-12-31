package com.example.data.network

import java.net.InetAddress
import java.net.Inet6Address
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class RemoteEndpointPolicyTest {

    private fun fixedDns(address: String): okhttp3.Dns = object : okhttp3.Dns {
        override fun lookup(hostname: String): List<InetAddress> =
            listOf(InetAddress.getByName(address))
    }


    @Test
    fun acceptsHttpsPublicHostSyntax() {
        val url = RemoteEndpointPolicy.parseHttpsUrl("https://api.example-provider.com/v1/")
        assertEquals("https", url.scheme)
        assertEquals("api.example-provider.com", url.host)
    }

    @Test
    fun rejectsPlainHttp() {
        assertThrows(IllegalArgumentException::class.java) {
            RemoteEndpointPolicy.parseHttpsUrl("http://api.example-provider.com")
        }
    }

    @Test
    fun rejectsEmbeddedCredentialsAndQueryStrings() {
        assertThrows(IllegalArgumentException::class.java) {
            RemoteEndpointPolicy.parseHttpsUrl("https://user:secret@example-provider.com/v1")
        }
        assertThrows(IllegalArgumentException::class.java) {
            RemoteEndpointPolicy.parseHttpsUrl("https://example-provider.com/v1?token=secret")
        }
    }

    @Test
    fun rejectsLocalHostNamesAndPrivateAddressRanges() {
        assertThrows(IllegalArgumentException::class.java) {
            RemoteEndpointPolicy.parseHttpsUrl("https://localhost/hook")
        }
        assertThrows(IllegalArgumentException::class.java) {
            RemoteEndpointPolicy.parseHttpsUrl("https://service.internal/hook")
        }
        val dns = RemoteEndpointPolicy.guardedDns(fixedDns("192.168.1.10"))
        assertThrows(IllegalArgumentException::class.java) {
            dns.lookup("public-looking.example")
        }
    }

    @Test
    fun rejectsLoopbackAndLinkLocalDnsAnswers() {
        val loopbackDns = RemoteEndpointPolicy.guardedDns(fixedDns("127.0.0.1"))
        val linkLocalDns = RemoteEndpointPolicy.guardedDns(fixedDns("169.254.169.254"))
        assertThrows(IllegalArgumentException::class.java) { loopbackDns.lookup("host.example") }
        assertThrows(IllegalArgumentException::class.java) { linkLocalDns.lookup("host.example") }
    }
    @Test
    fun rejectsReservedIpv6SpecialPurposeAndDocumentationRanges() {
        val reservedIetfDns = RemoteEndpointPolicy.guardedDns(fixedDns("2001:0001::1"))
        val documentationDns = RemoteEndpointPolicy.guardedDns(fixedDns("3fff:0001::1"))
        val rfc3849Dns = RemoteEndpointPolicy.guardedDns(fixedDns("2001:db8::1"))
        val publicDns = RemoteEndpointPolicy.guardedDns(fixedDns("2606:4700:4700::1111"))

        assertThrows(IllegalArgumentException::class.java) {
            reservedIetfDns.lookup("reserved.example")
        }
        assertThrows(IllegalArgumentException::class.java) {
            documentationDns.lookup("documentation.example")
        }
        assertThrows(IllegalArgumentException::class.java) {
            rfc3849Dns.lookup("rfc3849.example")
        }
        assertEquals(1, publicDns.lookup("public.example").size)
    }

    @Test
    fun acceptsOnlyTheExactLocalOllamaLoopbackTemplate() {
        val url = RemoteEndpointPolicy.parseLocalOllamaUrl("http://localhost:11434/v1")
        assertEquals("http", url.scheme)
        assertEquals(11434, url.port)
        assertEquals("/v1", url.encodedPath)
        assertThrows(IllegalArgumentException::class.java) {
            RemoteEndpointPolicy.parseLocalOllamaUrl("http://192.168.1.20:11434/v1")
        }
        assertThrows(IllegalArgumentException::class.java) {
            RemoteEndpointPolicy.parseLocalOllamaUrl("http://127.0.0.1:11434/v1")
        }
        assertThrows(IllegalArgumentException::class.java) {
            RemoteEndpointPolicy.parseLocalOllamaUrl("http://127.0.0.1:11435/v1")
        }
        assertThrows(IllegalArgumentException::class.java) {
            RemoteEndpointPolicy.parseLocalOllamaUrl("http://example.com/v1")
        }
    }

    @Test
    fun loopbackDnsRejectsNonLoopbackResolution() {
        val accepted = RemoteEndpointPolicy.guardedLoopbackDns(fixedDns("127.0.0.1"))
        val rejected = RemoteEndpointPolicy.guardedLoopbackDns(fixedDns("10.0.0.8"))
        assertEquals(1, accepted.lookup("localhost").size)
        assertThrows(IllegalArgumentException::class.java) { rejected.lookup("127.0.0.1") }
        assertThrows(IllegalArgumentException::class.java) {
            RemoteEndpointPolicy.guardedLoopbackDns(fixedDns("127.0.0.1")).lookup("attacker.example")
        }
    }


    @Test
    fun rejectsMixedDnsAnswersWhenAnyAddressIsNotPublic() {
        val mixedDns = object : okhttp3.Dns {
            override fun lookup(hostname: String): List<InetAddress> = listOf(
                InetAddress.getByName("2606:4700:4700::1111"),
                InetAddress.getByName("10.0.0.8")
            )
        }
        assertThrows(IllegalArgumentException::class.java) {
            RemoteEndpointPolicy.guardedDns(mixedDns).lookup("mixed.example")
        }
    }

    @Test
    fun rejectsEmptyDnsAnswers() {
        val emptyDns = object : okhttp3.Dns {
            override fun lookup(hostname: String): List<InetAddress> = emptyList()
        }
        assertThrows(IllegalArgumentException::class.java) {
            RemoteEndpointPolicy.guardedDns(emptyDns).lookup("empty.example")
        }
    }

    @Test
    fun rejectsAdditionalIpv4SpecialPurposeRanges() {
        listOf(
            "0.1.2.3",
            "100.64.0.1",
            "192.0.2.1",
            "198.18.0.1",
            "198.51.100.1",
            "203.0.113.1",
            "240.0.0.1"
        ).forEach { address ->
            assertThrows("Expected $address to be rejected", IllegalArgumentException::class.java) {
                RemoteEndpointPolicy.guardedDns(fixedDns(address)).lookup("special.example")
            }
        }
    }

    @Test
    fun rejectsIpv6UniqueLocalAndTransitionRanges() {
        listOf("fc00::1", "fd12:3456:789a::1", "2002:c000:0201::1").forEach { address ->
            assertThrows("Expected $address to be rejected", IllegalArgumentException::class.java) {
                RemoteEndpointPolicy.guardedDns(fixedDns(address)).lookup("special-v6.example")
            }
        }
    }

    @Test
    fun rejectsReservedLocalZoneApexesAndSubdomains() {
        listOf("local", "internal", "home.arpa", "lan", "localdomain").forEach { zone ->
            listOf("https://$zone/hook", "https://service.$zone/hook").forEach { url ->
                assertThrows("Expected $url to be rejected", IllegalArgumentException::class.java) {
                    RemoteEndpointPolicy.parseHttpsUrl(url)
                }
            }
            assertThrows("Expected DNS lookup for $zone to be rejected", IllegalArgumentException::class.java) {
                RemoteEndpointPolicy.guardedDns(fixedDns("2606:4700:4700::1111")).lookup(zone)
            }
        }
    }

    @Test
    fun rejectsCloudMetadataHostAliases() {
        listOf("metadata", "metadata.goog", "instance-data").forEach { host ->
            assertThrows("Expected metadata alias $host to be rejected", IllegalArgumentException::class.java) {
                RemoteEndpointPolicy.parseHttpsUrl("https://$host/hook")
            }
        }
    }

    @Test
    fun rejectsLocalhostSubdomainsAndTrailingDotVariants() {
        listOf("https://localhost./hook", "https://api.localhost/hook", "https://printer.local/hook").forEach { url ->
            assertThrows("Expected $url to be rejected", IllegalArgumentException::class.java) {
                RemoteEndpointPolicy.parseHttpsUrl(url)
            }
        }
    }

    @Test
    fun rejectsDnsRebindingWhenASecondLookupReturnsPrivateAddress() {
        var lookupCount = 0
        val rebindingDns = object : okhttp3.Dns {
            override fun lookup(hostname: String): List<InetAddress> {
                lookupCount++
                return if (lookupCount == 1) {
                    listOf(InetAddress.getByName("2606:4700:4700::1111"))
                } else {
                    listOf(InetAddress.getByName("10.0.0.8"))
                }
            }
        }
        val guarded = RemoteEndpointPolicy.guardedDns(rebindingDns)

        assertEquals(1, guarded.lookup("rebind.example").size)
        assertThrows(IllegalArgumentException::class.java) {
            guarded.lookup("rebind.example")
        }
        assertEquals(2, lookupCount)
    }

    @Test
    fun rejectsIpv4MappedIpv6LoopbackAddress() {
        val mappedLoopback = Inet6Address.getByAddress(
            null,
            byteArrayOf(0, 0, 0, 0, 0, 0, 0, 0, 0, 0, -1, -1, 127, 0, 0, 1),
            -1
        )
        val mappedDns = object : okhttp3.Dns {
            override fun lookup(hostname: String): List<InetAddress> = listOf(mappedLoopback)
        }

        assertThrows(IllegalArgumentException::class.java) {
            RemoteEndpointPolicy.guardedDns(mappedDns).lookup("mapped-loopback.example")
        }
    }

}
