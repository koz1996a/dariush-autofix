package app.dariush.autofix.diagnostics

import java.net.InetSocketAddress
import java.net.Proxy
import java.net.URL
import javax.net.ssl.HttpsURLConnection

/** Requires an HTTP CONNECT inbound owned by the active engine.
 * Never falls back to a direct connection. A successful probe alone does not
 * establish that Android's VPN is active.
 */
object ProxyHttpsProbe {
    data class Result(val status: CheckStatus, val elapsedMs: Long?, val message: String)

    fun youtube(port: Int): Result = probe("https://www.youtube.com/generate_204", port)

    private fun probe(address: String, port: Int): Result {
        if (port !in 1..65535) return Result(CheckStatus.INCONCLUSIVE, null, "Invalid local proxy port")
        val start = System.nanoTime()
        var connection: HttpsURLConnection? = null
        return try {
            val proxy = Proxy(Proxy.Type.HTTP, InetSocketAddress("127.0.0.1", port))
            connection = URL(address).openConnection(proxy) as HttpsURLConnection
            connection.connectTimeout = 8000
            connection.readTimeout = 8000
            connection.instanceFollowRedirects = false
            connection.useCaches = false
            connection.requestMethod = "GET"
            val code = connection.responseCode
            val elapsed = (System.nanoTime() - start) / 1_000_000
            when (code) {
                204 -> Result(CheckStatus.PASS, elapsed, "YouTube HTTPS endpoint responded through the proxy")
                else -> Result(CheckStatus.INCONCLUSIVE, elapsed, "Unexpected HTTPS status: $code")
            }
        } catch (_: Exception) {
            Result(CheckStatus.FAIL, null, "Proxy HTTPS probe failed")
        } finally {
            connection?.disconnect()
        }
    }
}
