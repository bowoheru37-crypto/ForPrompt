package com.example.data.network

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class NetworkConnectivityPolicyTest {

    @Test
    fun requiresBothInternetAndValidatedCapabilities() {
        assertFalse(NetworkConnectivityPolicy.isValidatedInternet(hasInternet = false, isValidated = false))
        assertFalse(NetworkConnectivityPolicy.isValidatedInternet(hasInternet = true, isValidated = false))
        assertFalse(NetworkConnectivityPolicy.isValidatedInternet(hasInternet = false, isValidated = true))
        assertTrue(NetworkConnectivityPolicy.isValidatedInternet(hasInternet = true, isValidated = true))
    }
}
