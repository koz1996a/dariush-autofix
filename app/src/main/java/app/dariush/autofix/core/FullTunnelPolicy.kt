package app.dariush.autofix.core

import org.json.JSONArray
import org.json.JSONObject

/**
 * Applies the app's full-device routing policy to a sing-box JSON configuration.
 *
 * This is a configuration transformation only. It does not start a VPN and
 * must never be treated as proof that a tunnel is active.
 */
object FullTunnelPolicy {
    private val ipv4Routes = listOf("0.0.0.0/0")
    private val dualStackRoutes = listOf("0.0.0.0/0", "::/0")

    data class Result(
        val applied: Boolean,
        val config: String? = null,
        val safeMessage: String
    )

    fun apply(rawConfig: String, supportsIpv6: Boolean = true): Result {
        if (rawConfig.toByteArray(Charsets.UTF_8).size > 1_048_576) {
            return Result(false, safeMessage = "Configuration exceeds the 1 MiB safety limit.")
        }

        return try {
            val root = JSONObject(rawConfig)
            val inbounds = root.optJSONArray("inbounds")
                ?: return Result(false, safeMessage = "No inbounds array was found.")

            val tunIndexes = (0 until inbounds.length()).filter { index ->
                inbounds.optJSONObject(index)?.optString("type") == "tun"
            }
            if (tunIndexes.size != 1) {
                return Result(
                    false,
                    safeMessage = if (tunIndexes.isEmpty()) {
                        "A sing-box TUN inbound is required before full-device routing can be enabled."
                    } else {
                        "Multiple TUN inbounds are ambiguous; no changes were made."
                    }
                )
            }

            val tun = inbounds.getJSONObject(tunIndexes.single())
            tun.put("auto_route", true)
            tun.put("strict_route", true)
            val routes = if (supportsIpv6) dualStackRoutes else ipv4Routes
            if (supportsIpv6) {
                tun.put("route_address", JSONArray(routes))
            } else {
                val addresses = tun.optJSONArray("address") ?: JSONArray()
                val ipv4Addresses = JSONArray()
                for (index in 0 until addresses.length()) {
                    val address = addresses.optString(index)
                    if (address.isNotBlank() && !address.contains(":")) ipv4Addresses.put(address)
                }
                if (ipv4Addresses.length() == 0) {
                    return Result(false, safeMessage = "The TUN profile has no IPv4 interface address; IPv4-only routing cannot be applied.")
                }
                tun.put("address", ipv4Addresses)
                tun.put("route_address", JSONArray(routes))
            }

            // Full-device mode must not retain app-based split-tunnel filters
            // or explicit route exclusions from an imported profile.
            tun.remove("route_exclude_address")
            tun.remove("route_exclude_address_set")
            tun.remove("route_address_set")
            tun.put("include_package", JSONArray())
            tun.put("exclude_package", JSONArray())

            Result(
                true,
                root.toString(),
                if (supportsIpv6) {
                    "Full-device IPv4 and IPv6 routes configured. This configuration has not been started or connectivity-tested."
                } else {
                    "IPv4-only full-device routing configured because the physical network has no public IPv6. This configuration has not been started or connectivity-tested."
                }
            )
        } catch (_: Exception) {
            Result(false, safeMessage = "Invalid sing-box JSON. No changes were made.")
        }
    }
}
