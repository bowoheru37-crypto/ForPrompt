package com.example.data.network

import java.net.InetAddress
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
}
