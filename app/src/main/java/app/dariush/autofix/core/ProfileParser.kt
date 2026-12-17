package app.dariush.autofix.core

import org.json.JSONObject
import java.net.URI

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

    fun inspect(raw: String): ProfileInspection {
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
