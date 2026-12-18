package app.dariush.autofix.core

import org.json.JSONArray
import org.json.JSONObject
import java.net.URI
import java.net.URLDecoder
import java.nio.charset.StandardCharsets

/**
 * Converts a single VLESS share URI into a minimal sing-box JSON profile.
 * Only explicitly supported URI features are emitted; unknown transports fail closed.
 */
object VlessProfileConverter {
    data class Result(val success: Boolean, val config: String? = null, val safeMessage: String)

    fun convert(raw: String): Result {
        // A pasted subscription may contain many URI lines (often alternating
        // VLESS and Trojan endpoints). This converter handles one VLESS profile,
        // so select the first complete VLESS line instead of concatenating profiles.
        // For a single URI wrapped by a clipboard, retain the legacy whitespace cleanup.
        val lines = raw.lineSequence().map(String::trim).filter(String::isNotEmpty).toList()
        val uriStart = Regex("^[a-z][a-z0-9+.-]*://", RegexOption.IGNORE_CASE)
        val vlessIndexes = lines.indices.filter { lines[it].startsWith("vless://", ignoreCase = true) }
        val selectedFromBatch = vlessIndexes.size > 1
        val firstVlessIndex = vlessIndexes.firstOrNull()
        // A clipboard may wrap one long URI over several physical lines. Join
        // continuation lines, but stop when the next URI scheme starts.
        val candidate = if (firstVlessIndex != null) {
            lines.drop(firstVlessIndex)
                .mapIndexed { index, line -> index to line }
                .takeWhile { (index, line) -> index == 0 || !uriStart.containsMatchIn(line) }
                .joinToString("") { it.second }
        } else {
            lines.firstOrNull() ?: raw
        }
        val input = candidate.filterNot { it.isWhitespace() }
        val vlessCount = vlessIndexes.size
        if (!input.startsWith("vless://", ignoreCase = true)) {
            return Result(false, safeMessage = "A VLESS URI is required. Trojan and other URI schemes are not yet converted.")
        }
        if (input.length > MAX_URI_LENGTH) {
            return Result(false, safeMessage = "The VLESS link is too long to process safely.")
        }
        return try {
            val uri = URI(input)
            val uuid = uri.rawUserInfo?.let(::decode)?.takeIf { it.isNotBlank() }
                ?: return Result(false, safeMessage = "The VLESS link has no UUID.")
            if (!UUID_PATTERN.matches(uuid)) {
                return Result(false, safeMessage = "The VLESS UUID is malformed.")
            }
            val host = uri.host?.takeIf { it.isNotBlank() }
                ?: return Result(false, safeMessage = "The VLESS server address is missing or malformed.")
            if (host == "0.0.0.0" || host == "::" || host == "0:0:0:0:0:0:0:0") {
                return Result(false, safeMessage = "The VLESS server address is an unspecified address, not a reachable server.")
            }
            val port = uri.port
            if (port !in 1..65535) return Result(false, safeMessage = "The VLESS server port is missing or invalid.")

            val params = parseQuery(uri.rawQuery.orEmpty())
            val security = params["security"]?.lowercase() ?: "none"
            if (security !in setOf("none", "tls", "reality")) {
                return Result(false, safeMessage = "This VLESS security mode is not supported.")
            }
            val network = (params["type"] ?: "tcp").lowercase()
            if (network !in setOf("tcp", "ws")) {
                return Result(false, safeMessage = "Only VLESS TCP and WebSocket transports are currently supported.")
            }
            if (params["encryption"]?.let { it != "none" } == true) {
                return Result(false, safeMessage = "Unsupported VLESS encryption setting.")
            }

            val outbound = JSONObject()
                .put("type", "vless")
                .put("tag", "proxy")
                .put("server", host)
                .put("server_port", port)
                .put("uuid", uuid)

            params["flow"]?.takeIf { it.isNotBlank() }?.let { outbound.put("flow", it) }

            if (security == "tls" || security == "reality") {
                val serverName = params["sni"]?.takeIf { it.isNotBlank() }
                    ?: params["servername"]?.takeIf { it.isNotBlank() }
                    ?: host
                val tls = JSONObject().put("enabled", true).put("server_name", serverName)
                params["alpn"]?.takeIf { it.isNotBlank() }?.let {
                    tls.put("alpn", JSONArray(it.split(',').map(String::trim).filter(String::isNotEmpty)))
                }
                params["fp"]?.takeIf { it.isNotBlank() }?.let {
                    tls.put("utls", JSONObject().put("enabled", true).put("fingerprint", it))
                }
                if (security == "reality") {
                    val publicKey = params["pbk"]?.takeIf { it.isNotBlank() }
                        ?: return Result(false, safeMessage = "Reality security requires a public key (pbk).")
                    val shortId = params["sid"] ?: ""
                    tls.put("reality", JSONObject()
                        .put("enabled", true)
                        .put("public_key", publicKey)
                        .put("short_id", shortId))
                    if (!tls.has("utls")) tls.put("utls", JSONObject().put("enabled", true).put("fingerprint", "chrome"))
                }
                outbound.put("tls", tls)
            }

            if (network == "ws") {
                val transport = JSONObject()
                    .put("type", "ws")
                    .put("path", params["path"]?.takeIf { it.isNotBlank() } ?: "/")
                val wsHost = params["host"]?.takeIf { it.isNotBlank() }
                if (wsHost != null) {
                    transport.put("headers", JSONObject().put("Host", wsHost))
                }
                outbound.put("transport", transport)
            }

            val tun = JSONObject()
                .put("type", "tun")
                .put("tag", "tun-in")
                .put("interface_name", "dariush-tun")
                .put("address", JSONArray(listOf("172.19.0.1/30", "fdfe:dcba:9876::1/126")))
                .put("mtu", 1400)
                .put("auto_route", true)
                .put("strict_route", true)

            val root = JSONObject()
                .put("log", JSONObject().put("level", "warn"))
                .put("inbounds", JSONArray().put(tun))
                .put("outbounds", JSONArray()
                    .put(outbound)
                    .put(JSONObject().put("type", "direct").put("tag", "direct"))
                    .put(JSONObject().put("type", "block").put("tag", "block")))
                .put("route", JSONObject()
                    .put("auto_detect_interface", true)
                    .put("final", "proxy"))

            val message = if (selectedFromBatch) {
                "Selected the first VLESS profile from ${vlessCount} VLESS entries. Other profiles and Trojan entries were not selected. Validate before starting the VPN."
            } else {
                "VLESS link converted to sing-box JSON. Validate it before starting the VPN."
            }
            Result(true, root.toString(), message)
        } catch (_: Exception) {
            Result(false, safeMessage = "The VLESS link could not be parsed. Check that the complete URI was copied.")
        }
    }

    private fun parseQuery(raw: String): Map<String, String> {
        if (raw.isBlank()) return emptyMap()
        return raw.split('&').mapNotNull { item ->
            if (item.isBlank()) return@mapNotNull null
            val split = item.split('=', limit = 2)
            val key = decode(split[0]).lowercase()
            val value = if (split.size == 2) decode(split[1]) else ""
            key to value
        }.toMap()
    }

    private fun decode(value: String): String =
        URLDecoder.decode(value.replace("+", "%2B"), StandardCharsets.UTF_8.name())

    private const val MAX_URI_LENGTH = 16_384
    private val UUID_PATTERN = Regex("(?i)^[0-9a-f]{8}-[0-9a-f]{4}-[1-8][0-9a-f]{3}-[89ab][0-9a-f]{3}-[0-9a-f]{12}$")
}
