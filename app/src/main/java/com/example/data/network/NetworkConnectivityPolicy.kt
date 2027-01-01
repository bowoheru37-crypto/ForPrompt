package com.example.data.network

import android.net.NetworkCapabilities

/** Retry cloud outbox work only when Android confirms the default network has internet access. */
internal object NetworkConnectivityPolicy {
    fun isValidatedInternet(capabilities: NetworkCapabilities?): Boolean =
        capabilities != null && isValidatedInternet(
            hasInternet = capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET),
            isValidated = capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
        )

    internal fun isValidatedInternet(hasInternet: Boolean, isValidated: Boolean): Boolean =
        hasInternet && isValidated
}
