package app.dariush.autofix.core

import org.json.JSONArray
import org.json.JSONObject
import java.net.URI
import java.net.URLDecoder
import java.nio.charset.StandardCharsets
import java.util.Base64

/** Converts common SIP002 Shadowsocks links without silently dropping plugin options. */
object ShadowsocksProfileConverter {
    data class Result(val success: Boolean, val config: String? = null, val safeMessage: String)

    fun convert(raw: String): Result {
        val line = raw.lineSequence().map(String::trim)
            .firstOrNull { it.startsWith("ss://", ignoreCase = true) }
            ?: return Result(false, safeMessage = "A Shadowsocks link is required.")
        if (line.length > MAX_URI_LENGTH) return Result(false, safeMessage = "The Shadowsocks link is too long.")
        return try {
            val uri = parseUri(line) ?: return Result(false, safeMessage = "Shadowsocks link format is invalid.")
            val host = uri.host?.takeIf(String::isNotBlank)
                ?: return Result(false, safeMessage = "Shadowsocks server address is missing or invalid.")
            if (host == "0.0.0.0" || host == "::") return Result(false, safeMessage = "Shadowsocks server address is unspecified.")
            val port = uri.port
            if (port !in 1..65535) return Result(false, safeMessage = "Shadowsocks server port is missing or invalid.")
            val query = parseQuery(uri.rawQuery.orEmpty())
            if (query.containsKey("plugin")) return Result(false, safeMessage = "Shadowsocks plugin links are not supported yet; plugin settings were not discarded.")
            val userInfo = uri.rawUserInfo?.let(::decode)
                ?: return Result(false, safeMessage = "Shadowsocks method and password are missing.")
            val method: String
            val password: String
            val separator = userInfo.indexOf(':')
            if (separator <= 0 || separator == userInfo.lastIndex) {
                return Result(false, safeMessage = "Shadowsocks method or password is missing.")
            }
            method = userInfo.substring(0, separator).lowercase()
            password = userInfo.substring(separator + 1)
            if (method !in SUPPORTED_METHODS) return Result(false, safeMessage = "This Shadowsocks encryption method is not supported.")
            if (password.isBlank()) return Result(false, safeMessage = "Shadowsocks password is empty.")
            val outbound = JSONObject().put("type", "shadowsocks").put("tag", "proxy")
                .put("server", host).put("server_port", port)
                .put("method", method).put("password", password)
            Result(true, fullTunnel(outbound), "Shadowsocks profile converted. Validate it with sing-box before starting the VPN.")
        } catch (_: Exception) {
            Result(false, safeMessage = "Shadowsocks link could not be parsed safely.")
        }
    }

    private fun parseUri(line: String): URI? {
        val body = line.substringAfter("://")
        val fragmentFree = body.substringBefore('#')
        val query = fragmentFree.substringAfter('?', "")
        val authorityPart = fragmentFree.substringBefore('?')
        val at = authorityPart.lastIndexOf('@')
        if (at >= 0) {
            val encodedUserInfo = authorityPart.substring(0, at)
            val hostPort = authorityPart.substring(at + 1)
            val decodedUserInfo = if (encodedUserInfo.contains(':')) decode(encodedUserInfo)
                else decodeBase64(encodedUserInfo) ?: return null
            if (!decodedUserInfo.contains(':')) return null
            val normalized = "ss://" + encodeUserInfo(decodedUserInfo) + "@" + hostPort +
                (if (query.isNotEmpty()) "?$query" else "")
            return try { URI(normalized) } catch (_: Exception) { null }
        }
        // Legacy SIP002 form: ss://BASE64(method:password@host:port)
        val decoded = decodeBase64(authorityPart) ?: return null
        if (!decoded.substringBefore('@').contains(':') || !decoded.contains('@')) return null
        return try {
            URI("ss://$decoded" + (if (query.isNotEmpty()) "?$query" else ""))
        } catch (_: Exception) { null }
    }

    private fun encodeUserInfo(value: String): String = java.net.URLEncoder
        .encode(value, StandardCharsets.UTF_8.name()).replace("+", "%20").replace("%3A", ":")

    private fun decodeBase64(value: String): String? {
        val normalized = value.replace('-', '+').replace('_', '/')
        val padded = normalized + "=".repeat((4 - normalized.length % 4) % 4)
        val bytes = try { Base64.getDecoder().decode(padded) } catch (_: Exception) { return null }
        return try {
            Charsets.UTF_8.newDecoder()
                .onMalformedInput(java.nio.charset.CodingErrorAction.REPORT)
                .decode(java.nio.ByteBuffer.wrap(bytes)).toString()
        } catch (_: Exception) { null }
    }

    private fun decode(value: String): String =
        URLDecoder.decode(value.replace("+", "%2B"), StandardCharsets.UTF_8.name())

    private fun parseQuery(raw: String): Map<String, String> = if (raw.isBlank()) emptyMap() else
        raw.split('&').mapNotNull { item ->
            if (item.isBlank()) return@mapNotNull null
            val pair = item.split('=', limit = 2)
            decode(pair[0]).lowercase() to if (pair.size == 2) decode(pair[1]) else ""
        }.toMap()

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

    private const val MAX_URI_LENGTH = 16_384
    private val SUPPORTED_METHODS = setOf(
        "2022-blake3-aes-128-gcm", "2022-blake3-aes-256-gcm", "2022-blake3-chacha20-poly1305",
        "none", "aes-128-gcm", "aes-192-gcm", "aes-256-gcm",
        "chacha20-ietf-poly1305", "xchacha20-ietf-poly1305",
        "aes-128-ctr", "aes-192-ctr", "aes-256-ctr", "aes-128-cfb", "aes-192-cfb", "aes-256-cfb",
        "rc4-md5", "chacha20-ietf", "xchacha20"
    )
}
