package com.example.data.network

import android.net.NetworkCapabilities
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class NetworkConnectivityPolicyTest {

    @Test
    fun requiresBothInternetAndValidatedCapabilities() {
        assertFalse(NetworkConnectivityPolicy.isValidatedInternet(null))

        val internetOnly = NetworkCapabilities.Builder()
            .addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
            .build()
        assertFalse(NetworkConnectivityPolicy.isValidatedInternet(internetOnly))

        val validatedOnly = NetworkCapabilities.Builder()
            .addCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
            .build()
        assertFalse(NetworkConnectivityPolicy.isValidatedInternet(validatedOnly))

        val validatedInternet = NetworkCapabilities.Builder()
            .addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
            .addCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
            .build()
        assertTrue(NetworkConnectivityPolicy.isValidatedInternet(validatedInternet))
    }
}
