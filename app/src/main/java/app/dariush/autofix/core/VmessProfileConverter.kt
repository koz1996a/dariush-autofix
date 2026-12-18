package app.dariush.autofix.core

import org.json.JSONArray
import org.json.JSONObject
import java.util.Base64

/** Converts conservative VMess AEAD share payloads to sing-box JSON. */
object VmessProfileConverter {
    data class Result(val success: Boolean, val config: String? = null, val safeMessage: String)

    fun convert(raw: String): Result {
        val line = raw.lineSequence().map(String::trim)
            .firstOrNull { it.startsWith("vmess://", ignoreCase = true) }
            ?: return Result(false, safeMessage = "A VMess link is required.")
        if (line.length > MAX_URI_LENGTH) return Result(false, safeMessage = "The VMess link is too long.")
        return try {
            val encoded = line.substringAfter("://").substringBefore("#").trim()
            val decoded = decodeBase64(encoded)
                ?: return Result(false, safeMessage = "VMess payload is not valid Base64.")
            val profile = JSONObject(decoded)
            val host = profile.optString("add", profile.optString("address", "")).trim()
            val port = profile.optInt("port", 0)
            val uuid = profile.optString("id", "").trim()
            if (host.isBlank() || host.any { it.isWhitespace() } || host.contains("://")) {
                return Result(false, safeMessage = "VMess server address is missing or invalid.")
            }
            if (port !in 1..65535) return Result(false, safeMessage = "VMess server port is missing or invalid.")
            if (!UUID_PATTERN.matches(uuid)) return Result(false, safeMessage = "VMess UUID is missing or malformed.")

            val alterId = profile.optInt("aid", 0)
            if (alterId !in 0..65535) return Result(false, safeMessage = "VMess alterId is outside the supported range.")
            if (alterId != 0) return Result(false, safeMessage = "Legacy VMess alterId profiles are not supported; use alterId 0.")

            val cipher = profile.optString("scy", "auto").lowercase()
            if (cipher !in SUPPORTED_CIPHERS) return Result(false, safeMessage = "This VMess cipher is not supported.")
            val network = profile.optString("net", "tcp").lowercase()
            if (network !in setOf("tcp", "ws")) return Result(false, safeMessage = "Only VMess TCP and WebSocket transports are supported.")

            val outbound = JSONObject()
                .put("type", "vmess").put("tag", "proxy")
                .put("server", host).put("server_port", port)
                .put("uuid", uuid).put("security", cipher).put("alter_id", 0)

            if (profile.optString("tls", "").equals("tls", ignoreCase = true)) {
                val sni = profile.optString("sni", "").ifBlank {
                    profile.optString("host", "").ifBlank { host }
                }
                val tls = JSONObject().put("enabled", true).put("server_name", sni)
                profile.optString("fp", "").takeIf { it.isNotBlank() }?.let {
                    tls.put("utls", JSONObject().put("enabled", true).put("fingerprint", it))
                }
                outbound.put("tls", tls)
            }

            if (network == "ws") {
                val transport = JSONObject().put("type", "ws")
                profile.optString("path", "").takeIf { it.isNotBlank() }?.let { transport.put("path", it) }
                profile.optString("host", "").takeIf { it.isNotBlank() }?.let {
                    transport.put("headers", JSONObject().put("Host", it))
                }
                outbound.put("transport", transport)
            }

            val tun = JSONObject()
                .put("type", "tun").put("tag", "tun-in")
                .put("interface_name", "dariush-tun")
                .put("address", JSONArray(listOf("172.19.0.1/30", "fdfe:dcba:9876::1/126")))
                .put("mtu", 1400).put("auto_route", true).put("strict_route", true)
            val root = JSONObject()
                .put("log", JSONObject().put("level", "warn"))
                .put("inbounds", JSONArray().put(tun))
                .put("outbounds", JSONArray()
                    .put(outbound)
                    .put(JSONObject().put("type", "direct").put("tag", "direct"))
                    .put(JSONObject().put("type", "block").put("tag", "block")))
                .put("route", JSONObject().put("auto_detect_interface", true).put("final", "proxy"))
            Result(true, root.toString(), "VMess profile converted. Validate it with sing-box before starting the VPN.")
        } catch (_: Exception) {
            Result(false, safeMessage = "VMess profile could not be parsed safely.")
        }
    }

    private fun decodeBase64(value: String): String? {
        val normalized = value.replace('-', '+').replace('_', '/')
        val padded = normalized + "=".repeat((4 - normalized.length % 4) % 4)
        val bytes = try { Base64.getDecoder().decode(padded) }
        catch (_: IllegalArgumentException) { return null }
        return try {
            Charsets.UTF_8.newDecoder()
                .onMalformedInput(java.nio.charset.CodingErrorAction.REPORT)
                .decode(java.nio.ByteBuffer.wrap(bytes)).toString()
        } catch (_: Exception) { null }
    }

    private const val MAX_URI_LENGTH = 16_384
    private val UUID_PATTERN = Regex("(?i)^[0-9a-f]{8}-[0-9a-f]{4}-[1-8][0-9a-f]{3}-[89ab][0-9a-f]{3}-[0-9a-f]{12}$")
    private val SUPPORTED_CIPHERS = setOf("auto", "none", "zero", "aes-128-gcm", "chacha20-poly1305")
}
