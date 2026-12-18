package app.dariush.autofix.core

import java.net.HttpURLConnection
import java.net.URI
import java.nio.ByteBuffer
import java.nio.charset.CodingErrorAction

/** Fetch only explicitly supplied HTTPS URLs. Never log URLs or response bodies. */
object SubscriptionFetcher {
    private const val MAX_BYTES = 1_048_576

    fun fetch(url: String): SubscriptionDecodeResult {
        fun fail(message: String) = SubscriptionDecodeResult(emptyList(), false, 0, message)
        val uri = try { URI(url.trim()) } catch (_: Exception) {
            return fail("Invalid subscription URL.")
        }
        if (!uri.scheme.equals("https", ignoreCase = true) ||
            uri.host.isNullOrBlank() || uri.rawUserInfo != null) {
            return fail("A valid HTTPS URL without embedded user credentials is required.")
        }
        var connection: HttpURLConnection? = null
        return try {
            connection = uri.toURL().openConnection() as HttpURLConnection
            connection.instanceFollowRedirects = false
            connection.connectTimeout = 12000
            connection.readTimeout = 15000
            connection.useCaches = false
            connection.setRequestProperty("Accept-Encoding", "identity")
            val status = connection.responseCode
            if (status !in 200..299) {
                return fail("Subscription request failed (HTTP $status). Redirects are not followed.")
            }
            if (connection.contentLengthLong > MAX_BYTES) {
                return fail("Subscription response exceeds the 1 MiB safety limit.")
            }
            val bytes = connection.inputStream.use { input ->
                val out = java.io.ByteArrayOutputStream()
                val buffer = ByteArray(8192)
                while (true) {
                    val count = input.read(buffer)
                    if (count < 0) break
                    if (out.size() + count > MAX_BYTES) {
                        return fail("Subscription response exceeds the 1 MiB safety limit.")
                    }
                    out.write(buffer, 0, count)
                }
                out.toByteArray()
            }
            val body = Charsets.UTF_8.newDecoder()
                .onMalformedInput(CodingErrorAction.REPORT)
                .onUnmappableCharacter(CodingErrorAction.REPORT)
                .decode(ByteBuffer.wrap(bytes)).toString()
            SubscriptionDecoder.decode(body)
        } catch (_: Exception) {
            fail("Could not retrieve or decode the subscription over HTTPS.")
        } finally {
            connection?.disconnect()
        }
    }
}
