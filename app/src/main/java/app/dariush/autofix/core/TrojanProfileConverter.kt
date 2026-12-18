package app.dariush.autofix.core

import org.json.JSONArray
import org.json.JSONObject
import java.net.URI
import java.net.URLDecoder
import java.nio.charset.StandardCharsets

/** Conservative Trojan URI converter. Credentials are never included in errors. */
object TrojanProfileConverter {
    data class Result(val success: Boolean, val config: String? = null, val safeMessage: String)

    fun convert(raw: String): Result {
        val line = raw.lineSequence().map(String::trim)
            .firstOrNull { it.startsWith("trojan://", ignoreCase = true) }
            ?: return Result(false, safeMessage = "A Trojan link is required.")
        if (line.length > MAX_URI_LENGTH) return Result(false, safeMessage = "The Trojan link is too long.")
        return try {
            val uri = URI(line)
            val password = uri.rawUserInfo?.let(::decode)?.takeIf(String::isNotEmpty)
                ?: return Result(false, safeMessage = "Trojan password is missing.")
            val host = uri.host?.takeIf(String::isNotBlank)
                ?: return Result(false, safeMessage = "Trojan server address is missing or invalid.")
            if (host == "0.0.0.0" || host == "::") return Result(false, safeMessage = "Trojan server address is unspecified.")
            val port = uri.port
            if (port !in 1..65535) return Result(false, safeMessage = "Trojan server port is missing or invalid.")
            val params = parseQuery(uri.rawQuery.orEmpty())
            val security = params["security"]?.lowercase() ?: "tls"
            if (security != "tls") return Result(false, safeMessage = "Only Trojan links with TLS security are supported.")
            val network = (params["type"] ?: "tcp").lowercase()
            if (network !in setOf("tcp", "ws")) return Result(false, safeMessage = "Only Trojan TCP and WebSocket transports are supported.")
            val outbound = JSONObject()
                .put("type", "trojan").put("tag", "proxy")
                .put("server", host).put("server_port", port).put("password", password)
                .put("tls", JSONObject().put("enabled", true)
                    .put("server_name", params["sni"]?.takeIf(String::isNotBlank) ?: host))
            params["fp"]?.takeIf(String::isNotBlank)?.let {
                outbound.getJSONObject("tls").put("utls", JSONObject().put("enabled", true).put("fingerprint", it))
            }
            params["alpn"]?.takeIf(String::isNotBlank)?.let {
                outbound.getJSONObject("tls").put("alpn", JSONArray(it.split(',').map(String::trim).filter(String::isNotEmpty)))
            }
            if (network == "ws") {
                val transport = JSONObject().put("type", "ws")
                    .put("path", params["path"]?.takeIf(String::isNotBlank) ?: "/")
                params["host"]?.takeIf(String::isNotBlank)?.let {
                    transport.put("headers", JSONObject().put("Host", it))
                }
                outbound.put("transport", transport)
            }
            Result(true, fullTunnel(outbound), "Trojan profile converted. Validate it with sing-box before starting the VPN.")
        } catch (_: Exception) {
            Result(false, safeMessage = "Trojan link could not be parsed safely.")
        }
    }

    private fun fullTunnel(outbound: JSONObject): String {
        val tun = JSONObject().put("type", "tun").put("tag", "tun-in")
            .put("interface_name", "dariush-tun")
            .put("address", JSONArray(listOf("172.19.0.1/30", "fdfe:dcba:9876::1/126")))
            .put("mtu", 1400).put("auto_route", true).put("strict_route", true)
        return JSONObject().put("log", JSONObject().put("level", "warn"))
            .put("inbounds", JSONArray().put(tun))
            .put("outbounds", JSONArray().put(outbound)
                .put(JSONObject().put("type", "direct").put("tag", "direct"))
                .put(JSONObject().put("type", "block").put("tag", "block")))
            .put("route", JSONObject().put("auto_detect_interface", true).put("final", "proxy"))
            .toString()
    }

    private fun parseQuery(raw: String): Map<String, String> = if (raw.isBlank()) emptyMap() else
        raw.split('&').mapNotNull { item ->
            if (item.isBlank()) return@mapNotNull null
            val pair = item.split('=', limit = 2)
            decode(pair[0]).lowercase() to if (pair.size == 2) decode(pair[1]) else ""
        }.toMap()

    private fun decode(value: String): String =
        URLDecoder.decode(value.replace("+", "%2B"), StandardCharsets.UTF_8.name())

    private const val MAX_URI_LENGTH = 16_384
}
