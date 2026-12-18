package app.dariush.autofix.core

import org.json.JSONObject
import java.net.InetSocketAddress
import java.net.Socket
import java.net.URI
import java.util.Base64
import kotlin.system.measureTimeMillis

/**
 * Direct TCP reachability diagnostic only.
 *
 * A successful TCP handshake proves that the endpoint/port is reachable from
 * the device. It does NOT prove proxy authentication, TLS/SNI compatibility,
 * tunnel establishment, YouTube access, or usable VPN traffic.
 */
object EndpointProbe {
    private const val MAX_ENTRIES = 30
    private const val CONNECT_TIMEOUT_MS = 3_000

    data class Item(
        val index: Int,
        val protocol: String,
        val endpoint: String,
        val reachable: Boolean,
        val elapsedMs: Long?,
        val detail: String
    )

    data class Report(
        val total: Int,
        val tested: Int,
        val reachable: Int,
        val skipped: Int,
        val items: List<Item>,
        val summary: String
    )

    private data class Target(val protocol: String, val host: String, val port: Int)

    fun test(raw: String): Report {
        val entries = raw.lineSequence()
            .map(String::trim)
            .filter { it.isNotEmpty() && !it.startsWith("#") }
            .distinct()
            .toList()

        if (entries.isEmpty()) return Report(0, 0, 0, 0, emptyList(), "هیچ پروفایلی وارد نشده است.")

        if (entries.size == 1 && entries.single().startsWith("https://", ignoreCase = true)) {
            return Report(
                1, 0, 0, 1, emptyList(),
                "این ورودی لینک اشتراک HTTPS است، نه لینک مستقیم سرور. ابتدا «Import HTTPS subscription» را بزنید تا پروفایل‌ها دریافت شوند؛ سپس تست پورت را اجرا کنید."
            )
        }

        // A pasted Base64 subscription is a common input format. Decode it
        // automatically when the input is a single non-URI line.
        var candidates = entries
        var decodedBase64 = false
        if (entries.size == 1 &&
            !entries.single().contains("://") &&
            !entries.single().startsWith("{")
        ) {
            val decoded = SubscriptionDecoder.decode(entries.single())
            if (decoded.profiles.isNotEmpty()) {
                candidates = decoded.profiles
                decodedBase64 = decoded.wasBase64
            }
        }

        if (candidates.size > MAX_ENTRIES) {
            return Report(candidates.size, 0, 0, candidates.size, emptyList(),
                "برای جلوگیری از طولانی‌شدن تست، حداکثر $MAX_ENTRIES پروفایل را در هر نوبت وارد کنید.")
        }

        val items = candidates.mapIndexedNotNull { index, entry ->
            val target = parseTarget(entry) ?: return@mapIndexedNotNull null
            val endpoint = "${target.host}:${target.port}"
            var elapsed: Long? = null
            val reachable = try {
                measureTimeMillis {
                    Socket().use { socket ->
                        socket.connect(InetSocketAddress(target.host, target.port), CONNECT_TIMEOUT_MS)
                    }
                }.also { elapsed = it }
                true
            } catch (_: Exception) {
                false
            }
            Item(
                index = index + 1,
                protocol = target.protocol,
                endpoint = endpoint,
                reachable = reachable,
                elapsedMs = elapsed,
                detail = if (reachable) "TCP reachable" else "TCP connection failed or timed out"
            )
        }

        val skipped = candidates.size - items.size
        val reachable = items.count { it.reachable }
        if (items.isEmpty()) {
            return Report(
                candidates.size, 0, 0, candidates.size, emptyList(),
                "هیچ لینک پروفایل پشتیبانی‌شده‌ای برای تست پورت پیدا نشد. لینک‌های VLESS، VMess، Trojan و Shadowsocks را وارد کنید. اگر لینک اشتراک دارید، ابتدا آن را با دکمه دریافت اشتراک وارد کنید."
            )
        }

        val lines = items.joinToString("\n") { item ->
            val state = if (item.reachable) "قابل دسترس" else "ناموفق"
            val time = item.elapsedMs?.let { " ${it}ms" } ?: ""
            "${item.index}. ${item.protocol} — ${item.endpoint}: $state$time"
        }
        val summary = buildString {
            append("تست TCP تمام شد: ${items.size} از ${candidates.size} پروفایل قابل بررسی؛ ")
            append("$reachable سرور پورت باز/قابل دسترس داشت؛ $skipped مورد پشتیبانی نشد.")
            if (decodedBase64) append("\nاشتراک Base64 به‌صورت خودکار بازگشایی شد.")
            append("\n\n").append(lines)
            append("\n\nتوجه: این فقط تست دسترسی پورت سرور است؛ اتصال VPN، رمز/کلید، TLS، سرعت تونل و یوتیوب را تأیید نمی‌کند.")
        }
        return Report(candidates.size, items.size, reachable, skipped, items, summary)
    }

