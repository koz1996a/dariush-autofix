package app.dariush.autofix.diagnostics

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import javax.net.ssl.HttpsURLConnection
import java.net.URL

/** End-to-end HTTPS checks explicitly bound to Android's active VPN network. */
object TunnelConnectivityProbe {
    data class Item(val host: String, val passed: Boolean, val statusCode: Int?, val elapsedMs: Long?, val detail: String)
    data class Report(val vpnActive: Boolean, val passed: Int, val total: Int, val items: List<Item>, val summary: String)
    private data class Target(val url: String, val expected: Set<Int>)

    private val targets = listOf(
        Target("https://connectivitycheck.gstatic.com/generate_204", setOf(204)),
        Target("https://www.cloudflare.com/cdn-cgi/trace", setOf(200)),
        Target("https://example.com/", setOf(200))
    )

    fun test(context: Context): Report {
        val manager = context.getSystemService(ConnectivityManager::class.java)
            ?: return Report(false, 0, 0, emptyList(), "Android network service is unavailable.")
        val network = manager.activeNetwork
            ?: return Report(false, 0, targets.size, emptyList(), "No active network. Connect the VPN first.")
        val capabilities = manager.getNetworkCapabilities(network)
        if (capabilities == null || !capabilities.hasTransport(NetworkCapabilities.TRANSPORT_VPN)) {
            return Report(false, 0, targets.size, emptyList(), "Android does not report an active VPN network. A successful server ping is not enough.")
        }

        val items = targets.map { target ->
            val start = System.nanoTime()
            var connection: HttpsURLConnection? = null
            try {
                connection = network.openConnection(URL(target.url)) as HttpsURLConnection
                connection.connectTimeout = 7_000
                connection.readTimeout = 7_000
                connection.instanceFollowRedirects = false
                connection.useCaches = false
                connection.requestMethod = "GET"
                val code = connection.responseCode
                val elapsed = (System.nanoTime() - start) / 1_000_000
                val passed = code in target.expected
                Item(URL(target.url).host, passed, code, elapsed,
                    if (passed) "HTTPS response received through active VPN" else "Unexpected HTTP status: $code")
            } catch (failure: Exception) {
                Item(URL(target.url).host, false, null, null,
                    "HTTPS request failed (${failure.javaClass.simpleName})")
            } finally {
                connection?.disconnect()
            }
        }

        val passed = items.count { it.passed }
        val lines = items.joinToString("\n") { item ->
            val state = if (item.passed) "OK" else "FAILED"
            val timing = item.elapsedMs?.let { " ${it} ms" } ?: ""
            "${item.host}: ${state}${timing}"
        }
        val summary = when {
            passed == targets.size -> "VPN is active and all HTTPS checks passed through it.\n$lines"
            passed > 0 -> "VPN is active, but only $passed/${targets.size} HTTPS checks passed. Partial connectivity, not a fully working VPN.\n$lines"
            else -> "VPN is active, but no HTTPS check completed through it. Tunnel handshake/port may work while web traffic, DNS, routing, or the exit server is failing.\n$lines"
        }
        return Report(true, passed, targets.size, items, summary)
    }
}
