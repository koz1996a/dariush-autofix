package app.dariush.autofix.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Base64

class SubscriptionDecoderTest {
    @Test
    fun decodesPlainTextAndRemovesDuplicatesAndComments() {
        val body = """
            # subscription
            vless://id@example.com:443
            vless://id@example.com:443
            unsupported://entry
            trojan://secret@example.org:443
        """.trimIndent()

        val result = SubscriptionDecoder.decode(body)
        assertEquals(2, result.profiles.size)
        assertFalse(result.wasBase64)
        assertEquals(1, result.rejectedEntries)
        assertTrue(result.safeSummary.contains("No network request"))
        assertFalse(result.safeSummary.contains("secret"))
        assertFalse(result.safeSummary.contains("example.com"))
    }

    @Test
    fun decodesBase64SubscriptionBody() {
        val body = "vless://id@example.com:443\ntrojan://id@example.org:443"
        val encoded = Base64.getEncoder().encodeToString(body.toByteArray(Charsets.UTF_8))

        val result = SubscriptionDecoder.decode(encoded)
        assertEquals(2, result.profiles.size)
        assertTrue(result.wasBase64)
    }

    @Test
    fun rejectsOversizedResponse() {
        val result = SubscriptionDecoder.decode("x".repeat(1_048_577))
        assertTrue(result.profiles.isEmpty())
        assertTrue(result.safeSummary.contains("1 MiB"))
    }

    @Test
    fun rejectsMalformedBase64() {
        val result = SubscriptionDecoder.decode("%%%not-base64%%%")
        assertTrue(result.profiles.isEmpty())
        assertTrue(result.safeSummary.contains("neither"))
    }
}
