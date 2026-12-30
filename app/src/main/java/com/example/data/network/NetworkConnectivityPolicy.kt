package com.example.data.network

import android.net.NetworkCapabilities

/** Retry cloud outbox work only when Android confirms the default network has internet access. */
internal object NetworkConnectivityPolicy {
    fun isValidatedInternet(capabilities: NetworkCapabilities?): Boolean =
        capabilities?.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) == true &&
            capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
}
