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
            ?: return Result(false, "unknown", "اطلاعات شبکه فیزیکی در دسترس نیست؛ حالت فقط IPv4 انتخاب شد.")
        val active = manager.activeNetwork
        val candidates = manager.allNetworks.mapNotNull { network ->
            val capabilities = manager.getNetworkCapabilities(network) ?: return@mapNotNull null
            if (capabilities.hasTransport(NetworkCapabilities.TRANSPORT_VPN) ||
                !capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)) return@mapNotNull null
            val properties = manager.getLinkProperties(network) ?: return@mapNotNull null
            Triple(network, capabilities, properties)
        }.sortedByDescending { it.first == active }

        val selected = candidates.firstOrNull()
            ?: return Result(false, "offline", "شبکه فیزیکی دارای اینترنت پیدا نشد؛ حالت فقط IPv4 به‌عنوان پیش‌فرض امن انتخاب شد.")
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
            "شبکه فیزیکی $type دارای IPv6 عمومی است؛ مسیریابی دوگانه فعال می‌شود."
        } else {
            "شبکه فیزیکی $type فاقد IPv6 عمومی است؛ مسیرهای IPv6 غیرفعال و حالت فقط IPv4 فعال می‌شود."
        }
        return Result(hasPublicIpv6, type, detail)
    }
}
