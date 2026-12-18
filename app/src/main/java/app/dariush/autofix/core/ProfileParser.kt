package app.dariush.autofix.core

import org.json.JSONObject
import java.net.URI
import java.util.Base64

data class ProfileInspection(
    val recognized: Boolean,
    val format: String?,
    val safeSummary: String
)

/**
 * Conservative format recognition only. It does not claim that a profile is
 * complete, reachable, or usable. Never log raw input or credentials.
 */
object ProfileParser {
    private val supportedSchemes = setOf(
        "vless", "vmess", "trojan", "ss", "socks", "socks5", "http", "https"
    )
    private const val MAX_PROFILE_BYTES = 1_048_576

    fun inspect(raw: String): ProfileInspection {
        if (raw.toByteArray(Charsets.UTF_8).size > MAX_PROFILE_BYTES) {
            return ProfileInspection(false, null, "Profile is larger than the 1 MiB safety limit.")
        }
        val input = raw.trim()
        if (input.isEmpty()) return ProfileInspection(false, null, "Paste a profile first.")

        if (input.startsWith("{")) {
            return try {
                val root = JSONObject(input)
                val outbounds = root.optJSONArray("outbounds")
                if (outbounds != null && outbounds.length() > 0) {
                    ProfileInspection(
                        true, "sing-box JSON",
                        "Recognized sing-box JSON with ${outbounds.length()} outbound entries. Deep validation and engine support checks are pending."
                    )
                } else {
                    ProfileInspection(false, "JSON", "No sing-box outbounds array was found.")
                }
            } catch (_: Exception) {
                ProfileInspection(false, "JSON", "Malformed JSON. Input was not saved.")
            }
        }

        if (input.startsWith("http://") || input.startsWith("https://")) {
            return ProfileInspection(
                false, "subscription URL",
                "This looks like a subscription URL. Secure subscription fetching is not implemented yet."
            )
        }

        if (input.startsWith("vmess://", ignoreCase = true)) {
            val encoded = input.substringAfter("://").substringBefore("#").trim()
            val decoded = try {
                String(Base64.getDecoder().decode(encoded), Charsets.UTF_8)
            } catch (_: IllegalArgumentException) {
                try { String(Base64.getUrlDecoder().decode(encoded), Charsets.UTF_8) }
                catch (_: IllegalArgumentException) { "" }
            }
            return try {
                val vmess = JSONObject(decoded)
                val host = vmess.optString("add", vmess.optString("address", ""))
                val port = vmess.optInt("port", 0)
                val id = vmess.optString("id", "")
                if (host.isNotBlank() && port in 1..65535 && id.isNotBlank()) {
                    ProfileInspection(true, "vmess", "Recognized VMess profile structure. Conversion and connection support are checked separately.")
                } else {
                    ProfileInspection(false, "vmess", "VMess profile is missing required server fields.")
                }
            } catch (_: Exception) {
                ProfileInspection(false, "vmess", "VMess payload is not valid Base64 JSON.")
            }
        }

        return try {
            val uri = URI(input)
            val scheme = uri.scheme?.lowercase()
            if (scheme != null && scheme in supportedSchemes && !uri.host.isNullOrBlank()) {
                ProfileInspection(
                    true, scheme,
                    "Recognized $scheme URI syntax. Full protocol validation and connection tests are pending."
                )
            } else {
                ProfileInspection(false, null, "Unsupported or incomplete profile format.")
            }
        } catch (_: Exception) {
            ProfileInspection(false, null, "Profile syntax could not be recognized. Input was not saved.")
        }
    }
}
