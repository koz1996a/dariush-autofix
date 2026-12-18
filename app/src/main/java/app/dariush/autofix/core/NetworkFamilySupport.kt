package app.dariush.autofix.core

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import java.net.Inet6Address

/** Detects public IPv6 on a physical internet network, ignoring VPN ULA addresses. */
object NetworkFamilySupport {
    data class Result(val supportsIpv6: Boolean, val networkType: String, val detail: String)

    fun detect(context: Context): Result {
        val manager = context.getSystemService(ConnectivityManager::class.java)
            ?: return Result(false, "unknown", "Physical network information unavailable; using IPv4-only routing.")
        val active = manager.activeNetwork
        val candidates = manager.allNetworks.mapNotNull { network ->
            val capabilities = manager.getNetworkCapabilities(network) ?: return@mapNotNull null
            if (capabilities.hasTransport(NetworkCapabilities.TRANSPORT_VPN) ||
                !capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)) return@mapNotNull null
            val properties = manager.getLinkProperties(network) ?: return@mapNotNull null
            Triple(network, capabilities, properties)
        }.sortedByDescending { it.first == active }

        val selected = candidates.firstOrNull()
            ?: return Result(false, "offline", "No physical internet network detected; using IPv4-only routing.")
        val (_, capabilities, properties) = selected
        val hasPublicIpv6 = properties.linkAddresses.any { link ->
            val address = link.address as? Inet6Address ?: return@any false
            val first = address.address[0].toInt() and 0xff
            !address.isAnyLocalAddress && !address.isLoopbackAddress &&
                !address.isLinkLocalAddress && !address.isSiteLocalAddress &&
                !address.isMulticastAddress && first !in 0xfc..0xfd
        }
        val type = when {
            capabilities.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> "cellular"
            capabilities.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> "wifi"
            capabilities.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) -> "ethernet"
            else -> "other"
        }
        val detail = if (hasPublicIpv6) {
            "Physical $type network has public IPv6; dual-stack routing enabled."
        } else {
            "Physical $type network has no public IPv6; IPv6 routes disabled and IPv4-only routing enabled."
        }
        return Result(hasPublicIpv6, type, detail)
    }
}
