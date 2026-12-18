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
            ?: return Report(false, 0, 0, emptyList(), "سرویس شبکه اندروید در دسترس نیست.")
        val network = manager.activeNetwork
            ?: return Report(false, 0, targets.size, emptyList(), "هیچ شبکه فعالی پیدا نشد. ابتدا VPN را وصل کنید.")
        val capabilities = manager.getNetworkCapabilities(network)
        if (capabilities == null || !capabilities.hasTransport(NetworkCapabilities.TRANSPORT_VPN)) {
            return Report(false, 0, targets.size, emptyList(), "اندروید VPN فعالی گزارش نمی‌کند. موفقیت تست پورت سرور به‌تنهایی کافی نیست.")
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
                    if (passed) "پاسخ HTTPS از داخل VPN دریافت شد" else "کد پاسخ غیرمنتظره HTTPS: $code")
            } catch (failure: Exception) {
                Item(URL(target.url).host, false, null, null,
                    "درخواست HTTPS ناموفق بود (${failure.javaClass.simpleName})")
            } finally {
                connection?.disconnect()
            }
        }

        val passed = items.count { it.passed }
        val lines = items.joinToString("\n") { item ->
            val state = if (item.passed) "موفق" else "ناموفق"
            val timing = item.elapsedMs?.let { " ${it} میلی‌ثانیه" } ?: ""
            "${item.host}: ${state}${timing}"
        }
        val summary = when {
            passed == targets.size -> "VPN فعال است و هر سه آزمایش HTTPS از داخل تونل موفق شدند.\n$lines"
            passed > 0 -> "VPN فعال است، اما فقط $passed از ${targets.size} آزمایش HTTPS موفق شد. اتصال ناقص است و هنوز VPN سالم تأیید نشده.\n$lines"
            else -> "VPN فعال است، اما هیچ آزمایش HTTPS از داخل تونل موفق نشد. ممکن است پورت یا دست‌دهی تونل برقرار باشد ولی ترافیک وب، DNS، مسیریابی یا سرور خروجی مشکل داشته باشد.\n$lines"
        }
        return Report(true, passed, targets.size, items, summary)
    }
}
