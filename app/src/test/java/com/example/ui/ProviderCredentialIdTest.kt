package com.example.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class ProviderCredentialIdTest {

    @Test
    fun connectorCredentialsAreDeterministicAndIndependentOfProviderDisplayName() {
        val firstConnector = "2d8f5f9a6f0d40f6a31e5b2d3f59b0ad"
        val secondConnector = "9a4f1620e37b4fc8baf71e01f2a036d8"

        val first = ForgeViewModel.providerCredentialId(firstConnector)
        val second = ForgeViewModel.providerCredentialId(secondConnector)

        assertEquals(first, ForgeViewModel.providerCredentialId(firstConnector))
        assertNotEquals(first, second)
        assertTrue(first.startsWith("provider_"))
        assertTrue(first.matches(Regex("provider_[a-f0-9]{64}")))
    }

    @Test
    fun connectorIdsThatDifferOnlyByCaseDoNotShareCredentialSlots() {
        val upper = ForgeViewModel.providerCredentialId("AbCdEf0123456789")
        val lower = ForgeViewModel.providerCredentialId("abcdef0123456789")

        assertNotEquals(upper, lower)
    }

    @Test
    fun blankAndOversizedConnectorIdsAreRejected() {
        assertThrows(IllegalArgumentException::class.java) {
            ForgeViewModel.providerCredentialId(" ")
        }
        assertThrows(IllegalArgumentException::class.java) {
            ForgeViewModel.providerCredentialId("x".repeat(121))
        }
    }
}
