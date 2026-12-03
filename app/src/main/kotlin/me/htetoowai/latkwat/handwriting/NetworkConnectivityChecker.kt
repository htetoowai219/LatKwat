package me.htetoowai.latkwat.handwriting

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities

/** Connectivity pre-flight abstraction so download gating can be deterministically unit-tested. */
internal fun interface NetworkConnectivityChecker {
    fun isOnline(): Boolean
}

/** Checks active network transport & internet capability via Android [ConnectivityManager]. */
internal class AndroidNetworkConnectivityChecker(
    context: Context,
) : NetworkConnectivityChecker {

    private val appContext = context.applicationContext

    override fun isOnline(): Boolean {
        val manager = appContext.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
            ?: return false
        return try {
            val network = manager.activeNetwork ?: return false
            val capabilities = manager.getNetworkCapabilities(network) ?: return false
            if (!capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)) {
                return false
            }
            capabilities.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) ||
                capabilities.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) ||
                capabilities.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) ||
                capabilities.hasTransport(NetworkCapabilities.TRANSPORT_VPN)
        } catch (_: SecurityException) {
            false
        }
    }
}