    private fun parseTarget(raw: String): Target? {
        val value = raw.trim()
        if (value.startsWith("vmess://", ignoreCase = true)) {
            val encoded = value.substringAfter("://").substringBefore('#')
            val decoded = decodeBase64(encoded) ?: return null
            return try {
                val json = JSONObject(decoded)
                target("vmess", json.optString("add"), json.optString("port").toIntOrNull())
            } catch (_: Exception) { null }
        }

        if (value.startsWith("ss://", ignoreCase = true)) {
            val body = value.substringAfter("://").substringBefore('#').substringBefore('?')
            // SIP002 form: ss://userinfo@host:port
            val at = body.lastIndexOf('@')
            if (at >= 0) {
                return try {
                    val uri = URI("ss://" + body)
                    target("shadowsocks", uri.host, uri.port)
                } catch (_: Exception) { null }
            }
            // Legacy form: ss://BASE64(method:password@host:port)
            val decoded = decodeBase64(body.substringBefore('/')) ?: return null
            val serverPart = decoded.substringAfterLast('@', "")
            val hostPort = parseHostPort(serverPart) ?: return null
            return target("shadowsocks", hostPort.first, hostPort.second)
        }

        return try {
            val uri = URI(value)
            val scheme = uri.scheme?.lowercase() ?: return null
            if (scheme !in setOf("vless", "trojan", "socks", "socks5", "http", "https")) return null
            target(scheme, uri.host, uri.port.takeIf { it > 0 } ?: defaultPort(scheme))
        } catch (_: Exception) {
            null
        }
    }

    private fun target(protocol: String, host: String?, port: Int?): Target? {
        val cleanHost = host?.trim()?.removePrefix("[")?.removeSuffix("]") ?: return null
        val cleanPort = port ?: return null
        if (cleanHost.isBlank() || cleanPort !in 1..65535) return null
        return Target(protocol, cleanHost, cleanPort)
    }

    private fun defaultPort(scheme: String): Int = when (scheme) {
        "https" -> 443
        "http" -> 80
        "socks", "socks5" -> 1080
        else -> -1
    }

    private fun decodeBase64(value: String): String? {
        val normalized = value.replace('-', '+').replace('_', '/')
        val padded = normalized + "=".repeat((4 - normalized.length % 4) % 4)
        return try {
            String(Base64.getDecoder().decode(padded), Charsets.UTF_8)
        } catch (_: Exception) {
            try {
                String(Base64.getUrlDecoder().decode(value), Charsets.UTF_8)
            } catch (_: Exception) { null }
        }
    }

    private fun parseHostPort(value: String): Pair<String, Int>? {
        val clean = value.trim()
        val split = if (clean.startsWith("[")) {
            val end = clean.indexOf(']')
            if (end < 0 || clean.getOrNull(end + 1) != ':') return null
            clean.substring(1, end) to clean.substring(end + 2)
        } else {
            val index = clean.lastIndexOf(':')
            if (index <= 0) return null
            clean.substring(0, index) to clean.substring(index + 1)
        }
        val port = split.second.toIntOrNull() ?: return null
        return split.first to port
    }
}
